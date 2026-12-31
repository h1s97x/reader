package com.zenkit.reader.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.reader.data.SourceSaveOutcome
import com.zenkit.reader.domain.online.BookSource
import com.zenkit.reader.domain.online.BookSourceParser
import com.zenkit.reader.domain.online.OnlineSearchItem
import com.zenkit.reader.ui.components.ReaderIcon
import com.zenkit.reader.ui.components.ReaderIconKind
import com.zenkit.reader.ui.theme.LocalReaderPalette
import com.zenkit.reader.ui.theme.ReaderShapes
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
@OptIn(ExperimentalMaterial3Api::class)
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
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.background,
                    titleContentColor = palette.text,
                    navigationIconContentColor = palette.text,
                    actionIconContentColor = palette.text,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        ReaderIcon(ReaderIconKind.Back, contentDescription = "返回书架")
                    }
                },
                title = { Text("在线搜索") },
                actions = {
                    TextButton(
                        onClick = {
                            sourceFeedback = null
                            pendingDeleteId = null
                            showSources = true
                        },
                    ) {
                        ReaderIcon(ReaderIconKind.Folder, contentDescription = null, tint = palette.accent, size = 18.dp)
                        Spacer(Modifier.width(4.dp))
                        Text("书源管理（${sources.size}）", color = palette.accent, fontSize = 13.sp)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(ReaderShapes.Control)
                    .background(palette.surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("输入书名或作者", color = palette.muted, fontSize = 14.sp) },
                    leadingIcon = {
                        ReaderIcon(ReaderIconKind.Search, contentDescription = null, tint = palette.muted, size = 19.dp)
                    },
                    trailingIcon = if (state.query.isNotEmpty()) {
                        {
                            IconButton(onClick = { onQueryChange("") }) {
                                ReaderIcon(
                                    ReaderIconKind.Close,
                                    contentDescription = "清空搜索",
                                    tint = palette.muted,
                                    size = 18.dp,
                                )
                            }
                        }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { if (!state.searching) onSubmitSearch() }),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.surface,
                        unfocusedContainerColor = palette.surface,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.hairline,
                        cursorColor = palette.accent,
                        focusedTextColor = palette.text,
                        unfocusedTextColor = palette.text,
                    ),
                )
                Button(
                    onClick = onSubmitSearch,
                    enabled = !state.searching && state.query.isNotBlank(),
                    shape = ReaderShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                ) {
                    Text("搜索", fontWeight = FontWeight.SemiBold)
                }
            }
            if (state.searching) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    color = palette.accent,
                    trackColor = palette.surfaceAlt,
                )
                Text(
                    text = "正在搜索…",
                    color = palette.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            state.error?.let { error ->
                Text(
                    text = error,
                    color = palette.danger,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }
            if (state.errors.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(ReaderShapes.Control)
                        .background(palette.surface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(text = "部分书源搜索失败：", color = palette.muted, fontSize = 12.sp)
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
            if (state.completed && !state.searching && state.error == null &&
                state.results.isEmpty() && state.errors.isEmpty()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "没有找到相关书籍，换个关键词或检查书源规则。",
                        color = palette.muted,
                        fontSize = 13.sp,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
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
private fun OnlineResultRow(
    item: OnlineSearchItem,
    added: Boolean,
    adding: Boolean,
    addDisabled: Boolean,
    onAdd: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ReaderShapes.Control)
            .background(palette.surface)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverPlaceholder(title = item.title, width = 44.dp, height = 60.dp, fontSize = 18)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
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
                text = "$author · ${item.sourceName} · 在线",
                color = palette.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onAdd,
            enabled = !added && !addDisabled,
            shape = ReaderShapes.Pill,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                disabledContainerColor = palette.surfaceAlt,
                disabledContentColor = palette.muted,
            ),
        ) {
            Text(
                text = when {
                    added -> "已在书架"
                    adding -> "加入中…"
                    else -> "加入书架"
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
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
) {
    val palette = LocalReaderPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.text,
        textContentColor = palette.text,
        title = { Text("书源管理（${sources.size}）") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "仅内置一个公版站点示例书源，不提供任何盗版或破解书源；导入的书源规则与内容由你自行负责，" +
                        "禁用或删除后应用不会再访问对应站点。",
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onOpenPasteImport) {
                        Text("粘贴 JSON 导入", color = palette.accent, fontSize = 13.sp)
                    }
                    TextButton(onClick = onOpenFileImport) {
                        Text("从文件导入", color = palette.accent, fontSize = 13.sp)
                    }
                }
                feedback?.let { message ->
                    Text(
                        text = message,
                        color = palette.danger,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                if (sources.isEmpty()) {
                    Text(
                        text = "还没有书源，可通过上方按钮导入自研 JSON 书源。",
                        color = palette.muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", color = palette.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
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
                        Text(
                            text = "示例",
                            color = palette.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(ReaderShapes.Chip)
                                .background(palette.accentSoft)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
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
            Switch(
                checked = source.enabled,
                onCheckedChange = onSetEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = palette.onAccent,
                    checkedTrackColor = palette.accent,
                    uncheckedThumbColor = palette.muted,
                    uncheckedTrackColor = palette.surfaceAlt,
                ),
            )
        }
        if (source.definition.description.isNotBlank()) {
            Text(
                text = source.definition.description,
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (source.enabled) "已启用" else "已禁用",
                color = palette.muted,
                fontSize = 11.sp,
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
                    shape = RoundedCornerShape(12.dp),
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
                    shape = RoundedCornerShape(12.dp),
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
        unfocusedBorderColor = palette.hairline,
        cursorColor = palette.accent,
        focusedTextColor = palette.text,
        unfocusedTextColor = palette.text,
    )
}
