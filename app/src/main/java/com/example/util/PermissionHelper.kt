package com.example.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

data class AppPermissionSpec(
    val permission: String,
    val titleEn: String,
    val titleHi: String,
    val descriptionEn: String,
    val descriptionHi: String,
    val requiredFor: String,
    val minApi: Int = 1
)

data class PermissionStatusItem(
    val spec: AppPermissionSpec,
    val isGranted: Boolean,
    val isApplicable: Boolean
)

object PermissionHelper {

    val allSpecs: List<AppPermissionSpec> = listOf(
        AppPermissionSpec(
            permission = Manifest.permission.CALL_PHONE,
            titleEn = "Place Phone Calls",
            titleHi = "फ़ोन कॉल करना",
            descriptionEn = "Required to dial contacts sequentially using your SIM via TelecomManager.",
            descriptionHi = "SIM से स्वचालित कॉल करने के लिए आवश्यक।",
            requiredFor = "Auto-Call"
        ),
        AppPermissionSpec(
            permission = Manifest.permission.READ_PHONE_STATE,
            titleEn = "Read Call State",
            titleHi = "कॉल स्थिति पढ़ना",
            descriptionEn = "Required to detect when a call goes off-hook or disconnects.",
            descriptionHi = "कॉल उठने या कटने की स्थिति जानने के लिए आवश्यक।",
            requiredFor = "Auto-Call"
        ),
        AppPermissionSpec(
            permission = Manifest.permission.ANSWER_PHONE_CALLS,
            titleEn = "End Active Calls",
            titleHi = "कॉल समाप्त करना",
            descriptionEn = "Required to automatically hang up after voice playback completes.",
            descriptionHi = "ऑडियो पूरा होने पर कॉल अपने आप काटने के लिए आवश्यक।",
            requiredFor = "Auto-Call",
            minApi = Build.VERSION_CODES.O
        ),
        AppPermissionSpec(
            permission = Manifest.permission.SEND_SMS,
            titleEn = "Send Bulk SMS",
            titleHi = "SMS भेजना",
            descriptionEn = "Required to send sequential SIM SMS messages via SmsManager.",
            descriptionHi = "ग्रुप के सभी नंबरों पर सीधे SMS भेजने के लिए आवश्यक।",
            requiredFor = "Bulk SMS"
        ),
        AppPermissionSpec(
            permission = Manifest.permission.READ_CONTACTS,
            titleEn = "Read Phone Contacts",
            titleHi = "फ़ोन कॉन्टैक्ट्स पढ़ना",
            descriptionEn = "Required to import contacts directly from your phone address book.",
            descriptionHi = "फ़ोनबुक से कॉन्टैक्ट्स इम्पोर्ट करने के लिए आवश्यक।",
            requiredFor = "Import"
        ),
        AppPermissionSpec(
            permission = Manifest.permission.RECORD_AUDIO,
            titleEn = "Record Microphone Audio",
            titleHi = "आवाज़ रिकॉर्ड करना",
            descriptionEn = "Required to record custom voice messages inside the Voice Studio.",
            descriptionHi = "वॉइस संदेश रिकॉर्ड करने के लिए आवश्यक।",
            requiredFor = "Voice Studio"
        ),
        AppPermissionSpec(
            permission = Manifest.permission.POST_NOTIFICATIONS,
            titleEn = "Campaign Notifications",
            titleHi = "नोटिफ़िकेशन दिखाना",
            descriptionEn = "Shows live foreground service progress, Pause, Resume, and Stop controls.",
            descriptionHi = "लाइव कैंपेन प्रगति और कंट्रोल नोटिफ़िकेशन के लिए आवश्यक।",
            requiredFor = "Service",
            minApi = Build.VERSION_CODES.TIRAMISU
        )
    )

    fun getStatuses(context: Context): List<PermissionStatusItem> {
        return allSpecs.map { spec ->
            val applicable = Build.VERSION.SDK_INT >= spec.minApi
            val granted = if (!applicable) {
                true
            } else {
                ContextCompat.checkSelfPermission(context, spec.permission) == PackageManager.PERMISSION_GRANTED
            }
            PermissionStatusItem(spec = spec, isGranted = granted, isApplicable = applicable)
        }
    }

    fun isGranted(context: Context, permission: String): Boolean {
        val spec = allSpecs.firstOrNull { it.permission == permission }
        if (spec != null && Build.VERSION.SDK_INT < spec.minApi) return true
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun missingCallPermissions(context: Context): List<String> {
        val needed = mutableListOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            needed.add(Manifest.permission.ANSWER_PHONE_CALLS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return needed.filter { !isGranted(context, it) }
    }

    fun missingSmsPermissions(context: Context): List<String> {
        val needed = mutableListOf(Manifest.permission.SEND_SMS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return needed.filter { !isGranted(context, it) }
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
