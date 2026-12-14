package com.youandme.app.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Rational
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.google.firebase.FirebaseApp
import com.youandme.app.model.ChatMessage
import com.youandme.app.model.ChatThemeStyle
import com.youandme.app.model.ConnectionState
import com.youandme.app.model.VideoSourceType
import com.youandme.app.ui.WatchRoomUiState
import com.youandme.app.ui.components.ChatPanel
import com.youandme.app.ui.components.FloatingChatOverlay
import com.youandme.app.ui.components.FloatingVibeOverlay
import com.youandme.app.ui.theme.*
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.util.Locale
import kotlin.math.abs

@Composable
fun WatchRoomScreen(
    uiState: WatchRoomUiState,
    displayName: String,
    chatTheme: ChatThemeStyle,
    onChangeChatTheme: (ChatThemeStyle) -> Unit,
    chatWallpaperUri: String? = null,
    onChangeChatWallpaper: ((String?) -> Unit)? = null,
    activeVideoTrack: VideoTrack?,
    connectionState: ConnectionState,
    eglBaseContext: EglBase.Context?,
    isInPipMode: Boolean,
    onSelectLocalVideo: (Uri) -> Unit,
    onSelectOnlineUrl: (String) -> Unit,
    onStartReelsScreenShare: (Intent) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onStopPlayback: () -> Unit,
    onTransferLeadership: (toPartner: Boolean) -> Unit,
    onSendHeartbeat: () -> Unit,
    onSendFloatingEmoji: (String) -> Unit,
    onSendSticker: (String, String, String) -> Unit,
    onSetReplyingTo: (ChatMessage?) -> Unit,
    onReactToMessage: (String, String) -> Unit,
    onSendMessage: (String) -> Unit,
    onDismissWelcome: () -> Unit,
    onLeaveRoom: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val clipboard = LocalClipboardManager.current

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onSelectLocalVideo(uri)
        }
    }

    val screenShareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            onStartReelsScreenShare(data)
            // Enter PiP automatically so you can open Instagram Reels / Shorts while streaming + seeing floating chat!
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(9, 16))
                    .build()
                activity?.enterPictureInPictureMode(params)
            }
        }
    }

    var isFullScreen by remember { mutableStateOf(false) }
    var isScreenLocked by remember { mutableStateOf(false) }
    var showFullScreenChatDrawer by remember { mutableStateOf(false) }
    var showControlsOverlay by remember { mutableStateOf(true) }
    var showOnlineUrlDialog by remember { mutableStateOf(false) }
    var onlineUrlInput by remember { mutableStateOf("") }
    var gestureHudText by remember { mutableStateOf<String?>(null) }

    val projectId = remember {
        runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull() ?: "youandme"
    }

    LaunchedEffect(uiState.heartbeatPulseTrigger) {
        if (uiState.heartbeatPulseTrigger > 0L) {
            runCatching {
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 90, 80, 140), -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(200)
                }
            }
        }
    }

    LaunchedEffect(uiState.subtleMessageVibrateTrigger) {
        if (uiState.subtleMessageVibrateTrigger > 0L) {
            runCatching {
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(45L, 90))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(45L)
                }
            }
        }
    }

    LaunchedEffect(isFullScreen) {
        activity?.requestedOrientation = if (isFullScreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    BackHandler {
        if (isScreenLocked) {
            // Locked
        } else if (isFullScreen) {
            isFullScreen = false
            showFullScreenChatDrawer = false
        } else {
            onLeaveRoom()
        }
    }

    val room = uiState.room
    val playback = uiState.playbackState
    val partnerIsLeader = room != null && room.guestUid != null && room.leaderUid == room.guestUid

    if (uiState.roomEnded) {
        AlertDialog(
            onDismissRequest = onLeaveRoom,
            containerColor = NavySurface,
            title = { Text("Watch Session Ended") },
            text = { Text("The host has closed this private watch room.") },
            confirmButton = {
                Button(
                    onClick = onLeaveRoom,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPink)
                ) {
                    Text("Back to Home", color = NavyBackground)
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(NavyBackground)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Room Bar
            if (!isFullScreen && !isInPipMode && room != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Room: ${room.roomId}",
                                style = MaterialTheme.typography.titleMedium,
                                color = AccentPink
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            ConnectionBadge(connectionState, room.guestOnline)
                        }
                        Text(
                            text = "${room.hostName} ❤️ ${room.guestName ?: "Waiting for partner..."}",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (uiState.isHost && room.guestUid != null) {
                            IconButton(
                                onClick = { onTransferLeadership(!partnerIsLeader) }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WorkspacePremium,
                                    contentDescription = "Transfer Leadership",
                                    tint = if (partnerIsLeader) StatusAmber else TextSecondary
                                )
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            IconButton(
                                onClick = {
                                    val params = PictureInPictureParams.Builder()
                                        .setAspectRatio(Rational(16, 9))
                                        .build()
                                    activity?.enterPictureInPictureMode(params)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PictureInPictureAlt,
                                    contentDescription = "Mini Player (PiP)",
                                    tint = SecondaryPink
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                val inviteLink = "https://$projectId.web.app/join/${room.roomId}"
                                val inviteText = "Watch with me on you&me ❤️\nTap link to join: $inviteLink\nRoom Code: ${room.roomId}"
                                clipboard.setText(AnnotatedString(inviteLink))
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, inviteText)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Invite Partner"))
                            }
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share Invite", tint = SecondaryPink)
                        }

                        IconButton(onClick = onLeaveRoom) {
                            Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = "Leave Room", tint = StatusRed)
                        }
                    }
                }

                if (partnerIsLeader) {
                    Surface(
                        color = StatusAmber.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "👑 ${room.guestName ?: "Partner"} is the Room Leader and controls playback",
                            color = StatusAmber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Video Player Container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isFullScreen || isInPipMode) Modifier.fillMaxSize()
                        else Modifier.aspectRatio(16f / 9f)
                    )
                    .background(Color.Black)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(isScreenLocked, uiState.canControlPlayback, playback.positionMs) {
                            detectTapGestures(
                                onTap = {
                                    showControlsOverlay = !showControlsOverlay
                                },
                                onDoubleTap = { offset ->
                                    if (!isScreenLocked && uiState.canControlPlayback) {
                                        val isLeft = offset.x < size.width / 2f
                                        val delta = if (isLeft) -10_000L else 10_000L
                                        onSeekTo((playback.positionMs + delta).coerceAtLeast(0L))
                                        gestureHudText = if (isLeft) "⏪ -10s" else "⏩ +10s"
                                    }
                                }
                            )
                        }
                        .pointerInput(isScreenLocked) {
                            detectVerticalDragGestures(
                                onDragEnd = { gestureHudText = null },
                                onVerticalDrag = { change, dragAmount ->
                                    if (isScreenLocked) return@detectVerticalDragGestures
                                    change.consume()
                                    val isLeftSide = change.position.x < size.width / 2f
                                    val deltaFraction = -dragAmount / size.height.coerceAtLeast(1)
                                    if (isLeftSide && activity != null) {
                                        val lp = activity.window.attributes
                                        val current = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                                        val updated = (current + deltaFraction).coerceIn(0.05f, 1.0f)
                                        lp.screenBrightness = updated
                                        activity.window.attributes = lp
                                        gestureHudText = "☀️ Brightness ${(updated * 100).toInt()}%"
                                    } else {
                                        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        if (abs(dragAmount) > 12f) {
                                            val dir = if (dragAmount < 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
                                            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0)
                                            val pct = ((curVol.toFloat() / maxVol.coerceAtLeast(1)) * 100).toInt()
                                            gestureHudText = "🔊 Volume $pct%"
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    if (room?.sourceType == VideoSourceType.ONLINE_URL.name && room.onlineUrl.isNotBlank()) {
                        SyncedOnlineExoPlayer(
                            url = room.onlineUrl,
                            isPlaying = playback.isPlaying,
                            targetPositionMs = playback.positionMs
                        )
                    } else if (activeVideoTrack != null && eglBaseContext != null) {
                        WebRtcVideoSurface(
                            videoTrack = activeVideoTrack,
                            eglBaseContext = eglBaseContext,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = AccentPink,
                                modifier = Modifier.size(42.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (uiState.isHost) {
                                    "Pick a Phone Movie, Video URL, or tap Reels Share 📱"
                                } else {
                                    "Waiting for ${room?.hostName ?: "host"} to start..."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Floating Vibe Overlay
                if (!isInPipMode) {
                    FloatingVibeOverlay(
                        emojiBursts = uiState.activeEmojiBursts,
                        heartbeatPulseTrigger = uiState.heartbeatPulseTrigger,
                        laughPulseTrigger = uiState.laughPulseTrigger
                    )
                }

                // Floating Chat Overlay in Fullscreen OR PiP Reels Mode!
                if (isFullScreen || isInPipMode) {
                    FloatingChatOverlay(
                        floatingMessages = uiState.floatingQueue,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }

                if (gestureHudText != null) {
                    Surface(
                        color = NavyBackground.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Text(
                            text = gestureHudText!!,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }

                // Top-layer Interactive Controls (Play/Pause/Seek always clickable!)
                if (isScreenLocked && !isInPipMode) {
                    if (showControlsOverlay) {
                        IconButton(
                            onClick = { isScreenLocked = false },
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(16.dp)
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(NavyBackground.copy(alpha = 0.8f))
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = "Unlock Screen", tint = AccentPink)
                        }
                    }
                } else if (showControlsOverlay && !isInPipMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f))
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = room?.videoTitle?.ifEmpty { "you&me Cinema" } ?: "you&me Cinema",
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            if (isFullScreen) {
                                IconButton(
                                    onClick = { isScreenLocked = true },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(NavyBackground.copy(alpha = 0.65f))
                                ) {
                                    Icon(Icons.Rounded.LockOpen, contentDescription = "Lock Screen", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (uiState.canControlPlayback) {
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(28.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onSeekTo((playback.positionMs - 10_000L).coerceAtLeast(0L)) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                ) {
                                    Icon(Icons.Rounded.Replay10, contentDescription = "Rewind 10s", tint = Color.White, modifier = Modifier.size(30.dp))
                                }

                                IconButton(
                                    onClick = { onTogglePlayPause() },
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(AccentPink)
                                ) {
                                    Icon(
                                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "Play/Pause",
                                        tint = NavyBackground,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { onSeekTo(playback.positionMs + 10_000L) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                ) {
                                    Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(30.dp))
                                }
                            }
                        }

                        Column(modifier = Modifier.align(Alignment.BottomCenter)) {
                            if (playback.durationMs > 0L) {
                                Slider(
                                    value = playback.positionMs.toFloat().coerceIn(0f, playback.durationMs.toFloat()),
                                    onValueChange = { if (uiState.canControlPlayback) onSeekTo(it.toLong()) },
                                    valueRange = 0f..playback.durationMs.toFloat(),
                                    enabled = uiState.canControlPlayback,
                                    colors = SliderDefaults.colors(
                                        thumbColor = AccentPink,
                                        activeTrackColor = AccentPink
                                    ),
                                    modifier = Modifier.height(24.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${formatMillis(playback.positionMs)} / ${formatMillis(playback.durationMs)}",
                                    color = Color.White,
                                    fontSize = 12.sp
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = onSendHeartbeat) {
                                        Text("💓", fontSize = 18.sp)
                                    }

                                    if (isFullScreen) {
                                        IconButton(onClick = { onSendFloatingEmoji("❤️") }) {
                                            Text("❤️", fontSize = 18.sp)
                                        }
                                        IconButton(onClick = { showFullScreenChatDrawer = !showFullScreenChatDrawer }) {
                                            Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "Chat", tint = Color.White)
                                        }
                                    }

                                    IconButton(
                                        onClick = {
                                            isFullScreen = !isFullScreen
                                            if (!isFullScreen) {
                                                showFullScreenChatDrawer = false
                                                isScreenLocked = false
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (isFullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                            contentDescription = "Fullscreen",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isFullScreen && showFullScreenChatDrawer && !isInPipMode) {
                    ChatPanel(
                        messages = uiState.messages,
                        currentUid = uiState.currentUid,
                        chatTheme = chatTheme,
                        onChangeChatTheme = onChangeChatTheme,
                        chatWallpaperUri = chatWallpaperUri,
                        onChangeChatWallpaper = onChangeChatWallpaper,
                        replyingTo = uiState.replyingToMessage,
                        onSetReplyingTo = onSetReplyingTo,
                        onReactToMessage = onReactToMessage,
                        onSendMessage = onSendMessage,
                        onSendSticker = onSendSticker,
                        onTrigger2608Fireworks = onSendHeartbeat,
                        onClosePanel = { showFullScreenChatDrawer = false },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(320.dp)
                    )
                }
            }

            // Bottom Media Source Controls (Movie, URL, or Reels Screen Share!)
            if (!isFullScreen && !isInPipMode) {
                if (uiState.isHost) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NavySurfaceElevated)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { videoPickerLauncher.launch(arrayOf("video/*")) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPink),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = NavyBackground, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Movie", color = NavyBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        Button(
                            onClick = {
                                val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                screenShareLauncher.launch(mgr.createScreenCaptureIntent())
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9333EA)),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ScreenShare, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reels Share", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { showOnlineUrlDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(0.9f)
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = SecondaryPink, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("URL", color = TextPrimary, fontSize = 12.sp)
                        }

                        if (playback.isPlaying || playback.positionMs > 0L) {
                            IconButton(onClick = onStopPlayback, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.StopCircle, contentDescription = "Stop", tint = StatusRed)
                            }
                        }
                    }
                }

                // Quick Reaction & Vibe Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NavyBackground)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("❤️", "😂", "😍", "🔥", "😭").forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 20.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onSendFloatingEmoji(emoji) }
                                .padding(6.dp)
                        )
                    }
                    Text(
                        text = "💓 Vibe",
                        fontSize = 13.sp,
                        color = AccentPink,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(AccentPink.copy(alpha = 0.16f))
                            .clickable { onSendHeartbeat() }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                ChatPanel(
                    messages = uiState.messages,
                    currentUid = uiState.currentUid,
                    chatTheme = chatTheme,
                    onChangeChatTheme = onChangeChatTheme,
                    chatWallpaperUri = chatWallpaperUri,
                    onChangeChatWallpaper = onChangeChatWallpaper,
                    replyingTo = uiState.replyingToMessage,
                    onSetReplyingTo = onSetReplyingTo,
                    onReactToMessage = onReactToMessage,
                    onSendMessage = onSendMessage,
                    onSendSticker = onSendSticker,
                    onTrigger2608Fireworks = onSendHeartbeat,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }

        // Grand Partner Welcome Celebration Banner!
        AnimatedVisibility(
            visible = uiState.welcomePartnerName != null && !isInPipMode,
            enter = scaleIn() + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier.align(Alignment.Center).padding(24.dp)
        ) {
            val welcomeName = uiState.welcomePartnerName ?: ""
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = NavySurface,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 2.dp,
                        brush = Brush.horizontalGradient(listOf(AccentPink, SecondaryPink, AccentPink)),
                        shape = RoundedCornerShape(28.dp)
                    )
                    .clickable { onDismissWelcome() }
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                listOf(AccentPink.copy(alpha = 0.22f), NavySurface)
                            )
                        )
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(text = "🎉❤️✨", fontSize = 40.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "WELCOME",
                        fontSize = 14.sp,
                        letterSpacing = 3.sp,
                        fontWeight = FontWeight.Bold,
                        color = SecondaryPink
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = welcomeName,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Joined your private watch room! Enjoy together 🍿💕",
                        fontSize = 14.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    if (showOnlineUrlDialog) {
        AlertDialog(
            onDismissRequest = { showOnlineUrlDialog = false },
            containerColor = NavySurface,
            title = { Text("Watch Online Video URL") },
            text = {
                Column {
                    Text(
                        "Enter a direct MP4, WebM, or HLS (.m3u8) video URL.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = onlineUrlInput,
                        onValueChange = { onlineUrlInput = it },
                        placeholder = { Text("https://example.com/movie.mp4") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOnlineUrlDialog = false
                        onSelectOnlineUrl(onlineUrlInput)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPink)
                ) {
                    Text("Load Video", color = NavyBackground, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showOnlineUrlDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ConnectionBadge(state: ConnectionState, guestOnline: Boolean) {
    val (label, color) = when {
        state == ConnectionState.CONNECTED -> "Live HD" to StatusGreen
        state == ConnectionState.RECONNECTING -> "Reconnecting..." to StatusAmber
        guestOnline -> "Partner Joined" to SecondaryPink
        else -> "Waiting" to TextSecondary
    }
    Surface(
        color = color.copy(alpha = 0.18f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun WebRtcVideoSurface(
    videoTrack: VideoTrack,
    eglBaseContext: EglBase.Context,
    modifier: Modifier = Modifier
) {
    var rendererRef by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    DisposableEffect(videoTrack) {
        onDispose {
            rendererRef?.let { videoTrack.removeSink(it) }
        }
    }

    AndroidView(
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                init(eglBaseContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                setEnableHardwareScaler(true)
                videoTrack.addSink(this)
                rendererRef = this
            }
        },
        modifier = modifier
    )
}

@Composable
private fun SyncedOnlineExoPlayer(
    url: String,
    isPlaying: Boolean,
    targetPositionMs: Long
) {
    val context = LocalContext.current
    val exoPlayer = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
        }
    }

    LaunchedEffect(isPlaying) {
        exoPlayer.playWhenReady = isPlaying
    }

    LaunchedEffect(targetPositionMs) {
        if (abs(exoPlayer.currentPosition - targetPositionMs) > 600L) {
            exoPlayer.seekTo(targetPositionMs)
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                player = exoPlayer
                useController = false
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun formatMillis(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}