package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DiscoveryFeature
import com.example.data.local.OnboardingDiscoveryState
import com.example.ui.theme.LocalNexoIsDarkTheme
import com.example.ui.theme.TextPrimaryWhite
import kotlinx.coroutines.launch

/**
 * Pure helper to determine which single contextual feature coachmark should be active
 * given the user's current screen context. Returns null if onboarding is not finished
 * or if the current context's feature was already discovered.
 */
fun resolveActiveDiscoveryFeature(
    discoveryState: OnboardingDiscoveryState?,
    currentTab: Int,
    hasActiveTrack: Boolean,
    isNowPlayingExpanded: Boolean,
    isEqualizerOpen: Boolean,
    isLanguagePickerOpen: Boolean,
    isSearchOpen: Boolean,
    hasModalOpen: Boolean,
): DiscoveryFeature? {
    if (discoveryState == null || !discoveryState.onboardingCompleted) return null
    if (isLanguagePickerOpen || isSearchOpen || hasModalOpen) return null

    if (isEqualizerOpen) {
        return if (!discoveryState.discoveredEqualizer) DiscoveryFeature.EQUALIZER else null
    }
    if (isNowPlayingExpanded) {
        return if (!discoveryState.discoveredNowPlaying) DiscoveryFeature.NOW_PLAYING_GESTURES else null
    }
    return when (currentTab) {
        0 -> when {
            !discoveryState.discoveredLibrary -> DiscoveryFeature.LIBRARY
            hasActiveTrack && !discoveryState.discoveredMiniPlayer -> DiscoveryFeature.MINI_PLAYER
            else -> null
        }
        1 -> if (!discoveryState.discoveredPlaylist) DiscoveryFeature.PLAYLIST else null
        else -> null
    }
}

@Composable
fun OnboardingOverviewOverlay(
    onCompleteOverview: () -> Unit,
    onSkipAll: () -> Unit,
) {
    BackHandler { onCompleteOverview() }

    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (isDark) 0.74f else 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 20.dp)
            .testTag("onboarding_overview_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .animateContentSize(),
            shape = RoundedCornerShape(28.dp),
            color = cs.surface.copy(alpha = 0.97f),
            border = BorderStroke(1.5.dp, cs.primary.copy(alpha = 0.45f)),
            shadowElevation = 20.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                // Top Bar: Logo + Step counter + Skip Intro
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppLogo(size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.onboarding_step_format, pagerState.currentPage + 1, 3),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.secondary,
                        )
                    }
                    TextButton(
                        onClick = onCompleteOverview,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("onboarding_skip_btn"),
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_skip_intro),
                            color = cs.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 3-page Overview Pager
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth(),
                ) { page ->
                    when (page) {
                        0 -> OnboardingArtworkPage(
                            imageRes = R.drawable.img_album_cat_headphones,
                            badgeIcon = Icons.Rounded.LibraryMusic,
                            title = stringResource(R.string.onboarding_page1_title),
                            body = stringResource(R.string.onboarding_page1_body),
                        )

                        1 -> OnboardingGesturesPage(
                            title = stringResource(R.string.onboarding_page2_title),
                            body = stringResource(R.string.onboarding_page2_body),
                        )

                        else -> OnboardingArtworkPage(
                            imageRes = R.drawable.img_banner_vinyl,
                            badgeIcon = Icons.Rounded.GraphicEq,
                            title = stringResource(R.string.onboarding_page3_title),
                            body = stringResource(R.string.onboarding_page3_body),
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Page Indicator Dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(3) { idx ->
                        val selected = pagerState.currentPage == idx
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .height(8.dp)
                                .width(if (selected) 26.dp else 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) cs.primary else cs.outline.copy(alpha = 0.5f)
                                ),
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Bottom Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onSkipAll,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("onboarding_skip_all_btn"),
                    ) {
                        Text(
                            text = stringResource(R.string.discovery_skip_all),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.onSurfaceVariant,
                        )
                    }

                    val isLastPage = pagerState.currentPage == 2
                    GradientButton(
                        text = stringResource(
                            if (isLastPage) R.string.onboarding_start_exploring else R.string.onboarding_next
                        ),
                        onClick = {
                            if (isLastPage) {
                                onCompleteOverview()
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                        },
                        modifier = Modifier.testTag("onboarding_primary_btn"),
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingArtworkPage(
    imageRes: Int,
    badgeIcon: ImageVector,
    title: String,
    body: String,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, cs.secondary.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
        ) {
            Image(
                painter = painterResource(id = imageRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.52f))
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(cs.primary, cs.tertiary))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(badgeIcon, contentDescription = null, tint = TextPrimaryWhite, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = cs.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun OnboardingGesturesPage(
    title: String,
    body: String,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(cs.surfaceVariant.copy(alpha = 0.72f))
                .border(1.dp, cs.secondary.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GestureZoneRow(
                icon = Icons.Rounded.BrightnessHigh,
                accent = cs.secondary,
                text = stringResource(R.string.discovery_zone_left),
            )
            GestureZoneRow(
                icon = Icons.Rounded.KeyboardArrowDown,
                accent = cs.primary,
                text = stringResource(R.string.discovery_zone_center),
            )
            GestureZoneRow(
                icon = Icons.Rounded.Headphones,
                accent = cs.tertiary,
                text = stringResource(R.string.discovery_zone_right),
            )
            GestureZoneRow(
                icon = Icons.Rounded.Swipe,
                accent = cs.secondary,
                text = stringResource(R.string.discovery_zone_cover),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = cs.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun GestureZoneRow(
    icon: ImageVector,
    accent: Color,
    text: String,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cs.surface.copy(alpha = 0.75f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurface,
        )
    }
}

@Composable
fun FeatureDiscoveryOverlay(
    activeFeature: DiscoveryFeature?,
    bottomNavHeightDp: Dp,
    hasActiveTrack: Boolean,
    onDismissFeature: (DiscoveryFeature) -> Unit,
    onSkipAllTips: () -> Unit,
) {
    AnimatedVisibility(
        visible = activeFeature != null,
        enter = fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 3 },
        exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 3 },
    ) {
        val feature = activeFeature ?: return@AnimatedVisibility
        val cs = MaterialTheme.colorScheme

        val boxAlignment = when (feature) {
            DiscoveryFeature.NOW_PLAYING_GESTURES -> Alignment.Center
            else -> Alignment.BottomCenter
        }
        val bottomPad = when (feature) {
            DiscoveryFeature.LIBRARY,
            DiscoveryFeature.PLAYLIST -> bottomNavHeightDp + if (hasActiveTrack) 80.dp else 16.dp
            DiscoveryFeature.MINI_PLAYER -> bottomNavHeightDp + 80.dp
            DiscoveryFeature.EQUALIZER -> 24.dp
            DiscoveryFeature.NOW_PLAYING_GESTURES -> 0.dp
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(if (feature == DiscoveryFeature.EQUALIZER) Modifier.navigationBarsPadding() else Modifier)
                .padding(start = 16.dp, end = 16.dp, bottom = bottomPad),
            contentAlignment = boxAlignment,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = cs.surface.copy(alpha = 0.96f),
                    border = BorderStroke(1.5.dp, cs.primary.copy(alpha = 0.65f)),
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discovery_card_${feature.name.lowercase()}"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = cs.primary.copy(alpha = 0.20f),
                                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = cs.tertiary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.discovery_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.secondary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            Icon(
                                imageVector = featureIcon(feature),
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        Text(
                            text = featureTitle(feature),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                        )

                        Spacer(Modifier.height(6.dp))

                        if (feature == DiscoveryFeature.NOW_PLAYING_GESTURES) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                GestureZoneRow(
                                    icon = Icons.Rounded.BrightnessHigh,
                                    accent = cs.secondary,
                                    text = stringResource(R.string.discovery_zone_left),
                                )
                                GestureZoneRow(
                                    icon = Icons.Rounded.KeyboardArrowDown,
                                    accent = cs.primary,
                                    text = stringResource(R.string.discovery_zone_center),
                                )
                                GestureZoneRow(
                                    icon = Icons.Rounded.Headphones,
                                    accent = cs.tertiary,
                                    text = stringResource(R.string.discovery_zone_right),
                                )
                                GestureZoneRow(
                                    icon = Icons.Rounded.Swipe,
                                    accent = cs.secondary,
                                    text = stringResource(R.string.discovery_zone_cover),
                                )
                            }
                        } else {
                            Text(
                                text = featureBody(feature),
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = onSkipAllTips,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("discovery_skip_all_btn"),
                            ) {
                                Text(
                                    text = stringResource(R.string.discovery_skip_all),
                                    color = cs.onSurfaceVariant,
                                )
                            }

                            Button(
                                onClick = { onDismissFeature(feature) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = cs.primary,
                                    contentColor = cs.onPrimary,
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("discovery_dismiss_btn"),
                            ) {
                                Text(stringResource(R.string.discovery_got_it))
                            }
                        }
                    }
                }

                // Visual downward pointer toward MiniPlayer when highlighting it
                if (feature == DiscoveryFeature.MINI_PLAYER) {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        shape = CircleShape,
                        color = cs.primary,
                        shadowElevation = 6.dp,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = cs.onPrimary,
                            modifier = Modifier
                                .padding(4.dp)
                                .size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun featureIcon(feature: DiscoveryFeature): ImageVector = when (feature) {
    DiscoveryFeature.LIBRARY -> Icons.Rounded.LibraryMusic
    DiscoveryFeature.MINI_PLAYER -> Icons.Rounded.PlayCircle
    DiscoveryFeature.PLAYLIST -> Icons.AutoMirrored.Rounded.QueueMusic
    DiscoveryFeature.NOW_PLAYING_GESTURES -> Icons.Rounded.TouchApp
    DiscoveryFeature.EQUALIZER -> Icons.Rounded.GraphicEq
}

@Composable
private fun featureTitle(feature: DiscoveryFeature): String = when (feature) {
    DiscoveryFeature.LIBRARY -> stringResource(R.string.discovery_library_title)
    DiscoveryFeature.MINI_PLAYER -> stringResource(R.string.discovery_miniplayer_title)
    DiscoveryFeature.PLAYLIST -> stringResource(R.string.discovery_playlist_title)
    DiscoveryFeature.NOW_PLAYING_GESTURES -> stringResource(R.string.discovery_now_playing_title)
    DiscoveryFeature.EQUALIZER -> stringResource(R.string.discovery_equalizer_title)
}

@Composable
private fun featureBody(feature: DiscoveryFeature): String = when (feature) {
    DiscoveryFeature.LIBRARY -> stringResource(R.string.discovery_library_body)
    DiscoveryFeature.MINI_PLAYER -> stringResource(R.string.discovery_miniplayer_body)
    DiscoveryFeature.PLAYLIST -> stringResource(R.string.discovery_playlist_body)
    DiscoveryFeature.NOW_PLAYING_GESTURES -> stringResource(R.string.gesture_hint_caption)
    DiscoveryFeature.EQUALIZER -> stringResource(R.string.discovery_equalizer_body)
}
