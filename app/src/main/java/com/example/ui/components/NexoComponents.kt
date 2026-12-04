package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.PlaylistArtworkType
import com.example.data.model.Track
import com.example.data.model.resolveTrackFallbackArtworkRes
import com.example.ui.theme.Lavender
import com.example.ui.theme.LocalNexoIsDarkTheme
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.PlaylistHeadphoneBg
import com.example.ui.theme.PlaylistHeartBg
import com.example.ui.theme.PlaylistLeafBg
import com.example.ui.theme.PlaylistMoonBg
import com.example.ui.theme.PlaylistStarBg
import com.example.ui.theme.TextPrimaryWhite

@Composable
fun ThemedPhotoBackdrop(
    @DrawableRes imageRes: Int = R.drawable.img_bg_playlist_cat,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    Box(modifier = modifier.fillMaxSize()) {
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
                        colors = listOf(
                            cs.background.copy(alpha = if (isDark) 0.84f else 0.88f),
                            cs.background.copy(alpha = if (isDark) 0.62f else 0.72f),
                            cs.background.copy(alpha = if (isDark) 0.78f else 0.85f),
                        )
                    )
                )
        )
    }
}

private data class BackdropStarSpec(val fx: Float, val fy: Float, val radiusDp: Float)

private val BACKDROP_STARS = arrayOf(
    BackdropStarSpec(0.12f, 0.08f, 2.2f),
    BackdropStarSpec(0.84f, 0.11f, 3.0f),
    BackdropStarSpec(0.28f, 0.22f, 1.8f),
    BackdropStarSpec(0.67f, 0.18f, 2.5f),
    BackdropStarSpec(0.91f, 0.34f, 2.0f),
    BackdropStarSpec(0.15f, 0.48f, 2.4f),
    BackdropStarSpec(0.76f, 0.56f, 1.9f),
    BackdropStarSpec(0.42f, 0.68f, 2.6f),
    BackdropStarSpec(0.88f, 0.78f, 2.2f),
    BackdropStarSpec(0.20f, 0.86f, 2.8f),
)

@Composable
fun StarryDarkFantasyBackdrop(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    val starPrimary = cs.secondary
    val starAccent = cs.tertiary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(cs.background, cs.surfaceContainerLow, cs.background)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val alphaMul = if (isDark) 1f else 0.35f
            val primaryStarColor = starPrimary.copy(alpha = 0.42f * alphaMul)
            val accentStarColor = starAccent.copy(alpha = 0.32f * alphaMul)
            for (idx in BACKDROP_STARS.indices) {
                val star = BACKDROP_STARS[idx]
                drawCircle(
                    color = if (idx % 2 == 0) primaryStarColor else accentStarColor,
                    radius = star.radiusDp.dp.toPx(),
                    center = Offset(size.width * star.fx, size.height * star.fy),
                )
            }
        }
    }
}

@Composable
fun AppLogo(modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(size)
            .shadow(10.dp, CircleShape, ambientColor = cs.primary, spotColor = cs.tertiary)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(cs.primary, cs.tertiary)
                )
            )
            .border(1.dp, cs.secondary.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Headphones,
            contentDescription = stringResource(R.string.cd_app_logo),
            tint = TextPrimaryWhite,
            modifier = Modifier.size(size * 0.54f),
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .shadow(
                elevation = if (isDark) 8.dp else 4.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.4f else 0.12f),
            ),
        shape = shape,
        color = cs.surfaceVariant.copy(alpha = if (isDark) 0.62f else 0.92f),
        border = BorderStroke(1.dp, cs.secondary.copy(alpha = if (isDark) 0.20f else 0.25f)),
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun GradientButton(
    text: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val shape = CircleShape
    Box(
        modifier = modifier
            .height(48.dp)
            .minimumInteractiveComponentSize()
            .shadow(10.dp, shape, ambientColor = cs.primary, spotColor = cs.tertiary)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(cs.primary, cs.tertiary, cs.secondary)
                )
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = TextPrimaryWhite,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimaryWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    leadingIcon: ImageVector,
    onSeeAll: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = cs.secondary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = cs.onBackground,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onSeeAll != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.action_see_all),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
fun SearchActionButton(
    onClick: () -> Unit,
    testTag: String,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag),
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = stringResource(R.string.action_search),
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
fun MoreActionButton(
    onClick: () -> Unit,
    testTag: String,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag),
    ) {
        Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = stringResource(R.string.action_more_options),
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
fun AlbumArtwork(
    track: Track?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    decodeSizePx: Int = 192,
) {
    val fallbackRes = resolveTrackFallbackArtworkRes(track?.artworkResName)
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val artUri = track?.artworkUri
    val context = LocalContext.current

    Box(modifier = modifier.clip(shape)) {
        if (!artUri.isNullOrBlank()) {
            val request = remember(context, artUri, fallbackRes, decodeSizePx) {
                ImageRequest.Builder(context)
                    .data(artUri)
                    .size(decodeSizePx)
                    .crossfade(180)
                    .error(fallbackRes)
                    .placeholder(fallbackRes)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = stringResource(R.string.cd_album_art),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Image(
                painter = painterResource(id = fallbackRes),
                contentDescription = stringResource(R.string.cd_album_art),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun PlaylistArtworkBadge(
    artworkType: PlaylistArtworkType,
    modifier: Modifier = Modifier,
    size: Dp = 54.dp,
) {
    val (bgColor, icon, iconTint) = when (artworkType) {
        PlaylistArtworkType.HEART_PINK -> Triple(
            PlaylistHeartBg.copy(alpha = 0.28f),
            Icons.Rounded.Favorite,
            PlaylistHeartBg,
        )
        PlaylistArtworkType.STAR_YELLOW -> Triple(
            PlaylistStarBg.copy(alpha = 0.92f),
            Icons.Rounded.Star,
            NeonPurple,
        )
        PlaylistArtworkType.LEAF_GREEN -> Triple(
            PlaylistLeafBg.copy(alpha = 0.25f),
            Icons.Rounded.Eco,
            PlaylistLeafBg,
        )
        PlaylistArtworkType.MOON_PURPLE -> Triple(
            PlaylistMoonBg.copy(alpha = 0.28f),
            Icons.Rounded.NightsStay,
            Lavender,
        )
        PlaylistArtworkType.HEADPHONES_INDIGO -> Triple(
            PlaylistHeadphoneBg.copy(alpha = 0.35f),
            Icons.Rounded.Headphones,
            Lavender,
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.dp, iconTint.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(size * 0.52f),
        )
    }
}

@Composable
fun NexoBottomNavigation(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val items = listOf(
        Triple(stringResource(R.string.nav_library), Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
        Triple(stringResource(R.string.nav_playlist), Icons.AutoMirrored.Rounded.QueueMusic, Icons.AutoMirrored.Rounded.QueueMusic),
        Triple(stringResource(R.string.nav_settings), Icons.Rounded.Settings, Icons.Outlined.Settings),
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = cs.background.copy(alpha = 0.96f),
        border = BorderStroke(0.5.dp, cs.outline.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .height(64.dp)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, (label, activeIcon, inactiveIcon) ->
                val selected = selectedTab == index
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .minimumInteractiveComponentSize()
                        .clickable { onSelectTab(index) }
                        .testTag("bottom_nav_tab_$index")
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) cs.primary.copy(alpha = 0.22f) else Color.Transparent)
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) activeIcon else inactiveIcon,
                            contentDescription = label,
                            tint = if (selected) cs.primary else cs.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) cs.onBackground else cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%02d:%02d".format(min, sec)
}
