package com.rheerkens.androidkeyboard.companion.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.companion.KeyboardSetupState
import com.rheerkens.androidkeyboard.companion.SystemImeStatus
import com.rheerkens.androidkeyboard.companion.theme.Brand

/** First-run introduction. Voice setup remains optional; the action follows real Android IME state. */
@Composable
fun WelcomeScreen(setup: KeyboardSetupState, onSkip: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val choosing = setup == KeyboardSetupState.NOT_SELECTED
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.surface)) {
        val heroHeight = (maxHeight - if (choosing) 338.dp else 294.dp).coerceAtLeast(410.dp)
        val compact = maxWidth < 360.dp
        val sidePadding = if (compact) 20.dp else 24.dp
        Column(
            Modifier.fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy((-28).dp),
        ) {
            Box(Modifier.fillMaxWidth().blueprintBackground()) {
                Column(
                    Modifier.fillMaxWidth().heightIn(min = heroHeight).statusBarsPadding()
                        .padding(start = sidePadding, end = sidePadding, top = 24.dp, bottom = 64.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (choosing) {
                        WelcomeBrand()
                        ChooseKeyboardConfirmation(compact)
                    } else {
                        Column {
                            WelcomeBrand()
                            Spacer(Modifier.height(48.dp))
                            Text(
                                stringResource(R.string.welcome_headline),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = if (compact) 38.sp else 44.sp,
                                    lineHeight = if (compact) 40.sp else 46.sp,
                                    letterSpacing = (-.6).sp,
                                ),
                                color = Color.White, modifier = Modifier.semantics { heading() },
                            )
                        }
                        Image(
                            painterResource(R.drawable.welcome_quote_construction), contentDescription = null,
                            modifier = Modifier.padding(top = 14.dp).widthIn(max = 312.dp)
                                .fillMaxWidth().aspectRatio(312f / 150f),
                        )
                    }
                }
            }
            Surface(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = colors.surface) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = sidePadding, vertical = 28.dp)) {
                    if (choosing) {
                        ChooseKeyboardInstruction(compact)
                    } else {
                        Text(stringResource(R.string.welcome_description), fontSize = 16.sp, lineHeight = 25.sp, color = colors.onSurfaceVariant)
                        Spacer(Modifier.height(28.dp))
                    }
                    Button(
                        onClick = {
                            if (setup == KeyboardSetupState.NOT_ENABLED) SystemImeStatus.openInputMethodSettings(context)
                            else SystemImeStatus.showPicker(context)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        shape = RoundedCornerShape(28.dp), contentPadding = ButtonDefaults.ContentPadding,
                    ) {
                        Text(if (setup == KeyboardSetupState.NOT_SELECTED) stringResource(R.string.welcome_choose) else stringResource(R.string.welcome_setup), fontSize = 17.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.welcome_skip), fontSize = 16.sp, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
        // The white system icons must remain legible when large text scrolls the sheet underneath.
        if (remember(scroll) { derivedStateOf { scroll.value > 0 } }.value) {
            Spacer(Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(Brand.Deep))
        }
    }
}

@Composable
private fun WelcomeBrand() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(R.drawable.opstudio_logo_blue), null, Modifier.size(44.dp, 35.dp), tint = Color.White)
        Column {
            Text("Lowkey", style = MaterialTheme.typography.titleLarge.copy(fontSize = 27.sp, lineHeight = 30.sp), color = Color.White)
            Text(stringResource(R.string.brand_by), fontSize = 13.sp, color = Color.White.copy(alpha = .85f))
        }
    }
}
