package com.youandme.app.ui.screens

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
import androidx.compose.ui.graphics.ImageBitmap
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
    partnerLiveProfile: CoupleProfile? = null,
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
    appLockEnabled: Boolean = false,
    onAppLockChange: (Boolean, String) -> Unit = { _, _ -> },
    screenshotShieldEnabled: Boolean = true,
    onScreenshotShieldChange: (Boolean) -> Unit = {},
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

    val partnerAvatarBitmap = remember(coupleProfile.partnerPhotoBase64, partnerLiveProfile?.photoBase64) {
        val rawB64 = partnerLiveProfile?.photoBase64?.ifBlank { null }
            ?: coupleProfile.partnerPhotoBase64.ifBlank { null }
        decodeBase64Image(rawB64)
    }

    val myAvatarBitmap = remember(coupleProfile.photoBase64) {
        decodeBase64Image(coupleProfile.photoBase64.ifBlank { null })
    }

    val isPartnerOnline = partnerLiveProfile?.online ?: false
    val resolvedPartnerName = partnerLiveProfile?.name?.ifBlank { null }
        ?: coupleProfile.partnerName.ifBlank { "" }
    val resolvedPartnerBio = partnerLiveProfile?.bio?.ifBlank { null }
        ?: coupleProfile.partnerBio.ifBlank { "" }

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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (resolvedPartnerName.isNotBlank()) selectedTab = 1 else selectedTab = 4
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        if (specialDate.is26thOfMonth) listOf(AnniversaryGold, AnniversaryRose)
                                        else listOf(AccentPink, Color(0xFF9333EA))
                                    )
                                )
                                .border(
                                    width = 2.dp,
                                    color = if (isPartnerOnline) StatusGreen else AccentPink,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (partnerAvatarBitmap != null) {
                                Image(
                                    bitmap = partnerAvatarBitmap,
                                    contentDescription = "Partner Avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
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
                                text = if (resolvedPartnerName.isNotBlank()) {
                                    val statusDot = if (isPartnerOnline) "🟢 Online" else "💕 Linked"
                                    "$resolvedPartnerName • $statusDot"
                                } else {
                                    "Tap Profile to Link Partner ✨"
                                },
                                fontSize = 11.sp,
                                color = if (isPartnerOnline) StatusGreen else MaterialTheme.colorScheme.primary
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
                        Icon(Icons.Rounded.Shield, contentDescription = "Privacy & Settings", tint = AccentPink)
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
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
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
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (resolvedPartnerName.isNotBlank()) {
                            Surface(
                                color = NavySurfaceElevated,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(AccentPink.copy(alpha = 0.2f))
                                            .border(
                                                1.5.dp,
                                                if (isPartnerOnline) StatusGreen else AccentPink,
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (partnerAvatarBitmap != null) {
                                            Image(
                                                bitmap = partnerAvatarBitmap,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text(
                                                text = resolvedPartnerName.take(1).uppercase(),
                                                color = AccentPink,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "$resolvedPartnerName ❤️",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = if (isPartnerOnline) "Online now • End-to-End Couple Space 🔒"
                                            else resolvedPartnerBio.ifBlank { "Private couple chat 🔒" },
                                            color = if (isPartnerOnline) StatusGreen else TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }

                        ChatPanel(
                            messages = directMessages,
                            currentUid = coupleProfile.uid,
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
                            titleOverride = if (resolvedPartnerName.isNotBlank()) {
                                "Chat with $resolvedPartnerName ❤️"
                            } else {
                                "Couple Private Chat 💬"
                            },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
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

                3 -> TangglePuzzleScreen(
                    puzzleState = puzzleState,
                    myName = displayName.ifBlank { "Me" },
                    partnerName = resolvedPartnerName,
                    onUpdatePuzzle = onUpdatePuzzle
                )

                4 -> ProfileAndPartnerTab(
                    coupleProfile = coupleProfile,
                    resolvedPartnerName = resolvedPartnerName,
                    resolvedPartnerBio = resolvedPartnerBio,
                    partnerAvatarBitmap = partnerAvatarBitmap,
                    myAvatarBitmap = myAvatarBitmap,
                    isPartnerOnline = isPartnerOnline,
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
                    onOpenPartnerChat = { selectedTab = 1 },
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
        var newPinInput by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            containerColor = NavySurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Privacy & Security Shield 🔒", style = MaterialTheme.typography.titleMedium, color = AccentPink)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Block Screenshots & Screen Recording", style = MaterialTheme.typography.bodyLarge)
                        Text("Keeps your private chat, photos & vault invisible in Recents/Screenshots", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = screenshotShieldEnabled,
                        onCheckedChange = { onScreenshotShieldChange(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = AccentPink)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("App Startup PIN Lock", style = MaterialTheme.typography.bodyLarge)
                        Text("Require 4-digit PIN every time you open you&me (Default: 2608)", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = appLockEnabled,
                        onCheckedChange = { onAppLockChange(it, newPinInput) },
                        colors = SwitchDefaults.colors(checkedTrackColor = AccentPink)
                    )
                }

                if (appLockEnabled) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newPinInput,
                            onValueChange = { if (it.length <= 4) newPinInput = it },
                            label = { Text("Change 4-Digit PIN") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (newPinInput.length == 4) {
                                    onAppLockChange(true, newPinInput)
                                    newPinInput = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPink)
                        ) {
                            Text("Save PIN", color = NavyBackground, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                HorizontalDivider(color = NavySurfaceElevated)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating Chat Overlay", style = MaterialTheme.typography.bodyLarge)
                        Text("Show incoming messages during Fullscreen & Reels Share", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = overlayPrefs.enabled,
                        onCheckedChange = { onOverlayPrefsChange(overlayPrefs.copy(enabled = it)) },
                        colors = SwitchDefaults.colors(checkedTrackColor = AccentPink)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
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
    var vaultSubTab by remember { mutableIntStateOf(0) }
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

        val previewItem = selectedMediaPreview
        if (previewItem != null) {
            AlertDialog(
                onDismissRequest = { selectedMediaPreview = null },
                containerColor = NavySurface,
                title = { Text("Saved by ${previewItem.authorName} ❤️") },
                text = {
                    if (previewItem.mediaType == "PHOTO") {
                        val fullBitmap = remember(previewItem.id) {
                            decodeBase64Image(previewItem.base64Data)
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
    resolvedPartnerName: String,
    resolvedPartnerBio: String,
    partnerAvatarBitmap: ImageBitmap?,
    myAvatarBitmap: ImageBitmap?,
    isPartnerOnline: Boolean,
    displayName: String,
    onDisplayNameChange: (String) -> Unit,
    profileBio: String,
    onProfileBioChange: (String) -> Unit,
    profilePhotoUri: String?,
    onPickPhoto: () -> Unit,
    onCopyMyCode: () -> Unit,
    onLinkPartnerCode: (String) -> Unit,
    onOpenPartnerChat: () -> Unit,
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
        if (resolvedPartnerName.isNotBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, AccentPink, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Your Linked Partner 💕", fontSize = 13.sp, color = SecondaryPink, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(CircleShape)
                                .background(NavySurfaceElevated)
                                .border(3.dp, if (isPartnerOnline) StatusGreen else AccentPink, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (partnerAvatarBitmap != null) {
                                Image(
                                    bitmap = partnerAvatarBitmap,
                                    contentDescription = "Partner Profile Photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = resolvedPartnerName.take(1).uppercase(),
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AccentPink
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = resolvedPartnerName,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = if (isPartnerOnline) "🟢 Online Now" else "Offline",
                            fontSize = 12.sp,
                            color = if (isPartnerOnline) StatusGreen else TextSecondary
                        )
                        if (resolvedPartnerBio.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "\"$resolvedPartnerBio\"",
                                fontSize = 13.sp,
                                color = SecondaryPink,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onOpenPartnerChat,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPink),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, tint = NavyBackground, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Message $resolvedPartnerName ❤️", color = NavyBackground, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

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
                    Text("My Profile", fontSize = 14.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .size(88.dp)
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
                        } else if (myAvatarBitmap != null) {
                            Image(
                                bitmap = myAvatarBitmap,
                                contentDescription = "My Profile Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.AddAPhoto, contentDescription = null, tint = AccentPink)
                                Text("Add DP", fontSize = 10.sp, color = SecondaryPink)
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
                    Text("Partner Pairing Code ❤️", style = MaterialTheme.typography.titleMedium, fontSize = 18.sp)
                    Spacer(modifier = Modifier.height(6.dp))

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
                            text = coupleProfile.linkCode.ifBlank { "Generating..." },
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

private fun decodeBase64Image(base64Str: String?): ImageBitmap? {
    if (base64Str.isNullOrBlank()) return null
    return runCatching {
        val bytes = Base64.decode(base64Str, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}
