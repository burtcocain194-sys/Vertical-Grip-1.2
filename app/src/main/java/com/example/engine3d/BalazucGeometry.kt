package com.example.engine3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Single mathematical source of truth for the Balazuc climbing crag (Ardèche, France).
 *
 * Modeled faithfully after the sunlit south-wall reference photos:
 * - Solid fractured Jurassic limestone wall (no hollow arch tunnel!)
 * - Pale ivory-cream / warm-grey blocky facets with crisp horizontal bedding ledges
 * - Prominent central vertical dihedral / corner gully framed by a broad left buttress
 *   and a sharp sculpted right pillar shoulder
 * - Gently tapering right flank that frames the emerald Ardèche river, the multi-arch
 *   Pont de Balazuc stone bridge, and the medieval cliffside village across the valley
 */
object BalazucGeometry {
    const val CRAG_ID = "balazuc"
    const val WORLD_WIDTH = 26.0f
    const val WORLD_HEIGHT = 16.0f
    const val CENTER_X = 13.0f

    /**
     * Authentic jagged Balazuc south-wall skyline crest Y(x):
     * stepped left shoulder, massive broad left buttress, cleft above the central dihedral,
     * dramatic sharp right pillar, sloping down on the far right so the river bridge & village
     * stay visibly framed beside the crag.
     */
    fun crestY(x: Float): Float {
        val xc = x.coerceIn(-4.0f, WORLD_WIDTH + 4.0f)
        var h = 11.4f

        // Broad stepped left buttress (echoing classic blocky slab & ledge photos)
        h += 2.75f * exp(-((xc - 6.6f) / 4.8f).let { it * it })
        // Left shoulder step
        h -= 1.55f * exp(-((xc - 0.6f) / 3.4f).let { it * it })
        // Dramatic V-notch cleft right above the central dihedral/chimney
        h -= 1.15f * exp(-((xc - 12.1f) / 1.9f).let { it * it })
        // Towering crisp sunlit right pillar / éperon
        h += 3.35f * exp(-((xc - 17.6f) / 3.2f).let { it * it })
        // Far-right taper opening up the valley sightline toward Pont de Balazuc & village!
        val rightDrop = smoothstep(19.2f, 26.2f, xc)
        h -= rightDrop * 5.6f
        // Far-left gentle descent into the oak hillside
        val leftDrop = smoothstep(2.0f, -4.0f, xc)
        h -= leftDrop * 3.0f

        // Crisp natural blocky limestone crown serrations
        h += sin(xc * 0.85f + 0.4f) * 0.34f + sin(xc * 2.15f - 0.7f) * 0.16f + cos(xc * 3.9f) * 0.08f
        return h.coerceIn(5.8f, 15.6f)
    }

    fun isAboveCrest(x: Float, y: Float, margin: Float = 0f): Boolean =
        y > crestY(x) - margin

    /**
     * Sculpted Jurassic limestone south-wall geological relief added directly into RockSurfaceField:
     * strong angular buttresses, crisp horizontal bedding ledges, central vertical dihedral corner,
     * vertical fissure cracks, and subtle karst solution pockets.
     */
    fun geologicalReliefZ(x: Float, y: Float): Float {
        var z = 0f

        // 1. Massive rounded-angular left buttress stepping outward below the mid-height ledge
        val leftButtress = exp(-((x - 6.6f) / 3.9f).let { it * it }) *
            (1f - smoothstep(10.8f, 14.5f, y) * 0.35f)
        z += leftButtress * 1.15f

        // 2. Central vertical dihedral / corner gully (iconic sunlit V-corner from Photos 1, 2, 3, 6, 7!)
        val dihedralCenterX = 12.1f + sin(y * 0.24f) * 0.42f
        val dDist = abs(x - dihedralCenterX)
        val dihedralGroove = (1f - (dDist / 2.2f).coerceIn(0f, 1f))
        z -= dihedralGroove * dihedralGroove * 1.38f

        // Sharp right-hand pillar jutting proudly out of the dihedral
        val rightPillar = exp(-((x - 17.4f) / 2.85f).let { it * it }) *
            smoothstep(0.4f, 3.2f, y)
        z += rightPillar * 1.52f

        // Crisp bevel shoulder stepping down toward the river flank on the far right
        val farRightCorner = exp(-((x - 21.8f) / 2.1f).let { it * it })
        z += farRightCorner * 0.58f
        z -= smoothstep(22.4f, 26.8f, x) * 1.35f

        // 3. Sharp stepped Jurassic horizontal bedding strata (blocky limestone shelves!)
        val bandY = y * 1.55f + sin(x * 0.42f) * 0.36f
        val fractBand = bandY - kotlin.math.floor(bandY)
        // Sawtooth-stepped cliff ledges rather than soft sine ripples
        val shelf = if (fractBand < 0.22f) {
            smoothstep(0.0f, 0.22f, fractBand)
        } else {
            1f - smoothstep(0.22f, 0.96f, fractBand) * 0.65f
        }
        z += (shelf - 0.5f) * 0.46f

        // Signature prominent mid-height horizontal belay/rest ledges across the south wall
        val ledge1 = exp(-((y - 4.4f) / 0.34f).let { it * it }) * exp(-((x - 6.8f) / 4.2f).let { it * it })
        val ledge2 = exp(-((y - 7.8f) / 0.36f).let { it * it }) * exp(-((x - 16.9f) / 3.2f).let { it * it })
        val ledge3 = exp(-((y - 5.9f) / 0.30f).let { it * it }) * exp(-((x - 21.5f) / 2.8f).let { it * it })
        z += (ledge1 + ledge2 + ledge3) * 0.42f

        // 4. Vertical fracture cracks & sharp blocky fissures (Photos 2, 3, 4, 6, 7)
        val crackCoords = floatArrayOf(4.2f, 8.9f, 15.1f, 19.6f, 22.9f)
        for (i in crackCoords.indices) {
            val cx = crackCoords[i] + sin(y * 0.52f + i * 1.7f) * 0.22f
            val dist = abs(x - cx)
            if (dist < 0.42f) {
                val groove = 1f - dist / 0.42f
                z -= groove * groove * 0.34f
            } else if (dist < 0.78f) {
                val lip = 1f - (dist - 0.42f) / 0.36f
                z += lip * 0.09f
            }
        }

        // 5. Angular limestone pocket concavities & solution holes
        val pocketCenters = listOf(
            Triple(5.4f, 3.2f, 0.46f),
            Triple(9.4f, 6.4f, 0.38f),
            Triple(16.2f, 4.9f, 0.42f),
            Triple(18.6f, 9.2f, 0.40f),
            Triple(11.8f, 5.2f, 0.36f)
        )
        for ((px, py, pr) in pocketCenters) {
            val dx = x - px
            val dy = y - py
            val r2 = dx * dx + dy * dy
            if (r2 < pr * pr * 2.5f) {
                z -= exp(-r2 / (pr * pr)) * 0.30f
            }
        }

        return z
    }

    private fun cliffThickness(x: Float, y: Float): Float {
        val base = 6.8f
        val leftMass = 3.2f * exp(-((x - 6.0f) / 6.5f).let { it * it })
        val rightMass = 2.6f * exp(-((x - 17.5f) / 5.0f).let { it * it })
        val heightTaper = smoothstep(2.0f, 15.0f, y) * 1.9f
        return (base + leftMass + rightMass - heightTaper).coerceAtLeast(3.8f)
    }

    /**
     * Generates a closed, volumetric, solid 3D limestone cliff mesh for Balazuc:
     * 1. High-resolution front climbing face (exact 1:1 UV match to RockSurfaceField grip/chalk map!)
     * 2. Sculpted back ridge face (-Z)
     * 3. Rounded sunlit limestone crest crown cap connecting front & back
     * 4. Left & right blocky cliff flank end-caps
     *
     * Reuses [PontDarcGeometry.PontDarcMeshBundle] so renderer shading stays clean & unified.
     */
    fun buildCliffMeshes(
        field: RockSurfaceField,
        cols: Int = 104,
        rows: Int = 64
    ): PontDarcGeometry.PontDarcMeshBundle {
        val xMin = -3.6f
        val xMax = WORLD_WIDTH + 2.8f
        val yMin = -0.35f
        val yMax = WORLD_HEIGHT + 0.8f

        val stride = cols + 1
        val frontZ = FloatArray(stride * (rows + 1))
        val backZ = FloatArray(stride * (rows + 1))
        val posX = FloatArray(stride * (rows + 1))
        val posY = FloatArray(stride * (rows + 1))
        val solid = BooleanArray(stride * (rows + 1))

        for (r in 0..rows) {
            val vFrac = r.toFloat() / rows
            val y = yMin + vFrac * (yMax - yMin)
            for (c in 0..cols) {
                val uFrac = c.toFloat() / cols
                val x = xMin + uFrac * (xMax - xMin)
                val idx = r * stride + c
                posX[idx] = x
                posY[idx] = y
                solid[idx] = y <= crestY(x) + 0.14f

                val fz = field.surfaceZ(x, y)
                val thick = cliffThickness(x, y)
                val backRipple = sin(x * 0.45f + y * 0.25f) * 0.85f + cos(x * 0.9f - y * 0.35f) * 0.42f
                frontZ[idx] = fz
                backZ[idx] = minOf(fz - thick + backRipple, fz - 3.6f)
            }
        }

        fun sampleFrontZ(x: Float, y: Float): Float = field.surfaceZ(x, y)
        fun sampleBackZ(x: Float, y: Float): Float {
            val fz = field.surfaceZ(x, y)
            val thick = cliffThickness(x, y)
            val backRipple = sin(x * 0.45f + y * 0.25f) * 0.85f + cos(x * 0.9f - y * 0.35f) * 0.42f
            return minOf(fz - thick + backRipple, fz - 3.6f)
        }
        fun sampleBackNormal(x: Float, y: Float): Vec3 {
            val eps = 0.16f
            val dzdx = (sampleBackZ(x + eps, y) - sampleBackZ(x - eps, y)) / (2f * eps)
            val dzdy = (sampleBackZ(x, y + eps) - sampleBackZ(x, y - eps)) / (2f * eps)
            return Vec3(dzdx, dzdy, -1f).normalized()
        }

        val maxFaceVerts = stride * (rows + 1) * 2 + 2048
        val faceVerts = FloatArray(maxFaceVerts * 8)
        var fvLen = 0
        val faceInds = ShortArray(cols * rows * 12 + 3072)
        var fiLen = 0
        val frontIdxMap = IntArray(stride * (rows + 1)) { -1 }
        val backIdxMap = IntArray(stride * (rows + 1)) { -1 }
        val vertexUsed = BooleanArray(stride * (rows + 1))

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val i0 = r * stride + c
                val i1 = i0 + 1
                val i2 = i0 + stride
                val i3 = i2 + 1
                if (solid[i0] && solid[i1] && solid[i2] && solid[i3]) {
                    vertexUsed[i0] = true
                    vertexUsed[i1] = true
                    vertexUsed[i2] = true
                    vertexUsed[i3] = true
                }
            }
        }

        var nextV = 0
        for (r in 0..rows) {
            for (c in 0..cols) {
                val idx = r * stride + c
                if (!vertexUsed[idx]) continue
                val x = posX[idx]
                val y = posY[idx]
                val z = frontZ[idx]
                val n = field.surfaceNormal(x, y)
                val u = (x / WORLD_WIDTH).coerceIn(0f, 1f)
                val v = (y / WORLD_HEIGHT).coerceIn(0f, 1f)
                frontIdxMap[idx] = nextV++
                faceVerts[fvLen++] = x; faceVerts[fvLen++] = y; faceVerts[fvLen++] = z
                faceVerts[fvLen++] = n.x; faceVerts[fvLen++] = n.y; faceVerts[fvLen++] = n.z
                faceVerts[fvLen++] = u; faceVerts[fvLen++] = v
            }
        }

        val dxWorld = (xMax - xMin) / cols
        val dyWorld = (yMax - yMin) / rows
        for (r in 0..rows) {
            for (c in 0..cols) {
                val idx = r * stride + c
                if (!vertexUsed[idx]) continue
                val x = posX[idx]
                val y = posY[idx]
                val z = backZ[idx]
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
                    val solidCount = (if (solid[i0]) 1 else 0) + (if (solid[i1]) 1 else 0) +
                        (if (solid[i2]) 1 else 0) + (if (solid[i3]) 1 else 0)
                    if (solidCount in 1..3 && nextV + 8 < 32400 && fvLen + 64 < faceVerts.size && fiLen + 12 < faceInds.size) {
                        val x0 = posX[i0]; val y0 = minOf(posY[i0], crestY(x0))
                        val x1 = posX[i1]; val y1 = minOf(posY[i1], crestY(x1))
                        val x2 = posX[i2]; val y2 = minOf(posY[i2], crestY(x2))
                        val x3 = posX[i3]; val y3 = minOf(posY[i3], crestY(x3))
                        val area1 = abs((x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0))
                        val area2 = abs((x3 - x1) * (y2 - y1) - (y3 - y1) * (x2 - x1))
                        if (area1 > 1e-4f || area2 > 1e-4f) {
                            val pf0 = addFaceVert(x0, y0, sampleFrontZ(x0, y0), field.surfaceNormal(x0, y0))
                            val pf1 = addFaceVert(x1, y1, sampleFrontZ(x1, y1), field.surfaceNormal(x1, y1))
                            val pf2 = addFaceVert(x2, y2, sampleFrontZ(x2, y2), field.surfaceNormal(x2, y2))
                            val pf3 = addFaceVert(x3, y3, sampleFrontZ(x3, y3), field.surfaceNormal(x3, y3))
                            if (area1 > 1e-4f) { faceInds[fiLen++] = pf0; faceInds[fiLen++] = pf1; faceInds[fiLen++] = pf2 }
                            if (area2 > 1e-4f) { faceInds[fiLen++] = pf1; faceInds[fiLen++] = pf3; faceInds[fiLen++] = pf2 }
                            val pb0 = addFaceVert(x0, y0, sampleBackZ(x0, y0), sampleBackNormal(x0, y0))
                            val pb1 = addFaceVert(x1, y1, sampleBackZ(x1, y1), sampleBackNormal(x1, y1))
                            val pb2 = addFaceVert(x2, y2, sampleBackZ(x2, y2), sampleBackNormal(x2, y2))
                            val pb3 = addFaceVert(x3, y3, sampleBackZ(x3, y3), sampleBackNormal(x3, y3))
                            if (area1 > 1e-4f) { faceInds[fiLen++] = pb0; faceInds[fiLen++] = pb2; faceInds[fiLen++] = pb1 }
                            if (area2 > 1e-4f) { faceInds[fiLen++] = pb1; faceInds[fiLen++] = pb2; faceInds[fiLen++] = pb3 }
                        }
                    }
                }
            }
        }

        // Top crest cap & left/right blocky flank caps (100% flush with zero overlapping stair-steps!)
        val crestSegs = 96
        val crestDepthSegs = 10
        val sideRows = 28
        val maxCapQuads = crestSegs * crestDepthSegs + sideRows * 2 + 32
        val capVerts = FloatArray(maxCapQuads * 4 * 8)
        var cvLen = 0
        val capInds = ShortArray(maxCapQuads * 6)
        var ciLen = 0
        var cNext = 0

        fun addQuad(
            pA: Vec3, pB: Vec3, pC: Vec3, pD: Vec3,
            nA: Vec3, nB: Vec3, nC: Vec3, nD: Vec3,
            u0: Float, v0: Float, u1: Float, v1: Float
        ) {
            if (cNext + 4 > 32000 || cvLen + 32 > capVerts.size || ciLen + 6 > capInds.size) return
            val base = cNext.toShort()
            capVerts[cvLen++] = pA.x; capVerts[cvLen++] = pA.y; capVerts[cvLen++] = pA.z; capVerts[cvLen++] = nA.x; capVerts[cvLen++] = nA.y; capVerts[cvLen++] = nA.z; capVerts[cvLen++] = u0; capVerts[cvLen++] = v0
            capVerts[cvLen++] = pB.x; capVerts[cvLen++] = pB.y; capVerts[cvLen++] = pB.z; capVerts[cvLen++] = nB.x; capVerts[cvLen++] = nB.y; capVerts[cvLen++] = nB.z; capVerts[cvLen++] = u1; capVerts[cvLen++] = v0
            capVerts[cvLen++] = pC.x; capVerts[cvLen++] = pC.y; capVerts[cvLen++] = pC.z; capVerts[cvLen++] = nC.x; capVerts[cvLen++] = nC.y; capVerts[cvLen++] = nC.z; capVerts[cvLen++] = u0; capVerts[cvLen++] = v1
            capVerts[cvLen++] = pD.x; capVerts[cvLen++] = pD.y; capVerts[cvLen++] = pD.z; capVerts[cvLen++] = nD.x; capVerts[cvLen++] = nD.y; capVerts[cvLen++] = nD.z; capVerts[cvLen++] = u1; capVerts[cvLen++] = v1
            capInds[ciLen++] = base; capInds[ciLen++] = (base + 1).toShort(); capInds[ciLen++] = (base + 2).toShort()
            capInds[ciLen++] = (base + 1).toShort(); capInds[ciLen++] = (base + 3).toShort(); capInds[ciLen++] = (base + 2).toShort()
            cNext += 4
        }

        val cGrid = Array(crestSegs + 1) { Array(crestDepthSegs + 1) { Vec3(0f, 0f, 0f) } }
        val cGridN = Array(crestSegs + 1) { Array(crestDepthSegs + 1) { Vec3(0f, 1f, 0f) } }
        val cGridV = Array(crestSegs + 1) { FloatArray(crestDepthSegs + 1) }
        for (i in 0..crestSegs) {
            val x = xMin + (i.toFloat() / crestSegs) * (xMax - xMin)
            val y = crestY(x)
            val zF = sampleFrontZ(x, y)
            val zB = sampleBackZ(x, y)
            val depthSpan = abs(zF - zB).coerceAtLeast(3.5f) * 0.22f
            for (d in 0..crestDepthSegs) {
                val s = d.toFloat() / crestDepthSegs
                val bell = sin(s * PI.toFloat())
                val dome = bell * 0.72f + sin(x * 0.85f + s * 3.0f) * 0.09f * bell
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
                addQuad(
                    cGrid[i][d], cGrid[i + 1][d], cGrid[i][d + 1], cGrid[i + 1][d + 1],
                    cGridN[i][d], cGridN[i + 1][d], cGridN[i][d + 1], cGridN[i + 1][d + 1],
                    u0, cGridV[i][d], u1, cGridV[i + 1][d + 1]
                )
            }
        }

        for (r in 0 until sideRows) {
            val f0 = r.toFloat() / sideRows
            val f1 = (r + 1).toFloat() / sideRows
            val lyMax = crestY(xMin)
            val ly0 = yMin + f0 * (lyMax - yMin)
            val ly1 = yMin + f1 * (lyMax - yMin)
            val lzF0 = sampleFrontZ(xMin, ly0); val lzB0 = sampleBackZ(xMin, ly0)
            val lzF1 = sampleFrontZ(xMin, ly1); val lzB1 = sampleBackZ(xMin, ly1)
            val nL = Vec3(-1f, 0f, 0f)
            addQuad(
                Vec3(xMin, ly0, lzB0), Vec3(xMin, ly0, lzF0),
                Vec3(xMin, ly1, lzB1), Vec3(xMin, ly1, lzF1),
                nL, nL, nL, nL, 0f, ly0 * 0.25f, abs(lzF0 - lzB0) * 0.24f, ly1 * 0.25f
            )
            val ryMax = crestY(xMax)
            val ry0 = yMin + f0 * (ryMax - yMin)
            val ry1 = yMin + f1 * (ryMax - yMin)
            val rzF0 = sampleFrontZ(xMax, ry0); val rzB0 = sampleBackZ(xMax, ry0)
            val rzF1 = sampleFrontZ(xMax, ry1); val rzB1 = sampleBackZ(xMax, ry1)
            val nR = Vec3(1f, 0f, 0f)
            addQuad(
                Vec3(xMax, ry0, rzF0), Vec3(xMax, ry0, rzB0),
                Vec3(xMax, ry1, rzF1), Vec3(xMax, ry1, rzB1),
                nR, nR, nR, nR, 0f, ry0 * 0.25f, abs(rzF0 - rzB0) * 0.24f, ry1 * 0.25f
            )
        }

        return PontDarcGeometry.PontDarcMeshBundle(
            faceMesh = MeshData(faceVerts.copyOf(fvLen), faceInds.copyOf(fiLen), fiLen),
            soffitMesh = MeshData(capVerts.copyOf(cvLen), capInds.copyOf(ciLen), ciLen)
        )
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
