package com.example.util

object PhoneNormalizer {
    /**
     * Normalizes phone numbers with +91 as the default country code for 10-digit or leading-0 numbers.
     * Preserves explicit international country codes (+1, +44, +971, etc.).
     * Returns null if the input does not contain a valid phone number (minimum 7 digits).
     */
    fun normalize(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        val hasPlus = trimmed.startsWith("+")
        val digitsOnly = buildString {
            for (ch in trimmed) {
                if (ch.isDigit()) append(ch)
            }
        }
        if (digitsOnly.length < 7 || digitsOnly.length > 15) return null

        return when {
            hasPlus -> "+$digitsOnly"
            trimmed.startsWith("00") && digitsOnly.length > 9 -> "+${digitsOnly.drop(2)}"
            digitsOnly.length == 10 -> "+91$digitsOnly"
            digitsOnly.length == 11 && digitsOnly.startsWith("0") -> "+91${digitsOnly.drop(1)}"
            digitsOnly.length == 12 && digitsOnly.startsWith("91") -> "+$digitsOnly"
            else -> "+$digitsOnly"
        }
    }

    /**
     * Returns digits without '+' for WhatsApp JID / api.whatsapp.com URLs.
     */
    fun toWhatsAppDigits(normalizedPhone: String): String {
        return normalizedPhone.filter { it.isDigit() }
    }
}
