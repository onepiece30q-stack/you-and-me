package com.youandme.app.ui.screens

import androidx.compose.foundation.border
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.youandme.app.model.*
import com.youandme.app.ui.components.ChatPanel
import com.youandme.app.ui.components.FloatingVibeOverlay
import com.youandme.app.ui.theme.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    coupleProfile: CoupleProfile,
    displayName: String,
    onDisplayNameChange: (String) -> Unit,
    profileBio: String,
    onProfileBioChange: (String) -> Unit,
    profilePhotoUri: String?,
    onProfilePhotoChange: (String?) -> Unit,
    chatTheme: ChatThemeStyle,
    onChangeChatTheme: (ChatThemeStyle) -> Unit,
    chatWallpaperUri: String?,
    onChangeChatWallpaper: (String?) -> Unit,
    overlayPrefs: OverlayPreferences,
    onOverlayPrefsChange: (OverlayPreferences) -> Unit,
    directMessages: List<ChatMessage>,
    onSendDirectMessage: (String) -> Unit,
    onSendDirectSticker: (String, String, String) -> Unit,
    onReactDirectMessage: (String, String) -> Unit,
    vaultNotes: List<VaultNote>,
    onAddVaultNote: (title: String, body: String, dateLabel: String) -> Unit,
    vaultMedia: List<VaultMediaItem>,
    onAddVaultMedia: (mediaType: String, caption: String, base64Data: String, mimeType: String) -> Unit,
    watchHistory: List<WatchHistoryItem>,
    puzzleState: PuzzleSessionState,
    onUpdatePuzzle: (PuzzleSessionState) -> Unit,
    partnerAvatarBase64: String = "",
    glassEnabled: Boolean = false,
    onGlassChange: (Boolean) -> Unit = {},
    floatingChatEnabled: Boolean = false,
    onFloatingChatChange: (Boolean) -> Unit = {},
    onMovePuzzlePieces: (Map<String, String>, String) -> Unit = { _, _ -> },
    onLinkPartnerCode: (String) -> Unit,
    isLoading: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onCreateRoom: () -> Unit,
    onJoinRoom: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val specialDate = remember { getSpecialDateStatus() }

    var selectedTab by remember { mutableIntStateOf(2) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var roomCodeInput by remember { mutableStateOf("") }
    var fireworksTrigger by remember { mutableLongStateOf(0L) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onProfilePhotoChange(uri.toString())
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        if (specialDate.is26thOfMonth) listOf(AnniversaryGold, AnniversaryRose)
                                        else listOf(AccentPink, Color(0xFF9333EA))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "you&me ❤️",
                                style = MaterialTheme.typography.headlineMedium,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (coupleProfile.partnerName.isNotBlank()) {
                                    "Linked with ${coupleProfile.partnerName} 💕"
                                } else {
                                    "Our Private World ✨"
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    IconButton(
                        onClick = { showSettingsSheet = true },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = TextPrimary)
                    }
                }

                if (specialDate.is26thOfMonth) {
                    Surface(
                        color = AnniversaryGold.copy(alpha = 0.18f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, AnniversaryGold, RoundedCornerShape(14.dp))
                            .clickable { fireworksTrigger = System.currentTimeMillis() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🥂✨", fontSize = 22.sp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(specialDate.bannerTitle, fontWeight = FontWeight.Bold, color = AnniversaryGold, fontSize = 13.sp)
                                Text(specialDate.bannerSubtitle, color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = if (glassEnabled) androidx.compose.ui.graphics.Color(0x40FFFFFF) else MaterialTheme.colorScheme.surface,
                tonalElevation = if (glassEnabled) 0.dp else 8.dp,
                modifier = if (glassEnabled) Modifier
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(30.dp))
                    .border(1.dp, androidx.compose.ui.graphics.Color(0x55FFFFFF), androidx.compose.foundation.shape.RoundedCornerShape(30.dp))
                else Modifier
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.Lock, contentDescription = "Secret Vault") },
                    label = { Text("Vault", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "Chat") },
                    label = { Text("Chat", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(AccentPink, Color(0xFF9333EA)))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Movie, contentDescription = "Watch Together", tint = Color.White)
                        }
                    },
                    label = { Text("Cinema", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Rounded.Extension, contentDescription = "Tanggle Puzzle") },
                    label = { Text("Puzzle", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.Rounded.Person, contentDescription = "Profile") },
                    label = { Text("Profile", fontSize = 11.sp) }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (selectedTab) {
                0 -> SecretCoupleVaultTab(
                    vaultNotes = vaultNotes,
                    vaultMedia = vaultMedia,
                    onAddVaultNote = onAddVaultNote,
                    onAddVaultMedia = onAddVaultMedia
                )

                1 -> {
                    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
                    ChatPanel(
                        messages = directMessages,
                        currentUid = coupleProfile.uid,
                        partnerAvatarBase64 = partnerAvatarBase64,
                        chatTheme = chatTheme,
                        onChangeChatTheme = onChangeChatTheme,
                        chatWallpaperUri = chatWallpaperUri,
                        onChangeChatWallpaper = onChangeChatWallpaper,
                        replyingTo = replyingTo,
                        onSetReplyingTo = { replyingTo = it },
                        onReactToMessage = onReactDirectMessage,
                        onSendMessage = { text ->
                            onSendDirectMessage(text)
                            replyingTo = null
                        },
                        onSendSticker = onSendDirectSticker,
                        onTrigger2608Fireworks = { fireworksTrigger = System.currentTimeMillis() },
                        titleOverride = if (coupleProfile.partnerName.isNotBlank()) {
                            "Chat with ${coupleProfile.partnerName} ❤️"
                        } else {
                            "Couple Private Chat 💬"
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                2 -> CinemaAndHistoryTab(
                    watchHistory = watchHistory,
                    isLoading = isLoading,
                    errorMessage = errorMessage,
                    onClearError = onClearError,
                    onCreateRoom = onCreateRoom,
                    onOpenJoinDialog = {
                        onClearError()
                        showJoinDialog = true
                    }
                )

                3 -> {
                    val me = displayName.ifBlank { "Me" }
                    if (puzzleState.status == "ACTIVE") {
                        Box(modifier = Modifier.fillMaxSize()) {
                            TangglePuzzleScreen(
                                puzzleState = puzzleState,
                                myName = me,
                                partnerName = coupleProfile.partnerName,
                                onUpdatePuzzle = onUpdatePuzzle,
                                onMovePieces = onMovePuzzlePieces,
                                directMessages = directMessages,
                                onSendDirectMessage = onSendDirectMessage
                            )
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    onUpdatePuzzle(
                                        puzzleState.copy(
                                            status = "IDLE", invitedBy = "", piecePositions = emptyMap(),
                                            joined = emptyList(), draggingBy = emptyMap()
                                        )
                                    )
                                },
                                modifier = Modifier.align(Alignment.TopEnd)
                            ) { Text("Leave ✕", fontSize = 12.sp) }
                        }
                    } else {
                        PuzzleLobby(
                            status = puzzleState.status,
                            invitedBy = puzzleState.invitedBy,
                            me = me,
                            partnerName = coupleProfile.partnerName,
                            onInvite = { onUpdatePuzzle(puzzleState.copy(status = "INVITED", invitedBy = me)) },
                            onAccept = { onUpdatePuzzle(puzzleState.copy(status = "ACTIVE")) },
                            onCancel = { onUpdatePuzzle(puzzleState.copy(status = "IDLE", invitedBy = "")) }
                        )
                    }
                }

                4 -> ProfileAndPartnerTab(
                    coupleProfile = coupleProfile,
                    displayName = displayName,
                    onDisplayNameChange = onDisplayNameChange,
                    profileBio = profileBio,
                    onProfileBioChange = onProfileBioChange,
                    profilePhotoUri = profilePhotoUri,
                    onPickPhoto = { photoPickerLauncher.launch(arrayOf("image/*")) },
                    onCopyMyCode = {
                        clipboard.setText(AnnotatedString(coupleProfile.linkCode))
                    },
                    onLinkPartnerCode = onLinkPartnerCode,
                    errorMessage = errorMessage
                )
            }

            FloatingVibeOverlay(
                emojiBursts = emptyList(),
                heartbeatPulseTrigger = fireworksTrigger,
                laughPulseTrigger = fireworksTrigger
            )
        }
    }

    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            containerColor = NavySurface,
            title = { Text("Join Private Room", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column {
                    Text(
                        "Enter the 6-character room code or paste the invite link shared by your partner.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedTextField(
                        value = roomCodeInput,
                        onValueChange = { roomCodeInput = it },
                        placeholder = { Text("e.g. K9P4LM") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showJoinDialog = false
                        onJoinRoom(roomCodeInput)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPink)
                ) {
                    Text("Join Room", color = NavyBackground, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            containerColor = NavySurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text("Floating Overlay Settings", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating Chat Messages", style = MaterialTheme.typography.bodyLarge)
                        Text("Show incoming messages during Fullscreen & Reels Share", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = overlayPrefs.enabled,
                        onCheckedChange = { onOverlayPrefsChange(overlayPrefs.copy(enabled = it)) },
                        colors = SwitchDefaults.colors(checkedTrackColor = AccentPink)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Liquid Glass Look", style = MaterialTheme.typography.bodyLarge)
                        Text("Glass jaisa transparent design poori app me", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = glassEnabled,
                        onCheckedChange = onGlassChange,
                        colors = SwitchDefaults.colors(checkedTrackColor = AccentPink)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating Chat Bubble", style = MaterialTheme.typography.bodyLarge)
                        Text("Baaki apps ke upar chat bubble (Display over other apps permission)", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = floatingChatEnabled,
                        onCheckedChange = onFloatingChatChange,
                        colors = SwitchDefaults.colors(checkedTrackColor = AccentPink)
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SecretCoupleVaultTab(
    vaultNotes: List<VaultNote>,
    vaultMedia: List<VaultMediaItem>,
    onAddVaultNote: (String, String, String) -> Unit,
    onAddVaultMedia: (String, String, String, String) -> Unit
) {
    val context = LocalContext.current
    var isUnlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var vaultSubTab by remember { mutableIntStateOf(0) } // 0 = Photos & Videos, 1 = Love Notes
    var showAddNoteDialog by remember { mutableStateOf(false) }
    var selectedMediaPreview by remember { mutableStateOf<VaultMediaItem?>(null) }
    var vaultUploadMessage by remember { mutableStateOf<String?>(null) }

    val vaultPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val raw = BitmapFactory.decodeStream(stream)
                    if (raw != null) {
                        val maxDim = 900
                        val scale = minOf(
                            maxDim.toFloat() / raw.width.coerceAtLeast(1),
                            maxDim.toFloat() / raw.height.coerceAtLeast(1),
                            1f
                        )
                        val scaled = Bitmap.createScaledBitmap(
                            raw,
                            (raw.width * scale).toInt().coerceAtLeast(100),
                            (raw.height * scale).toInt().coerceAtLeast(100),
                            true
                        )
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
                        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        onAddVaultMedia("PHOTO", "Private Memory ❤️", b64, "image/jpeg")
                        vaultUploadMessage = "Photo saved & synced with your partner ❤️"
                    }
                }
            }
        }
    }

    val vaultVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    if (bytes.size > 6 * 1024 * 1024) {
                        vaultUploadMessage = "Please select a short video clip under 6 MB for instant partner sync!"
                    } else {
                        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        onAddVaultMedia("VIDEO", "Secret Video Clip 🎥", b64, "video/mp4")
                        vaultUploadMessage = "Private video synced with your partner ❤️"
                    }
                }
            }
        }
    }

    if (!isUnlocked) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(AccentPink.copy(alpha = 0.16f))
                    .border(2.dp, AccentPink, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = AccentPink, modifier = Modifier.size(36.dp))
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text("Private Couple Vault 🔒", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Enter your secret 4-digit passcode to unlock private photos, videos & letters",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            OutlinedTextField(
                value = pinInput,
                onValueChange = {
                    if (it.length <= 4) {
                        pinInput = it
                        pinError = false
                        if (it == "2608") isUnlocked = true
                    }
                },
                label = { Text("Secret Passcode") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.width(220.dp)
            )
            if (pinError) {
                Text("Incorrect passcode. Try again.", color = StatusRed, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = {
                    if (pinInput == "2608") isUnlocked = true else pinError = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = AccentPink),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Unlock Vault ❤️", color = NavyBackground, fontWeight = FontWeight.Bold)
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Our Private Vault 💕", style = MaterialTheme.typography.headlineMedium, fontSize = 20.sp)
                    Text("Shared & visible on both partner phones", fontSize = 12.sp, color = SecondaryPink)
                }
                IconButton(
                    onClick = {
                        isUnlocked = false
                        pinInput = ""
                    },
                    modifier = Modifier.background(NavySurface, CircleShape)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Lock Vault", tint = AccentPink)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Sub-tabs: Photos & Videos vs Love Notes
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = vaultSubTab == 0,
                    onClick = { vaultSubTab = 0 },
                    label = { Text("📸 Photos & Videos (${vaultMedia.size})") }
                )
                FilterChip(
                    selected = vaultSubTab == 1,
                    onClick = { vaultSubTab = 1 },
                    label = { Text("💌 Love Notes (${vaultNotes.size})") }
                )
            }

            if (vaultUploadMessage != null) {
                Text(
                    text = vaultUploadMessage!!,
                    color = StatusGreen,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (vaultSubTab == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { vaultPhotoPicker.launch("image/*") },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPink),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = NavyBackground, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Photo", color = NavyBackground, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { vaultVideoPicker.launch("video/*") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.VideoCall, contentDescription = null, tint = SecondaryPink, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Video", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (vaultMedia.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No private photos or videos yet!\nAnything you add here will automatically sync so your partner can also view & play it ❤️",
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(vaultMedia, key = { it.id }) { media ->
                            val thumbBitmap = remember(media.id, media.base64Data) {
                                runCatching {
                                    val bytes = Base64.decode(media.base64Data, Base64.DEFAULT)
                                    if (media.mediaType == "PHOTO") {
                                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                    } else {
                                        val tmp = File(context.cacheDir, "vault_thumb_${media.id}.mp4")
                                        if (!tmp.exists()) tmp.writeBytes(bytes)
                                        val retriever = MediaMetadataRetriever()
                                        retriever.setDataSource(tmp.absolutePath)
                                        val frame = retriever.getFrameAtTime(0)
                                        retriever.release()
                                        frame?.asImageBitmap()
                                    }
                                }.getOrNull()
                            }

                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(NavySurface)
                                    .border(1.dp, AccentPink.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .clickable { selectedMediaPreview = media }
                            ) {
                                if (thumbBitmap != null) {
                                    Image(
                                        bitmap = thumbBitmap,
                                        contentDescription = media.caption,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                if (media.mediaType == "VIDEO") {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.65f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play Video", tint = AccentPink, modifier = Modifier.size(28.dp))
                                    }
                                }
                                Surface(
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                ) {
                                    Text(
                                        text = "By ${media.authorName}",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Button(
                    onClick = { showAddNoteDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPink),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = NavyBackground, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Write Secret Love Note", color = NavyBackground, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (vaultNotes.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No secret notes yet! Write a love letter for your partner ❤️",
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(vaultNotes, key = { it.id }) { note ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = NavySurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, AccentPink.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(note.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AccentPink)
                                        Text(note.dateLabel, fontSize = 11.sp, color = SecondaryPink)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(note.body, fontSize = 14.sp, color = Color.White, lineHeight = 20.sp)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("— Written by ${note.authorName}", fontSize = 11.sp, color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Fullscreen Viewer for Vault Photo or Video
        val previewItem = selectedMediaPreview
        if (previewItem != null) {
            AlertDialog(
                onDismissRequest = { selectedMediaPreview = null },
                containerColor = NavySurface,
                title = { Text("Saved by ${previewItem.authorName} ❤️") },
                text = {
                    if (previewItem.mediaType == "PHOTO") {
                        val fullBitmap = remember(previewItem.id) {
                            runCatching {
                                val bytes = Base64.decode(previewItem.base64Data, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                            }.getOrNull()
                        }
                        if (fullBitmap != null) {
                            Image(
                                bitmap = fullBitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 380.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                    } else {
                        val videoFile = remember(previewItem.id) {
                            File(context.cacheDir, "vault_play_${previewItem.id}.mp4").apply {
                                if (!exists()) writeBytes(Base64.decode(previewItem.base64Data, Base64.DEFAULT))
                            }
                        }
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoPath(videoFile.absolutePath)
                                    val controller = MediaController(ctx)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    start()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { selectedMediaPreview = null }) {
                        Text("Close", color = AccentPink, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        if (showAddNoteDialog) {
            var title by remember { mutableStateOf("") }
            var body by remember { mutableStateOf("") }
            var dateLabel by remember { mutableStateOf("Forever ❤️") }
            AlertDialog(
                onDismissRequest = { showAddNoteDialog = false },
                containerColor = NavySurface,
                title = { Text("Write a Secret Love Note 💌") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                        OutlinedTextField(value = dateLabel, onValueChange = { dateLabel = it }, label = { Text("Memory Tag") }, singleLine = true)
                        OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Your message...") }, minLines = 3)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (title.isNotBlank() && body.isNotBlank()) {
                                onAddVaultNote(title, body, dateLabel)
                                showAddNoteDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPink)
                    ) {
                        Text("Save to Vault", color = NavyBackground, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAddNoteDialog = false }) { Text("Cancel", color = TextSecondary) }
                }
            )
        }
    }
}

@Composable
private fun CinemaAndHistoryTab(
    watchHistory: List<WatchHistoryItem>,
    isLoading: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onCreateRoom: () -> Unit,
    onOpenJoinDialog: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "Movies & Reels Together 🎬📱",
                        style = MaterialTheme.typography.headlineMedium,
                        fontSize = 22.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Stream phone movies with crisp synced audio, or share Instagram Reels & Shorts live with floating chat!",
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = onCreateRoom,
                        enabled = !isLoading,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPink),
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = NavyBackground, modifier = Modifier.size(22.dp))
                        } else {
                            Icon(Icons.Rounded.AddCircle, contentDescription = null, tint = NavyBackground)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Create Watch / Reels Room", color = NavyBackground, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = onOpenJoinDialog,
                        enabled = !isLoading,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Icon(Icons.Rounded.Login, contentDescription = null, tint = SecondaryPink)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Join Partner's Room", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (errorMessage != null) {
            item {
                Surface(
                    color = StatusRed.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().clickable { onClearError() }
                ) {
                    Text(text = errorMessage, color = Color.White, modifier = Modifier.padding(12.dp), fontSize = 13.sp)
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = AccentPink, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Our Watch History 📜", style = MaterialTheme.typography.titleMedium)
            }
        }

        if (watchHistory.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Movies & Reels you watch together will appear here automatically!",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(watchHistory, key = { it.id }) { item ->
                val dateStr = remember(item.timestamp) {
                    SimpleDateFormat("dd MMM yyyy • hh:mm a", Locale.getDefault()).format(Date(item.timestamp))
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(AccentPink.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (item.sourceType == VideoSourceType.REELS_SCREEN_SHARE.name) Icons.Rounded.ScreenShare else Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = AccentPink
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                            Text("Watched with ${item.watchedWith} • $dateStr", fontSize = 11.sp, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileAndPartnerTab(
    coupleProfile: CoupleProfile,
    displayName: String,
    onDisplayNameChange: (String) -> Unit,
    profileBio: String,
    onProfileBioChange: (String) -> Unit,
    profilePhotoUri: String?,
    onPickPhoto: () -> Unit,
    onCopyMyCode: () -> Unit,
    onLinkPartnerCode: (String) -> Unit,
    errorMessage: String?
) {
    var partnerCodeInput by remember { mutableStateOf("") }
    var codeCopiedBanner by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(NavySurfaceElevated)
                            .border(2.dp, AccentPink, CircleShape)
                            .clickable { onPickPhoto() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (!profilePhotoUri.isNullOrBlank()) {
                            AsyncImage(
                                model = Uri.parse(profilePhotoUri),
                                contentDescription = "Profile Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.AddAPhoto, contentDescription = null, tint = AccentPink)
                                Text("Photo", fontSize = 10.sp, color = SecondaryPink)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = onDisplayNameChange,
                        label = { Text("Your Nickname") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = profileBio,
                        onValueChange = onProfileBioChange,
                        label = { Text("Mood / Couple Bio") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, AccentPink.copy(alpha = 0.4f), RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Add / Link Partner ❤️", style = MaterialTheme.typography.titleMedium, fontSize = 18.sp)
                    Spacer(modifier = Modifier.height(6.dp))

                    if (coupleProfile.partnerName.isNotBlank()) {
                        Surface(
                            color = StatusGreen.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = StatusGreen)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Connected with ${coupleProfile.partnerName} 💕",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    Text("Your Personal Couple Code:", fontSize = 12.sp, color = TextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NavySurfaceElevated)
                            .clickable {
                                onCopyMyCode()
                                codeCopiedBanner = true
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = coupleProfile.linkCode.ifBlank { "Loading..." },
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 3.sp,
                            color = AccentPink
                        )
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Code", tint = SecondaryPink)
                    }
                    if (codeCopiedBanner) {
                        Text("Code copied! Share it with your partner ❤️", fontSize = 11.sp, color = StatusGreen, modifier = Modifier.padding(top = 4.dp))
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Or enter your partner's 6-digit code:", fontSize = 12.sp, color = TextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = partnerCodeInput,
                            onValueChange = { partnerCodeInput = it.uppercase() },
                            placeholder = { Text("Partner Code") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onLinkPartnerCode(partnerCodeInput) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPink),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(54.dp)
                        ) {
                            Text("Link ❤️", color = NavyBackground, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (errorMessage != null) {
                        Text(errorMessage, color = StatusRed, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PuzzleLobby(
    status: String,
    invitedBy: String,
    me: String,
    partnerName: String,
    onInvite: () -> Unit,
    onAccept: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("🧩 Couple Puzzle", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(12.dp))
        when {
            partnerName.isBlank() -> Text("Pehle Profile me partner ko link karo.")
            status == "INVITED" && invitedBy == me -> {
                Text("⏳ $partnerName ke accept karne ka wait...")
                Spacer(modifier = Modifier.height(16.dp))
                androidx.compose.material3.OutlinedButton(onClick = onCancel) { Text("Invite cancel karo") }
            }
            status == "INVITED" -> {
                Text("💌 $invitedBy ne tumhe puzzle khelne bulaya hai!")
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    androidx.compose.material3.Button(onClick = onAccept) { Text("Accept ✅") }
                    androidx.compose.material3.OutlinedButton(onClick = onCancel) { Text("Decline") }
                }
            }
            else -> {
                Text("Game tabhi shuru hoga jab $partnerName invite accept karegi/karega.")
                Spacer(modifier = Modifier.height(16.dp))
                androidx.compose.material3.Button(onClick = onInvite) { Text("Invite $partnerName 🎮") }
            }
        }
    }
}
