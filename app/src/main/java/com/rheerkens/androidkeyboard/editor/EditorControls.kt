package com.rheerkens.androidkeyboard.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.companion.screens.blueprintBackground
import com.rheerkens.androidkeyboard.companion.theme.Brand
import com.rheerkens.androidkeyboard.companion.theme.isDark
import com.rheerkens.androidkeyboard.ui.SlimIcons
import kotlin.math.roundToInt

internal val ImageInset = 8.dp
internal val CropInset = 12.dp

@Composable
internal fun editorSurface(): Color = with(MaterialTheme.colorScheme) {
    if (isDark) surfaceContainerHigh else surfaceContainerLow
}

@Composable
internal fun EditorHeader(
    onCancel: () -> Unit, canUndo: Boolean, undo: () -> Unit, canRedo: Boolean, redo: () -> Unit,
    onZoom: () -> Unit, original: Boolean, onCompare: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().blueprintBackground().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        @Composable fun Action(icon: ImageVector, label: Int, enabled: Boolean = true, action: () -> Unit) {
            IconButton(onClick = action, enabled = enabled, modifier = Modifier.size(44.dp, 48.dp)) {
                Icon(icon, stringResource(label), Modifier.size(22.dp),
                    tint = if (enabled) Brand.Paper else Brand.Paper.copy(alpha = .4f))
            }
        }
        Action(SlimIcons.Close, R.string.ui_cancel, action = onCancel)
        val title = stringResource(R.string.image_edit_title)
        Text(
            stringResource(R.string.ui_edit),
            modifier = Modifier.weight(1f).clearAndSetSemantics { heading(); contentDescription = title },
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp, lineHeight = 28.sp),
            color = Brand.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Action(SlimIcons.Undo, R.string.image_undo, canUndo, undo)
        Action(SlimIcons.Redo, R.string.image_redo, canRedo, redo)
        Action(SlimIcons.Search, R.string.image_view_adjust, action = onZoom)
        IconToggleButton(original, { onCompare() }, modifier = Modifier.size(44.dp, 48.dp)) {
            Icon(SlimIcons.Photos, stringResource(R.string.image_original),
                Modifier.size(34.dp).background(if (original) Brand.LightBlue else Color.Transparent, CircleShape)
                    .padding(6.dp), tint = if (original) Brand.Dark else Brand.Paper)
        }
    }
}

internal enum class Tool(@StringRes val label: Int, val icon: ImageVector, val shape: ShapeKind? = null) {
    PEN(R.string.image_pen, SlimIcons.Pencil),
    RECTANGLE(R.string.image_frame, SlimIcons.Rectangle, ShapeKind.RECTANGLE),
    ARROW(R.string.image_arrow, SlimIcons.Arrow, ShapeKind.ARROW),
    TEXT(R.string.image_text, SlimIcons.Letter),
    CROP(R.string.image_crop, SlimIcons.Crop),
    OVAL(R.string.image_circle, SlimIcons.Oval, ShapeKind.OVAL),
    LINE(R.string.image_line, SlimIcons.Line, ShapeKind.LINE),
    HIGHLIGHT(R.string.image_highlight, SlimIcons.Marker),
    ERASER(R.string.image_eraser, SlimIcons.Eraser),
}

@Composable
internal fun EditorTools(tool: Tool, select: (Tool) -> Unit, blur: Boolean, toggleBlur: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 6.dp, end = 6.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        for (item in Tool.entries) {
            val active = tool == item
            ToolButton(stringResource(item.label), active, Modifier.selectable(active, role = Role.Tab) { select(item) }) {
                Icon(item.icon, null, Modifier.size(21.dp))
            }
            // Blur can be combined with a frame, a line or a brush.
            if (item == Tool.TEXT) {
                ToolButton(stringResource(R.string.image_blur), blur,
                    Modifier.toggleable(blur, role = Role.Button) { toggleBlur() }) {
                    Canvas(Modifier.size(21.dp).clip(CircleShape)) { drawBlurSwatch() }
                }
            }
        }
        if (tool == Tool.TEXT) {
            Text(stringResource(R.string.image_note_hint), Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ToolButton(label: String, active: Boolean, modifier: Modifier, icon: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = if (active) colors.primary else colors.onSurfaceVariant
    Column(
        Modifier.widthIn(min = 52.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
            .background(if (active) colors.secondaryContainer else Color.Transparent)
            .then(modifier).padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        CompositionLocalProvider(LocalContentColor provides tint) { icon() }
        Text(label, color = tint, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** Commit one size change on release, so a drag across several stops takes a single Undo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RowScope.MarkSize(
    level: Int, isText: Boolean, pixels: (Int) -> Float, setLevel: (Int) -> Unit,
) {
    var draft by remember(level, isText) { mutableStateOf<Int?>(null) }
    val current = draft ?: level
    val px = pixels(current).roundToInt()
    val description = stringResource(if (isText) R.string.image_text_size else R.string.image_thickness, px)
    val smaller = stringResource(if (isText) R.string.image_text_smaller else R.string.image_thinner)
    val larger = stringResource(if (isText) R.string.image_text_larger else R.string.image_thicker)
    Slider(
        value = current.toFloat(),
        onValueChange = { draft = it.roundToInt() },
        onValueChangeFinished = {
            draft?.let { if (it != level) setLevel(it) }
            draft = null
        },
        valueRange = 1f..MarkScale.MAX_LEVEL.toFloat(), steps = MarkScale.MAX_LEVEL - 2,
        thumb = {
            Box(Modifier.size(16.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        },
        track = {
            val fraction = (current - 1f) / (MarkScale.MAX_LEVEL - 1)
            Box(Modifier.fillMaxWidth().height(4.dp).background(MaterialTheme.colorScheme.outlineVariant, CircleShape)) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(MaterialTheme.colorScheme.primary, CircleShape))
            }
        },
        modifier = Modifier.weight(1f).padding(horizontal = 6.dp).semantics {
            contentDescription = description
            customActions = buildList {
                if (level > 1) add(CustomAccessibilityAction(smaller) { setLevel(level - 1); true })
                if (level < MarkScale.MAX_LEVEL) add(CustomAccessibilityAction(larger) { setLevel(level + 1); true })
            }
        },
    )
    Text("$px px", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
}

@Composable
internal fun EditorCaption(
    caption: String, update: (String) -> Unit, onAnnotations: () -> Unit, saving: Boolean, attach: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.image_caption)
    val style = MaterialTheme.typography.bodyMedium
    HorizontalDivider(color = colors.outlineVariant)
    Row(
        Modifier.fillMaxWidth().padding(start = 2.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onAnnotations) {
            Icon(SlimIcons.Layers, stringResource(R.string.image_annotations), tint = colors.onSurfaceVariant)
        }
        BasicTextField(
            value = caption, onValueChange = update,
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
            textStyle = style.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary), maxLines = 4,
            decorationBox = { field ->
                Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).background(editorSurface(), RoundedCornerShape(22.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                    if (caption.isEmpty()) Text(label, color = colors.onSurfaceVariant, style = style,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics {})
                    field()
                }
            },
        )
        Spacer(Modifier.width(8.dp))
        Button(onClick = attach, enabled = !saving, modifier = Modifier.heightIn(min = 44.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.image_attach), maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Icon(SlimIcons.Send, null, Modifier.size(18.dp))
        }
    }
}
