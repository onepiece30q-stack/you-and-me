package com.youandme.app.streaming

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import com.youandme.app.BuildConfig
import com.youandme.app.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
    private var localAudioSource: AudioSource? = null
    private var localStreamer: LocalVideoFrameStreamer? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null

    private val _connectionState = MutableStateFlow(ConnectionState.IDLE)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _activeVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val activeVideoTrack: StateFlow<VideoTrack?> = _activeVideoTrack.asStateFlow()

    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private var hasRemoteDescription = false

    init {
        configureMediaAudioRouting()
        initFactory()
    }

    private fun configureMediaAudioRouting() {
        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.mode = AudioManager.MODE_NORMAL
            audioManager.isSpeakerphoneOn = true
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

        // Inject decoded movie PCM frames directly into WebRTC's outgoing audio pipeline
        val externalAudioProcessor = ExternalAudioProcessingFactory().apply {
            setCapturePostProcessing(object : ExternalAudioProcessingFactory.AudioProcessing {
                override fun initialize(sampleRateHz: Int, numChannels: Int) {}
                override fun reset(newRate: Int) {}
                override fun process(numBands: Int, numFrames: Int, buffer: ByteBuffer) {
                    val bytesNeeded = buffer.remaining()
                    val moviePcm = localStreamer?.drainWebRtcAudioFrame(bytesNeeded)
                    buffer.rewind()
                    if (moviePcm != null && moviePcm.size >= bytesNeeded) {
                        buffer.put(moviePcm, 0, bytesNeeded)
                    } else {
                        // Silence when paused or no movie loaded (never leak mic audio)
                        while (buffer.hasRemaining()) {
                            buffer.put(0)
                        }
                    }
                    buffer.rewind()
                }
            })
        }

        audioDeviceModule = JavaAudioDeviceModule.builder(context.applicationContext)
            .setSampleRate(48000)
            .setUseStereoInput(true)
            .setUseStereoOutput(true)
            .setUseHardwareAcousticEchoCanceler(false)
            .setUseHardwareNoiseSuppressor(false)
            .createAudioDeviceModule()

        peerConnectionFactory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .setAudioProcessingFactory(externalAudioProcessor)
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
                if (!isHost) {
                    when (track) {
                        is VideoTrack -> {
                            track.setEnabled(true)
                            _activeVideoTrack.value = track
                        }
                        is AudioTrack -> {
                            track.setEnabled(true)
                            track.setVolume(10.0)
                            configureMediaAudioRouting()
                        }
                    }
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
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

        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "false"))
        }
        localAudioSource = factory.createAudioSource(audioConstraints)
        val audioTrack = factory.createAudioTrack("youandme_audio", localAudioSource).apply {
            setEnabled(true)
            setVolume(10.0)
        }
        peerConnection?.addTrack(audioTrack, listOf("youandme_stream"))

        localStreamer = LocalVideoFrameStreamer(
            context = context,
            surfaceTextureHelper = surfaceTextureHelper!!,
            capturerObserver = localVideoSource!!.capturerObserver,
            onPositionUpdated = onLocalPlaybackProgress,
            onError = onStreamError
        )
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
            when {
                line.startsWith("a=fmtp:") && line.contains("111") -> {
                    // Boost Opus movie audio to 128kbps Stereo
                    "$line;stereo=1;sprop-stereo=1;maxaveragebitrate=128000"
                }
                line.startsWith("a=fmtp:") -> {
                    "$line;x-google-start-bitrate=3000;x-google-min-bitrate=2500;x-google-max-bitrate=6000"
                }
                else -> line
            }
        }
    }

    fun startLocalFileStream(uri: Uri): LocalVideoMetadata? {
        val streamer = localStreamer ?: return null
        val meta = streamer.inspectVideo(uri)
        streamer.startStreaming(uri, startPlaying = true)
        createAndSendOffer()
        return meta
    }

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
        localStreamer?.stop()
        runCatching {
            peerConnection?.close()
            peerConnection?.dispose()
            localVideoSource?.dispose()
            localAudioSource?.dispose()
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