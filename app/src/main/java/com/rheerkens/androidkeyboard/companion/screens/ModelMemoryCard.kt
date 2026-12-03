package com.rheerkens.androidkeyboard.companion.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.models.ModelCatalog
import com.rheerkens.androidkeyboard.ui.SlimIcons

@Composable
fun ModelMemoryCard(modifier: Modifier = Modifier) {
    val memory by AppGraph.speechEngine.memory.collectAsStateWithLifecycle()
    val model = ModelCatalog.byId(memory.loadedKey?.substringBefore('|'))
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                SlimIcons.Models, null,
                tint = if (model == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        memory.inUse && model != null -> stringResource(R.string.voice_memory_in_use, model.name)
                        memory.inUse -> stringResource(R.string.voice_memory_active)
                        model != null -> stringResource(R.string.voice_memory_loaded, model.name)
                        else -> stringResource(R.string.voice_memory_empty)
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    stringResource(when {
                        memory.inUse -> R.string.voice_memory_busy
                        model == null -> R.string.voice_memory_load_on_use
                        else -> R.string.voice_memory_ready
                    }),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
