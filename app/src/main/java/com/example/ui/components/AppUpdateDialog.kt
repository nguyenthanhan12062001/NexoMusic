package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.update.AppUpdateUiState
import com.example.update.GitHubReleaseUpdate
import java.util.Locale

@Composable
fun AppUpdateDialog(
    updateState: AppUpdateUiState,
    onDownloadAndInstall: (GitHubReleaseUpdate) -> Unit,
    onInstallNow: () -> Unit,
    onRequestUnknownSourcesPermission: () -> Unit,
    onOpenReleasesPage: (String?) -> Unit,
    onSkipVersion: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val release = when (updateState) {
        is AppUpdateUiState.UpdateAvailable -> updateState.release
        is AppUpdateUiState.Downloading -> updateState.release
        is AppUpdateUiState.ReadyToInstall -> updateState.release
        is AppUpdateUiState.Error -> updateState.release
        else -> null
    } ?: return

    val title = when (updateState) {
        is AppUpdateUiState.Downloading -> stringResource(R.string.update_dialog_title_downloading)
        is AppUpdateUiState.ReadyToInstall -> if (updateState.needsUnknownSourcePermission) {
            stringResource(R.string.update_dialog_title_permission)
        } else {
            stringResource(R.string.update_dialog_title_ready)
        }
        is AppUpdateUiState.Error -> stringResource(R.string.update_status_error)
        else -> stringResource(R.string.update_dialog_title_available)
    }

    val headerIcon = when {
        updateState is AppUpdateUiState.ReadyToInstall && updateState.needsUnknownSourcePermission ->
            Icons.Rounded.AdminPanelSettings
        updateState is AppUpdateUiState.Downloading -> Icons.Rounded.Download
        else -> Icons.Rounded.SystemUpdate
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
        shape = RoundedCornerShape(22.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(cs.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = headerIcon,
                    contentDescription = null,
                    tint = cs.onPrimaryContainer,
                    modifier = Modifier.size(24.dp),
                )
            }
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val sizeText = formatApkSize(release.apkAsset.sizeBytes)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = cs.surfaceContainerHigh,
                        border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.4f)),
                    ) {
                        Text(
                            text = if (sizeText.isNotEmpty()) {
                                stringResource(
                                    R.string.update_dialog_version_badge,
                                    release.tagName,
                                    sizeText,
                                )
                            } else {
                                release.tagName
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    if (release.isPrerelease) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = cs.tertiaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.update_dialog_beta_tag),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (updateState) {
                    is AppUpdateUiState.Downloading -> {
                        val pct = (updateState.progress * 100f).toInt().coerceIn(0, 100)
                        LinearProgressIndicator(
                            progress = { updateState.progress.coerceIn(0f, 1f) },
                            color = cs.primary,
                            trackColor = cs.surfaceContainerHighest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                        val downloadedTxt = formatApkSize(updateState.downloadedBytes).ifEmpty { "0 MB" }
                        val totalTxt = formatApkSize(updateState.totalBytes).ifEmpty { "…" }
                        Text(
                            text = stringResource(
                                R.string.update_dialog_downloading_progress,
                                downloadedTxt,
                                totalTxt,
                                pct,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }

                    is AppUpdateUiState.ReadyToInstall -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surfaceContainerLow,
                            border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.45f)),
                        ) {
                            Text(
                                text = if (updateState.needsUnknownSourcePermission) {
                                    stringResource(R.string.update_dialog_permission_msg, release.tagName)
                                } else {
                                    stringResource(R.string.update_dialog_ready_msg)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurface,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    is AppUpdateUiState.Error -> {
                        Text(
                            text = updateState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.error,
                        )
                    }

                    else -> Unit
                }

                val notes = release.releaseNotes.ifBlank {
                    stringResource(R.string.update_dialog_notes_empty)
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = release.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface,
                        )
                        Text(
                            text = notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }

                OutlinedButton(
                    onClick = { onOpenReleasesPage(release.htmlUrl) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("update_open_github_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.update_action_open_releases),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        },
        confirmButton = {
            when (updateState) {
                is AppUpdateUiState.UpdateAvailable -> {
                    Button(
                        onClick = { onDownloadAndInstall(release) },
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("update_download_install_btn"),
                    ) {
                        Text(
                            text = stringResource(R.string.update_action_download_install),
                            color = cs.onPrimary,
                        )
                    }
                }

                is AppUpdateUiState.ReadyToInstall -> {
                    if (updateState.needsUnknownSourcePermission) {
                        Button(
                            onClick = onRequestUnknownSourcesPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("update_grant_permission_install_btn"),
                        ) {
                            Text(
                                text = stringResource(R.string.update_action_grant_and_install),
                                color = cs.onPrimary,
                            )
                        }
                    } else {
                        Button(
                            onClick = onInstallNow,
                            colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("update_install_now_btn"),
                        ) {
                            Text(
                                text = stringResource(R.string.update_action_install_now),
                                color = cs.onPrimary,
                            )
                        }
                    }
                }

                is AppUpdateUiState.Error -> {
                    Button(
                        onClick = { onDownloadAndInstall(release) },
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("update_retry_btn"),
                    ) {
                        Text(
                            text = stringResource(R.string.update_action_retry),
                            color = cs.onPrimary,
                        )
                    }
                }

                is AppUpdateUiState.Downloading -> {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("update_hide_downloading_btn"),
                    ) {
                        Text(stringResource(R.string.update_action_later), color = cs.primary)
                    }
                }

                else -> Unit
            }
        },
        dismissButton = {
            if (updateState !is AppUpdateUiState.Downloading) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { onSkipVersion(release.tagName) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("update_skip_version_btn"),
                    ) {
                        Text(
                            text = stringResource(R.string.update_action_skip_version),
                            color = cs.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("update_later_btn"),
                    ) {
                        Text(
                            text = stringResource(R.string.update_action_later),
                            color = cs.primary,
                        )
                    }
                }
            }
        },
    )
}

@Composable
fun UpdateReadyFallbackBanner(
    updateState: AppUpdateUiState,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val ready = updateState as? AppUpdateUiState.ReadyToInstall ?: return

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.primaryContainer,
        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onActionClick)
            .testTag("update_ready_banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (ready.needsUnknownSourcePermission) {
                    Icons.Rounded.AdminPanelSettings
                } else {
                    Icons.Rounded.SystemUpdate
                },
                contentDescription = null,
                tint = cs.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.update_banner_install_ready, ready.release.tagName),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (ready.needsUnknownSourcePermission) {
                        stringResource(R.string.update_banner_tap_permission, ready.release.tagName)
                    } else {
                        stringResource(R.string.update_banner_tap_install)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onPrimaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (ready.needsUnknownSourcePermission) {
                    stringResource(R.string.update_action_grant_and_install)
                } else {
                    stringResource(R.string.update_action_install_now)
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = cs.primary,
            )
        }
    }
}

private fun formatApkSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
