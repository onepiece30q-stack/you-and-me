package com.youandme.app.streaming

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.projection.MediaProjection
import android.net.Uri
import android.os.Build
import com.youandme.app.BuildConfig
import com.youandme.app.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.webrtc.*
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer

class WebRtcWatchClient(
    private val context: Context,
    private val roomId: String,
    private val isHost: Boolean,
    private val onLocalPlaybackProgress: (positionMs: Long, durationMs: Long, isPlaying: Boolean) -> Unit,
    private val onStreamError: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val signaling = WebRtcSignalingClient(roomId)

    val eglBase: EglBase = EglBase.create()
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localVideoSource: VideoSource? = null
    private var localStreamer: LocalVideoFrameStreamer? = null
    private var screenCapturer: ScreenCapturerAndroid? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null

    private var audioDataChannel: DataChannel? = null
    private var partnerAudioTrack: AudioTrack? = null

    private val _connectionState = MutableStateFlow(ConnectionState.IDLE)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _activeVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val activeVideoTrack: StateFlow<VideoTrack?> = _activeVideoTrack.asStateFlow()

    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private var hasRemoteDescription = false

    init {
        configureMediaAudioRouting()
        initFactory()
        if (!isHost) {
            initPartnerAudioPlayer()
        }
    }

    private fun configureMediaAudioRouting() {
        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.mode = AudioManager.MODE_NORMAL
            audioManager.isSpeakerphoneOn = true
        }
    }

    private fun initPartnerAudioPlayer() {
        runCatching {
            val sampleRate = 24000
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3840)

            partnerAudioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build().apply {
                    setVolume(AudioTrack.getMaxVolume())
                    play()
                }
        }
    }

    private fun initFactory() {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )

        val encoderFactory = DefaultVideoEncoderFactory(
            eglBase.eglBaseContext,
            true,
            true
        )
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)

        audioDeviceModule = JavaAudioDeviceModule.builder(context.applicationContext)
            .createAudioDeviceModule()

        peerConnectionFactory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    private fun buildIceServers(): List<PeerConnection.IceServer> {
        val servers = mutableListOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        if (BuildConfig.TURN_URL.isNotBlank()) {
            servers.add(
                PeerConnection.IceServer.builder(BuildConfig.TURN_URL)
                    .setUsername(BuildConfig.TURN_USERNAME)
                    .setPassword(BuildConfig.TURN_CREDENTIAL)
                    .createIceServer()
            )
        }
        return servers
    }

    fun startSession() {
        val factory = peerConnectionFactory ?: return
        _connectionState.value = ConnectionState.CONNECTING

        val rtcConfig = PeerConnection.RTCConfiguration(buildIceServers()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        peerConnection = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                scope.launch {
                    signaling.sendIceCandidate(isHost, candidate)
                }
            }

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {
                when (newState) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        _connectionState.value = ConnectionState.CONNECTED
                        configureMediaAudioRouting()
                        if (isHost) boostSenderVideoQuality()
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        _connectionState.value = ConnectionState.RECONNECTING
                        if (isHost) scope.launch {
                            delay(4000)
                            if (_connectionState.value == ConnectionState.RECONNECTING) restartIce()
                        }
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        _connectionState.value = ConnectionState.ERROR
                        if (isHost) restartIce()
                    }
                    PeerConnection.IceConnectionState.CLOSED -> {
                        _connectionState.value = ConnectionState.DISCONNECTED
                    }
                    else -> {}
                }
            }

            override fun onTrack(transceiver: RtpTransceiver) {
                val track = transceiver.receiver.track()
                if (!isHost && track is VideoTrack) {
                    track.setEnabled(true)
                    _activeVideoTrack.value = track
                }
            }

            override fun onDataChannel(dc: DataChannel) {
                if (dc.label() == "audio_stream") {
                    audioDataChannel = dc
                    dc.registerObserver(object : DataChannel.Observer {
                        override fun onBufferedAmountChange(prev: Long) {}
                        override fun onStateChange() {}
                        override fun onMessage(buffer: DataChannel.Buffer) {
                            if (!isHost && buffer.binary) {
                                val data = ByteArray(buffer.data.remaining())
                                buffer.data.get(data)
                                runCatching {
                                    val track = partnerAudioTrack
                                    if (data.size == 1) {
                                        // Host ne seek kiya: purani audio saaf karo
                                        track?.pause(); track?.flush(); track?.play()
                                    } else {
                                        if (track?.playState != AudioTrack.PLAYSTATE_PLAYING) track?.play()
                                        // Non-blocking: buffer bhara ho to chunk chhod do (delay badhta nahi)
                                        track?.write(data, 0, data.size, AudioTrack.WRITE_NON_BLOCKING)
                                    }
                                }
                            }
                        }
                    })
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onRenegotiationNeeded() {
                if (isHost) createAndSendOffer()
            }
        })

        if (isHost) {
            setupHostMediaTracks(factory)
            observeGuestAnswerAndCandidates()
        } else {
            observeHostOfferAndCandidates()
        }
    }

    private fun setupHostMediaTracks(factory: PeerConnectionFactory) {
        surfaceTextureHelper = SurfaceTextureHelper.create("YouAndMeCapture", eglBase.eglBaseContext)
        localVideoSource = factory.createVideoSource(false)
        val videoTrack = factory.createVideoTrack("youandme_video", localVideoSource).apply {
            setEnabled(true)
        }
        _activeVideoTrack.value = videoTrack
        peerConnection?.addTrack(videoTrack, listOf("youandme_stream"))
        boostSenderVideoQuality()

        // Dedicated ultra-low-latency DataChannel for Movie/Reel PCM Audio -> Partner
        val dcInit = DataChannel.Init().apply {
            ordered = true
            maxRetransmits = 0
        }
        audioDataChannel = peerConnection?.createDataChannel("audio_stream", dcInit)

        localStreamer = LocalVideoFrameStreamer(
            context = context,
            surfaceTextureHelper = surfaceTextureHelper!!,
            capturerObserver = localVideoSource!!.capturerObserver,
            onAudioPacketReady = { pcmBytes ->
                val dc = audioDataChannel
                if (dc != null && dc.state() == DataChannel.State.OPEN && dc.bufferedAmount() < 196608L) {
                    dc.send(DataChannel.Buffer(ByteBuffer.wrap(pcmBytes), true))
                }
            },
            onPositionUpdated = onLocalPlaybackProgress,
            onError = onStreamError
        )
    }

    fun startScreenShare(permissionResultData: Intent) {
        if (!isHost) return
        stopScreenShare()
        localStreamer?.stop()

        val source = localVideoSource ?: return
        val helper = surfaceTextureHelper ?: return

        screenCapturer = ScreenCapturerAndroid(
            permissionResultData,
            object : MediaProjection.Callback() {
                override fun onStop() {
                    stopScreenShare()
                }
            }
        ).apply {
            initialize(helper, context, source.capturerObserver)
            startCapture(720, 1280, 30)
        }
        boostSenderVideoQuality()
        createAndSendOffer()
    }

    fun stopScreenShare() {
        runCatching {
            screenCapturer?.stopCapture()
            screenCapturer?.dispose()
            screenCapturer = null
        }
    }

    private fun boostSenderVideoQuality() {
        val pc = peerConnection ?: return
        pc.senders.firstOrNull { it.track()?.kind() == MediaStreamTrack.VIDEO_TRACK_KIND }?.let { sender ->
            val params = sender.parameters
            params.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION
            params.encodings.forEach { enc ->
                enc.minBitrateBps = 2_500_000
                enc.maxBitrateBps = 5_500_000
                enc.maxFramerate = 30
                enc.scaleResolutionDownBy = 1.0
            }
            sender.parameters = params
        }
    }

    private fun injectHighBitrateSdp(sdp: String): String {
        return sdp.lines().joinToString("\r\n") { line ->
            if (line.startsWith("a=fmtp:")) {
                "$line;x-google-start-bitrate=3000;x-google-min-bitrate=2500;x-google-max-bitrate=6000"
            } else {
                line
            }
        }
    }

    fun startLocalFileStream(uri: Uri): LocalVideoMetadata? {
        stopScreenShare()
        val streamer = localStreamer ?: return null
        val meta = streamer.inspectVideo(uri)
        streamer.startStreaming(uri, startPlaying = true)
        createAndSendOffer()
        return meta
    }

    fun isLocalPlaying(): Boolean = localStreamer?.isPlaying ?: false
    fun playLocalStream() = localStreamer?.play()
    fun pauseLocalStream() = localStreamer?.pause()
    fun seekLocalStream(positionMs: Long) = localStreamer?.seekTo(positionMs)

    fun createAndSendOffer() {
        val pc = peerConnection ?: return
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription) {
                val hdSdp = SessionDescription(sdp.type, injectHighBitrateSdp(sdp.description))
                pc.setLocalDescription(SimpleSdpObserver(), hdSdp)
                scope.launch {
                    signaling.sendOffer(hdSdp)
                }
            }
        }, constraints)
    }

    private fun restartIce() {
        val pc = peerConnection ?: return
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription) {
                val hdSdp = SessionDescription(sdp.type, injectHighBitrateSdp(sdp.description))
                pc.setLocalDescription(SimpleSdpObserver(), hdSdp)
                scope.launch { signaling.sendOffer(hdSdp) }
            }
        }, constraints)
    }

    private fun observeGuestAnswerAndCandidates() {
        scope.launch {
            signaling.observeAnswer().collect { answer ->
                val pc = peerConnection ?: return@collect
                val hdAnswer = SessionDescription(answer.type, injectHighBitrateSdp(answer.description))
                pc.setRemoteDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        hasRemoteDescription = true
                        flushPendingCandidates()
                        boostSenderVideoQuality()
                    }
                }, hdAnswer)
            }
        }
        scope.launch {
            signaling.observeRemoteIceCandidates(listeningAsHost = true).collect { candidate ->
                addOrQueueCandidate(candidate)
            }
        }
    }

    private fun observeHostOfferAndCandidates() {
        scope.launch {
            signaling.observeOffer().collect { offer ->
                val pc = peerConnection ?: return@collect
                pc.setRemoteDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        hasRemoteDescription = true
                        flushPendingCandidates()
                        pc.createAnswer(object : SimpleSdpObserver() {
                            override fun onCreateSuccess(answer: SessionDescription) {
                                val hdAnswer = SessionDescription(answer.type, injectHighBitrateSdp(answer.description))
                                pc.setLocalDescription(SimpleSdpObserver(), hdAnswer)
                                scope.launch { signaling.sendAnswer(hdAnswer) }
                            }
                        }, MediaConstraints())
                    }
                }, offer)
            }
        }
        scope.launch {
            signaling.observeRemoteIceCandidates(listeningAsHost = false).collect { candidate ->
                addOrQueueCandidate(candidate)
            }
        }
    }

    private fun addOrQueueCandidate(candidate: IceCandidate) {
        if (hasRemoteDescription) {
            peerConnection?.addIceCandidate(candidate)
        } else {
            pendingRemoteCandidates.add(candidate)
        }
    }

    private fun flushPendingCandidates() {
        pendingRemoteCandidates.forEach { peerConnection?.addIceCandidate(it) }
        pendingRemoteCandidates.clear()
    }

    fun release() {
        scope.cancel()
        stopScreenShare()
        localStreamer?.stop()
        runCatching {
            partnerAudioTrack?.stop()
            partnerAudioTrack?.release()
            audioDataChannel?.close()
            peerConnection?.close()
            peerConnection?.dispose()
            localVideoSource?.dispose()
            surfaceTextureHelper?.dispose()
            audioDeviceModule?.release()
            peerConnectionFactory?.dispose()
            eglBase.release()
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
