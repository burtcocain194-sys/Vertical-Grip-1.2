package com.example.engine3d

import com.example.model.ArchSide
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Single mathematical source of truth for the Pont d'Arc natural limestone bridge
 * (Vallon-Pont-d'Arc, Ardèche, France).
 *
 * Proportions and geological features are modeled faithfully after the reference photos:
 * - Asymmetric rounded-vault arch opening spanning cleanly over the emerald Ardèche river
 * - Massive pale cream-grey left buttress with dark basal cave alcove at water level
 * - Thick overhanging limestone bridge crown draped in dark Mediterranean holm oak & garrigue
 * - Towering blocky right pier with a signature horizontal bedding shelf (~1/3 up),
 *   vertical dark karst runoff streaks, and an upper oval karst cave pocket
 * - True hollow tunnel connecting the sunlit SOUTH face (kayak beach) and NORTH face (gorge)
 */
object PontDarcGeometry {
    const val CRAG_ID = "pont_darc"
    const val WORLD_WIDTH = 26.0f
    const val WORLD_HEIGHT = 15.8f

    // Arch opening in canonical SOUTH coordinates (mirrored horizontally on NORTH side!)
    const val ARCH_CENTER_X_SOUTH = 12.6f
    const val ARCH_LEFT_FOOT_SOUTH = 8.4f
    const val ARCH_RIGHT_FOOT_SOUTH = 16.8f
    const val ARCH_HALF_SPAN = 4.2f
    const val ARCH_CROWN_Y = 7.05f

    /** Convert local X (where active climbing face faces +Z) into canonical SOUTH X. */
    fun toCanonicalX(x: Float, side: ArchSide): Float =
        if (side == ArchSide.SOUTH) x else (WORLD_WIDTH - x)

    fun archCenterX(side: ArchSide): Float =
        if (side == ArchSide.SOUTH) ARCH_CENTER_X_SOUTH else (WORLD_WIDTH - ARCH_CENTER_X_SOUTH)

    /**
     * Exact jagged natural skyline crest height Y(x) matching the Pont d'Arc photos:
     * tall flanking gorge shoulders, sculpted left pinnacle, saddle dip, broad rocky bridge span,
     * and blocky right tower rising into the Ardèche canyon wall.
     */
    fun crestY(x: Float, side: ArchSide): Float {
        val cx = toCanonicalX(x, side)
        var y = 13.0f
        // Left dramatic rocky pinnacle (visible in aerial & riverbend photos)
        y += 2.35f * exp(-((cx - 2.6f) * (cx - 2.6f)) / 5.6f)
        // Slight rocky notch between left pinnacle and arch shoulder
        y -= 0.72f * exp(-((cx - 6.3f) * (cx - 6.3f)) / 3.4f)
        // Slightly raised bridge crown shoulder left of apex
        y += 0.68f * exp(-((cx - 10.6f) * (cx - 10.6f)) / 5.8f)
        // Slight central bridge dip giving the classic organic saddle silhouette
        y -= 0.38f * exp(-((cx - 13.6f) * (cx - 13.6f)) / 3.0f)
        // Blocky rising right buttress / canyon massif
        y += 2.55f * exp(-((cx - 22.8f) * (cx - 22.8f)) / 14.0f)
        // Smooth steep rise on far outer flanks into flanking gorge cliffs
        if (cx < 0.8f) {
            val t = (0.8f - cx).coerceIn(0f, 8f)
            y += t * 0.52f
        } else if (cx > 25.0f) {
            val t = (cx - 25.0f).coerceIn(0f, 8f)
            y += t * 0.58f
        }
        // Fine craggy limestone skyline serrations
        y += sin(cx * 0.92f + 0.4f) * 0.30f
        y += sin(cx * 2.15f - 1.1f) * 0.16f
        y += cos(cx * 4.10f + 0.7f) * 0.08f
        return y.coerceIn(11.4f, 18.8f)
    }

    /**
     * Exact asymmetric arch opening ceiling height Y(x) for the hollow river passage.
     * Returns <= 0 if X is outside the open arch span (solid rock pier down to the river).
     */
    fun archCeilingY(x: Float, side: ArchSide): Float {
        val cx = toCanonicalX(x, side)
        // Slightly narrower opening at the water; asymmetric crown shifted left (~12.1m)
        val u = (cx - ARCH_CENTER_X_SOUTH) / ARCH_HALF_SPAN
        if (abs(u) >= 1.0f) return -1.0f

        // Smooth asymmetric vault shaping matching front elevation photo IMG_265cf71b:
        // left wall rises steeper with rounded upper bend; right wall slopes cleanly diagonally.
        val skewed = if (u < 0f) {
            val t = (-u).coerceIn(0f, 1f)
            // Steep left wall bending gracefully into crown
            1.0f - Math.pow(t.toDouble(), 2.35).toFloat()
        } else {
            val t = u.coerceIn(0f, 1f)
            // Cleaner diagonal sweep on the right side
            1.0f - Math.pow(t.toDouble(), 1.62).toFloat()
        }

        // Organic scalloped limestone ceiling bumps & slight flat crown vault
        val crownFlatten = 1.0f - 0.08f * exp(-(u * u) / 0.14f)
        val bumps = sin(cx * 1.45f) * 0.22f + cos(cx * 2.8f + 0.5f) * 0.11f
        // Iconic right-side overhang notch partway up the inner slope
        val rightNotch = -0.36f * exp(-((cx - 15.0f) * (cx - 15.0f)) / 0.85f)
        // Slight undercut cavern widen at water level on left foot
        val leftCaveFlare = if (cx in 7.8f..9.5f) {
            0.35f * sin(((cx - 7.8f) / 1.7f).coerceIn(0f, 1f) * PI.toFloat())
        } else 0f

        return (ARCH_CROWN_Y * skewed.coerceAtLeast(0f) * crownFlatten + bumps * (1f - abs(u)) + rightNotch + leftCaveFlare)
    }

    /** Returns true if (x, y) lies strictly inside the open hollow tunnel under Pont d'Arc. */
    fun isInsideArchHole(x: Float, y: Float, side: ArchSide, margin: Float = 0f): Boolean {
        val ceil = archCeilingY(x, side)
        if (ceil <= 0f) return false
        return y < (ceil + margin)
    }

    /** Returns true if (x, y) is above the natural rocky skyline crest of Pont d'Arc. */
    fun isAboveCrest(x: Float, y: Float, side: ArchSide, margin: Float = 0f): Boolean {
        return y > (crestY(x, side) - margin)
    }

    /** Signed distance approx to the arch opening border (0 on rim, >0 inside solid bridge rock). */
    fun distanceFromArchEdge(x: Float, y: Float, side: ArchSide): Float {
        val cx = toCanonicalX(x, side)
        val ceil = archCeilingY(x, side)
        if (ceil > 0f && y >= ceil) {
            return y - ceil
        }
        val dxLeft = ARCH_LEFT_FOOT_SOUTH - cx
        val dxRight = cx - ARCH_RIGHT_FOOT_SOUTH
        val edgeX = if (cx < ARCH_CENTER_X_SOUTH) dxLeft else dxRight
        // Also approximate radial gap near inner shoulder
        if (edgeX > 0f) return edgeX
        return if (ceil > 0f) (y - ceil) else 4f
    }

    /**
     * Exact limestone bridge thickness (meters, front-to-back) at canonical (x, y).
     * Massive solid piers flare wider into the riverbanks while the arch crown stays a bold 5.6-6.8m thick.
     */
    fun bridgeThickness(x: Float, y: Float, side: ArchSide): Float {
        val cx = toCanonicalX(x, side)
        val u = (cx - ARCH_CENTER_X_SOUTH) / 5.4f
        val crownSlim = exp(-(u * u)) * smoothstep(2.0f, 7.5f, y)
        var t = 7.4f - 1.55f * crownSlim
        // Pier bases flare outward near water for rock-solid monumental grounding
        val baseFlare = (1f - smoothstep(0.0f, 3.2f, y)) * 1.15f
        t += baseFlare
        // Slight thickening toward the massive outer gorge walls
        if (cx < 3.5f) t += (3.5f - cx) * 0.45f
        if (cx > 22.0f) t += (cx - 22.0f) * 0.48f
        // Subtle organic rock belly undulation
        t += sin(cx * 0.55f + y * 0.40f) * 0.35f
        return t.coerceIn(4.8f, 11.2f)
    }

    /**
     * Signature geological macro-relief added to the Pont d'Arc face Z (both SOUTH and NORTH faces
     * have distinct authentic Ardèche karst features!).
     */
    fun geologicalReliefZ(x: Float, y: Float, side: ArchSide): Float {
        val cx = toCanonicalX(x, side)
        var dz = 0f

        if (side == ArchSide.SOUTH) {
            // 1. Massive rounded pale left buttress protruding toward camera near lower wall
            dz += 0.62f * exp(-((cx - 4.2f) * (cx - 4.2f)) / 10.5f) * (1f - smoothstep(7.5f, 14.5f, y))
            // 2. Iconic dark basal cave alcove right at the left inner water corner
            val alcoveDist = ((cx - 7.85f) / 1.45f).let { it * it } + ((y - 1.15f) / 1.45f).let { it * it }
            if (alcoveDist < 2.2f) {
                dz -= 1.35f * exp(-alcoveDist * 1.35f)
            }
            // 3. Signature sharp horizontal bedding shelf running across the right pier (~4.45m)
            if (cx > 16.0f && cx < 25.8f) {
                val shelfFade = smoothstep(16.0f, 17.6f, cx)
                val shelfDist = y - 4.45f
                if (shelfDist < 0f) {
                    dz -= 0.42f * shelfFade * exp(-(shelfDist * shelfDist) / 0.14f)
                } else {
                    dz += 0.30f * shelfFade * exp(-(shelfDist * shelfDist) / 0.22f)
                }
            }
            // 4. Secondary crisp horizontal limestone stratum on right pier (~8.1m)
            if (cx > 15.2f && cx < 25.2f) {
                val s2 = y - 8.15f
                dz += 0.22f * smoothstep(15.2f, 17.0f, cx) * exp(-(s2 * s2) / 0.18f)
            }
            // 5. Recessed upper oval karst cave pocket on the right cliff face (IMG_265cf71b)
            val upperCave = ((cx - 21.8f) / 0.85f).let { it * it } + ((y - 9.45f) / 1.15f).let { it * it }
            if (upperCave < 2.0f) {
                dz -= 0.92f * exp(-upperCave * 1.6f)
            }
            // 6. Smaller dark pocket near lower right pier
            val lowerPocket = ((cx - 20.5f) / 0.65f).let { it * it } + ((y - 1.85f) / 0.65f).let { it * it }
            if (lowerPocket < 2.0f) {
                dz -= 0.58f * exp(-lowerPocket * 1.7f)
            }
            // 7. Vertical karst sinter flutes along the center bridge face
            val bridgeMask = smoothstep(7.2f, 9.8f, cx) * (1f - smoothstep(15.5f, 17.8f, cx)) * smoothstep(6.2f, 8.2f, y)
            dz += sin(cx * 2.8f + sin(y * 0.4f) * 0.5f) * 0.18f * bridgeMask
            // 8. Overhanging lip along the arch opening rim so the vault feels dramatic
            val ceil = archCeilingY(x, side)
            if (ceil > 0f && y > ceil) {
                val dy = y - ceil
                dz += 0.34f * exp(-(dy * dy) / 0.95f)
            }
        } else {
            // NORTH (Schluchtseite) — distinct dramatic sculpted canyon face!
            // 1. Steeper blocky limestone ribs rising above the gorge bend
            dz += 0.55f * exp(-((cx - 5.2f) * (cx - 5.2f)) / 9.2f) * smoothstep(0.5f, 4.0f, y) * (1f - smoothstep(9.5f, 15.0f, y))
            // 2. Prominent diagonal limestone rib sweeping across right-north buttress
            val diag = (y - 3.6f) - (cx - 17.8f) * 0.38f
            dz += 0.38f * smoothstep(15.5f, 18.0f, cx) * exp(-(diag * diag) / 0.42f)
            // 3. Dramatic horizontal canyon seam at y ≈ 6.1m on the left-north pier
            val leftSeam = y - 6.1f
            dz += 0.28f * (1f - smoothstep(7.5f, 9.6f, cx)) * exp(-(leftSeam * leftSeam) / 0.20f)
            // 4. Shaded dihedral cleft on the north right wall
            val cleft = ((cx - 20.6f) / 1.1f).let { it * it } + ((y - 6.8f) / 2.2f).let { it * it }
            if (cleft < 2.2f) {
                dz -= 0.72f * exp(-cleft * 1.4f)
            }
            // 5. Recessed karst undercut on the north left inner shoulder
            val northAlcove = ((cx - 16.5f) / 1.35f).let { it * it } + ((y - 1.35f) / 1.45f).let { it * it }
            if (northAlcove < 2.0f) {
                dz -= 0.88f * exp(-northAlcove * 1.5f)
            }
            // 6. Sculpted vertical fissures across the north bridge face
            val bridgeMask = smoothstep(7.5f, 10.0f, cx) * (1f - smoothstep(15.2f, 17.5f, cx)) * smoothstep(6.0f, 8.2f, y)
            dz += sin(cx * 3.1f - 0.8f) * 0.20f * bridgeMask
            // 7. Bold protruding arch eyebrow above the tunnel opening
            val ceil = archCeilingY(x, side)
            if (ceil > 0f && y > ceil) {
                val dy = y - ceil
                dz += 0.38f * exp(-(dy * dy) / 1.15f)
            }
        }

        // Smooth rocky base apron / river ledge grounding the piers
        if (y < 0.9f) {
            val baseT = 1f - (y / 0.9f)
            dz += baseT * baseT * 0.42f
        }
        return dz
    }

    /**
     * Generates a closed, volumetric, high-resolution 3D mesh for the Pont d'Arc natural bridge:
     * 1. Front climbing face (facing +Z, exact 1:1 UV match to RockSurfaceField grip/chalk map!)
     * 2. Back canyon face (facing -Z, distinct sculpted limestone relief!)
     * 3. Curved hollow inner arch vault / soffit tunnel connecting front & back seamlessly!
     * 4. Outer sculpted crest ridge connecting front & back tops smoothly!
     * 5. Left & right outer cliff flank caps!
     *
     * Returns a pair: (mainCliffMesh using ROCK shader, soffitVaultMesh using warm ochre soffit UV!)
     */
    data class PontDarcMeshBundle(
        val faceMesh: MeshData,    // Front + Back faces (uses limestone rock shader + grip/chalk/shadow map)
        val soffitMesh: MeshData   // Inner arch tunnel ceiling & crest cap (uses warm ochre soffit UV texture)
    )

    fun buildArchMeshes(
        field: RockSurfaceField,
        side: ArchSide,
        cols: Int = 112,
        rows: Int = 68
    ): PontDarcMeshBundle {
        val xMin = -3.8f
        val xMax = WORLD_WIDTH + 3.8f
        val yMin = -0.35f
        val yMax = WORLD_HEIGHT + 1.4f

        val stride = cols + 1
        val frontZ = FloatArray(stride * (rows + 1))
        val backZ = FloatArray(stride * (rows + 1))
        val solid = BooleanArray(stride * (rows + 1))
        val posX = FloatArray(stride * (rows + 1))
        val posY = FloatArray(stride * (rows + 1))

        val otherSide = if (side == ArchSide.SOUTH) ArchSide.NORTH else ArchSide.SOUTH

        for (r in 0..rows) {
            val vFrac = r.toFloat() / rows
            val y = yMin + vFrac * (yMax - yMin)
            for (c in 0..cols) {
                val uFrac = c.toFloat() / cols
                val x = xMin + uFrac * (xMax - xMin)
                val idx = r * stride + c
                posX[idx] = x
                posY[idx] = y

                val insideHole = isInsideArchHole(x, y, side, margin = 0f)
                val aboveTop = y > crestY(x, side) + 0.08f
                solid[idx] = !insideHole && !aboveTop

                // Front climbing face Z comes directly from RockSurfaceField so physics & rendering match 100%!
                val fz = field.surfaceZ(x, y)
                val thick = bridgeThickness(x, y, side)
                // Back face uses distinct opposite-side geological relief so both sides look genuinely sculpted!
                val backRelief = geologicalReliefZ(WORLD_WIDTH - x, y, otherSide) -
                    geologicalReliefZ(x, y, side) * 0.45f
                val bz = fz - thick - backRelief * 0.42f

                frontZ[idx] = fz
                backZ[idx] = minOf(bz, fz - 3.6f)
            }
        }

        // Front & Back face primitive vertex/index buffers (zero boxing, zero GC!)
        val maxFaceVerts = stride * (rows + 1) * 2
        val faceVerts = FloatArray(maxFaceVerts * 8)
        var fvLen = 0
        val faceInds = ShortArray(cols * rows * 12)
        var fiLen = 0

        val frontIdxMap = IntArray(stride * (rows + 1)) { -1 }
        val backIdxMap = IntArray(stride * (rows + 1)) { -1 }

        // Only emit vertices used by at least one solid quad so we stay well inside Short index limit!
        val vertexUsed = BooleanArray(stride * (rows + 1))
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val i0 = r * stride + c
                val i1 = i0 + 1
                val i2 = i0 + stride
                val i3 = i2 + 1
                // Keep quad if at least 3 corners are solid, snapping hole-edge corners onto exact arch border!
                val count = (if (solid[i0]) 1 else 0) + (if (solid[i1]) 1 else 0) +
                    (if (solid[i2]) 1 else 0) + (if (solid[i3]) 1 else 0)
                if (count >= 3 && !(isInsideArchHole(posX[i0], posY[i0], side) && isInsideArchHole(posX[i3], posY[i3], side))) {
                    // Snap any slightly-out-of-bounds vertex smoothly onto arch ceiling / crest? Better: emit crisp solid quads only
                    if (solid[i0] && solid[i1] && solid[i2] && solid[i3]) {
                        vertexUsed[i0] = true; vertexUsed[i1] = true; vertexUsed[i2] = true; vertexUsed[i3] = true
                    }
                }
            }
        }

        // Front face vertices
        var nextV = 0
        for (r in 0..rows) {
            for (c in 0..cols) {
                val idx = r * stride + c
                if (!vertexUsed[idx]) continue
                val x = posX[idx]; val y = posY[idx]; val z = frontZ[idx]
                val n = field.surfaceNormal(x, y)
                val u = (x / WORLD_WIDTH).coerceIn(0f, 1f)
                val v = (y / WORLD_HEIGHT).coerceIn(0f, 1f)
                frontIdxMap[idx] = nextV++
                faceVerts[fvLen++] = x; faceVerts[fvLen++] = y; faceVerts[fvLen++] = z
                faceVerts[fvLen++] = n.x; faceVerts[fvLen++] = n.y; faceVerts[fvLen++] = n.z
                faceVerts[fvLen++] = u; faceVerts[fvLen++] = v
            }
        }

        // Back face vertices (facing -Z!)
        val dxWorld = (xMax - xMin) / cols
        val dyWorld = (yMax - yMin) / rows
        for (r in 0..rows) {
            for (c in 0..cols) {
                val idx = r * stride + c
                if (!vertexUsed[idx]) continue
                val x = posX[idx]; val y = posY[idx]; val z = backZ[idx]
                val cm = (c - 1).coerceAtLeast(0)
                val cp = (c + 1).coerceAtMost(cols)
                val rm = (r - 1).coerceAtLeast(0)
                val rp = (r + 1).coerceAtMost(rows)
                val dzdx = (backZ[r * stride + cp] - backZ[r * stride + cm]) / ((cp - cm) * dxWorld)
                val dzdy = (backZ[rp * stride + c] - backZ[rm * stride + c]) / ((rp - rm) * dyWorld)
                val n = Vec3(dzdx, dzdy, -1f).normalized()
                val u = (x / WORLD_WIDTH).coerceIn(0f, 1f)
                val v = (y / WORLD_HEIGHT).coerceIn(0f, 1f)
                backIdxMap[idx] = nextV++
                faceVerts[fvLen++] = x; faceVerts[fvLen++] = y; faceVerts[fvLen++] = z
                faceVerts[fvLen++] = n.x; faceVerts[fvLen++] = n.y; faceVerts[fvLen++] = n.z
                faceVerts[fvLen++] = u; faceVerts[fvLen++] = v
            }
        }

        // Emit front & back triangles
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val i0 = r * stride + c
                val i1 = i0 + 1
                val i2 = i0 + stride
                val i3 = i2 + 1
                val f0 = frontIdxMap[i0]; val f1 = frontIdxMap[i1]
                val f2 = frontIdxMap[i2]; val f3 = frontIdxMap[i3]
                if (f0 >= 0 && f1 >= 0 && f2 >= 0 && f3 >= 0) {
                    faceInds[fiLen++] = f0.toShort(); faceInds[fiLen++] = f1.toShort(); faceInds[fiLen++] = f2.toShort()
                    faceInds[fiLen++] = f1.toShort(); faceInds[fiLen++] = f3.toShort(); faceInds[fiLen++] = f2.toShort()
                }
                val b0 = backIdxMap[i0]; val b1 = backIdxMap[i1]
                val b2 = backIdxMap[i2]; val b3 = backIdxMap[i3]
                if (b0 >= 0 && b1 >= 0 && b2 >= 0 && b3 >= 0) {
                    // Reversed winding so back face normals point outward toward -Z!
                    faceInds[fiLen++] = b0.toShort(); faceInds[fiLen++] = b2.toShort(); faceInds[fiLen++] = b1.toShort()
                    faceInds[fiLen++] = b1.toShort(); faceInds[fiLen++] = b2.toShort(); faceInds[fiLen++] = b3.toShort()
                }
            }
        }

        // --- Smooth Volumetric Inner Arch Vault (Soffit) + Top Crest + Side Caps ---
        val maxSoffitQuads = 72 * 14 + 76 * 8 + 24 * 2 + 32
        val soffitVerts = FloatArray(maxSoffitQuads * 4 * 8)
        var svLen = 0
        val soffitInds = ShortArray(maxSoffitQuads * 6)
        var siLen = 0
        var sNext = 0

        fun addQuadStrip(
            pA: Vec3, pB: Vec3, pC: Vec3, pD: Vec3,
            nA: Vec3, nB: Vec3, nC: Vec3, nD: Vec3,
            u0: Float, v0: Float, u1: Float, v1: Float
        ) {
            if (sNext + 4 > 32000 || svLen + 32 > soffitVerts.size || siLen + 6 > soffitInds.size) return
            val base = sNext.toShort()
            soffitVerts[svLen++] = pA.x; soffitVerts[svLen++] = pA.y; soffitVerts[svLen++] = pA.z; soffitVerts[svLen++] = nA.x; soffitVerts[svLen++] = nA.y; soffitVerts[svLen++] = nA.z; soffitVerts[svLen++] = u0; soffitVerts[svLen++] = v0
            soffitVerts[svLen++] = pB.x; soffitVerts[svLen++] = pB.y; soffitVerts[svLen++] = pB.z; soffitVerts[svLen++] = nB.x; soffitVerts[svLen++] = nB.y; soffitVerts[svLen++] = nB.z; soffitVerts[svLen++] = u1; soffitVerts[svLen++] = v0
            soffitVerts[svLen++] = pC.x; soffitVerts[svLen++] = pC.y; soffitVerts[svLen++] = pC.z; soffitVerts[svLen++] = nC.x; soffitVerts[svLen++] = nC.y; soffitVerts[svLen++] = nC.z; soffitVerts[svLen++] = u0; soffitVerts[svLen++] = v1
            soffitVerts[svLen++] = pD.x; soffitVerts[svLen++] = pD.y; soffitVerts[svLen++] = pD.z; soffitVerts[svLen++] = nD.x; soffitVerts[svLen++] = nD.y; soffitVerts[svLen++] = nD.z; soffitVerts[svLen++] = u1; soffitVerts[svLen++] = v1
            soffitInds[siLen++] = base; soffitInds[siLen++] = (base + 1).toShort(); soffitInds[siLen++] = (base + 2).toShort()
            soffitInds[siLen++] = (base + 1).toShort(); soffitInds[siLen++] = (base + 3).toShort(); soffitInds[siLen++] = (base + 2).toShort()
            sNext += 4
        }

        // Helper: sample exact front/back Z smoothly at any (x, y)
        fun sampleFrontZ(x: Float, y: Float): Float = field.surfaceZ(x, y)
        fun sampleBackZ(x: Float, y: Float): Float {
            val fz = field.surfaceZ(x, y)
            val thick = bridgeThickness(x, y, side)
            val backRelief = geologicalReliefZ(WORLD_WIDTH - x, y, otherSide) -
                geologicalReliefZ(x, y, side) * 0.45f
            return minOf(fz - thick - backRelief * 0.42f, fz - 3.6f)
        }

        // 1. High-resolution curved Inner Arch Vault (Soffit) — parametrized smoothly from left water foot to right water foot!
        val archSegs = 72
        val depthSegs = 14
        val cx0 = archCenterX(side)
        val archPtsX = FloatArray(archSegs + 1)
        val archPtsY = FloatArray(archSegs + 1)
        val archArcU = FloatArray(archSegs + 1)
        for (i in 0..archSegs) {
            val t = i.toFloat() / archSegs
            val theta = PI.toFloat() * (1f - t) // PI (left foot) -> 0 (right foot)
            val rx = ARCH_HALF_SPAN
            val x = cx0 + cos(theta) * rx
            // Slight overlap up into the solid bridge border so there is ZERO crack/seam!
            val ceil = archCeilingY(x, side).coerceAtLeast(0f)
            val y = if (i == 0 || i == archSegs) -0.45f else (ceil + 0.30f)
            archPtsX[i] = x
            archPtsY[i] = y
            if (i > 0) {
                val dx = x - archPtsX[i - 1]
                val dy = y - archPtsY[i - 1]
                archArcU[i] = archArcU[i - 1] + sqrt(dx * dx + dy * dy) * 0.24f
            }
        }

        for (i in 0 until archSegs) {
            val x0 = archPtsX[i]; val y0 = archPtsY[i]
            val x1 = archPtsX[i + 1]; val y1 = archPtsY[i + 1]
            // Tangent along arch curve -> inward normal points INTO the tunnel opening (downward/inward!)
            val tx = x1 - x0; val ty = y1 - y0
            val nIn = Vec3(ty, -tx, 0f).normalized()
            val zF0 = sampleFrontZ(x0, y0.coerceAtLeast(0f)) + 0.14f
            val zB0 = sampleBackZ(x0, y0.coerceAtLeast(0f)) - 0.14f
            val zF1 = sampleFrontZ(x1, y1.coerceAtLeast(0f)) + 0.14f
            val zB1 = sampleBackZ(x1, y1.coerceAtLeast(0f)) - 0.14f

            val u0 = archArcU[i]
            val u1 = archArcU[i + 1]
            val spanDepth = abs(zF0 - zB0).coerceAtLeast(4f) * 0.24f

            for (d in 0 until depthSegs) {
                val s0 = d.toFloat() / depthSegs
                val s1 = (d + 1).toFloat() / depthSegs
                // Barrel-vault organic rock ribbing inside the tunnel (echoes IMG_5a13b32d & IMG_478d2aee!)
                val archBell0 = sin(s0 * PI.toFloat())
                val archBell1 = sin(s1 * PI.toFloat())
                val rib0 = sin(i * 0.85f + s0 * 5.6f) * 0.26f * archBell0 + 0.24f * archBell0
                val rib1 = sin((i + 1) * 0.85f + s0 * 5.6f) * 0.26f * archBell0 + 0.24f * archBell0
                val rib2 = sin(i * 0.85f + s1 * 5.6f) * 0.26f * archBell1 + 0.24f * archBell1
                val rib3 = sin((i + 1) * 0.85f + s1 * 5.6f) * 0.26f * archBell1 + 0.24f * archBell1

                val z00 = zF0 + (zB0 - zF0) * s0
                val z10 = zF1 + (zB1 - zF1) * s0
                val z01 = zF0 + (zB0 - zF0) * s1
                val z11 = zF1 + (zB1 - zF1) * s1

                // Bow tunnel ceiling gently upward in the middle for authentic carved cavern feel!
                val p00 = Vec3(x0, y0, z00) + nIn * (-rib0)
                val p10 = Vec3(x1, y1, z10) + nIn * (-rib1)
                val p01 = Vec3(x0, y0, z01) + nIn * (-rib2)
                val p11 = Vec3(x1, y1, z11) + nIn * (-rib3)

                // Winding: CCW when viewed from INSIDE the arch opening looking up at the ceiling
                val edgeN = ((p10 - p00).cross(p01 - p00)).normalized()
                // Guarantee normal faces inward toward the tunnel axis (cx0, 0.5)
                val toCenter = Vec3(cx0 - (x0 + x1) * 0.5f, 1.0f - (y0 + y1) * 0.5f, 0f)
                val finalN = if (edgeN.dot(toCenter) >= 0f) edgeN else (edgeN * -1f)
                val v0 = s0 * spanDepth
                val v1 = s1 * spanDepth
                if (edgeN.dot(toCenter) >= 0f) {
                    addQuadStrip(p00, p10, p01, p11, finalN, finalN, finalN, finalN, u0, v0, u1, v1)
                } else {
                    addQuadStrip(p01, p11, p00, p10, finalN, finalN, finalN, finalN, u0, v1, u1, v0)
                }
            }
        }

        // 2. Sculpted Top Bridge Crest Cap (true cross-product normals + arc-length UVs!)
        val crestSegs = 76
        val crestDepthSegs = 8
        for (i in 0 until crestSegs) {
            val x0 = xMin + (i.toFloat() / crestSegs) * (xMax - xMin)
            val x1 = xMin + ((i + 1).toFloat() / crestSegs) * (xMax - xMin)
            val y0 = crestY(x0, side) - 0.16f
            val y1 = crestY(x1, side) - 0.16f
            val zF0 = sampleFrontZ(x0, y0)
            val zB0 = sampleBackZ(x0, y0)
            val zF1 = sampleFrontZ(x1, y1)
            val zB1 = sampleBackZ(x1, y1)

            val u0 = x0 * 0.24f
            val u1 = x1 * 0.24f
            val depthSpan = abs(zF0 - zB0).coerceAtLeast(3.5f) * 0.22f
            for (d in 0 until crestDepthSegs) {
                val s0 = d.toFloat() / crestDepthSegs
                val s1 = (d + 1).toFloat() / crestDepthSegs
                val dome0 = sin(s0 * PI.toFloat()) * 0.78f + sin(x0 * 0.9f + s0 * 3.1f) * 0.10f * sin(s0 * PI.toFloat())
                val dome1 = sin(s1 * PI.toFloat()) * 0.78f + sin(x0 * 0.9f + s1 * 3.1f) * 0.10f * sin(s1 * PI.toFloat())
                val dome0r = sin(s0 * PI.toFloat()) * 0.78f + sin(x1 * 0.9f + s0 * 3.1f) * 0.10f * sin(s0 * PI.toFloat())
                val dome1r = sin(s1 * PI.toFloat()) * 0.78f + sin(x1 * 0.9f + s1 * 3.1f) * 0.10f * sin(s1 * PI.toFloat())
                val p00 = Vec3(x0, y0 + dome0, zF0 + (zB0 - zF0) * s0)
                val p10 = Vec3(x1, y1 + dome0r, zF1 + (zB1 - zF1) * s0)
                val p01 = Vec3(x0, y0 + dome1, zF0 + (zB0 - zF0) * s1)
                val p11 = Vec3(x1, y1 + dome1r, zF1 + (zB1 - zF1) * s1)
                var n = (p10 - p00).cross(p01 - p00).normalized()
                if (n.y < 0f) n = n * -1f
                val v0 = s0 * depthSpan
                val v1 = s1 * depthSpan
                addQuadStrip(p00, p10, p01, p11, n, n, n, n, u0, v0, u1, v1)
            }
        }

        // 3. Left & Right Outer Cliff End Caps (so rotating 180° around the arch never reveals an open back edge!)
        val sideRows = 24
        for (r in 0 until sideRows) {
            val f0 = r.toFloat() / sideRows
            val f1 = (r + 1).toFloat() / sideRows
            // Left cap (x = xMin)
            val lyMax = crestY(xMin, side)
            val ly0 = yMin + f0 * (lyMax - yMin)
            val ly1 = yMin + f1 * (lyMax - yMin)
            val lzF0 = sampleFrontZ(xMin, ly0); val lzB0 = sampleBackZ(xMin, ly0)
            val lzF1 = sampleFrontZ(xMin, ly1); val lzB1 = sampleBackZ(xMin, ly1)
            val nL = Vec3(-1f, 0f, 0f)
            addQuadStrip(
                Vec3(xMin, ly0, lzB0), Vec3(xMin, ly0, lzF0),
                Vec3(xMin, ly1, lzB1), Vec3(xMin, ly1, lzF1),
                nL, nL, nL, nL, 0f, ly0 * 0.25f, 1.5f, ly1 * 0.25f
            )
            // Right cap (x = xMax)
            val ryMax = crestY(xMax, side)
            val ry0 = yMin + f0 * (ryMax - yMin)
            val ry1 = yMin + f1 * (ryMax - yMin)
            val rzF0 = sampleFrontZ(xMax, ry0); val rzB0 = sampleBackZ(xMax, ry0)
            val rzF1 = sampleFrontZ(xMax, ry1); val rzB1 = sampleBackZ(xMax, ry1)
            val nR = Vec3(1f, 0f, 0f)
            addQuadStrip(
                Vec3(xMax, ry0, rzF0), Vec3(xMax, ry0, rzB0),
                Vec3(xMax, ry1, rzF1), Vec3(xMax, ry1, rzB1),
                nR, nR, nR, nR, 0f, ry0 * 0.25f, 1.5f, ry1 * 0.25f
            )
        }

        return PontDarcMeshBundle(
            faceMesh = MeshData(faceVerts.copyOf(fvLen), faceInds.copyOf(fiLen), fiLen),
            soffitMesh = MeshData(soffitVerts.copyOf(svLen), soffitInds.copyOf(siLen), siLen)
        )
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
