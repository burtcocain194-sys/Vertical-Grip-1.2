package com.example.engine3d

import android.opengl.GLES30
import com.example.model.ArchSide
import com.example.model.EnvironmentTheme
import kotlin.math.cos
import kotlin.math.sin

/**
 * Rich outdoor Pont d'Arc & Balazuc (Ardèche, France) scenery renderer.
 *
 * Uses refined high-resolution procedural meshes with distortion-free UV maps:
 * - Subdivided emerald river surface with vertex waves, packed normal/caustics/foam UV map
 * - Sculpted Voronoi-pebbled beach mounds & undulating wooded hillsides
 * - Angular karst boulders with box-projected UVs
 * - Gnarled flared tree trunks (oakBark UV) + multi-lobed foliage crowns (foliageCanopy UV,
 *   leaf bump, wind sway & sunlit subsurface translucency) + swaying riverside reed clumps
 * - Sleek pointed touring kayaks parked on the beach & gliding through the hollow arch
 * - True multi-arch hollow masonry stone bridge (Pont de Balazuc) & medieval village with
 *   pitched terracotta barrel-tile gable roofs and ashlar stone walls
 */
object EnvironmentRenderer {

    fun clearColorFor(theme: EnvironmentTheme, cragId: String = PontDarcGeometry.CRAG_ID) {
        val nature = RockPhotoStyles.natureForCragId(cragId)
        GLES30.glClearColor(nature.skyZenith.first, nature.skyZenith.second, nature.skyZenith.third, 1f)
    }

    fun isIndoor(theme: EnvironmentTheme): Boolean = false

    fun renderBackdrop(
        theme: EnvironmentTheme,
        elapsedMs: Long,
        worldWidth: Float,
        worldHeight: Float,
        archSide: ArchSide = ArchSide.SOUTH,
        drawBox: (pos: Vec3, sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float, rough: Float) -> Unit,
        drawSphere: (pos: Vec3, radius: Float, r: Float, g: Float, b: Float, rough: Float) -> Unit,
        drawCyl: (a: Vec3, b: Vec3, radius: Float, r: Float, g: Float, blue: Float, rough: Float) -> Unit,
        drawMountains: () -> Unit,
        drawRockCliff: () -> Unit,
        drawPine: (pos: Vec3, scale: Float) -> Unit = { _, _ -> },
        drawCloud: (pos: Vec3, scale: Float) -> Unit = { _, _ -> },
        drawTriangulatedWall: (w: Float, h: Float, isLeadArena: Boolean) -> Unit = { _, _, _ -> },
        drawEllipsoid: (pos: Vec3, rx: Float, ry: Float, rz: Float, r: Float, g: Float, b: Float, rough: Float) -> Unit = { _, _, _, _, _, _, _, _ -> },
        drawCone: (pos: Vec3, rad: Float, height: Float, r: Float, g: Float, b: Float, rough: Float) -> Unit = { _, _, _, _, _, _, _ -> },
        drawWater: (pos: Vec3, sx: Float, sz: Float, r: Float, g: Float, b: Float) -> Unit = { _, _, _, _, _, _ -> },
        drawFoliage: (pos: Vec3, rx: Float, ry: Float, rz: Float, yawDeg: Float, variant: Int, r: Float, g: Float, b: Float) -> Unit = { pos, rx, ry, rz, _, _, r, g, b ->
            drawEllipsoid(pos, rx, ry, rz, r, g, b, 0.92f)
        },
        drawTrunk: (pos: Vec3, radius: Float, height: Float, yawDeg: Float, r: Float, g: Float, b: Float) -> Unit = { pos, rad, h, _, r, g, b ->
            drawCyl(pos, pos + Vec3(0f, h, 0f), rad, r, g, b, 0.96f)
        },
        drawReeds: (pos: Vec3, scale: Float, yawDeg: Float, r: Float, g: Float, b: Float) -> Unit = { _, _, _, _, _, _ -> },
        drawBoulder: (pos: Vec3, rx: Float, ry: Float, rz: Float, yawDeg: Float, variant: Int, r: Float, g: Float, b: Float) -> Unit = { pos, rx, ry, rz, _, _, r, g, b ->
            drawEllipsoid(pos, rx, ry, rz, r, g, b, 0.95f)
        },
        drawTerrainMound: (pos: Vec3, sx: Float, sy: Float, sz: Float, variant: Int, r: Float, g: Float, b: Float, rough: Float) -> Unit = { pos, sx, sy, sz, _, r, g, b, rough ->
            drawEllipsoid(pos, sx, sy, sz, r, g, b, rough)
        },
        drawKayak: (pos: Vec3, sx: Float, sy: Float, sz: Float, yawDeg: Float, r: Float, g: Float, b: Float) -> Unit = { pos, sx, sy, sz, _, r, g, b ->
            drawEllipsoid(pos, sx, sy, sz, r, g, b, 0.34f)
        },
        drawGableRoof: (pos: Vec3, w: Float, h: Float, d: Float, r: Float, g: Float, b: Float) -> Unit = { pos, w, h, d, r, g, b ->
            drawBox(pos + Vec3(0f, h * 0.5f, 0f), w, h, d, r, g, b, 0.92f)
        },
        drawBridgeArchBay: (pos: Vec3, w: Float, h: Float, d: Float, r: Float, g: Float, b: Float) -> Unit = { pos, w, h, d, r, g, b ->
            drawBox(pos + Vec3(0f, h * 0.5f, 0f), w, h, d, r, g, b, 0.94f)
        },
        textures: ProceduralTextureSet? = null,
        sceneryTex: SceneryTextureSet? = null,
        groundTexId: Int = 0,
        plantsTexId: Int = 0,
        limestoneTexId: Int = 0,
        bindWorldTex: (Int, Float, Float) -> Unit = { _, _, _ -> },
        bindUvTex: (Int, Float, Float) -> Unit = { _, _, _ -> },
        bindNoTex: () -> Unit = {},
        cragId: String = PontDarcGeometry.CRAG_ID,
        setMaterialMode: (Float) -> Unit = {},
        drawBalazucSlope: (r: Float, g: Float, b: Float) -> Unit = { _, _, _ -> },
        drawBalazucTrail: (r: Float, g: Float, b: Float) -> Unit = { _, _, _ -> },
        drawShadeSpot: (pos: Vec3, rx: Float, rz: Float, alpha: Float) -> Unit = { _, _, _, _ -> },
        drawBalazucPeople: (tSec: Float) -> Unit = {}
    ) {
        if (cragId == BalazucGeometry.CRAG_ID) {
            renderBalazucBackdrop(
                tSec = elapsedMs * 0.001f,
                worldWidth = worldWidth,
                drawBox = drawBox,
                drawSphere = drawSphere,
                drawCyl = drawCyl,
                drawMountains = drawMountains,
                drawRockCliff = drawRockCliff,
                drawCloud = drawCloud,
                drawCone = drawCone,
                drawWater = drawWater,
                drawFoliage = drawFoliage,
                drawTrunk = drawTrunk,
                drawReeds = drawReeds,
                drawBoulder = drawBoulder,
                drawTerrainMound = drawTerrainMound,
                drawGableRoof = drawGableRoof,
                drawBridgeArchBay = drawBridgeArchBay,
                drawBalazucSlope = drawBalazucSlope,
                drawBalazucTrail = drawBalazucTrail,
                drawShadeSpot = drawShadeSpot,
                drawBalazucPeople = drawBalazucPeople,
                textures = textures,
                sceneryTex = sceneryTex,
                groundTexId = groundTexId,
                plantsTexId = plantsTexId,
                limestoneTexId = limestoneTexId,
                bindWorldTex = bindWorldTex,
                bindUvTex = bindUvTex,
                bindNoTex = bindNoTex,
                setMaterialMode = setMaterialMode
            )
            return
        }

        val tSec = elapsedMs * 0.001f
        val archCx = PontDarcGeometry.archCenterX(archSide)
        val leafTex = sceneryTex?.foliageCanopy?.takeIf { it != 0 } ?: plantsTexId.takeIf { it != 0 } ?: textures?.parkGrass ?: 0
        val barkTex = sceneryTex?.oakBark?.takeIf { it != 0 } ?: textures?.woodGrain ?: 0
        val pebbleTex = sceneryTex?.pebbleBeach?.takeIf { it != 0 } ?: groundTexId.takeIf { it != 0 } ?: textures?.outdoorGround ?: 0
        val rockTex = limestoneTexId.takeIf { it != 0 } ?: textures?.rockDetail ?: 0
        val waterTex = sceneryTex?.waterSurface ?: 0
        val isSouth = archSide == ArchSide.SOUTH

        // 1. Multi-layered 3D Ardèche gorge mountain ridges (visible straight through the arch!)
        drawMountains()

        // 2. Emerald-turquoise Ardèche river mesh with animated waves, normal map, caustics & shore foam!
        if (waterTex != 0) bindUvTex(waterTex, 1.0f, 1.0f) else bindNoTex()
        setMaterialMode(4f)
        drawWater(Vec3(archCx, -0.18f, -8.5f), 26.0f, 78.0f, 0.10f, 0.44f, 0.36f)
        setMaterialMode(0f)

        // 3. Sculpted Ardèche Voronoi-pebbled beaches & riverbank mounds!
        if (pebbleTex != 0) bindUvTex(pebbleTex, 2.8f, 0.96f)
        if (isSouth) {
            drawTerrainMound(Vec3(2.8f, -0.26f, 8.8f), 10.2f, 0.62f, 8.2f, 0, 0.98f, 0.95f, 0.90f, 0.92f)
            drawTerrainMound(Vec3(23.6f, -0.28f, 8.2f), 8.2f, 0.52f, 6.8f, 0, 0.95f, 0.92f, 0.86f, 0.93f)
            drawTerrainMound(Vec3(archCx + 0.6f, -0.24f, -18.5f), 8.8f, 0.62f, 5.2f, 0, 1.0f, 0.97f, 0.91f, 0.92f)
        } else {
            drawTerrainMound(Vec3(2.6f, -0.28f, 7.6f), 8.2f, 0.52f, 6.8f, 0, 0.94f, 0.91f, 0.85f, 0.93f)
            drawTerrainMound(Vec3(23.4f, -0.26f, 8.4f), 9.0f, 0.58f, 7.2f, 0, 0.96f, 0.93f, 0.88f, 0.92f)
            drawTerrainMound(Vec3(archCx + 1.8f, -0.22f, -17.5f), 9.8f, 0.68f, 6.2f, 0, 1.0f, 0.97f, 0.92f, 0.92f)
        }

        // Solid stone & gravel belay terraces beneath left & right climbing piers
        if (pebbleTex != 0) bindUvTex(pebbleTex, 1.8f, 0.88f)
        val leftEdgeX = if (isSouth) 4.2f else (worldWidth - 4.2f)
        val rightEdgeX = if (isSouth) 21.8f else (worldWidth - 21.8f)
        drawTerrainMound(Vec3(leftEdgeX, -0.20f, 1.35f), 4.9f, 0.44f, 2.4f, 0, 0.92f, 0.89f, 0.83f, 0.94f)
        drawTerrainMound(Vec3(rightEdgeX, -0.20f, 1.35f), 5.1f, 0.44f, 2.4f, 0, 0.92f, 0.89f, 0.83f, 0.94f)

        // Sculpted angular limestone boulders with box-projected UVs along shoreline edges
        if (rockTex != 0) bindUvTex(rockTex, 1.0f, 0.86f)
        val boulders = listOf(
            Triple(archCx - 5.1f, -0.02f, 2.5f) to Triple(0.95f, 0.52f, 0.78f),
            Triple(archCx + 5.2f, -0.04f, 2.3f) to Triple(1.08f, 0.60f, 0.86f),
            Triple(archCx - 6.8f, 0.04f, 4.6f) to Triple(0.72f, 0.38f, 0.58f),
            Triple(archCx + 7.4f, 0.02f, 4.9f) to Triple(0.88f, 0.46f, 0.68f),
            Triple(archCx - 4.4f, -0.06f, -10.8f) to Triple(0.98f, 0.54f, 0.82f),
            Triple(archCx + 4.8f, -0.04f, -11.2f) to Triple(1.16f, 0.64f, 0.90f),
            Triple(archCx - 5.9f, 0.02f, 8.6f) to Triple(0.66f, 0.34f, 0.52f)
        )
        boulders.forEachIndexed { i, (pos, sc) ->
            drawBoulder(Vec3(pos.first, pos.second, pos.third), sc.first, sc.second, sc.third, i * 47f, i % 2, 0.90f, 0.88f, 0.82f)
        }

        // 4. Sculpted wooded hillsides & sunlit limestone gorge cliff framed THROUGH the arch!
        if (leafTex != 0) bindUvTex(leafTex, 3.2f, 0.92f)
        setMaterialMode(5f)
        drawTerrainMound(Vec3(archCx - 11.5f, -0.5f, -26.5f), 12.6f, 13.8f, 8.0f, 1, 0.58f, 0.76f, 0.44f, 0.96f)
        drawTerrainMound(Vec3(archCx + 10.8f, -0.5f, -27.5f), 12.0f, 12.6f, 7.8f, 1, 0.56f, 0.74f, 0.42f, 0.96f)
        drawTerrainMound(Vec3(archCx - 1.2f, -0.4f, -29.0f), 8.8f, 5.8f, 5.8f, 1, 0.64f, 0.80f, 0.48f, 0.96f)
        setMaterialMode(0f)

        // Towering flanking canyon cliffs (box-projected rock UVs!)
        if (rockTex != 0) bindUvTex(rockTex, 1.8f, 0.88f)
        drawBoulder(Vec3(archCx + 3.4f, 6.4f, -34.0f), 11.2f, 7.8f, 5.2f, 12f, 0, 0.96f, 0.93f, 0.88f)
        drawBoulder(Vec3(archCx - 12.2f, 8.8f, -14.5f), 8.6f, 10.6f, 6.2f, 38f, 1, 0.92f, 0.90f, 0.86f)
        drawBoulder(Vec3(archCx + 13.8f, 9.4f, -13.5f), 9.2f, 11.2f, 6.6f, -28f, 0, 0.90f, 0.88f, 0.85f)
        drawBoulder(Vec3(-9.2f, 8.4f, -3.5f), 8.8f, 11.0f, 6.6f, 19f, 1, 0.90f, 0.88f, 0.84f)
        drawBoulder(Vec3(worldWidth + 9.4f, 9.0f, -3.8f), 9.2f, 11.6f, 6.8f, -15f, 0, 0.88f, 0.86f, 0.82f)

        // 5. Lush Mediterranean Holm Oak, Garrigue Shrubs, Riverside Willows & Swaying Reeds
        renderArdecheVegetation(
            worldWidth = worldWidth,
            archSide = archSide,
            leafTex = leafTex,
            barkTex = barkTex,
            bindUvTex = bindUvTex,
            bindNoTex = bindNoTex,
            setMaterialMode = setMaterialMode,
            drawCyl = drawCyl,
            drawTrunk = drawTrunk,
            drawFoliage = drawFoliage,
            drawReeds = drawReeds
        )

        // 6. Sleek pointed Kayaks parked on the pebble beach & gently paddling THROUGH the arch!
        bindNoTex()
        setMaterialMode(0f)
        renderKayaks(archCx, isSouth, tSec, drawKayak, drawEllipsoid, drawCyl)

        // 7. Coiled orange rope & resting chalk bag near active pier base
        val ropeX = if (isSouth) 4.4f else 21.4f
        drawEllipsoid(Vec3(ropeX, 0.14f, 1.52f), 0.22f, 0.06f, 0.18f, 0.94f, 0.52f, 0.16f, 0.82f)
        drawEllipsoid(Vec3(ropeX + 0.34f, 0.22f, 1.44f), 0.15f, 0.19f, 0.12f, 0.22f, 0.44f, 0.62f, 0.88f)

        // 8. Hero 3D Pont d'Arc Limestone Arch Bridge + Soffit Tunnel
        drawRockCliff()
        bindNoTex()
    }

    private fun renderArdecheVegetation(
        worldWidth: Float,
        archSide: ArchSide,
        leafTex: Int,
        barkTex: Int,
        bindUvTex: (Int, Float, Float) -> Unit,
        bindNoTex: () -> Unit,
        setMaterialMode: (Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawTrunk: (Vec3, Float, Float, Float, Float, Float, Float) -> Unit,
        drawFoliage: (Vec3, Float, Float, Float, Float, Int, Float, Float, Float) -> Unit,
        drawReeds: (Vec3, Float, Float, Float, Float, Float) -> Unit
    ) {
        val archCx = PontDarcGeometry.archCenterX(archSide)
        val isSouth = archSide == ArchSide.SOUTH

        // A. Iconic compact Mediterranean holm oak & garrigue shrubs perched across the arch crest!
        if (leafTex != 0) bindUvTex(leafTex, 1.35f, 0.96f)
        setMaterialMode(5f)
        val crestXs = floatArrayOf(0.8f, 2.1f, 3.6f, 5.4f, 7.4f, 9.2f, 11.0f, 12.9f, 14.8f, 16.7f, 18.6f, 20.5f, 22.7f, 24.8f)
        for ((idx, x) in crestXs.withIndex()) {
            val cy = PontDarcGeometry.crestY(x, archSide) + 0.28f
            val sz = 0.78f + (idx % 3) * 0.28f
            val shade = 0.78f + (idx % 4) * 0.08f
            drawFoliage(Vec3(x, cy, -2.5f - (idx % 2) * 0.75f), sz * 1.42f, sz * 0.86f, sz * 1.18f, idx * 53f, 2, 0.62f * shade, 0.78f * shade, 0.44f * shade)
            drawFoliage(Vec3(x + 0.42f * sz, cy + 0.36f * sz, -3.1f), sz * 0.96f, sz * 0.66f, sz * 0.88f, idx * 91f, 0, 0.72f * shade, 0.86f * shade, 0.48f * shade)
        }

        // B. Small clinging garrigue shrubs tucked into limestone wall ledges & pockets!
        val wallShrubs = listOf(
            Triple(2.4f, 10.6f, 0.60f),
            Triple(5.6f, 9.8f, 0.48f),
            Triple(6.4f, 11.6f, 0.56f),
            Triple(10.2f, 11.5f, 0.52f),
            Triple(15.2f, 10.9f, 0.50f),
            Triple(19.2f, 11.2f, 0.58f),
            Triple(23.2f, 8.8f, 0.66f),
            Triple(24.0f, 6.2f, 0.62f),
            Triple(1.4f, 6.4f, 0.56f),
            Triple(1.8f, 3.2f, 0.70f)
        )
        for ((idx, t) in wallShrubs.withIndex()) {
            val (cx, y, sc) = t
            val wx = PontDarcGeometry.toCanonicalX(cx, archSide)
            if (PontDarcGeometry.isInsideArchHole(wx, y, archSide, 0.6f)) continue
            drawFoliage(Vec3(wx, y, 0.25f), sc * 1.24f, sc * 0.78f, sc * 0.78f, idx * 67f, 2, 0.58f, 0.74f, 0.42f)
        }

        // C. Gnarled riverside holm oaks & bright sunlit weeping willows framing both banks & far beach!
        val bankTrees = listOf(
            Triple(-2.6f, -0.05f, 2.2f) to 1.85f,
            Triple(-5.4f, 0.12f, 0.8f) to 2.25f,
            Triple(-3.8f, 0.08f, -3.5f) to 2.15f,
            Triple(worldWidth + 2.4f, -0.05f, 2.5f) to 1.92f,
            Triple(worldWidth + 5.2f, 0.15f, 1.0f) to 2.32f,
            Triple(worldWidth + 3.6f, 0.05f, -3.8f) to 2.20f,
            // Far sunlit willow/poplar trees visible straight THROUGH the Pont d'Arc arch opening!
            Triple(archCx - 3.6f, -0.08f, -15.8f) to 1.65f,
            Triple(archCx - 1.4f, -0.08f, -19.2f) to 1.82f,
            Triple(archCx + 2.9f, -0.08f, -16.8f) to 1.72f,
            Triple(archCx + 4.8f, -0.04f, -14.2f) to 1.56f
        )

        bankTrees.forEachIndexed { idx, (pos, sc) ->
            val base = Vec3(pos.first, pos.second, pos.third)
            val isFarWillow = pos.third < -12f

            setMaterialMode(0f)
            if (barkTex != 0) bindUvTex(barkTex, 1.0f, 0.94f)
            drawTrunk(base, 0.17f * sc, 2.20f * sc, idx * 61f, 0.68f, 0.58f, 0.48f)
            drawCyl(base + Vec3(0f, 1.25f * sc, 0f), base + Vec3(-0.74f * sc, 1.98f * sc, 0.20f * sc), 0.065f * sc, 0.62f, 0.52f, 0.42f, 0.96f)
            drawCyl(base + Vec3(0f, 1.42f * sc, 0f), base + Vec3(0.78f * sc, 2.12f * sc, -0.18f * sc), 0.062f * sc, 0.62f, 0.52f, 0.42f, 0.96f)
            drawCyl(base + Vec3(0.05f * sc, 1.55f * sc, 0.06f * sc), base + Vec3(0.18f * sc, 2.48f * sc, 0.42f * sc), 0.048f * sc, 0.60f, 0.50f, 0.40f, 0.96f)

            setMaterialMode(5f)
            if (leafTex != 0) bindUvTex(leafTex, 1.25f, 0.96f)
            val variant = if (isFarWillow) 1 else 0
            val lr = if (isFarWillow) 0.80f else 0.58f
            val lg = if (isFarWillow) 0.96f else 0.78f
            val lb = if (isFarWillow) 0.48f else 0.42f
            drawFoliage(base + Vec3(-0.68f * sc, 2.18f * sc, 0.18f * sc), 1.12f * sc, 0.84f * sc, 1.00f * sc, idx * 43f, variant, lr * 0.88f, lg * 0.92f, lb * 0.86f)
            drawFoliage(base + Vec3(0.72f * sc, 2.28f * sc, -0.16f * sc), 1.16f * sc, 0.88f * sc, 1.02f * sc, idx * 89f, variant, lr * 0.96f, lg * 1.00f, lb * 0.90f)
            drawFoliage(base + Vec3(0.04f * sc, 2.86f * sc, 0.08f * sc), 1.30f * sc, 0.98f * sc, 1.18f * sc, idx * 127f, variant, lr * 1.06f, lg * 1.08f, lb * 0.98f)
            drawFoliage(base + Vec3(0.16f * sc, 2.42f * sc, 0.52f * sc), 0.82f * sc, 0.64f * sc, 0.78f * sc, idx * 173f, 2, lr * 1.02f, lg * 1.06f, lb * 0.92f)
        }

        // D. Swaying riverside reed & sedge tufts lining both banks!
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        if (leafTex != 0) bindUvTex(leafTex, 1.0f, 0.88f)
        setMaterialMode(5f)
        val reedSpots = listOf(
            Triple(archCx - 4.7f, -0.14f, 3.8f) to 1.05f,
            Triple(archCx - 5.6f, -0.12f, 5.2f) to 0.92f,
            Triple(archCx + 4.9f, -0.14f, 3.6f) to 1.08f,
            Triple(archCx + 5.8f, -0.12f, 5.4f) to 0.96f,
            Triple(archCx - 4.3f, -0.14f, -11.4f) to 1.12f,
            Triple(archCx + 4.6f, -0.14f, -11.8f) to 1.06f,
            Triple(archCx - 6.4f, -0.10f, 7.6f) to 0.88f,
            Triple(archCx + 6.9f, -0.10f, 7.4f) to 0.94f
        )
        reedSpots.forEachIndexed { idx, (pos, sc) ->
            drawReeds(Vec3(pos.first, pos.second, pos.third), sc, idx * 41f, 0.56f, 0.76f, 0.36f)
        }
        GLES30.glEnable(GLES30.GL_CULL_FACE)

        // Subtle overhanging foreground leafy branch accent on left bank
        if (isSouth && leafTex != 0) {
            bindUvTex(leafTex, 1.3f, 0.96f)
            drawFoliage(Vec3(-1.4f, 4.4f, 6.2f), 1.65f, 0.84f, 1.05f, 22f, 1, 0.64f, 0.86f, 0.44f)
        }
        setMaterialMode(0f)
        bindNoTex()
    }

    private fun renderKayaks(
        archCx: Float,
        isSouth: Boolean,
        tSec: Float,
        drawKayak: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawEllipsoid: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit
    ) {
        val kayakColors = listOf(
            Triple(0.92f, 0.24f, 0.14f),
            Triple(0.98f, 0.48f, 0.10f),
            Triple(0.96f, 0.82f, 0.14f),
            Triple(0.14f, 0.56f, 0.92f),
            Triple(0.32f, 0.82f, 0.28f),
            Triple(0.10f, 0.78f, 0.76f)
        )

        val beachZ = if (isSouth) 7.4f else -15.6f
        val beachStartX = if (isSouth) 4.6f else (archCx - 1.6f)
        for (i in 0 until 7) {
            val col = kayakColors[i % kayakColors.size]
            val kx = beachStartX + i * 0.64f
            val kz = beachZ - (i % 2) * 0.36f + sin(i * 0.9f) * 0.25f
            val yaw = sin(i * 1.4f) * 7f
            drawKayak(Vec3(kx, 0.18f, kz), 0.26f, 0.15f, 0.92f, yaw, col.first, col.second, col.third)
            drawEllipsoid(Vec3(kx, 0.26f, kz), 0.13f, 0.04f, 0.28f, 0.12f, 0.14f, 0.16f, 0.65f)
        }

        // Animated sleek touring kayaks gliding through the emerald Ardèche river & right under Pont d'Arc!
        val glide1 = ((tSec * 0.35f) % 24.0f) - 10.0f
        val k1Pos = Vec3(archCx + sin(tSec * 0.45f) * 0.9f, -0.06f, 6.2f - glide1)
        val k1Yaw = cos(tSec * 0.45f) * 8f
        drawKayak(k1Pos, 0.28f, 0.16f, 1.04f, k1Yaw, 0.95f, 0.30f, 0.14f)
        drawEllipsoid(k1Pos + Vec3(0f, 0.26f, 0.02f), 0.12f, 0.20f, 0.10f, 0.18f, 0.42f, 0.68f, 0.78f)
        drawEllipsoid(k1Pos + Vec3(0f, 0.50f, 0.02f), 0.075f, 0.08f, 0.075f, 0.88f, 0.72f, 0.58f, 0.80f)
        val pTilt = sin(tSec * 3.0f) * 0.14f
        drawCyl(k1Pos + Vec3(-0.48f, 0.28f + pTilt, 0.02f), k1Pos + Vec3(0.48f, 0.28f - pTilt, 0.02f), 0.018f, 0.96f, 0.76f, 0.16f, 0.45f)

        val k2Pos = Vec3(archCx + 2.3f + cos(tSec * 0.32f) * 0.5f, -0.06f, 4.4f + sin(tSec * 0.22f) * 2.2f)
        drawKayak(k2Pos, 0.26f, 0.15f, 0.96f, -sin(tSec * 0.32f) * 6f, 0.98f, 0.58f, 0.12f)
        drawEllipsoid(k2Pos + Vec3(0f, 0.24f, 0.0f), 0.11f, 0.18f, 0.10f, 0.84f, 0.22f, 0.24f, 0.80f)
        drawEllipsoid(k2Pos + Vec3(0f, 0.46f, 0.0f), 0.072f, 0.075f, 0.072f, 0.88f, 0.72f, 0.58f, 0.80f)
    }

    private fun renderBalazucBackdrop(
        tSec: Float,
        worldWidth: Float,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawSphere: (Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawMountains: () -> Unit,
        drawRockCliff: () -> Unit,
        drawCloud: (Vec3, Float) -> Unit,
        drawCone: (Vec3, Float, Float, Float, Float, Float, Float) -> Unit,
        drawWater: (Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawFoliage: (Vec3, Float, Float, Float, Float, Int, Float, Float, Float) -> Unit,
        drawTrunk: (Vec3, Float, Float, Float, Float, Float, Float) -> Unit,
        drawReeds: (Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawBoulder: (Vec3, Float, Float, Float, Float, Int, Float, Float, Float) -> Unit,
        drawTerrainMound: (Vec3, Float, Float, Float, Int, Float, Float, Float, Float) -> Unit,
        drawGableRoof: (Vec3, Float, Float, Float, Float, Float, Float) -> Unit,
        drawBridgeArchBay: (Vec3, Float, Float, Float, Float, Float, Float) -> Unit,
        drawBalazucSlope: (Float, Float, Float) -> Unit,
        drawBalazucTrail: (Float, Float, Float) -> Unit,
        drawShadeSpot: (Vec3, Float, Float, Float) -> Unit,
        drawBalazucPeople: (Float) -> Unit,
        textures: ProceduralTextureSet?,
        sceneryTex: SceneryTextureSet?,
        groundTexId: Int,
        plantsTexId: Int,
        limestoneTexId: Int,
        bindWorldTex: (Int, Float, Float) -> Unit,
        bindUvTex: (Int, Float, Float) -> Unit,
        bindNoTex: () -> Unit,
        setMaterialMode: (Float) -> Unit
    ) {
        val leafTex = sceneryTex?.foliageCanopy?.takeIf { it != 0 } ?: plantsTexId.takeIf { it != 0 } ?: textures?.parkGrass ?: 0
        val barkTex = sceneryTex?.oakBark?.takeIf { it != 0 } ?: textures?.woodGrain ?: 0
        val pebbleTex = sceneryTex?.pebbleBeach?.takeIf { it != 0 } ?: groundTexId.takeIf { it != 0 } ?: textures?.outdoorGround ?: 0
        val rockTex = limestoneTexId.takeIf { it != 0 } ?: textures?.rockDetail ?: 0
        val stoneTex = sceneryTex?.masonryStone?.takeIf { it != 0 } ?: rockTex
        val roofTex = sceneryTex?.terracottaRoof ?: 0
        val waterTex = sceneryTex?.waterSurface ?: 0

        // 1. Multi-layer 3D Mediterranean limestone hills & distant plateau
        drawMountains()

        // 2. Soft summer cumulus puffs drifting gently against cobalt sky
        bindNoTex()
        setMaterialMode(0f)
        drawCloud(Vec3(30.0f + sin(tSec * 0.08f) * 1.4f, 22.0f, -34.0f), 2.35f)
        drawCloud(Vec3(11.0f + cos(tSec * 0.06f) * 1.2f, 24.0f, -42.0f), 1.65f)

        // 3. Narrow 5–8 m rocky cliff-base terrace + steep ~30 m approach slope + curving switchback trail!
        setMaterialMode(0f)
        if (pebbleTex != 0) bindUvTex(pebbleTex, 1.35f, 0.94f) else bindNoTex()
        drawBalazucSlope(0.95f, 0.91f, 0.84f)
        // Brighter sun-bleached limestone gravel surface on the curving stony trail climbing up the slope
        if (pebbleTex != 0) bindUvTex(pebbleTex, 2.1f, 0.88f) else bindNoTex()
        drawBalazucTrail(1.00f, 0.97f, 0.90f)

        // Far-left wooded hillside framing the cliff shoulder behind the narrow terrace
        if (leafTex != 0) bindUvTex(leafTex, 3.0f, 0.94f)
        setMaterialMode(5f)
        drawTerrainMound(Vec3(-11.0f, -0.8f, -4.5f), 9.6f, 11.4f, 7.6f, 1, 0.56f, 0.72f, 0.42f, 0.96f)
        setMaterialMode(0f)

        // Sculpted angular karst boulders along the narrow terrace lip & flanking the steep stony trail
        if (rockTex != 0) bindUvTex(rockTex, 1.0f, 0.88f)
        val terraceBoulders = listOf(
            Triple(-1.4f, 2.8f, Triple(1.08f, 0.56f, 0.84f)),
            Triple(2.8f, 4.4f, Triple(0.66f, 0.34f, 0.52f)),
            Triple(7.8f, 5.2f, Triple(0.58f, 0.30f, 0.48f)),
            Triple(14.8f, 4.6f, Triple(0.76f, 0.40f, 0.60f)),
            Triple(20.6f, 4.2f, Triple(0.84f, 0.44f, 0.66f)),
            Triple(25.2f, 4.6f, Triple(0.92f, 0.48f, 0.72f)),
            // Scattered scree/talus limestone rocks down the steep approach slope (clear of trail center!)
            Triple(5.4f, 11.4f, Triple(0.88f, 0.48f, 0.70f)),
            Triple(19.6f, 10.8f, Triple(0.94f, 0.52f, 0.74f)),
            Triple(3.6f, 19.2f, Triple(1.12f, 0.60f, 0.86f)),
            Triple(21.4f, 18.6f, Triple(1.05f, 0.56f, 0.82f)),
            Triple(17.8f, 24.4f, Triple(0.84f, 0.44f, 0.68f)),
            Triple(6.2f, 26.8f, Triple(0.96f, 0.50f, 0.78f))
        )
        terraceBoulders.forEachIndexed { idx, (bx, bz, sc) ->
            val by = BalazucSceneryHelper.groundHeight(bx, bz) + sc.second * 0.25f
            drawBoulder(Vec3(bx, by, bz), sc.first, sc.second, sc.third, idx * 59f, idx % 2, 0.94f, 0.91f, 0.84f)
        }

        // Subtle limestone stepping stones & low scree boulders framing the sharp zig-zag switchback turns
        for (s in 1..20) {
            val t = s / 21.0f
            val pt = BalazucSceneryHelper.trailPoint(t)
            val tang = BalazucSceneryHelper.trailTangent(t)
            val right = Vec3(-tang.z, 0f, tang.x).normalized()
            val side = if (s % 2 == 0) 1f else -1f
            val rPos = pt + right * (side * 1.12f)
            val ry = BalazucSceneryHelper.groundHeight(rPos.x, rPos.z) + 0.11f
            val sc = 0.28f + (s % 3) * 0.09f
            drawBoulder(Vec3(rPos.x, ry, rPos.z), sc * 1.28f, sc * 0.72f, sc * 0.96f, s * 43f, s % 2, 0.96f, 0.93f, 0.86f)
        }

        // 4. Emerald Ardèche river brought closer into view alongside the tapered right cliff shoulder!
        if (waterTex != 0) bindUvTex(waterTex, 1.0f, 1.0f) else bindNoTex()
        setMaterialMode(4f)
        drawWater(Vec3(32.5f, -1.65f, -10.0f), 24.0f, 78.0f, 0.10f, 0.45f, 0.38f)
        setMaterialMode(0f)

        // Sculpted pebble riverbanks framing both shores behind the cliff & across toward the village
        if (pebbleTex != 0) bindUvTex(pebbleTex, 2.8f, 0.95f)
        drawTerrainMound(Vec3(22.4f, -1.62f, -11.5f), 4.2f, 0.42f, 10.5f, 0, 0.95f, 0.92f, 0.85f, 0.94f)
        drawTerrainMound(Vec3(42.6f, -1.62f, -11.5f), 5.6f, 0.50f, 14.5f, 0, 0.94f, 0.90f, 0.83f, 0.94f)

        // 5. True open-arch masonry stone bridge (Pont de Balazuc) clearly framed right beside the crag!
        renderBalazucBridge(stoneTex, bindUvTex, bindNoTex, drawBox, drawBridgeArchBay)

        // 6. Medieval cliffside village of Balazuc closer across the emerald river!
        renderBalazucVillage(rockTex, stoneTex, roofTex, leafTex, bindUvTex, bindNoTex, setMaterialMode, drawBox, drawBoulder, drawFoliage, drawGableRoof, drawCone)

        // 7. Distant twin limestone pinnacles ("rochers") rising beside the village against cobalt sky
        if (leafTex != 0) bindUvTex(leafTex, 2.0f, 0.95f)
        setMaterialMode(5f)
        drawFoliage(Vec3(45.6f, 2.8f, -13.6f), 7.2f, 4.8f, 6.2f, 15f, 0, 0.46f, 0.64f, 0.36f)
        drawFoliage(Vec3(49.2f, 3.6f, -17.8f), 7.0f, 5.4f, 6.0f, 70f, 0, 0.42f, 0.60f, 0.34f)
        setMaterialMode(0f)
        if (rockTex != 0) bindUvTex(rockTex, 1.2f, 0.88f)
        drawBoulder(Vec3(45.4f, 7.6f, -14.2f), 2.0f, 3.6f, 1.7f, 22f, 0, 0.90f, 0.87f, 0.80f)
        drawCone(Vec3(45.4f, 10.0f, -14.2f), 1.5f, 2.1f, 0.90f, 0.88f, 0.82f, 0.95f)
        drawBoulder(Vec3(48.8f, 8.8f, -16.8f), 1.75f, 4.6f, 1.55f, -35f, 1, 0.93f, 0.90f, 0.83f)
        drawCone(Vec3(48.8f, 11.9f, -16.8f), 1.3f, 2.4f, 0.94f, 0.91f, 0.84f, 0.94f)

        // 8. Moved-back shade oaks (sightline x=4.0..20.5, z<14.0 kept clear!), shade spots, reeds & crest shrubs
        renderBalazucVegetation(
            leafTex = leafTex,
            barkTex = barkTex,
            bindUvTex = bindUvTex,
            bindNoTex = bindNoTex,
            setMaterialMode = setMaterialMode,
            drawCyl = drawCyl,
            drawTrunk = drawTrunk,
            drawFoliage = drawFoliage,
            drawReeds = drawReeds,
            drawShadeSpot = drawShadeSpot
        )

        // Ground climbing gear resting along the narrow plateau near Group 1 & Group 2
        bindNoTex()
        setMaterialMode(0f)
        val bagY = BalazucSceneryHelper.groundHeight(1.78f, 4.72f) + 0.16f
        val chalkY = BalazucSceneryHelper.groundHeight(2.45f, 4.82f) + 0.09f
        val ropeBagY = BalazucSceneryHelper.groundHeight(21.85f, 3.85f) + 0.18f
        drawSphere(Vec3(1.78f, bagY, 4.72f), 0.21f, 0.26f, 0.36f, 0.42f, 0.90f)
        drawSphere(Vec3(2.45f, chalkY, 4.82f), 0.12f, 0.88f, 0.42f, 0.20f, 0.88f)
        drawSphere(Vec3(21.85f, ropeBagY, 3.85f), 0.22f, 0.62f, 0.28f, 0.24f, 0.92f)

        // 9. Nine refined sculpted climbers (ALL on the ground, calm minimal motion, full climbing gear!)
        drawBalazucPeople(tSec)

        // 10. Hero 3D solid Balazuc sunlit south-wall limestone cliff
        drawRockCliff()
        bindNoTex()
    }

    private fun renderBalazucBridge(
        stoneTex: Int,
        bindUvTex: (Int, Float, Float) -> Unit,
        bindNoTex: () -> Unit,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawBridgeArchBay: (Vec3, Float, Float, Float, Float, Float, Float) -> Unit
    ) {
        val bridgeZ = -7.8f
        val bridgeStartX = 20.5f
        val bridgeEndX = 39.5f
        val bridgeMidX = (bridgeStartX + bridgeEndX) * 0.5f
        val span = bridgeEndX - bridgeStartX

        // Warm pale cream-ochre ashlar limestone masonry bridge!
        if (stoneTex != 0) bindUvTex(stoneTex, 2.2f, 0.94f)
        // Continuous roadway slab & sunlit parapets resting flush on the 5 vaulted arches
        drawBox(Vec3(bridgeMidX, 2.98f, bridgeZ), span + 2.0f, 0.42f, 2.66f, 0.96f, 0.90f, 0.80f, 0.93f)
        drawBox(Vec3(bridgeMidX, 3.42f, bridgeZ + 1.19f), span + 2.0f, 0.48f, 0.26f, 0.98f, 0.92f, 0.82f, 0.92f)
        drawBox(Vec3(bridgeMidX, 3.42f, bridgeZ - 1.19f), span + 2.0f, 0.48f, 0.26f, 0.92f, 0.86f, 0.76f, 0.92f)

        // Stone abutments anchoring cleanly below water level (-1.65f) into both riverbanks
        drawBox(Vec3(bridgeStartX - 0.8f, 0.60f, bridgeZ), 3.2f, 5.0f, 3.1f, 0.92f, 0.86f, 0.76f, 0.95f)
        drawBox(Vec3(bridgeEndX + 0.8f, 0.60f, bridgeZ), 3.2f, 5.0f, 3.1f, 0.92f, 0.86f, 0.76f, 0.95f)

        // 5 true hollow vaulted masonry arch bays (open undersides reveal the emerald river at y=-1.65f!)
        val bayCount = 5
        val bayWidth = span / bayCount
        if (stoneTex != 0) bindUvTex(stoneTex, 1.4f, 0.94f)
        for (i in 0 until bayCount) {
            val bayX = bridgeStartX + bayWidth * (i + 0.5f)
            drawBridgeArchBay(Vec3(bayX, -1.05f, bridgeZ), bayWidth, 3.85f, 2.55f, 0.95f, 0.89f, 0.79f)
        }

        // Masonry piers plunging deep below the river surface with chamfered cutwaters
        for (i in 1 until bayCount) {
            val px = bridgeStartX + bayWidth * i
            drawBox(Vec3(px, -1.45f, bridgeZ), 0.96f, 1.90f, 2.75f, 0.88f, 0.82f, 0.72f, 0.95f)
            drawBox(Vec3(px, -1.52f, bridgeZ + 1.44f), 0.66f, 1.72f, 0.66f, 0.86f, 0.80f, 0.70f, 0.95f)
            drawBox(Vec3(px, -1.52f, bridgeZ - 1.44f), 0.66f, 1.72f, 0.66f, 0.82f, 0.76f, 0.66f, 0.95f)
        }
        bindNoTex()
    }

    private fun renderBalazucVillage(
        rockTex: Int,
        stoneTex: Int,
        roofTex: Int,
        leafTex: Int,
        bindUvTex: (Int, Float, Float) -> Unit,
        bindNoTex: () -> Unit,
        setMaterialMode: (Float) -> Unit,
        drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawBoulder: (Vec3, Float, Float, Float, Float, Int, Float, Float, Float) -> Unit,
        drawFoliage: (Vec3, Float, Float, Float, Float, Int, Float, Float, Float) -> Unit,
        drawGableRoof: (Vec3, Float, Float, Float, Float, Float, Float) -> Unit,
        drawCone: (Vec3, Float, Float, Float, Float, Float, Float) -> Unit
    ) {
        // 1. Stratified limestone cliff pedestal rising straight from the river supporting Balazuc village
        if (rockTex != 0) bindUvTex(rockTex, 1.6f, 0.90f)
        drawBox(Vec3(33.5f, 2.3f, -20.5f), 23.5f, 9.0f, 9.6f, 0.92f, 0.88f, 0.80f, 0.95f)
        drawBoulder(Vec3(24.6f, 2.8f, -18.8f), 5.4f, 4.8f, 5.0f, 14f, 0, 0.90f, 0.86f, 0.78f)
        drawBoulder(Vec3(41.8f, 3.2f, -19.4f), 6.0f, 5.2f, 5.2f, -21f, 1, 0.88f, 0.84f, 0.77f)
        drawBox(Vec3(33.5f, 6.75f, -15.8f), 21.0f, 0.72f, 1.4f, 0.96f, 0.91f, 0.82f, 0.93f)

        // Lush dark Mediterranean shrubs clinging beneath the village ramparts
        if (leafTex != 0) bindUvTex(leafTex, 1.4f, 0.96f)
        setMaterialMode(5f)
        val cliffGreens = listOf(
            Triple(23.2f, 1.3f, -15.3f) to 2.0f,
            Triple(27.2f, 0.9f, -14.9f) to 1.8f,
            Triple(31.8f, 1.5f, -15.2f) to 2.0f,
            Triple(36.6f, 1.0f, -15.0f) to 2.1f,
            Triple(40.8f, 1.6f, -15.5f) to 2.2f
        )
        cliffGreens.forEachIndexed { idx, (pos, sc) ->
            drawFoliage(Vec3(pos.first, pos.second, pos.third), sc * 1.24f, sc * 0.82f, sc * 0.94f, idx * 49f, 2, 0.48f, 0.66f, 0.36f)
        }
        setMaterialMode(0f)

        // 2. Ashlar stone rampart & retaining wall
        if (stoneTex != 0) bindUvTex(stoneTex, 2.6f, 0.92f)
        drawBox(Vec3(33.2f, 7.80f, -16.0f), 19.0f, 1.6f, 1.2f, 0.94f, 0.86f, 0.73f, 0.94f)
        bindNoTex()
        for (i in 0 until 6) {
            val ax = 25.8f + i * 2.95f
            drawBox(Vec3(ax, 7.45f, -15.38f), 1.30f, 1.15f, 0.16f, 0.22f, 0.19f, 0.17f, 0.96f)
        }

        // 3. Tiered medieval golden-ochre stone houses with pitched terracotta barrel-tile gable roofs!
        data class House(val x: Float, val y: Float, val z: Float, val w: Float, val h: Float, val d: Float, val shade: Float)
        val houses = listOf(
            House(24.8f, 9.7f, -16.8f, 2.3f, 2.6f, 2.1f, 0.96f),
            House(27.2f, 10.0f, -16.5f, 2.5f, 3.1f, 2.3f, 1.02f),
            House(29.9f, 9.6f, -16.7f, 2.6f, 2.5f, 2.1f, 0.92f),
            House(32.7f, 10.3f, -16.6f, 2.4f, 3.6f, 2.2f, 0.98f),
            House(35.3f, 9.9f, -16.7f, 2.7f, 2.9f, 2.3f, 1.04f),
            House(38.1f, 9.7f, -16.6f, 2.3f, 2.6f, 2.1f, 0.94f),
            House(40.7f, 10.0f, -17.1f, 2.6f, 3.2f, 2.3f, 0.98f),
            House(26.1f, 11.7f, -19.0f, 2.4f, 2.9f, 2.3f, 1.00f),
            House(28.8f, 12.1f, -19.3f, 2.6f, 3.4f, 2.4f, 0.95f),
            House(34.5f, 12.2f, -19.1f, 2.6f, 3.3f, 2.3f, 1.02f),
            House(37.4f, 11.8f, -19.2f, 2.6f, 2.9f, 2.2f, 0.92f),
            House(40.0f, 12.0f, -19.5f, 2.3f, 3.0f, 2.1f, 0.97f)
        )
        for (h in houses) {
            if (stoneTex != 0) bindUvTex(stoneTex, 1.2f, 0.92f)
            drawBox(Vec3(h.x, h.y, h.z), h.w, h.h, h.d, 0.96f * h.shade, 0.87f * h.shade, 0.72f * h.shade, 0.94f)

            if (roofTex != 0) bindUvTex(roofTex, 1.0f, 0.94f) else bindNoTex()
            drawGableRoof(
                Vec3(h.x, h.y + h.h * 0.5f, h.z),
                h.w * 1.08f,
                0.86f,
                h.d * 1.08f,
                0.96f * h.shade,
                0.90f * h.shade,
                0.86f * h.shade
            )

            bindNoTex()
            drawBox(Vec3(h.x - h.w * 0.22f, h.y + h.h * 0.16f, h.z + h.d * 0.5f + 0.03f), 0.28f, 0.42f, 0.08f, 0.16f, 0.15f, 0.16f, 0.90f)
            drawBox(Vec3(h.x + h.w * 0.22f, h.y + h.h * 0.16f, h.z + h.d * 0.5f + 0.03f), 0.28f, 0.42f, 0.08f, 0.16f, 0.15f, 0.16f, 0.90f)
            if (h.h > 2.8f) {
                drawBox(Vec3(h.x, h.y - h.h * 0.18f, h.z + h.d * 0.5f + 0.03f), 0.30f, 0.40f, 0.08f, 0.18f, 0.16f, 0.16f, 0.90f)
            }
        }

        // 4. Square Romanesque Church Bell Tower (Clocher) & Castle Donjon
        if (stoneTex != 0) bindUvTex(stoneTex, 1.4f, 0.94f)
        drawBox(Vec3(31.8f, 13.4f, -18.9f), 2.25f, 6.2f, 2.25f, 0.96f, 0.88f, 0.74f, 0.93f)
        bindNoTex()
        drawBox(Vec3(31.42f, 15.35f, -17.74f), 0.36f, 0.72f, 0.08f, 0.14f, 0.13f, 0.15f, 0.92f)
        drawBox(Vec3(32.18f, 15.35f, -17.74f), 0.36f, 0.72f, 0.08f, 0.14f, 0.13f, 0.15f, 0.92f)
        if (roofTex != 0) bindUvTex(roofTex, 1.6f, 0.94f)
        drawCone(Vec3(31.8f, 16.5f, -18.9f), 1.60f, 2.05f, 0.94f, 0.88f, 0.82f, 0.90f)

        if (stoneTex != 0) bindUvTex(stoneTex, 1.4f, 0.94f)
        drawBox(Vec3(38.0f, 13.1f, -18.2f), 2.00f, 4.9f, 2.00f, 0.92f, 0.83f, 0.69f, 0.94f)
        if (roofTex != 0) bindUvTex(roofTex, 1.2f, 0.94f)
        drawGableRoof(Vec3(38.0f, 15.55f, -18.2f), 2.25f, 0.72f, 2.25f, 0.92f, 0.86f, 0.80f)
        bindNoTex()
    }

    private fun renderBalazucVegetation(
        leafTex: Int,
        barkTex: Int,
        bindUvTex: (Int, Float, Float) -> Unit,
        bindNoTex: () -> Unit,
        setMaterialMode: (Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawTrunk: (Vec3, Float, Float, Float, Float, Float, Float) -> Unit,
        drawFoliage: (Vec3, Float, Float, Float, Float, Int, Float, Float, Float) -> Unit,
        drawReeds: (Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawShadeSpot: (Vec3, Float, Float, Float) -> Unit
    ) {
        // A. Holm oaks pushed BACK from the climbing face (sightline x in 4.0..20.5, z < 14.0 stays completely clear!)
        data class TreeSpot(val x: Float, val z: Float, val scale: Float, val customY: Float? = null, val castShade: Boolean = true)
        val oaks = listOf(
            // Outer terrace edge shade trees (left & right flanks — flat terrace gets crisp dappled shade pools!)
            TreeSpot(-2.2f, 4.6f, 1.65f, castShade = true),
            TreeSpot(0.6f, 6.5f, 1.52f, castShade = true),
            TreeSpot(24.4f, 6.0f, 1.50f, castShade = true),
            TreeSpot(26.8f, 4.8f, 1.62f, castShade = true),
            // Lower steep-slope oaks flanking the curving switchback trail (z > 13.5, no flat disc on steep slope)
            TreeSpot(4.2f, 16.5f, 1.62f, castShade = false),
            TreeSpot(7.6f, 23.2f, 1.70f, castShade = false),
            TreeSpot(2.2f, 26.4f, 1.82f, castShade = false),
            TreeSpot(20.8f, 15.8f, 1.58f, castShade = false),
            TreeSpot(22.6f, 22.8f, 1.74f, castShade = false),
            TreeSpot(19.8f, 28.6f, 1.85f, castShade = false),
            // Far riverbank oaks framing the bridge & village across the emerald water
            TreeSpot(41.8f, -3.5f, 1.72f, customY = -1.55f, castShade = false),
            TreeSpot(44.2f, -9.8f, 1.95f, customY = -1.55f, castShade = false)
        )

        // Cool dappled shade pools directly beneath terrace-edge & trail-flanking oaks
        bindNoTex()
        setMaterialMode(0f)
        for (tree in oaks) {
            if (!tree.castShade) continue
            val sy = BalazucSceneryHelper.groundHeight(tree.x, tree.z) + 0.055f
            drawShadeSpot(Vec3(tree.x, sy, tree.z), 1.85f * tree.scale, 1.45f * tree.scale, 0.34f)
        }
        // Broad cozy dappled shade pool extending over the left plateau shade group (#1–#3)
        val restShadeY = BalazucSceneryHelper.groundHeight(1.65f, 5.05f) + 0.055f
        drawShadeSpot(Vec3(1.65f, restShadeY, 5.05f), 2.85f, 1.95f, 0.36f)

        oaks.forEachIndexed { idx, tree ->
            val gy = tree.customY ?: BalazucSceneryHelper.groundHeight(tree.x, tree.z)
            val base = Vec3(tree.x, gy - 0.08f, tree.z)
            val sc = tree.scale

            setMaterialMode(0f)
            if (barkTex != 0) bindUvTex(barkTex, 1.0f, 0.94f)
            val leanX = if (tree.x < 12f) 0.20f * sc else -0.18f * sc
            drawTrunk(base, 0.145f * sc, 2.05f * sc, idx * 71f, 0.70f, 0.60f, 0.48f)
            drawCyl(base + Vec3(leanX * 0.45f, 1.15f * sc, 0f), base + Vec3(-0.78f * sc, 1.88f * sc, 0.22f * sc), 0.058f * sc, 0.64f, 0.54f, 0.42f, 0.96f)
            drawCyl(base + Vec3(leanX * 0.55f, 1.28f * sc, 0f), base + Vec3(0.74f * sc, 1.96f * sc, -0.16f * sc), 0.055f * sc, 0.64f, 0.54f, 0.42f, 0.96f)

            setMaterialMode(5f)
            if (leafTex != 0) bindUvTex(leafTex, 1.28f, 0.96f)
            drawFoliage(base + Vec3(-0.58f * sc, 2.05f * sc, 0.16f * sc), 1.02f * sc, 0.74f * sc, 0.94f * sc, idx * 37f, 0, 0.50f, 0.70f, 0.35f)
            drawFoliage(base + Vec3(0.64f * sc, 2.15f * sc, -0.12f * sc), 1.08f * sc, 0.78f * sc, 0.96f * sc, idx * 83f, 0, 0.60f, 0.80f, 0.40f)
            drawFoliage(base + Vec3(0.06f * sc, 2.66f * sc, 0.04f * sc), 1.22f * sc, 0.88f * sc, 1.10f * sc, idx * 131f, 1, 0.70f, 0.88f, 0.46f)
        }

        // B. Holm oak & garrigue tufts spilling across Balazuc's jagged limestone crest!
        if (leafTex != 0) bindUvTex(leafTex, 1.35f, 0.96f)
        setMaterialMode(5f)
        val crestXs = floatArrayOf(0.5f, 2.4f, 4.5f, 6.8f, 9.2f, 11.4f, 14.5f, 16.6f, 18.8f, 21.4f, 23.8f)
        for ((idx, x) in crestXs.withIndex()) {
            val cy = BalazucGeometry.crestY(x) + 0.24f
            val sz = 0.72f + (idx % 3) * 0.26f
            val shade = 0.76f + (idx % 4) * 0.07f
            drawFoliage(Vec3(x, cy, -2.0f - (idx % 2) * 0.6f), sz * 1.36f, sz * 0.80f, sz * 1.10f, idx * 57f, 2, 0.54f * shade, 0.72f * shade, 0.36f * shade)
            drawFoliage(Vec3(x + 0.40f * sz, cy + 0.30f * sz, -2.6f), sz * 0.92f, sz * 0.62f, sz * 0.82f, idx * 97f, 0, 0.64f * shade, 0.82f * shade, 0.42f * shade)
        }

        // C. Small gnarled boxwood/oak tufts clinging directly to wall ledges & cracks (like reference photos!)
        val ledgeShrubs = listOf(
            Triple(1.2f, 7.6f, 0.52f),
            Triple(4.8f, 11.8f, 0.48f),
            Triple(9.6f, 12.6f, 0.46f),
            Triple(12.2f, 8.9f, 0.42f),
            Triple(19.8f, 10.6f, 0.50f),
            Triple(23.6f, 6.2f, 0.56f)
        )
        ledgeShrubs.forEachIndexed { idx, (lx, ly, sc) ->
            drawFoliage(Vec3(lx, ly, 0.22f), sc * 1.18f, sc * 0.72f, sc * 0.72f, idx * 79f, 2, 0.52f, 0.70f, 0.34f)
        }

        // C2. Lush Mediterranean bushes, boxwood & garrigue shrubs winding right along the steep zig-zag trail!
        if (leafTex != 0) bindUvTex(leafTex, 1.32f, 0.96f)
        setMaterialMode(5f)
        for (i in 1..26) {
            val t = i / 27.0f
            val pt = BalazucSceneryHelper.trailPoint(t)
            val tang = BalazucSceneryHelper.trailTangent(t)
            val right = Vec3(-tang.z, 0f, tang.x).normalized()
            val side = if (i % 2 == 0) 1f else -1f
            val latDist = 1.48f + (i % 3) * 0.42f
            val bx = pt.x + right.x * side * latDist
            val bz = pt.z + right.z * side * latDist
            // Keep upper plateau lip low & tidy so climbers on the route remain completely unobstructed
            if (bz < 7.2f && bx in 4.0f..20.5f) continue
            val by = BalazucSceneryHelper.groundHeight(bx, bz)
            val bushScale = if (bz < 12.0f) 0.58f + (i % 2) * 0.16f else 0.78f + (i % 3) * 0.26f
            val shade = 0.78f + (i % 4) * 0.08f
            val variant = i % 3
            drawFoliage(
                Vec3(bx, by + bushScale * 0.42f, bz),
                bushScale * 1.32f,
                bushScale * 0.80f,
                bushScale * 1.14f,
                i * 47f,
                variant,
                0.48f * shade,
                0.70f * shade,
                0.34f * shade
            )
            // Secondary smaller companion shrub cluster on select bends for dense natural hillside cover
            if (i % 3 == 0 && bz > 10.5f) {
                val ox = pt.x - right.x * side * (1.72f + (i % 2) * 0.55f)
                val oz = pt.z - right.z * side * (1.72f + (i % 2) * 0.55f)
                val oy = BalazucSceneryHelper.groundHeight(ox, oz)
                val sc2 = bushScale * 0.78f
                drawFoliage(
                    Vec3(ox, oy + sc2 * 0.36f, oz),
                    sc2 * 1.24f,
                    sc2 * 0.74f,
                    sc2 * 1.05f,
                    i * 83f,
                    2,
                    0.56f * shade,
                    0.76f * shade,
                    0.38f * shade
                )
            }
        }

        // D. Riverside reed clumps lining the closer emerald riverbanks at y=-1.56f
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        val reedSpots = listOf(
            Triple(21.8f, -1.56f, -1.8f) to 1.02f,
            Triple(22.4f, -1.56f, -4.8f) to 0.98f,
            Triple(22.0f, -1.56f, -11.4f) to 1.10f,
            Triple(40.6f, -1.56f, -3.6f) to 1.08f,
            Triple(41.2f, -1.56f, -11.8f) to 1.04f,
            Triple(41.6f, -1.56f, -14.2f) to 0.96f
        )
        reedSpots.forEachIndexed { idx, (pos, sc) ->
            drawReeds(Vec3(pos.first, pos.second, pos.third), sc, idx * 53f, 0.54f, 0.74f, 0.34f)
        }
        GLES30.glEnable(GLES30.GL_CULL_FACE)

        setMaterialMode(0f)
        bindNoTex()
    }
}
