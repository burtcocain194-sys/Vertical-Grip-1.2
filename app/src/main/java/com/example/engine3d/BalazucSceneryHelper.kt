package com.example.engine3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Single mathematical source of truth for Balazuc's steep 30 m approach hillside,
 * narrow 5–8 m rocky cliff-base terrace, curving switchback trail spline, and
 * 9 animated people (climbers, belayers, shaded resting group, and trail walkers).
 */
object BalazucSceneryHelper {

    /** Exact terrain elevation Y(x, z) for Balazuc's narrow cliff-base plateau + steep front approach slope. */
    fun groundHeight(x: Float, z: Float): Float {
        // Narrow rocky cliff-base plateau (~5.0–6.4 m deep along the foot of the limestone wall)
        val terraceEdgeZ = 5.4f + sin(x * 0.28f + 0.5f) * 0.55f + cos(x * 0.14f) * 0.30f
        val distDown = (z - terraceEdgeZ).coerceAtLeast(0f)

        // Subtle natural limestone shelf ripple across the narrow plateau
        val terraceRipple = sin(x * 0.45f + z * 0.55f) * 0.06f + cos(x * 0.9f - z * 0.4f) * 0.03f

        // Steep ~32-degree camera-facing hillside dropping sharply straight off the plateau edge
        val slopeT = (distDown / 26.0f).coerceIn(0f, 1.4f)
        val slopeDrop = if (distDown > 0f) {
            val lip = distDown * distDown / (distDown + 1.35f)
            lip * 0.58f
        } else {
            0f
        }

        // Gentle side taper dropping slightly toward the emerald river valley on the right (x > 21)
        val riverDrop = smoothstep(20.5f, 31.5f, x) * 1.45f
        // Slight uphill rocky bank on the far left wooded flank
        val leftRise = smoothstep(1.0f, -9.5f, x) * (1.15f - slopeT * 0.60f).coerceAtLeast(0f)

        // Subtle rocky hillside unevenness (suppressed across the flat climbing plateau)
        val bumpMask = smoothstep(0f, 2.5f, distDown)
        val bumps = (sin(x * 0.36f + z * 0.30f) * 0.26f + cos(x * 0.74f - z * 0.46f) * 0.14f) * bumpMask

        return -0.14f + terraceRipple - slopeDrop - riverDrop + leftRise + bumps
    }

    /** Exact sharp zig-zag switchback trail spine (t = 0 at valley bottom, t = 1 at narrow cliff-base plateau). */
    fun trailPoint(tRaw: Float): Vec3 {
        val t = tRaw.coerceIn(0f, 1f)
        // Climbs steeply up the front hillside right beneath the camera view (z=31.0 -> z=4.9)
        val z = 31.0f - t * 26.1f
        // 4 crisp zig-zag switchback legs created with a shaped periodic wave (sharper hairpin turns!)
        val s = sin(t * PI.toFloat() * 4.0f - 0.55f)
        val shaped = if (s >= 0f) {
            s.toDouble().pow(0.72).toFloat()
        } else {
            -(-s).toDouble().pow(0.72).toFloat()
        }
        val amp = 6.2f * (1f - t * 0.24f)
        val x = 13.0f + shaped * amp
        val y = groundHeight(x, z)
        return Vec3(x, y, z)
    }

    /** Unit tangent along the zig-zag trail facing uphill toward the climbing cliff. */
    fun trailTangent(tRaw: Float): Vec3 {
        val t0 = (tRaw - 0.012f).coerceIn(0f, 1f)
        val t1 = (tRaw + 0.012f).coerceIn(0f, 1f)
        val p0 = trailPoint(t0)
        val p1 = trailPoint(t1)
        val diff = p1 - p0
        return if (diff.length() > 1e-4f) diff.normalized() else Vec3(0f, 0f, -1f)
    }

    /** Builds the narrow cliff-base plateau + steep front approach hillside mesh with clean UV tiling. */
    fun buildSteepSlopeMesh(cols: Int = 56, rows: Int = 44): MeshData {
        val xMin = -12.0f
        val xMax = 30.5f
        val zMin = -1.2f
        val zMax = 35.5f

        val stride = cols + 1
        val verts = FloatArray(stride * (rows + 1) * MeshBuilders.STRIDE_FLOATS)
        val inds = ShortArray(cols * rows * 6)

        var vi = 0
        for (r in 0..rows) {
            val tz = r.toFloat() / rows
            val z = zMin + tz * (zMax - zMin)
            for (c in 0..cols) {
                val tx = c.toFloat() / cols
                val x = xMin + tx * (xMax - xMin)
                val y = groundHeight(x, z)

                verts[vi++] = x
                verts[vi++] = y
                verts[vi++] = z
                verts[vi++] = 0f; verts[vi++] = 1f; verts[vi++] = 0f
                // World-proportioned UVs so pebbles/rocks never stretch down the steep slope!
                verts[vi++] = (x - xMin) * 0.28f
                verts[vi++] = (z - zMin) * 0.30f + abs(y) * 0.16f
            }
        }
        var ii = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val a = (r * stride + c).toShort()
                val b = (a + 1).toShort()
                val d = ((r + 1) * stride + c).toShort()
                val e = (d + 1).toShort()
                inds[ii++] = a; inds[ii++] = d; inds[ii++] = b
                inds[ii++] = b; inds[ii++] = d; inds[ii++] = e
            }
        }
        recomputeNormals(verts, inds, ii)
        return MeshData(verts, inds, ii)
    }

    /**
     * Builds the steep stony zig-zag trail ribbon (slightly banked flat tread with crisp arc-length
     * aligned gravel/stone UVs) climbing straight up the camera-facing Balazuc hillside.
     */
    fun buildSwitchbackTrailMesh(segs: Int = 96, halfWidth: Float = 0.94f): MeshData {
        val verts = FloatArray((segs + 1) * 2 * MeshBuilders.STRIDE_FLOATS)
        val inds = ShortArray(segs * 6)
        var vi = 0
        var arc = 0f
        var prevP: Vec3? = null

        for (i in 0..segs) {
            val t = i.toFloat() / segs
            val p = trailPoint(t)
            if (prevP != null) {
                arc += (p - prevP).length()
            }
            prevP = p
            val tang = trailTangent(t)
            val rightRaw = Vec3(-tang.z, 0f, tang.x)
            val right = if (rightRaw.length() > 1e-4f) rightRaw.normalized() else Vec3(1f, 0f, 0f)
            val widthWobble = halfWidth * (0.92f + sin(t * 32f) * 0.10f)
            val pL = p - right * widthWobble
            val pR = p + right * widthWobble
            // Hug exact terrain with gentle flat-cut lift to prevent z-fighting
            val yL = maxOf(p.y + 0.06f, groundHeight(pL.x, pL.z) + 0.085f)
            val yR = maxOf(p.y + 0.06f, groundHeight(pR.x, pR.z) + 0.085f)
            val vUv = arc * 0.46f

            verts[vi++] = pL.x; verts[vi++] = yL; verts[vi++] = pL.z
            verts[vi++] = 0f; verts[vi++] = 1f; verts[vi++] = 0f
            verts[vi++] = 0f; verts[vi++] = vUv

            verts[vi++] = pR.x; verts[vi++] = yR; verts[vi++] = pR.z
            verts[vi++] = 0f; verts[vi++] = 1f; verts[vi++] = 0f
            verts[vi++] = 1.0f; verts[vi++] = vUv
        }
        var ii = 0
        for (i in 0 until segs) {
            val a = (i * 2).toShort()
            val b = (a + 1).toShort()
            val c = (a + 2).toShort()
            val d = (a + 3).toShort()
            // Right is (+X), forward is (-Z): (b-a) x (c-a) = (+X) x (-Z) = +Y (UP!)
            inds[ii++] = a; inds[ii++] = b; inds[ii++] = c
            inds[ii++] = b; inds[ii++] = d; inds[ii++] = c
        }
        recomputeNormals(verts, inds, ii)
        return MeshData(verts, inds, ii)
    }

    private fun recomputeNormals(verts: FloatArray, inds: ShortArray, indexCount: Int) {
        val stride = MeshBuilders.STRIDE_FLOATS
        val vCount = verts.size / stride
        val nxArr = FloatArray(vCount)
        val nyArr = FloatArray(vCount)
        val nzArr = FloatArray(vCount)
        var ii = 0
        while (ii < indexCount) {
            val ia = inds[ii].toInt() and 0xFFFF
            val ib = inds[ii + 1].toInt() and 0xFFFF
            val ic = inds[ii + 2].toInt() and 0xFFFF
            val ba = ia * stride; val bb = ib * stride; val bc = ic * stride
            val abx = verts[bb] - verts[ba]; val aby = verts[bb + 1] - verts[ba + 1]; val abz = verts[bb + 2] - verts[ba + 2]
            val acx = verts[bc] - verts[ba]; val acy = verts[bc + 1] - verts[ba + 1]; val acz = verts[bc + 2] - verts[ba + 2]
            val cx = aby * acz - abz * acy; val cy = abz * acx - abx * acz; val cz = abx * acy - aby * acx
            nxArr[ia] += cx; nyArr[ia] += cy; nzArr[ia] += cz
            nxArr[ib] += cx; nyArr[ib] += cy; nzArr[ib] += cz
            nxArr[ic] += cx; nyArr[ic] += cy; nzArr[ic] += cz
            ii += 3
        }
        for (i in 0 until vCount) {
            val b = i * stride
            val len = sqrt(nxArr[i] * nxArr[i] + nyArr[i] * nyArr[i] + nzArr[i] * nzArr[i])
            if (len > 1e-5f) {
                verts[b + 3] = nxArr[i] / len
                verts[b + 4] = nyArr[i] / len
                verts[b + 5] = nzArr[i] / len
            } else {
                verts[b + 3] = 0f; verts[b + 4] = 1f; verts[b + 5] = 0f
            }
        }
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
