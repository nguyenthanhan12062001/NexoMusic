package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Track
import com.example.data.model.splitArtistAndTitle

@Composable
fun TrackEditorDialog(
    track: Track,
    onSave: (title: String, artist: String, album: String, pickedCoverUri: Uri?, resetCover: Boolean) -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme

    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var pickedCoverUri by remember(track.id) { mutableStateOf<Uri?>(null) }
    var resetCover by remember(track.id) { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pickedCoverUri = uri
            resetCover = false
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = cs.onSurface,
        unfocusedTextColor = cs.onSurface,
        focusedBorderColor = cs.primary,
        unfocusedBorderColor = cs.outline,
        focusedLabelColor = cs.primary,
        unfocusedLabelColor = cs.onSurfaceVariant,
    )

    val previewTrack = remember(track, pickedCoverUri, resetCover) {
        when {
            pickedCoverUri != null -> track.copy(artworkUri = pickedCoverUri.toString())
            resetCover -> track.copy(artworkUri = null)
            else -> track
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
        title = { Text(stringResource(R.string.editor_title), color = cs.onSurface) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, cs.secondary.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                    ) {
                        AlbumArtwork(
                            track = previewTrack,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 14.dp,
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            border = BorderStroke(1.dp, cs.secondary.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("editor_pick_cover_btn"),
                        ) {
                            Icon(Icons.Rounded.Image, null, tint = cs.secondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.editor_pick_cover),
                                color = cs.onSurface,
                                maxLines = 1,
                            )
                        }
                        if (pickedCoverUri != null || !track.artworkUri.isNullOrBlank()) {
                            TextButton(
                                onClick = {
                                    pickedCoverUri = null
                                    resetCover = true
                                },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text(
                                    text = stringResource(R.string.editor_remove_cover),
                                    color = cs.tertiary,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.editor_field_title)) },
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_title_field"),
                )
                val splitPreview = remember(title) { splitArtistAndTitle(title) }
                if (splitPreview != null) {
                    TextButton(
                        onClick = {
                            artist = splitPreview.first
                            title = splitPreview.second
                        },
                        modifier = Modifier
                            .align(Alignment.Start)
                            .minimumInteractiveComponentSize()
                            .testTag("editor_split_artist_title_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.CallSplit,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${stringResource(R.string.editor_split_artist_title)} (${splitPreview.first} • ${splitPreview.second})",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary,
                            maxLines = 1,
                        )
                    }
                }
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.editor_field_artist)) },
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_artist_field"),
                )
                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.editor_field_album)) },
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_album_field"),
                )

                TextButton(
                    onClick = onResetAll,
                    modifier = Modifier
                        .align(Alignment.Start)
                        .minimumInteractiveComponentSize()
                        .testTag("editor_reset_all_btn"),
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = cs.secondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.editor_reset_default), color = cs.secondary)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(title, artist, album, pickedCoverUri, resetCover)
                },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("editor_save_btn"),
            ) {
                Text(stringResource(R.string.action_save), color = cs.onPrimary)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(stringResource(R.string.action_cancel), color = cs.onSurfaceVariant)
            }
        },
    )
}
