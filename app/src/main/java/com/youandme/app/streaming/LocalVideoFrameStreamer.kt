package com.youandme.app.streaming

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import android.view.Surface
import kotlinx.coroutines.*
import org.webrtc.CapturerObserver
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoFrame
import java.nio.ByteBuffer

data class LocalVideoMetadata(
    val uri: Uri,
    val title: String,
    val durationMs: Long,
    val width: Int,
    val height: Int
)

/**
 * Decodes a local video file from the Host's phone using hardware MediaCodec,
 * renders video frames directly into WebRTC's SurfaceTextureHelper for P2P streaming,
 * plays audio locally on the Host, and exposes play/pause/seek controls.
 */
class LocalVideoFrameStreamer(
    private val context: Context,
    private val surfaceTextureHelper: SurfaceTextureHelper,
    private val capturerObserver: CapturerObserver,
    private val onPositionUpdated: (positionMs: Long, durationMs: Long, isPlaying: Boolean) -> Unit,
    private val onError: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var videoJob: Job? = null
    private var audioJob: Job? = null

    @Volatile
    var isPlaying: Boolean = false
        private set

    @Volatile
    var currentPositionMs: Long = 0L
        private set

    @Volatile
    var durationMs: Long = 0L
        private set

    @Volatile
    private var pendingSeekUs: Long = -1L

    private var currentUri: Uri? = null
    private var outputSurface: Surface? = null

    fun inspectVideo(uri: Uri): LocalVideoMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1280
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 720
            val title = uri.lastPathSegment?.substringAfterLast('/') ?: "Selected Movie"
            LocalVideoMetadata(uri, title, duration, width, height)
        } finally {
            retriever.release()
        }
    }

    fun startStreaming(uri: Uri, startPlaying: Boolean = true) {
        stop()
        currentUri = uri
        isPlaying = startPlaying

        val meta = inspectVideo(uri)
        durationMs = meta.durationMs

        // Ensure dimensions are even for H.264/VP8 encoders and cap at 720p for smooth mobile upload
        val scale = if (meta.width > 1280) 1280f / meta.width else 1f
        val targetWidth = ((meta.width * scale).toInt() / 2) * 2
        val targetHeight = ((meta.height * scale).toInt() / 2) * 2

        surfaceTextureHelper.setTextureSize(targetWidth.coerceAtLeast(320), targetHeight.coerceAtLeast(240))
        surfaceTextureHelper.startListening { frame: VideoFrame ->
            capturerObserver.onFrameCaptured(frame)
        }
        outputSurface = Surface(surfaceTextureHelper.surfaceTexture)
        capturerObserver.onCapturerStarted(true)

        videoJob = scope.launch { runVideoDecodeLoop(uri) }
        audioJob = scope.launch { runAudioDecodeLoop(uri) }
    }

    fun play() {
        isPlaying = true
        onPositionUpdated(currentPositionMs, durationMs, true)
    }

    fun pause() {
        isPlaying = false
        onPositionUpdated(currentPositionMs, durationMs, false)
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, durationMs)
        currentPositionMs = clamped
        pendingSeekUs = clamped * 1000L
        onPositionUpdated(currentPositionMs, durationMs, isPlaying)
    }

    private suspend fun runVideoDecodeLoop(uri: Uri) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val videoTrackIndex = (0 until extractor.trackCount).firstOrNull { idx ->
                extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: run {
                onError("No video track found in the selected file.")
                return
            }

            extractor.selectTrack(videoTrackIndex)
            val format = extractor.getTrackFormat(videoTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!

            decoder = MediaCodec.createDecoderByType(mime).apply {
                configure(format, outputSurface, null, 0)
                start()
            }

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var baseWallClockMs = SystemClock.elapsedRealtime()
            var basePtsUs = 0L
            var lastReportMs = 0L

            while (currentCoroutineContext().isActive) {
                // Handle seek requests
                val seekTarget = pendingSeekUs
                if (seekTarget >= 0L) {
                    extractor.seekTo(seekTarget, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    decoder.flush()
                    inputDone = false
                    basePtsUs = seekTarget
                    baseWallClockMs = SystemClock.elapsedRealtime()
                    pendingSeekUs = -1L
                }

                if (!isPlaying) {
                    delay(40)
                    baseWallClockMs = SystemClock.elapsedRealtime()
                    basePtsUs = currentPositionMs * 1000L
                    continue
                }

                if (!inputDone) {
                    val inIndex = decoder.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val inputBuffer = decoder.getInputBuffer(inIndex)!!
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = decoder.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outIndex >= 0) {
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        isPlaying = false
                        onPositionUpdated(durationMs, durationMs, false)
                        break
                    }

                    // Pace frame rendering to match video FPS
                    val ptsUs = bufferInfo.presentationTimeUs
                    val elapsedMediaMs = (ptsUs - basePtsUs) / 1000L
                    val elapsedWallMs = SystemClock.elapsedRealtime() - baseWallClockMs
                    val sleepMs = elapsedMediaMs - elapsedWallMs
                    if (sleepMs in 1..500) {
                        delay(sleepMs)
                    } else if (sleepMs < -250) {
                        // Resync clock if decoder stalled
                        basePtsUs = ptsUs
                        baseWallClockMs = SystemClock.elapsedRealtime()
                    }

                    decoder.releaseOutputBuffer(outIndex, true)
                    currentPositionMs = ptsUs / 1000L

                    val now = SystemClock.elapsedRealtime()
                    if (now - lastReportMs >= 500L) {
                        lastReportMs = now
                        onPositionUpdated(currentPositionMs, durationMs, isPlaying)
                    }
                }
            }
        } catch (e: Exception) {
            if (currentCoroutineContext().isActive) {
                onError("Video decoding error: ${e.localizedMessage ?: "Unsupported format"}")
            }
        } finally {
            runCatching {
                decoder?.stop()
                decoder?.release()
                extractor.release()
            }
        }
    }

    private suspend fun runAudioDecodeLoop(uri: Uri) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var audioTrack: AudioTrack? = null
        try {
            extractor.setDataSource(context, uri, null)
            val audioTrackIndex = (0 until extractor.trackCount).firstOrNull { idx ->
                extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return // Video has no audio track

            extractor.selectTrack(audioTrackIndex)
            val format = extractor.getTrackFormat(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            val channelMask = if (channelCount == 1) {
                AudioFormat.CHANNEL_OUT_MONO
            } else {
                AudioFormat.CHANNEL_OUT_STEREO
            }

            val minBufSize = AudioTrack.getMinBufferSize(
                sampleRate,
                channelMask,
                AudioFormat.ENCODING_PCM_16BIT
            )

            audioTrack = AudioTrack.Builder()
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
                        .setChannelMask(channelMask)
                        .build()
                )
                .setBufferSizeInBytes(minBufSize * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            audioTrack.play()

            decoder = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            val bufferInfo = MediaCodec.BufferInfo()
            var lastAudioSeekMs = -1L

            while (currentCoroutineContext().isActive) {
                // Keep audio aligned with video position on seek
                val targetSeek = pendingSeekUs
                if (targetSeek >= 0L && (targetSeek / 1000L) != lastAudioSeekMs) {
                    lastAudioSeekMs = targetSeek / 1000L
                    extractor.seekTo(targetSeek, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    decoder.flush()
                    audioTrack.pause()
                    audioTrack.flush()
                    audioTrack.play()
                }

                if (!isPlaying) {
                    if (audioTrack.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        audioTrack.pause()
                    }
                    delay(40)
                    continue
                } else if (audioTrack.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    audioTrack.play()
                }

                val inIndex = decoder.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    val inputBuffer = decoder.getInputBuffer(inIndex)!!
                    val sampleSize = extractor.readSampleData(inputBuffer, 0)
                    if (sampleSize >= 0) {
                        decoder.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }

                val outIndex = decoder.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outIndex >= 0) {
                    val outBuffer: ByteBuffer = decoder.getOutputBuffer(outIndex)!!
                    val pcmChunk = ByteArray(bufferInfo.size)
                    outBuffer.get(pcmChunk)
                    outBuffer.clear()
                    decoder.releaseOutputBuffer(outIndex, false)
                    audioTrack.write(pcmChunk, 0, pcmChunk.size)
                }
            }
        } catch (_: Exception) {
            // Audio error handled gracefully without crashing video stream
        } finally {
            runCatching {
                audioTrack?.stop()
                audioTrack?.release()
                decoder?.stop()
                decoder?.release()
                extractor.release()
            }
        }
    }

    fun stop() {
        isPlaying = false
        videoJob?.cancel()
        audioJob?.cancel()
        runCatching {
            surfaceTextureHelper.stopListening()
            capturerObserver.onCapturerStopped()
            outputSurface?.release()
            outputSurface = null
        }
    }
}