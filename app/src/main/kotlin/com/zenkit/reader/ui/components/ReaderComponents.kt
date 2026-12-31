package com.zenkit.reader.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.reader.ui.theme.LocalReaderPalette
import com.zenkit.reader.ui.theme.ReaderShapes

/** 统一的卡片容器：圆角、浅描边与内边距由设计语言集中管理。 */
@Composable
fun ReaderCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = LocalReaderPalette.current.surface,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    shape: Shape = ReaderShapes.Card,
    outlined: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalReaderPalette.current
    var base = modifier
        .clip(shape)
        .background(color)
    if (outlined) base = base.border(1.dp, palette.hairline, shape)
    if (onClick != null) base = base.clickable(onClick = onClick)
    Column(
        modifier = base.padding(contentPadding),
        content = content,
    )
}

/** 分组标题：标题 + 可选说明，右侧可放置操作入口。 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** 小型胶囊标签：格式、在线来源等识别信息。 */
@Composable
fun TagPill(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = content,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(ReaderShapes.Chip)
            .background(container)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

/** 统一的圆角搜索输入框。 */
@Composable
fun ReaderSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onClear: (() -> Unit)? = null,
    leadingIcon: ReaderIconKind = ReaderIconKind.Search,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(ReaderShapes.Pill)
            .background(palette.surface)
            .border(1.dp, palette.outline, ReaderShapes.Pill)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReaderIcon(
            kind = leadingIcon,
            contentDescription = null,
            tint = palette.muted,
            size = 19.dp,
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = palette.muted,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = TextStyle(color = palette.text, fontSize = 14.sp),
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
            )
        }
        if (value.isNotEmpty() && onClear != null) {
            IconButton(onClick = onClear, modifier = Modifier.size(38.dp)) {
                ReaderIcon(
                    kind = ReaderIconKind.Close,
                    contentDescription = "清空搜索",
                    tint = palette.muted,
                    size = 17.dp,
                )
            }
        } else {
            Spacer(Modifier.width(10.dp))
        }
    }
}

/** 统一的选项胶囊：单选场景使用，选中态为强调色浅底 + 高对比文字。 */
@Composable
fun ReaderOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    val palette = LocalReaderPalette.current
    val shape = ReaderShapes.Pill
    Row(
        modifier = modifier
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
        if (leading != null) {
            leading()
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = if (selected) palette.onAccentSoft else palette.text,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

/** 统一的开关样式。 */
@Composable
fun ReaderSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalReaderPalette.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = palette.onAccent,
            checkedTrackColor = palette.accent,
            uncheckedThumbColor = palette.muted,
            uncheckedTrackColor = palette.surfaceAlt,
            uncheckedBorderColor = palette.outline,
            disabledCheckedThumbColor = palette.onAccent.copy(alpha = 0.6f),
            disabledCheckedTrackColor = palette.accent.copy(alpha = 0.4f),
            disabledUncheckedThumbColor = palette.muted.copy(alpha = 0.5f),
            disabledUncheckedTrackColor = palette.surfaceAlt.copy(alpha = 0.5f),
        ),
    )
}

/** 统一的滑块样式。 */
@Composable
fun ReaderSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val palette = LocalReaderPalette.current
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        valueRange = valueRange,
        onValueChangeFinished = onValueChangeFinished,
        colors = SliderDefaults.colors(
            thumbColor = palette.accent,
            activeTrackColor = palette.accent,
            inactiveTrackColor = palette.surfaceAlt,
            activeTickColor = palette.onAccent.copy(alpha = 0.5f),
            inactiveTickColor = palette.muted.copy(alpha = 0.4f),
        ),
    )
}

/** 统一的主按钮：胶囊形，强调色底。 */
@Composable
fun ReaderPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ReaderIconKind? = null,
) {
    val palette = LocalReaderPalette.current
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = ReaderShapes.Pill,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 11.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.accent,
            contentColor = palette.onAccent,
            disabledContainerColor = palette.surfaceAlt,
            disabledContentColor = palette.muted,
        ),
    ) {
        if (icon != null) {
            ReaderIcon(kind = icon, contentDescription = null, size = 17.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(text = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** 统一的圆形图标按钮，带浅色底。 */
@Composable
fun ReaderIconButton(
    kind: ReaderIconKind,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = false,
    tint: Color? = null,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
) {
    val palette = LocalReaderPalette.current
    val iconTint = tint ?: if (filled) palette.onAccent else palette.text
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (filled) palette.accent else palette.surfaceAlt)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        ReaderIcon(
            kind = kind,
            contentDescription = contentDescription,
            tint = if (enabled) iconTint else iconTint.copy(alpha = 0.35f),
            size = iconSize,
        )
    }
}

/** 统一的底部抽屉容器。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalReaderPalette.current
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = ReaderShapes.Sheet,
        containerColor = palette.surface,
        contentColor = palette.text,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(ReaderShapes.Pill)
                    .background(palette.outline),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            content = content,
        )
    }
}

/** 加载骨架占位块，透明度缓慢呼吸。 */
@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = ReaderShapes.Control,
) {
    val palette = LocalReaderPalette.current
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(palette.surfaceAlt.copy(alpha = alpha)),
    )
}
