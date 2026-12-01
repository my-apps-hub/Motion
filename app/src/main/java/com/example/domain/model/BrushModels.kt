package com.example.domain.model

import androidx.compose.runtime.Immutable

enum class BrushSetId(val displayName: String) {
    SKETCHING("Sketching"),
    INKING("Inking"),
    DRAWING("Drawing"),
    PAINTING("Painting"),
    AIRBRUSHING("Airbrushing"),
    CALLIGRAPHY("Calligraphy"),
    TEXTURES("Textures")
}

enum class BrushDabShape {
    ROUND_HARD,
    ROUND_SOFT,
    PENCIL_GRAIN,
    CALLIGRAPHY_FLAT,
    BRISTLE_FLAT,
    CHARCOAL_ROUGH,
    SPLATTER_TEXTURE
}

@Immutable
data class StudioBrush(
    val id: String,
    val setId: BrushSetId,
    val name: String,
    val dabShape: BrushDabShape,
    val defaultSizeFraction: Float = 0.14f,   // 0..1 mapped exponentially 1px..240px
    val defaultOpacity: Float = 1f,
    val spacing: Float = 0.08f,               // 0.02..0.60
    val streamline: Float = 0.35f,            // 0..1
    val jitter: Float = 0f,                   // 0..1
    val taper: Float = 0.35f,                 // 0..1
    val grain: Float = 0f,                    // 0..1
    val hardness: Float = 0.92f,              // 0.05..1
    val smudgeStrength: Float = 0.65f,        // 0..1
    val angleDegrees: Float = 25f
) {
    fun sizePx(sizeFraction: Float): Float {
        val t = sizeFraction.coerceIn(0.01f, 1f)
        return (2f + t * t * 180f)
    }
}

object ProcreateBrushCatalog {
    val AllBrushes: List<StudioBrush> = listOf(
        // 1. Sketching
        StudioBrush("sk_6b", BrushSetId.SKETCHING, "6B Pencil", BrushDabShape.PENCIL_GRAIN, 0.11f, 0.86f, 0.06f, 0.18f, 0.08f, 0.45f, 0.62f, 0.72f, 0.55f),
        StudioBrush("sk_hb", BrushSetId.SKETCHING, "HB Pencil", BrushDabShape.PENCIL_GRAIN, 0.07f, 0.78f, 0.05f, 0.20f, 0.04f, 0.50f, 0.45f, 0.82f, 0.45f),
        StudioBrush("sk_peppermint", BrushSetId.SKETCHING, "Peppermint", BrushDabShape.CHARCOAL_ROUGH, 0.16f, 0.80f, 0.10f, 0.12f, 0.15f, 0.30f, 0.72f, 0.60f, 0.65f),

        // 2. Inking
        StudioBrush("ink_studio", BrushSetId.INKING, "Studio Pen", BrushDabShape.ROUND_HARD, 0.13f, 1.0f, 0.04f, 0.58f, 0.0f, 0.68f, 0.0f, 0.98f, 0.50f),
        StudioBrush("ink_tech", BrushSetId.INKING, "Technical Pen", BrushDabShape.ROUND_HARD, 0.09f, 1.0f, 0.04f, 0.65f, 0.0f, 0.22f, 0.0f, 1.0f, 0.40f),
        StudioBrush("ink_dry", BrushSetId.INKING, "Dry Ink", BrushDabShape.CHARCOAL_ROUGH, 0.15f, 0.96f, 0.09f, 0.40f, 0.10f, 0.55f, 0.58f, 0.85f, 0.58f),

        // 3. Drawing
        StudioBrush("dr_oberon", BrushSetId.DRAWING, "Oberon", BrushDabShape.CHARCOAL_ROUGH, 0.22f, 0.92f, 0.11f, 0.25f, 0.14f, 0.35f, 0.68f, 0.70f, 0.68f),
        StudioBrush("dr_evolve", BrushSetId.DRAWING, "Evolve", BrushDabShape.PENCIL_GRAIN, 0.18f, 0.88f, 0.08f, 0.30f, 0.08f, 0.40f, 0.52f, 0.76f, 0.60f),
        StudioBrush("dr_chalk", BrushSetId.DRAWING, "Soft Pastel", BrushDabShape.CHARCOAL_ROUGH, 0.28f, 0.82f, 0.12f, 0.18f, 0.18f, 0.20f, 0.78f, 0.52f, 0.75f),

        // 4. Painting
        StudioBrush("pt_round", BrushSetId.PAINTING, "Round Brush", BrushDabShape.ROUND_HARD, 0.24f, 0.94f, 0.06f, 0.30f, 0.02f, 0.35f, 0.18f, 0.82f, 0.78f),
        StudioBrush("pt_flat", BrushSetId.PAINTING, "Flat Brush", BrushDabShape.BRISTLE_FLAT, 0.30f, 0.92f, 0.07f, 0.24f, 0.05f, 0.25f, 0.42f, 0.78f, 0.84f, angleDegrees = 18f),
        StudioBrush("pt_oil", BrushSetId.PAINTING, "Oil Paint", BrushDabShape.BRISTLE_FLAT, 0.32f, 0.96f, 0.08f, 0.22f, 0.08f, 0.20f, 0.58f, 0.74f, 0.88f, angleDegrees = 32f),

        // 5. Airbrushing
        StudioBrush("ab_soft", BrushSetId.AIRBRUSHING, "Soft Brush", BrushDabShape.ROUND_SOFT, 0.42f, 0.46f, 0.10f, 0.28f, 0.0f, 0.15f, 0.0f, 0.08f, 0.82f),
        StudioBrush("ab_medium", BrushSetId.AIRBRUSHING, "Medium Airbrush", BrushDabShape.ROUND_SOFT, 0.34f, 0.65f, 0.09f, 0.32f, 0.0f, 0.20f, 0.0f, 0.38f, 0.76f),
        StudioBrush("ab_hard", BrushSetId.AIRBRUSHING, "Hard Airbrush", BrushDabShape.ROUND_HARD, 0.26f, 0.85f, 0.07f, 0.36f, 0.0f, 0.18f, 0.0f, 0.82f, 0.70f),

        // 6. Calligraphy
        StudioBrush("cal_monoline", BrushSetId.CALLIGRAPHY, "Monoline", BrushDabShape.ROUND_HARD, 0.13f, 1.0f, 0.03f, 0.82f, 0.0f, 0.04f, 0.0f, 1.0f, 0.40f),
        StudioBrush("cal_script", BrushSetId.CALLIGRAPHY, "Script", BrushDabShape.CALLIGRAPHY_FLAT, 0.17f, 1.0f, 0.03f, 0.78f, 0.0f, 0.72f, 0.0f, 0.98f, 0.45f, angleDegrees = 35f),
        StudioBrush("cal_brushpen", BrushSetId.CALLIGRAPHY, "Brush Pen", BrushDabShape.CALLIGRAPHY_FLAT, 0.20f, 0.98f, 0.04f, 0.70f, 0.0f, 0.82f, 0.08f, 0.95f, 0.50f, angleDegrees = 42f),

        // 7. Textures
        StudioBrush("tx_noise", BrushSetId.TEXTURES, "Noise Brush", BrushDabShape.SPLATTER_TEXTURE, 0.36f, 0.75f, 0.18f, 0.15f, 0.45f, 0.10f, 0.90f, 0.60f, 0.60f),
        StudioBrush("tx_spray", BrushSetId.TEXTURES, "Flicks Spray", BrushDabShape.SPLATTER_TEXTURE, 0.44f, 0.82f, 0.24f, 0.10f, 0.65f, 0.10f, 0.95f, 0.85f, 0.45f),
        StudioBrush("tx_halftone", BrushSetId.TEXTURES, "Grit Grain", BrushDabShape.CHARCOAL_ROUGH, 0.30f, 0.85f, 0.14f, 0.20f, 0.28f, 0.15f, 0.85f, 0.75f, 0.62f)
    )

    fun brushesForSet(setId: BrushSetId): List<StudioBrush> =
        AllBrushes.filter { it.setId == setId }

    fun defaultBrush(): StudioBrush = AllBrushes.first { it.id == "ink_studio" }
}
