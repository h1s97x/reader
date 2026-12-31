package com.zenkit.reader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.reader.domain.tts.TtsPauseReason
import com.zenkit.reader.domain.tts.TtsPlaybackStatus
import com.zenkit.reader.domain.tts.TtsSpeed
import com.zenkit.reader.domain.tts.TtsUiState
import com.zenkit.reader.domain.tts.TtsVoiceOption
import com.zenkit.reader.ui.theme.LocalReaderPalette
import com.zenkit.reader.ui.theme.ReaderShapes
import kotlin.math.roundToInt

/** 听书面板与设置页共用的语速 / 音色选项与系统语音引擎状态展示。 */
internal fun ttsSpeedLabel(speed: TtsSpeed): String = "${speed.label} ${formatTtsRate(speed.rate)}×"

private fun formatTtsRate(rate: Float): String {
    val scaled = (rate * 100f).roundToInt()
    val whole = scaled / 100
    val fraction = scaled % 100
    return when {
        fraction == 0 -> "$whole.0"
        fraction % 10 == 0 -> "$whole.${fraction / 10}"
        else -> "$whole.${fraction.toString().padStart(2, '0')}"
    }
}

internal fun ttsStatusLabel(state: TtsUiState): String = when (state.status) {
    TtsPlaybackStatus.Idle -> "未开始"
    TtsPlaybackStatus.Preparing -> if (state.segmentCount > 0) "准备中…" else "正在检测引擎…"
    TtsPlaybackStatus.Speaking -> "正在朗读"
    TtsPlaybackStatus.Paused -> when (state.pauseReason) {
        TtsPauseReason.BACKGROUND -> "已暂停 · 切到后台"
        TtsPauseReason.AUDIO_FOCUS -> "已暂停 · 音频被占用"
        TtsPauseReason.USER, TtsPauseReason.NONE -> "已暂停"
    }
    TtsPlaybackStatus.Unavailable -> "语音引擎不可用"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TtsSpeedChips(
    selected: TtsSpeed,
    onSelect: (TtsSpeed) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TtsSpeed.entries.forEach { speed ->
            ReaderOptionChip(
                label = ttsSpeedLabel(speed),
                selected = speed == selected,
                onClick = { onSelect(speed) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TtsVoiceChips(
    selectedVoice: String?,
    voices: List<TtsVoiceOption>,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val followSystem = selectedVoice == null || voices.none { it.name == selectedVoice }
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReaderOptionChip(
            label = "跟随系统",
            selected = followSystem,
            onClick = { onSelect(null) },
        )
        voices.forEach { voice ->
            TtsVoiceChip(
                label = voice.label,
                selected = voice.name == selectedVoice,
                onClick = { onSelect(voice.name) },
            )
        }
    }
}

/** 音色标签可能含完整引擎音色名，单行省略避免撑破抽屉宽度。 */
@Composable
private fun TtsVoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalReaderPalette.current
    val shape = ReaderShapes.Pill
    Row(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) palette.accentSoft else palette.surfaceAlt)
            .border(
                width = 1.dp,
                color = if (selected) palette.accent.copy(alpha = 0.45f) else Color.Transparent,
                shape = shape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            color = if (selected) palette.onAccentSoft else palette.text,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 系统语音引擎状态：可用时展示中文音色数量，检测中显示进度，不可用时给出明确降级说明与重试入口。 */
@Composable
internal fun TtsEngineStatusBlock(
    state: TtsUiState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalReaderPalette.current
    when {
        state.status == TtsPlaybackStatus.Unavailable -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(ReaderShapes.Control)
                    .background(palette.dangerSoft)
                    .padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ReaderIcon(
                        kind = ReaderIconKind.Info,
                        contentDescription = null,
                        tint = palette.danger,
                        size = 16.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "系统语音引擎不可用",
                        color = palette.danger,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = state.message ?: "未找到可用的系统语音引擎",
                    color = palette.text,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "听书暂不可用，阅读与其他功能不受影响。请到系统设置 → 辅助功能 → 文字转语音（TTS）中安装或启用系统引擎并下载中文语音数据后重试。",
                    color = palette.muted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(10.dp))
                ReaderPrimaryButton(
                    text = "重试检测",
                    onClick = onRetry,
                )
            }
        }

        state.engineReady -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TagPill(
                    text = "引擎可用",
                    container = palette.accentSoft,
                    content = palette.onAccentSoft,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.voices.isEmpty()) {
                        "未发现可选中文音色，将使用系统默认中文语音"
                    } else {
                        "检测到 ${state.voices.size} 个中文音色"
                    },
                    color = palette.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        else -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = palette.accent,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.engineChecking) "正在检测系统语音引擎…" else "尚未检测系统语音引擎",
                    color = palette.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
