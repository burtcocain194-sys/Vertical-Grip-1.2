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

        // Helper: sample exact front/back Z smoothly at any (x, y)
        fun sampleFrontZ(x: Float, y: Float): Float = field.surfaceZ(x, y)
        fun sampleBackZ(x: Float, y: Float): Float {
            val fz = field.surfaceZ(x, y)
            val thick = bridgeThickness(x, y, side)
            val backRelief = geologicalReliefZ(WORLD_WIDTH - x, y, otherSide) -
                geologicalReliefZ(x, y, side) * 0.45f
            return minOf(fz - thick - backRelief * 0.42f, fz - 3.6f)
        }

        // Helper: project an out-of-bounds vertex smoothly onto the exact arch rim or crest curve
        fun projectToSolid(x: Float, y: Float): Pair<Float, Float> {
            var px = x
            var py = y
            val top = crestY(px, side)
            if (py > top) py = top
            val ceil = archCeilingY(px, side)
            if (ceil > 0f && py < ceil) {
                val cx = toCanonicalX(px, side)
                val distCenter = abs(cx - ARCH_CENTER_X_SOUTH)
                if (distCenter > ARCH_HALF_SPAN * 0.84f && py < 2.8f) {
                    // Near the steep lower piers, snap horizontally to the exact arch foot rim
                    val targetCanonX = if (cx < ARCH_CENTER_X_SOUTH) ARCH_LEFT_FOOT_SOUTH else ARCH_RIGHT_FOOT_SOUTH
                    px = if (side == ArchSide.SOUTH) targetCanonX else (WORLD_WIDTH - targetCanonX)
                    val newCeil = archCeilingY(px, side)
                    if (newCeil > 0f && py < newCeil) py = newCeil
                } else {
                    py = ceil
                }
            }
            return px to py
        }

        // Front & Back face primitive vertex/index buffers (generous headroom for boundary quads, capped safely < 32767)
        val maxFaceVerts = stride * (rows + 1) * 2 + 4096
        val faceVerts = FloatArray(maxFaceVerts * 8)
        var fvLen = 0
        val faceInds = ShortArray(cols * rows * 12 + 6144)
        var fiLen = 0

        val frontIdxMap = IntArray(stride * (rows + 1)) { -1 }
        val backIdxMap = IntArray(stride * (rows + 1)) { -1 }

        // Mark interior solid quads (all 4 corners strictly solid)
        val vertexUsed = BooleanArray(stride * (rows + 1))
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val i0 = r * stride + c
                val i1 = i0 + 1
                val i2 = i0 + stride
                val i3 = i2 + 1
                if (solid[i0] && solid[i1] && solid[i2] && solid[i3]) {
                    vertexUsed[i0] = true; vertexUsed[i1] = true; vertexUsed[i2] = true; vertexUsed[i3] = true
                }
            }
        }

        // Front face interior vertices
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

        // Back face interior vertices (facing -Z!)
        val dxWorld = (xMax - xMin) / cols
        val dyWorld = (yMax - yMin) / rows
        fun sampleBackNormal(x: Float, y: Float): Vec3 {
            val eps = 0.16f
            val dzdx = (sampleBackZ(x + eps, y) - sampleBackZ(x - eps, y)) / (2f * eps)
            val dzdy = (sampleBackZ(x, y + eps) - sampleBackZ(x, y - eps)) / (2f * eps)
            return Vec3(dzdx, dzdy, -1f).normalized()
        }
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

        fun addFaceVert(x: Float, y: Float, z: Float, n: Vec3): Short {
            val id = nextV++
            faceVerts[fvLen++] = x; faceVerts[fvLen++] = y; faceVerts[fvLen++] = z
            faceVerts[fvLen++] = n.x; faceVerts[fvLen++] = n.y; faceVerts[fvLen++] = n.z
            faceVerts[fvLen++] = (x / WORLD_WIDTH).coerceIn(0f, 1f)
            faceVerts[fvLen++] = (y / WORLD_HEIGHT).coerceIn(0f, 1f)
            return id.toShort()
        }

        // Emit interior + boundary-projected front & back triangles (ZERO stair-stepping!)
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
                    val b0 = backIdxMap[i0]; val b1 = backIdxMap[i1]
                    val b2 = backIdxMap[i2]; val b3 = backIdxMap[i3]
                    if (b0 >= 0 && b1 >= 0 && b2 >= 0 && b3 >= 0) {
                        faceInds[fiLen++] = b0.toShort(); faceInds[fiLen++] = b2.toShort(); faceInds[fiLen++] = b1.toShort()
                        faceInds[fiLen++] = b1.toShort(); faceInds[fiLen++] = b2.toShort(); faceInds[fiLen++] = b3.toShort()
                    }
                } else {
                    // Straddling border quad along arch opening or skyline crest: project cleanly to exact boundary!
                    val solidCount = (if (solid[i0]) 1 else 0) + (if (solid[i1]) 1 else 0) +
                        (if (solid[i2]) 1 else 0) + (if (solid[i3]) 1 else 0)
                    if (solidCount in 1..3 && nextV + 8 < 32400 && fvLen + 64 < faceVerts.size && fiLen + 12 < faceInds.size) {
                        val (x0, y0) = projectToSolid(posX[i0], posY[i0])
                        val (x1, y1) = projectToSolid(posX[i1], posY[i1])
                        val (x2, y2) = projectToSolid(posX[i2], posY[i2])
                        val (x3, y3) = projectToSolid(posX[i3], posY[i3])
                        val area1 = abs((x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0))
                        val area2 = abs((x3 - x1) * (y2 - y1) - (y3 - y1) * (x2 - x1))
                        if (area1 > 1e-4f || area2 > 1e-4f) {
                            val pf0 = addFaceVert(x0, y0, sampleFrontZ(x0, y0), field.surfaceNormal(x0, y0))
                            val pf1 = addFaceVert(x1, y1, sampleFrontZ(x1, y1), field.surfaceNormal(x1, y1))
                            val pf2 = addFaceVert(x2, y2, sampleFrontZ(x2, y2), field.surfaceNormal(x2, y2))
                            val pf3 = addFaceVert(x3, y3, sampleFrontZ(x3, y3), field.surfaceNormal(x3, y3))
                            if (area1 > 1e-4f) {
                                faceInds[fiLen++] = pf0; faceInds[fiLen++] = pf1; faceInds[fiLen++] = pf2
                            }
                            if (area2 > 1e-4f) {
                                faceInds[fiLen++] = pf1; faceInds[fiLen++] = pf3; faceInds[fiLen++] = pf2
                            }
                            val pb0 = addFaceVert(x0, y0, sampleBackZ(x0, y0), sampleBackNormal(x0, y0))
                            val pb1 = addFaceVert(x1, y1, sampleBackZ(x1, y1), sampleBackNormal(x1, y1))
                            val pb2 = addFaceVert(x2, y2, sampleBackZ(x2, y2), sampleBackNormal(x2, y2))
                            val pb3 = addFaceVert(x3, y3, sampleBackZ(x3, y3), sampleBackNormal(x3, y3))
                            if (area1 > 1e-4f) {
                                faceInds[fiLen++] = pb0; faceInds[fiLen++] = pb2; faceInds[fiLen++] = pb1
                            }
                            if (area2 > 1e-4f) {
                                faceInds[fiLen++] = pb1; faceInds[fiLen++] = pb2; faceInds[fiLen++] = pb3
                            }
                        }
                    }
                }
            }
        }

        // --- Smooth Volumetric Inner Arch Vault (Soffit) + Top Crest + Side Caps (100% FLUSH!) ---
        val archSegs = 96
        val depthSegs = 16
        val crestSegs = 96
        val crestDepthSegs = 10
        val sideRows = 28
        val maxSoffitQuads = archSegs * depthSegs + crestSegs * crestDepthSegs + sideRows * 2 + 32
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

        // 1. Flush, high-resolution curved Inner Arch Vault (Soffit) with smooth continuous normals!
        val cx0 = archCenterX(side)
        val archPtsX = FloatArray(archSegs + 1)
        val archPtsY = FloatArray(archSegs + 1)
        val archArcU = FloatArray(archSegs + 1)
        for (i in 0..archSegs) {
            val t = i.toFloat() / archSegs
            val theta = PI.toFloat() * (1f - t) // PI (left foot) -> 0 (right foot)
            val x = cx0 + cos(theta) * ARCH_HALF_SPAN
            val ceil = archCeilingY(x, side).coerceAtLeast(0f)
            val y = if (i == 0 || i == archSegs) -0.35f else ceil
            archPtsX[i] = x
            archPtsY[i] = y
            if (i > 0) {
                val dx = x - archPtsX[i - 1]
                val dy = y - archPtsY[i - 1]
                archArcU[i] = archArcU[i - 1] + sqrt(dx * dx + dy * dy) * 0.24f
            }
        }

        // Precompute smooth vertex-averaged inward normals along arch vault grid
        val vGrid = Array(archSegs + 1) { Array(depthSegs + 1) { Vec3(0f, 0f, 0f) } }
        val vGridN = Array(archSegs + 1) { Array(depthSegs + 1) { Vec3(0f, 0f, 0f) } }
        val vGridV = Array(archSegs + 1) { FloatArray(depthSegs + 1) }

        for (i in 0..archSegs) {
            val x = archPtsX[i]
            val y = archPtsY[i]
            val ip = (i + 1).coerceAtMost(archSegs)
            val im = (i - 1).coerceAtLeast(0)
            val tx = archPtsX[ip] - archPtsX[im]
            val ty = archPtsY[ip] - archPtsY[im]
            val nIn = Vec3(ty, -tx, 0f).normalized()
            val zF = sampleFrontZ(x, y.coerceAtLeast(0f))
            val zB = sampleBackZ(x, y.coerceAtLeast(0f))
            val spanDepth = abs(zF - zB).coerceAtLeast(4f) * 0.24f
            for (d in 0..depthSegs) {
                val s = d.toFloat() / depthSegs
                val archBell = sin(s * PI.toFloat())
                // Smooth organic barrel ribbing that fades to EXACTLY 0 at front (s=0) & back (s=1) rims!
                val rib = (sin(i * 0.65f + s * 5.2f) * 0.22f + 0.18f) * archBell
                val z = zF + (zB - zF) * s
                vGrid[i][d] = Vec3(x, y, z) + nIn * (-rib)
                vGridV[i][d] = s * spanDepth
            }
        }
        // Accumulate smooth normals across vault quads
        for (i in 0 until archSegs) {
            for (d in 0 until depthSegs) {
                val p00 = vGrid[i][d]
                val p10 = vGrid[i + 1][d]
                val p01 = vGrid[i][d + 1]
                val p11 = vGrid[i + 1][d + 1]
                var fn = (p10 - p00).cross(p01 - p00)
                val toCenter = Vec3(cx0 - (p00.x + p11.x) * 0.5f, 1.0f - (p00.y + p11.y) * 0.5f, 0f)
                if (fn.dot(toCenter) < 0f) fn = fn * -1f
                vGridN[i][d] = vGridN[i][d] + fn
                vGridN[i + 1][d] = vGridN[i + 1][d] + fn
                vGridN[i][d + 1] = vGridN[i][d + 1] + fn
                vGridN[i + 1][d + 1] = vGridN[i + 1][d + 1] + fn
            }
        }
        // Blend front/back rim normals slightly toward face normals for a silky transition around the arch edge!
        for (i in 0..archSegs) {
            val fNorm = field.surfaceNormal(archPtsX[i], archPtsY[i].coerceAtLeast(0f))
            val bNorm = sampleBackNormal(archPtsX[i], archPtsY[i].coerceAtLeast(0f))
            val rim0 = if (vGridN[i][0].length() > 1e-5f) vGridN[i][0].normalized() else Vec3(0f, -1f, 0f)
            val rim1 = if (vGridN[i][depthSegs].length() > 1e-5f) vGridN[i][depthSegs].normalized() else Vec3(0f, -1f, 0f)
            vGridN[i][0] = (rim0 * 0.72f + fNorm * 0.28f).normalized()
            vGridN[i][depthSegs] = (rim1 * 0.72f + bNorm * 0.28f).normalized()
            for (d in 1 until depthSegs) {
                vGridN[i][d] = if (vGridN[i][d].length() > 1e-5f) vGridN[i][d].normalized() else Vec3(0f, -1f, 0f)
            }
        }
        for (i in 0 until archSegs) {
            for (d in 0 until depthSegs) {
                addQuadStrip(
                    vGrid[i][d], vGrid[i + 1][d], vGrid[i][d + 1], vGrid[i + 1][d + 1],
                    vGridN[i][d], vGridN[i + 1][d], vGridN[i][d + 1], vGridN[i + 1][d + 1],
                    archArcU[i], vGridV[i][d], archArcU[i + 1], vGridV[i + 1][d + 1]
                )
            }
        }

        // 2. Flush Sculpted Top Bridge Crest Cap (exact crestY(x) at s=0 & s=1, zero overhang!)
        val cGrid = Array(crestSegs + 1) { Array(crestDepthSegs + 1) { Vec3(0f, 0f, 0f) } }
        val cGridN = Array(crestSegs + 1) { Array(crestDepthSegs + 1) { Vec3(0f, 1f, 0f) } }
        val cGridV = Array(crestSegs + 1) { FloatArray(crestDepthSegs + 1) }
        for (i in 0..crestSegs) {
            val x = xMin + (i.toFloat() / crestSegs) * (xMax - xMin)
            val y = crestY(x, side)
            val zF = sampleFrontZ(x, y)
            val zB = sampleBackZ(x, y)
            val depthSpan = abs(zF - zB).coerceAtLeast(3.5f) * 0.22f
            for (d in 0..crestDepthSegs) {
                val s = d.toFloat() / crestDepthSegs
                val bell = sin(s * PI.toFloat())
                val dome = bell * 0.68f + sin(x * 0.85f + s * 3.1f) * 0.09f * bell
                cGrid[i][d] = Vec3(x, y + dome, zF + (zB - zF) * s)
                cGridV[i][d] = s * depthSpan
            }
        }
        for (i in 0 until crestSegs) {
            for (d in 0 until crestDepthSegs) {
                val p00 = cGrid[i][d]; val p10 = cGrid[i + 1][d]
                val p01 = cGrid[i][d + 1]; val p11 = cGrid[i + 1][d + 1]
                var n = (p10 - p00).cross(p01 - p00)
                if (n.y < 0f) n = n * -1f
                cGridN[i][d] = cGridN[i][d] + n
                cGridN[i + 1][d] = cGridN[i + 1][d] + n
                cGridN[i][d + 1] = cGridN[i][d + 1] + n
                cGridN[i + 1][d + 1] = cGridN[i + 1][d + 1] + n
            }
        }
        for (i in 0..crestSegs) {
            for (d in 0..crestDepthSegs) {
                cGridN[i][d] = if (cGridN[i][d].length() > 1e-5f) cGridN[i][d].normalized() else Vec3(0f, 1f, 0f)
            }
        }
        for (i in 0 until crestSegs) {
            val u0 = cGrid[i][0].x * 0.24f
            val u1 = cGrid[i + 1][0].x * 0.24f
            for (d in 0 until crestDepthSegs) {
                addQuadStrip(
                    cGrid[i][d], cGrid[i + 1][d], cGrid[i][d + 1], cGrid[i + 1][d + 1],
                    cGridN[i][d], cGridN[i + 1][d], cGridN[i][d + 1], cGridN[i + 1][d + 1],
                    u0, cGridV[i][d], u1, cGridV[i + 1][d + 1]
                )
            }
        }

        // 3. Flush Left & Right Outer Cliff End Caps
        for (r in 0 until sideRows) {
            val f0 = r.toFloat() / sideRows
            val f1 = (r + 1).toFloat() / sideRows
            val lyMax = crestY(xMin, side)
            val ly0 = yMin + f0 * (lyMax - yMin)
            val ly1 = yMin + f1 * (lyMax - yMin)
            val lzF0 = sampleFrontZ(xMin, ly0); val lzB0 = sampleBackZ(xMin, ly0)
            val lzF1 = sampleFrontZ(xMin, ly1); val lzB1 = sampleBackZ(xMin, ly1)
            val nL = Vec3(-1f, 0f, 0f)
            addQuadStrip(
                Vec3(xMin, ly0, lzB0), Vec3(xMin, ly0, lzF0),
                Vec3(xMin, ly1, lzB1), Vec3(xMin, ly1, lzF1),
                nL, nL, nL, nL, 0f, ly0 * 0.25f, abs(lzF0 - lzB0) * 0.24f, ly1 * 0.25f
            )
            val ryMax = crestY(xMax, side)
            val ry0 = yMin + f0 * (ryMax - yMin)
            val ry1 = yMin + f1 * (ryMax - yMin)
            val rzF0 = sampleFrontZ(xMax, ry0); val rzB0 = sampleBackZ(xMax, ry0)
            val rzF1 = sampleFrontZ(xMax, ry1); val rzB1 = sampleBackZ(xMax, ry1)
            val nR = Vec3(1f, 0f, 0f)
            addQuadStrip(
                Vec3(xMax, ry0, rzF0), Vec3(xMax, ry0, rzB0),
                Vec3(xMax, ry1, rzF1), Vec3(xMax, ry1, rzB1),
                nR, nR, nR, nR, 0f, ry0 * 0.25f, abs(rzF0 - rzB0) * 0.24f, ry1 * 0.25f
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
