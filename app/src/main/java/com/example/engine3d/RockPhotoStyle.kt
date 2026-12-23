package com.example.engine3d

import com.example.R

enum class NatureTreeStyle {
    ALPINE_SPRUCE,
    MEDITERRANEAN_PINE,
    CANYON_JUNIPER,
    DECIDUOUS_BIRCH
}

enum class WaterFeature {
    NONE,
    MOUNTAIN_LAKE,
    WATERFALL_POOL,
    COASTAL_SEA,
    ARDECHE_RIVER
}

data class CragNatureProfile(
    val highlightBadge: String,
    val treeStyle: NatureTreeStyle,
    val waterFeature: WaterFeature,
    val hasWaterfall: Boolean,
    val skyZenith: Triple<Float, Float, Float>,
    val skyHorizon: Triple<Float, Float, Float>,
    val fogColor: Triple<Float, Float, Float>,
    val groundTint: Triple<Float, Float, Float>
)

data class RockPhotoStyle(
    val primaryResId: Int,
    val secondaryResId: Int,
    val tileScale: Float,
    val bumpStrength: Float,
    val wetBaseHeight: Float,
    val wetness: Float,
    val tintR: Float = 1.0f,
    val tintG: Float = 1.0f,
    val tintB: Float = 1.0f
)

/**
 * Pont d'Arc (Vallon-Pont-d'Arc, Ardèche) atmosphere and UV texture profiles.
 * Tuned directly to the sunlit Mediterranean summer photos: deep azure sky, warm golden horizon,
 * pale cream-silver karst limestone with dark vertical runoff streaks, and warm ochre arch soffit.
 */
object RockPhotoStyles {

    val LIMESTONE_TEX_RES = R.drawable.pont_darc_limestone_1797976103384
    val SOFFIT_TEX_RES = R.drawable.pont_darc_soffit_1797976103846
    val PEBBLES_TEX_RES = R.drawable.ardeche_pebbles_1797976104259
    val FOLIAGE_TEX_RES = R.drawable.ardeche_foliage_1797976104939

    fun natureForCragId(cragId: String): CragNatureProfile =
        if (cragId == BalazucGeometry.CRAG_ID) {
            CragNatureProfile(
                highlightBadge = "Ardèche · Südwand & Dorf",
                treeStyle = NatureTreeStyle.MEDITERRANEAN_PINE,
                waterFeature = WaterFeature.ARDECHE_RIVER,
                hasWaterfall = false,
                // Deep vivid Mediterranean cobalt-cerulean sky matching the Balazuc photos!
                skyZenith = Triple(0.05f, 0.31f, 0.82f),
                skyHorizon = Triple(0.74f, 0.87f, 0.98f),
                fogColor = Triple(0.62f, 0.79f, 0.93f),
                groundTint = Triple(0.95f, 0.92f, 0.84f)
            )
        } else {
            CragNatureProfile(
                highlightBadge = "Ardèche · Naturbogen",
                treeStyle = NatureTreeStyle.MEDITERRANEAN_PINE,
                waterFeature = WaterFeature.ARDECHE_RIVER,
                hasWaterfall = false,
                // Vivid bright French summer azure zenith & warm sunlit Mediterranean horizon haze
                skyZenith = Triple(0.11f, 0.44f, 0.89f),
                skyHorizon = Triple(0.84f, 0.91f, 0.97f),
                fogColor = Triple(0.68f, 0.82f, 0.91f),
                groundTint = Triple(0.92f, 0.88f, 0.78f)
            )
        }

    fun forCragId(cragId: String): RockPhotoStyle =
        if (cragId == BalazucGeometry.CRAG_ID) {
            RockPhotoStyle(
                primaryResId = LIMESTONE_TEX_RES,
                secondaryResId = SOFFIT_TEX_RES,
                tileScale = 0.28f,
                bumpStrength = 5.4f,
                wetBaseHeight = 0.15f,
                wetness = 0.04f,
                tintR = 1.09f,
                tintG = 1.05f,
                tintB = 0.97f
            )
        } else {
            RockPhotoStyle(
                primaryResId = LIMESTONE_TEX_RES,
                secondaryResId = SOFFIT_TEX_RES,
                tileScale = 0.24f,
                bumpStrength = 4.6f,
                wetBaseHeight = 1.25f,
                wetness = 0.14f,
                tintR = 1.03f,
                tintG = 1.01f,
                tintB = 0.96f
            )
        }

    fun forRouteId(routeId: String): RockPhotoStyle =
        if (routeId.startsWith("bz_")) forCragId(BalazucGeometry.CRAG_ID) else forCragId(PontDarcGeometry.CRAG_ID)

    val allResIds: List<Int> = listOf(
        LIMESTONE_TEX_RES,
        SOFFIT_TEX_RES,
        PEBBLES_TEX_RES,
        FOLIAGE_TEX_RES
    )
}
