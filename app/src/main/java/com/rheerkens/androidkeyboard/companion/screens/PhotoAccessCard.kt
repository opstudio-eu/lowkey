package com.rheerkens.androidkeyboard.companion.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.unit.dp
import com.rheerkens.androidkeyboard.clipboard.PhotoAccess

/** Optional setup, shared by Home and the clipboard setting. */
@Composable
internal fun PhotoAccessCard(photos: PhotoAccessState, onTurnOff: () -> Unit, modifier: Modifier = Modifier) {
    SlimCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.photos_add_screenshots), style = MaterialTheme.typography.titleMedium)
            Text(
                if (photos.access == PhotoAccess.LIMITED)
                    stringResource(R.string.photos_limited_note)
                else stringResource(R.string.photos_access_note),
                style = MaterialTheme.typography.bodyMedium,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = photos::request) {
                    Text(stringResource(if (photos.deniedForever) R.string.photos_open_settings else R.string.photos_allow_all))
                }
                TextButton(onClick = onTurnOff) { Text(stringResource(R.string.language_hint_skip)) }
            }
        }
    }
}
