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
        if (laughPulseTrigger > 0L) { key(laughPulseTrigger) { LaughingEdgeGlowOverlay() } }
        if (heartbeatPulseTrigger > 0L) { key(heartbeatPulseTrigger) { HeartbeatEdgeAndPulseOverlay() } }
        emojiBursts.forEach { vibe -> key(vibe.id) { RisingEmojiItem(emoji = vibe.emoji) } }
    }
}

@Composable
private fun LaughingEdgeGlowOverlay() {
    val glowAlpha = remember { Animatable(0f) }
    val emojiScale = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) {
        glowAlpha.animateTo(0.48f, tween(320))
        emojiScale.animateTo(1.35f, spring())
        glowAlpha.animateTo(0f, tween(900))
    }
    val y = Color(0xFFFFD54F)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(64.dp).align(Alignment.TopCenter).alpha(glowAlpha.value).background(Brush.verticalGradient(listOf(y.copy(0.75f), Color.Transparent))))
        Box(Modifier.fillMaxWidth().height(64.dp).align(Alignment.BottomCenter).alpha(glowAlpha.value).background(Brush.verticalGradient(listOf(Color.Transparent, y.copy(0.75f)))))
        Text("😂", fontSize = 58.sp, modifier = Modifier.align(Alignment.Center).scale(emojiScale.value).alpha((glowAlpha.value * 2f).coerceIn(0f, 1f)))
    }
}

@Composable
private fun HeartbeatEdgeAndPulseOverlay() {
    val scale = remember { Animatable(0.4f) }
    val alpha = remember { Animatable(0.95f) }
    val pink = Color(0xFFFF6B9D)
    LaunchedEffect(Unit) {
        scale.animateTo(1.5f, tween(420))
        scale.animateTo(1.1f, tween(220))
        scale.animateTo(1.6f, tween(420))
        alpha.animateTo(0f, tween(650))
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(54.dp).align(Alignment.TopCenter).alpha(alpha.value * 0.45f).background(Brush.verticalGradient(listOf(pink, Color.Transparent))))
        Box(Modifier.fillMaxWidth().height(54.dp).align(Alignment.BottomCenter).alpha(alpha.value * 0.45f).background(Brush.verticalGradient(listOf(Color.Transparent, pink))))
        Text("💓", fontSize = 64.sp, modifier = Modifier.align(Alignment.Center).scale(scale.value).alpha(alpha.value))
    }
}

@Composable
private fun RisingEmojiItem(emoji: String) {
    val x = remember { Random.nextInt(16, 76) }
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(2400)) }
    val a = if (p.value < 0.7f) 1f else (1f - (p.value - 0.7f) / 0.3f).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Text(emoji, fontSize = 30.sp, modifier = Modifier.padding(end = x.dp, bottom = 54.dp).offset(y = (-230f * p.value).dp).alpha(a))
    }
}
