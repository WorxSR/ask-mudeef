package com.example.data.util

import com.example.data.model.CatalogImportCandidate
import com.example.data.model.CatalogImportParseResult
import com.example.data.model.CatalogImportSource
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.DuplicateResolution
import com.example.data.model.TenantProductDraft
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToLong

object CatalogImportParser {

    fun parseFromFileBytes(
        bytes: ByteArray,
        fileName: String,
        existingItems: List<CatalogItem> = emptyList(),
        duplicateResolution: DuplicateResolution = DuplicateResolution.SKIP,
        preferArabic: Boolean = true,
    ): CatalogImportParseResult {
        val cleanName = fileName.trim().ifBlank { "catalog_import" }
        val lower = cleanName.lowercase(Locale.US)

        if (bytes.isEmpty()) {
            return CatalogImportParseResult(
                source = CatalogImportSource.FILE_UPLOAD,
                sourceLabel = cleanName,
                errors = listOf(if (preferArabic) "الملف فارغ ولا يحتوي على بيانات." else "The selected file is empty."),
            )
        }

        // ZIP / XLSX signature: PK\x03\x04
        val isZipSignature = bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()

        // Legacy binary .xls (OLE2 Compound File) signature: D0 CF 11 E0
        val isLegacyBinaryXls = bytes.size >= 4 &&
            bytes[0] == 0xD0.toByte() &&
            bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() &&
            bytes[3] == 0xE0.toByte()

        if (isZipSignature || lower.endsWith(".xlsx")) {
            return parseXlsx(
                bytes = bytes,
                sourceLabel = cleanName,
                existingItems = existingItems,
                duplicateResolution = duplicateResolution,
                preferArabic = preferArabic,
            )
        }

        if (isLegacyBinaryXls) {
            return CatalogImportParseResult(
                source = CatalogImportSource.FILE_UPLOAD,
                sourceLabel = cleanName,
                detectedFormat = "XLS (Binary)",
                errors = listOf(
                    if (preferArabic) {
                        "ملف Excel بالصيغة الثنائية القديمة (.xls) غير مدعوم مباشرة؛ يرجى حفظه بصيغة .xlsx أو .csv من Excel وإعادة الرفع."
                    } else {
                        "Legacy binary .xls is not supported directly; please Save As .xlsx or .csv and re-upload."
                    },
                ),
            )
        }

        val text = decodeUtf8WithBomStrip(bytes)
        if (lower.endsWith(".xls") && text.contains("<Row", ignoreCase = true) && text.contains("<Cell", ignoreCase = true)) {
            return parseSpreadsheetMlXml(
                xmlText = text,
                sourceLabel = cleanName,
                existingItems = existingItems,
                duplicateResolution = duplicateResolution,
                preferArabic = preferArabic,
            )
        }

        return parseAutoText(
            rawText = text,
            source = CatalogImportSource.FILE_UPLOAD,
            sourceLabel = cleanName,
            existingItems = existingItems,
            duplicateResolution = duplicateResolution,
            preferArabic = preferArabic,
        )
    }

    fun parseAutoText(
        rawText: String,
        source: CatalogImportSource = CatalogImportSource.PASTE_TEXT,
        sourceLabel: String = "Text",
        existingItems: List<CatalogItem> = emptyList(),
        duplicateResolution: DuplicateResolution = DuplicateResolution.SKIP,
        preferArabic: Boolean = true,
    ): CatalogImportParseResult {
        val cleaned = rawText.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) {
            return CatalogImportParseResult(
                source = source,
                sourceLabel = sourceLabel,
                errors = listOf(if (preferArabic) "لا توجد بيانات لقراءتها." else "No data found to parse."),
            )
        }

        return if (cleaned.startsWith("[") || cleaned.startsWith("{")) {
            parseJson(
                jsonText = cleaned,
                source = source,
                sourceLabel = sourceLabel,
                existingItems = existingItems,
                duplicateResolution = duplicateResolution,
                preferArabic = preferArabic,
            )
        } else {
            parseCsvOrTsv(
                csvText = cleaned,
                source = source,
                sourceLabel = sourceLabel,
                existingItems = existingItems,
                duplicateResolution = duplicateResolution,
                preferArabic = preferArabic,
            )
        }
    }

    fun parseJson(
        jsonText: String,
        source: CatalogImportSource = CatalogImportSource.PASTE_TEXT,
        sourceLabel: String = "JSON",
        existingItems: List<CatalogItem> = emptyList(),
        duplicateResolution: DuplicateResolution = DuplicateResolution.SKIP,
        preferArabic: Boolean = true,
    ): CatalogImportParseResult {
        val raw = jsonText.removePrefix("\uFEFF").trim()
        val extraction = extractJsonRecords(raw)
        if (extraction == null) {
            return CatalogImportParseResult(
                source = source,
                sourceLabel = sourceLabel,
                detectedFormat = "JSON",
                errors = listOf(
                    if (preferArabic) {
                        "تعذر قراءة JSON كمصفوفة منتجات أو مجموعات (تأكد من وجود [...] أو groups / categories / items / products / offers)."
                    } else {
                        "Could not find products or groups in JSON (expected [...] or groups / categories / items / products / offers)."
                    },
                ),
            )
        }

        val parsedDrafts = mutableListOf<Pair<Int, TenantProductDraft>>()
        val errors = mutableListOf<String>()

        extraction.records.forEachIndexed { idx, map ->
            val result = mapRecordToDraft(
                map = map,
                rowNumber = idx + 1,
                preferArabic = preferArabic,
                sourceLabel = sourceLabel,
                defaultBusinessTypeHint = extraction.detectedBusinessType,
            )
            result.fold(
                onSuccess = { parsedDrafts += (idx + 1) to it },
                onFailure = { err -> errors += err.message ?: "Row #${idx + 1} error" },
            )
        }

        val candidates = buildDeduplicatedCandidates(
            numberedDrafts = parsedDrafts,
            existingItems = existingItems,
            duplicateResolution = duplicateResolution,
        )
        val uniqueCandidates = candidates.filterNot { it.duplicateWithinBatch }
        val distinctCategories = uniqueCandidates.mapNotNull { cand ->
            cand.draft.category.trim().takeIf { it.isNotBlank() }?.let(::normalizeKey)
        }.distinct().size
        val offerCount = uniqueCandidates.count {
            val disc = it.draft.discountedPrice
            disc != null && disc > 0.0 && disc < it.draft.price
        }

        return CatalogImportParseResult(
            source = source,
            sourceLabel = sourceLabel,
            candidates = candidates,
            errors = errors,
            totalRowsRead = extraction.records.size,
            detectedFormat = "JSON",
            categoryCount = maxOf(distinctCategories, extraction.groupDescriptions.size),
            offerCount = offerCount,
            groupDescriptions = extraction.groupDescriptions,
            detectedBusinessType = extraction.detectedBusinessType,
        )
    }

    fun parseCsvOrTsv(
        csvText: String,
        source: CatalogImportSource = CatalogImportSource.PASTE_TEXT,
        sourceLabel: String = "CSV",
        existingItems: List<CatalogItem> = emptyList(),
        duplicateResolution: DuplicateResolution = DuplicateResolution.SKIP,
        preferArabic: Boolean = true,
    ): CatalogImportParseResult {
        val cleaned = csvText.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) {
            return CatalogImportParseResult(source = source, sourceLabel = sourceLabel, detectedFormat = "CSV")
        }

        val firstLine = cleaned.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val delimiter = detectDelimiter(firstLine)
        val table = parseDelimitedTable(cleaned, delimiter)
        val formatLabel = when (delimiter) {
            '\t' -> "TSV"
            ';' -> "CSV (;)"
            else -> "CSV"
        }
        return parseTableRows(
            rows = table,
            source = source,
            sourceLabel = sourceLabel,
            detectedFormat = formatLabel,
            existingItems = existingItems,
            duplicateResolution = duplicateResolution,
            preferArabic = preferArabic,
        )
    }

    fun parseXlsx(
        bytes: ByteArray,
        sourceLabel: String = "Excel (.xlsx)",
        existingItems: List<CatalogItem> = emptyList(),
        duplicateResolution: DuplicateResolution = DuplicateResolution.SKIP,
        preferArabic: Boolean = true,
    ): CatalogImportParseResult {
        return try {
            var sharedStringsXml: ByteArray? = null
            var sheetXml: ByteArray? = null
            var firstSheetName: String? = null

            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val name = entry.name.lowercase(Locale.US)
                    if (!entry.isDirectory) {
                        when {
                            name == "xl/sharedstrings.xml" -> sharedStringsXml = zis.readBytes()
                            name == "xl/worksheets/sheet1.xml" -> {
                                sheetXml = zis.readBytes()
                                firstSheetName = name
                            }
                            sheetXml == null && name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml") -> {
                                if (firstSheetName == null || name < firstSheetName!!) {
                                    sheetXml = zis.readBytes()
                                    firstSheetName = name
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }

            val worksheetBytes = sheetXml
                ?: return CatalogImportParseResult(
                    source = CatalogImportSource.FILE_UPLOAD,
                    sourceLabel = sourceLabel,
                    detectedFormat = "Excel (.xlsx)",
                    errors = listOf(
                        if (preferArabic) "لم يتم العثور على ورقة بيانات داخل ملف Excel." else "No worksheet found inside .xlsx archive.",
                    ),
                )

            val sharedStrings = sharedStringsXml?.let { parseSharedStringsXml(it) }.orEmpty()
            val rows = parseWorksheetXml(worksheetBytes, sharedStrings)
            parseTableRows(
                rows = rows,
                source = CatalogImportSource.FILE_UPLOAD,
                sourceLabel = sourceLabel,
                detectedFormat = "Excel (.xlsx)",
                existingItems = existingItems,
                duplicateResolution = duplicateResolution,
                preferArabic = preferArabic,
            )
        } catch (e: Exception) {
            CatalogImportParseResult(
                source = CatalogImportSource.FILE_UPLOAD,
                sourceLabel = sourceLabel,
                detectedFormat = "Excel (.xlsx)",
                errors = listOf(
                    e.message ?: if (preferArabic) "تعذر قراءة ملف Excel." else "Failed to parse Excel (.xlsx) file.",
                ),
            )
        }
    }

    private fun parseSpreadsheetMlXml(
        xmlText: String,
        sourceLabel: String,
        existingItems: List<CatalogItem>,
        duplicateResolution: DuplicateResolution,
        preferArabic: Boolean,
    ): CatalogImportParseResult {
        return try {
            val doc = safeDocumentBuilder().parse(ByteArrayInputStream(xmlText.toByteArray(StandardCharsets.UTF_8)))
            val rowNodes = doc.getElementsByTagName("Row")
            val rows = mutableListOf<List<String>>()
            for (r in 0 until rowNodes.length) {
                val rowEl = rowNodes.item(r) as? Element ?: continue
                val cells = mutableListOf<String>()
                var colIdx = 0
                val children = rowEl.childNodes
                for (c in 0 until children.length) {
                    val cellEl = children.item(c) as? Element ?: continue
                    if (cellEl.localName != "Cell" && cellEl.tagName != "Cell") continue
                    val idxAttr = cellEl.getAttribute("ss:Index").toIntOrNull()
                    if (idxAttr != null && idxAttr > colIdx + 1) {
                        repeat(idxAttr - 1 - colIdx) { cells += "" }
                        colIdx = idxAttr - 1
                    }
                    val dataNodes = cellEl.getElementsByTagName("Data")
                    val valStr = if (dataNodes.length > 0) dataNodes.item(0)?.textContent?.trim().orEmpty() else ""
                    cells += valStr
                    colIdx += 1
                }
                if (cells.any { it.isNotBlank() }) rows += cells
            }
            parseTableRows(
                rows = rows,
                source = CatalogImportSource.FILE_UPLOAD,
                sourceLabel = sourceLabel,
                detectedFormat = "Excel XML",
                existingItems = existingItems,
                duplicateResolution = duplicateResolution,
                preferArabic = preferArabic,
            )
        } catch (e: Exception) {
            CatalogImportParseResult(
                source = CatalogImportSource.FILE_UPLOAD,
                sourceLabel = sourceLabel,
                detectedFormat = "Excel XML",
                errors = listOf(e.message ?: "Failed to parse Excel XML"),
            )
        }
    }

    fun buildDeduplicatedCandidates(
        numberedDrafts: List<Pair<Int, TenantProductDraft>>,
        existingItems: List<CatalogItem>,
        duplicateResolution: DuplicateResolution,
    ): List<CatalogImportCandidate> {
        val seenBatchSkus = mutableSetOf<String>()
        val seenBatchNames = mutableSetOf<String>()
        val result = mutableListOf<CatalogImportCandidate>()

        numberedDrafts.forEach { (rowNum, draft) ->
            val skuKey = normalizeKey(draft.externalSku)
            val arKey = normalizeKey(draft.nameAr)
            val enKey = normalizeKey(draft.nameEn)

            val isBatchDup = (skuKey.isNotBlank() && skuKey in seenBatchSkus) ||
                (arKey.isNotBlank() && arKey in seenBatchNames) ||
                (enKey.isNotBlank() && enKey in seenBatchNames)

            if (isBatchDup) {
                // Skip exact/intra-file duplicates silently after marking? Keep visible unchecked duplicate warning
                result += CatalogImportCandidate(
                    id = UUID.randomUUID().toString(),
                    draft = draft,
                    matchedExistingItem = null,
                    duplicateWithinBatch = true,
                    selected = false,
                    sourceRowNumber = rowNum,
                )
                return@forEach
            }

            if (skuKey.isNotBlank()) seenBatchSkus += skuKey
            if (arKey.isNotBlank()) seenBatchNames += arKey
            if (enKey.isNotBlank()) seenBatchNames += enKey

            val matched = findExistingMatch(draft, existingItems)
            val defaultSelected = if (matched != null) {
                duplicateResolution == DuplicateResolution.UPDATE_EXISTING
            } else {
                true
            }
            result += CatalogImportCandidate(
                id = UUID.randomUUID().toString(),
                draft = draft,
                matchedExistingItem = matched,
                duplicateWithinBatch = false,
                selected = defaultSelected,
                sourceRowNumber = rowNum,
            )
        }
        return result
    }

    fun applyDuplicateResolution(
        candidates: List<CatalogImportCandidate>,
        resolution: DuplicateResolution,
    ): List<CatalogImportCandidate> = candidates.map { cand ->
        when {
            cand.duplicateWithinBatch -> cand.copy(selected = false)
            cand.isDuplicate -> cand.copy(selected = resolution == DuplicateResolution.UPDATE_EXISTING)
            else -> cand
        }
    }

    fun findExistingMatch(draft: TenantProductDraft, existingItems: List<CatalogItem>): CatalogItem? {
        val skuKey = normalizeKey(draft.externalSku)
        if (skuKey.isNotBlank()) {
            val bySku = existingItems.firstOrNull { normalizeKey(it.externalSku) == skuKey }
            if (bySku != null) return bySku
        }
        val arKey = normalizeKey(draft.nameAr)
        val enKey = normalizeKey(draft.nameEn)
        return existingItems.firstOrNull { item ->
            val itemAr = normalizeKey(item.nameAr)
            val itemEn = normalizeKey(item.name)
            (arKey.isNotBlank() && (itemAr == arKey || itemEn == arKey)) ||
                (enKey.isNotBlank() && (itemEn == enKey || itemAr == enKey))
        }
    }

    fun deduplicateCatalogItems(items: List<CatalogItem>): List<CatalogItem> {
        if (items.size <= 1) return items
        val result = mutableListOf<CatalogItem>()
        val indexByKey = HashMap<String, Int>(items.size * 3)

        fun richnessScore(item: CatalogItem): Int {
            var score = 0
            if (!item.imageUrl.isNullOrBlank()) score += 4
            if (item.category.isNotBlank()) score += 2
            if (item.description.isNotBlank()) score += 2
            if (item.discountedPrice != null && item.price != null && item.discountedPrice < item.price) score += 2
            if (item.externalSku.isNotBlank()) score += 2
            if (item.nameAr.isNotBlank() && item.name.isNotBlank()) score += 1
            return score
        }

        fun mergeItems(existing: CatalogItem, incoming: CatalogItem): CatalogItem {
            val primary = if (richnessScore(incoming) > richnessScore(existing)) incoming else existing
            val secondary = if (primary === incoming) existing else incoming
            return primary.copy(
                name = primary.name.ifBlank { secondary.name },
                nameAr = primary.nameAr.ifBlank { secondary.nameAr },
                category = primary.category.ifBlank { secondary.category },
                categoryId = primary.categoryId.ifBlank { secondary.categoryId },
                description = primary.description.ifBlank { secondary.description },
                price = primary.price ?: secondary.price,
                discountedPrice = primary.discountedPrice ?: secondary.discountedPrice,
                imageUrl = primary.imageUrl?.takeIf { it.isNotBlank() } ?: secondary.imageUrl,
                externalSku = primary.externalSku.ifBlank { secondary.externalSku },
                stockLabel = primary.stockLabel.ifBlank { secondary.stockLabel },
                storeId = primary.storeId.ifBlank { secondary.storeId },
                parentName = primary.parentName.ifBlank { secondary.parentName },
                updatedAt = maxOf(existing.updatedAt, incoming.updatedAt),
            )
        }

        items.forEach { item ->
            val storeScope = normalizeKey(item.storeId).ifBlank {
                normalizeKey(item.parentName).ifBlank { "default" }
            }
            val skuKey = normalizeKey(item.externalSku).takeIf { it.isNotBlank() }?.let { "$storeScope|sku:$it" }
            val arKey = normalizeKey(item.nameAr).takeIf { it.isNotBlank() }?.let { "$storeScope|name:$it" }
            val enKey = normalizeKey(item.name).takeIf { it.isNotBlank() }?.let { "$storeScope|name:$it" }
            val idKey = "id:${item.id}"

            val candidateKeys = listOfNotNull(idKey, skuKey, arKey, enKey)
            val matchedIndex = candidateKeys.firstNotNullOfOrNull { indexByKey[it] }
            if (matchedIndex != null) {
                val merged = mergeItems(result[matchedIndex], item)
                result[matchedIndex] = merged
                candidateKeys.forEach { indexByKey[it] = matchedIndex }
            } else {
                val newIdx = result.size
                result += item
                candidateKeys.forEach { indexByKey[it] = newIdx }
            }
        }
        return result
    }

    fun normalizeKey(raw: String?): String {
        val clean = raw.orEmpty().trim().lowercase(Locale.US)
        if (clean.isEmpty()) return ""
        return buildString {
            var lastWasSpace = false
            clean.forEach { ch ->
                val mapped = when (ch) {
                    'أ', 'إ', 'آ' -> 'ا'
                    'ة' -> 'ه'
                    'ى' -> 'ي'
                    else -> ch
                }
                if (mapped.isWhitespace()) {
                    if (!lastWasSpace && isNotEmpty()) {
                        append(' ')
                        lastWasSpace = true
                    }
                } else {
                    append(mapped)
                    lastWasSpace = false
                }
            }
        }.trim()
    }

    private fun parseTableRows(
        rows: List<List<String>>,
        source: CatalogImportSource,
        sourceLabel: String,
        detectedFormat: String,
        existingItems: List<CatalogItem>,
        duplicateResolution: DuplicateResolution,
        preferArabic: Boolean,
    ): CatalogImportParseResult {
        val nonEmptyRows = rows.filter { row -> row.any { it.isNotBlank() } }
        if (nonEmptyRows.isEmpty()) {
            return CatalogImportParseResult(
                source = source,
                sourceLabel = sourceLabel,
                detectedFormat = detectedFormat,
                errors = listOf(if (preferArabic) "الجدول فارغ." else "No non-empty rows found."),
            )
        }

        val firstRow = nonEmptyRows.first()
        val mappedHeaders = firstRow.map(::mapHeaderToCanonical)
        val hasHeaderRow = mappedHeaders.any { it != null }

        val dataRows = if (hasHeaderRow) nonEmptyRows.drop(1) else nonEmptyRows
        val startRowNum = if (hasHeaderRow) 2 else 1

        val parsedDrafts = mutableListOf<Pair<Int, TenantProductDraft>>()
        val errors = mutableListOf<String>()

        dataRows.forEachIndexed { idx, cells ->
            val rowMap = if (hasHeaderRow) {
                buildMap<String, Any?> {
                    cells.forEachIndexed { colIdx, value ->
                        val canonical = mappedHeaders.getOrNull(colIdx) ?: firstRow.getOrNull(colIdx)?.trim().orEmpty()
                        if (canonical.isNotBlank() && value.isNotBlank()) {
                            put(canonical, value.trim())
                        }
                    }
                }
            } else {
                // Positional fallback: name, price, category, sku, offer_price, stock, description, image_url
                buildMap<String, Any?> {
                    cells.getOrNull(0)?.trim()?.takeIf { it.isNotBlank() }?.let { first ->
                        if (first.any { ch -> ch in '\u0600'..'\u06FF' }) put("name_ar", first) else put("name_en", first)
                    }
                    cells.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { put("price", it) }
                    cells.getOrNull(2)?.trim()?.takeIf { it.isNotBlank() }?.let { put("category", it) }
                    cells.getOrNull(3)?.trim()?.takeIf { it.isNotBlank() }?.let { put("external_sku", it) }
                    cells.getOrNull(4)?.trim()?.takeIf { it.isNotBlank() }?.let { put("discounted_price", it) }
                    cells.getOrNull(5)?.trim()?.takeIf { it.isNotBlank() }?.let { put("stock", it) }
                    cells.getOrNull(6)?.trim()?.takeIf { it.isNotBlank() }?.let { put("description", it) }
                    cells.getOrNull(7)?.trim()?.takeIf { it.isNotBlank() }?.let { put("image_url", it) }
                }
            }

            mapRecordToDraft(
                map = rowMap,
                rowNumber = idx + startRowNum,
                preferArabic = preferArabic,
                sourceLabel = sourceLabel,
            ).fold(
                onSuccess = { parsedDrafts += (idx + startRowNum) to it },
                onFailure = { err -> errors += err.message ?: "Row #${idx + startRowNum} error" },
            )
        }

        val candidates = buildDeduplicatedCandidates(
            numberedDrafts = parsedDrafts,
            existingItems = existingItems,
            duplicateResolution = duplicateResolution,
        )
        val uniqueCandidates = candidates.filterNot { it.duplicateWithinBatch }
        val distinctCategories = uniqueCandidates.mapNotNull { cand ->
            cand.draft.category.trim().takeIf { it.isNotBlank() }?.let(::normalizeKey)
        }.distinct().size
        val offerCount = uniqueCandidates.count {
            val disc = it.draft.discountedPrice
            disc != null && disc > 0.0 && disc < it.draft.price
        }

        return CatalogImportParseResult(
            source = source,
            sourceLabel = sourceLabel,
            candidates = candidates,
            errors = errors,
            totalRowsRead = dataRows.size,
            detectedFormat = detectedFormat,
            categoryCount = distinctCategories,
            offerCount = offerCount,
        )
    }

    private fun mapHeaderToCanonical(rawHeader: String): String? {
        val h = normalizeKey(rawHeader)
            .replace("_", " ")
            .replace("-", " ")
            .trim()
        return when (h) {
            "name ar", "title ar", "arabic name", "الاسم بالعربيه", "الاسم عربي", "الاسم العربي", "اسم الصنف عربي" -> "name_ar"
            "name en", "title en", "english name", "الاسم بالانجليزيه", "الاسم انجليزي", "name", "title", "product", "product name", "item", "item name", "الاسم", "اسم المنتج", "اسم الصنف", "الصنف", "المنتج" -> {
                if (h in setOf("الاسم", "اسم المنتج", "اسم الصنف", "الصنف", "المنتج")) "name_auto_ar" else "name_en"
            }
            "category", "category name", "category ar", "group", "group name", "section", "التصنيف", "القسم", "الفئه", "المجموعه" -> "category"
            "group description", "category description", "وصف المجموعه", "وصف التصنيف" -> "group_description"
            "price", "unit price", "regular price", "cost", "amount", "السعر", "سعر البيع" -> "price"
            "old price", "original price", "compare at price", "before price", "السعر الاصلي", "السعر قبل الخصم" -> "old_price"
            "discounted price", "offer price", "sale price", "promo price", "discount price", "special price", "سعر العرض", "سعر الخصم", "العرض" -> "discounted_price"
            "discount percent", "discount percentage", "discount", "نسبه الخصم" -> "discount_percent"
            "sku", "external sku", "barcode", "code", "item code", "product code", "الباركود", "رمز الصنف", "الكود" -> "external_sku"
            "stock", "stock qty", "qty", "quantity", "inventory", "الكميه", "المخزون", "الرصيد" -> "stock"
            "available", "is available", "in stock", "is active", "active", "enabled", "status", "متاح", "متوفر", "الحاله", "تفعيل" -> "is_available"
            "description", "description ar", "description en", "desc", "details", "الوصف", "التفاصيل" -> "description"
            "image", "image url", "imageurl", "img", "photo", "photo url", "thumbnail", "picture", "cover", "cover url", "الصوره", "صوره", "رابط الصوره" -> "image_url"
            "type", "item type", "offering kind", "kind", "is service", "النوع", "نوع الصنف" -> "type"
            else -> null
        }
    }

    private fun mapRecordToDraft(
        map: Map<String, Any?>,
        rowNumber: Int,
        preferArabic: Boolean,
        sourceLabel: String = "",
        defaultBusinessTypeHint: String? = null,
    ): Result<TenantProductDraft> {
        val lowered = map.entries.associate { (k, v) -> normalizeKey(k).replace(' ', '_') to v }

        val rawNameAr = firstNonBlank(
            lowered,
            "name_ar", "title_ar", "arabic_name", "name_auto_ar", "الاسم_بالعربيه", "الاسم_عربي", "اسم_الصنف", "اسم_المنتج", "الاسم",
        )
        val rawNameEn = firstNonBlank(
            lowered,
            "name_en", "title_en", "english_name", "name", "title", "product_name", "item_name", "product",
        )
        val nameAr = rawNameAr.ifBlank {
            if (rawNameEn.any { it in '\u0600'..'\u06FF' }) rawNameEn else ""
        }
        val nameEn = rawNameEn.ifBlank { nameAr }

        if (nameAr.isBlank() && nameEn.isBlank()) {
            return Result.failure(
                IllegalArgumentException(
                    if (preferArabic) "سطر #$rowNumber: اسم المنتج مفقود." else "Row #$rowNumber: missing product name.",
                ),
            )
        }

        val currentPrice = parseDouble(
            lowered,
            "price", "unit_price", "amount", "cost", "السعر", "سعر_البيع",
        )
        val oldOrRegularPrice = parseDouble(
            lowered,
            "old_price", "original_price", "compare_at_price", "regular_price", "before_price",
            "السعر_الاصلي", "السعر_قبل_الخصم",
        )
        val explicitOfferRaw = parseDouble(
            lowered,
            "discounted_price", "offer_price", "sale_price", "promo_price", "discount_price",
            "special_price", "سعر_العرض", "سعر_الخصم", "بعد_الخصم",
        )
        val discountPercent = parseDouble(
            lowered,
            "discount_percent", "discount_percentage", "discount", "offer_discount", "نسبه_الخصم",
        )?.takeIf { it > 0.0 && it < 100.0 }

        val resolvedBasePrice: Double?
        val resolvedOfferPrice: Double?
        when {
            oldOrRegularPrice != null && oldOrRegularPrice > 0.0 &&
                currentPrice != null && currentPrice > 0.0 && currentPrice < oldOrRegularPrice -> {
                resolvedBasePrice = oldOrRegularPrice
                resolvedOfferPrice = explicitOfferRaw?.takeIf { it > 0.0 && it < oldOrRegularPrice } ?: currentPrice
            }
            currentPrice != null && currentPrice > 0.0 -> {
                resolvedBasePrice = currentPrice
                val pctOffer = discountPercent?.let { pct ->
                    ((currentPrice * (1.0 - pct / 100.0)) * 1000.0).roundToLong() / 1000.0
                }
                resolvedOfferPrice = (explicitOfferRaw ?: pctOffer)?.takeIf { it > 0.0 && it < currentPrice }
            }
            oldOrRegularPrice != null && oldOrRegularPrice > 0.0 -> {
                resolvedBasePrice = oldOrRegularPrice
                val pctOffer = discountPercent?.let { pct ->
                    ((oldOrRegularPrice * (1.0 - pct / 100.0)) * 1000.0).roundToLong() / 1000.0
                }
                resolvedOfferPrice = (explicitOfferRaw ?: pctOffer)?.takeIf { it > 0.0 && it < oldOrRegularPrice }
            }
            explicitOfferRaw != null && explicitOfferRaw > 0.0 -> {
                resolvedBasePrice = explicitOfferRaw
                resolvedOfferPrice = null
            }
            else -> {
                resolvedBasePrice = null
                resolvedOfferPrice = null
            }
        }

        if (resolvedBasePrice == null || resolvedBasePrice <= 0.0) {
            return Result.failure(
                IllegalArgumentException(
                    if (preferArabic) "سطر #$rowNumber ($nameEn): السعر غير صالح أو غير موجود." else "Row #$rowNumber ($nameEn): invalid or missing price.",
                ),
            )
        }

        val groupNameAr = firstNonBlank(lowered, "__group_name_ar", "group_name_ar", "category_ar")
        val groupNameEn = firstNonBlank(lowered, "__group_name_en", "group_name_en", "category_en")
        val fallbackGroupName = firstNonBlank(lowered, "__group_name", "group_name", "group", "section")
        val itemCategory = firstNonBlank(
            lowered,
            "category", "category_name", "category_ar", "group", "section", "التصنيف", "القسم", "المجموعه",
        )
        val category = itemCategory.ifBlank {
            if (preferArabic) {
                groupNameAr.ifBlank { fallbackGroupName.ifBlank { groupNameEn } }
            } else {
                groupNameEn.ifBlank { fallbackGroupName.ifBlank { groupNameAr } }
            }
        }

        val groupDescription = firstNonBlank(
            lowered,
            "__group_description", "group_description", "category_description", "وصف_المجموعه", "وصف_التصنيف",
        )
        val itemDescription = firstNonBlank(
            lowered,
            "description_ar", "description_en", "description", "desc", "details", "summary", "الوصف", "التفاصيل",
        )
        val mergedDescription = when {
            itemDescription.isNotBlank() && groupDescription.isNotBlank() &&
                !itemDescription.contains(groupDescription, ignoreCase = true) ->
                "$itemDescription · $groupDescription"
            itemDescription.isNotBlank() -> itemDescription
            else -> groupDescription
        }

        val rawImageUrl = firstNonBlank(
            lowered,
            "image_url", "imageurl", "image", "img", "img_url",
            "photo", "photo_url", "photourl",
            "thumbnail", "thumbnail_url", "thumb",
            "picture", "picture_url",
            "cover", "cover_url", "cover_image",
            "icon", "icon_url",
            "media", "media_url",
            "__first_image_from_array",
            "الصوره", "صوره", "رابط_الصوره", "صوره_المنتج",
        )
        val imageUrl = resolveImageUrl(rawImageUrl, sourceLabel)

        val sku = firstNonBlank(lowered, "external_sku", "sku", "barcode", "code", "item_code", "product_code", "id", "الباركود")
        val stockQty = parseInt(lowered, "stock", "stock_qty", "qty", "quantity", "inventory", "الكميه", "المخزون")
        val statusText = firstNonBlank(lowered, "status", "الحاله").lowercase(Locale.US)
        val explicitAvail = parseBoolean(lowered, "is_available", "available", "in_stock", "is_active", "active", "enabled", "متاح")

        val statusSaysStopped = statusText in setOf(
            "inactive", "disabled", "unavailable", "paused", "out_of_stock", "stopped", "hidden", "archived",
            "موقوف", "معطل", "غير متاح", "غير متوفر", "نفد", "مخفي",
        )
        val isAvailable = when {
            statusSaysStopped -> false
            stockQty != null && stockQty <= 0 -> false
            explicitAvail != null -> explicitAvail
            else -> true
        }

        val rawType = firstNonBlank(
            lowered,
            "type", "item_type", "offering_kind", "kind", "__group_type", "النوع", "نوع_الصنف",
        ).lowercase(Locale.US)
        val isServiceFlag = parseBoolean(lowered, "is_service") == true
        val inferredType = inferCatalogType(
            rawType = rawType,
            isServiceFlag = isServiceFlag,
            combinedContext = listOf(category, groupDescription, mergedDescription, nameAr, nameEn)
                .filter { it.isNotBlank() }
                .joinToString(" "),
            businessTypeHint = defaultBusinessTypeHint,
        )

        return Result.success(
            TenantProductDraft(
                nameAr = nameAr.ifBlank { nameEn },
                nameEn = nameEn.ifBlank { nameAr },
                category = category,
                price = resolvedBasePrice,
                discountedPrice = resolvedOfferPrice,
                description = mergedDescription,
                isService = isServiceFlag || inferredType == CatalogType.SERVICE,
                externalSku = sku,
                stockQty = stockQty,
                isAvailable = isAvailable,
                imageUrl = imageUrl,
                itemType = inferredType,
                groupDescription = groupDescription,
            ),
        )
    }

    private data class JsonExtractionResult(
        val records: List<Map<String, Any?>>,
        val groupDescriptions: Map<String, String>,
        val detectedBusinessType: String?,
    )

    private fun extractJsonRecords(raw: String): JsonExtractionResult? {
        val groupDescMap = linkedMapOf<String, String>()
        val collected = mutableListOf<MutableMap<String, Any?>>()
        val indexByCrossSourceKey = HashMap<String, Int>()
        var businessTypeHint: String? = null

        val groupArrayKeys = listOf(
            "groups", "categories", "sections", "collections", "departments",
            "classifications", "المجموعات", "التصنيفات", "الاقسام",
        )
        val itemArrayKeys = listOf(
            "items", "products", "catalog", "menu", "rows", "records", "result", "data",
            "goods", "books", "supplies", "entries", "المنتجات", "الاصناف",
        )
        val offerArrayKeys = listOf(
            "offers", "promotions", "discounts", "deals", "special_offers", "العروض",
        )

        fun recordIdentityKeys(map: Map<String, Any?>): List<String> {
            val lowered = map.entries.associate { (k, v) -> normalizeKey(k).replace(' ', '_') to v }
            val sku = firstNonBlank(lowered, "external_sku", "sku", "barcode", "code", "item_code", "product_code", "id", "الباركود")
            val nameAr = firstNonBlank(
                lowered,
                "name_ar", "title_ar", "arabic_name", "name_auto_ar",
                "الاسم_بالعربيه", "الاسم_عربي", "اسم_الصنف", "اسم_المنتج", "الاسم",
            )
            val nameEn = firstNonBlank(
                lowered,
                "name_en", "title_en", "english_name", "name", "title", "product_name", "item_name", "product",
            )
            return buildList {
                normalizeKey(sku).takeIf { it.isNotBlank() }?.let { add("sku:$it") }
                normalizeKey(nameAr).takeIf { it.isNotBlank() }?.let { add("name:$it") }
                normalizeKey(nameEn).takeIf { it.isNotBlank() }?.let { add("name:$it") }
            }.distinct()
        }

        fun mergeCrossSourceRecord(existing: MutableMap<String, Any?>, incoming: Map<String, Any?>) {
            val isOfferMirror = incoming["__from_offers_array"] == true
            val offerPriorityKeys = setOf(
                "discounted_price", "offer_price", "sale_price", "promo_price", "discount_price",
                "special_price", "discount_percent", "discount_percentage", "discount",
                "old_price", "original_price", "compare_at_price", "regular_price", "before_price",
                "سعر_العرض", "سعر_الخصم", "بعد_الخصم", "نسبه_الخصم", "السعر_الاصلي", "السعر_قبل_الخصم",
            )
            incoming.forEach { (k, v) ->
                if (v == null) return@forEach
                val vStr = v.toString().trim()
                if (vStr.isBlank() || vStr.equals("null", ignoreCase = true)) return@forEach
                val existingVal = existing[k]
                val existingBlank = existingVal == null ||
                    existingVal.toString().trim().isBlank() ||
                    existingVal.toString().trim().equals("null", ignoreCase = true)
                val keyLower = normalizeKey(k).replace(' ', '_')
                if (existingBlank || (isOfferMirror && keyLower in offerPriorityKeys)) {
                    existing[k] = v
                }
            }
        }

        // Preserve duplicates within a single array batch (for review warnings),
        // while merging mirror items that reappear across sibling keys (e.g. groups + items + products + offers).
        fun appendSingleSourceBatch(batch: List<MutableMap<String, Any?>>) {
            if (batch.isEmpty()) return
            val newlyAdded = mutableListOf<Pair<Int, List<String>>>()
            batch.forEach { record ->
                val keys = recordIdentityKeys(record)
                val matchedIdx = keys.firstNotNullOfOrNull { indexByCrossSourceKey[it] }
                if (matchedIdx != null) {
                    mergeCrossSourceRecord(collected[matchedIdx], record)
                } else {
                    val idx = collected.size
                    collected += record
                    newlyAdded += idx to keys
                }
            }
            newlyAdded.forEach { (idx, keys) ->
                keys.forEach { k -> indexByCrossSourceKey.putIfAbsent(k, idx) }
            }
        }

        fun collectGroupArray(arr: JSONArray) {
            val directFallbackItems = mutableListOf<MutableMap<String, Any?>>()
            for (i in 0 until arr.length()) {
                val gObj = arr.optJSONObject(i) ?: continue
                val gNameAr = firstJsonString(
                    gObj,
                    "name_ar", "title_ar", "group_name_ar", "category_ar", "اسم_المجموعه", "اسم_التصنيف",
                )
                val gNameEn = firstJsonString(
                    gObj,
                    "name_en", "title_en", "group_name_en", "category_en",
                )
                val gName = firstJsonString(
                    gObj,
                    "name", "title", "group_name", "category", "label", "الاسم",
                ).ifBlank { gNameAr.ifBlank { gNameEn } }
                val gDesc = firstJsonString(
                    gObj,
                    "description_ar", "description_en", "description", "desc", "details", "summary",
                    "group_description", "الوصف", "وصف_المجموعه",
                )
                val gType = firstJsonString(gObj, "type", "item_type", "kind", "offering_kind", "category_type", "النوع")
                if (gName.isNotBlank() && gDesc.isNotBlank()) {
                    groupDescMap[gName] = gDesc
                }

                var foundChildren = false
                for (childKey in itemArrayKeys + offerArrayKeys) {
                    val childArr = gObj.optJSONArray(childKey) ?: continue
                    foundChildren = true
                    val childBatch = mutableListOf<MutableMap<String, Any?>>()
                    for (j in 0 until childArr.length()) {
                        val itemObj = childArr.optJSONObject(j) ?: continue
                        val map = jsonObjectToMap(itemObj).toMutableMap()
                        if (gName.isNotBlank()) map.putIfAbsent("__group_name", gName)
                        if (gNameAr.isNotBlank()) map.putIfAbsent("__group_name_ar", gNameAr)
                        if (gNameEn.isNotBlank()) map.putIfAbsent("__group_name_en", gNameEn)
                        if (gDesc.isNotBlank()) map.putIfAbsent("__group_description", gDesc)
                        if (gType.isNotBlank()) map.putIfAbsent("__group_type", gType)
                        if (childKey in offerArrayKeys) map["__from_offers_array"] = true
                        childBatch += map
                    }
                    appendSingleSourceBatch(childBatch)
                }

                // Support nested sub-groups (e.g. category -> subcategories -> items)
                for (subKey in groupArrayKeys) {
                    val subArr = gObj.optJSONArray(subKey) ?: continue
                    foundChildren = true
                    collectGroupArray(subArr)
                }

                // Fallback: if array element wasn't a group wrapper, treat it directly as an item
                if (!foundChildren && !gObj.has("items") && !gObj.has("products")) {
                    directFallbackItems += jsonObjectToMap(gObj).toMutableMap()
                }
            }
            appendSingleSourceBatch(directFallbackItems)
        }

        fun collectFlatArray(arr: JSONArray, fromOffersArray: Boolean = false) {
            val flatBatch = mutableListOf<MutableMap<String, Any?>>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val hasNestedGroupItems = (itemArrayKeys + offerArrayKeys).any { key ->
                    obj.optJSONArray(key) != null
                } && !obj.has("price") && !obj.has("unit_price") && !obj.has("السعر")
                if (hasNestedGroupItems) {
                    if (flatBatch.isNotEmpty()) {
                        appendSingleSourceBatch(flatBatch.toList())
                        flatBatch.clear()
                    }
                    collectGroupArray(JSONArray().put(obj))
                } else {
                    val map = jsonObjectToMap(obj).toMutableMap()
                    if (fromOffersArray) map["__from_offers_array"] = true
                    flatBatch += map
                }
            }
            appendSingleSourceBatch(flatBatch)
        }

        fun extractFromContainer(obj: JSONObject) {
            if (businessTypeHint.isNullOrBlank()) {
                businessTypeHint = firstJsonString(
                    obj,
                    "business_type", "store_type", "kind", "type", "sector", "industry",
                ).ifBlank {
                    obj.optJSONObject("store")?.let {
                        firstJsonString(it, "business_type", "store_type", "type", "category")
                    }.orEmpty()
                }.ifBlank {
                    obj.optJSONObject("library")?.let {
                        firstJsonString(it, "business_type", "type", "category")
                    }.orEmpty()
                }.ifBlank { null }
            }

            // 1) Collect explicit group arrays
            for (gKey in groupArrayKeys) {
                val gArr = obj.optJSONArray(gKey)
                if (gArr != null) {
                    collectGroupArray(gArr)
                } else {
                    val gDict = obj.optJSONObject(gKey)
                    if (gDict != null) {
                        val iter = gDict.keys()
                        while (iter.hasNext()) {
                            val groupNameKey = iter.next()
                            val sub = gDict.optJSONObject(groupNameKey)
                            if (sub != null) {
                                val enriched = JSONObject(sub.toString())
                                if (!enriched.has("name") && !enriched.has("name_ar")) {
                                    enriched.put("name", groupNameKey)
                                }
                                collectGroupArray(JSONArray().put(enriched))
                            } else {
                                val subArr = gDict.optJSONArray(groupNameKey)
                                if (subArr != null) {
                                    val synthetic = JSONObject().apply {
                                        put("name", groupNameKey)
                                        put("items", subArr)
                                    }
                                    collectGroupArray(JSONArray().put(synthetic))
                                }
                            }
                        }
                    }
                }
            }

            // 2) Collect flat item arrays (unless key is also an object wrapper)
            for (iKey in itemArrayKeys) {
                val arr = obj.optJSONArray(iKey)
                if (arr != null) {
                    collectFlatArray(arr, fromOffersArray = false)
                }
            }

            // 3) Collect sibling offers arrays (enriching existing items or adding offer-only items)
            for (oKey in offerArrayKeys) {
                val arr = obj.optJSONArray(oKey)
                if (arr != null) {
                    collectFlatArray(arr, fromOffersArray = true)
                }
            }
        }

        if (raw.startsWith("[")) {
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return null
            collectFlatArray(arr)
            return JsonExtractionResult(collected, groupDescMap, businessTypeHint)
        }

        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        extractFromContainer(root)

        if (collected.isEmpty()) {
            val wrapperKeys = listOf("data", "catalog", "result", "store", "library", "payload", "response")
            for (wk in wrapperKeys) {
                val nested = root.optJSONObject(wk) ?: continue
                extractFromContainer(nested)
                if (collected.isNotEmpty()) break
            }
        }

        if (collected.isEmpty()) return null
        return JsonExtractionResult(collected, groupDescMap, businessTypeHint)
    }

    private fun firstJsonString(obj: JSONObject, vararg keys: String): String {
        for (k in keys) {
            val v = obj.opt(k)
            if (v != null && v !== JSONObject.NULL) {
                val str = when (v) {
                    is JSONObject -> v.optString("ar").ifBlank {
                        v.optString("name_ar").ifBlank { v.optString("name").ifBlank { v.optString("en") } }
                    }
                    else -> v.toString()
                }.trim()
                if (str.isNotBlank() && !str.equals("null", ignoreCase = true)) return str
            }
        }
        return ""
    }

    private fun resolveImageUrl(rawUrl: String, sourceLabel: String): String {
        val clean = rawUrl.trim()
        if (clean.isBlank() || clean.equals("null", ignoreCase = true) || clean.equals("n/a", ignoreCase = true)) {
            return ""
        }
        if (clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true) ||
            clean.startsWith("data:", ignoreCase = true) ||
            clean.startsWith("content://", ignoreCase = true) ||
            clean.startsWith("file://", ignoreCase = true)
        ) {
            return clean
        }
        if (clean.startsWith("//")) {
            return "https:$clean"
        }
        if (sourceLabel.startsWith("http://", ignoreCase = true) ||
            sourceLabel.startsWith("https://", ignoreCase = true)
        ) {
            return runCatching { URI(sourceLabel).resolve(clean).toString() }.getOrDefault(clean)
        }
        return clean
    }

    private fun inferCatalogType(
        rawType: String,
        isServiceFlag: Boolean,
        combinedContext: String,
        businessTypeHint: String?,
    ): CatalogType? {
        if (isServiceFlag) return CatalogType.SERVICE
        val t = normalizeKey(rawType)
        when {
            t in setOf("service", "services", "خدمه", "خدمات", "حجز", "صيانه") -> return CatalogType.SERVICE
            t in setOf("meal", "meals", "food", "dish", "drink", "drinks", "beverage", "وجبه", "وجبات", "طعام") -> return CatalogType.MEAL
            t in setOf(
                "product", "products", "retail", "stationery", "book", "books", "library",
                "office", "school", "supplies", "goods", "merchandise", "store", "shop",
                "منتج", "منتجات", "متجر", "مكتبه", "قرطاسيه", "ادوات مكتبيه", "كتب", "سلعه",
            ) -> return CatalogType.PRODUCT
        }

        val ctx = normalizeKey(combinedContext)
        val nonFoodKeywords = listOf(
            "stationery", "office", "book", "books", "library", "notebook", "pen", "pencil", "paper",
            "marker", "folder", "binder", "school", "backpack", "calculator", "stapler", "supplies",
            "electronics", "accessory", "accessories", "cosmetic", "perfume", "gift", "toy", "furniture",
            "ادوات مكتبيه", "قرطاسيه", "مكتبه", "مكتب", "دفتر", "دفاتر", "كراسه", "كراسات", "قلم", "اقلام",
            "ورق", "كتب", "كتاب", "ادوات مدرسيه", "حقيبه", "شنطه", "ملف", "مستلزمات", "هدايا", "اجهزه",
            "اكسسوارات", "عطور", "تجميل", "ادوات",
        )
        if (nonFoodKeywords.any { ctx.contains(it) }) {
            return CatalogType.PRODUCT
        }

        val serviceKeywords = listOf(
            "service", "maintenance", "repair", "cleaning", "booking", "consultation", "catering",
            "صيانه", "تنظيف", "تصليح", "استشاره", "حجز", "توصيل",
        )
        if (serviceKeywords.any { ctx.contains(it) }) {
            return CatalogType.SERVICE
        }

        val foodKeywords = listOf(
            "meal", "dish", "burger", "pizza", "shawarma", "kebab", "salad", "sandwich", "grill",
            "coffee", "latte", "espresso", "juice", "tea", "dessert", "cake", "breakfast", "lunch", "dinner",
            "وجبه", "طبق", "برجر", "بيتزا", "شاورما", "كباب", "مشويات", "مقبلات", "سلطه", "ساندويتش",
            "قهوه", "لاتيه", "عصير", "شاي", "حلويات", "فطور", "غداء", "عشاء", "مجبوس", "لبن",
        )
        if (foodKeywords.any { ctx.contains(it) }) {
            return CatalogType.MEAL
        }

        val hint = normalizeKey(businessTypeHint)
        if (hint in setOf("store", "retail", "library", "bookstore", "stationery", "متجر", "مكتبه", "قرطاسيه")) {
            return CatalogType.PRODUCT
        }
        if (hint in setOf("service", "services", "خدمه", "خدمات")) {
            return CatalogType.SERVICE
        }
        if (hint in setOf("restaurant", "cafe", "food", "مطعم", "كافيه")) {
            return CatalogType.MEAL
        }
        return null
    }

    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any?> {
        val map = linkedMapOf<String, Any?>()
        val iter = obj.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            val v = obj.opt(k)
            when {
                v == null || v === JSONObject.NULL -> map[k] = null
                v is JSONObject -> {
                    val urlVal = listOf("url", "src", "href", "image_url", "imageUrl", "secure_url", "path", "uri", "link")
                        .firstNotNullOfOrNull { key -> v.optString(key).trim().takeIf { it.isNotBlank() && !it.equals("null", true) } }
                    val labelVal = listOf("name_ar", "title_ar", "name", "title", "name_en", "title_en", "label")
                        .firstNotNullOfOrNull { key -> v.optString(key).trim().takeIf { it.isNotBlank() && !it.equals("null", true) } }
                    map[k] = urlVal ?: labelVal.orEmpty()
                }
                v is JSONArray -> {
                    val keyNorm = normalizeKey(k)
                    if (keyNorm in setOf("images", "photos", "gallery", "media", "thumbnails", "pictures", "صور", "الصور")) {
                        var firstImg = ""
                        for (idx in 0 until v.length()) {
                            val elem = v.opt(idx)
                            val candidateUrl = when (elem) {
                                is String -> elem.trim()
                                is JSONObject -> listOf("url", "src", "image_url", "imageUrl", "path", "link")
                                    .firstNotNullOfOrNull { key -> elem.optString(key).trim().takeIf { it.isNotBlank() } }
                                else -> null
                            }
                            if (!candidateUrl.isNullOrBlank()) {
                                firstImg = candidateUrl
                                break
                            }
                        }
                        if (firstImg.isNotBlank()) {
                            map["__first_image_from_array"] = firstImg
                        }
                    }
                    map[k] = v
                }
                else -> map[k] = v
            }
        }
        return map
    }

    private fun detectDelimiter(sampleLine: String): Char {
        val tabs = sampleLine.count { it == '\t' }
        val semis = sampleLine.count { it == ';' }
        val commas = sampleLine.count { it == ',' }
        return when {
            tabs >= commas && tabs >= semis && tabs > 0 -> '\t'
            semis > commas && semis > 0 -> ';'
            else -> ','
        }
    }

    private fun parseDelimitedTable(text: String, delimiter: Char): List<List<String>> {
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
                        i += 1
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    currentRow += cell.toString().trim()
                    cell.setLength(0)
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') i += 1
                    currentRow += cell.toString().trim()
                    cell.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows += currentRow.toList()
                    currentRow.clear()
                }
                else -> cell.append(ch)
            }
            i += 1
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow += cell.toString().trim()
            if (currentRow.any { it.isNotBlank() }) rows += currentRow.toList()
        }
        return rows
    }

    private fun parseSharedStringsXml(bytes: ByteArray): List<String> {
        val doc = safeDocumentBuilder().parse(ByteArrayInputStream(bytes))
        val siNodes = doc.getElementsByTagName("si")
        val list = ArrayList<String>(siNodes.length)
        for (i in 0 until siNodes.length) {
            val si = siNodes.item(i) as? Element ?: continue
            val sb = StringBuilder()
            val tNodes = si.getElementsByTagName("t")
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j)?.textContent.orEmpty())
            }
            list += sb.toString()
        }
        return list
    }

    private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val doc = safeDocumentBuilder().parse(ByteArrayInputStream(bytes))
        val rowNodes = doc.getElementsByTagName("row")
        val rows = mutableListOf<List<String>>()
        for (r in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(r) as? Element ?: continue
            val cellMap = sortedMapOf<Int, String>()
            var fallbackCol = 0
            val children = rowEl.childNodes
            for (c in 0 until children.length) {
                val node = children.item(c)
                if (node.nodeType != Node.ELEMENT_NODE) continue
                val cellEl = node as Element
                val tag = cellEl.localName ?: cellEl.tagName
                if (tag != "c") continue
                val ref = cellEl.getAttribute("r")
                val colIndex = if (ref.isNotBlank()) columnIndexFromRef(ref) else fallbackCol
                fallbackCol = colIndex + 1

                val cellType = cellEl.getAttribute("t")
                val valueStr = when (cellType) {
                    "s" -> {
                        val idx = firstChildText(cellEl, "v")?.trim()?.toIntOrNull()
                        if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                    }
                    "inlineStr" -> {
                        val tNodes = cellEl.getElementsByTagName("t")
                        buildString {
                            for (k in 0 until tNodes.length) append(tNodes.item(k)?.textContent.orEmpty())
                        }
                    }
                    "b" -> if (firstChildText(cellEl, "v")?.trim() == "1") "true" else "false"
                    else -> firstChildText(cellEl, "v")?.trim().orEmpty()
                }
                cellMap[colIndex] = valueStr.trim()
            }
            if (cellMap.isNotEmpty()) {
                val maxCol = cellMap.lastKey()
                val rowList = MutableList(maxCol + 1) { idx -> cellMap[idx].orEmpty() }
                if (rowList.any { it.isNotBlank() }) rows += rowList
            }
        }
        return rows
    }

    private fun firstChildText(parent: Element, tagName: String): String? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE) {
                val el = node as Element
                if ((el.localName ?: el.tagName) == tagName) return el.textContent
            }
        }
        return null
    }

    private fun columnIndexFromRef(ref: String): Int {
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

    private fun safeDocumentBuilder() = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    }.newDocumentBuilder()

    private fun decodeUtf8WithBomStrip(bytes: ByteArray): String {
        val offset = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) 3 else 0
        return String(bytes, offset, bytes.size - offset, StandardCharsets.UTF_8)
    }

    private fun firstNonBlank(map: Map<String, Any?>, vararg keys: String): String {
        for (k in keys) {
            val v = map[k]?.toString()?.trim()
            if (!v.isNullOrBlank() && !v.equals("null", ignoreCase = true)) return v
        }
        return ""
    }

    private fun parseDouble(map: Map<String, Any?>, vararg keys: String): Double? {
        for (k in keys) {
            val raw = map[k] ?: continue
            when (raw) {
                is Number -> return raw.toDouble()
                is String -> {
                    val cleaned = normalizeArabicDigits(raw)
                        .replace(",", ".")
                        .replace(Regex("[^0-9.\\-]"), "")
                    cleaned.toDoubleOrNull()?.let { return it }
                }
            }
        }
        return null
    }

    private fun parseInt(map: Map<String, Any?>, vararg keys: String): Int? {
        for (k in keys) {
            val raw = map[k] ?: continue
            when (raw) {
                is Number -> return raw.toInt()
                is String -> {
                    val cleaned = normalizeArabicDigits(raw).trim()
                    cleaned.toIntOrNull()?.let { return it }
                    cleaned.toDoubleOrNull()?.toInt()?.let { return it }
                }
            }
        }
        return null
    }

    private fun parseBoolean(map: Map<String, Any?>, vararg keys: String): Boolean? {
        for (k in keys) {
            val raw = map[k] ?: continue
            when (raw) {
                is Boolean -> return raw
                is Number -> return raw.toInt() != 0
                is String -> {
                    val s = normalizeKey(raw)
                    if (s in setOf("true", "1", "yes", "y", "active", "available", "enabled", "on", "نعم", "متاح", "متوفر", "مفعل")) {
                        return true
                    }
                    if (s in setOf("false", "0", "no", "n", "inactive", "unavailable", "disabled", "paused", "off", "out_of_stock", "لا", "موقوف", "معطل", "غير متاح", "غير متوفر", "نفد")) {
                        return false
                    }
                }
            }
        }
        return null
    }

    private fun normalizeArabicDigits(raw: String): String = buildString {
        raw.forEach { ch ->
            when (ch) {
                in '\u0660'..'\u0669' -> append('0' + (ch - '\u0660'))
                in '\u06F0'..'\u06F9' -> append('0' + (ch - '\u06F0'))
                else -> append(ch)
            }
        }
    }
}
