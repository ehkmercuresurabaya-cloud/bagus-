package com.example.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ExcelExportResult(
    val exportedRows: Int,
    val embeddedPhotos: Int,
    val fileName: String
)

data class ImportedDefectDraft(
    val defectCode: String,
    val roomOrArea: String,
    val floorOrZone: String,
    val department: String,
    val category: String,
    val description: String,
    val priority: String,
    val status: String,
    val reportedBy: String,
    val assignedPic: String,
    val actionTaken: String,
    val createdAt: Long,
    val resolvedAt: Long?,
    val beforePhotoBytes: ByteArray?,
    val afterPhotoBytes: ByteArray?
)

data class ExcelImportPreview(
    val fileName: String,
    val drafts: List<ImportedDefectDraft>,
    val photoCount: Int
)

class ExcelXlsxManager(
    private val context: Context,
    private val photoManager: PhotoStorageManager
) {
    private val displayDateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

    suspend fun exportToUri(
        uri: Uri,
        defects: List<HotelDefectEntity>,
        hotelName: String
    ): ExcelExportResult = withContext(Dispatchers.IO) {
        val fileName = "BagusDefectHotel_${fileStamp()}.xlsx"
        context.contentResolver.openOutputStream(uri)?.use { out ->
            val embeddedCount = writeWorkbook(out, defects, hotelName)
            ExcelExportResult(defects.size, embeddedCount, fileName)
        } ?: throw IllegalStateException("Tidak dapat membuka file tujuan untuk ekspor Excel.")
    }

    suspend fun exportToCacheFile(
        defects: List<HotelDefectEntity>,
        hotelName: String
    ): Pair<File, ExcelExportResult> = withContext(Dispatchers.IO) {
        val fileName = "BagusDefectHotel_${fileStamp()}.xlsx"
        val outFile = File(photoManager.exportsCacheDir, fileName)
        val embeddedCount = FileOutputStream(outFile).use { out ->
            writeWorkbook(out, defects, hotelName)
        }
        outFile to ExcelExportResult(defects.size, embeddedCount, fileName)
    }

    fun writeWorkbook(
        outputStream: OutputStream,
        defects: List<HotelDefectEntity>,
        hotelName: String
    ): Int {
        val sharedStrings = mutableListOf<String>()
        val sharedStringIndex = mutableMapOf<String, Int>()
        fun intern(text: String): Int {
            return sharedStringIndex.getOrPut(text) {
                val idx = sharedStrings.size
                sharedStrings.add(text)
                idx
            }
        }

        data class EmbeddedPic(
            val mediaName: String,
            val bytes: ByteArray,
            val col0: Int,
            val row0: Int,
            val widthEmu: Long,
            val heightEmu: Long
        )

        val embeddedPics = mutableListOf<EmbeddedPic>()

        fun addPhotoIfPresent(path: String?, col0: Int, row0: Int) {
            if (path.isNullOrBlank()) return
            val file = File(path)
            if (!file.exists() || !file.isFile) return
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return
            if (bytes.isEmpty()) return

            val (wPx, hPx) = readImageDimensions(bytes)
            // Cell box inside col width 22 (~156px) and row height 92pt (~122px)
            val maxBoxW = 1_360_000L
            val maxBoxH = 1_040_000L
            val ratio = if (wPx > 0 && hPx > 0) {
                minOf(maxBoxW.toDouble() / wPx, maxBoxH.toDouble() / hPx)
            } else {
                1.0
            }
            val wEmu = if (wPx > 0 && hPx > 0) (wPx * ratio).toLong().coerceAtLeast(250_000L) else maxBoxW
            val hEmu = if (wPx > 0 && hPx > 0) (hPx * ratio).toLong().coerceAtLeast(250_000L) else maxBoxH

            val mediaIdx = embeddedPics.size + 1
            embeddedPics.add(
                EmbeddedPic(
                    mediaName = "image$mediaIdx.jpg",
                    bytes = bytes,
                    col0 = col0,
                    row0 = row0,
                    widthEmu = wEmu,
                    heightEmu = hEmu
                )
            )
        }

        // Build Sheet XML
        val sheetBuilder = StringBuilder()
        sheetBuilder.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sheetBuilder.append(
            """<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">"""
        )
        sheetBuilder.append("""<sheetViews><sheetView tabSelected="1" workbookViewId="0"><pane ySplit="4" topLeftCell="A5" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        sheetBuilder.append("""<sheetFormatPr defaultRowHeight="20"/>""")
        sheetBuilder.append("<cols>")
        val colWidths = listOf(6, 14, 18, 20, 14, 16, 22, 34, 12, 14, 16, 16, 28, 22, 22, 18)
        colWidths.forEachIndexed { idx, w ->
            val colNum = idx + 1
            sheetBuilder.append("""<col min="$colNum" max="$colNum" width="$w" customWidth="1"/>""")
        }
        sheetBuilder.append("</cols>")
        sheetBuilder.append("<sheetData>")

        fun cellStr(col0: Int, row1: Int, value: String, style: Int): String {
            val ref = "${colLetter(col0)}$row1"
            val sIdx = intern(value)
            return """<c r="$ref" s="$style" t="s"><v>$sIdx</v></c>"""
        }

        fun cellNum(col0: Int, row1: Int, value: Int, style: Int): String {
            val ref = "${colLetter(col0)}$row1"
            return """<c r="$ref" s="$style"><v>$value</v></c>"""
        }

        // Row 1: Title Banner
        sheetBuilder.append("""<row r="1" ht="30" customHeight="1">""")
        sheetBuilder.append(cellStr(0, 1, "BAGUS DEFECT HOTEL — LAPORAN DEFECT LIST OPERASIONAL", 1))
        for (c in 1..15) sheetBuilder.append(cellStr(c, 1, "", 1))
        sheetBuilder.append("</row>")

        // Row 2: Hotel & Export Timestamp Subtitle
        val subtitle = "Properti: $hotelName   |   Diekspor: ${displayDateFormat.format(Date())}   |   Total Temuan: ${defects.size}"
        sheetBuilder.append("""<row r="2" ht="20" customHeight="1">""")
        sheetBuilder.append(cellStr(0, 2, subtitle, 2))
        for (c in 1..15) sheetBuilder.append(cellStr(c, 2, "", 2))
        sheetBuilder.append("</row>")

        // Row 3: Spacer
        sheetBuilder.append("""<row r="3" ht="8" customHeight="1"/>""")

        // Row 4: Table Headers
        val headers = listOf(
            "No",
            "Kode Defect",
            "Tanggal Lapor",
            "Lokasi / Kamar",
            "Lantai / Zona",
            "Departemen",
            "Kategori",
            "Deskripsi Kerusakan",
            "Prioritas",
            "Status",
            "Pelapor",
            "PIC / Teknisi",
            "Tindakan / Catatan",
            "Foto Temuan (Before)",
            "Foto Perbaikan (After)",
            "Tanggal Selesai"
        )
        sheetBuilder.append("""<row r="4" ht="28" customHeight="1">""")
        headers.forEachIndexed { col0, title ->
            sheetBuilder.append(cellStr(col0, 4, title, 3))
        }
        sheetBuilder.append("</row>")

        // Rows 5+: Data Rows
        defects.forEachIndexed { index, defect ->
            val row1 = 5 + index
            val row0 = row1 - 1
            val hasBefore = !defect.beforePhotoPath.isNullOrBlank() && File(defect.beforePhotoPath).exists()
            val hasAfter = !defect.afterPhotoPath.isNullOrBlank() && File(defect.afterPhotoPath).exists()
            val rowHeight = if (hasBefore || hasAfter) 92 else 34

            if (hasBefore) addPhotoIfPresent(defect.beforePhotoPath, col0 = 13, row0 = row0)
            if (hasAfter) addPhotoIfPresent(defect.afterPhotoPath, col0 = 14, row0 = row0)

            val priorityStyle = when (DefectPriority.fromString(defect.priority)) {
                DefectPriority.URGENT -> 6
                DefectPriority.HIGH -> 7
                DefectPriority.MEDIUM -> 8
                DefectPriority.LOW -> 9
            }
            val statusStyle = when (DefectStatus.fromString(defect.status)) {
                DefectStatus.OPEN -> 10
                DefectStatus.IN_PROGRESS -> 11
                DefectStatus.RESOLVED -> 12
                DefectStatus.VERIFIED -> 13
            }

            val createdText = displayDateFormat.format(Date(defect.createdAt))
            val resolvedText = defect.resolvedAt?.let { displayDateFormat.format(Date(it)) } ?: "-"

            sheetBuilder.append("""<row r="$row1" ht="$rowHeight" customHeight="1">""")
            sheetBuilder.append(cellNum(0, row1, index + 1, 5))
            sheetBuilder.append(cellStr(1, row1, defect.defectCode, 5))
            sheetBuilder.append(cellStr(2, row1, createdText, 5))
            sheetBuilder.append(cellStr(3, row1, defect.roomOrArea, 4))
            sheetBuilder.append(cellStr(4, row1, defect.floorOrZone.ifBlank { "-" }, 5))
            sheetBuilder.append(cellStr(5, row1, defect.department, 5))
            sheetBuilder.append(cellStr(6, row1, defect.category, 4))
            sheetBuilder.append(cellStr(7, row1, defect.description, 4))
            sheetBuilder.append(cellStr(8, row1, defect.priority, priorityStyle))
            sheetBuilder.append(cellStr(9, row1, defect.status, statusStyle))
            sheetBuilder.append(cellStr(10, row1, defect.reportedBy.ifBlank { "-" }, 4))
            sheetBuilder.append(cellStr(11, row1, defect.assignedPic.ifBlank { "-" }, 4))
            sheetBuilder.append(cellStr(12, row1, defect.actionTaken.ifBlank { "-" }, 4))
            sheetBuilder.append(cellStr(13, row1, if (hasBefore) "" else "Tidak ada foto", 5))
            sheetBuilder.append(cellStr(14, row1, if (hasAfter) "" else "Belum ada foto", 5))
            sheetBuilder.append(cellStr(15, row1, resolvedText, 5))
            sheetBuilder.append("</row>")
        }

        sheetBuilder.append("</sheetData>")
        sheetBuilder.append("""<mergeCells count="2"><mergeCell ref="A1:P1"/><mergeCell ref="A2:P2"/></mergeCells>""")
        sheetBuilder.append("""<pageMargins left="0.5" right="0.5" top="0.6" bottom="0.6" header="0.3" footer="0.3"/>""")
        if (embeddedPics.isNotEmpty()) {
            sheetBuilder.append("""<drawing r:id="rId1"/>""")
        }
        sheetBuilder.append("</worksheet>")

        // Write ZIP Archive
        ZipOutputStream(outputStream).use { zip ->
            fun putText(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            putText("[Content_Types].xml", buildContentTypesXml(hasDrawing = embeddedPics.isNotEmpty()))
            putText("_rels/.rels", buildRootRelsXml())
            putText("xl/workbook.xml", buildWorkbookXml())
            putText("xl/_rels/workbook.xml.rels", buildWorkbookRelsXml())
            putText("xl/styles.xml", buildStylesXml())
            putText("xl/sharedStrings.xml", buildSharedStringsXml(sharedStrings))
            putText("xl/worksheets/sheet1.xml", sheetBuilder.toString())

            if (embeddedPics.isNotEmpty()) {
                putText("xl/worksheets/_rels/sheet1.xml.rels", buildSheetRelsXml())

                val drawingRels = StringBuilder()
                drawingRels.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                drawingRels.append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")

                val drawingXml = StringBuilder()
                drawingXml.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                drawingXml.append(
                    """<xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">"""
                )

                embeddedPics.forEachIndexed { i, pic ->
                    val rId = "rId${i + 1}"
                    val picId = i + 1
                    drawingRels.append(
                        """<Relationship Id="$rId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/${pic.mediaName}"/>"""
                    )

                    val offset = 55_000L
                    val toColOff = offset + pic.widthEmu
                    val toRowOff = offset + pic.heightEmu
                    drawingXml.append(
                        """<xdr:twoCellAnchor editAs="oneCell">
                            <xdr:from><xdr:col>${pic.col0}</xdr:col><xdr:colOff>$offset</xdr:colOff><xdr:row>${pic.row0}</xdr:row><xdr:rowOff>$offset</xdr:rowOff></xdr:from>
                            <xdr:to><xdr:col>${pic.col0}</xdr:col><xdr:colOff>$toColOff</xdr:colOff><xdr:row>${pic.row0}</xdr:row><xdr:rowOff>$toRowOff</xdr:rowOff></xdr:to>
                            <xdr:pic>
                                <xdr:nvPicPr>
                                    <xdr:cNvPr id="$picId" name="DefectPhoto$picId"/>
                                    <xdr:cNvPicPr><a:picLocks noChangeAspect="1"/></xdr:cNvPicPr>
                                </xdr:nvPicPr>
                                <xdr:blipFill>
                                    <a:blip r:embed="$rId"/>
                                    <a:stretch><a:fillRect/></a:stretch>
                                </xdr:blipFill>
                                <xdr:spPr>
                                    <a:xfrm><a:off x="0" y="0"/><a:ext cx="${pic.widthEmu}" cy="${pic.heightEmu}"/></a:xfrm>
                                    <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
                                </xdr:spPr>
                            </xdr:pic>
                            <xdr:clientData/>
                        </xdr:twoCellAnchor>""".trimIndent()
                    )

                    zip.putNextEntry(ZipEntry("xl/media/${pic.mediaName}"))
                    zip.write(pic.bytes)
                    zip.closeEntry()
                }

                drawingRels.append("</Relationships>")
                drawingXml.append("</xdr:wsDr>")

                putText("xl/drawings/_rels/drawing1.xml.rels", drawingRels.toString())
                putText("xl/drawings/drawing1.xml", drawingXml.toString())
            }
        }

        return embeddedPics.size
    }

    suspend fun parseImportFromUri(uri: Uri, displayName: String): ExcelImportPreview = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            parseWorkbookStream(stream, displayName)
        } ?: throw IllegalStateException("Tidak dapat membaca file Excel yang dipilih.")
    }

    fun parseWorkbookStream(inputStream: InputStream, fileName: String): ExcelImportPreview {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normalized = entry.name.trimStart('/')
                    entries[normalized] = zip.readBytes()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        if (!entries.containsKey("xl/workbook.xml")) {
            throw IllegalArgumentException("File bukan format MS Excel (.xlsx) yang valid.")
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()

        // Locate first worksheet path
        val workbookRels = entries["xl/_rels/workbook.xml.rels"]?.let { parseRels(it) } ?: emptyMap()
        val firstSheetRelId = parseFirstSheetRelId(entries["xl/workbook.xml"]!!)
        val sheetRelTarget = firstSheetRelId?.let { workbookRels[it] } ?: "worksheets/sheet1.xml"
        val sheetPath = resolveZipPath("xl/", sheetRelTarget)
        val sheetBytes = entries[sheetPath]
            ?: entries["xl/worksheets/sheet1.xml"]
            ?: throw IllegalArgumentException("Worksheet tidak ditemukan dalam file Excel.")

        // Parse rows: Map<row0Based, Map<col0Based, String>>
        val rowsMap = parseSheetRows(sheetBytes, sharedStrings)

        // Parse embedded drawing photos mapped to (row0Based, col0Based)
        val sheetRelsPath = sheetPath.substringBeforeLast('/') + "/_rels/" + sheetPath.substringAfterLast('/') + ".rels"
        val sheetRels = entries[sheetRelsPath]?.let { parseRelsByType(it) } ?: emptyList()
        val drawingTarget = sheetRels.firstOrNull { it.type.endsWith("/drawing") }?.target
        val imagesByRowCol = mutableMapOf<Pair<Int, Int>, ByteArray>()

        if (drawingTarget != null) {
            val drawingPath = resolveZipPath(sheetPath.substringBeforeLast('/') + "/", drawingTarget)
            val drawingRelsPath = drawingPath.substringBeforeLast('/') + "/_rels/" + drawingPath.substringAfterLast('/') + ".rels"
            val drawingRels = entries[drawingRelsPath]?.let { parseRels(it) } ?: emptyMap()
            val drawingBytes = entries[drawingPath]
            if (drawingBytes != null) {
                val anchors = parseDrawingAnchors(drawingBytes)
                for (anchor in anchors) {
                    val mediaTarget = drawingRels[anchor.embedRelId] ?: continue
                    val mediaPath = resolveZipPath(drawingPath.substringBeforeLast('/') + "/", mediaTarget)
                    val mediaBytes = entries[mediaPath] ?: continue
                    imagesByRowCol[anchor.row0 to anchor.col0] = mediaBytes
                }
            }
        }

        // Detect header row (scan first 12 rows)
        val sortedRowIndices = rowsMap.keys.sorted()
        var headerRow0 = -1
        var colMap = ColumnMapping()

        for (r0 in sortedRowIndices.take(12)) {
            val rowCells = rowsMap[r0] ?: continue
            val candidate = detectColumns(rowCells)
            if (candidate.score >= 2) {
                headerRow0 = r0
                colMap = candidate
                break
            }
        }

        val dataStartRow0 = if (headerRow0 >= 0) headerRow0 + 1 else 0
        val drafts = mutableListOf<ImportedDefectDraft>()
        var totalPhotos = 0
        var autoSeq = 1

        for (r0 in sortedRowIndices) {
            if (r0 < dataStartRow0) continue
            val cells = rowsMap[r0] ?: emptyMap()

            // Collect images on this row
            val rowImages = imagesByRowCol.entries
                .filter { it.key.first == r0 }
                .sortedBy { it.key.second }

            val room = colMap.roomCol?.let { cells[it] }?.trim().orEmpty()
            val desc = colMap.descCol?.let { cells[it] }?.trim().orEmpty()
            val codeRaw = colMap.codeCol?.let { cells[it] }?.trim().orEmpty()

            // Skip completely empty rows without text or images
            val hasMeaningfulText = room.isNotBlank() || desc.isNotBlank() || codeRaw.isNotBlank()
            if (!hasMeaningfulText && rowImages.isEmpty()) continue
            // Skip footer/summary rows if no room & no description & no images
            if (room.isBlank() && desc.isBlank() && rowImages.isEmpty()) continue

            val beforeBytes: ByteArray?
            val afterBytes: ByteArray?

            if (colMap.beforePhotoCol != null || colMap.afterPhotoCol != null) {
                val directBefore = colMap.beforePhotoCol?.let { imagesByRowCol[r0 to it] }
                val directAfter = colMap.afterPhotoCol?.let { imagesByRowCol[r0 to it] }
                if (directBefore != null || directAfter != null) {
                    beforeBytes = directBefore
                    afterBytes = directAfter
                } else {
                    beforeBytes = rowImages.getOrNull(0)?.value
                    afterBytes = rowImages.getOrNull(1)?.value
                }
            } else {
                beforeBytes = rowImages.getOrNull(0)?.value
                afterBytes = rowImages.getOrNull(1)?.value
            }

            if (beforeBytes != null) totalPhotos++
            if (afterBytes != null) totalPhotos++

            val code = codeRaw.takeIf { it.isNotBlank() && it != "-" }
                ?: String.format(Locale.US, "BDH-%03d", autoSeq)
            autoSeq++

            val createdAt = colMap.dateCol?.let { parseFlexibleDate(cells[it]) } ?: System.currentTimeMillis()
            val resolvedAt = colMap.resolvedDateCol?.let { parseFlexibleDate(cells[it]) }

            drafts.add(
                ImportedDefectDraft(
                    defectCode = code,
                    roomOrArea = room.ifBlank { "Area Umum" },
                    floorOrZone = colMap.floorCol?.let { cells[it] }?.trim()?.takeUnless { it == "-" }.orEmpty(),
                    department = DefectDepartment.fromString(colMap.deptCol?.let { cells[it] }).label,
                    category = colMap.categoryCol?.let { cells[it] }?.trim()?.takeUnless { it.isBlank() || it == "-" }
                        ?: DefectCategoryPresets.items.first(),
                    description = desc.ifBlank { "Temuan hasil impor Excel" },
                    priority = DefectPriority.fromString(colMap.priorityCol?.let { cells[it] }).label,
                    status = DefectStatus.fromString(colMap.statusCol?.let { cells[it] }).label,
                    reportedBy = colMap.reporterCol?.let { cells[it] }?.trim()?.takeUnless { it == "-" }.orEmpty(),
                    assignedPic = colMap.picCol?.let { cells[it] }?.trim()?.takeUnless { it == "-" }.orEmpty(),
                    actionTaken = colMap.actionCol?.let { cells[it] }?.trim()?.takeUnless { it == "-" }.orEmpty(),
                    createdAt = createdAt,
                    resolvedAt = resolvedAt,
                    beforePhotoBytes = beforeBytes,
                    afterPhotoBytes = afterBytes
                )
            )
        }

        return ExcelImportPreview(
            fileName = fileName,
            drafts = drafts,
            photoCount = totalPhotos
        )
    }

    suspend fun materializeDrafts(drafts: List<ImportedDefectDraft>): List<HotelDefectEntity> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        drafts.map { draft ->
            val beforePath = draft.beforePhotoBytes?.let { bytes ->
                photoManager.saveRawImageBytes(bytes, "imp_before")
            }
            val afterPath = draft.afterPhotoBytes?.let { bytes ->
                photoManager.saveRawImageBytes(bytes, "imp_after")
            }
            HotelDefectEntity(
                defectCode = draft.defectCode,
                roomOrArea = draft.roomOrArea,
                floorOrZone = draft.floorOrZone,
                department = draft.department,
                category = draft.category,
                description = draft.description,
                priority = draft.priority,
                status = draft.status,
                reportedBy = draft.reportedBy,
                assignedPic = draft.assignedPic,
                actionTaken = draft.actionTaken,
                beforePhotoPath = beforePath,
                afterPhotoPath = afterPath,
                createdAt = draft.createdAt,
                updatedAt = now,
                resolvedAt = draft.resolvedAt
            )
        }
    }

    private data class ColumnMapping(
        val codeCol: Int? = null,
        val dateCol: Int? = null,
        val roomCol: Int? = null,
        val floorCol: Int? = null,
        val deptCol: Int? = null,
        val categoryCol: Int? = null,
        val descCol: Int? = null,
        val priorityCol: Int? = null,
        val statusCol: Int? = null,
        val reporterCol: Int? = null,
        val picCol: Int? = null,
        val actionCol: Int? = null,
        val beforePhotoCol: Int? = null,
        val afterPhotoCol: Int? = null,
        val resolvedDateCol: Int? = null,
        val score: Int = 0
    )

    private fun detectColumns(cells: Map<Int, String>): ColumnMapping {
        var codeCol: Int? = null
        var dateCol: Int? = null
        var roomCol: Int? = null
        var floorCol: Int? = null
        var deptCol: Int? = null
        var categoryCol: Int? = null
        var descCol: Int? = null
        var priorityCol: Int? = null
        var statusCol: Int? = null
        var reporterCol: Int? = null
        var picCol: Int? = null
        var actionCol: Int? = null
        var beforePhotoCol: Int? = null
        var afterPhotoCol: Int? = null
        var resolvedDateCol: Int? = null
        var score = 0

        for ((col, raw) in cells) {
            val h = raw.trim().lowercase(Locale.getDefault())
            if (h.isBlank()) continue
            when {
                h.contains("kode") || h == "code" || h == "id" -> { codeCol = col; score++ }
                h.contains("selesai") || h.contains("resolved") -> { resolvedDateCol = col; score++ }
                h.contains("tanggal") || h.contains("date") || h.contains("tgl") -> { dateCol = col; score++ }
                h.contains("lokasi") || h.contains("kamar") || h.contains("room") || h.contains("area") || h.contains("location") -> { roomCol = col; score++ }
                h.contains("lantai") || h.contains("floor") || h.contains("zona") || h.contains("zone") -> { floorCol = col; score++ }
                h.contains("departemen") || h.contains("dept") || h.contains("divisi") -> { deptCol = col; score++ }
                h.contains("kategori") || h.contains("category") || h.contains("jenis") -> { categoryCol = col; score++ }
                h.contains("deskripsi") || h.contains("kerusakan") || h.contains("defect") || h.contains("masalah") || h.contains("issue") || h.contains("temuan") && !h.contains("foto") -> { descCol = col; score++ }
                h.contains("priorit") || h.contains("urgency") -> { priorityCol = col; score++ }
                h == "status" || h.contains("progress") -> { statusCol = col; score++ }
                h.contains("pelapor") || h.contains("report") || h.contains("inspector") -> { reporterCol = col; score++ }
                h.contains("pic") || h.contains("teknisi") || h.contains("assigned") -> { picCol = col; score++ }
                h.contains("tindakan") || h.contains("catatan") || h.contains("action") || h.contains("remark") || h.contains("note") -> { actionCol = col; score++ }
                (h.contains("foto") || h.contains("photo") || h.contains("gambar")) && (h.contains("after") || h.contains("sesudah") || h.contains("perbaikan")) -> { afterPhotoCol = col; score++ }
                h.contains("foto") || h.contains("photo") || h.contains("gambar") -> {
                    if (beforePhotoCol == null) beforePhotoCol = col else afterPhotoCol = col
                    score++
                }
            }
        }

        // Fallback positional guesses if unmapped
        if (roomCol == null && descCol == null && cells.size >= 2) {
            // Try common 2+ column layout without exact header keywords
        }

        return ColumnMapping(
            codeCol = codeCol,
            dateCol = dateCol,
            roomCol = roomCol,
            floorCol = floorCol,
            deptCol = deptCol,
            categoryCol = categoryCol,
            descCol = descCol,
            priorityCol = priorityCol,
            statusCol = statusCol,
            reporterCol = reporterCol,
            picCol = picCol,
            actionCol = actionCol,
            beforePhotoCol = beforePhotoCol,
            afterPhotoCol = afterPhotoCol,
            resolvedDateCol = resolvedDateCol,
            score = score
        )
    }

    private fun parseFlexibleDate(raw: String?): Long? {
        val text = raw?.trim().orEmpty()
        if (text.isBlank() || text == "-") return null

        // Check Excel serial date number
        val serial = text.toDoubleOrNull()
        if (serial != null && serial > 25000.0 && serial < 90000.0) {
            val excelEpochMillis = -2209161600000L // 1899-12-30 UTC
            return excelEpochMillis + (serial * 86_400_000.0).toLong()
        }

        val patterns = listOf(
            "dd/MM/yyyy HH:mm",
            "dd-MM-yyyy HH:mm",
            "yyyy-MM-dd HH:mm",
            "dd/MM/yyyy",
            "dd-MM-yyyy",
            "yyyy-MM-dd"
        )
        for (p in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(p, Locale.getDefault()).parse(text)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var inSi = false
        var inT = false
        val currentSi = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.substringAfter(':')
                    if (name == "si") {
                        inSi = true
                        currentSi.setLength(0)
                    } else if (inSi && name == "t") {
                        inT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi && inT) {
                        currentSi.append(parser.text ?: "")
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.substringAfter(':')
                    if (name == "t") {
                        inT = false
                    } else if (name == "si") {
                        inSi = false
                        result.add(currentSi.toString())
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private data class RelInfo(val id: String, val type: String, val target: String)

    private fun parseRels(bytes: ByteArray): Map<String, String> {
        return parseRelsByType(bytes).associate { it.id to it.target }
    }

    private fun parseRelsByType(bytes: ByteArray): List<RelInfo> {
        val list = mutableListOf<RelInfo>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':') == "Relationship") {
                val id = parser.getAttributeValue(null, "Id") ?: ""
                val type = parser.getAttributeValue(null, "Type") ?: ""
                val target = parser.getAttributeValue(null, "Target") ?: ""
                if (id.isNotBlank() && target.isNotBlank()) {
                    list.add(RelInfo(id, type, target))
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseFirstSheetRelId(bytes: ByteArray): String? {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':') == "sheet") {
                val rId = parser.getAttributeValue(null, "r:id")
                    ?: parser.getAttributeValue(null, "id")
                if (!rId.isNullOrBlank()) return rId
            }
            event = parser.next()
        }
        return null
    }

    private fun parseSheetRows(bytes: ByteArray, sharedStrings: List<String>): Map<Int, Map<Int, String>> {
        val rows = mutableMapOf<Int, MutableMap<Int, String>>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var currentRow0 = -1
        var currentCol0 = -1
        var currentType = ""
        var inV = false
        var inT = false
        val textBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.substringAfter(':')
                    when (name) {
                        "row" -> {
                            val rAttr = parser.getAttributeValue(null, "r")?.toIntOrNull()
                            currentRow0 = if (rAttr != null) rAttr - 1 else (currentRow0 + 1)
                        }
                        "c" -> {
                            val ref = parser.getAttributeValue(null, "r")
                            currentCol0 = if (!ref.isNullOrBlank()) colIndexFromRef(ref) else (currentCol0 + 1)
                            currentType = parser.getAttributeValue(null, "t") ?: ""
                            textBuf.setLength(0)
                        }
                        "v" -> inV = true
                        "t" -> inT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inV || inT) {
                        textBuf.append(parser.text ?: "")
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.substringAfter(':')
                    when (name) {
                        "v" -> inV = false
                        "t" -> inT = false
                        "c" -> {
                            val rawVal = textBuf.toString()
                            val resolved = when (currentType) {
                                "s" -> rawVal.toIntOrNull()?.let { idx -> sharedStrings.getOrNull(idx) } ?: ""
                                else -> rawVal
                            }
                            if (currentRow0 >= 0 && currentCol0 >= 0 && resolved.isNotBlank()) {
                                rows.getOrPut(currentRow0) { mutableMapOf() }[currentCol0] = resolved
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private data class DrawingAnchor(val row0: Int, val col0: Int, val embedRelId: String)

    private fun parseDrawingAnchors(bytes: ByteArray): List<DrawingAnchor> {
        val list = mutableListOf<DrawingAnchor>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var inAnchor = false
        var inFrom = false
        var currentTag = ""
        var fromCol = -1
        var fromRow = -1
        var embedId = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.substringAfter(':')
                    when (name) {
                        "twoCellAnchor", "oneCellAnchor" -> {
                            inAnchor = true
                            fromCol = -1
                            fromRow = -1
                            embedId = ""
                        }
                        "from" -> if (inAnchor) inFrom = true
                        "col", "row" -> if (inFrom) currentTag = name
                        "blip" -> if (inAnchor) {
                            embedId = parser.getAttributeValue(null, "r:embed")
                                ?: parser.getAttributeValue(null, "embed")
                                ?: ""
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inFrom) {
                        val txt = parser.text?.trim().orEmpty()
                        if (currentTag == "col") fromCol = txt.toIntOrNull() ?: fromCol
                        if (currentTag == "row") fromRow = txt.toIntOrNull() ?: fromRow
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.substringAfter(':')
                    when (name) {
                        "col", "row" -> currentTag = ""
                        "from" -> inFrom = false
                        "twoCellAnchor", "oneCellAnchor" -> {
                            if (inAnchor && fromRow >= 0 && fromCol >= 0 && embedId.isNotBlank()) {
                                list.add(DrawingAnchor(fromRow, fromCol, embedId))
                            }
                            inAnchor = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun resolveZipPath(baseDir: String, relativeTarget: String): String {
        if (relativeTarget.startsWith("/")) return relativeTarget.trimStart('/')
        val combined = (baseDir + relativeTarget).split("/")
        val stack = ArrayDeque<String>()
        for (part in combined) {
            when {
                part.isEmpty() || part == "." -> continue
                part == ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    private fun colIndexFromRef(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun colLetter(col0: Int): String {
        var n = col0 + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun readImageDimensions(bytes: ByteArray): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        return opts.outWidth to opts.outHeight
    }

    private fun fileStamp(): String {
        return SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }.format(Date())
    }

    private fun xmlEscape(text: String): String {
        val sb = StringBuilder(text.length)
        for (c in text) {
            when (c) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> if (c.code >= 0x20 || c == '\n' || c == '\r' || c == '\t') sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun buildContentTypesXml(hasDrawing: Boolean): String {
        val drawingOverride = if (hasDrawing) {
            """<Override PartName="/xl/drawings/drawing1.xml" ContentType="application/vnd.openxmlformats-officedocument.drawing+xml"/>"""
        } else ""
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
    <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
    <Default Extension="xml" ContentType="application/xml"/>
    <Default Extension="jpg" ContentType="image/jpeg"/>
    <Default Extension="jpeg" ContentType="image/jpeg"/>
    <Default Extension="png" ContentType="image/png"/>
    <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
    <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
    <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
    <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
    $drawingOverride
</Types>""".trimIndent()
    }

    private fun buildRootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""".trimIndent()

    private fun buildWorkbookXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
    <sheets>
        <sheet name="Defect List" sheetId="1" r:id="rId1"/>
    </sheets>
</workbook>""".trimIndent()

    private fun buildWorkbookRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
    <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
    <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
</Relationships>""".trimIndent()

    private fun buildSheetRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing" Target="../drawings/drawing1.xml"/>
</Relationships>""".trimIndent()

    private fun buildSharedStringsXml(strings: List<String>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${strings.size}" uniqueCount="${strings.size}">""")
        for (s in strings) {
            sb.append("""<si><t xml:space="preserve">${xmlEscape(s)}</t></si>""")
        }
        sb.append("</sst>")
        return sb.toString()
    }

    private fun buildStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
    <fonts count="10">
        <font><sz val="10"/><color rgb="FF171C21"/><name val="Calibri"/></font>
        <font><b/><sz val="13"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
        <font><i/><sz val="10"/><color rgb="FF545C66"/><name val="Calibri"/></font>
        <font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
        <font><b/><sz val="10"/><color rgb="FFB42318"/><name val="Calibri"/></font>
        <font><b/><sz val="10"/><color rgb="FFC43D0A"/><name val="Calibri"/></font>
        <font><b/><sz val="10"/><color rgb="FF9A5B00"/><name val="Calibri"/></font>
        <font><b/><sz val="10"/><color rgb="FF24527A"/><name val="Calibri"/></font>
        <font><b/><sz val="10"/><color rgb="FF156B34"/><name val="Calibri"/></font>
        <font><b/><sz val="10"/><color rgb="FF0F665D"/><name val="Calibri"/></font>
    </fonts>
    <fills count="12">
        <fill><patternFill patternType="none"/></fill>
        <fill><patternFill patternType="gray125"/></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FF102C41"/></patternFill></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FFF7F5F0"/></patternFill></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FFFDE8E8"/></patternFill></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FFFFEDE5"/></patternFill></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FFFEF3C7"/></patternFill></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FFE6EFF7"/></patternFill></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FFFEE4E2"/></patternFill></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FFFEF0C7"/></patternFill></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FFDCFCE7"/></patternFill></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FFCCFBF1"/></patternFill></fill>
    </fills>
    <borders count="2">
        <border><left/><right/><top/><bottom/><diagonal/></border>
        <border>
            <left style="thin"><color rgb="FFD9D6CE"/></left>
            <right style="thin"><color rgb="FFD9D6CE"/></right>
            <top style="thin"><color rgb="FFD9D6CE"/></top>
            <bottom style="thin"><color rgb="FFD9D6CE"/></bottom>
            <diagonal/>
        </border>
    </borders>
    <cellStyleXfs count="1">
        <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
    </cellStyleXfs>
    <cellXfs count="14">
        <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
        <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
        <xf numFmtId="0" fontId="2" fillId="3" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
        <xf numFmtId="0" fontId="3" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
        <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
        <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
        <xf numFmtId="0" fontId="4" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
        <xf numFmtId="0" fontId="5" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
        <xf numFmtId="0" fontId="6" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
        <xf numFmtId="0" fontId="7" fillId="7" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
        <xf numFmtId="0" fontId="4" fillId="8" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
        <xf numFmtId="0" fontId="6" fillId="9" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
        <xf numFmtId="0" fontId="8" fillId="10" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
        <xf numFmtId="0" fontId="9" fillId="11" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    </cellXfs>
</styleSheet>""".trimIndent()
}
