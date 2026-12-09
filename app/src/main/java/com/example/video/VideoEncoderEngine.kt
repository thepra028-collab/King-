package com.example.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import android.view.Surface
import com.example.model.CameraMotion
import com.example.model.StoryboardDraft
import com.example.model.StoryboardScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos

private const val TAG = "VideoEncoderEngine"
private const val VIDEO_FPS = 24
private const val CROSSFADE_SECONDS = 0.35f

data class RenderResult(
    val videoFilePath: String,
    val thumbnailFilePath: String,
    val durationSeconds: Int,
    val hasAudio: Boolean
)

/**
 * Real on-device MP4 encoder using Android MediaCodec (H.264 InputSurface + AAC Audio) and
 * MediaMuxer. Encodes video and audio passes cleanly and muxes them without deadlocks.
 */
class VideoEncoderEngine(private val context: Context) {

    private val videosDir: File by lazy {
        File(context.filesDir, "videos").apply { mkdirs() }
    }
    private val thumbnailsDir: File by lazy {
        File(context.filesDir, "thumbnails").apply { mkdirs() }
    }

    suspend fun renderStoryboardToMp4(
        draft: StoryboardDraft,
        onProgress: (progress: Float, stage: String) -> Unit
    ): RenderResult = withContext(Dispatchers.Default) {
        val outputFile = File(videosDir, "cineforge_${UUID.randomUUID()}.mp4")
        val tempVideoFile = File(context.cacheDir, "tmp_v_${UUID.randomUUID()}.mp4")
        val tempAudioFile = File(context.cacheDir, "tmp_a_${UUID.randomUUID()}.mp4")

        try {
            onProgress(0.05f, "Preparing high-resolution scene frames…")
            val loadedBitmaps = loadSceneBitmaps(draft.scenes)
            val thumbnailFile = saveThumbnail(loadedBitmaps.firstOrNull())

            var pcmAudio: ShortArray? = null
            if (draft.includeVoiceover) {
                onProgress(0.12f, "Synthesizing AI voiceover track…")
                pcmAudio = TtsAudioSynthesizer(context).synthesizeNarrationTrack(
                    scenes = draft.scenes,
                    language = draft.language
                )
            }

            onProgress(0.22f, "Encoding H.264 video stream…")
            encodeVideoPassWithFallback(
                draft = draft,
                sceneBitmaps = loadedBitmaps,
                outputFile = tempVideoFile,
                onVideoProgress = { frac ->
                    onProgress(0.22f + frac * 0.58f, "Rendering frames (${(frac * 100).toInt()}%)…")
                }
            )

            loadedBitmaps.forEach { it?.recycle() }

            var hasAudioTrack = false
            if (pcmAudio != null && pcmAudio.isNotEmpty()) {
                onProgress(0.84f, "Encoding AAC audio track…")
                val audioOk = runCatching {
                    encodeAacAudioPass(pcmAudio, tempAudioFile)
                }.getOrElse {
                    Log.w(TAG, "Audio AAC pass skipped: ${it.localizedMessage}")
                    false
                }

                if (audioOk && tempAudioFile.exists() && tempAudioFile.length() > 0L) {
                    onProgress(0.92f, "Muxing video and audio into MP4…")
                    val muxed = runCatching {
                        muxVideoAndAudio(tempVideoFile, tempAudioFile, outputFile)
                    }.getOrElse {
                        Log.w(TAG, "Muxing audio failed, falling back to video-only: ${it.localizedMessage}")
                        false
                    }
                    hasAudioTrack = muxed
                }
            }

            if (!hasAudioTrack) {
                onProgress(0.94f, "Finalizing MP4 container…")
                tempVideoFile.copyTo(outputFile, overwrite = true)
            }

            onProgress(1.0f, "Export complete!")
            RenderResult(
                videoFilePath = outputFile.absolutePath,
                thumbnailFilePath = thumbnailFile.absolutePath,
                durationSeconds = draft.totalDurationSeconds,
                hasAudio = hasAudioTrack
            )
        } finally {
            runCatching { tempVideoFile.delete() }
            runCatching { tempAudioFile.delete() }
        }
    }

    private fun loadSceneBitmaps(scenes: List<StoryboardScene>): List<Bitmap?> {
        return scenes.map { scene ->
            val path = scene.frameImagePath
            if (!path.isNullOrBlank() && File(path).exists()) {
                BitmapFactory.decodeFile(path)
            } else {
                null
            }
        }
    }

    private fun saveThumbnail(firstBitmap: Bitmap?): File {
        val thumbFile = File(thumbnailsDir, "thumb_${UUID.randomUUID()}.jpg")
        if (firstBitmap != null) {
            FileOutputStream(thumbFile).use { out ->
                firstBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
        } else {
            val fallback = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
            fallback.eraseColor(Color.rgb(19, 23, 34))
            FileOutputStream(thumbFile).use { out ->
                fallback.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            fallback.recycle()
        }
        return thumbFile
    }

    private suspend fun encodeVideoPassWithFallback(
        draft: StoryboardDraft,
        sceneBitmaps: List<Bitmap?>,
        outputFile: File,
        onVideoProgress: (Float) -> Unit
    ) {
        val primaryW = draft.aspectRatio.width
        val primaryH = draft.aspectRatio.height
        val primaryOk = runCatching {
            encodeVideoPass(draft, sceneBitmaps, outputFile, primaryW, primaryH, 3_000_000, onVideoProgress)
        }
        if (primaryOk.isSuccess) return

        Log.w(TAG, "Primary ${primaryW}x${primaryH} encoder failed, trying fallback resolution", primaryOk.exceptionOrNull())
        val fallbackW = draft.aspectRatio.fallbackWidth
        val fallbackH = draft.aspectRatio.fallbackHeight
        encodeVideoPass(draft, sceneBitmaps, outputFile, fallbackW, fallbackH, 1_800_000, onVideoProgress)
    }

    private suspend fun encodeVideoPass(
        draft: StoryboardDraft,
        sceneBitmaps: List<Bitmap?>,
        outputFile: File,
        width: Int,
        height: Int,
        bitrate: Int,
        onVideoProgress: (Float) -> Unit
    ) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
            }
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var inputSurface: Surface? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()
            var emittedFrames = 0L
            val frameDurationUs = 1_000_000L / VIDEO_FPS

            val totalFrames = draft.scenes.sumOf { it.durationSeconds * VIDEO_FPS }
            val crossfadeFrames = (CROSSFADE_SECONDS * VIDEO_FPS).toInt().coerceAtLeast(1)

            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, height * 0.55f, 0f, height.toFloat(),
                    intArrayOf(Color.TRANSPARENT, Color.argb(185, 8, 10, 16)),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            val captionBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(190, 11, 13, 20)
            }
            val captionTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (minOf(width, height) * 0.044f).coerceAtLeast(24f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                setShadowLayer(4f, 0f, 2f, Color.BLACK)
            }

            var renderedFrameCount = 0

            for (sceneIdx in draft.scenes.indices) {
                val scene = draft.scenes[sceneIdx]
                val sceneFrames = (scene.durationSeconds * VIDEO_FPS).coerceAtLeast(1)
                val currentBitmap = sceneBitmaps.getOrNull(sceneIdx)
                val nextBitmap = sceneBitmaps.getOrNull(sceneIdx + 1)

                for (localFrame in 0 until sceneFrames) {
                    coroutineContext.ensureActive()

                    val progressInScene = if (sceneFrames > 1) {
                        localFrame.toFloat() / (sceneFrames - 1)
                    } else {
                        0f
                    }
                    // Smooth ease-in-out
                    val easedProgress = (0.5f - 0.5f * cos(progressInScene * PI)).toFloat()

                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        canvas.drawColor(Color.rgb(11, 13, 20))
                        if (currentBitmap != null) {
                            drawSceneWithMotion(
                                canvas = canvas,
                                bitmap = currentBitmap,
                                width = width,
                                height = height,
                                motion = if (draft.includeMotion) scene.cameraMotion else CameraMotion.ZOOM_IN,
                                progress = if (draft.includeMotion) easedProgress else 0f,
                                alpha = 255
                            )
                        }

                        // Crossfade into next scene near the end
                        val framesRemaining = sceneFrames - localFrame
                        if (nextBitmap != null && framesRemaining <= crossfadeFrames) {
                            val blend = 1f - (framesRemaining.toFloat() / crossfadeFrames)
                            drawSceneWithMotion(
                                canvas = canvas,
                                bitmap = nextBitmap,
                                width = width,
                                height = height,
                                motion = draft.scenes[sceneIdx + 1].cameraMotion,
                                progress = 0f,
                                alpha = (blend * 255).toInt().coerceIn(0, 255)
                            )
                        }

                        // Subtle bottom cinema gradient
                        canvas.drawRect(0f, height * 0.55f, width.toFloat(), height.toFloat(), vignettePaint)

                        // Burned-in captions
                        if (draft.includeCaptions && scene.caption.isNotBlank()) {
                            drawCaptionPill(
                                canvas = canvas,
                                text = scene.caption,
                                width = width,
                                height = height,
                                bgPaint = captionBgPaint,
                                textPaint = captionTextPaint
                            )
                        }
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }

                    // Guarantee strictly increasing Surface nanoTime deltas for MediaCodec
                    Thread.sleep(2L)

                    val drainResult = drainEncoder(
                        encoder = encoder,
                        muxer = muxer,
                        bufferInfo = bufferInfo,
                        trackIndex = trackIndex,
                        muxerStarted = muxerStarted,
                        endOfStream = false,
                        emittedFrames = emittedFrames,
                        frameDurationUs = frameDurationUs
                    )
                    trackIndex = drainResult.trackIndex
                    muxerStarted = drainResult.muxerStarted
                    emittedFrames = drainResult.emittedFrames

                    renderedFrameCount++
                    if (renderedFrameCount % 6 == 0 || renderedFrameCount == totalFrames) {
                        onVideoProgress(renderedFrameCount.toFloat() / totalFrames.coerceAtLeast(1))
                    }
                }
            }

            encoder.signalEndOfInputStream()
            val finalDrain = drainEncoder(
                encoder = encoder,
                muxer = muxer,
                bufferInfo = bufferInfo,
                trackIndex = trackIndex,
                muxerStarted = muxerStarted,
                endOfStream = true,
                emittedFrames = emittedFrames,
                frameDurationUs = frameDurationUs
            )
            muxerStarted = finalDrain.muxerStarted
        } finally {
            runCatching { inputSurface?.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun drawSceneWithMotion(
        canvas: Canvas,
        bitmap: Bitmap,
        width: Int,
        height: Int,
        motion: CameraMotion,
        progress: Float,
        alpha: Int
    ) {
        val bw = bitmap.width.toFloat().coerceAtLeast(1f)
        val bh = bitmap.height.toFloat().coerceAtLeast(1f)
        val baseScale = maxOf(width / bw, height / bh)

        val zoom: Float
        val panX: Float
        val panY: Float

        when (motion) {
            CameraMotion.ZOOM_IN -> {
                zoom = 1.0f + 0.12f * progress
                panX = 0f
                panY = 0f
            }
            CameraMotion.ZOOM_OUT -> {
                zoom = 1.12f - 0.12f * progress
                panX = 0f
                panY = 0f
            }
            CameraMotion.PAN_LEFT -> {
                zoom = 1.10f
                panX = width * (0.04f - 0.08f * progress)
                panY = 0f
            }
            CameraMotion.PAN_RIGHT -> {
                zoom = 1.10f
                panX = width * (-0.04f + 0.08f * progress)
                panY = 0f
            }
            CameraMotion.KEN_BURNS -> {
                zoom = 1.04f + 0.10f * progress
                panX = width * (-0.025f + 0.05f * progress)
                panY = height * (0.015f - 0.03f * progress)
            }
        }

        val scale = baseScale * zoom
        val dx = (width - bw * scale) / 2f + panX
        val dy = (height - bh * scale) / 2f + panY

        val matrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate(dx, dy)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = alpha
        }
        canvas.drawBitmap(bitmap, matrix, paint)
    }

    @Suppress("DEPRECATION")
    private fun drawCaptionPill(
        canvas: Canvas,
        text: String,
        width: Int,
        height: Int,
        bgPaint: Paint,
        textPaint: TextPaint
    ) {
        val maxTextWidth = (width * 0.82f).toInt().coerceAtLeast(120)
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, textPaint, maxTextWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .build()

        val padX = width * 0.04f
        val padY = height * 0.018f
        val contentWidth = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: maxTextWidth.toFloat()
        val boxWidth = (contentWidth + padX * 2).coerceAtMost(width * 0.9f)
        val boxHeight = layout.height + padY * 2
        val left = (width - boxWidth) / 2f
        val bottom = height * 0.90f
        val top = bottom - boxHeight

        val rect = RectF(left, top, left + boxWidth, bottom)
        canvas.drawRoundRect(rect, 22f, 22f, bgPaint)

        canvas.save()
        canvas.translate((width - maxTextWidth) / 2f, top + padY)
        layout.draw(canvas)
        canvas.restore()
    }

    private data class DrainResult(
        val trackIndex: Int,
        val muxerStarted: Boolean,
        val emittedFrames: Long
    )

    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        trackIndex: Int,
        muxerStarted: Boolean,
        endOfStream: Boolean,
        emittedFrames: Long,
        frameDurationUs: Long
    ): DrainResult {
        var currentTrack = trackIndex
        var started = muxerStarted
        var frameCount = emittedFrames
        val timeoutUs = if (endOfStream) 10_000L else 0L

        while (true) {
            val outIndex = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!started) {
                        currentTrack = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        started = true
                    }
                }
                outIndex >= 0 -> {
                    val encodedData = encoder.getOutputBuffer(outIndex)
                    if (encodedData != null) {
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                            bufferInfo.size = 0
                        }
                        if (bufferInfo.size > 0 && started && currentTrack >= 0) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            bufferInfo.presentationTimeUs = frameCount * frameDurationUs
                            frameCount++
                            muxer.writeSampleData(currentTrack, encodedData, bufferInfo)
                        }
                    }
                    encoder.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
        return DrainResult(currentTrack, started, frameCount)
    }

    private fun encodeAacAudioPass(pcmSamples: ShortArray, outputAudioFile: File): Boolean {
        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            TARGET_SAMPLE_RATE,
            1
        ).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            muxer = MediaMuxer(outputAudioFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val bufferInfo = MediaCodec.BufferInfo()
            var trackIndex = -1
            var sampleOffset = 0
            var inputDone = false
            var outputDone = false
            val chunkSamples = 1024

            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = encoder.dequeueInputBuffer(10_000L)
                    if (inIndex >= 0) {
                        val inBuf = encoder.getInputBuffer(inIndex)!!
                        inBuf.clear()
                        if (sampleOffset >= pcmSamples.size) {
                            val ptsUs = (sampleOffset.toLong() * 1_000_000L) / TARGET_SAMPLE_RATE
                            encoder.queueInputBuffer(inIndex, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val count = minOf(chunkSamples, pcmSamples.size - sampleOffset, inBuf.remaining() / 2)
                            for (i in 0 until count) {
                                val s = pcmSamples[sampleOffset + i]
                                inBuf.put((s.toInt() and 0xFF).toByte())
                                inBuf.put(((s.toInt() shr 8) and 0xFF).toByte())
                            }
                            val ptsUs = (sampleOffset.toLong() * 1_000_000L) / TARGET_SAMPLE_RATE
                            encoder.queueInputBuffer(inIndex, 0, count * 2, ptsUs, 0)
                            sampleOffset += count
                        }
                    }
                }

                val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIndex >= 0 -> {
                        val outBuf = encoder.getOutputBuffer(outIndex)
                        if (outBuf != null) {
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size > 0 && muxerStarted && trackIndex >= 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                            }
                        }
                        encoder.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            return muxerStarted
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun muxVideoAndAudio(videoFile: File, audioFile: File, outputFile: File): Boolean {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val vSrcTrack = (0 until videoExtractor.trackCount).firstOrNull {
                videoExtractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return false
            val aSrcTrack = (0 until audioExtractor.trackCount).firstOrNull {
                audioExtractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return false

            videoExtractor.selectTrack(vSrcTrack)
            audioExtractor.selectTrack(aSrcTrack)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val vDstTrack = muxer.addTrack(videoExtractor.getTrackFormat(vSrcTrack))
            val aDstTrack = muxer.addTrack(audioExtractor.getTrackFormat(aSrcTrack))
            muxer.start()
            muxerStarted = true

            val buffer = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()

            while (true) {
                val sampleSize = videoExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = videoExtractor.sampleTime
                info.flags = videoExtractor.sampleFlags
                muxer.writeSampleData(vDstTrack, buffer, info)
                videoExtractor.advance()
            }

            while (true) {
                val sampleSize = audioExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = audioExtractor.sampleTime
                info.flags = audioExtractor.sampleFlags
                muxer.writeSampleData(aDstTrack, buffer, info)
                audioExtractor.advance()
            }
            return true
        } finally {
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }
}
