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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.reader.BuildConfig
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.online.BookSource
import com.zenkit.reader.ui.components.ReaderCard
import com.zenkit.reader.ui.components.ReaderIcon
import com.zenkit.reader.ui.components.ReaderIconButton
import com.zenkit.reader.ui.components.ReaderIconKind
import com.zenkit.reader.ui.components.ReaderSettingsContent
import com.zenkit.reader.ui.components.SectionHeader
import com.zenkit.reader.ui.theme.LocalReaderPalette
import com.zenkit.reader.ui.theme.ReaderShapes
import com.zenkit.reader.ui.theme.ReaderSpacing

/**
 * 设置页：按「阅读外观 / 文字排版 / 字体 / 书架排序 / 书源 / 数据 / 关于」场景分组，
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
) {
    val palette = LocalReaderPalette.current
    BackHandler(onBack = onBack)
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
