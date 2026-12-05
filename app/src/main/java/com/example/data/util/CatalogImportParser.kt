package com.example.data.util

import com.example.data.model.CatalogImportCandidate
import com.example.data.model.CatalogImportParseResult
import com.example.data.model.CatalogImportSource
import com.example.data.model.CatalogItem
import com.example.data.model.DuplicateResolution
import com.example.data.model.TenantProductDraft
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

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
        val array = extractJsonArray(raw)
        if (array == null) {
            return CatalogImportParseResult(
                source = source,
                sourceLabel = sourceLabel,
                detectedFormat = "JSON",
                errors = listOf(
                    if (preferArabic) {
                        "تعذر قراءة JSON كمصفوفة منتجات (تأكد من وجود [...] أو items / products / data)."
                    } else {
                        "Could not find a product array in JSON (expected [...] or items / products / data)."
                    },
                ),
            )
        }

        val parsedDrafts = mutableListOf<Pair<Int, TenantProductDraft>>()
        val errors = mutableListOf<String>()

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i)
            if (obj == null) {
                errors += if (preferArabic) "صف #${i + 1}: ليس كائن JSON صالح." else "Row #${i + 1}: not a JSON object."
                continue
            }
            val map = jsonObjectToMap(obj)
            val result = mapRecordToDraft(map, rowNumber = i + 1, preferArabic = preferArabic)
            result.fold(
                onSuccess = { parsedDrafts += (i + 1) to it },
                onFailure = { err -> errors += err.message ?: "Row #${i + 1} error" },
            )
        }

        val candidates = buildDeduplicatedCandidates(
            numberedDrafts = parsedDrafts,
            existingItems = existingItems,
            duplicateResolution = duplicateResolution,
        )

        return CatalogImportParseResult(
            source = source,
            sourceLabel = sourceLabel,
            candidates = candidates,
            errors = errors,
            totalRowsRead = array.length(),
            detectedFormat = "JSON",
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
                // Positional fallback: name, price, category, sku, offer_price, stock, description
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
                }
            }

            mapRecordToDraft(rowMap, rowNumber = idx + startRowNum, preferArabic = preferArabic).fold(
                onSuccess = { parsedDrafts += (idx + startRowNum) to it },
                onFailure = { err -> errors += err.message ?: "Row #${idx + startRowNum} error" },
            )
        }

        val candidates = buildDeduplicatedCandidates(
            numberedDrafts = parsedDrafts,
            existingItems = existingItems,
            duplicateResolution = duplicateResolution,
        )

        return CatalogImportParseResult(
            source = source,
            sourceLabel = sourceLabel,
            candidates = candidates,
            errors = errors,
            totalRowsRead = dataRows.size,
            detectedFormat = detectedFormat,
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
            "category", "category name", "category ar", "group", "section", "التصنيف", "القسم", "الفئه" -> "category"
            "price", "unit price", "regular price", "cost", "amount", "السعر", "سعر البيع" -> "price"
            "discounted price", "offer price", "sale price", "promo price", "discount price", "سعر العرض", "سعر الخصم", "العرض" -> "discounted_price"
            "sku", "external sku", "barcode", "code", "item code", "product code", "الباركود", "رمز الصنف", "الكود" -> "external_sku"
            "stock", "stock qty", "qty", "quantity", "inventory", "الكميه", "المخزون", "الرصيد" -> "stock"
            "available", "is available", "in stock", "is active", "active", "enabled", "status", "متاح", "متوفر", "الحاله", "تفعيل" -> "is_available"
            "description", "description ar", "description en", "desc", "details", "الوصف", "التفاصيل" -> "description"
            "type", "item type", "offering kind", "is service", "النوع", "نوع الصنف" -> "type"
            else -> null
        }
    }

    private fun mapRecordToDraft(
        map: Map<String, Any?>,
        rowNumber: Int,
        preferArabic: Boolean,
    ): Result<TenantProductDraft> {
        val lowered = map.entries.associate { (k, v) -> normalizeKey(k).replace(' ', '_') to v }

        val rawNameAr = firstNonBlank(
            lowered,
            "name_ar", "title_ar", "arabic_name", "name_auto_ar", "الاسم_بالعربيه", "الاسم_عربي", "اسم_الصنف", "الاسم",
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

        val price = parseDouble(lowered, "price", "unit_price", "regular_price", "cost", "amount", "السعر")
        if (price == null || price <= 0.0) {
            return Result.failure(
                IllegalArgumentException(
                    if (preferArabic) "سطر #$rowNumber ($nameEn): السعر غير صالح أو غير موجود." else "Row #$rowNumber ($nameEn): invalid or missing price.",
                ),
            )
        }

        val offerRaw = parseDouble(
            lowered,
            "discounted_price", "offer_price", "sale_price", "promo_price", "discount_price", "سعر_العرض",
        )
        val offerPrice = offerRaw?.takeIf { it > 0.0 && it < price }
        val category = firstNonBlank(lowered, "category", "category_name", "category_ar", "group", "section", "التصنيف")
        val description = firstNonBlank(lowered, "description", "description_ar", "description_en", "desc", "details", "الوصف")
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

        val rawType = firstNonBlank(lowered, "type", "item_type", "offering_kind", "النوع").lowercase(Locale.US)
        val isServiceFlag = parseBoolean(lowered, "is_service") == true ||
            rawType == "service" || rawType == "خدمة" || rawType == "خدمه"

        return Result.success(
            TenantProductDraft(
                nameAr = nameAr.ifBlank { nameEn },
                nameEn = nameEn.ifBlank { nameAr },
                category = category,
                price = price,
                discountedPrice = offerPrice,
                description = description,
                isService = isServiceFlag,
                externalSku = sku,
                stockQty = stockQty,
                isAvailable = isAvailable,
            ),
        )
    }

    private fun extractJsonArray(raw: String): JSONArray? {
        if (raw.startsWith("[")) {
            return runCatching { JSONArray(raw) }.getOrNull()
        }
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val keys = listOf("items", "products", "data", "catalog", "menu", "offers", "rows", "records", "result")
        for (k in keys) {
            val arr = root.optJSONArray(k)
            if (arr != null) return arr
            val nested = root.optJSONObject(k)
            if (nested != null) {
                for (nk in keys) {
                    val nestedArr = nested.optJSONArray(nk)
                    if (nestedArr != null) return nestedArr
                }
            }
        }
        return null
    }

    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any?> {
        val map = linkedMapOf<String, Any?>()
        val iter = obj.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            val v = obj.opt(k)
            map[k] = when {
                v == null || v === JSONObject.NULL -> null
                v is JSONObject -> v.optString("name").ifBlank { v.optString("name_en").ifBlank { v.optString("name_ar") } }
                else -> v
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
