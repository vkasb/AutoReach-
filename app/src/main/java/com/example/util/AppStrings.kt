package com.example.util

enum class AppLang { EN, HI }

data class AppStrings(val lang: AppLang) {
    val isHi: Boolean get() = lang == AppLang.HI

    val appTitle get() = if (isHi) "AutoVoice आउटरीच" else "AutoVoice Outreach"
    val navContacts get() = if (isHi) "कॉन्टैक्ट्स" else "Contacts"
    val navGroups get() = if (isHi) "ग्रुप्स" else "Groups"
    val navCampaigns get() = if (isHi) "कैंपेन" else "Campaigns"
    val navLogs get() = if (isHi) "लॉग्स" else "Logs"

    val permissionsTitle get() = if (isHi) "अनुमतियाँ (Permissions)" else "Runtime Permissions"
    val grantAllMissing get() = if (isHi) "सभी बची अनुमतियाँ दें" else "Grant All Missing"
    val grantedLabel get() = if (isHi) "अनुमति प्राप्त" else "Granted"
    val missingLabel get() = if (isHi) "अपेक्षित" else "Required"

    val addContact get() = if (isHi) "नया कॉन्टैक्ट" else "Add Contact"
    val importPhone get() = if (isHi) "फ़ोन से लाएँ" else "Phone Import"
    val importExcelCsv get() = if (isHi) "Excel / CSV" else "Excel / CSV"
    val searchContacts get() = if (isHi) "नाम या नंबर खोजें..." else "Search name or phone..."
    val emptyContactsTitle get() = if (isHi) "0 कॉन्टैक्ट्स" else "0 Contacts"
    val emptyContactsDesc get() = if (isHi)
        "शुरू करने के लिए मैन्युअल कॉन्टैक्ट जोड़ें, फ़ोनबुक से चुनें, या Excel/CSV फ़ाइल अपलोड करें।"
    else
        "Add a contact manually, import directly from your phone address book, or load an Excel/CSV sheet."

    val createGroup get() = if (isHi) "नया ग्रुप बनाएँ" else "Create Group"
    val emptyGroupsTitle get() = if (isHi) "0 ग्रुप्स" else "0 Groups"
    val emptyGroupsDesc get() = if (isHi)
        "बार-बार Voice Call, SMS और WhatsApp कैंपेन चलाने के लिए कॉन्टैक्ट ग्रुप्स बनाएँ।"
    else
        "Create reusable contact lists to launch Voice Call, SMS, or WhatsApp campaigns anytime."

    val modeVoiceCall get() = if (isHi) "ऑटो कॉल" else "Auto Call"
    val modeBulkSms get() = if (isHi) "बल्क SMS" else "Bulk SMS"
    val modeWhatsApp get() = if (isHi) "WhatsApp" else "WhatsApp"

    val startVoiceCampaign get() = if (isHi) "ऑटो कॉल शुरू करें" else "Start Auto-Call Campaign"
    val startSmsCampaign get() = if (isHi) "SMS कैंपेन शुरू करें" else "Start Bulk SMS Campaign"
    val sendViaWhatsApp get() = if (isHi) "WhatsApp से भेजें" else "Send via WhatsApp"

    val exportCsv get() = if (isHi) "CSV एक्सपोर्ट" else "Export CSV"
    val clearLogs get() = if (isHi) "लॉग साफ़ करें" else "Clear Logs"
    val emptyLogsTitle get() = if (isHi) "कोई कैंपेन लॉग नहीं" else "0 Campaign Logs"
    val emptyLogsDesc get() = if (isHi)
        "कॉल, SMS या WhatsApp भेजने के बाद हर गतिविधि यहाँ रिकॉर्ड होगी।"
    else
        "Every real SIM call, SMS dispatch, and WhatsApp launch is recorded here with timestamps."
}
