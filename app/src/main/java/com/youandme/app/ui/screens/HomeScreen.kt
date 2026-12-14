package com.youandme.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.youandme.app.model.*
import com.youandme.app.ui.components.ChatPanel
import com.youandme.app.ui.components.FloatingVibeOverlay
import com.youandme.app.ui.theme.*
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
    overlayPrefs: OverlayPreferences,
    onOverlayPrefsChange: (OverlayPreferences) -> Unit,
    directMessages: List<ChatMessage>,
    onSendDirectMessage: (String) -> Unit,
    onSendDirectSticker: (String, String) -> Unit,
    onReactDirectMessage: (String, String) -> Unit,
    vaultNotes: List<VaultNote>,
    onAddVaultNote: (title: String, body: String, dateLabel: String) -> Unit,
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

    // 0 = Vault (2608), 1 = Chat, 2 = Cinema (Center Hero), 3 = Puzzle, 4 = Profile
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
                                    "Est. 26 • 08 ✨"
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

                // Special Monthly 26th / 26-08 Anniversary Banner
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
                    icon = { Icon(Icons.Rounded.Lock, contentDescription = "2608 Vault") },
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
                0 -> Vault2608Tab(
                    vaultNotes = vaultNotes,
                    myName = displayName.ifBlank { "Me" },
                    onAddVaultNote = onAddVaultNote
                )

                1 -> {
                    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
                    ChatPanel(
                        messages = directMessages,
                        currentUid = coupleProfile.uid,
                        chatTheme = chatTheme,
                        onChangeChatTheme = onChangeChatTheme,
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
                    coupleProfile = coupleProfile,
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
                    partnerName = coupleProfile.partnerName,
                    onUpdatePuzzle = onUpdatePuzzle
                )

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

            // Golden Fireworks Overlay for 26/08 Easter Egg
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
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Vault2608Tab(
    vaultNotes: List<VaultNote>,
    myName: String,
    onAddVaultNote: (String, String, String) -> Unit
) {
    var isUnlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var showAddNoteDialog by remember { mutableStateOf(false) }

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
            Text("Secret Love Vault 🔒", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Enter our special 4-digit date code (2608) to unlock our private letters & memories",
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
                label = { Text("Enter Passcode (2608)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.width(220.dp)
            )
            if (pinError) {
                Text("Hint: Our special date 26/08 ❤️", color = StatusRed, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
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
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Our 26/08 Love Notes 💌", style = MaterialTheme.typography.headlineMedium, fontSize = 20.sp)
                    Text("Synced private memories between you & me", fontSize = 12.sp, color = SecondaryPink)
                }
                Button(
                    onClick = { showAddNoteDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPink),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = NavyBackground, modifier = Modifier.size(18.dp))
                    Text("Write", color = NavyBackground, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (vaultNotes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No secret notes yet! Tap 'Write' to leave a love letter for your partner ❤️",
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

        if (showAddNoteDialog) {
            var title by remember { mutableStateOf("") }
            var body by remember { mutableStateOf("") }
            var dateLabel by remember { mutableStateOf("26/08 ❤️") }
            AlertDialog(
                onDismissRequest = { showAddNoteDialog = false },
                containerColor = NavySurface,
                title = { Text("Write a Secret Love Note 💌") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                        OutlinedTextField(value = dateLabel, onValueChange = { dateLabel = it }, label = { Text("Date / Memory Tag") }, singleLine = true)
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
    coupleProfile: CoupleProfile,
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
        // Profile Card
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

        // Add / Link Partner Card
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