package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.SmsManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.AutoVoiceApp
import com.example.MainActivity
import com.example.R
import com.example.data.local.entity.ContactEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

class OutreachCampaignService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var campaignJob: Job? = null

    private val callStateFlow = MutableStateFlow(TelephonyManager.CALL_STATE_IDLE)
    private var telephonyCallback: Any? = null
    @Suppress("DEPRECATION")
    private var legacyPhoneStateListener: PhoneStateListener? = null
    private var smsReceiverRegistered = false

    private val smsResultReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val logId = intent.getLongExtra(EXTRA_LOG_ID, -1L)
            if (logId <= 0L) return
            val repo = (application as AutoVoiceApp).repository
            when (intent.action) {
                ACTION_SMS_SENT -> {
                    val (status, details) = when (resultCode) {
                        Activity.RESULT_OK -> "Sent" to "SMS accepted by carrier"
                        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Failed" to "Generic failure"
                        SmsManager.RESULT_ERROR_NO_SERVICE -> "Failed" to "No cellular service"
                        SmsManager.RESULT_ERROR_NULL_PDU -> "Failed" to "Null PDU error"
                        SmsManager.RESULT_ERROR_RADIO_OFF -> "Failed" to "Cellular radio off"
                        else -> "Failed" to "SMS error code $resultCode"
                    }
                    serviceScope.launch { repo.updateLogStatus(logId, status, details) }
                }
                ACTION_SMS_DELIVERED -> {
                    if (resultCode == Activity.RESULT_OK) {
                        serviceScope.launch {
                            repo.updateLogStatus(logId, "Delivered", "Delivered to recipient device")
                        }
                    }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                CampaignCoordinator.requestPause()
                updateNotification()
            }
            ACTION_RESUME -> {
                CampaignCoordinator.requestResume()
                updateNotification()
            }
            ACTION_STOP -> {
                CampaignCoordinator.requestStop()
                updateNotification()
            }
            ACTION_START -> {
                val config = CampaignCoordinator.pendingConfig
                if (config == null || config.contacts.isEmpty()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                CampaignCoordinator.stopRequested = false
                CampaignCoordinator.pauseRequested = false
                CampaignCoordinator.updateState {
                    CampaignRuntimeState(
                        isRunning = true,
                        isPaused = false,
                        mode = config.mode,
                        groupName = config.groupName,
                        currentIndex = 0,
                        totalCount = config.contacts.size,
                        phase = "Starting..."
                    )
                }
                startAsForeground(buildNotification(CampaignCoordinator.state.value))
                campaignJob?.cancel()
                campaignJob = serviceScope.launch {
                    try {
                        when (config.mode) {
                            CampaignMode.CALL -> runVoiceCallCampaign(config)
                            CampaignMode.SMS -> runSmsCampaign(config)
                        }
                    } finally {
                        unregisterCallStateListener()
                        unregisterSmsReceiver()
                        val finalState = CampaignCoordinator.state.value
                        CampaignCoordinator.updateState {
                            it.copy(
                                isRunning = false,
                                isPaused = false,
                                remainingCooldownSec = 0,
                                phase = if (CampaignCoordinator.stopRequested) "Stopped" else "Finished"
                            )
                        }
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private suspend fun runVoiceCallCampaign(config: CampaignJobConfig) {
        val repo = (application as AutoVoiceApp).repository
        val audioFile = File(config.audioFilePath)
        if (!audioFile.exists()) {
            CampaignCoordinator.updateState {
                it.copy(lastMessage = "Selected audio file not found")
            }
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            CampaignCoordinator.updateState {
                it.copy(lastMessage = "CALL_PHONE permission is required")
            }
            return
        }

        registerCallStateListener()
        val telecomManager = getSystemService(TelecomManager::class.java)
        val audioManager = getSystemService(AudioManager::class.java)

        for ((index, contact) in config.contacts.withIndex()) {
            if (!waitIfPaused()) break

            CampaignCoordinator.updateState {
                it.copy(
                    currentIndex = index + 1,
                    currentContactName = contact.name,
                    currentContactPhone = contact.phoneNumber,
                    phase = "Dialing...",
                    remainingCooldownSec = 0
                )
            }
            updateNotification()

            val outcome = executeSingleVoiceCall(
                contact = contact,
                audioFilePath = audioFile.absolutePath,
                answerDelaySec = config.answerDelaySec,
                ringTimeoutSec = config.ringTimeoutSec,
                telecomManager = telecomManager,
                audioManager = audioManager
            )

            repo.insertLog(
                contactName = contact.name,
                phoneNumber = contact.phoneNumber,
                groupName = config.groupName,
                actionType = "CALL",
                status = outcome.status,
                details = outcome.details
            )

            CampaignCoordinator.updateState {
                val success = outcome.status == "Completed"
                it.copy(
                    completedCount = if (success) it.completedCount + 1 else it.completedCount,
                    failedCount = if (!success) it.failedCount + 1 else it.failedCount,
                    lastMessage = "${contact.name}: ${outcome.status}"
                )
            }

            if (index < config.contacts.lastIndex && !CampaignCoordinator.stopRequested) {
                runCooldown(config.cooldownSec)
            }
        }
    }

    private data class CallOutcome(val status: String, val details: String)

    @SuppressLint("MissingPermission")
    private suspend fun executeSingleVoiceCall(
        contact: ContactEntity,
        audioFilePath: String,
        answerDelaySec: Int,
        ringTimeoutSec: Int,
        telecomManager: TelecomManager?,
        audioManager: AudioManager?
    ): CallOutcome {
        return try {
            val uri = Uri.fromParts("tel", contact.phoneNumber, null)
            if (telecomManager != null) {
                telecomManager.placeCall(uri, Bundle())
            } else {
                val callIntent = Intent(Intent.ACTION_CALL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(callIntent)
            }

            // Wait for OFFHOOK within ringTimeoutSec
            val offhookReached = waitForOffhook(ringTimeoutSec * 1000L)
            if (CampaignCoordinator.stopRequested) {
                endActiveCall(telecomManager)
                return CallOutcome("Stopped", "Campaign stopped by user")
            }
            if (!offhookReached) {
                endActiveCall(telecomManager)
                return CallOutcome("No Answer", "Ring timeout (${ringTimeoutSec}s) expired")
            }

            // Wait answer delay while monitoring if call hangs up early
            CampaignCoordinator.updateState { it.copy(phase = "Answer Delay (${answerDelaySec}s)") }
            updateNotification()
            val delaySteps = (answerDelaySec * 4).coerceAtLeast(1)
            for (step in 0 until delaySteps) {
                if (CampaignCoordinator.stopRequested) {
                    endActiveCall(telecomManager)
                    return CallOutcome("Stopped", "Campaign stopped by user")
                }
                delay(250L)
                if (step >= 4 && callStateFlow.value == TelephonyManager.CALL_STATE_IDLE) {
                    return CallOutcome("No Answer", "Call disconnected before playback")
                }
            }

            // Enable Speakerphone & Play Audio via MediaPlayer
            setSpeakerphoneEnabled(audioManager, true)
            CampaignCoordinator.updateState { it.copy(phase = "Playing Voice Audio") }
            updateNotification()

            val playedCleanly = playAudioOnSpeaker(audioFilePath)
            setSpeakerphoneEnabled(audioManager, false)

            // Disconnect call via TelecomManager.endCall()
            endActiveCall(telecomManager)
            delay(700L)

            when {
                CampaignCoordinator.stopRequested -> CallOutcome("Stopped", "Stopped during playback")
                playedCleanly -> CallOutcome("Completed", "Voice message played and call ended")
                else -> CallOutcome("No Answer", "Call ended before audio finished")
            }
        } catch (se: SecurityException) {
            setSpeakerphoneEnabled(audioManager, false)
            CallOutcome("Failed", "Permission denied: ${se.message}")
        } catch (e: Exception) {
            setSpeakerphoneEnabled(audioManager, false)
            CallOutcome("Failed", e.message ?: "Call execution failed")
        }
    }

    private suspend fun waitForOffhook(timeoutMs: Long): Boolean {
        val startedAt = System.currentTimeMillis()
        while (System.currentTimeMillis() - startedAt < timeoutMs) {
            if (CampaignCoordinator.stopRequested) return false
            if (callStateFlow.value == TelephonyManager.CALL_STATE_OFFHOOK) return true
            delay(200L)
        }
        return callStateFlow.value == TelephonyManager.CALL_STATE_OFFHOOK
    }

    private suspend fun playAudioOnSpeaker(filePath: String): Boolean {
        val finishedDeferred = CompletableDeferred<Boolean>()
        var mediaPlayer: MediaPlayer? = null
        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(filePath)
                setOnCompletionListener {
                    if (!finishedDeferred.isCompleted) finishedDeferred.complete(true)
                }
                setOnErrorListener { _, _, _ ->
                    if (!finishedDeferred.isCompleted) finishedDeferred.complete(false)
                    true
                }
                prepare()
                start()
            }

            // Monitor stop / call hangup concurrently while playing
            while (!finishedDeferred.isCompleted) {
                if (CampaignCoordinator.stopRequested ||
                    callStateFlow.value == TelephonyManager.CALL_STATE_IDLE
                ) {
                    if (!finishedDeferred.isCompleted) finishedDeferred.complete(false)
                    break
                }
                delay(200L)
            }
            return withTimeoutOrNull(1000L) { finishedDeferred.await() } ?: false
        } catch (_: Exception) {
            return false
        } finally {
            try {
                mediaPlayer?.apply {
                    if (isPlaying) stop()
                    release()
                }
            } catch (_: Exception) {
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun setSpeakerphoneEnabled(audioManager: AudioManager?, enabled: Boolean) {
        if (audioManager == null) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (enabled) {
                    val speaker = audioManager.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speaker != null) {
                        audioManager.setCommunicationDevice(speaker)
                    }
                } else {
                    audioManager.clearCommunicationDevice()
                }
            }
            audioManager.isSpeakerphoneOn = enabled
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun endActiveCall(telecomManager: TelecomManager?) {
        if (telecomManager == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ANSWER_PHONE_CALLS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                try {
                    telecomManager.endCall()
                } catch (_: Exception) {
                }
            }
        }
    }

    private suspend fun runSmsCampaign(config: CampaignJobConfig) {
        val repo = (application as AutoVoiceApp).repository
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            CampaignCoordinator.updateState {
                it.copy(lastMessage = "SEND_SMS permission is required")
            }
            return
        }

        registerSmsReceiver()
        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }

        if (smsManager == null) {
            CampaignCoordinator.updateState {
                it.copy(lastMessage = "SmsManager unavailable on this device")
            }
            return
        }

        for ((index, contact) in config.contacts.withIndex()) {
            if (!waitIfPaused()) break

            val personalizedBody = config.smsTemplate
                .replace("{name}", contact.name, ignoreCase = true)

            CampaignCoordinator.updateState {
                it.copy(
                    currentIndex = index + 1,
                    currentContactName = contact.name,
                    currentContactPhone = contact.phoneNumber,
                    phase = "Sending SMS...",
                    remainingCooldownSec = 0
                )
            }
            updateNotification()

            val logId = repo.insertLog(
                contactName = contact.name,
                phoneNumber = contact.phoneNumber,
                groupName = config.groupName,
                actionType = "SMS",
                status = "Sending",
                details = personalizedBody.take(100)
            )

            val sentOk = sendSingleSms(smsManager, contact.phoneNumber, personalizedBody, logId)
            if (!sentOk) {
                repo.updateLogStatus(logId, "Failed", "Failed to queue SMS with carrier")
            }

            CampaignCoordinator.updateState {
                it.copy(
                    completedCount = if (sentOk) it.completedCount + 1 else it.completedCount,
                    failedCount = if (!sentOk) it.failedCount + 1 else it.failedCount,
                    lastMessage = "${contact.name}: ${if (sentOk) "Dispatched" else "Failed"}"
                )
            }

            if (index < config.contacts.lastIndex && !CampaignCoordinator.stopRequested) {
                runCooldown(config.smsDelaySec)
            }
        }
        // Brief window to capture last SENT broadcast before unregistering
        delay(1200L)
    }

    private fun sendSingleSms(
        smsManager: SmsManager,
        destination: String,
        body: String,
        logId: Long
    ): Boolean {
        return try {
            val reqCode = (logId and 0x7FFFFFFFL).toInt()
            val sentIntent = PendingIntent.getBroadcast(
                this,
                reqCode,
                Intent(ACTION_SMS_SENT).setPackage(packageName).putExtra(EXTRA_LOG_ID, logId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val deliveredIntent = PendingIntent.getBroadcast(
                this,
                reqCode + 100000,
                Intent(ACTION_SMS_DELIVERED).setPackage(packageName).putExtra(EXTRA_LOG_ID, logId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val parts = smsManager.divideMessage(body)
            if (parts.size > 1) {
                val sentList = ArrayList<PendingIntent>(parts.size)
                val deliveredList = ArrayList<PendingIntent>(parts.size)
                parts.forEachIndexed { idx, _ ->
                    sentList.add(sentIntent)
                    if (idx == parts.lastIndex) deliveredList.add(deliveredIntent)
                }
                smsManager.sendMultipartTextMessage(destination, null, parts, sentList, deliveredList)
            } else {
                smsManager.sendTextMessage(destination, null, body, sentIntent, deliveredIntent)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun waitIfPaused(): Boolean {
        while (CampaignCoordinator.pauseRequested && !CampaignCoordinator.stopRequested) {
            CampaignCoordinator.updateState { it.copy(isPaused = true, phase = "Paused") }
            delay(250L)
        }
        return !CampaignCoordinator.stopRequested
    }

    private suspend fun runCooldown(seconds: Int) {
        for (sec in seconds downTo 1) {
            if (!waitIfPaused()) return
            CampaignCoordinator.updateState {
                it.copy(phase = "Cooldown (${sec}s)", remainingCooldownSec = sec)
            }
            updateNotification()
            delay(1000L)
        }
        CampaignCoordinator.updateState { it.copy(remainingCooldownSec = 0) }
    }

    private fun registerCallStateListener() {
        val tm = getSystemService(TelephonyManager::class.java) ?: return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    callStateFlow.value = state
                }
            }
            telephonyCallback = cb
            tm.registerTelephonyCallback(mainExecutor, cb)
        } else {
            @Suppress("DEPRECATION")
            val listener = object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    callStateFlow.value = state
                }
            }
            legacyPhoneStateListener = listener
            @Suppress("DEPRECATION")
            tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
        }
    }

    private fun unregisterCallStateListener() {
        val tm = getSystemService(TelephonyManager::class.java) ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (telephonyCallback as? TelephonyCallback)?.let { tm.unregisterTelephonyCallback(it) }
                telephonyCallback = null
            } else {
                @Suppress("DEPRECATION")
                legacyPhoneStateListener?.let { tm.listen(it, PhoneStateListener.LISTEN_NONE) }
                legacyPhoneStateListener = null
            }
        } catch (_: Exception) {
        }
    }

    private fun registerSmsReceiver() {
        if (smsReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_SMS_SENT)
            addAction(ACTION_SMS_DELIVERED)
        }
        ContextCompat.registerReceiver(
            this,
            smsResultReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        smsReceiverRegistered = true
    }

    private fun unregisterSmsReceiver() {
        if (!smsReceiverRegistered) return
        try {
            unregisterReceiver(smsResultReceiver)
        } catch (_: Exception) {
        }
        smsReceiverRegistered = false
    }

    private fun updateNotification() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(CampaignCoordinator.state.value))
    }

    private fun buildNotification(state: CampaignRuntimeState): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleActionIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OutreachCampaignService::class.java).apply {
                action = if (state.isPaused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, OutreachCampaignService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val modeTitle = if (state.mode == CampaignMode.SMS) "Bulk SMS Campaign" else "Auto-Voice Call Campaign"
        val progressText = if (state.totalCount > 0) {
            "${state.currentIndex}/${state.totalCount} • ${state.currentContactName.ifEmpty { state.groupName }}"
        } else {
            state.phase
        }

        return NotificationCompat.Builder(this, AutoVoiceApp.CHANNEL_CAMPAIGN)
            .setContentTitle("$modeTitle (${state.phase})")
            .setContentText(progressText)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .setProgress(state.totalCount.coerceAtLeast(1), state.currentIndex, state.totalCount == 0)
            .addAction(
                0,
                if (state.isPaused) "Resume" else "Pause",
                toggleActionIntent
            )
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    override fun onDestroy() {
        unregisterCallStateListener()
        unregisterSmsReceiver()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 4401
        const val ACTION_START = "com.example.action.START_CAMPAIGN"
        const val ACTION_PAUSE = "com.example.action.PAUSE_CAMPAIGN"
        const val ACTION_RESUME = "com.example.action.RESUME_CAMPAIGN"
        const val ACTION_STOP = "com.example.action.STOP_CAMPAIGN"
        const val ACTION_SMS_SENT = "com.example.action.SMS_SENT"
        const val ACTION_SMS_DELIVERED = "com.example.action.SMS_DELIVERED"
        const val EXTRA_LOG_ID = "extra_log_id"

        fun startCampaign(context: Context, config: CampaignJobConfig) {
            CampaignCoordinator.pendingConfig = config
            val intent = Intent(context, OutreachCampaignService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, OutreachCampaignService::class.java).apply {
                this.action = action
            }
            context.startService(intent)
        }
    }
}
