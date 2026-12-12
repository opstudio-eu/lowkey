package com.rheerkens.androidkeyboard.companion.screens

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.TextView
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.withTimeoutOrNull

/** TalkBack focus is independent of Compose input focus. */
class FocusReturnAnchor {
    internal var view: View? = null

    suspend fun restore(accessibilityOnly: Boolean = false, windowSettleMillis: Long = 0): Boolean =
        withTimeoutOrNull(1200L + windowSettleMillis) {
            var readySince: Long? = null
            do {
                val frame = withFrameNanos { it }
                val target = view ?: return@withTimeoutOrNull false
                if (!target.isShown || !target.isEnabled || !target.hasWindowFocus()) {
                    readySince = null
                    continue
                }
                if (readySince == null) readySince = frame
                if (frame - readySince < windowSettleMillis * 1_000_000L) continue
                val manager = target.context.getSystemService(AccessibilityManager::class.java)
                val focused = if (manager?.isTouchExplorationEnabled == true) {
                    target.createAccessibilityNodeInfo().isAccessibilityFocused ||
                        target.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
                } else if (accessibilityOnly) {
                    return@withTimeoutOrNull false
                } else {
                    // A touch-mode focusable Button takes the first tap merely to focus. Make it
                    // touch-focusable only for this explicit restoration, not for actual taps.
                    target.isFocusableInTouchMode = true
                    try { target.requestFocus() } finally { target.isFocusableInTouchMode = false }
                }
                if (focused) return@withTimeoutOrNull true
            } while (true)
            @Suppress("UNREACHABLE_CODE")
            false
        } ?: false
}

@Composable
internal fun FocusReturnAction(
    anchor: FocusReturnAnchor?,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable (Modifier) -> Unit,
) {
    if (anchor == null) {
        content(if (onClick == null) modifier else modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick))
        return
    }
    var focused by remember(anchor) { mutableStateOf(false) }
    val focusColor = MaterialTheme.colorScheme.onSurface
    Box(modifier) {
        Box(Modifier.clearAndSetSemantics { hideFromAccessibility() }) { content(Modifier) }
        AndroidView(
            factory = { context ->
                (if (onClick == null) TextView(context) else Button(context)).apply {
                    minimumHeight = 0
                    minimumWidth = 0
                    minHeight = 0
                    minWidth = 0
                    isFocusable = onClick != null
                    isFocusableInTouchMode = false
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                    if (android.os.Build.VERSION.SDK_INT >= 28) isScreenReaderFocusable = true
                    background = if (onClick == null) null else actionRipple(context)
                    onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus -> focused = hasFocus }
                }
            },
            modifier = Modifier.matchParentSize().then(
                if (focused) Modifier.border(2.dp, focusColor, RoundedCornerShape(6.dp)) else Modifier,
            ),
            onRelease = { if (anchor.view === it) anchor.view = null },
            update = { button ->
                anchor.view = button
                button.contentDescription = label
                button.isEnabled = enabled
                if (onClick != null) button.setOnClickListener { onClick() }
            },
        )
    }
}

private fun actionRipple(context: Context) =
    TypedValue().let { value ->
        if (context.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true) && value.resourceId != 0) {
            context.getDrawable(value.resourceId)
        } else null
    }
