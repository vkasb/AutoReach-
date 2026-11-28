package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class WhatsAppAttachment(
    val displayName: String,
    val localFilePath: String,
    val mimeType: String,
    val sizeBytes: Long
)

object WhatsAppLauncher {

    suspend fun copyAttachmentToAppStorage(context: Context, uri: Uri): Result<WhatsAppAttachment> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "*/*"
                var displayName = "attachment"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                        }
                    }
                val safeName = "${System.currentTimeMillis()}_${displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")}"
                val dir = File(context.filesDir, "whatsapp_attachments").apply { if (!exists()) mkdirs() }
                val destFile = File(dir, safeName)
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Could not open selected attachment"))

                Result.success(
                    WhatsAppAttachment(
                        displayName = displayName,
                        localFilePath = destFile.absolutePath,
                        mimeType = mimeType,
                        sizeBytes = destFile.length()
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun detectInstalledWhatsAppPackage(context: Context): String? {
        val pm = context.packageManager
        val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in candidates) {
            try {
                pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
                return pkg
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun launchWhatsApp(
        context: Context,
        phoneNumber: String,
        message: String,
        attachment: WhatsAppAttachment?
    ): Result<String> {
        return try {
            val digits = PhoneNormalizer.toWhatsAppDigits(phoneNumber)
            val waPackage = detectInstalledWhatsAppPackage(context)

            if (attachment != null) {
                val file = File(attachment.localFilePath)
                if (!file.exists()) {
                    return Result.failure(IllegalStateException("Attached file not found"))
                }
                val contentUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = attachment.mimeType
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    if (message.isNotBlank()) {
                        putExtra(Intent.EXTRA_TEXT, message)
                    }
                    putExtra("jid", "$digits@s.whatsapp.net")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (waPackage != null) {
                        setPackage(waPackage)
                    }
                }
                if (waPackage == null) {
                    val chooser = Intent.createChooser(sendIntent, "Send via WhatsApp").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(chooser)
                    Result.success("Opened share sheet with attachment")
                } else {
                    sendIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(sendIntent)
                    Result.success("Opened WhatsApp ($waPackage) with attachment")
                }
            } else {
                val encoded = Uri.encode(message)
                val url = "https://api.whatsapp.com/send?phone=$digits&text=$encoded"
                val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    if (waPackage != null) {
                        setPackage(waPackage)
                    }
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(viewIntent)
                Result.success("Opened WhatsApp chat for +$digits")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
            else -> String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / (1024f * 1024f))
        }
    }
}
