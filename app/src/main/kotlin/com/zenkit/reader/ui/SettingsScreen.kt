package com.zenkit.reader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.reader.BuildConfig
import com.zenkit.reader.data.SourceIssue
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.online.BookSource
import com.zenkit.reader.domain.tts.TtsUiState
import com.zenkit.reader.ui.components.ReaderCard
import com.zenkit.reader.ui.components.ReaderIcon
import com.zenkit.reader.ui.components.ReaderIconButton
import com.zenkit.reader.ui.components.ReaderIconKind
import com.zenkit.reader.ui.components.ReaderSettingsContent
import com.zenkit.reader.ui.components.SectionHeader
import com.zenkit.reader.ui.components.TtsEngineStatusBlock
import com.zenkit.reader.ui.components.TtsSpeedChips
import com.zenkit.reader.ui.components.TtsVoiceChips
import com.zenkit.reader.ui.theme.LocalReaderPalette
import com.zenkit.reader.ui.theme.ReaderShapes
import com.zenkit.reader.ui.theme.ReaderSpacing

/**
 * 设置页：按「阅读外观 / 文字排版 / 字体 / 书架排序 / 听书 / 书源 / 数据 / 关于」场景分组，
 * 每组一张卡片呈现，控件样式与阅读页排版抽屉保持一致。
 */
@Composable
fun SettingsScreen(
    state: ShelfUiState,
    sources: List<BookSource>,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onOpenOnlineSearch: () -> Unit,
    onSettingsChange: (ReaderSettings) -> Unit,
    onImportFont: () -> Unit,
    onDeleteFont: (Long) -> Unit,
    ttsState: TtsUiState = TtsUiState(),
    onPrepareTts: () -> Unit = {},
    onRetryTts: () -> Unit = {},
    sourceIssues: List<SourceIssue> = emptyList(),
    onRestoreDemoSource: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
) {
    val palette = LocalReaderPalette.current
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) { onPrepareTts() }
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
                        text = "设置",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.text,
                    )
                    Text(
                        text = "按使用场景分组 · 修改即时生效",
                        color = palette.muted,
                        fontSize = 12.sp,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = ReaderSpacing.screen),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ReaderSettingsContent(
                    settings = state.settings,
                    onSettingsChange = onSettingsChange,
                    showShelfSort = true,
                    customFonts = state.customFonts,
                    importingFont = state.importingFont,
                    onImportFont = onImportFont,
                    onDeleteFont = onDeleteFont,
                )

                ReaderCard {
                    SectionHeader(
                        title = "听书（TTS）",
                        subtitle = "调用系统自带的文字转语音引擎朗读正文，不内置语音包、不新增依赖与权限",
                    )
                    Spacer(Modifier.height(10.dp))
                    TtsEngineStatusBlock(state = ttsState, onRetry = onRetryTts)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "语速",
                        color = palette.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(8.dp))
                    TtsSpeedChips(
                        selected = state.settings.ttsSpeed,
                        onSelect = { speed -> onSettingsChange(state.settings.copy(ttsSpeed = speed)) },
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "音色",
                        color = palette.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when {
                            !ttsState.engineReady -> "检测到系统语音引擎后显示可选音色，默认跟随系统"
                            ttsState.voices.isEmpty() -> "系统未提供可选中文音色，将使用默认中文语音"
                            else -> "共 ${ttsState.voices.size} 个中文音色，默认跟随系统"
                        },
                        color = palette.muted,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    TtsVoiceChips(
                        selectedVoice = state.settings.ttsVoice,
                        voices = ttsState.voices,
                        onSelect = { voice -> onSettingsChange(state.settings.copy(ttsVoice = voice)) },
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "阅读页底部「听书」按钮可播放 / 暂停 / 停止、切换上一段 / 下一段；朗读进度会同步到阅读位置，读完本章自动接下一章。切到后台或来电、其他音频占用时会自动暂停，回到应用点击继续即可恢复。\n无可用语音引擎或缺少中文语音数据时，听书会给出明确提示并降级为仅阅读，其余功能不受影响；可在系统设置 → 辅助功能 → 文字转语音（TTS）中安装或启用系统引擎并下载中文语音数据，再回到本页重试检测。",
                        color = palette.muted,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                    )
                }

                val enabledSources = sources.count { it.enabled }
                ReaderCard {
                    SectionHeader(
                        title = "书源",
                        subtitle = "已启用 $enabledSources / 共 ${sources.size} 个书源",
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "联网仅用于你添加并启用的书源：应用不内置任何盗版或破解书源，内置示例书源仅作规则演示。",
                        color = palette.muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                    if (sources.isEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "当前没有书源：可以导入自研 JSON 书源，或先恢复内置示例书源体验在线搜索。",
                            color = palette.muted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                    if (sourceIssues.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "有 ${sourceIssues.size} 个书源无法解析，已跳过且不会参与搜索：",
                            color = palette.danger,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        sourceIssues.take(3).forEach { issue ->
                            Text(
                                text = "· ${issue.name}（${issue.sourceKey}）：${issue.message}",
                                color = palette.danger,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                    if (sources.isEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        TextButton(
                            onClick = onRestoreDemoSource,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                        ) {
                            Text("恢复示例书源", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ReaderShapes.Pill)
                            .background(palette.onlineSoft)
                            .clickable(role = Role.Button, onClick = onOpenOnlineSearch)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ReaderIcon(
                            kind = ReaderIconKind.Globe,
                            contentDescription = null,
                            tint = palette.onOnlineSoft,
                            size = 18.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "在线搜索与书源管理",
                            color = palette.onOnlineSoft,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        ReaderIcon(
                            kind = ReaderIconKind.ChevronRight,
                            contentDescription = null,
                            tint = palette.onOnlineSoft,
                            size = 18.dp,
                        )
                    }
                }

                ReaderCard {
                    SectionHeader(
                        title = "数据",
                        subtitle = "书籍、进度与设置只保存在本机，卸载应用会一并删除",
                    )
                    Spacer(Modifier.height(10.dp))
                    DataRow(
                        label = "书籍总数",
                        value = "${state.totalBooks} 本（本地 ${state.localBooks} · 在线 ${state.onlineBooks}）",
                    )
                    DataRow(label = "书架分组", value = "${state.groups.size} 个")
                    DataRow(label = "自定义字体", value = "${state.customFonts.size} 个")
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(ReaderShapes.Pill)
                                .background(palette.accentSoft)
                                .clickable(role = Role.Button, onClick = onExportBackup)
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ReaderIcon(
                                kind = ReaderIconKind.Folder,
                                contentDescription = null,
                                tint = palette.onAccentSoft,
                                size = 15.dp,
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("导出备份", color = palette.onAccentSoft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            modifier = Modifier
                                .clip(ReaderShapes.Pill)
                                .background(palette.surfaceAlt)
                                .clickable(role = Role.Button, onClick = onImportBackup)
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
                            Text("导入备份", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "备份为带版本号与校验值的 JSON 文件，包含书架、进度、书签、分组、书源与设置（不含书籍正文文件）。恢复前会先校验完整性，校验失败不改动任何本机数据；恢复会覆盖同名设置与匹配书籍的进度/书签，本机不存在的书会跳过。",
                        color = palette.muted,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "TXT / EPUB 文件、在线章节缓存、书架、进度、书签、书源与设置均保存在应用私有目录与本地数据库，不含账号、云同步、广告与统计。",
                        color = palette.muted,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                    )
                }

                ReaderCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(ReaderShapes.Control)
                                .background(palette.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            ReaderIcon(
                                kind = ReaderIconKind.Book,
                                contentDescription = null,
                                tint = palette.onAccentSoft,
                                size = 24.dp,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "阅读",
                                color = palette.text,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "版本 ${BuildConfig.VERSION_NAME}",
                                color = palette.muted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "本地优先的安卓小说阅读器，支持 TXT / EPUB 与用户自行导入的在线书源；界面全中文，无账号、无广告、无统计。",
                        color = palette.muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "许可证：Apache License 2.0 · Copyright 2026 H1S97X",
                        color = palette.muted,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun DataRow(label: String, value: String) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = palette.muted,
            fontSize = 13.sp,
            modifier = Modifier.width(84.dp),
        )
        Text(
            text = value,
            color = palette.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
    }
}
