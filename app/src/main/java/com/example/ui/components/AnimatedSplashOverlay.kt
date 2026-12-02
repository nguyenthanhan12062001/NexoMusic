package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.example.R
import kotlinx.coroutines.launch

/**
 * Determines whether the Splash Screen can begin Stage 4 exit transition.
 * Never stalls on arbitrary delays once both real startup readiness and the brief
 * logo entrance have finished.
 */
fun shouldTriggerSplashExit(
    isAppReady: Boolean,
    entranceComplete: Boolean,
): Boolean = isAppReady && entranceComplete

@Composable
fun AnimatedSplashOverlay(
    isAppReady: Boolean,
    onSplashExitCompleted: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme

    val entranceScale = remember { Animatable(0.78f) }
    val entranceAlpha = remember { Animatable(0.25f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }
    val loadingAlpha = remember { Animatable(0f) }

    var entranceComplete by remember { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }

    // Stage 1: Smooth Scale + Fade-In entrance + Stage 3 indicator reveal
    LaunchedEffect(Unit) {
        val scaleJob = launch {
            entranceScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 340,
                    easing = CubicBezierEasing(0.18f, 1f, 0.32f, 1f),
                ),
            )
        }
        val alphaJob = launch {
            entranceAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 260,
                    easing = FastOutSlowInEasing,
                ),
            )
        }
        val loadingJob = launch {
            loadingAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 220,
                    delayMillis = 100,
                    easing = FastOutSlowInEasing,
                ),
            )
        }
        scaleJob.join()
        alphaJob.join()
        loadingJob.join()
        entranceComplete = true
    }

    // Stage 4: Seamless transition into Main Screen immediately when real startup is ready
    LaunchedEffect(isAppReady, entranceComplete) {
        if (shouldTriggerSplashExit(isAppReady, entranceComplete) && !isExiting) {
            isExiting = true
            val fadeLoadJob = launch {
                loadingAlpha.animateTo(0f, tween(130, easing = FastOutSlowInEasing))
            }
            val scaleOutJob = launch {
                exitScale.animateTo(1.07f, tween(260, easing = FastOutSlowInEasing))
            }
            val fadeOutJob = launch {
                exitAlpha.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
            }
            fadeLoadJob.join()
            scaleOutJob.join()
            fadeOutJob.join()
            onSplashExitCompleted()
        }
    }

    // Stage 2: Subtle continuous breathing pulse + radial glow (stopped cleanly on exit)
    val pulseTransition = rememberInfiniteTransition(label = "nexoSplashPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isExiting) 1f else 1.032f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.26f,
        targetValue = if (isExiting) 0.26f else 0.48f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glowAlpha",
    )
    val glowScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = if (isExiting) 1f else 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glowScale",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exitAlpha.value }
            .background(
                Brush.verticalGradient(
                    colors = listOf(cs.background, cs.surfaceContainerLow, cs.background)
                )
            )
            // Prevent touch pass-through while Splash is active
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .testTag("animated_splash_screen"),
        contentAlignment = Alignment.Center,
    ) {
        val minDim = min(maxWidth, maxHeight)
        val logoSize = (minDim * 0.30f).coerceIn(108.dp, 148.dp)
        val glowSize = logoSize * 1.95f
        val logoCorner = logoSize * 0.24f

        val glowPrimary = cs.primary
        val glowAccent = cs.tertiary

        // Ambient radial aura behind centered logo
        Canvas(
            modifier = Modifier
                .size(glowSize)
                .graphicsLayer {
                    val s = entranceScale.value * glowScale
                    scaleX = s
                    scaleY = s
                    alpha = entranceAlpha.value * glowAlpha
                }
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowPrimary.copy(alpha = 0.55f),
                        glowAccent.copy(alpha = 0.22f),
                        Color.Transparent,
                    )
                ),
                radius = size.minDimension / 2f,
            )
        }

        // Official Nexo Music logo centered with preserved 1:1 aspect ratio
        Box(
            modifier = Modifier
                .size(logoSize)
                .aspectRatio(1f)
                .graphicsLayer {
                    val totalScale = entranceScale.value * pulseScale * exitScale.value
                    scaleX = totalScale
                    scaleY = totalScale
                    alpha = entranceAlpha.value
                }
                .clip(RoundedCornerShape(logoCorner))
                .border(
                    width = 1.dp,
                    color = cs.secondary.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(logoCorner),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.nexo_launcher_art),
                contentDescription = stringResource(R.string.cd_app_logo),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Stage 3: Minimal real-time loading indicator positioned cleanly below the centered logo
        if (!isAppReady || loadingAlpha.value > 0.01f) {
            CircularProgressIndicator(
                modifier = Modifier
                    .offset(y = (logoSize / 2f) + 32.dp)
                    .size(20.dp)
                    .graphicsLayer { alpha = loadingAlpha.value }
                    .testTag("splash_loading_indicator"),
                color = cs.secondary,
                trackColor = cs.secondary.copy(alpha = 0.16f),
                strokeWidth = 2.2.dp,
            )
        }
    }
}
