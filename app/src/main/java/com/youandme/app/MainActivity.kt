package com.youandme.app

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.youandme.app.data.CoupleHubRepository
import com.youandme.app.data.RoomRepository
import com.youandme.app.model.*
import com.youandme.app.streaming.HostStreamForegroundService
import com.youandme.app.ui.WatchRoomViewModel
import com.youandme.app.ui.screens.HomeScreen
import com.youandme.app.ui.screens.WatchRoomScreen
import com.youandme.app.ui.theme.YouAndMeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    private val pendingJoinCode = mutableStateOf<String?>(null)

    private fun readJoinCode(i: Intent?) {
        val d = i?.data ?: return
        val raw = d.getQueryParameter("code") ?: d.lastPathSegment ?: return
        val code = raw.filter { it.isLetterOrDigit() }.take(12)
        if (code.length >= 4) pendingJoinCode.value = code
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readJoinCode(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prefs = getSharedPreferences("youandme_prefs", Context.MODE_PRIVATE)
        readJoinCode(intent)

        val crashPrefs = getSharedPreferences("crash", MODE_PRIVATE)
        val lastCrash = crashPrefs.getString("last", "") ?: ""
        if (lastCrash.isNotBlank()) {
            setContent {
                CrashReportScreen(
                    report = lastCrash,
                    onCopy = {
                        val cm = getSystemService(android.content.ClipboardManager::class.java)
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("crash", lastCrash))
                    },
                    onContinue = { crashPrefs.edit().clear().commit(); recreate() }
                )
            }
            return
        }

        setContent {
            val uiPrefs = remember { getSharedPreferences("ui_prefs", MODE_PRIVATE) }
            var glassEnabled by remember { mutableStateOf(uiPrefs.getBoolean("glass_v2", false)) }
            var floatingChat by remember { mutableStateOf(uiPrefs.getBoolean("floating_chat", false)) }
            YouAndMeTheme(glass = glassEnabled) {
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

                var coupleProfile by remember { mutableStateOf(CoupleProfile()) }
                var activeRoomId by remember { mutableStateOf<String?>(null) }
                androidx.compose.runtime.LaunchedEffect(pendingJoinCode.value, coupleProfile.uid) {
                    val code = pendingJoinCode.value
                    if (code != null && coupleProfile.uid.isNotBlank()) {
                        pendingJoinCode.value = null
                        roomRepository.joinRoom(code, displayName.ifBlank { "Guest" })
                            .onSuccess { room -> activeRoomId = room.roomId }
                    }
                }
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
                    }
                }

                val partnerAvatar by remember(coupleProfile.partnerUid) {
                    if (coupleProfile.partnerUid.isNotBlank()) hubRepository.observeAvatar(coupleProfile.partnerUid)
                    else kotlinx.coroutines.flow.flowOf("")
                }.collectAsState(initial = "")
                val pairId = coupleProfile.couplePairId.ifBlank { "solo_${coupleProfile.uid}" }
                val directMessagesState = if (coupleProfile.uid.isNotBlank()) {
                    hubRepository.observeDirectMessages(pairId).collectAsState(initial = emptyList())
                } else {
                    remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
                }
                val directMessages by directMessagesState

                val vaultNotesState = if (coupleProfile.uid.isNotBlank()) {
                    hubRepository.observeVaultNotes(pairId).collectAsState(initial = emptyList())
                } else {
                    remember { mutableStateOf<List<VaultNote>>(emptyList()) }
                }
                val vaultNotes by vaultNotesState

                val vaultMediaState = if (coupleProfile.uid.isNotBlank()) {
                    hubRepository.observeVaultMedia(pairId).collectAsState(initial = emptyList())
                } else {
                    remember { mutableStateOf<List<VaultMediaItem>>(emptyList()) }
                }
                val vaultMedia by vaultMediaState

                val watchHistoryState = if (coupleProfile.uid.isNotBlank()) {
                    hubRepository.observeWatchHistory(pairId).collectAsState(initial = emptyList())
                } else {
                    remember { mutableStateOf<List<WatchHistoryItem>>(emptyList()) }
                }
                val watchHistory by watchHistoryState

                val puzzleStateFlow = if (coupleProfile.uid.isNotBlank()) {
                    hubRepository.observePuzzleState(pairId).collectAsState(initial = PuzzleSessionState())
                } else {
                    remember { mutableStateOf(PuzzleSessionState()) }
                }
                val puzzleState by puzzleStateFlow

                val roomId = activeRoomId
                if (roomId == null) {
                    HomeScreen(
                        coupleProfile = coupleProfile,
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
                            if (newUri != null && coupleProfile.uid.isNotBlank()) {
                                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching {
                                        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                                        val bmp = contentResolver.openInputStream(android.net.Uri.parse(newUri))!!.use {
                                            android.graphics.BitmapFactory.decodeStream(it, null, opts)!!
                                        }
                                        val side = minOf(bmp.width, bmp.height)
                                        val square = android.graphics.Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
                                        val small = android.graphics.Bitmap.createScaledBitmap(square, 160, 160, true)
                                        val out = java.io.ByteArrayOutputStream()
                                        small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, out)
                                        hubRepository.setMyAvatar(
                                            coupleProfile.uid,
                                            android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
                                        )
                                    }
                                }
                            }
                        },
                        partnerAvatarBase64 = partnerAvatar,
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
                        glassEnabled = glassEnabled,
                        onGlassChange = { glassEnabled = it; uiPrefs.edit().putBoolean("glass_v2", it).apply() },
                        floatingChatEnabled = floatingChat,
                        onFloatingChatChange = { on ->
                            val svc = android.content.Intent(this@MainActivity, com.youandme.app.floating.FloatingChatService::class.java)
                            if (on && !android.provider.Settings.canDrawOverlays(this@MainActivity)) {
                                runCatching {
                                    startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")))
                                }.onFailure {
                                    runCatching {
                                        startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
                                    }
                                }
                                android.widget.Toast.makeText(this@MainActivity, "Allow 'Display over other apps', phir switch dobara ON karo", android.widget.Toast.LENGTH_LONG).show()
                            } else {
                                floatingChat = on
                                uiPrefs.edit().putBoolean("floating_chat", on).putString("pairId", pairId).putString("name", displayName.ifBlank { "Me" }).apply()
                                if (on) ContextCompat.startForegroundService(this@MainActivity, svc) else stopService(svc)
                            }
                        },
                        onMovePuzzlePieces = { positions, by ->
                            scope.launch { runCatching { hubRepository.movePuzzlePieces(pairId, positions, by) } }
                        },
                        onLinkPartnerCode = { code ->
                            scope.launch {
                                homeError = null
                                hubRepository.linkWithPartnerCode(code, displayName)
                                    .onSuccess { coupleProfile = it }
                                    .onFailure { homeError = it.message }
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
                        if (currentTitle.isNotBlank() && coupleProfile.uid.isNotBlank()) {
                            hubRepository.recordWatchHistory(
                                pairId = pairId,
                                title = currentTitle,
                                sourceType = uiState.room?.sourceType.orEmpty(),
                                watchedWith = coupleProfile.partnerName.ifBlank { uiState.room?.guestName ?: "Partner" }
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
                        onStartReelsScreenShare = { data ->
                            scope.launch {
                                runCatching {
                                    ContextCompat.startForegroundService(
                                        this@MainActivity,
                                        Intent(this@MainActivity, HostStreamForegroundService::class.java)
                                            .putExtra("projection", true)
                                    )
                                }
                                delay(500)
                                watchViewModel.startReelsScreenShare(data)
                            }
                        },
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
                            stopService(Intent(this@MainActivity, HostStreamForegroundService::class.java))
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
