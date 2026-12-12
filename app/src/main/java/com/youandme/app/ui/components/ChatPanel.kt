package com.youandme.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youandme.app.model.ChatMessage
import com.youandme.app.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

private val FrequentEmojis = listOf(
    "❤️", "😂", "😍", "🥺", "🔥", "😭", "🥰", "😱", "👏", "🍿", "✨", "🙈", "💯", "😘", "🤣", "💔"
)

private val QuickBubbleReactions = listOf("❤️", "😂", "😍", "🔥", "😭")

@Composable
fun ChatPanel(
    messages: List<ChatMessage>,
    currentUid: String,
    replyingTo: ChatMessage?,
    onSetReplyingTo: (ChatMessage?) -> Unit,
    onReactToMessage: (messageId: String, emoji: String) -> Unit,
    onSendMessage: (String) -> Unit,
    onClosePanel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    var showEmojiDrawer by remember { mutableStateOf(false) }
    var activeReactionTargetId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .background(NavySurface)
            .imePadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NavySurfaceElevated)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Room Chat 💬",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Hold any message to react or reply",
                    fontSize = 11.sp,
                    color = TextSecondary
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
                    text = "No messages yet. Say hi or send a ❤️ while watching!",
                    style = MaterialTheme.typography.bodyMedium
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

        // Quoted Reply Banner
        if (replyingTo != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavySurfaceElevated)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(30.dp)
                        .background(AccentPink, RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Replying to ${replyingTo.senderName}",
                        color = AccentPink,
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

        // Expandable Emoji Picker
        if (showEmojiDrawer) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavySurfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(FrequentEmojis) { emoji ->
                    Text(
                        text = emoji,
                        fontSize = 24.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { inputText += emoji }
                            .padding(4.dp)
                    )
                }
            }
        }

        // Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NavyBackground)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { showEmojiDrawer = !showEmojiDrawer }) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEmotions,
                    contentDescription = "Emojis",
                    tint = if (showEmojiDrawer) AccentPink else TextSecondary
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Write a message...", fontSize = 14.sp) },
                singleLine = true,
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentPink,
                    unfocusedBorderColor = NavySurfaceElevated,
                    focusedContainerColor = NavySurface,
                    unfocusedContainerColor = NavySurface
                ),
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        onSendMessage(inputText)
                        inputText = ""
                    }
                },
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(AccentPink)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send",
                    tint = NavyBackground
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    showReactionPicker: Boolean,
    onToggleReactionPicker: () -> Unit,
    onSelectReaction: (String) -> Unit,
    onReplyClick: () -> Unit
) {
    val timeText = remember(message.timestamp) {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(message.timestamp))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        if (!isMine) {
            Text(
                text = message.senderName,
                fontSize = 11.sp,
                color = SecondaryPink,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 6.dp, bottom = 2.dp)
            )
        }

        // Floating Reaction & Reply Action Bar on Long Press
        if (showReactionPicker) {
            Row(
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(NavyBackground)
                    .border(1.dp, AccentPink.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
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
                        tint = AccentPink,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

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
                color = if (isMine) AccentPink else NavySurfaceElevated,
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
                    // Quoted Reply Block
                    if (message.replyToText.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isMine) NavyBackground.copy(alpha = 0.16f)
                                    else NavyBackground.copy(alpha = 0.55f)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = message.replyToSender,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isMine) NavyBackground else AccentPink
                            )
                            Text(
                                text = message.replyToText,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = if (isMine) NavyBackground.copy(alpha = 0.85f) else TextSecondary
                            )
                        }
                    }

                    Text(
                        text = message.text,
                        color = if (isMine) NavyBackground else TextPrimary,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = timeText,
                        color = if (isMine) NavyBackground.copy(alpha = 0.7f) else TextSecondary,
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

        // Emoji Reaction Pills Below Bubble
        if (message.reactions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .padding(top = 2.dp, start = 6.dp, end = 6.dp)
                    .clip(CircleShape)
                    .background(NavyBackground)
                    .border(1.dp, NavySurfaceElevated, CircleShape)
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