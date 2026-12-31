package com.zenkit.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.reader.domain.ReaderSettings
import com.zenkit.reader.domain.tts.TtsPlaybackStatus
import com.zenkit.reader.domain.tts.TtsUiState
import com.zenkit.reader.ui.components.ReaderBottomSheet
import com.zenkit.reader.ui.components.ReaderCard
import com.zenkit.reader.ui.components.ReaderIcon
import com.zenkit.reader.ui.components.ReaderIconButton
import com.zenkit.reader.ui.components.ReaderIconKind
import com.zenkit.reader.ui.components.SectionHeader
import com.zenkit.reader.ui.components.TagPill
import com.zenkit.reader.ui.components.TtsEngineStatusBlock
import com.zenkit.reader.ui.components.TtsSpeedChips
import com.zenkit.reader.ui.components.TtsVoiceChips
import com.zenkit.reader.ui.components.ttsStatusLabel
import com.zenkit.reader.ui.theme.LocalReaderPalette
import com.zenkit.reader.ui.theme.ReaderShapes
import com.zenkit.reader.ui.theme.ReaderSpacing

/** 阅读页「听书」抽屉：朗读状态与当前片段、播放 / 暂停 / 停止、上一段 / 下一段、语速与音色选择。 */
@Composable
fun TtsSheet(
    state: TtsUiState,
    settings: ReaderSettings,
    onDismiss: () -> Unit,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    onSettingsChange: (ReaderSettings) -> Unit,
) {
    val palette = LocalReaderPalette.current
    ReaderBottomSheet(onDismissRequest = onDismiss) {
        SheetHeader(title = "听书", onDismiss = onDismiss)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ReaderSpacing.screen)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TtsStatusCard(state = state)
            if (state.status == TtsPlaybackStatus.Unavailable) {
                TtsEngineStatusBlock(state = state, onRetry = onRetry)
            }
            TtsTransportRow(
                state = state,
                onToggle = onToggle,
                onStop = onStop,
                onPrev = onPrev,
                onNext = onNext,
            )
            ReaderCard(contentPadding = PaddingValues(14.dp)) {
                SectionHeader(
                    title = "语速",
                    subtitle = "朗读中切换会从当前段开头按新语速重读",
                )
                Spacer(Modifier.height(10.dp))
                TtsSpeedChips(
                    selected = settings.ttsSpeed,
                    onSelect = { speed -> onSettingsChange(settings.copy(ttsSpeed = speed)) },
                )
            }
            ReaderCard(contentPadding = PaddingValues(14.dp)) {
                val voiceSubtitle = when {
                    !state.engineReady -> "检测到系统语音引擎后显示可选音色"
                    state.voices.isEmpty() -> "系统未提供可选中文音色，将使用默认中文语音"
                    else -> "共 ${state.voices.size} 个中文音色，朗读中切换会从当前段开头重读"
                }
                SectionHeader(title = "音色", subtitle = voiceSubtitle)
                Spacer(Modifier.height(10.dp))
                TtsVoiceChips(
                    selectedVoice = settings.ttsVoice,
                    voices = state.voices,
                    onSelect = { voice -> onSettingsChange(settings.copy(ttsVoice = voice)) },
                )
            }
            Text(
                text = "听书使用系统自带的文字转语音（TextToSpeech）引擎，不内置语音包、不新增依赖与权限。切到后台或来电、其他音频占用时会自动暂停，回到应用点击继续即可恢复；朗读进度会跟随到当前页，读完本章自动接下一章。",
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 17.sp,
            )
        }
    }
}

@Composable
private fun TtsStatusCard(state: TtsUiState) {
    val palette = LocalReaderPalette.current
    val active = state.sessionActive || state.status == TtsPlaybackStatus.Speaking
    ReaderCard(color = palette.surfaceAlt, outlined = false, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TagPill(
                text = ttsStatusLabel(state),
                container = if (active) palette.accentSoft else palette.surface,
                content = if (active) palette.onAccentSoft else palette.muted,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (state.segmentCount > 0) "第 ${state.segmentIndex + 1} / ${state.segmentCount} 段" else "未开始",
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        if (state.segmentCount > 0) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (state.segmentIndex + 1f) / state.segmentCount },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(ReaderShapes.Pill),
                color = palette.accent,
                trackColor = palette.surface,
            )
        }
        Spacer(Modifier.height(10.dp))
        if (state.currentText.isNotBlank()) {
            if (state.chapterTitle.isNotBlank()) {
                Text(
                    text = state.chapterTitle,
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                text = state.currentText,
                color = palette.text,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.status == TtsPlaybackStatus.Paused && state.message != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = state.message,
                    color = palette.danger,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                )
            }
        } else {
            Text(
                text = "点击下方「开始」将从当前阅读位置朗读本章正文；读完本章会自动接下一章。",
                color = palette.muted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun TtsTransportRow(
    state: TtsUiState,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val count = state.segmentCount
    val status = state.status
    val stopEnabled = count > 0 &&
        (status == TtsPlaybackStatus.Speaking || status == TtsPlaybackStatus.Paused || status == TtsPlaybackStatus.Preparing)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TtsTransportButton(
            kind = ReaderIconKind.ChevronLeft,
            label = "上一段",
            enabled = count > 0 && state.segmentIndex > 0,
            onClick = onPrev,
        )
        TtsPrimaryButton(state = state, onToggle = onToggle)
        TtsTransportButton(
            kind = ReaderIconKind.Stop,
            label = "停止",
            enabled = stopEnabled,
            onClick = onStop,
        )
        TtsTransportButton(
            kind = ReaderIconKind.ChevronRight,
            label = "下一段",
            enabled = count > 0 && state.segmentIndex < count - 1,
            onClick = onNext,
        )
    }
}

@Composable
private fun TtsPrimaryButton(state: TtsUiState, onToggle: () -> Unit) {
    val palette = LocalReaderPalette.current
    val speaking = state.status == TtsPlaybackStatus.Speaking
    val preparing = state.status == TtsPlaybackStatus.Preparing
    val label = when (state.status) {
        TtsPlaybackStatus.Speaking -> "暂停"
        TtsPlaybackStatus.Paused -> "继续"
        TtsPlaybackStatus.Preparing -> "准备中"
        else -> "开始"
    }
    val icon = if (speaking) ReaderIconKind.Pause else ReaderIconKind.Play
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(if (preparing) palette.surfaceAlt else palette.accent)
                .clickable(enabled = !preparing, role = Role.Button, onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            ReaderIcon(
                kind = icon,
                contentDescription = label,
                tint = if (preparing) palette.muted else palette.onAccent,
                size = 26.dp,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(text = label, color = palette.muted, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun TtsTransportButton(
    kind: ReaderIconKind,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        ReaderIconButton(
            kind = kind,
            contentDescription = label,
            onClick = onClick,
            enabled = enabled,
            tint = if (enabled) palette.text else palette.muted,
            size = 42.dp,
            iconSize = 19.dp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = if (enabled) palette.muted else palette.muted.copy(alpha = 0.5f),
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

/** 收起阅读页控制层时悬浮在底部的听书迷你条：展示朗读状态与当前片段，可直接暂停 / 继续 / 停止，点击展开听书抽屉。 */
@Composable
fun TtsMiniBar(
    state: TtsUiState,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalReaderPalette.current
    val speaking = state.status == TtsPlaybackStatus.Speaking
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(ReaderShapes.Card)
            .background(palette.surface)
            .border(1.dp, palette.hairline, ReaderShapes.Card)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            ReaderIcon(
                kind = ReaderIconKind.Headphones,
                contentDescription = null,
                tint = palette.onAccentSoft,
                size = 18.dp,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            val progress = if (state.segmentCount > 0) " · 第 ${state.segmentIndex + 1}/${state.segmentCount} 段" else ""
            Text(
                text = "听书 · ${ttsStatusLabel(state)}$progress",
                color = palette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = state.currentText.ifBlank { state.chapterTitle }.ifBlank { "点击打开听书面板" },
                color = palette.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ReaderIconButton(
            kind = if (speaking) ReaderIconKind.Pause else ReaderIconKind.Play,
            contentDescription = if (speaking) "暂停听书" else "继续听书",
            onClick = onToggle,
            enabled = state.status != TtsPlaybackStatus.Preparing,
            filled = true,
            size = 36.dp,
            iconSize = 17.dp,
        )
        ReaderIconButton(
            kind = ReaderIconKind.Stop,
            contentDescription = "停止听书",
            onClick = onStop,
            tint = palette.muted,
            size = 36.dp,
            iconSize = 15.dp,
        )
    }
}
