package com.youandme.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.youandme.app.data.RoomRepository
import com.youandme.app.model.ConnectionState
import com.youandme.app.model.OverlayPreferences
import com.youandme.app.streaming.HostStreamForegroundService
import com.youandme.app.ui.WatchRoomViewModel
import com.youandme.app.ui.screens.HomeScreen
import com.youandme.app.ui.screens.WatchRoomScreen
import com.youandme.app.ui.theme.YouAndMeTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prefs = getSharedPreferences("youandme_prefs", Context.MODE_PRIVATE)
        val deepLinkRoomCode = intent?.data?.lastPathSegment

        setContent {
            YouAndMeTheme {
                val scope = rememberCoroutineScope()
                val repository = remember { RoomRepository() }

                var displayName by remember {
                    mutableStateOf(prefs.getString("display_name", "") ?: "")
                }
                var overlayPrefs by remember {
                    mutableStateOf(
                        OverlayPreferences(
                            enabled = prefs.getBoolean("overlay_enabled", true),
                            durationSeconds = prefs.getInt("overlay_duration", 5)
                        )
                    )
                }

                var activeRoomId by remember { mutableStateOf<String?>(null) }
                var isLoading by remember { mutableStateOf(false) }
                var homeError by remember { mutableStateOf<String?>(null) }

                // Handle deep link invitation (youandme://join/XXXXXX)
                LaunchedEffect(deepLinkRoomCode) {
                    if (!deepLinkRoomCode.isNullOrBlank() && activeRoomId == null) {
                        isLoading = true
                        repository.joinRoom(deepLinkRoomCode, displayName.ifBlank { "Guest" })
                            .onSuccess { activeRoomId = it.roomId }
                            .onFailure { homeError = it.message }
                        isLoading = false
                    }
                }

                val roomId = activeRoomId
                if (roomId == null) {
                    HomeScreen(
                        displayName = displayName,
                        onDisplayNameChange = { newName ->
                            displayName = newName
                            prefs.edit().putString("display_name", newName).apply()
                        },
                        overlayPrefs = overlayPrefs,
                        onOverlayPrefsChange = { newPrefs ->
                            overlayPrefs = newPrefs
                            prefs.edit()
                                .putBoolean("overlay_enabled", newPrefs.enabled)
                                .putInt("overlay_duration", newPrefs.durationSeconds)
                                .apply()
                        },
                        isLoading = isLoading,
                        errorMessage = homeError,
                        onClearError = { homeError = null },
                        onCreateRoom = {
                            scope.launch {
                                isLoading = true
                                homeError = null
                                repository.createRoom(displayName.ifBlank { "Host" })
                                    .onSuccess { room ->
                                        ContextCompat.startForegroundService(
                                            this@MainActivity,
                                            Intent(this@MainActivity, HostStreamForegroundService::class.java)
                                        )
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
                                repository.joinRoom(codeInput, displayName.ifBlank { "Guest" })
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

                    val client = watchViewModel.webRtcClient
                    val videoTrack by (client?.activeVideoTrack?.collectAsState()
                        ?: remember { mutableStateOf(null) })
                    val connState by (client?.connectionState?.collectAsState()
                        ?: remember { mutableStateOf(ConnectionState.IDLE) })

                    WatchRoomScreen(
                        uiState = uiState,
                        displayName = displayName.ifBlank { if (uiState.isHost) "Host" else "Guest" },
                        activeVideoTrack = videoTrack,
                        connectionState = connState,
                        eglBaseContext = client?.eglBase?.eglBaseContext,
                        onSelectLocalVideo = { uri -> watchViewModel.selectLocalVideo(uri) },
                        onSelectOnlineUrl = { url -> watchViewModel.selectOnlineVideoUrl(url) },
                        onTogglePlayPause = { watchViewModel.togglePlayPause() },
                        onSeekTo = { pos -> watchViewModel.seekTo(pos) },
                        onStopPlayback = { watchViewModel.stopPlayback() },
                        onSendMessage = { text ->
                            val sender = displayName.ifBlank { if (uiState.isHost) "Host" else "Guest" }
                            watchViewModel.sendChatMessage(text, sender)
                        },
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