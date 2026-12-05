package com.example.ui.components

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.RoomService
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.CatalogImportCandidate
import com.example.data.model.CatalogImportParseResult
import com.example.data.model.CatalogImportSource
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.CountrySetting
import com.example.data.model.DuplicateResolution
import com.example.data.model.TenantRecord
import com.example.data.model.formatCurrencyAmount
import com.example.data.util.CatalogImportParser
import com.example.ui.theme.LocalMudeefColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CatalogImportReviewDialog(
    tenant: TenantRecord,
    activeCountry: CountrySetting,
    preferArabic: Boolean,
    existingItems: List<CatalogItem>,
    initialSource: CatalogImportSource = CatalogImportSource.PASTE_TEXT,
    livePosPreview: CatalogImportParseResult? = null,
    isInspectingPosUrl: Boolean = false,
    isPublishingBatch: Boolean = false,
    onInspectPosUrl: (provider: String, endpointUrl: String, branchId: String, apiKey: String) -> Unit = { _, _, _, _ -> },
    onConfirmPublish: (List<CatalogImportCandidate>, DuplicateResolution) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val semanticColors = LocalMudeefColors.current

    var selectedSource by remember(initialSource) { mutableStateOf(initialSource) }
    var duplicateResolution by remember { mutableStateOf(DuplicateResolution.SKIP) }
    var pasteText by remember { mutableStateOf("") }
    var posUrlInput by remember(tenant.posEndpointUrl) { mutableStateOf(tenant.posEndpointUrl) }
    var posKeyInput by remember { mutableStateOf("") }
    var parseResult by remember { mutableStateOf<CatalogImportParseResult?>(null) }
    var candidates by remember { mutableStateOf<List<CatalogImportCandidate>>(emptyList()) }
    var filePickError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(livePosPreview, selectedSource) {
        if (selectedSource == CatalogImportSource.POS_URL && livePosPreview != null) {
            parseResult = livePosPreview
            candidates = CatalogImportParser.applyDuplicateResolution(livePosPreview.candidates, duplicateResolution)
        }
    }

    val applyParsed: (CatalogImportParseResult) -> Unit = { parsed ->
        parseResult = parsed
        candidates = CatalogImportParser.applyDuplicateResolution(parsed.candidates, duplicateResolution)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        filePickError = null
        val readRes = readUriBytesAndName(context, uri)
        readRes.fold(
            onSuccess = { (fileName, bytes) ->
                val parsed = CatalogImportParser.parseFromFileBytes(
                    bytes = bytes,
                    fileName = fileName,
                    existingItems = existingItems,
                    duplicateResolution = duplicateResolution,
                    preferArabic = preferArabic,
                )
                applyParsed(parsed)
            },
            onFailure = { err ->
                filePickError = err.message ?: if (preferArabic) "تعذر قراءة الملف المختار." else "Unable to read file."
            },
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isCompact = maxWidth < 600.dp
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (isCompact) 0.dp else 20.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(if (isCompact) 0.dp else 24.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = if (isCompact) null else BorderStroke(1.dp, semanticColors.hairline),
                    modifier = Modifier
                        .widthIn(max = 960.dp)
                        .fillMaxSize()
                        .testTag("catalog_import_dialog"),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Header
                        Surface(color = MaterialTheme.colorScheme.surface) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = if (isCompact) 8.dp else 16.dp, vertical = 10.dp),
                            ) {
                                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = if (preferArabic) "رجوع" else "Back",
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (preferArabic) "استيراد ومراجعة المنتجات والعروض" else "Import & Review Products / Offers",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (preferArabic) {
                                            "لصق البيانات أو رفع Excel/CSV/JSON أو التحقق الحي من رابط المكتبة مع منع التكرار"
                                        } else {
                                            "Paste text, upload Excel/CSV/JSON, or inspect live POS URL with deduplication"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Outlined.Close, contentDescription = if (preferArabic) "إغلاق" else "Close")
                                }
                            }
                        }

                        // Source Tabs
                        val sources = listOf(
                            CatalogImportSource.PASTE_TEXT,
                            CatalogImportSource.FILE_UPLOAD,
                            CatalogImportSource.POS_URL,
                        )
                        PrimaryTabRow(
                            selectedTabIndex = sources.indexOf(selectedSource).coerceAtLeast(0),
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            sources.forEach { src ->
                                val label = when (src) {
                                    CatalogImportSource.PASTE_TEXT -> if (preferArabic) "لصق بيانات" else "Paste Data"
                                    CatalogImportSource.FILE_UPLOAD -> if (preferArabic) "رفع ملف" else "Upload File"
                                    CatalogImportSource.POS_URL -> if (preferArabic) "رابط المكتبة الحي" else "Live POS URL"
                                }
                                Tab(
                                    selected = selectedSource == src,
                                    onClick = { selectedSource = src },
                                    text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("import_tab_${src.name.lowercase()}"),
                                )
                            }
                        }
                        HorizontalDivider(color = semanticColors.hairline)

                        // Scrollable Body
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .imePadding()
                                .padding(horizontal = if (isCompact) 14.dp else 22.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            when (selectedSource) {
                                CatalogImportSource.PASTE_TEXT -> {
                                    PasteImportSourcePanel(
                                        preferArabic = preferArabic,
                                        pasteText = pasteText,
                                        onTextChange = { pasteText = it },
                                        onLoadCsvTemplate = {
                                            pasteText = "name_ar,name_en,category,price,discounted_price,sku,stock,available\n" +
                                                "شاورما دجاج عربي,Arabic Chicken Shawarma,مشويات,2.500,1.950,SKU-101,15,true\n" +
                                                "عصير مانجو طازج,Fresh Mango Juice,عصائر,1.250,,SKU-102,0,false"
                                        },
                                        onLoadJsonTemplate = {
                                            pasteText = "[\n" +
                                                "  {\"name_ar\":\"شاورما دجاج\",\"name_en\":\"Chicken Shawarma\",\"category\":\"مشويات\",\"price\":2.5,\"discounted_price\":1.95,\"sku\":\"SKU-101\",\"stock\":12},\n" +
                                                "  {\"name_ar\":\"قهوة عربية\",\"name_en\":\"Arabic Coffee\",\"category\":\"مشروبات\",\"price\":1.5,\"sku\":\"SKU-105\",\"stock\":0}\n" +
                                                "]"
                                        },
                                        onParseClick = {
                                            applyParsed(
                                                CatalogImportParser.parseAutoText(
                                                    rawText = pasteText,
                                                    source = CatalogImportSource.PASTE_TEXT,
                                                    sourceLabel = if (preferArabic) "بيانات ملصوقة" else "Pasted Data",
                                                    existingItems = existingItems,
                                                    duplicateResolution = duplicateResolution,
                                                    preferArabic = preferArabic,
                                                ),
                                            )
                                        },
                                    )
                                }

                                CatalogImportSource.FILE_UPLOAD -> {
                                    FileUploadSourcePanel(
                                        preferArabic = preferArabic,
                                        filePickError = filePickError,
                                        lastSourceLabel = parseResult?.takeIf { it.source == CatalogImportSource.FILE_UPLOAD }?.sourceLabel,
                                        detectedFormat = parseResult?.takeIf { it.source == CatalogImportSource.FILE_UPLOAD }?.detectedFormat,
                                        onPickFileClick = {
                                            filePickerLauncher.launch(
                                                arrayOf(
                                                    "application/json",
                                                    "text/csv",
                                                    "text/comma-separated-values",
                                                    "text/tab-separated-values",
                                                    "text/plain",
                                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                    "application/vnd.ms-excel",
                                                    "*/*",
                                                ),
                                            )
                                        },
                                    )
                                }

                                CatalogImportSource.POS_URL -> {
                                    PosUrlInspectPanel(
                                        preferArabic = preferArabic,
                                        posProvider = tenant.posProvider,
                                        posUrl = posUrlInput,
                                        posApiKey = posKeyInput,
                                        isLoading = isInspectingPosUrl,
                                        onPosUrlChange = { posUrlInput = it },
                                        onPosApiKeyChange = { posKeyInput = it },
                                        onFetchClick = {
                                            onInspectPosUrl(
                                                tenant.posProvider,
                                                posUrlInput,
                                                tenant.posStoreId,
                                                posKeyInput,
                                            )
                                        },
                                    )
                                }
                            }

                            val activeParse = parseResult
                            if (activeParse != null) {
                                ImportReviewResultsSection(
                                    parseResult = activeParse,
                                    candidates = candidates,
                                    duplicateResolution = duplicateResolution,
                                    activeCountry = activeCountry,
                                    preferArabic = preferArabic,
                                    onResolutionChange = { nextRes ->
                                        duplicateResolution = nextRes
                                        candidates = CatalogImportParser.applyDuplicateResolution(candidates, nextRes)
                                    },
                                    onToggleSelect = { candId, checked ->
                                        candidates = candidates.map { c ->
                                            if (c.id == candId && !c.duplicateWithinBatch) c.copy(selected = checked) else c
                                        }
                                    },
                                    onToggleCandidateAvailability = { candId, avail ->
                                        candidates = candidates.map { c ->
                                            if (c.id == candId) {
                                                c.copy(draft = c.draft.copy(isAvailable = avail))
                                            } else {
                                                c
                                            }
                                        }
                                    },
                                )
                            }
                        }

                        // Footer bar
                        HorizontalDivider(color = semanticColors.hairline)
                        val selectedCount = candidates.count { it.selected && !it.duplicateWithinBatch }
                        Surface(color = MaterialTheme.colorScheme.surface) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text(if (preferArabic) "إلغاء" else "Cancel")
                                }
                                Button(
                                    onClick = {
                                        onConfirmPublish(candidates, duplicateResolution)
                                        onDismiss()
                                    },
                                    enabled = !isPublishingBatch && selectedCount > 0,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("import_confirm_publish_button"),
                                ) {
                                    if (isPublishingBatch) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(
                                        if (preferArabic) {
                                            "اعتماد ونشر ($selectedCount) ✓"
                                        } else {
                                            "Publish Reviewed ($selectedCount) ✓"
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PasteImportSourcePanel(
    preferArabic: Boolean,
    pasteText: String,
    onTextChange: (String) -> Unit,
    onLoadCsvTemplate: () -> Unit,
    onLoadJsonTemplate: () -> Unit,
    onParseClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedButton(
                onClick = onLoadCsvTemplate,
                shape = RoundedCornerShape(50),
                modifier = Modifier.defaultMinSize(minHeight = 40.dp),
            ) {
                Text(if (preferArabic) "تعبئة مثال CSV" else "CSV Sample")
            }
            OutlinedButton(
                onClick = onLoadJsonTemplate,
                shape = RoundedCornerShape(50),
                modifier = Modifier.defaultMinSize(minHeight = 40.dp),
            ) {
                Text(if (preferArabic) "تعبئة مثال JSON" else "JSON Sample")
            }
        }
        OutlinedTextField(
            value = pasteText,
            onValueChange = onTextChange,
            label = {
                Text(
                    if (preferArabic) "ألصق بيانات المنتجات (JSON أو CSV / Excel منسوخ)" else "Paste Products (JSON, CSV, or copied Excel rows)",
                )
            },
            placeholder = {
                Text(
                    if (preferArabic) "name_ar,name_en,category,price,sku,stock\nشاورما دجاج,Chicken Shawarma,مشويات,2.500,SKU-1,10"
                    else "name_ar,name_en,category,price,sku,stock",
                )
            },
            minLines = 5,
            maxLines = 9,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("import_paste_input"),
        )
        Button(
            onClick = onParseClick,
            enabled = pasteText.isNotBlank(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("import_parse_text_button"),
        ) {
            Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (preferArabic) "تحليل ومعاينة قبل الإرسال" else "Parse & Review Before Sending")
        }
    }
}

@Composable
private fun FileUploadSourcePanel(
    preferArabic: Boolean,
    filePickError: String?,
    lastSourceLabel: String?,
    detectedFormat: String?,
    onPickFileClick: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semanticColors.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (preferArabic) {
                    "يدعم ملفات Excel (.xlsx / XML .xls) وملفات CSV و JSON بأسماء أعمدة عربية أو إنجليزية."
                } else {
                    "Supports Excel (.xlsx / XML .xls), CSV/TSV, and JSON files with Arabic or English columns."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onPickFileClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("import_pick_file_button"),
            ) {
                Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (preferArabic) "اختيار ملف من الجهاز (JSON / CSV / Excel)" else "Choose File (JSON / CSV / Excel)")
            }
            if (!lastSourceLabel.isNullOrBlank()) {
                Text(
                    text = if (preferArabic) {
                        "الملف المقروء: $lastSourceLabel (${detectedFormat.orEmpty()})"
                    } else {
                        "Loaded file: $lastSourceLabel (${detectedFormat.orEmpty()})"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = semanticColors.syncActive,
                )
            }
            if (!filePickError.isNullOrBlank()) {
                Text(
                    text = filePickError,
                    style = MaterialTheme.typography.bodySmall,
                    color = semanticColors.priorityHigh,
                )
            }
        }
    }
}

@Composable
private fun PosUrlInspectPanel(
    preferArabic: Boolean,
    posProvider: String,
    posUrl: String,
    posApiKey: String,
    isLoading: Boolean,
    onPosUrlChange: (String) -> Unit,
    onPosApiKeyChange: (String) -> Unit,
    onFetchClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = posUrl,
            onValueChange = onPosUrlChange,
            label = { Text(if (preferArabic) "رابط مكتبة المنتجات / الكاشير ($posProvider)" else "Live POS / Library URL ($posProvider)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("import_pos_url_input"),
        )
        OutlinedTextField(
            value = posApiKey,
            onValueChange = onPosApiKeyChange,
            label = { Text(if (preferArabic) "مفتاح API (اختياري إذا تغير عن المحفوظ)" else "API Key (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = onFetchClick,
            enabled = !isLoading && posUrl.isNotBlank(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("import_fetch_url_button"),
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                if (isLoading) {
                    if (preferArabic) "جاري سحب البيانات الحية وفحص العدد..." else "Fetching live catalog..."
                } else {
                    if (preferArabic) "فحص ومعاينة المنتجات الحية من الرابط" else "Verify & Preview Live Library Items"
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportReviewResultsSection(
    parseResult: CatalogImportParseResult,
    candidates: List<CatalogImportCandidate>,
    duplicateResolution: DuplicateResolution,
    activeCountry: CountrySetting,
    preferArabic: Boolean,
    onResolutionChange: (DuplicateResolution) -> Unit,
    onToggleSelect: (String, Boolean) -> Unit,
    onToggleCandidateAvailability: (String, Boolean) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val uniqueCandidates = candidates.filterNot { it.duplicateWithinBatch }
    val totalParsed = uniqueCandidates.size
    val newCount = uniqueCandidates.count { !it.isDuplicate }
    val dupCount = candidates.count { it.isDuplicate || it.duplicateWithinBatch }
    val pausedCount = uniqueCandidates.count { !it.draft.isAvailable }
    val offerCount = uniqueCandidates.count { it.draft.discountedPrice != null && it.draft.discountedPrice < it.draft.price }
    val categoryCount = maxOf(
        parseResult.categoryCount,
        candidates.mapNotNull { it.draft.category.trim().takeIf(String::isNotBlank)?.lowercase() }.distinct().size,
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider(color = semanticColors.hairline)

        // Status & KPI summary
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (parseResult.httpError == null && totalParsed > 0) {
                semanticColors.syncContainer.copy(alpha = 0.45f)
            } else {
                semanticColors.priorityHighContainer.copy(alpha = 0.6f)
            },
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .testTag("import_review_summary"),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (parseResult.httpError == null && totalParsed > 0) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = if (parseResult.httpError == null && totalParsed > 0) semanticColors.syncActive else semanticColors.priorityHigh,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (preferArabic) {
                            "نتيجة الفحص (${parseResult.detectedFormat.ifBlank { "Live" }}${parseResult.httpCode?.let { " · HTTP $it" }.orEmpty()}): " +
                                "$totalParsed صنف · $offerCount عرض · $categoryCount تصنيف · $newCount جديد · $dupCount مكرر · $pausedCount موقوف"
                        } else {
                            "Verified (${parseResult.detectedFormat.ifBlank { "Live" }}${parseResult.httpCode?.let { " · HTTP $it" }.orEmpty()}): " +
                                "$totalParsed items · $offerCount offers · $categoryCount categories · $newCount new · $dupCount duplicate · $pausedCount paused"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (parseResult.errors.isNotEmpty()) {
                    parseResult.errors.take(3).forEach { err ->
                        Text(
                            text = "• $err",
                            style = MaterialTheme.typography.bodySmall,
                            color = semanticColors.priorityHigh,
                        )
                    }
                    if (parseResult.errors.size > 3) {
                        Text(
                            text = if (preferArabic) "...و ${parseResult.errors.size - 3} ملاحظات أخرى" else "...and ${parseResult.errors.size - 3} more row errors",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (totalParsed > 0) {
            // Deduplication strategy selector
            Text(
                text = if (preferArabic) "معالجة الأصناف المكررة (بالـ SKU أو الاسم):" else "Duplicate Handling (SKU or Name match):",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    DuplicateResolution.SKIP to (if (preferArabic) "تخطي المكررات (منع التكرار)" else "Skip Duplicates"),
                    DuplicateResolution.UPDATE_EXISTING to (if (preferArabic) "تحديث الموجود بالسعر/المخزون" else "Update Existing In-Place"),
                ).forEach { (resOption, label) ->
                    val active = duplicateResolution == resOption
                    Surface(
                        onClick = { onResolutionChange(resOption) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else semanticColors.hairline),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .testTag("import_dedupe_${resOption.name.lowercase()}"),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Preview rows
            candidates.forEachIndexed { idx, cand ->
                val d = cand.draft
                val resolvedType = when {
                    d.isService -> CatalogType.SERVICE
                    d.itemType != null -> d.itemType
                    else -> CatalogType.PRODUCT
                }
                val typeLabel = when (resolvedType) {
                    CatalogType.SERVICE -> if (preferArabic) "خدمة" else "Service"
                    CatalogType.MEAL -> if (preferArabic) "وجبة" else "Meal"
                    else -> if (preferArabic) "منتج" else "Product"
                }
                val fallbackIcon = when (resolvedType) {
                    CatalogType.SERVICE -> Icons.Outlined.RoomService
                    CatalogType.MEAL -> Icons.Outlined.Restaurant
                    else -> Icons.Outlined.Inventory2
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (cand.isDuplicate || cand.duplicateWithinBatch) semanticColors.priorityMedium.copy(alpha = 0.55f) else semanticColors.hairline,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Checkbox(
                            checked = cand.selected,
                            enabled = !cand.duplicateWithinBatch,
                            onCheckedChange = { onToggleSelect(cand.id, it) },
                            modifier = Modifier.testTag("import_candidate_select_$idx"),
                        )
                        if (d.imageUrl.isNotBlank()) {
                            AsyncImage(
                                model = d.imageUrl,
                                contentDescription = if (preferArabic) d.nameAr.ifBlank { d.nameEn } else d.nameEn.ifBlank { d.nameAr },
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .testTag("import_candidate_image_$idx"),
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                Icon(
                                    imageVector = fallbackIcon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (preferArabic) d.nameAr.ifBlank { d.nameEn } else d.nameEn.ifBlank { d.nameAr },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Text(
                                        text = typeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                val badgeText = when {
                                    cand.duplicateWithinBatch -> if (preferArabic) "مكرر بالملف" else "Dup in batch"
                                    cand.isDuplicate -> if (preferArabic) "موجود مسبقاً" else "Duplicate"
                                    else -> if (preferArabic) "جديد" else "New"
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (cand.isDuplicate || cand.duplicateWithinBatch) {
                                        semanticColors.priorityMediumContainer
                                    } else {
                                        semanticColors.syncContainer
                                    },
                                ) {
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (cand.isDuplicate || cand.duplicateWithinBatch) semanticColors.priorityMedium else semanticColors.syncActive,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            val metaLine = buildList {
                                if (d.category.isNotBlank()) add(d.category)
                                if (d.externalSku.isNotBlank()) add("SKU: ${d.externalSku}")
                                d.stockQty?.let { qty ->
                                    add(if (preferArabic) "المخزون: $qty" else "Stock: $qty")
                                }
                            }.joinToString(" · ")
                            if (metaLine.isNotBlank()) {
                                Text(
                                    text = metaLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (d.description.isNotBlank()) {
                                Text(
                                    text = d.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = formatCurrencyAmount(d.discountedPrice ?: d.price, activeCountry.currencyDecimals, activeCountry.currencyCode),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = semanticColors.syncActive,
                                )
                                if (d.discountedPrice != null && d.discountedPrice < d.price) {
                                    Text(
                                        text = formatCurrencyAmount(d.price, activeCountry.currencyDecimals, activeCountry.currencyCode),
                                        style = MaterialTheme.typography.labelSmall,
                                        textDecoration = TextDecoration.LineThrough,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (d.isAvailable) {
                                    if (preferArabic) "متاح" else "Active"
                                } else {
                                    if (preferArabic) "موقوف" else "Paused"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (d.isAvailable) semanticColors.syncActive else semanticColors.priorityHigh,
                            )
                            Switch(
                                checked = d.isAvailable,
                                onCheckedChange = { onToggleCandidateAvailability(cand.id, it) },
                                modifier = Modifier.testTag("import_candidate_avail_$idx"),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun readUriBytesAndName(context: Context, uri: Uri): Result<Pair<String, ByteArray>> {
    return runCatching {
        var displayName = "catalog_import"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    displayName = cursor.getString(idx)?.takeIf { it.isNotBlank() } ?: displayName
                }
            }
        }
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Unable to open selected file stream")
        displayName to bytes
    }
}
