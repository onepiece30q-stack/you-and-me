package com.youandme.app.ui.components

import android.content.ClipDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.youandme.app.model.ChatMessage
import com.youandme.app.model.ChatThemeStyle
import com.youandme.app.ui.theme.*
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.*

data class BubuDuduSticker(
    val art: String,
    val label: String,
    val animType: String
)

private val BubuDuduStickersPack = listOf(
    BubuDuduSticker("🐻❤️🐼", "Bubu Dudu Love", "PULSE"),
    BubuDuduSticker("🐻🤗🐼", "Warm Bear Hug", "BOUNCE"),
    BubuDuduSticker("🐼😘🐻", "Flying Kisses", "WIGGLE"),
    BubuDuduSticker("🐻🥺🐼", "Miss You So Much", "PULSE"),
    BubuDuduSticker("🐼🍿🐻", "Movie & Popcorn", "BOUNCE"),
    BubuDuduSticker("🐻😭🐼", "Bubu Crying", "WIGGLE"),
    BubuDuduSticker("🐼💃🐻", "Happy Dance", "WIGGLE"),
    BubuDuduSticker("🐻😴🐼", "Sleepy Cuddles", "PULSE"),
    BubuDuduSticker("🐼😤🐻", "Angry Bubu!", "WIGGLE"),
    BubuDuduSticker("🐻🌹🐼", "Rose For You", "PULSE"),
    BubuDuduSticker("🐼🍫🐻", "Sweet Chocolate", "BOUNCE"),
    BubuDuduSticker("🐻🙈🐼", "Shy Dudu", "WIGGLE"),
    BubuDuduSticker("🐼👑🐻", "My Forever Queen", "PULSE"),
    BubuDuduSticker("🐻🔥🐼", "Cinema Hype!", "BOUNCE"),
    BubuDuduSticker("🐼🫶🐻", "Heart Hands", "PULSE"),
    BubuDuduSticker("🐻✨🐼", "Magic Moments", "PULSE")
)

private val FrequentEmojis = listOf(
    "❤️", "😂", "😍", "🥺", "🔥", "😭", "🥰", "😱", "👏", "🍿", "✨", "🙈", "💯", "😘", "🤣", "💔"
)

private val QuickBubbleReactions = listOf("❤️", "😂", "😍", "🔥", "😭")

data class ChatPalette(
    val bgTop: Color,
    val bgBottom: Color,
    val headerBg: Color,
    val myBubble: Color,
    val myText: Color,
    val partnerBubble: Color,
    val partnerText: Color,
    val accent: Color
)

private fun paletteFor(theme: ChatThemeStyle): ChatPalette = when (theme) {
    ChatThemeStyle.MIDNIGHT_ROMANCE -> ChatPalette(
        bgTop = Color(0xFF15192E),
        bgBottom = Color(0xFF211730),
        headerBg = Color(0xFF222740),
        myBubble = Color(0xFFFF6B9D),
        myText = Color(0xFF101321),
        partnerBubble = Color(0xFF282E4A),
        partnerText = Color.White,
        accent = Color(0xFFFF6B9D)
    )
    ChatThemeStyle.ROSE_VELVET -> ChatPalette(
        bgTop = Color(0xFF2B111E),
        bgBottom = Color(0xFF42172B),
        headerBg = Color(0xFF3A1426),
        myBubble = Color(0xFFFF85A1),
        myText = Color(0xFF1F0A14),
        partnerBubble = Color(0xFF521E36),
        partnerText = Color(0xFFFFEEF2),
        accent = Color(0xFFFF85A1)
    )
    ChatThemeStyle.STARLIGHT_LAVENDER -> ChatPalette(
        bgTop = Color(0xFF1C1636),
        bgBottom = Color(0xFF2D2154),
        headerBg = Color(0xFF271E4A),
        myBubble = Color(0xFFC084FC),
        myText = Color(0xFF140E29),
        partnerBubble = Color(0xFF392B69),
        partnerText = Color(0xFFF5F3FF),
        accent = Color(0xFFC084FC)
    )
    ChatThemeStyle.SUNSET_GOLD -> ChatPalette(
        bgTop = Color(0xFF291A14),
        bgBottom = Color(0xFF3D251B),
        headerBg = Color(0xFF362118),
        myBubble = Color(0xFFFBBF24),
        myText = Color(0xFF1F1209),
        partnerBubble = Color(0xFF4F3124),
        partnerText = Color(0xFFFFFBEB),
        accent = Color(0xFFFBBF24)
    )
}

@Composable
fun AnimatedStickerVisual(art: String, fontSizeSp: Int = 34) {
    val infiniteTransition = rememberInfiniteTransition(label = "bubuDudu")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )
    val rotation by infiniteTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rot"
    )
    Text(
        text = art,
        fontSize = fontSizeSp.sp,
        modifier = Modifier
            .scale(scale)
            .rotate(rotation)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatPanel(
    messages: List<ChatMessage>,
    currentUid: String,
    chatTheme: ChatThemeStyle,
    onChangeChatTheme: (ChatThemeStyle) -> Unit,
    chatWallpaperUri: String? = null,
    onChangeChatWallpaper: ((String?) -> Unit)? = null,
    replyingTo: ChatMessage?,
    onSetReplyingTo: (ChatMessage?) -> Unit,
    onReactToMessage: (messageId: String, emoji: String) -> Unit,
    onSendMessage: (String) -> Unit,
    onSendSticker: (emoji: String, label: String, stickerImageBase64: String) -> Unit,
    onTrigger2608Fireworks: (() -> Unit)? = null,
    onClosePanel: (() -> Unit)? = null,
    titleOverride: String = "Room Chat 💬",
    partnerAvatarBase64: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var showStickerOrEmojiDrawer by remember { mutableStateOf(false) }
    var selectedDrawerTab by remember { mutableIntStateOf(0) }
    var showThemeSelector by remember { mutableStateOf(false) }
    var activeReactionTargetId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val palette = remember(chatTheme) { paletteFor(chatTheme) }

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onChangeChatWallpaper?.invoke(uri.toString())
        }
    }

    // Receives stickers/GIFs/images directly from Gboard, Samsung Keyboard, SwiftKey, etc.!
    val keyboardStickerReceiver = remember {
        ReceiveContentListener { transferableContent ->
            if (!transferableContent.hasMediaType(MediaType.Image)) {
                transferableContent
            } else {
                transferableContent.consume { item ->
                    val uri = item.uri
                    if (uri != null) {
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.use { stream ->
                                val raw = BitmapFactory.decodeStream(stream)
                                if (raw != null) {
                                    val maxDim = 240
                                    val scale = minOf(
                                        maxDim.toFloat() / raw.width.coerceAtLeast(1),
                                        maxDim.toFloat() / raw.height.coerceAtLeast(1),
                                        1f
                                    )
                                    val scaled = Bitmap.createScaledBitmap(
                                        raw,
                                        (raw.width * scale).toInt().coerceAtLeast(48),
                                        (raw.height * scale).toInt().coerceAtLeast(48),
                                        true
                                    )
                                    val out = ByteArrayOutputStream()
                                    scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, 72, out)
                                    val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                                    onSendSticker("💖", "Keyboard Sticker", b64)
                                }
                            }
                        }
                        true
                    } else {
                        false
                    }
                }
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Box(
        modifier = modifier
            .background(Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom)))
            .imePadding()
    ) {
        // Optional Custom Gallery Wallpaper Background
        if (!chatWallpaperUri.isNullOrBlank()) {
            AsyncImage(
                model = Uri.parse(chatWallpaperUri),
                contentDescription = "Chat Wallpaper",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Soft dark dim overlay for crystal-clear bubble legibility
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Header with Theme & Wallpaper Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.headerBg.copy(alpha = 0.94f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Avatar(partnerAvatarBase64, titleOverride.removePrefix("Chat with "), 40.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleOverride,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Keyboard Stickers Supported ✨",
                        fontSize = 11.sp,
                        color = palette.accent
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onChangeChatWallpaper != null) {
                        IconButton(
                            onClick = { wallpaperPicker.launch(arrayOf("image/*")) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Wallpaper,
                                contentDescription = "Set Chat Wallpaper",
                                tint = palette.accent
                            )
                        }
                    }
                    IconButton(
                        onClick = { showThemeSelector = !showThemeSelector },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Palette,
                            contentDescription = "Chat Theme",
                            tint = palette.accent
                        )
                    }
                    if (onClosePanel != null) {
                        IconButton(onClick = onClosePanel, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Close Chat",
                                tint = TextSecondary
                            )
                        }
                    }
                }
            }

            if (showThemeSelector) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.headerBg.copy(alpha = 0.95f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!chatWallpaperUri.isNullOrBlank() && onChangeChatWallpaper != null) {
                        item {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(StatusRed.copy(alpha = 0.25f))
                                    .clickable {
                                        onChangeChatWallpaper(null)
                                        showThemeSelector = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.HideImage, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Remove BG", color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                    items(ChatThemeStyle.entries) { style ->
                        val stylePalette = paletteFor(style)
                        val selected = style == chatTheme
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) stylePalette.accent.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.25f))
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) stylePalette.accent else Color.White.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    onChangeChatTheme(style)
                                    showThemeSelector = false
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(stylePalette.accent)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = style.displayName,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            // Messages List
            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Send a message or tap any saved sticker from your keyboard 🐻❤️🐼!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        val isMine = msg.senderUid == currentUid
                        MessageBubble(
                            message = msg,
                            isMine = isMine,
                            avatar = partnerAvatarBase64,
                            palette = palette,
                            showReactionPicker = activeReactionTargetId == msg.id,
                            onToggleReactionPicker = {
                                activeReactionTargetId = if (activeReactionTargetId == msg.id) null else msg.id
                            },
                            onSelectReaction = { emoji ->
                                onReactToMessage(msg.id, emoji)
                                activeReactionTargetId = null
                            },
                            onReplyClick = {
                                onSetReplyingTo(msg)
                                activeReactionTargetId = null
                            }
                        )
                    }
                }
            }

            if (replyingTo != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.headerBg)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(30.dp)
                            .background(palette.accent, RoundedCornerShape(2.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Replying to ${replyingTo.senderName}",
                            color = palette.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = replyingTo.text,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onSetReplyingTo(null) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel Reply", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            if (showStickerOrEmojiDrawer) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.headerBg)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedDrawerTab == 0,
                            onClick = { selectedDrawerTab = 0 },
                            label = { Text("🐻 Bubu & Dudu") }
                        )
                        FilterChip(
                            selected = selectedDrawerTab == 1,
                            onClick = { selectedDrawerTab = 1 },
                            label = { Text("😊 Emojis") }
                        )
                    }

                    if (selectedDrawerTab == 0) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.height(185.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(BubuDuduStickersPack) { sticker ->
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(1.dp, palette.accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                                        .clickable {
                                            onSendSticker(sticker.art, sticker.label, "")
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    AnimatedStickerVisual(art = sticker.art, fontSizeSp = 22)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = sticker.label,
                                        fontSize = 9.sp,
                                        color = Color.White.copy(alpha = 0.9f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 6.dp)
                        ) {
                            items(FrequentEmojis) { emoji ->
                                Text(
                                    text = emoji,
                                    fontSize = 26.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { inputText += emoji }
                                        .padding(4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Input Bar with Keyboard Rich Content / Saved Stickers Receiver
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgTop.copy(alpha = 0.95f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showStickerOrEmojiDrawer = !showStickerOrEmojiDrawer }) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEmotions,
                        contentDescription = "Stickers",
                        tint = if (showStickerOrEmojiDrawer) palette.accent else TextSecondary
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Message or keyboard sticker...", fontSize = 14.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.headerBg,
                        focusedContainerColor = palette.headerBg,
                        unfocusedContainerColor = palette.headerBg
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .contentReceiver(keyboardStickerReceiver)
                )

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = {
                        val trimmed = inputText.trim()
                        if (trimmed.isNotEmpty()) {
                            if (trimmed.contains("26/08") || trimmed.contains("2608")) {
                                onTrigger2608Fireworks?.invoke()
                            }
                            onSendMessage(trimmed)
                            inputText = ""
                        }
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send",
                        tint = palette.myText
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    avatar: String = "",
    palette: ChatPalette,
    showReactionPicker: Boolean,
    onToggleReactionPicker: () -> Unit,
    onSelectReaction: (String) -> Unit,
    onReplyClick: () -> Unit
) {
    val timeText = remember(message.timestamp) {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(message.timestamp))
    }

    val decodedStickerBitmap = remember(message.stickerImageBase64) {
        if (message.stickerImageBase64.isNotBlank()) {
            runCatching {
                val bytes = Base64.decode(message.stickerImageBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        if (!isMine) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
            ) {
                Avatar(avatar, message.senderName, 22.dp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = message.senderName,
                    fontSize = 11.sp,
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (showReactionPicker) {
            Row(
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.headerBg)
                    .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickBubbleReactions.forEach { emoji ->
                    Text(
                        text = emoji,
                        fontSize = 18.sp,
                        modifier = Modifier
                            .clickable { onSelectReaction(emoji) }
                            .padding(2.dp)
                    )
                }
                IconButton(onClick = onReplyClick, modifier = Modifier.size(26.dp)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = "Reply",
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (message.isSticker) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        if (decodedStickerBitmap != null) Color.Transparent
                        else palette.headerBg.copy(alpha = 0.9f)
                    )
                    .then(
                        if (decodedStickerBitmap == null) {
                            Modifier.border(1.5.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                        } else Modifier
                    )
                    .combinedClickable(
                        onClick = { onToggleReactionPicker() },
                        onLongClick = { onToggleReactionPicker() }
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (decodedStickerBitmap != null) {
                    Image(
                        bitmap = decodedStickerBitmap,
                        contentDescription = "Keyboard Sticker",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(132.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                } else {
                    AnimatedStickerVisual(art = message.text, fontSizeSp = 36)
                    if (message.stickerTitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = message.stickerTitle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.accent
                        )
                    }
                }
                Text(
                    text = timeText,
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 10.sp
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
            ) {
                if (isMine) {
                    IconButton(onClick = onReplyClick, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = "Reply", tint = TextSecondary.copy(alpha = 0.6f), modifier = Modifier.size(15.dp))
                    }
                }

                Surface(
                    color = if (isMine) palette.myBubble else palette.partnerBubble,
                    shape = RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isMine) 18.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 18.dp
                    ),
                    modifier = Modifier
                        .widthIn(max = 270.dp)
                        .combinedClickable(
                            onClick = { onToggleReactionPicker() },
                            onLongClick = { onToggleReactionPicker() }
                        )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        if (message.replyToText.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.2f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = message.replyToSender,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isMine) palette.myText else palette.accent
                                )
                                Text(
                                    text = message.replyToText,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (isMine) palette.myText.copy(alpha = 0.85f) else TextSecondary
                                )
                            }
                        }

                        Text(
                            text = message.text,
                            color = if (isMine) palette.myText else palette.partnerText,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = timeText,
                            color = if (isMine) palette.myText.copy(alpha = 0.7f) else TextSecondary,
                            fontSize = 10.sp,
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }

                if (!isMine) {
                    IconButton(onClick = onReplyClick, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = "Reply", tint = TextSecondary.copy(alpha = 0.6f), modifier = Modifier.size(15.dp))
                    }
                }
            }
        }

        if (message.reactions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .padding(top = 2.dp, start = 6.dp, end = 6.dp)
                    .clip(CircleShape)
                    .background(palette.headerBg)
                    .border(1.dp, palette.accent.copy(alpha = 0.4f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                message.reactions.values.distinct().forEach { emoji ->
                    Text(text = emoji, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun Avatar(base64: String, name: String, size: androidx.compose.ui.unit.Dp) {
    val bmp = remember(base64) {
        if (base64.isBlank()) null else runCatching {
            val b = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
        }.getOrNull()
    }
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(Color(0xFF3A3F63)),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(bitmap = bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(name.take(1).uppercase(), color = Color.White, fontSize = (size.value / 2.2f).sp)
        }
    }
}
