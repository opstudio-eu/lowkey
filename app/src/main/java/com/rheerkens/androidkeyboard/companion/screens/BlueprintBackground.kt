package com.rheerkens.androidkeyboard.companion.screens

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rheerkens.androidkeyboard.companion.theme.Brand

internal fun Modifier.blueprintBackground() = drawBehind {
    drawRect(Brand.Deep)
    val step = 12.dp.toPx()
    fun ink(index: Int) = Color.White.copy(alpha = if (index % 4 == 0) .09f else .04f)
    for (column in 1..(size.width / step).toInt()) {
        val x = column * step
        drawLine(ink(column), Offset(x, 0f), Offset(x, size.height))
    }
    for (row in 1..(size.height / step).toInt()) {
        val y = row * step
        drawLine(ink(row), Offset(0f, y), Offset(size.width, y))
    }
}
