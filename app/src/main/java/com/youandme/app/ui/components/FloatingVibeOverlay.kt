package com.youandme.app.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youandme.app.model.VibeEvent
import kotlin.random.Random

@Composable
fun FloatingVibeOverlay(
    emojiBursts: List<VibeEvent>,
    heartbeatPulseTrigger: Long,
    laughPulseTrigger: Long = 0L,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (laughPulseTrigger > 0L) {
            key(laughPulseTrigger) {
                LaughingEdgeGlowOverlay()
            }
        }
        if (heartbeatPulseTrigger > 0L) {
            key(heartbeatPulseTrigger) {
                HeartbeatEdgeAndPulseOverlay()
            }
        }
        emojiBursts.forEach { vibe ->
            key(vibe.id) {
                RisingEmojiItem(emoji = vibe.emoji)
            }
        }
    }
}

@Composable
private fun LaughingEdgeGlowOverlay() {
    val glowAlpha = remember { Animatable(0f) }
    val emojiScale = remember { Animatable(0.4f) }

    LaunchedEffect(Unit) {
        glowAlpha.animateTo(0.48f, animationSpec = tween(320, easing = FastOutSlowInEasing))
        emojiScale.animateTo(1.35f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        glowAlpha.animateTo(0.22f, animationSpec = tween(260))
        glowAlpha.animateTo(0.42f, animationSpec = tween(260))
        glowAlpha.animateTo(0f, animationSpec = tween(900))
    }

    val goldenYellow = Color(0xFFFFD54F)

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.TopCenter)
                .alpha(glowAlpha.value)
                .background(Brush.verticalGradient(listOf(goldenYellow.copy(alpha = 0.75f), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.BottomCenter)
                .alpha(glowAlpha.value)
                .background(Brush.verticalGradient(listOf(Color.Transparent, goldenYellow.copy(alpha = 0.75f))))
        )
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(52.dp)
                .align(Alignment.CenterStart)
                .alpha(glowAlpha.value)
                .background(Brush.horizontalGradient(listOf(goldenYellow.copy(alpha = 0.75f), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(52.dp)
                .align(Alignment.CenterEnd)
                .alpha(glowAlpha.value)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, goldenYellow.copy(alpha = 0.75f))))
        )
        Text(
            text = "😂",
            fontSize = 58.sp,
            modifier = Modifier
                .align(Alignment.Center)
                .scale(emojiScale.value)
                .alpha((glowAlpha.value * 2f).coerceIn(0f, 1f))
        )
    }
}

@Composable
private fun HeartbeatEdgeAndPulseOverlay() {
    val scale = remember { Animatable(0.4f) }
    val alpha = remember { Animatable(0.95f) }
    val romanticPink = Color(0xFFFF6B9D)

    LaunchedEffect(Unit) {
        scale.animateTo(1.5f, animationSpec = tween(420, easing = FastOutSlowInEasing))
        scale.animateTo(1.1f, animationSpec = tween(220))
        scale.animateTo(1.6f, animationSpec = tween(420))
        alpha.animateTo(0f, animationSpec = tween(650))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .align(Alignment.TopCenter)
                .alpha(alpha.value * 0.45f)
                .background(Brush.verticalGradient(listOf(romanticPink, Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .align(Alignment.BottomCenter)
                .alpha(alpha.value * 0.45f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, romanticPink)))
        )
        Text(
            text = "💓",
            fontSize = 64.sp,
            modifier = Modifier
                .align(Alignment.Center)
                .scale(scale.value)
                .alpha(alpha.value)
        )
    }
}

@Composable
private fun RisingEmojiItem(emoji: String) {
    val startOffsetX = remember { Random.nextInt(16, 76) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2400, easing = FastOutSlowInEasing)
        )
    }

    val yOffset = (-230f * progress.value).dp
    val alpha = if (progress.value < 0.7f) 1f else (1f - (progress.value - 0.7f) / 0.3f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomEnd
    ) {
        Text(
            text = emoji,
            fontSize = 30.sp,
            modifier = Modifier
                .padding(end = startOffsetX.dp, bottom = 54.dp)
                .offset(y = yOffset)
                .alpha(alpha)
        )
    }
}
