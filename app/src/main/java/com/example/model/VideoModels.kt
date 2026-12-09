package com.example.model

enum class VideoStyle(
    val displayName: String,
    val tagline: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val highlightHex: Long
) {
    CARTOON_3D(
        displayName = "3D Cartoon",
        tagline = "Stylized 3D",
        primaryHex = 0xFF0F2942,
        secondaryHex = 0xFF3A86FF,
        highlightHex = 0xFFFFBE0B
    ),
    CINEMATIC(
        displayName = "Cinematic",
        tagline = "35mm Anamorphic",
        primaryHex = 0xFF1A2639,
        secondaryHex = 0xFFFF6B35,
        highlightHex = 0xFFFFB703
    ),
    ANIME(
        displayName = "Anime",
        tagline = "Vibrant Cel-Shade",
        primaryHex = 0xFF231942,
        secondaryHex = 0xFFE07A5F,
        highlightHex = 0xFF72EFDD
    ),
    CYBERPUNK(
        displayName = "Cyberpunk",
        tagline = "Neon Rain Noir",
        primaryHex = 0xFF120B2E,
        secondaryHex = 0xFFFF007F,
        highlightHex = 0xFF00F5D4
    ),
    DOCUMENTARY(
        displayName = "Documentary",
        tagline = "Natural Realism",
        primaryHex = 0xFF1B2B24,
        secondaryHex = 0xFF52B788,
        highlightHex = 0xFFF4D35E
    ),
    MYTHIC(
        displayName = "Mythic Epic",
        tagline = "Golden Folklore",
        primaryHex = 0xFF2B1410,
        secondaryHex = 0xFFE85D04,
        highlightHex = 0xFFFFD166
    )
}

enum class AspectRatioOption(
    val label: String,
    val shortTag: String,
    val width: Int,
    val height: Int,
    val fallbackWidth: Int,
    val fallbackHeight: Int,
    val previewRatio: Float
) {
    PORTRAIT_9_16(
        label = "9:16 Reels",
        shortTag = "9:16",
        width = 720,
        height = 1280,
        fallbackWidth = 480,
        fallbackHeight = 848,
        previewRatio = 9f / 16f
    ),
    LANDSCAPE_16_9(
        label = "16:9 Cinema",
        shortTag = "16:9",
        width = 1280,
        height = 720,
        fallbackWidth = 640,
        fallbackHeight = 360,
        previewRatio = 16f / 9f
    ),
    SQUARE_1_1(
        label = "1:1 Square",
        shortTag = "1:1",
        width = 720,
        height = 720,
        fallbackWidth = 480,
        fallbackHeight = 480,
        previewRatio = 1f
    )
}

enum class CameraMotion(val label: String) {
    ZOOM_IN("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    PAN_LEFT("Pan Left"),
    PAN_RIGHT("Pan Right"),
    KEN_BURNS("Ken Burns")
}

enum class VoiceLanguage(val displayName: String, val localeTag: String) {
    ENGLISH("English", "en-US"),
    HINDI("Hindi / हिन्दी", "hi-IN")
}

data class StoryboardScene(
    val id: String,
    val index: Int,
    val visualPrompt: String,
    val narration: String,
    val caption: String,
    val durationSeconds: Int,
    val cameraMotion: CameraMotion,
    val frameImagePath: String? = null,
    val isSampleVisual: Boolean = true
)

data class StoryboardDraft(
    val title: String,
    val prompt: String,
    val style: VideoStyle,
    val aspectRatio: AspectRatioOption,
    val language: VoiceLanguage,
    val includeVoiceover: Boolean,
    val includeCaptions: Boolean,
    val includeMotion: Boolean,
    val isSampleAi: Boolean,
    val scenes: List<StoryboardScene>
) {
    val totalDurationSeconds: Int
        get() = scenes.sumOf { it.durationSeconds }
}
