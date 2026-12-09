package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.model.AspectRatioOption
import com.example.model.CameraMotion
import com.example.model.StoryboardDraft
import com.example.model.StoryboardScene
import com.example.model.VideoStyle
import com.example.model.VoiceLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Placeholder implementation used when Firebase AI Logic is not provisioned.
 * Returns clearly labeled sample storyboards and artistic sample scene frames so
 * the full MP4 rendering, playback, and export pipeline works end-to-end.
 */
class SampleAiVideoRepository(
    private val context: Context
) : AiVideoRepository {

    override val isLiveAiEnabled: Boolean = false

    private val framesDir: File by lazy {
        File(context.filesDir, "frames").apply { mkdirs() }
    }

    override suspend fun generateStoryboard(
        prompt: String,
        style: VideoStyle,
        aspectRatio: AspectRatioOption,
        sceneCount: Int,
        language: VoiceLanguage,
        includeVoiceover: Boolean,
        includeCaptions: Boolean,
        includeMotion: Boolean
    ): StoryboardDraft = withContext(Dispatchers.IO) {
        delay(650L)

        val cleanPrompt = prompt.trim().ifEmpty { "Mystic horizon at golden hour" }
        val shortTopic = cleanPrompt.split(Regex("\\s+")).take(5).joinToString(" ")
        val motions = CameraMotion.entries

        val scenes = (0 until sceneCount).map { index ->
            val beatLabel = when (index) {
                0 -> "Opening Hook"
                sceneCount - 1 -> "Epic Finale"
                else -> "Rising Beat ${index + 1}"
            }
            val narration = buildSampleNarration(
                topic = shortTopic,
                index = index,
                total = sceneCount,
                language = language,
                style = style
            )
            val caption = buildSampleCaption(
                topic = shortTopic,
                index = index,
                total = sceneCount,
                language = language
            )
            val visualPrompt = "[Sample AI] ${style.displayName} shot ($beatLabel): $cleanPrompt, dramatic lighting, scene ${index + 1}"
            val framePath = renderSampleSceneFrame(
                scenePrompt = cleanPrompt,
                style = style,
                aspectRatio = aspectRatio,
                sceneIndex = index
            )
            StoryboardScene(
                id = UUID.randomUUID().toString(),
                index = index,
                visualPrompt = visualPrompt,
                narration = narration,
                caption = caption,
                durationSeconds = 4,
                cameraMotion = motions[index % motions.size],
                frameImagePath = framePath,
                isSampleVisual = true
            )
        }

        StoryboardDraft(
            title = "[Sample AI] ${shortTopic.replaceFirstChar { it.uppercase() }}",
            prompt = cleanPrompt,
            style = style,
            aspectRatio = aspectRatio,
            language = language,
            includeVoiceover = includeVoiceover,
            includeCaptions = includeCaptions,
            includeMotion = includeMotion,
            isSampleAi = true,
            scenes = scenes
        )
    }

    override suspend fun generateSceneVisual(
        scenePrompt: String,
        style: VideoStyle,
        aspectRatio: AspectRatioOption,
        sceneIndex: Int
    ): String = withContext(Dispatchers.IO) {
        delay(350L)
        renderSampleSceneFrame(
            scenePrompt = scenePrompt,
            style = style,
            aspectRatio = aspectRatio,
            sceneIndex = sceneIndex,
            seedOffset = System.currentTimeMillis().toInt()
        )
    }

    private fun buildSampleNarration(
        topic: String,
        index: Int,
        total: Int,
        language: VoiceLanguage,
        style: VideoStyle
    ): String {
        return if (language == VoiceLanguage.HINDI) {
            when (index) {
                0 -> "Sample AI Kahani: $topic ki shuruat ek nayi roshni ke saath hoti hai."
                total - 1 -> "Sample AI Finale: Yahi hai $topic ka sabse yaadgar aur shandaar mod."
                else -> "Scene ${index + 1}: ${style.displayName} andaaz mein $topic ka safar aage badhta hai."
            }
        } else {
            when (index) {
                0 -> "Sample AI opening: Every great story begins with a spark — $topic."
                total - 1 -> "Sample AI finale: As light settles over the horizon, $topic reaches its unforgettable peak."
                else -> "Sample AI beat ${index + 1}: In ${style.displayName.lowercase()} motion, the world of $topic unfolds."
            }
        }
    }

    private fun buildSampleCaption(
        topic: String,
        index: Int,
        total: Int,
        language: VoiceLanguage
    ): String {
        val clipped = topic.take(36)
        return if (language == VoiceLanguage.HINDI) {
            when (index) {
                0 -> "शुरुआत • $clipped"
                total - 1 -> "चरम दृश्य • $clipped"
                else -> "दृश्य ${index + 1} • $clipped"
            }
        } else {
            when (index) {
                0 -> "ACT I • $clipped"
                total - 1 -> "FINALE • $clipped"
                else -> "SCENE ${index + 1} • $clipped"
            }
        }
    }

    private fun renderSampleSceneFrame(
        scenePrompt: String,
        style: VideoStyle,
        aspectRatio: AspectRatioOption,
        sceneIndex: Int,
        seedOffset: Int = 0
    ): String {
        val w = aspectRatio.width
        val h = aspectRatio.height
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val seed = scenePrompt.hashCode() + sceneIndex * 977 + seedOffset
        val rng = Random(seed)

        val baseColor = style.primaryHex.toInt()
        val accentColor = style.secondaryHex.toInt()
        val highlightColor = style.highlightHex.toInt()
        val deepColor = Color.rgb(
            (Color.red(baseColor) * 0.45f).toInt(),
            (Color.green(baseColor) * 0.45f).toInt(),
            (Color.blue(baseColor) * 0.55f).toInt()
        )

        // 1. Atmospheric multi-stop sky/backdrop gradient
        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w * 0.3f, h.toFloat(),
                intArrayOf(deepColor, baseColor, blendColors(baseColor, accentColor, 0.35f)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), skyPaint)

        // 2. Volumetric radial glow (sun / neon portal / moon)
        val orbX = w * (0.28f + rng.nextFloat() * 0.44f)
        val orbY = h * (0.22f + rng.nextFloat() * 0.28f)
        val orbRadius = minOf(w, h) * (0.22f + (sceneIndex % 3) * 0.05f)

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                orbX, orbY, orbRadius * 2.4f,
                intArrayOf(
                    withAlpha(highlightColor, 175),
                    withAlpha(accentColor, 85),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(orbX, orbY, orbRadius * 2.4f, glowPaint)

        val orbCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                orbX, orbY - orbRadius * 0.6f,
                orbX, orbY + orbRadius * 0.6f,
                highlightColor,
                accentColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(orbX, orbY, orbRadius * 0.52f, orbCorePaint)

        // 3. Stars / Bokeh light particles
        val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(42) { i ->
            val px = rng.nextFloat() * w
            val py = rng.nextFloat() * h * 0.72f
            val r = (1.5f + rng.nextFloat() * 4.5f) * (w / 720f)
            particlePaint.color = if (i % 3 == 0) {
                withAlpha(highlightColor, 150)
            } else {
                withAlpha(Color.WHITE, 90 + rng.nextInt(120))
            }
            canvas.drawCircle(px, py, r, particlePaint)
        }

        // 4. Layered horizon silhouettes (mountains / cyberpunk towers / mythic arches)
        val layerCount = 3
        for (layer in 0 until layerCount) {
            val depthRatio = (layer + 1f) / layerCount
            val baseHorizon = h * (0.54f + layer * 0.12f)
            val path = Path()
            path.moveTo(0f, h.toFloat())
            path.lineTo(0f, baseHorizon)

            if (style == VideoStyle.CYBERPUNK && layer == 1) {
                // Architectural skyline blocks
                val cols = 10
                val colW = w.toFloat() / cols
                for (c in 0 until cols) {
                    val towerH = (0.08f + rng.nextFloat() * 0.22f) * h
                    val topY = baseHorizon - towerH
                    path.lineTo(c * colW, topY)
                    path.lineTo((c + 0.85f) * colW, topY)
                    path.lineTo((c + 0.85f) * colW, baseHorizon)
                }
            } else {
                val steps = 12
                for (s in 1..steps) {
                    val x = (s.toFloat() / steps) * w
                    val wave = sin((s * 0.75 + sceneIndex * 1.1 + layer * 1.9)).toFloat() * h * (0.07f / depthRatio)
                    val ridge = (rng.nextFloat() - 0.5f) * h * 0.04f
                    path.lineTo(x, baseHorizon + wave + ridge)
                }
            }
            path.lineTo(w.toFloat(), h.toFloat())
            path.close()

            val ridgeColor = blendColors(
                deepColor,
                accentColor,
                0.08f * (layerCount - layer)
            )
            val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(ridgeColor, 215 + layer * 12)
                this.style = Paint.Style.FILL
            }
            canvas.drawPath(path, layerPaint)
        }

        // 4b. Stylized 3D Cartoon glossy spheres/clouds for CARTOON_3D
        if (style == VideoStyle.CARTOON_3D) {
            val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            repeat(4) { b ->
                val cx = w * (0.18f + ((sceneIndex + b) % 4) * 0.21f)
                val cy = h * (0.46f + (b % 2) * 0.14f)
                val br = minOf(w, h) * (0.075f + (b % 3) * 0.025f)
                bubblePaint.shader = RadialGradient(
                    cx - br * 0.35f,
                    cy - br * 0.35f,
                    br * 1.35f,
                    intArrayOf(Color.WHITE, highlightColor, accentColor),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(cx, cy, br, bubblePaint)
            }
        }

        // 5. Diagonal anamorphic flare streak
        val flarePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, orbY, w.toFloat(), orbY + h * 0.04f,
                intArrayOf(Color.TRANSPARENT, withAlpha(highlightColor, 70), Color.TRANSPARENT),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            strokeWidth = maxOf(6f, h * 0.012f)
        }
        canvas.drawLine(0f, orbY, w.toFloat(), orbY, flarePaint)

        // 6. Orbital geometric cinema rings for visual interest
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = 2.5f * (w / 720f)
            color = withAlpha(highlightColor, 75)
        }
        val ringR = orbRadius * 1.15f
        val arcRect = RectF(orbX - ringR, orbY - ringR, orbX + ringR, orbY + ringR)
        canvas.drawArc(arcRect, (sceneIndex * 45f), 220f, false, ringPaint)

        // 7. Subtle "SAMPLE AI FRAME" label badge in top-right corner
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(165, 11, 13, 20)
        }
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 183, 3)
            textSize = (minOf(w, h) * 0.026f).coerceAtLeast(18f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val label = "SAMPLE AI • SCENE ${sceneIndex + 1}"
        val textW = badgeTextPaint.measureText(label)
        val padH = badgeTextPaint.textSize * 0.9f
        val padV = badgeTextPaint.textSize * 0.55f
        val margin = minOf(w, h) * 0.035f
        val pillRect = RectF(
            w - margin - textW - padH * 2,
            margin,
            w - margin,
            margin + badgeTextPaint.textSize + padV * 2
        )
        canvas.drawRoundRect(pillRect, 14f, 14f, badgePaint)
        canvas.drawText(
            label,
            pillRect.left + padH,
            pillRect.top + padV + badgeTextPaint.textSize * 0.85f,
            badgeTextPaint
        )

        val file = File(framesDir, "frame_${UUID.randomUUID()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        bitmap.recycle()
        return file.absolutePath
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun blendColors(color1: Int, color2: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        val inv = 1f - r
        return Color.rgb(
            (Color.red(color1) * inv + Color.red(color2) * r).toInt(),
            (Color.green(color1) * inv + Color.green(color2) * r).toInt(),
            (Color.blue(color1) * inv + Color.blue(color2) * r).toInt()
        )
    }
}
