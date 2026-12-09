package com.rheerkens.androidkeyboard.companion.screens

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.companion.theme.Brand
import com.rheerkens.androidkeyboard.ui.SlimIcons

/** The Home identity, shortened to leave room for settings and setup: the top of a tab's own page. */
@Composable
internal fun CompactLowkeyHeader(backLabel: String?, onBack: () -> Unit) {
    val compact = LocalConfiguration.current.screenHeightDp < 480
    val fontScale = LocalDensity.current.fontScale
    val titleScale = fontScale.coerceAtMost(1.3f) / fontScale
    BrandBanner(cap = if (compact) 16.dp else 24.dp) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(
            start = if (backLabel == null) 24.dp else 8.dp, end = 24.dp, top = 8.dp, bottom = if (compact) 16.dp else 32.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (backLabel != null) IconButton(onClick = onBack) {
                Icon(SlimIcons.Back, backLabel, tint = Brand.Paper)
            }
            Icon(painterResource(R.drawable.opstudio_logo_blue), null,
                Modifier.size(if (compact) 30.dp else 38.dp, if (compact) 24.dp else 30.dp), tint = Brand.White)
            Column {
                Text("Lowkey", style = MaterialTheme.typography.titleLarge.copy(fontSize = ((if (compact) 22 else 26) * titleScale).sp, lineHeight = ((if (compact) 24 else 28) * titleScale).sp), color = Brand.Paper)
                if (!compact) Text(stringResource(R.string.brand_by), fontSize = (12 * titleScale).sp, color = Brand.Paper.copy(alpha = .88f))
            }
        }
    }
}

/**
 * The top of a page inside a tab: Back and the page's name in one slim bar, without
 * the logo, so the page's own rows get the room.
 */
@Composable
internal fun PageHeader(title: String, backLabel: String?, onBack: () -> Unit) {
    BrandBanner(cap = 16.dp) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = if (backLabel == null) 20.dp else 4.dp, end = 20.dp, top = 2.dp, bottom = 18.dp)
            .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (backLabel != null) IconButton(onClick = onBack) {
                Icon(SlimIcons.Back, backLabel, tint = Brand.Paper)
            }
            Text(title, style = MaterialTheme.typography.titleLarge, color = Brand.Paper, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
        }
    }
}

/** The deep-blue frame, with the page's surface rising into it as a rounded [cap]. */
@Composable
private fun BrandBanner(cap: Dp, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().background(Brand.Deep)) {
        content()
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(cap)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(topStart = cap, topEnd = cap)))
    }
}
