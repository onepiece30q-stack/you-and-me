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
import java.nio.ByteOrder

data class LocalVideoMetadata(
    val uri: Uri,
    val title: String,
    val durationMs: Long,
    val width: Int,
    val height: Int
)

/**
 * Decodes local video & audio using hardware MediaCodec.
 * Renders video frames to WebRTC SurfaceTextureHelper, plays audio locally on Host,
 * and pushes 24kHz PCM audio packets directly to WebRTC DataChannel for guaranteed Partner audio!
 */
class LocalVideoFrameStreamer(
    private val context: Context,
    private val surfaceTextureHelper: SurfaceTextureHelper,
    private val capturerObserver: CapturerObserver,
    private val onAudioPacketReady: (ByteArray) -> Unit,
    private val onPositionUpdated: (positionMs: Long, durationMs: Long, isPlaying: Boolean) -> Unit,
    private val onError: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var videoJob: Job? = null
    private var audioJob: Job? = null

    @Volatile
    @Volatile var isPlaying: Boolean = false
        private set

    @Volatile
    var currentPositionMs: Long = 0L
        private set

    @Volatile
    var durationMs: Long = 0L
        private set

    @Volatile private var pendingSeekUs: Long = -1L
    @Volatile private var seekGen: Int = 0

    private var outputSurface: Surface? = null
    private var leftoverMonoPcm = ByteArray(0)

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
        isPlaying = startPlaying
        leftoverMonoPcm = ByteArray(0)

        val meta = inspectVideo(uri)
        durationMs = meta.durationMs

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
        seekGen++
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
            var videoSeenGen = seekGen
            var catchUpUntilUs = 0L
            var lateFrames = 0

            while (currentCoroutineContext().isActive) {
                val seekTarget = pendingSeekUs
                if (seekGen != videoSeenGen && seekTarget >= 0L) {
                    videoSeenGen = seekGen
                    catchUpUntilUs = seekTarget
                    extractor.seekTo(seekTarget, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    decoder.flush()
                    inputDone = false
                    basePtsUs = seekTarget
                    baseWallClockMs = SystemClock.elapsedRealtime()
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

                    val ptsUs = bufferInfo.presentationTimeUs
                    if (catchUpUntilUs > 0L) {
                        // Seek ke baad keyframe se target tak ke frames dikhao mat, bas skip karo
                        if (ptsUs < catchUpUntilUs - 20_000L) {
                            decoder.releaseOutputBuffer(outIndex, false)
                            continue
                        }
                        catchUpUntilUs = 0L
                        basePtsUs = ptsUs
                        baseWallClockMs = SystemClock.elapsedRealtime()
                    }
                    val elapsedMediaMs = (ptsUs - basePtsUs) / 1000L
                    val elapsedWallMs = SystemClock.elapsedRealtime() - baseWallClockMs
                    val sleepMs = elapsedMediaMs - elapsedWallMs
                    var render = true
                    if (sleepMs in 1..500) {
                        delay(sleepMs)
                    } else if (sleepMs < -2000) {
                        basePtsUs = ptsUs
                        baseWallClockMs = SystemClock.elapsedRealtime()
                    } else if (sleepMs < -120) {
                        // Late frame: skip karke audio ke saath sync me aao
                        lateFrames++
                        render = lateFrames % 6 == 0
                    }
                    if (sleepMs >= -120) lateFrames = 0

                    decoder.releaseOutputBuffer(outIndex, render)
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
            } ?: return

            extractor.selectTrack(audioTrackIndex)
            val format = extractor.getTrackFormat(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            decoder = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            fun createStereoTrack(rate: Int): AudioTrack {
                val minBuf = AudioTrack.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)
                return AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build().apply { play() }
            }

            audioTrack = createStereoTrack(sampleRate)
            val bufferInfo = MediaCodec.BufferInfo()
            var audioSeenGen = seekGen

            while (currentCoroutineContext().isActive) {
                val targetSeek = pendingSeekUs
                if (seekGen != audioSeenGen && targetSeek >= 0L) {
                    audioSeenGen = seekGen
                    extractor.seekTo(targetSeek, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    decoder.flush()
                    leftoverMonoPcm = ByteArray(0)
                    audioTrack?.pause()
                    audioTrack?.flush()
                    audioTrack?.play()
                    onAudioPacketReady(byteArrayOf(70)) // partner ko purani audio flush karne ka signal
                }

                if (!isPlaying) {
                    if (audioTrack?.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        audioTrack.pause()
                    }
                    delay(40)
                    continue
                } else if (audioTrack?.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    audioTrack?.play()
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
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val newFormat = decoder.outputFormat
                    sampleRate = newFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channelCount = newFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    audioTrack?.stop()
                    audioTrack?.release()
                    audioTrack = createStereoTrack(sampleRate)
                } else if (outIndex >= 0) {
                    val outBuffer: ByteBuffer = decoder.getOutputBuffer(outIndex)!!
                    val rawChunk = ByteArray(bufferInfo.size)
                    outBuffer.get(rawChunk)
                    outBuffer.clear()
                    decoder.releaseOutputBuffer(outIndex, false)

                    if (rawChunk.isNotEmpty()) {
                        val stereoChunk = normalizeToStereoPcm(rawChunk, channelCount)
                        // 1. Play locally on Host
                        audioTrack?.write(stereoChunk, 0, stereoChunk.size)
                        // 2. Downmix & resample to 24kHz 16-bit Mono PCM packets (960 bytes = 20ms) for Partner DataChannel
                        streamToPartnerDataChannel(stereoChunk, sampleRate)
                    }
                }
            }
        } catch (_: Exception) {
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

    private fun normalizeToStereoPcm(pcm: ByteArray, channels: Int): ByteArray {
        if (channels == 2) return pcm
        val shortBuf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val totalSamples = shortBuf.remaining()
        if (channels == 1) {
            val out = ByteArray(totalSamples * 4)
            val outBuf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (i in 0 until totalSamples) {
                val s = shortBuf.get(i)
                outBuf.put(s)
                outBuf.put(s)
            }
            return out
        }
        val frames = totalSamples / channels.coerceAtLeast(1)
        val out = ByteArray(frames * 4)
        val outBuf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        for (f in 0 until frames) {
            val base = f * channels
            outBuf.put(shortBuf.get(base))
            outBuf.put(shortBuf.get(base + 1))
        }
        return out
    }

    private fun streamToPartnerDataChannel(stereoPcm: ByteArray, srcRate: Int) {
        val inShorts = ByteBuffer.wrap(stereoPcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val inFrames = inShorts.remaining() / 2
        if (inFrames <= 0) return

        val dstRate = 24000
        val outFrames = ((inFrames.toLong() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val monoBytes = ByteArray(outFrames * 2)
        val outShorts = ByteBuffer.wrap(monoBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

        for (i in 0 until outFrames) {
            val srcIdx = ((i.toLong() * inFrames) / outFrames).toInt().coerceIn(0, inFrames - 1)
            val left = inShorts.get(srcIdx * 2).toInt()
            val right = inShorts.get(srcIdx * 2 + 1).toInt()
            val mixed = ((left + right) / 2).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            outShorts.put(mixed)
        }

        val combined = ByteArray(leftoverMonoPcm.size + monoBytes.size)
        System.arraycopy(leftoverMonoPcm, 0, combined, 0, leftoverMonoPcm.size)
        System.arraycopy(monoBytes, 0, combined, leftoverMonoPcm.size, monoBytes.size)

        // 20ms at 24kHz Mono 16-bit = 480 samples * 2 bytes = 960 bytes per packet
        val packetSize = 960
        var offset = 0
        while (offset + packetSize <= combined.size) {
            val packet = combined.copyOfRange(offset, offset + packetSize)
            onAudioPacketReady(packet)
            offset += packetSize
        }
        leftoverMonoPcm = combined.copyOfRange(offset, combined.size)
    }

    fun stop() {
        isPlaying = false
        videoJob?.cancel()
        audioJob?.cancel()
        // Decoder threads ke band hone ka wait, warna release ke baad crash hota hai
        runBlocking {
            withTimeoutOrNull(700) { listOfNotNull(videoJob, audioJob).joinAll() }
        }
        runCatching {
            surfaceTextureHelper.stopListening()
            capturerObserver.onCapturerStopped()
            outputSurface?.release()
            outputSurface = null
        }
    }
}
