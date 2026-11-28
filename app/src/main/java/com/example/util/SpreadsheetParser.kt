package com.example.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Xml
import com.example.data.local.entity.CampaignLogEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.pow

data class ParsedSpreadsheet(
    val fileName: String,
    val headers: List<String>,
    val rows: List<List<String>>
)

object SpreadsheetParser {

    suspend fun parseUri(context: Context, uri: Uri): Result<ParsedSpreadsheet> = withContext(Dispatchers.IO) {
        try {
            val fileName = queryFileName(context, uri) ?: "contacts_import"
            val lower = fileName.lowercase(Locale.ROOT)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("Could not open selected file"))

            val grid: List<List<String>> = when {
                lower.endsWith(".xlsx") -> parseXlsx(ByteArrayInputStream(bytes))
                lower.endsWith(".xls") -> parseXls(bytes)
                lower.endsWith(".csv") || lower.endsWith(".txt") -> parseCsv(bytes)
                isZipMagic(bytes) -> parseXlsx(ByteArrayInputStream(bytes))
                isOle2Magic(bytes) -> parseXls(bytes)
                else -> parseCsv(bytes)
            }

            val nonEmpty = grid.filter { row -> row.any { it.isNotBlank() } }
            if (nonEmpty.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("The selected file contains no rows"))
            }

            val maxCols = nonEmpty.maxOf { it.size }.coerceAtLeast(1)
            val normalizedRows = nonEmpty.map { row ->
                if (row.size < maxCols) row + List(maxCols - row.size) { "" } else row
            }

            val headers = normalizedRows.first().mapIndexed { index, cell ->
                cell.trim().ifEmpty { "Column ${index + 1}" }
            }
            val dataRows = if (normalizedRows.size > 1) normalizedRows.drop(1) else emptyList()

            Result.success(
                ParsedSpreadsheet(
                    fileName = fileName,
                    headers = headers,
                    rows = dataRows
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun isZipMagic(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

    private fun isOle2Magic(bytes: ByteArray): Boolean =
        bytes.size >= 8 &&
            bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()

    fun parseCsv(bytes: ByteArray): List<List<String>> {
        var text = String(bytes, StandardCharsets.UTF_8)
        if (text.startsWith("\uFEFF")) text = text.substring(1)
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: ""
        val delimiter = when {
            firstLine.count { it == ',' } >= firstLine.count { it == ';' } &&
                firstLine.count { it == ',' } >= firstLine.count { it == '\t' } -> ','
            firstLine.count { it == ';' } >= firstLine.count { it == '\t' } -> ';'
            else -> '\t'
        }

        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < text.length && text[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    currentRow.add(cell.toString().trim())
                    cell.clear()
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    currentRow.add(cell.toString().trim())
                    cell.clear()
                    rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString().trim())
            rows.add(currentRow.toList())
        }
        return rows
    }

    fun parseXlsx(inputStream: InputStream): List<List<String>> {
        val sharedStrings = mutableListOf<String>()
        var sheetXmlBytes: ByteArray? = null
        var fallbackSheetBytes: ByteArray? = null

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.lowercase(Locale.ROOT)
                    when {
                        name == "xl/sharedstrings.xml" -> {
                            val bytes = readEntryBytes(zis)
                            sharedStrings.addAll(parseSharedStringsXml(bytes))
                        }
                        name == "xl/worksheets/sheet1.xml" -> {
                            sheetXmlBytes = readEntryBytes(zis)
                        }
                        name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml") && fallbackSheetBytes == null -> {
                            fallbackSheetBytes = readEntryBytes(zis)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val targetSheet = sheetXmlBytes ?: fallbackSheetBytes
            ?: throw IllegalArgumentException("No worksheet found inside .xlsx archive")
        return parseWorksheetXml(targetSheet, sharedStrings)
    }

    private fun readEntryBytes(zis: ZipInputStream): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var read: Int
        while (zis.read(buf).also { read = it } != -1) {
            baos.write(buf, 0, read)
        }
        return baos.toByteArray()
    }

    private fun parseSharedStringsXml(xmlBytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var inSi = false
        var inT = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> {
                            inSi = true
                            current.clear()
                        }
                        "t" -> if (inSi) inT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi && inT) current.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "t" -> inT = false
                        "si" -> {
                            inSi = false
                            list.add(current.toString())
                        }
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheetXml(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        var currentRow = mutableMapOf<Int, String>()
        var currentColIdx = 0
        var cellType = ""
        var inValue = false
        var inInlineStr = false
        var inT = false
        val valueBuilder = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableMapOf()
                        "c" -> {
                            val ref = parser.getAttributeValue(null, "r")
                            currentColIdx = if (ref != null) colRefToIndex(ref) else currentRow.size
                            cellType = parser.getAttributeValue(null, "t") ?: "n"
                            valueBuilder.clear()
                        }
                        "v" -> {
                            inValue = true
                            valueBuilder.clear()
                        }
                        "is" -> {
                            inInlineStr = true
                            valueBuilder.clear()
                        }
                        "t" -> if (inInlineStr) inT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inValue || (inInlineStr && inT)) {
                        valueBuilder.append(parser.text)
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "v" -> inValue = false
                        "t" -> inT = false
                        "is" -> inInlineStr = false
                        "c" -> {
                            val raw = valueBuilder.toString().trim()
                            val decoded = when (cellType) {
                                "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: ""
                                "inlineStr", "str", "e" -> raw
                                "b" -> if (raw == "1") "TRUE" else "FALSE"
                                else -> formatNumericCell(raw)
                            }
                            currentRow[currentColIdx] = decoded
                        }
                        "row" -> {
                            if (currentRow.isNotEmpty()) {
                                val maxIdx = currentRow.keys.maxOrNull() ?: 0
                                val list = MutableList(maxIdx + 1) { idx -> currentRow[idx] ?: "" }
                                rows.add(list)
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun colRefToIndex(ref: String): Int {
        var idx = 0
        for (ch in ref) {
            if (ch.isLetter()) {
                idx = idx * 26 + (ch.uppercaseChar() - 'A' + 1)
            } else {
                break
            }
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun formatNumericCell(raw: String): String {
        if (raw.isEmpty()) return ""
        return try {
            val bd = BigDecimal(raw)
            val stripped = bd.stripTrailingZeros()
            if (stripped.scale() <= 0) stripped.toPlainString() else bd.toPlainString()
        } catch (_: Exception) {
            raw
        }
    }

    /**
     * Pure Kotlin BIFF8 (.xls) parser reading OLE2 Compound Document streams without heavy external jars.
     */
    fun parseXls(bytes: ByteArray): List<List<String>> {
        if (!isOle2Magic(bytes)) {
            throw IllegalArgumentException("Invalid .xls binary file header")
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val sectorShift = buf.getShort(30).toInt() and 0xFFFF
        val sectorSize = 1 shl sectorShift
        val numFatSectors = buf.getInt(44)
        val firstDirSector = buf.getInt(48)
        val firstMiniFatSector = buf.getInt(60)
        val firstDifatSector = buf.getInt(68)
        val numDifatSectors = buf.getInt(72)

        val difat = mutableListOf<Int>()
        for (i in 0 until 109) {
            val s = buf.getInt(76 + i * 4)
            if (s >= 0) difat.add(s)
        }
        var difatSec = firstDifatSector
        var difatLoops = 0
        while (difatSec >= 0 && difatLoops < numDifatSectors && difatLoops < 128) {
            val offset = (difatSec + 1) * sectorSize
            if (offset + sectorSize > bytes.size) break
            val intsPerSec = sectorSize / 4
            for (i in 0 until intsPerSec - 1) {
                val s = buf.getInt(offset + i * 4)
                if (s >= 0) difat.add(s)
            }
            difatSec = buf.getInt(offset + (intsPerSec - 1) * 4)
            difatLoops++
        }

        val fat = mutableListOf<Int>()
        for (fatSec in difat.take(numFatSectors)) {
            val offset = (fatSec + 1) * sectorSize
            if (offset + sectorSize > bytes.size) continue
            for (i in 0 until sectorSize / 4) {
                fat.add(buf.getInt(offset + i * 4))
            }
        }

        fun readChain(startSector: Int, maxBytes: Int = Int.MAX_VALUE): ByteArray {
            val out = ByteArrayOutputStream()
            var sec = startSector
            val visited = HashSet<Int>()
            while (sec >= 0 && sec != -2 && visited.add(sec)) {
                val offset = (sec + 1) * sectorSize
                if (offset < 0 || offset >= bytes.size) break
                val len = minOf(sectorSize, bytes.size - offset, maxBytes - out.size())
                if (len <= 0) break
                out.write(bytes, offset, len)
                if (out.size() >= maxBytes) break
                sec = fat.getOrElse(sec) { -2 }
            }
            return out.toByteArray()
        }

        val dirBytes = readChain(firstDirSector)
        val miniCutoff = buf.getInt(56)
        var rootStartSector = -2
        var rootSize = 0
        var workbookStartSector = -2
        var workbookSize = 0

        val numEntries = dirBytes.size / 128
        for (i in 0 until numEntries) {
            val base = i * 128
            val nameLen = ByteBuffer.wrap(dirBytes, base + 64, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
            val type = dirBytes[base + 66].toInt() and 0xFF
            val charCount = ((nameLen - 2) / 2).coerceIn(0, 31)
            val nameSb = StringBuilder()
            for (c in 0 until charCount) {
                val ch = ByteBuffer.wrap(dirBytes, base + c * 2, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt().toChar()
                nameSb.append(ch)
            }
            val entryName = nameSb.toString()
            val startSec = ByteBuffer.wrap(dirBytes, base + 116, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val size = ByteBuffer.wrap(dirBytes, base + 120, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (type == 5) {
                rootStartSector = startSec
                rootSize = size
            } else if (entryName.equals("Workbook", ignoreCase = true) || entryName.equals("Book", ignoreCase = true)) {
                workbookStartSector = startSec
                workbookSize = size
            }
        }

        if (workbookStartSector < 0) {
            throw IllegalArgumentException("Workbook stream not found in .xls file")
        }

        val workbookBytes: ByteArray = if (workbookSize < miniCutoff && rootStartSector >= 0) {
            val miniStream = readChain(rootStartSector, rootSize)
            val miniFatBytes = readChain(firstMiniFatSector)
            val miniFatBuf = ByteBuffer.wrap(miniFatBytes).order(ByteOrder.LITTLE_ENDIAN)
            val miniFat = IntArray(miniFatBytes.size / 4) { idx -> miniFatBuf.getInt(idx * 4) }
            val out = ByteArrayOutputStream()
            var mSec = workbookStartSector
            val visited = HashSet<Int>()
            while (mSec >= 0 && mSec != -2 && visited.add(mSec)) {
                val off = mSec * 64
                if (off >= miniStream.size) break
                val len = minOf(64, miniStream.size - off, workbookSize - out.size())
                if (len <= 0) break
                out.write(miniStream, off, len)
                if (out.size() >= workbookSize) break
                mSec = if (mSec < miniFat.size) miniFat[mSec] else -2
            }
            out.toByteArray()
        } else {
            readChain(workbookStartSector, workbookSize)
        }

        return parseBiff8Workbook(workbookBytes)
    }

    private fun parseBiff8Workbook(stream: ByteArray): List<List<String>> {
        val sharedStrings = mutableListOf<String>()
        val cells = mutableMapOf<Int, MutableMap<Int, String>>()
        val wb = ByteBuffer.wrap(stream).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 0
        var bofCount = 0
        var inFirstSheet = false

        // Pre-collect records so SST + CONTINUE can be parsed cleanly
        data class BiffRec(val id: Int, val offset: Int, val len: Int)
        val records = mutableListOf<BiffRec>()
        while (pos + 4 <= stream.size) {
            val id = wb.getShort(pos).toInt() and 0xFFFF
            val len = wb.getShort(pos + 2).toInt() and 0xFFFF
            val dataOff = pos + 4
            if (dataOff + len > stream.size) break
            records.add(BiffRec(id, dataOff, len))
            pos = dataOff + len
        }

        var idx = 0
        while (idx < records.size) {
            val rec = records[idx]
            when (rec.id) {
                0x0809 -> { // BOF
                    bofCount++
                    if (bofCount == 2) inFirstSheet = true
                    else if (bofCount > 2) break
                }
                0x00FC -> { // SST
                    // Combine SST and any immediate CONTINUE (0x003C) records
                    val chunks = mutableListOf<Pair<Int, Int>>()
                    chunks.add(rec.offset to rec.len)
                    var next = idx + 1
                    while (next < records.size && records[next].id == 0x003C) {
                        chunks.add(records[next].offset to records[next].len)
                        next++
                    }
                    sharedStrings.addAll(parseBiff8Sst(stream, chunks))
                    idx = next - 1
                }
                0x00FD -> if (inFirstSheet && rec.len >= 10) { // LABELSST
                    val row = wb.getShort(rec.offset).toInt() and 0xFFFF
                    val col = wb.getShort(rec.offset + 2).toInt() and 0xFFFF
                    val sstIdx = wb.getInt(rec.offset + 6)
                    val value = sharedStrings.getOrElse(sstIdx) { "" }
                    cells.getOrPut(row) { mutableMapOf() }[col] = value
                }
                0x0204 -> if (inFirstSheet && rec.len >= 8) { // LABEL
                    val row = wb.getShort(rec.offset).toInt() and 0xFFFF
                    val col = wb.getShort(rec.offset + 2).toInt() and 0xFFFF
                    val strLen = wb.getShort(rec.offset + 6).toInt() and 0xFFFF
                    val value = readBiff8String(stream, rec.offset + 8, strLen, hasFlags = true)
                    cells.getOrPut(row) { mutableMapOf() }[col] = value
                }
                0x0203 -> if (inFirstSheet && rec.len >= 14) { // NUMBER
                    val row = wb.getShort(rec.offset).toInt() and 0xFFFF
                    val col = wb.getShort(rec.offset + 2).toInt() and 0xFFFF
                    val num = wb.getDouble(rec.offset + 6)
                    cells.getOrPut(row) { mutableMapOf() }[col] = formatNumericCell(num.toString())
                }
                0x027E -> if (inFirstSheet && rec.len >= 10) { // RK
                    val row = wb.getShort(rec.offset).toInt() and 0xFFFF
                    val col = wb.getShort(rec.offset + 2).toInt() and 0xFFFF
                    val rk = wb.getInt(rec.offset + 6)
                    cells.getOrPut(row) { mutableMapOf() }[col] = formatNumericCell(decodeRk(rk).toString())
                }
                0x00BD -> if (inFirstSheet && rec.len >= 6) { // MULRK
                    val row = wb.getShort(rec.offset).toInt() and 0xFFFF
                    val firstCol = wb.getShort(rec.offset + 2).toInt() and 0xFFFF
                    val count = (rec.len - 6) / 6
                    for (c in 0 until count) {
                        val rk = wb.getInt(rec.offset + 4 + c * 6 + 2)
                        cells.getOrPut(row) { mutableMapOf() }[firstCol + c] =
                            formatNumericCell(decodeRk(rk).toString())
                    }
                }
            }
            idx++
        }

        if (cells.isEmpty()) return emptyList()
        val maxRow = cells.keys.maxOrNull() ?: 0
        val result = mutableListOf<List<String>>()
        for (r in 0..maxRow) {
            val rowMap = cells[r] ?: continue
            val maxCol = rowMap.keys.maxOrNull() ?: 0
            result.add(List(maxCol + 1) { c -> rowMap[c] ?: "" })
        }
        return result
    }

    private fun decodeRk(rk: Int): Double {
        val div100 = (rk and 0x01) != 0
        val isInt = (rk and 0x02) != 0
        val value = if (isInt) {
            (rk shr 2).toDouble()
        } else {
            val rawBits = (rk and -4).toLong() shl 32
            java.lang.Double.longBitsToDouble(rawBits)
        }
        return if (div100) value / 100.0 else value
    }

    private fun readBiff8String(stream: ByteArray, offset: Int, charLen: Int, hasFlags: Boolean): String {
        if (offset >= stream.size) return ""
        val flags = if (hasFlags) stream[offset].toInt() and 0xFF else 0
        val start = if (hasFlags) offset + 1 else offset
        val isUtf16 = (flags and 0x01) != 0
        val byteLen = if (isUtf16) charLen * 2 else charLen
        val available = minOf(byteLen, (stream.size - start).coerceAtLeast(0))
        return if (isUtf16) {
            String(stream, start, available, StandardCharsets.UTF_16LE)
        } else {
            String(stream, start, available, StandardCharsets.ISO_8859_1)
        }
    }

    private fun parseBiff8Sst(stream: ByteArray, chunks: List<Pair<Int, Int>>): List<String> {
        val result = mutableListOf<String>()
        if (chunks.isEmpty()) return result
        var chunkIdx = 0
        var posInChunk = 8 // skip totalCount (4) + uniqueCount (4) in SST header
        val firstBuf = ByteBuffer.wrap(stream, chunks[0].first, chunks[0].second).order(ByteOrder.LITTLE_ENDIAN)
        if (chunks[0].second < 8) return result
        val uniqueCount = firstBuf.getInt(4).coerceIn(0, 50000)

        fun ensureBytes(needed: Int): Boolean {
            while (chunkIdx < chunks.size && posInChunk >= chunks[chunkIdx].second) {
                chunkIdx++
                posInChunk = 0
            }
            return chunkIdx < chunks.size && posInChunk + needed <= chunks[chunkIdx].second
        }

        fun readByte(): Int {
            while (chunkIdx < chunks.size && posInChunk >= chunks[chunkIdx].second) {
                chunkIdx++
                posInChunk = 0
            }
            if (chunkIdx >= chunks.size) return 0
            val b = stream[chunks[chunkIdx].first + posInChunk].toInt() and 0xFF
            posInChunk++
            return b
        }

        fun readShortLe(): Int {
            val lo = readByte()
            val hi = readByte()
            return lo or (hi shl 8)
        }

        fun readIntLe(): Int {
            val b0 = readByte()
            val b1 = readByte()
            val b2 = readByte()
            val b3 = readByte()
            return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
        }

        for (i in 0 until uniqueCount) {
            if (!ensureBytes(1)) {
                chunkIdx++
                posInChunk = 0
                if (chunkIdx >= chunks.size) break
            }
            val cch = readShortLe()
            val flags = readByte()
            var isUtf16 = (flags and 0x01) != 0
            val hasExt = (flags and 0x04) != 0
            val hasRich = (flags and 0x08) != 0
            val rtCount = if (hasRich) readShortLe() else 0
            val extLen = if (hasExt) readIntLe() else 0

            val sb = StringBuilder(cch)
            var charsRemaining = cch
            while (charsRemaining > 0 && chunkIdx < chunks.size) {
                if (posInChunk >= chunks[chunkIdx].second) {
                    chunkIdx++
                    posInChunk = 0
                    if (chunkIdx >= chunks.size) break
                    // First byte of CONTINUE record when splitting string indicates encoding
                    val contFlag = readByte()
                    isUtf16 = (contFlag and 0x01) != 0
                }
                if (isUtf16) {
                    val b0 = readByte()
                    val b1 = readByte()
                    sb.append(((b1 shl 8) or b0).toChar())
                } else {
                    sb.append(readByte().toChar())
                }
                charsRemaining--
            }
            var extraBytes = rtCount * 4 + extLen
            while (extraBytes > 0 && chunkIdx < chunks.size) {
                readByte()
                extraBytes--
            }
            result.add(sb.toString())
        }
        return result
    }

    private fun queryFileName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    suspend fun saveSampleTemplateToDownloads(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val csvContent = buildString {
            append("\uFEFF")
            appendLine("Name,Phone Number,Group Name,Notes")
            appendLine("Aarav Sharma,9876543210,Customers,Sample entry - replace with real contacts")
            appendLine("Priya Verma,+919811223344,VIP Leads,Sample entry - replace with real contacts")
        }
        writeCsvToDownloads(context, "AutoVoice_Contacts_Template.csv", csvContent)
    }

    suspend fun exportLogsCsvToDownloads(context: Context, logs: List<CampaignLogEntity>): Result<String> =
        withContext(Dispatchers.IO) {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val fileStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val csvContent = buildString {
                append("\uFEFF")
                appendLine("Contact Name,Phone Number,Group Name,Action Type,Status,Details,Timestamp")
                for (log in logs) {
                    append(csvEscape(log.contactName)).append(',')
                    append(csvEscape(log.phoneNumber)).append(',')
                    append(csvEscape(log.groupName)).append(',')
                    append(csvEscape(log.actionType)).append(',')
                    append(csvEscape(log.status)).append(',')
                    append(csvEscape(log.details)).append(',')
                    appendLine(csvEscape(sdf.format(Date(log.timestamp))))
                }
            }
            writeCsvToDownloads(context, "AutoVoice_Logs_$fileStamp.csv", csvContent)
        }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    @Suppress("DEPRECATION")
    private fun writeCsvToDownloads(context: Context, fileName: String, content: String): Result<String> {
        return try {
            val bytes = content.toByteArray(StandardCharsets.UTF_8)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/csv")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return Result.failure(IllegalStateException("Unable to create file in Downloads"))
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success("Downloads/$fileName")
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!downloadsDir.exists()) downloadsDir.mkdirs()
                val outFile = File(downloadsDir, fileName)
                FileOutputStream(outFile).use { it.write(bytes) }
                Result.success(outFile.absolutePath)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
