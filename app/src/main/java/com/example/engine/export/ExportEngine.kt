package com.example.engine.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.domain.model.AnimationProject
import com.example.domain.model.ExportFormat
import com.example.domain.model.TrackType
import com.example.engine.animation.TimeLapseRecorder
import com.example.engine.bitmap.BitmapLayerStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Hardware-accelerated & pure-Kotlin Multi-Format Export Engine:
 * - Video (MP4 H.264 + AAC Audio via Android MediaCodec + MediaMuxer with exact FPS timestamps)
 * - Animated GIF (Built-in GIF89a LZW encoder)
 * - PNG Sequence (ZIP)
 * - Layers as PNG (ZIP)
 * - Time-Lapse (MP4)
 * Plus zero-permission MediaStore Downloads save & FileProvider native Share Intent.
 */
class ExportEngine(private val context: Context) {

    data class ExportOutput(
        val file: File,
        val mimeType: String,
        val formattedSize: String
    )

    private val exportsDir: File
        get() = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }

    suspend fun exportProject(
        format: ExportFormat,
        project: AnimationProject,
        bitmapStore: BitmapLayerStore,
        timeLapseRecorder: TimeLapseRecorder,
        activeFrameIndex: Int,
        selectedTrackId: String?,
        onProgress: (Float) -> Unit
    ): ExportOutput = withContext(Dispatchers.IO) {
        val safeTitle = project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24)
        val outFile = File(exportsDir, "${safeTitle}_${System.currentTimeMillis() % 100000}.${format.extension}")

        when (format) {
            ExportFormat.MP4_VIDEO -> {
                val frameCount = (project.outFrame - project.inFrame + 1).coerceIn(1, project.durationFrames)
                val activeAudioPath = project.tracks
                    .firstOrNull { it.type == TrackType.AUDIO && !it.isMuted }
                    ?.audioClips
                    ?.firstOrNull()
                    ?.sourceUri
                    ?.takeIf { !it.startsWith("bundled://") && File(it).exists() }

                encodeMp4WithOptionalAudio(
                    outFile = outFile,
                    width = makeEven(project.resolution.widthPx.coerceAtMost(1280)),
                    height = makeEven(project.resolution.heightPx.coerceAtMost(720)),
                    fps = project.fps,
                    totalFrames = frameCount,
                    audioFilePath = activeAudioPath,
                    audioStartOffsetUs = ((project.inFrame.toLong() * 1_000_000L) / project.fps.coerceAtLeast(1)),
                    frameProvider = { idx ->
                        bitmapStore.compositeStage(
                            project = project,
                            frameTime = (project.inFrame + idx).toFloat(),
                            selectedTrackId = selectedTrackId,
                            includeOnionSkin = false
                        )
                    },
                    onProgress = onProgress
                )
            }

            ExportFormat.TIMELAPSE_MP4 -> {
                val snaps = timeLapseRecorder.allSnapshots().ifEmpty {
                    listOf(
                        bitmapStore.compositeStage(project, activeFrameIndex.toFloat(), selectedTrackId, false)
                    )
                }
                val first = snaps.first()
                encodeMp4WithOptionalAudio(
                    outFile = outFile,
                    width = makeEven(first.width),
                    height = makeEven(first.height),
                    fps = 12,
                    totalFrames = snaps.size,
                    audioFilePath = null,
                    audioStartOffsetUs = 0L,
                    frameProvider = { idx -> snaps[idx].copy(Bitmap.Config.ARGB_8888, false) },
                    onProgress = onProgress
                )
            }

            ExportFormat.ANIMATED_GIF -> {
                val frameCount = (project.outFrame - project.inFrame + 1).coerceIn(1, project.durationFrames)
                encodeAnimatedGif(
                    outFile = outFile,
                    project = project,
                    bitmapStore = bitmapStore,
                    selectedTrackId = selectedTrackId,
                    startFrame = project.inFrame,
                    frameCount = frameCount,
                    onProgress = onProgress
                )
            }

            ExportFormat.PNG_SEQUENCE_ZIP -> {
                val frameCount = (project.outFrame - project.inFrame + 1).coerceIn(1, project.durationFrames)
                ZipOutputStream(FileOutputStream(outFile)).use { zos ->
                    for (i in 0 until frameCount) {
                        val bmp = bitmapStore.compositeStage(
                            project = project,
                            frameTime = (project.inFrame + i).toFloat(),
                            selectedTrackId = selectedTrackId,
                            includeOnionSkin = false
                        )
                        zos.putNextEntry(ZipEntry("frame_%04d.png".format(i + 1)))
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, zos)
                        zos.closeEntry()
                        bmp.recycle()
                        onProgress((i + 1).toFloat() / frameCount)
                    }
                }
            }

            ExportFormat.LAYERS_PNG_ZIP -> {
                val track = project.tracks.firstOrNull { it.id == selectedTrackId }
                    ?: project.tracks.firstOrNull { it.type == TrackType.DRAWING }
                val cel = track?.frameAt(activeFrameIndex) ?: track?.frames?.firstOrNull()
                val layers = cel?.layers ?: emptyList()
                ZipOutputStream(FileOutputStream(outFile)).use { zos ->
                    if (layers.isEmpty() || cel == null) {
                        val fallback = bitmapStore.compositeStage(project, activeFrameIndex.toFloat(), selectedTrackId, false)
                        zos.putNextEntry(ZipEntry("01_Composite.png"))
                        fallback.compress(Bitmap.CompressFormat.PNG, 100, zos)
                        zos.closeEntry()
                        fallback.recycle()
                        onProgress(1f)
                    } else {
                        layers.forEachIndexed { idx, layer ->
                            val existing = bitmapStore.getExisting(cel.id, layer.id)
                            val bmp = existing ?: Bitmap.createBitmap(
                                project.resolution.widthPx,
                                project.resolution.heightPx,
                                Bitmap.Config.ARGB_8888
                            )
                            val cleanName = layer.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                            zos.putNextEntry(ZipEntry("%02d_%s.png".format(idx + 1, cleanName)))
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, zos)
                            zos.closeEntry()
                            if (existing == null) bmp.recycle()
                            onProgress((idx + 1).toFloat() / layers.size.coerceAtLeast(1))
                        }
                    }
                }
            }
        }

        ExportOutput(
            file = outFile,
            mimeType = format.mimeType,
            formattedSize = formatBytes(outFile.length())
        )
    }

    /**
     * Hardware H.264 MP4 encoder with deterministic frame presentation timestamps (exact project FPS)
     * plus optional synchronized AAC audio track muxing (direct AAC passthrough or PCM/MP3 -> AAC transcode).
     */
    private fun encodeMp4WithOptionalAudio(
        outFile: File,
        width: Int,
        height: Int,
        fps: Int,
        totalFrames: Int,
        audioFilePath: String?,
        audioStartOffsetUs: Long,
        frameProvider: (Int) -> Bitmap,
        onProgress: (Float) -> Unit
    ) {
        val safeFps = fps.coerceIn(1, 60)
        val frameDurationUs = 1_000_000L / safeFps
        val totalDurationUs = totalFrames.toLong() * frameDurationUs

        // If an audio file is attached, first encode video to a temp MP4, then mux video + AAC audio cleanly
        val videoOnlyFile = if (audioFilePath != null) {
            File(exportsDir, "tmp_vid_${System.currentTimeMillis() % 100000}.mp4")
        } else {
            outFile
        }

        encodeH264VideoOnly(
            outFile = videoOnlyFile,
            width = width,
            height = height,
            fps = safeFps,
            totalFrames = totalFrames,
            frameDurationUs = frameDurationUs,
            frameProvider = frameProvider,
            onProgress = { p -> onProgress(if (audioFilePath != null) p * 0.82f else p) }
        )

        if (audioFilePath != null) {
            val muxed = runCatching {
                muxVideoAndAudioToMp4(
                    videoFile = videoOnlyFile,
                    audioFilePath = audioFilePath,
                    outFile = outFile,
                    audioStartOffsetUs = audioStartOffsetUs,
                    maxDurationUs = totalDurationUs
                )
            }.getOrDefault(false)

            if (!muxed || !outFile.exists() || outFile.length() == 0L) {
                videoOnlyFile.copyTo(outFile, overwrite = true)
            }
            runCatching { videoOnlyFile.delete() }
            onProgress(1f)
        }
    }

    private fun encodeH264VideoOnly(
        outFile: File,
        width: Int,
        height: Int,
        fps: Int,
        totalFrames: Int,
        frameDurationUs: Long,
        frameProvider: (Int) -> Bitmap,
        onProgress: (Float) -> Unit
    ) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = codec.createInputSurface()
        codec.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
        var writtenFrameCount = 0L

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) codec.signalEndOfInputStream()
            while (true) {
                val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    outIndex >= 0 -> {
                        val encoded = codec.getOutputBuffer(outIndex)
                        val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (encoded != null && bufferInfo.size > 0 && muxerStarted && !isConfig) {
                            encoded.position(bufferInfo.offset)
                            encoded.limit(bufferInfo.offset + bufferInfo.size)
                            // Stamp exact deterministic frame PTS so video plays at exact project FPS
                            val stamped = MediaCodec.BufferInfo().apply {
                                set(bufferInfo.offset, bufferInfo.size, writtenFrameCount * frameDurationUs, bufferInfo.flags)
                            }
                            muxer.writeSampleData(trackIndex, encoded, stamped)
                            writtenFrameCount++
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }
        }

        try {
            for (i in 0 until totalFrames) {
                val bmp = frameProvider(i)
                val canvas: Canvas = inputSurface.lockCanvas(null)
                try {
                    canvas.drawColor(Color.BLACK)
                    canvas.drawBitmap(bmp, null, Rect(0, 0, width, height), null)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                bmp.recycle()
                drainEncoder(endOfStream = false)
                onProgress((i + 1).toFloat() / totalFrames)
            }
            drainEncoder(endOfStream = true)
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { inputSurface.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    /**
     * Muxes H.264 [videoFile] + [audioFilePath] (passthrough AAC or transcoded WAV/MP3 -> AAC) into [outFile].
     */
    private fun muxVideoAndAudioToMp4(
        videoFile: File,
        audioFilePath: String,
        outFile: File,
        audioStartOffsetUs: Long,
        maxDurationUs: Long
    ): Boolean {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var tempAacFile: File? = null

        return try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            var vTrack = -1
            var vFormat: MediaFormat? = null
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                if ((fmt.getString(MediaFormat.KEY_MIME) ?: "").startsWith("video/")) {
                    vTrack = i; vFormat = fmt; break
                }
            }
            if (vTrack < 0 || vFormat == null) return false

            // Prepare MP4-compatible AAC audio source (passthrough if already AAC, else transcode to AAC)
            val usableAudioPath = if (isAlreadyAacMp4(audioFilePath)) {
                audioFilePath
            } else {
                tempAacFile = File(exportsDir, "tmp_aud_${System.currentTimeMillis() % 100000}.m4a")
                if (transcodeAudioToAacM4a(audioFilePath, tempAacFile!!, audioStartOffsetUs, maxDurationUs)) {
                    tempAacFile!!.absolutePath
                } else {
                    null
                }
            } ?: return false

            audioExtractor.setDataSource(usableAudioPath)
            var aTrack = -1
            var aFormat: MediaFormat? = null
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                if ((fmt.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                    aTrack = i; aFormat = fmt; break
                }
            }
            if (aTrack < 0 || aFormat == null) return false

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxVideoTrack = muxer.addTrack(vFormat)
            val muxAudioTrack = muxer.addTrack(aFormat)
            muxer.start()
            muxerStarted = true

            val buf = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()

            // Copy all video samples
            videoExtractor.selectTrack(vTrack)
            while (true) {
                val size = videoExtractor.readSampleData(buf, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = videoExtractor.sampleTime.coerceAtLeast(0L)
                info.flags = videoExtractor.sampleFlags
                muxer.writeSampleData(muxVideoTrack, buf, info)
                videoExtractor.advance()
            }

            // Copy audio samples trimmed cleanly to video duration
            audioExtractor.selectTrack(aTrack)
            if (usableAudioPath == audioFilePath && audioStartOffsetUs > 0L) {
                audioExtractor.seekTo(audioStartOffsetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }
            val baseAudioPts = if (usableAudioPath == audioFilePath) audioStartOffsetUs else 0L
            while (true) {
                val size = audioExtractor.readSampleData(buf, 0)
                if (size < 0) break
                val rawPts = audioExtractor.sampleTime
                if (rawPts < 0L) break
                val shiftedPts = (rawPts - baseAudioPts).coerceAtLeast(0L)
                if (shiftedPts > maxDurationUs) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = shiftedPts
                info.flags = audioExtractor.sampleFlags
                muxer.writeSampleData(muxAudioTrack, buf, info)
                audioExtractor.advance()
            }
            true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { tempAacFile?.delete() }
        }
    }

    private fun isAlreadyAacMp4(path: String): Boolean {
        val ext = MediaExtractor()
        return try {
            ext.setDataSource(path)
            (0 until ext.trackCount).any { idx ->
                ext.getTrackFormat(idx).getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_AAC
            }
        } catch (_: Throwable) {
            false
        } finally {
            ext.release()
        }
    }

    /**
     * Decodes WAV/MP3/OGG audio into PCM and encodes to AAC inside an M4A container for MediaMuxer.
     */
    private fun transcodeAudioToAacM4a(
        inputPath: String,
        outM4aFile: File,
        startOffsetUs: Long,
        maxDurationUs: Long
    ): Boolean {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        return try {
            extractor.setDataSource(inputPath)
            var aIdx = -1
            var inFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                if ((fmt.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                    aIdx = i; inFormat = fmt; break
                }
            }
            if (aIdx < 0 || inFormat == null) return false

            val inMime = inFormat.getString(MediaFormat.KEY_MIME) ?: return false
            val sampleRate = inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channelCount = inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)

            extractor.selectTrack(aIdx)
            if (startOffsetUs > 0L) extractor.seekTo(startOffsetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            // Collect raw 16-bit PCM bytes (fast path for raw audio/raw or MediaCodec decode)
            val pcmOut = java.io.ByteArrayOutputStream()
            val maxPcmBytes = ((maxDurationUs / 1_000_000.0) * sampleRate * channelCount * 2).toInt().coerceAtLeast(4096)

            if (inMime == MediaFormat.MIMETYPE_AUDIO_RAW) {
                val tmp = ByteBuffer.allocate(32 * 1024)
                val arr = ByteArray(32 * 1024)
                while (pcmOut.size() < maxPcmBytes) {
                    val sz = extractor.readSampleData(tmp, 0)
                    if (sz < 0) break
                    tmp.position(0)
                    tmp.get(arr, 0, sz)
                    pcmOut.write(arr, 0, sz)
                    extractor.advance()
                }
            } else {
                decoder = MediaCodec.createDecoderByType(inMime).apply {
                    configure(inFormat, null, null, 0)
                    start()
                }
                val decInfo = MediaCodec.BufferInfo()
                var inDone = false
                while (pcmOut.size() < maxPcmBytes) {
                    if (!inDone) {
                        val ii = decoder.dequeueInputBuffer(8_000L)
                        if (ii >= 0) {
                            val ib = decoder.getInputBuffer(ii)!!
                            val sz = extractor.readSampleData(ib, 0)
                            if (sz < 0) {
                                decoder.queueInputBuffer(ii, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inDone = true
                            } else {
                                decoder.queueInputBuffer(ii, 0, sz, extractor.sampleTime.coerceAtLeast(0L), 0)
                                extractor.advance()
                            }
                        }
                    }
                    val oi = decoder.dequeueOutputBuffer(decInfo, 8_000L)
                    if (oi >= 0) {
                        val ob = decoder.getOutputBuffer(oi)
                        if (ob != null && decInfo.size > 0) {
                            val chunk = ByteArray(decInfo.size)
                            ob.position(decInfo.offset)
                            ob.get(chunk)
                            pcmOut.write(chunk)
                        }
                        decoder.releaseOutputBuffer(oi, false)
                        if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    } else if (oi == MediaCodec.INFO_TRY_AGAIN_LATER && inDone) {
                        break
                    }
                }
            }

            val pcmBytes = pcmOut.toByteArray()
            if (pcmBytes.isEmpty()) return false

            val encFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            muxer = MediaMuxer(outM4aFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var outTrack = -1
            val encInfo = MediaCodec.BufferInfo()
            var offset = 0
            var totalSamplesFed = 0L
            var eosSent = false
            val bytesPerSampleFrame = channelCount * 2

            while (true) {
                if (!eosSent) {
                    val ii = encoder.dequeueInputBuffer(8_000L)
                    if (ii >= 0) {
                        val ib = encoder.getInputBuffer(ii)!!
                        ib.clear()
                        val remaining = pcmBytes.size - offset
                        if (remaining <= 0) {
                            val pts = (totalSamplesFed * 1_000_000L) / sampleRate
                            encoder.queueInputBuffer(ii, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eosSent = true
                        } else {
                            val toCopy = minOf(remaining, ib.capacity())
                            ib.put(pcmBytes, offset, toCopy)
                            val pts = (totalSamplesFed * 1_000_000L) / sampleRate
                            encoder.queueInputBuffer(ii, 0, toCopy, pts, 0)
                            offset += toCopy
                            totalSamplesFed += toCopy / bytesPerSampleFrame
                        }
                    }
                }
                val oi = encoder.dequeueOutputBuffer(encInfo, 8_000L)
                when {
                    oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        outTrack = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    oi >= 0 -> {
                        val ob = encoder.getOutputBuffer(oi)
                        val isConfig = (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (ob != null && encInfo.size > 0 && muxerStarted && !isConfig) {
                            ob.position(encInfo.offset)
                            ob.limit(encInfo.offset + encInfo.size)
                            muxer.writeSampleData(outTrack, ob, encInfo)
                        }
                        encoder.releaseOutputBuffer(oi, false)
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                    oi == MediaCodec.INFO_TRY_AGAIN_LATER && eosSent -> break
                }
            }
            muxerStarted
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { decoder?.stop(); decoder?.release() }
            runCatching { encoder?.stop(); encoder?.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Built-in pure-Kotlin Animated GIF89a LZW encoder with 6x6x6 web-safe global color table.
     */
    private fun encodeAnimatedGif(
        outFile: File,
        project: AnimationProject,
        bitmapStore: BitmapLayerStore,
        selectedTrackId: String?,
        startFrame: Int,
        frameCount: Int,
        onProgress: (Float) -> Unit
    ) {
        val gifW = 360
        val gifH = (gifW / project.resolution.aspectRatio).toInt().coerceIn(180, 480)
        val delayCs = (100 / project.fps.coerceIn(1, 50)).coerceAtLeast(2)

        FileOutputStream(outFile).use { out ->
            out.write("GIF89a".toByteArray(Charsets.US_ASCII))
            writeLe16(out, gifW)
            writeLe16(out, gifH)
            out.write(0xF7) // Global Color Table flag + 8-bit (256 colors)
            out.write(0)
            out.write(0)

            for (r in 0..5) for (g in 0..5) for (b in 0..5) {
                out.write(r * 51); out.write(g * 51); out.write(b * 51)
            }
            for (i in 0 until 40) {
                val v = (i * 255) / 39
                out.write(v); out.write(v); out.write(v)
            }

            // Netscape 2.0 infinite loop application extension
            out.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
            out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            out.write(byteArrayOf(0x03, 0x01, 0x00, 0x00, 0x00))

            val px = IntArray(gifW * gifH)
            val indices = ByteArray(gifW * gifH)

            for (i in 0 until frameCount) {
                val full = bitmapStore.compositeStage(
                    project = project,
                    frameTime = (startFrame + i).toFloat(),
                    selectedTrackId = selectedTrackId,
                    includeOnionSkin = false
                )
                val scaled = Bitmap.createScaledBitmap(full, gifW, gifH, true)
                full.recycle()
                scaled.getPixels(px, 0, gifW, 0, 0, gifW, gifH)
                scaled.recycle()

                for (p in px.indices) {
                    val c = px[p]
                    val r = (Color.red(c) * 5 + 127) / 255
                    val g = (Color.green(c) * 5 + 127) / 255
                    val b = (Color.blue(c) * 5 + 127) / 255
                    indices[p] = (r * 36 + g * 6 + b).toByte()
                }

                // Graphics Control Extension
                out.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x04))
                writeLe16(out, delayCs)
                out.write(0)
                out.write(0)

                // Image Descriptor
                out.write(0x2C)
                writeLe16(out, 0); writeLe16(out, 0)
                writeLe16(out, gifW); writeLe16(out, gifH)
                out.write(0)

                // LZW Min Code Size = 8
                out.write(8)
                writeLzwData(out, indices, 8)
                out.write(0)
                onProgress((i + 1).toFloat() / frameCount)
            }

            out.write(0x3B)
        }
    }

    private fun writeLe16(out: FileOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }

    private fun makeEven(n: Int): Int = if (n % 2 == 0) n else (n - 1).coerceAtLeast(16)

    suspend fun saveToDownloads(file: File, mimeType: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/DreamsStudio")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext false
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                }
                true
            } else {
                val dst = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), file.name)
                file.copyTo(dst, overwrite = true)
                true
            }
        }.getOrDefault(false)
    }

    fun buildShareIntent(file: File, mimeType: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    companion object {
        fun formatBytes(bytes: Long): String = when {
            bytes >= 1024 * 1024 -> "%.2f MB".format(bytes / (1024f * 1024f))
            bytes >= 1024 -> "%.1f KB".format(bytes / 1024f)
            else -> "$bytes B"
        }

        internal fun writeLzwData(out: java.io.OutputStream, indices: ByteArray, minCodeSize: Int) {
            val clearCode = 1 shl minCodeSize
            val endCode = clearCode + 1
            var codeSize = minCodeSize + 1
            var nextCode = endCode + 1

            val dict = HashMap<Int, Int>(4096)
            val subBlock = ByteArray(256)
            var subPos = 0
            var bitBuf = 0
            var bitCount = 0

            fun flushSubBlock() {
                if (subPos > 0) {
                    out.write(subPos)
                    out.write(subBlock, 0, subPos)
                    subPos = 0
                }
            }

            fun emitCode(code: Int) {
                bitBuf = bitBuf or (code shl bitCount)
                bitCount += codeSize
                while (bitCount >= 8) {
                    subBlock[subPos++] = (bitBuf and 0xFF).toByte()
                    if (subPos == 255) flushSubBlock()
                    bitBuf = bitBuf ushr 8
                    bitCount -= 8
                }
            }

            emitCode(clearCode)
            var prefix = indices[0].toInt() and 0xFF
            for (i in 1 until indices.size) {
                val k = indices[i].toInt() and 0xFF
                val key = (prefix shl 8) or k
                val match = dict[key]
                if (match != null) {
                    prefix = match
                } else {
                    emitCode(prefix)
                    if (nextCode < 4096) {
                        dict[key] = nextCode++
                        if (nextCode > (1 shl codeSize) && codeSize < 12) codeSize++
                    } else {
                        emitCode(clearCode)
                        dict.clear()
                        codeSize = minCodeSize + 1
                        nextCode = endCode + 1
                    }
                    prefix = k
                }
            }
            emitCode(prefix)
            emitCode(endCode)
            if (bitCount > 0) {
                subBlock[subPos++] = (bitBuf and 0xFF).toByte()
            }
            flushSubBlock()
        }
    }
}
