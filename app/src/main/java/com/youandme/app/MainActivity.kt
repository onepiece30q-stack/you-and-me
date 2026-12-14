package com.youandme.app

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.youandme.app.data.CoupleHubRepository
import com.youandme.app.data.RoomRepository
import com.youandme.app.model.*
import com.youandme.app.streaming.HostStreamForegroundService
import com.youandme.app.ui.WatchRoomViewModel
import com.youandme.app.ui.screens.HomeScreen
import com.youandme.app.ui.screens.WatchRoomScreen
import com.youandme.app.ui.theme.AccentPink
import com.youandme.app.ui.theme.NavyBackground
import com.youandme.app.ui.theme.StatusRed
import com.youandme.app.ui.theme.TextSecondary
import com.youandme.app.ui.theme.YouAndMeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

class MainActivity : ComponentActivity() {

    private val isInPipState = mutableStateOf(false)
    private var isCurrentlyInWatchRoom = false

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipState.value = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isCurrentlyInWatchRoom && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prefs = getSharedPreferences("youandme_prefs", Context.MODE_PRIVATE)

        setContent {
            YouAndMeTheme {
                val scope = rememberCoroutineScope()
                val roomRepository = remember { RoomRepository() }
                val hubRepository = remember { CoupleHubRepository() }

                var displayName by remember {
                    mutableStateOf(prefs.getString("display_name", "") ?: "")
                }
                var profileBio by remember {
                    mutableStateOf(prefs.getString("profile_bio", "") ?: "")
                }
                var profilePhotoUri by remember {
                    mutableStateOf(prefs.getString("profile_photo_uri", null))
                }
                var chatTheme by remember {
                    val savedName = prefs.getString("chat_theme", ChatThemeStyle.MIDNIGHT_ROMANCE.name)
                    mutableStateOf(
                        runCatching { ChatThemeStyle.valueOf(savedName ?: "") }
                            .getOrDefault(ChatThemeStyle.MIDNIGHT_ROMANCE)
                    )
                }
                var chatWallpaperUri by remember {
                    mutableStateOf(prefs.getString("chat_wallpaper_uri", null))
                }
                var overlayPrefs by remember {
                    mutableStateOf(
                        OverlayPreferences(
                            enabled = prefs.getBoolean("overlay_enabled", true),
                            durationSeconds = prefs.getInt("overlay_duration", 5)
                        )
                    )
                }

                // Privacy & Security Settings
                var appLockEnabled by remember {
                    mutableStateOf(prefs.getBoolean("app_lock_enabled", false))
                }
                var appLockPin by remember {
                    mutableStateOf(prefs.getString("app_lock_pin", "2608") ?: "2608")
                }
                var isAppUnlocked by remember {
                    mutableStateOf(!prefs.getBoolean("app_lock_enabled", false))
                }
                var screenshotShieldEnabled by remember {
                    mutableStateOf(prefs.getBoolean("screenshot_shield_enabled", true))
                }

                LaunchedEffect(screenshotShieldEnabled) {
                    if (screenshotShieldEnabled) {
                        window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                var coupleProfile by remember { mutableStateOf(CoupleProfile()) }
                var partnerLiveProfile by remember { mutableStateOf<CoupleProfile?>(null) }
                var activeRoomId by remember { mutableStateOf<String?>(null) }
                var isLoading by remember { mutableStateOf(false) }
                var homeError by remember { mutableStateOf<String?>(null) }
                val inPip by isInPipState

                isCurrentlyInWatchRoom = activeRoomId != null

                LaunchedEffect(Unit) {
                    runCatching {
                        val synced = hubRepository.syncMyProfile(displayName, profileBio)
                        coupleProfile = synced
                        hubRepository.observeMyProfile(synced.uid).collect { latest ->
                            if (latest != null) coupleProfile = latest
                        }
                    }.onFailure {
                        homeError = "Connecting to couple cloud..."
                    }
                }

                LaunchedEffect(coupleProfile.partnerUid) {
                    if (coupleProfile.partnerUid.isNotBlank()) {
                        hubRepository.observePartnerLiveProfile(coupleProfile.partnerUid).collect { p ->
                            partnerLiveProfile = p
                        }
                    } else {
                        partnerLiveProfile = null
                    }
                }

                val effectiveCoupleProfile = remember(coupleProfile, partnerLiveProfile) {
                    val p = partnerLiveProfile
                    if (p != null) {
                        coupleProfile.copy(
                            partnerName = p.name.ifBlank { coupleProfile.partnerName },
                            partnerBio = p.bio.ifBlank { coupleProfile.partnerBio },
                            partnerPhotoBase64 = p.photoBase64.ifBlank { coupleProfile.partnerPhotoBase64 },
                            online = p.online,
                            lastSeen = p.lastSeen
                        )
                    } else {
                        coupleProfile
                    }
                }

                if (appLockEnabled && !isAppUnlocked) {
                    AppLockGateScreen(
                        expectedPin = appLockPin,
                        onUnlocked = { isAppUnlocked = true }
                    )
                    return@YouAndMeTheme
                }

                val pairId = effectiveCoupleProfile.couplePairId.ifBlank {
                    if (effectiveCoupleProfile.uid.isNotBlank()) "solo_${effectiveCoupleProfile.uid}" else ""
                }

                val directMessagesState = if (pairId.isNotBlank()) {
                    hubRepository.observeDirectMessages(pairId).collectAsState(initial = emptyList())
                } else {
                    remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
                }
                val directMessages by directMessagesState

                val vaultNotesState = if (pairId.isNotBlank()) {
                    hubRepository.observeVaultNotes(pairId).collectAsState(initial = emptyList())
                } else {
                    remember { mutableStateOf<List<VaultNote>>(emptyList()) }
                }
                val vaultNotes by vaultNotesState

                val vaultMediaState = if (pairId.isNotBlank()) {
                    hubRepository.observeVaultMedia(pairId).collectAsState(initial = emptyList())
                } else {
                    remember { mutableStateOf<List<VaultMediaItem>>(emptyList()) }
                }
                val vaultMedia by vaultMediaState

                val watchHistoryState = if (pairId.isNotBlank()) {
                    hubRepository.observeWatchHistory(pairId).collectAsState(initial = emptyList())
                } else {
                    remember { mutableStateOf<List<WatchHistoryItem>>(emptyList()) }
                }
                val watchHistory by watchHistoryState

                val puzzleStateFlow = if (pairId.isNotBlank()) {
                    hubRepository.observePuzzleState(pairId).collectAsState(initial = PuzzleSessionState())
                } else {
                    remember { mutableStateOf(PuzzleSessionState()) }
                }
                val puzzleState by puzzleStateFlow

                val roomId = activeRoomId
                if (roomId == null) {
                    HomeScreen(
                        coupleProfile = effectiveCoupleProfile,
                        partnerLiveProfile = partnerLiveProfile,
                        displayName = displayName,
                        onDisplayNameChange = { newName ->
                            displayName = newName
                            prefs.edit().putString("display_name", newName).apply()
                            scope.launch {
                                runCatching { hubRepository.syncMyProfile(newName, profileBio) }
                            }
                        },
                        profileBio = profileBio,
                        onProfileBioChange = { newBio ->
                            profileBio = newBio
                            prefs.edit().putString("profile_bio", newBio).apply()
                            scope.launch {
                                runCatching { hubRepository.syncMyProfile(displayName, newBio) }
                            }
                        },
                        profilePhotoUri = profilePhotoUri,
                        onProfilePhotoChange = { newUri ->
                            profilePhotoUri = newUri
                            prefs.edit().putString("profile_photo_uri", newUri).apply()
                            if (!newUri.isNullOrBlank()) {
                                scope.launch {
                                    val encodedPhoto = encodeUriToAvatarBase64(this@MainActivity, Uri.parse(newUri))
                                    if (!encodedPhoto.isNullOrBlank()) {
                                        runCatching {
                                            hubRepository.syncMyProfile(displayName, profileBio, encodedPhoto)
                                        }
                                    }
                                }
                            }
                        },
                        chatTheme = chatTheme,
                        onChangeChatTheme = { newTheme ->
                            chatTheme = newTheme
                            prefs.edit().putString("chat_theme", newTheme.name).apply()
                        },
                        chatWallpaperUri = chatWallpaperUri,
                        onChangeChatWallpaper = { newWallUri ->
                            chatWallpaperUri = newWallUri
                            prefs.edit().putString("chat_wallpaper_uri", newWallUri).apply()
                        },
                        overlayPrefs = overlayPrefs,
                        onOverlayPrefsChange = { newPrefs ->
                            overlayPrefs = newPrefs
                            prefs.edit()
                                .putBoolean("overlay_enabled", newPrefs.enabled)
                                .putInt("overlay_duration", newPrefs.durationSeconds)
                                .apply()
                        },
                        appLockEnabled = appLockEnabled,
                        onAppLockChange = { enabled, newPin ->
                            appLockEnabled = enabled
                            if (newPin.length == 4) {
                                appLockPin = newPin
                                prefs.edit().putString("app_lock_pin", newPin).apply()
                            }
                            prefs.edit().putBoolean("app_lock_enabled", enabled).apply()
                        },
                        screenshotShieldEnabled = screenshotShieldEnabled,
                        onScreenshotShieldChange = { enabled ->
                            screenshotShieldEnabled = enabled
                            prefs.edit().putBoolean("screenshot_shield_enabled", enabled).apply()
                        },
                        directMessages = directMessages,
                        onSendDirectMessage = { text ->
                            scope.launch {
                                hubRepository.sendDirectMessage(
                                    pairId = pairId,
                                    senderName = displayName.ifBlank { "Me" },
                                    text = text
                                )
                            }
                        },
                        onSendDirectSticker = { art, label, imgBase64 ->
                            scope.launch {
                                hubRepository.sendDirectMessage(
                                    pairId = pairId,
                                    senderName = displayName.ifBlank { "Me" },
                                    text = art,
                                    isSticker = true,
                                    stickerTitle = label,
                                    stickerImageBase64 = imgBase64
                                )
                            }
                        },
                        onReactDirectMessage = { msgId, emoji ->
                            scope.launch {
                                hubRepository.reactToDirectMessage(pairId, msgId, emoji)
                            }
                        },
                        vaultNotes = vaultNotes,
                        onAddVaultNote = { title, body, dateLabel ->
                            scope.launch {
                                hubRepository.addVaultNote(pairId, displayName.ifBlank { "Me" }, title, body, dateLabel)
                            }
                        },
                        vaultMedia = vaultMedia,
                        onAddVaultMedia = { mediaType, caption, base64Data, mimeType ->
                            scope.launch {
                                hubRepository.addVaultMedia(
                                    pairId = pairId,
                                    authorName = displayName.ifBlank { "Me" },
                                    mediaType = mediaType,
                                    caption = caption,
                                    base64Data = base64Data,
                                    mimeType = mimeType
                                )
                            }
                        },
                        watchHistory = watchHistory,
                        puzzleState = puzzleState,
                        onUpdatePuzzle = { nextPuzzle ->
                            scope.launch {
                                hubRepository.updatePuzzleState(pairId, nextPuzzle)
                            }
                        },
                        onLinkPartnerCode = { code ->
                            scope.launch {
                                homeError = null
                                hubRepository.linkWithPartnerCode(code, displayName)
                                    .onSuccess { coupleProfile = it }
                                    .onFailure { homeError = it.message ?: "Failed to link partner" }
                            }
                        },
                        isLoading = isLoading,
                        errorMessage = homeError,
                        onClearError = { homeError = null },
                        onCreateRoom = {
                            scope.launch {
                                isLoading = true
                                homeError = null
                                roomRepository.createRoom(displayName.ifBlank { "Host" })
                                    .onSuccess { room ->
                                        runCatching {
                                            ContextCompat.startForegroundService(
                                                this@MainActivity,
                                                Intent(this@MainActivity, HostStreamForegroundService::class.java)
                                            )
                                        }
                                        activeRoomId = room.roomId
                                    }
                                    .onFailure { homeError = it.message ?: "Failed to create room" }
                                isLoading = false
                            }
                        },
                        onJoinRoom = { codeInput ->
                            scope.launch {
                                isLoading = true
                                homeError = null
                                roomRepository.joinRoom(codeInput, displayName.ifBlank { "Guest" })
                                    .onSuccess { room -> activeRoomId = room.roomId }
                                    .onFailure { homeError = it.message ?: "Could not join room" }
                                isLoading = false
                            }
                        }
                    )
                } else {
                    val watchViewModel: WatchRoomViewModel = viewModel()
                    val uiState by watchViewModel.uiState.collectAsState()

                    LaunchedEffect(roomId) {
                        watchViewModel.initializeRoom(roomId, overlayPrefs)
                    }

                    val currentTitle = uiState.room?.videoTitle.orEmpty()
                    LaunchedEffect(currentTitle) {
                        if (currentTitle.isNotBlank() && pairId.isNotBlank()) {
                            hubRepository.recordWatchHistory(
                                pairId = pairId,
                                title = currentTitle,
                                sourceType = uiState.room?.sourceType.orEmpty(),
                                watchedWith = effectiveCoupleProfile.partnerName.ifBlank { uiState.room?.guestName ?: "Partner" }
                            )
                        }
                    }

                    val client = watchViewModel.webRtcClient
                    val videoTrack by (client?.activeVideoTrack?.collectAsState()
                        ?: remember { mutableStateOf(null) })
                    val connState by (client?.connectionState?.collectAsState()
                        ?: remember { mutableStateOf(ConnectionState.IDLE) })

                    val effectiveSender = displayName.ifBlank { if (uiState.isHost) "Host" else "Guest" }

                    WatchRoomScreen(
                        uiState = uiState,
                        displayName = effectiveSender,
                        chatTheme = chatTheme,
                        onChangeChatTheme = { newTheme ->
                            chatTheme = newTheme
                            prefs.edit().putString("chat_theme", newTheme.name).apply()
                        },
                        chatWallpaperUri = chatWallpaperUri,
                        onChangeChatWallpaper = { newWallUri ->
                            chatWallpaperUri = newWallUri
                            prefs.edit().putString("chat_wallpaper_uri", newWallUri).apply()
                        },
                        activeVideoTrack = videoTrack,
                        connectionState = connState,
                        eglBaseContext = client?.eglBase?.eglBaseContext,
                        isInPipMode = inPip,
                        onSelectLocalVideo = { uri -> watchViewModel.selectLocalVideo(uri) },
                        onSelectOnlineUrl = { url -> watchViewModel.selectOnlineVideoUrl(url) },
                        onStartReelsScreenShare = { data -> watchViewModel.startReelsScreenShare(data) },
                        onTogglePlayPause = { watchViewModel.togglePlayPause() },
                        onSeekTo = { pos -> watchViewModel.seekTo(pos) },
                        onStopPlayback = { watchViewModel.stopPlayback() },
                        onTransferLeadership = { toPartner -> watchViewModel.transferLeadership(toPartner) },
                        onSendHeartbeat = { watchViewModel.sendHeartbeat(effectiveSender) },
                        onSendFloatingEmoji = { emoji -> watchViewModel.sendFloatingEmoji(emoji, effectiveSender) },
                        onSendSticker = { emoji, label, imgB64 -> watchViewModel.sendSticker(emoji, label, effectiveSender, imgB64) },
                        onSetReplyingTo = { msg -> watchViewModel.setReplyingTo(msg) },
                        onReactToMessage = { msgId, emoji -> watchViewModel.reactToMessage(msgId, emoji) },
                        onSendMessage = { text -> watchViewModel.sendChatMessage(text, effectiveSender) },
                        onDismissWelcome = { watchViewModel.dismissWelcomeBanner() },
                        onLeaveRoom = {
                            runCatching {
                                stopService(Intent(this@MainActivity, HostStreamForegroundService::class.java))
                            }
                            watchViewModel.leaveRoom {
                                activeRoomId = null
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppLockGateScreen(
    expectedPin: String,
    onUnlocked: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyBackground)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(AccentPink.copy(alpha = 0.16f))
                .border(2.dp, AccentPink, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = AccentPink, modifier = Modifier.size(40.dp))
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text("you&me ❤️ Protected", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "Enter your 4-digit private app PIN to access your couple space",
            color = TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))
        OutlinedTextField(
            value = pinInput,
            onValueChange = {
                if (it.length <= 4) {
                    pinInput = it
                    errorText = null
                    if (it == expectedPin) onUnlocked()
                }
            },
            label = { Text("4-Digit PIN") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.width(220.dp)
        )
        if (errorText != null) {
            Text(errorText!!, color = StatusRed, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = {
                if (pinInput == expectedPin) onUnlocked()
                else errorText = "Incorrect PIN. Try again."
            },
            colors = ButtonDefaults.buttonColors(containerColor = AccentPink),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = NavyBackground, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Unlock App", color = NavyBackground, fontWeight = FontWeight.Bold)
        }
    }
}

private suspend fun encodeUriToAvatarBase64(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val raw = BitmapFactory.decodeStream(stream) ?: return@use null
            val maxDim = 320
            val scale = minOf(
                maxDim.toFloat() / raw.width.coerceAtLeast(1),
                maxDim.toFloat() / raw.height.coerceAtLeast(1),
                1f
            )
            val scaled = Bitmap.createScaledBitmap(
                raw,
                (raw.width * scale).toInt().coerceAtLeast(64),
                (raw.height * scale).toInt().coerceAtLeast(64),
                true
            )
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
    }.getOrNull()
}
