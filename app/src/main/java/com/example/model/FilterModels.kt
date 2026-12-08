package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class FilterPreset(
    val displayName: String,
    val accentHex: Long,
    val matrix: List<Float>
) {
    ORIGINAL(
        displayName = "Original",
        accentHex = 0xFF9BA3B5,
        matrix = listOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    CINE_TEAL(
        displayName = "Cine Teal",
        accentHex = 0xFF38BDF8,
        matrix = listOf(
            1.12f, -0.05f, -0.04f, 0f, 6f,
            -0.02f, 1.04f, 0.06f, 0f, 4f,
            -0.06f, 0.12f, 1.16f, 0f, 10f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    KODAK_GOLD(
        displayName = "Kodak Gold",
        accentHex = 0xFFF59E0B,
        matrix = listOf(
            1.18f, 0.08f, -0.05f, 0f, 12f,
            0.04f, 1.06f, -0.02f, 0f, 8f,
            -0.08f, 0.02f, 0.88f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    NOIR(
        displayName = "Noir",
        accentHex = 0xFFE2E8F0,
        matrix = listOf(
            0.38f, 0.72f, 0.12f, 0f, -24f,
            0.38f, 0.72f, 0.12f, 0f, -24f,
            0.38f, 0.72f, 0.12f, 0f, -24f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    VAPOR_NEON(
        displayName = "Vapor Neon",
        accentHex = 0xFFEC4899,
        matrix = listOf(
            1.16f, -0.08f, 0.14f, 0f, 10f,
            -0.06f, 0.94f, 0.10f, 0f, -4f,
            0.12f, 0.06f, 1.24f, 0f, 18f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    FUJI_VELVIA(
        displayName = "Velvia",
        accentHex = 0xFFFF6B4A,
        matrix = listOf(
            1.22f, -0.08f, -0.04f, 0f, -8f,
            -0.05f, 1.18f, -0.04f, 0f, -6f,
            -0.04f, -0.06f, 1.20f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    ARCTIC_MIST(
        displayName = "Arctic",
        accentHex = 0xFF7DD3FC,
        matrix = listOf(
            0.92f, 0.04f, 0.08f, 0f, 8f,
            0.02f, 1.02f, 0.08f, 0f, 10f,
            0.04f, 0.08f, 1.18f, 0f, 18f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    SEPIA_MATTE(
        displayName = "Matte Film",
        accentHex = 0xFFD97706,
        matrix = listOf(
            0.44f, 0.56f, 0.16f, 0f, 16f,
            0.34f, 0.52f, 0.14f, 0f, 10f,
            0.22f, 0.36f, 0.20f, 0f, 4f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    BLEACH_BYPASS(
        displayName = "Bleach",
        accentHex = 0xFF94A3B8,
        matrix = listOf(
            0.86f, 0.38f, 0.10f, 0f, -28f,
            0.26f, 0.96f, 0.12f, 0f, -28f,
            0.22f, 0.34f, 0.78f, 0f, -24f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    CYBER_LIME(
        displayName = "Emerald",
        accentHex = 0xFF34D399,
        matrix = listOf(
            0.88f, 0.04f, -0.06f, 0f, -6f,
            -0.02f, 1.16f, 0.06f, 0f, 10f,
            -0.04f, 0.12f, 1.04f, 0f, 4f,
            0f, 0f, 0f, 1f, 0f
        )
    )
}

@Serializable
data class ColorAdjustments(
    val preset: FilterPreset = FilterPreset.ORIGINAL,
    val presetIntensity: Float = 1.0f, // 0f .. 1f
    val brightness: Float = 0f,        // -0.5f .. 0.5f
    val contrast: Float = 1f,          // 0.5f .. 1.8f
    val saturation: Float = 1f,        // 0f .. 2f
    val exposure: Float = 0f,          // -0.5f .. 0.5f
    val warmth: Float = 0f,            // -0.5f .. 0.5f
    val tint: Float = 0f,              // -0.5f .. 0.5f
    val fade: Float = 0f,              // 0f .. 0.4f
    val vignette: Float = 0f,          // 0f .. 1f
    val sharpen: Float = 0f,           // 0f .. 1f
    val grain: Float = 0f              // 0f .. 1f
) {
    val hasEdits: Boolean
        get() = preset != FilterPreset.ORIGINAL ||
            brightness != 0f ||
            contrast != 1f ||
            saturation != 1f ||
            exposure != 0f ||
            warmth != 0f ||
            tint != 0f ||
            fade != 0f ||
            vignette != 0f ||
            sharpen != 0f ||
            grain != 0f
}

@Serializable
enum class CropAspectRatio(
    val label: String,
    val ratio: Float? // null = Original
) {
    ORIGINAL("Free", null),
    SQUARE_1_1("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    CLASSIC_3_4("3:4", 3f / 4f),
    LANDSCAPE_16_9("16:9", 16f / 9f),
    STORY_9_16("9:16", 9f / 16f)
}

@Serializable
data class TextOverlaySpec(
    val text: String = "",
    val colorHex: Long = 0xFFFFFFFF,
    val sizeScale: Float = 1.0f,
    val positionYFraction: Float = 0.82f
)

@Serializable
data class PhotoEditState(
    val sourceUri: String,
    val title: String = "Untitled Photo",
    val adjustments: ColorAdjustments = ColorAdjustments(),
    val rotationDegrees: Int = 0,
    val straightenDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val aspectRatio: CropAspectRatio = CropAspectRatio.ORIGINAL,
    val textOverlay: TextOverlaySpec = TextOverlaySpec()
)

@Serializable
enum class TransitionEffect(
    val displayName: String,
    val shortLabel: String,
    val defaultDurationMs: Long
) {
    NONE("Cut", "Cut", 0L),
    CROSSFADE("Crossfade", "Fade", 600L),
    SLIDE_LEFT("Slide Left", "Slide L", 500L),
    SLIDE_UP("Slide Up", "Slide U", 500L),
    ZOOM_IN("Zoom Punch", "Zoom", 550L),
    WHIP_PAN("Whip Pan", "Whip", 400L),
    IRIS_WIPE("Iris Wipe", "Iris", 650L),
    FLASH_WHITE("Flash Cut", "Flash", 450L),
    GLITCH_SLICE("Glitch Cut", "Glitch", 450L)
}

@Serializable
data class VideoClipItem(
    val id: String,
    val uriString: String,
    val displayName: String,
    val isImage: Boolean = false,
    val sourceDurationMs: Long = 5000L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 5000L,
    val speed: Float = 1.0f,
    val isMuted: Boolean = false,
    val rotationDegrees: Int = 0,
    val transitionToNext: TransitionEffect = TransitionEffect.CROSSFADE,
    val transitionDurationMs: Long = 600L
) {
    val trimmedDurationMs: Long
        get() = ((trimEndMs - trimStartMs).coerceAtLeast(300L) / speed).toLong()
}

@Serializable
data class VideoProjectState(
    val title: String = "Untitled Reel",
    val clips: List<VideoClipItem> = emptyList(),
    val adjustments: ColorAdjustments = ColorAdjustments(),
    val aspectRatio: CropAspectRatio = CropAspectRatio.ORIGINAL,
    val textOverlay: TextOverlaySpec = TextOverlaySpec(),
    val activeClipIndex: Int = 0
) {
    val totalDurationMs: Long
        get() = clips.sumOf { it.trimmedDurationMs }.coerceAtLeast(0L)
}
