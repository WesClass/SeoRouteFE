package com.example.seoroute.ui.screens

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.seoroute.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Layer geometry, measured on welcome_logo_mask.png (818 px wide). The emblem layer is the top
// 480 px of that image with the map pin cut out; the pin layer is the cut-out piece.
private const val EMBLEM_RATIO = 818f / 480f
private const val WORDMARK_RATIO = 818f / 124f
private const val TAGLINE_RATIO = 818f / 42f
private const val PIN_LEFT = 329f / 818f
private const val PIN_TOP = 136f / 480f
private const val PIN_WIDTH = 169f / 818f
private const val PIN_HEIGHT = 211f / 480f
private const val PIN_TIP_X = 413f / 818f
private const val PIN_TIP_Y = 334f / 480f

private val IntroBackground = Color(0xFFF1EFFF) // same as the system splash background
private val IntroGlow = Color(0xFFDCD8FC)
private val PingColor = Color(0xFFF2506E)

/**
 * Opening animation shown once per cold start, on top of the app while it loads underneath.
 * The emblem springs in, the map pin drops onto the route with a location ping, the wordmark
 * and tagline rise in, then the whole layer fades away. Tap anywhere to skip. It is skipped
 * entirely when the system "remove animations" setting is on.
 */
@Composable
fun IntroAnimation(onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val finish by rememberUpdatedState(onFinished)
    val animationsOff = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }

    val glow = remember { Animatable(0f) }
    val emblemAlpha = remember { Animatable(0f) }
    val emblemScale = remember { Animatable(0.72f) }
    val pinAlpha = remember { Animatable(0f) }
    val pinDrop = remember { Animatable(-1.4f) } // in pin heights above its resting place
    val ping = remember { Animatable(0f) }
    val wordAlpha = remember { Animatable(0f) }
    val wordRise = remember { Animatable(1f) }
    val tagAlpha = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        if (animationsOff) {
            finish()
            return@LaunchedEffect
        }
        launch { glow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        launch { emblemAlpha.animateTo(1f, tween(320)) }
        launch {
            emblemScale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow))
        }
        delay(280)
        launch { pinAlpha.animateTo(1f, tween(140)) }
        pinDrop.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 420f))
        launch { ping.animateTo(1f, tween(750, easing = LinearOutSlowInEasing)) }
        launch { wordAlpha.animateTo(1f, tween(380)) }
        launch { wordRise.animateTo(0f, tween(480, easing = FastOutSlowInEasing)) }
        delay(240)
        tagAlpha.animateTo(1f, tween(380))
        delay(650)
        exit.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        finish()
    }

    val density = LocalDensity.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = 1f - exit.value
                val s = 1f + 0.06f * exit.value
                scaleX = s
                scaleY = s
            }
            .background(IntroBackground)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { finish() },
        contentAlignment = Alignment.Center
    ) {
        // Soft background glows, echoing the circles on the Welcome screen.
        Canvas(Modifier.fillMaxSize()) {
            val g = glow.value
            drawCircle(
                color = IntroGlow.copy(alpha = 0.55f * g),
                radius = size.width * 0.62f * (0.6f + 0.4f * g),
                center = Offset(size.width * 0.95f, size.height * 0.12f)
            )
            drawCircle(
                color = IntroGlow.copy(alpha = 0.45f * g),
                radius = size.width * 0.5f * (0.6f + 0.4f * g),
                center = Offset(size.width * 0.02f, size.height * 0.9f)
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(0.66f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(EMBLEM_RATIO)
                    .graphicsLayer {
                        alpha = emblemAlpha.value
                        scaleX = emblemScale.value
                        scaleY = emblemScale.value
                    }
            ) {
                val w = maxWidth
                val h = maxHeight
                Image(
                    painter = painterResource(R.drawable.intro_emblem),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
                // Location ping where the pin lands: a flattened ring spreading over the map.
                Canvas(Modifier.fillMaxSize()) {
                    val p = ping.value
                    if (p > 0f && p < 1f) {
                        val center = Offset(size.width * PIN_TIP_X, size.height * PIN_TIP_Y)
                        val rx = size.width * 0.28f * p
                        val ry = rx * 0.38f
                        drawOval(
                            color = PingColor.copy(alpha = 0.55f * (1f - p)),
                            topLeft = Offset(center.x - rx, center.y - ry),
                            size = Size(rx * 2, ry * 2),
                            style = Stroke(width = with(density) { 3.dp.toPx() } * (1f - 0.5f * p))
                        )
                    }
                }
                val pinHeightPx = with(density) { (h * PIN_HEIGHT).toPx() }
                Image(
                    painter = painterResource(R.drawable.intro_pin),
                    contentDescription = null,
                    modifier = Modifier
                        .offset(x = w * PIN_LEFT, y = h * PIN_TOP)
                        .size(width = w * PIN_WIDTH, height = h * PIN_HEIGHT)
                        .graphicsLayer {
                            alpha = pinAlpha.value
                            translationY = pinDrop.value * pinHeightPx
                            // Slight squash on impact: the spring overshoots below rest (positive values).
                            val squash = pinDrop.value.coerceIn(0f, 0.12f)
                            scaleY = 1f - squash
                            scaleX = 1f + squash * 0.6f
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                )
            }
            Spacer(Modifier.height(18.dp))
            Image(
                painter = painterResource(R.drawable.intro_wordmark),
                contentDescription = "SeoRoute",
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(WORDMARK_RATIO)
                    .graphicsLayer {
                        alpha = wordAlpha.value
                        translationY = wordRise.value * with(density) { 22.dp.toPx() }
                    }
            )
            Spacer(Modifier.height(10.dp))
            Image(
                painter = painterResource(R.drawable.intro_tagline),
                contentDescription = "Discover Seoul. Follow the Route.",
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(TAGLINE_RATIO)
                    .graphicsLayer { alpha = tagAlpha.value }
            )
        }
    }
}
