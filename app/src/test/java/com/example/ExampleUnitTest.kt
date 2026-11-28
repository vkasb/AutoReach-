package com.example

import com.example.util.PhoneNormalizer
import com.example.util.SpreadsheetParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.charset.StandardCharsets

class ExampleUnitTest {
    @Test
    fun phoneNormalizer_normalizesIndianAndInternationalNumbers() {
        assertEquals("+919876543210", PhoneNormalizer.normalize("98765 43210"))
        assertEquals("+919876543210", PhoneNormalizer.normalize("09876543210"))
        assertEquals("+919876543210", PhoneNormalizer.normalize("919876543210"))
        assertEquals("+14155551234", PhoneNormalizer.normalize("+1 (415) 555-1234"))
        assertEquals("919876543210", PhoneNormalizer.toWhatsAppDigits("+919876543210"))
        assertNull(PhoneNormalizer.normalize("123"))
    }

    @Test
    fun spreadsheetParser_parsesQuotedCsvWithUtf8Bom() {
        val csv = "\uFEFFName,Phone,Group\n\"Sharma, Aarav\",9876543210,VIP\nPriya,+919811223344,Leads\n"
        val csvRows = SpreadsheetParser.parseCsv(csv.toByteArray(StandardCharsets.UTF_8))
        assertEquals(3, csvRows.size)
        assertEquals("Sharma, Aarav", csvRows[1][0])
        assertEquals("9876543210", csvRows[1][1])
        assertEquals("VIP", csvRows[1][2])
        assertEquals("+919811223344", csvRows[2][1])
    }
}
