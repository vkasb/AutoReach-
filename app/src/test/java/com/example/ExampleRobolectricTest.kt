package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.repository.ImportContactRow
import com.example.data.repository.OutreachRepository
import com.example.util.PhoneNormalizer
import com.example.util.SpreadsheetParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("AutoVoice Outreach", appName)
    }

    @Test
    fun `phone normalizer normalizes 10 digit and international numbers`() {
        assertEquals("+919876543210", PhoneNormalizer.normalize("98765 43210"))
        assertEquals("+919876543210", PhoneNormalizer.normalize("09876543210"))
        assertEquals("+919876543210", PhoneNormalizer.normalize("919876543210"))
        assertEquals("+14155551234", PhoneNormalizer.normalize("+1 (415) 555-1234"))
        assertEquals("919876543210", PhoneNormalizer.toWhatsAppDigits("+919876543210"))
        assertNull(PhoneNormalizer.normalize("123"))
    }

    @Test
    fun `spreadsheet parser parses csv and xlsx accurately`() {
        val csv = "\uFEFFName,Phone,Group\n\"Sharma, Aarav\",9876543210,VIP\nPriya,+919811223344,Leads\n"
        val csvRows = SpreadsheetParser.parseCsv(csv.toByteArray(StandardCharsets.UTF_8))
        assertEquals(3, csvRows.size)
        assertEquals("Sharma, Aarav", csvRows[1][0])
        assertEquals("9876543210", csvRows[1][1])

        // Create real minimal .xlsx zip archive
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            val sst = """<?xml version="1.0" encoding="UTF-8"?>
                <sst><si><t>Name</t></si><si><t>Phone</t></si><si><t>Rohan</t></si></sst>"""
            zos.write(sst.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val sheet = """<?xml version="1.0" encoding="UTF-8"?>
                <worksheet><sheetData>
                <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
                <row r="2"><c r="A2" t="s"><v>2</v></c><c r="B2" t="n"><v>9876543210</v></c></row>
                </sheetData></worksheet>"""
            zos.write(sheet.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }

        val xlsxRows = SpreadsheetParser.parseXlsx(ByteArrayInputStream(baos.toByteArray()))
        assertEquals(2, xlsxRows.size)
        assertEquals("Rohan", xlsxRows[1][0])
        assertEquals("9876543210", xlsxRows[1][1])
    }

    @Test
    fun `repository starts empty and handles deduplication and group mapping`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = OutreachRepository(db)
            assertTrue(repo.contactsWithGroups.first().isEmpty())
            assertTrue(repo.groupsWithContacts.first().isEmpty())

            val result = repo.bulkImportContacts(
                rows = listOf(
                    ImportContactRow("Aarav", "9876543210", groupName = "Customers"),
                    ImportContactRow("Aarav Dup", "+919876543210", groupName = "Customers"),
                    ImportContactRow("Bad", "12")
                )
            )
            assertEquals(1, result.insertedCount)
            assertEquals(1, result.skippedDuplicates)
            assertEquals(1, result.skippedInvalid)
            assertEquals(1, result.createdGroupsCount)

            val groups = repo.groupsWithContacts.first()
            assertEquals(1, groups.size)
            assertEquals("Customers", groups[0].group.name)
            assertEquals(1, groups[0].contacts.size)
        } finally {
            db.close()
        }
    }
}
