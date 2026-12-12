package com.rheerkens.androidkeyboard.keyboard.ui

/** Split exceptionally long clips at natural breaks where possible, without removing any text. */
internal fun previewTextPages(text: String): List<String> {
    val pageSize = 1600
    if (text.length <= pageSize) return listOf(text)
    return buildList {
        var start = 0
        while (start < text.length) {
            var end = (start + pageSize).coerceAtMost(text.length)
            if (end < text.length) {
                val newline = text.lastIndexOf('\n', end - 1)
                val space = if (newline >= start + pageSize / 2) newline else text.lastIndexOf(' ', end - 1)
                if (space >= start + pageSize / 2) end = space + 1
                if (text[end].isLowSurrogate() && text[end - 1].isHighSurrogate()) end--
                if (text[end] == '\n' && text[end - 1] == '\r') end--
            }
            add(text.substring(start, end))
            start = end
        }
    }
}

/** A single-line chip should never lay out an entire long document. The preview keeps every page. */
internal fun clipChipLabel(text: String): String {
    val label = text.trim().replace(whitespace, " ")
    if (label.length <= 120) return label
    val end = if (label[119].isHighSurrogate()) 119 else 120
    return label.take(end) + "…"
}

private val whitespace = Regex("\\s+")
