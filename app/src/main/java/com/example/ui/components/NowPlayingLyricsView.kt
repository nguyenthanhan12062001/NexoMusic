package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.lyrics.LrcParser
import com.example.lyrics.ParsedLyrics
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimaryWhite
import kotlinx.coroutines.flow.StateFlow

@Composable
fun NowPlayingLyricsView(
    lyrics: ParsedLyrics?,
    positionMsFlow: StateFlow<Long>,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    onPickLrcFile: () -> Unit,
    onSaveCustomLyrics: (String) -> Unit,
    onClearCustomLyrics: () -> Unit,
    onCloseLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var showEditDialog by remember { mutableStateOf(false) }

    val activeIdx = remember(lyrics, positionMs) {
        if (lyrics != null && lyrics.isSynced) {
            LrcParser.findActiveLineIndex(lyrics.lines, positionMs)
        } else -1
    }

    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0 && !listState.isScrollInProgress) {
            listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    Surface(
        modifier = modifier.testTag("now_playing_lyrics_card"),
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface.copy(alpha = 0.78f),
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.lyrics_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimaryWhite,
                    )
                    if (lyrics != null) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                        ) {
                            Text(
                                text = if (lyrics.isSynced) {
                                    stringResource(R.string.lyrics_synced_badge)
                                } else {
                                    stringResource(R.string.lyrics_plain_badge)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPickLrcFile,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("lyrics_import_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = stringResource(R.string.lyrics_import_lrc),
                            tint = Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        onClick = { showEditDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("lyrics_edit_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = stringResource(R.string.lyrics_paste_edit),
                            tint = Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (lyrics?.sourceLabel == "Saved") {
                        IconButton(
                            onClick = onClearCustomLyrics,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onCloseLyrics,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            if (lyrics == null || lyrics.lines.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.lyrics_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimaryWhite,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.lyrics_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onPickLrcFile,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = TextPrimaryWhite),
                            ) {
                                Text(
                                    text = stringResource(R.string.lyrics_import_lrc),
                                    color = ObsidianSurface,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            OutlinedButton(
                                onClick = { showEditDialog = true },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            ) {
                                Text(
                                    text = stringResource(R.string.lyrics_paste_edit),
                                    color = TextPrimaryWhite,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(lyrics.lines) { idx, line ->
                        val isActive = idx == activeIdx
                        val canSeek = lyrics.isSynced && line.timestampMs >= 0L
                        Text(
                            text = line.text,
                            style = if (isActive) {
                                MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            } else {
                                MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            },
                            color = when {
                                isActive -> TextPrimaryWhite
                                !lyrics.isSynced -> TextPrimaryWhite.copy(alpha = 0.86f)
                                else -> Color.White.copy(alpha = 0.44f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = canSeek) { onSeekTo(line.timestampMs) }
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                        )
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        var draft by remember(lyrics) { mutableStateOf(lyrics?.rawText.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = cs.surface,
            title = { Text(stringResource(R.string.lyrics_paste_edit), color = cs.onSurface) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.lyrics_paste_hint),
                            color = cs.onSurfaceVariant,
                        )
                    },
                    minLines = 6,
                    maxLines = 10,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = cs.onSurface,
                        unfocusedTextColor = cs.onSurface,
                        focusedBorderColor = cs.primary,
                        unfocusedBorderColor = cs.outline,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEditDialog = false
                        onSaveCustomLyrics(draft)
                    },
                    enabled = draft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
                ) {
                    Text(stringResource(R.string.action_save), color = cs.onPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = cs.onSurfaceVariant)
                }
            },
        )
    }
}
