package com.zenkit.reader.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.reader.data.SourceIssue
import com.zenkit.reader.data.SourceSaveOutcome
import com.zenkit.reader.domain.online.BookSource
import com.zenkit.reader.domain.online.BookSourceParser
import com.zenkit.reader.domain.online.OnlineSearchItem
import com.zenkit.reader.ui.components.ReaderBottomSheet
import com.zenkit.reader.ui.components.ReaderCard
import com.zenkit.reader.ui.components.ReaderIcon
import com.zenkit.reader.ui.components.ReaderIconButton
import com.zenkit.reader.ui.components.ReaderIconKind
import com.zenkit.reader.ui.components.ReaderPrimaryButton
import com.zenkit.reader.ui.components.ReaderSearchField
import com.zenkit.reader.ui.components.ReaderSwitch
import com.zenkit.reader.ui.components.SkeletonBox
import com.zenkit.reader.ui.components.TagPill
import com.zenkit.reader.ui.theme.LocalReaderPalette
import com.zenkit.reader.ui.theme.ReaderShapes
import com.zenkit.reader.ui.theme.ReaderSpacing
import java.io.ByteArrayOutputStream

/** 本地书源 JSON 文件的大小上限（字节）。 */
private const val MAX_SOURCE_FILE_BYTES = 512 * 1024

private val SOURCE_FILE_MIME_TYPES = arrayOf("application/json", "text/*", "application/octet-stream")

internal fun readSourceFileText(context: Context, uri: Uri): String {
    val stream = context.contentResolver.openInputStream(uri)
        ?: throw IllegalStateException("无法读取所选文件")
    return stream.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (output.size() + read > MAX_SOURCE_FILE_BYTES) {
                throw IllegalStateException("书源文件超过 512KB 上限")
            }
            output.write(buffer, 0, read)
        }
        output.toString("UTF-8")
    }
}

/**
 * 在线搜索页：搜索全部启用的书源并把结果加入书架；
 * 通过「书源管理」导入（粘贴 JSON 或 SAF 选择文件）、编辑、启停与删除书源。
 */
@Composable
fun OnlineSearchScreen(
    state: OnlineSearchUiState,
    sources: List<BookSource>,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onAddBook: (OnlineSearchItem) -> Unit,
    onImportSource: (String, (SourceSaveOutcome) -> Unit) -> Unit,
    onUpdateSource: (Long, String, (SourceSaveOutcome) -> Unit) -> Unit,
    onSetSourceEnabled: (Long, Boolean) -> Unit,
    onDeleteSource: (Long) -> Unit,
    sourceIssues: List<SourceIssue> = emptyList(),
    onRestoreDemoSource: () -> Unit = {},
) {
    val palette = LocalReaderPalette.current
    val context = LocalContext.current
    var showSources by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var editingSource by remember { mutableStateOf<BookSource?>(null) }
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    var sourceFeedback by remember { mutableStateOf<String?>(null) }

    val sourceFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { readSourceFileText(context, uri) }.getOrElse { error ->
                sourceFeedback = "读取书源文件失败：${error.message ?: "无法读取"}"
                showSources = true
                null
            }
            if (text != null) {
                onImportSource(text) { outcome ->
                    when (outcome) {
                        is SourceSaveOutcome.Success -> {
                            sourceFeedback = null
                            showSources = true
                        }
                        is SourceSaveOutcome.Failure -> {
                            sourceFeedback = "导入书源文件失败：${outcome.message}"
                            showSources = true
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = palette.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 14.dp, end = ReaderSpacing.screen, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReaderIconButton(
                    kind = ReaderIconKind.Back,
                    contentDescription = "返回书架",
                    onClick = onBack,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "在线搜索",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.text,
                    )
                    Text(
                        text = "发现好书 · 由你启用的书源提供",
                        color = palette.muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(ReaderShapes.Pill)
                        .background(palette.accentSoft)
                        .clickable(role = Role.Button) {
                            sourceFeedback = null
                            pendingDeleteId = null
                            showSources = true
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReaderIcon(
                        kind = ReaderIconKind.Folder,
                        contentDescription = null,
                        tint = palette.onAccentSoft,
                        size = 16.dp,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "书源管理（${sources.size}）",
                        color = palette.onAccentSoft,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ReaderSpacing.screen),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ReaderCard(
                    color = palette.surface,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Row {
                        ReaderIcon(
                            kind = ReaderIconKind.Info,
                            contentDescription = null,
                            tint = palette.online,
                            size = 16.dp,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "联网仅用于你添加并启用的书源：应用不内置任何盗版或破解书源，内置示例书源仅作规则演示。\n" +
                                    "书源规则及所访问的内容由你自行负责，请遵守当地法律与站点条款。",
                                color = palette.muted,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                            if (sources.none { it.enabled }) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "当前没有启用的书源，请先在「书源管理」导入并启用。",
                                    color = palette.danger,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReaderSearchField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        placeholder = "输入书名或作者",
                        onClear = { onQueryChange("") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { if (!state.searching) onSubmitSearch() }),
                        modifier = Modifier.weight(1f),
                    )
                    ReaderPrimaryButton(
                        text = "搜索",
                        onClick = onSubmitSearch,
                        enabled = !state.searching && state.query.isNotBlank(),
                    )
                }
            }
            if (state.searching) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ReaderSpacing.screen),
                        color = palette.accent,
                        trackColor = palette.surfaceAlt,
                    )
                    Text(
                        text = "正在搜索…",
                        color = palette.muted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = ReaderSpacing.screen),
                    )
                    OnlineResultSkeleton()
                }
            }
            state.error?.let { error ->
                Text(
                    text = error,
                    color = palette.danger,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = ReaderSpacing.screen, vertical = 6.dp),
                )
            }
            if (state.errors.isNotEmpty()) {
                ReaderCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ReaderSpacing.screen, vertical = 6.dp),
                    color = palette.dangerSoft,
                    contentPadding = PaddingValues(12.dp),
                    outlined = false,
                ) {
                    Text(text = "部分书源搜索失败：", color = palette.muted, fontSize = 12.sp)
                    Spacer(Modifier.height(3.dp))
                    state.errors.forEach { error ->
                        Text(
                            text = "${error.sourceName}：${error.message}",
                            color = palette.danger,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
            }
            if (state.searching) {
                // 搜索中由上方进度条与骨架行展示，不渲染结果列表。
            } else if (state.completed && state.error == null && state.results.isEmpty() && state.errors.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(ReaderShapes.Panel)
                                .background(palette.surfaceAlt),
                            contentAlignment = Alignment.Center,
                        ) {
                            ReaderIcon(ReaderIconKind.Search, contentDescription = null, tint = palette.muted, size = 30.dp)
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "没有找到相关书籍，换个关键词或检查书源规则。",
                            color = palette.muted,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else if (state.results.isEmpty() && state.query.isBlank() && state.error == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .clip(ReaderShapes.Panel)
                                .background(palette.onlineSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            ReaderIcon(ReaderIconKind.Globe, contentDescription = null, tint = palette.onOnlineSoft, size = 40.dp)
                        }
                        Spacer(Modifier.height(18.dp))
                        if (sources.isEmpty()) {
                            Text(
                                text = "还没有书源",
                                color = palette.text,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "导入自研 JSON 书源后才能在线搜索；\n也可以先恢复内置示例书源，体验搜索流程。",
                                color = palette.muted,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .clip(ReaderShapes.Pill)
                                        .background(palette.accentSoft)
                                        .clickable(role = Role.Button) {
                                            sourceFeedback = null
                                            pendingDeleteId = null
                                            showSources = true
                                        }
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ReaderIcon(
                                        kind = ReaderIconKind.Plus,
                                        contentDescription = null,
                                        tint = palette.onAccentSoft,
                                        size = 15.dp,
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text("导入书源", color = palette.onAccentSoft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(ReaderShapes.Pill)
                                        .background(palette.surfaceAlt)
                                        .clickable(role = Role.Button, onClick = onRestoreDemoSource)
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("恢复示例书源", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        } else {
                            Text(
                                text = "从你启用的书源中搜索",
                                color = palette.text,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "输入书名或作者，一次检索全部已启用书源；\n结果加入书架后可按需缓存整本离线阅读。",
                                color = palette.muted,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TagPill(
                                    text = "已启用 ${sources.count { it.enabled }} 个书源",
                                    container = palette.surfaceAlt,
                                    content = palette.text,
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(start = ReaderSpacing.screen, end = ReaderSpacing.screen, top = 6.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.results, key = { "${it.sourceId}|${it.bookUrl}" }) { item ->
                        OnlineResultRow(
                            item = item,
                            added = item.bookUrl in state.addedUrls,
                            adding = state.addingUrl == item.bookUrl,
                            addDisabled = state.addingUrl != null,
                            onAdd = { onAddBook(item) },
                        )
                    }
                }
            }
        }
    }

    if (showSources) {
        SourceManageDialog(
            sources = sources,
            feedback = sourceFeedback,
            pendingDeleteId = pendingDeleteId,
            onPendingDeleteChange = { pendingDeleteId = it },
            onDismiss = {
                showSources = false
                pendingDeleteId = null
            },
            onOpenPasteImport = {
                sourceFeedback = null
                showImport = true
            },
            onOpenFileImport = {
                sourceFeedback = null
                runCatching { sourceFilePicker.launch(SOURCE_FILE_MIME_TYPES) }
                    .onFailure { sourceFeedback = "无法打开文件选择器：${it.message ?: "未知错误"}" }
            },
            onEdit = { editingSource = it },
            onDelete = { id ->
                pendingDeleteId = null
                onDeleteSource(id)
            },
            onSetEnabled = onSetSourceEnabled,
            sourceIssues = sourceIssues,
            onRestoreDemoSource = onRestoreDemoSource,
        )
    }

    if (showImport) {
        ImportSourceDialog(
            onDismiss = { showImport = false },
            onImport = onImportSource,
        )
    }

    editingSource?.let { source ->
        EditSourceDialog(
            source = source,
            onDismiss = { editingSource = null },
            onSave = onUpdateSource,
        )
    }
}

@Composable
private fun OnlineResultSkeleton() {
    val palette = LocalReaderPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ReaderSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(3) {
            ReaderCard(color = palette.surface, contentPadding = PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SkeletonBox(
                        modifier = Modifier.size(width = 48.dp, height = 64.dp),
                        shape = ReaderShapes.Cover,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        SkeletonBox(
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .height(13.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        SkeletonBox(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(10.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    SkeletonBox(
                        modifier = Modifier
                            .width(64.dp)
                            .height(28.dp),
                        shape = ReaderShapes.Pill,
                    )
                }
            }
        }
    }
}

@Composable
private fun OnlineResultRow(
    item: OnlineSearchItem,
    added: Boolean,
    adding: Boolean,
    addDisabled: Boolean,
    onAdd: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    val enabled = !added && !addDisabled
    ReaderCard(
        color = palette.surface,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverPlaceholder(title = item.title, width = 48.dp, height = 64.dp, fontSize = 19)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TagPill(text = "在线", container = palette.onlineSoft, content = palette.onOnlineSoft)
                    TagPill(text = item.sourceName, container = palette.surfaceAlt, content = palette.muted)
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = item.title,
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                val author = item.author?.takeIf { it.isNotBlank() } ?: "未知作者"
                Text(
                    text = "$author · ${item.sourceName}",
                    color = palette.muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(ReaderShapes.Pill)
                    .background(if (enabled) palette.accent else palette.surfaceAlt)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onAdd)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(
                    text = when {
                        added -> "已在书架"
                        adding -> "加入中…"
                        else -> "加入书架"
                    },
                    color = if (enabled) palette.onAccent else palette.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SourceManageDialog(
    sources: List<BookSource>,
    feedback: String?,
    pendingDeleteId: Long?,
    onPendingDeleteChange: (Long?) -> Unit,
    onDismiss: () -> Unit,
    onOpenPasteImport: () -> Unit,
    onOpenFileImport: () -> Unit,
    onEdit: (BookSource) -> Unit,
    onDelete: (Long) -> Unit,
    onSetEnabled: (Long, Boolean) -> Unit,
    sourceIssues: List<SourceIssue>,
    onRestoreDemoSource: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    ReaderBottomSheet(onDismissRequest = onDismiss) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = ReaderSpacing.screen, end = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "书源管理（${sources.size}）",
                color = palette.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            ReaderIconButton(
                kind = ReaderIconKind.Close,
                contentDescription = "关闭",
                onClick = onDismiss,
                size = 34.dp,
                iconSize = 17.dp,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ReaderSpacing.screen)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "仅内置一个公版站点示例书源，不提供任何盗版或破解书源；导入的书源规则与内容由你自行负责，" +
                    "禁用或删除后应用不会再访问对应站点。",
                color = palette.muted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .clip(ReaderShapes.Pill)
                        .background(palette.accentSoft)
                        .clickable(role = Role.Button, onClick = onOpenPasteImport)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReaderIcon(
                        kind = ReaderIconKind.Plus,
                        contentDescription = null,
                        tint = palette.onAccentSoft,
                        size = 15.dp,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("粘贴 JSON 导入", color = palette.onAccentSoft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier
                        .clip(ReaderShapes.Pill)
                        .background(palette.surfaceAlt)
                        .clickable(role = Role.Button, onClick = onOpenFileImport)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReaderIcon(
                        kind = ReaderIconKind.Folder,
                        contentDescription = null,
                        tint = palette.text,
                        size = 15.dp,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("从文件导入", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .clip(ReaderShapes.Pill)
                        .background(palette.surfaceAlt)
                        .clickable(role = Role.Button, onClick = onRestoreDemoSource)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("恢复示例书源", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
            feedback?.let { message ->
                Text(
                    text = message,
                    color = palette.danger,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
            if (sourceIssues.isNotEmpty()) {
                ReaderCard(
                    color = palette.surfaceAlt,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Text(
                        text = "以下书源无法解析，已跳过且不会参与搜索：",
                        color = palette.danger,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    sourceIssues.forEach { issue ->
                        Text(
                            text = "· ${issue.name}（${issue.sourceKey}）：${issue.message}",
                            color = palette.danger,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            if (sources.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "还没有书源",
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "可通过上方「粘贴 JSON 导入」「从文件导入」添加自研书源，或点「恢复示例书源」恢复内置的公版站点示例书源。",
                        color = palette.muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
            sources.forEach { source ->
                SourceManageItem(
                    source = source,
                    confirmingDelete = pendingDeleteId == source.id,
                    onSetEnabled = { enabled -> onSetEnabled(source.id, enabled) },
                    onEdit = { onEdit(source) },
                    onAskDelete = { onPendingDeleteChange(source.id) },
                    onCancelDelete = { onPendingDeleteChange(null) },
                    onConfirmDelete = { onDelete(source.id) },
                )
            }
        }
    }
}

@Composable
private fun SourceManageItem(
    source: BookSource,
    confirmingDelete: Boolean,
    onSetEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onAskDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    ReaderCard(
        color = palette.background,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = source.definition.name,
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (source.builtInDemo) {
                        Spacer(Modifier.width(6.dp))
                        TagPill(text = "示例", container = palette.accentSoft, content = palette.onAccentSoft)
                    }
                }
                Text(
                    text = source.definition.baseUrl,
                    color = palette.muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ReaderSwitch(
                checked = source.enabled,
                onCheckedChange = onSetEnabled,
            )
        }
        if (source.definition.description.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = source.definition.description,
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (source.enabled) "已启用" else "已禁用",
                color = if (source.enabled) palette.online else palette.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            if (confirmingDelete) {
                TextButton(onClick = onCancelDelete) {
                    Text("取消", color = palette.muted, fontSize = 12.sp)
                }
                TextButton(onClick = onConfirmDelete) {
                    Text("确认删除", color = palette.danger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                TextButton(onClick = onEdit) {
                    Text("编辑", color = palette.accent, fontSize = 12.sp)
                }
                TextButton(onClick = onAskDelete) {
                    Text("删除", color = palette.danger, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ImportSourceDialog(
    onDismiss: () -> Unit,
    onImport: (String, (SourceSaveOutcome) -> Unit) -> Unit,
) {
    val palette = LocalReaderPalette.current
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        shape = ReaderShapes.Panel,
        titleContentColor = palette.text,
        textContentColor = palette.text,
        title = { Text("粘贴书源 JSON") },
        text = {
            Column {
                Text(
                    text = "书源需为自研 JSON 格式（format = \"zenkit-reader-source\"，version = 1）。" +
                        "导入前会校验字段、模板变量与选择器规则，并指出具体错误位置。",
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 150.dp, max = 240.dp),
                    placeholder = { Text("粘贴书源 JSON 内容", color = palette.muted, fontSize = 13.sp) },
                    shape = ReaderShapes.Field,
                    colors = readerSourceFieldColors(),
                )
                error?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        color = palette.danger,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    error = null
                    onImport(text) { outcome ->
                        when (outcome) {
                            is SourceSaveOutcome.Success -> onDismiss()
                            is SourceSaveOutcome.Failure -> error = outcome.message
                        }
                    }
                },
            ) {
                Text("导入", color = palette.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = palette.muted)
            }
        },
    )
}

@Composable
private fun EditSourceDialog(
    source: BookSource,
    onDismiss: () -> Unit,
    onSave: (Long, String, (SourceSaveOutcome) -> Unit) -> Unit,
) {
    val palette = LocalReaderPalette.current
    var text by remember(source.id, source.updatedAt) {
        mutableStateOf(BookSourceParser.encode(source.definition))
    }
    var error by remember(source.id) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        shape = ReaderShapes.Panel,
        titleContentColor = palette.text,
        textContentColor = palette.text,
        title = { Text("编辑书源") },
        text = {
            Column {
                Text(
                    text = "修改 JSON 规则后保存，保存前会重新校验并给出明确错误。",
                    color = palette.muted,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 300.dp),
                    shape = ReaderShapes.Field,
                    colors = readerSourceFieldColors(),
                )
                error?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        color = palette.danger,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    error = null
                    onSave(source.id, text) { outcome ->
                        when (outcome) {
                            is SourceSaveOutcome.Success -> onDismiss()
                            is SourceSaveOutcome.Failure -> error = outcome.message
                        }
                    }
                },
            ) {
                Text("保存", color = palette.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = palette.muted)
            }
        },
    )
}

@Composable
private fun readerSourceFieldColors() = LocalReaderPalette.current.let { palette ->
    OutlinedTextFieldDefaults.colors(
        focusedContainerColor = palette.background,
        unfocusedContainerColor = palette.background,
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.outline,
        cursorColor = palette.accent,
        focusedTextColor = palette.text,
        unfocusedTextColor = palette.text,
    )
}
