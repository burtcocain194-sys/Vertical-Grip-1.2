package com.example.engine3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class MeshData(
    val vertices: FloatArray, // interleaved: x, y, z, nx, ny, nz, u, v (8 floats)
    val indices: ShortArray,
    val indexCount: Int = indices.size
)

object MeshBuilders {
    const val STRIDE_FLOATS = 8
    const val STRIDE_BYTES = STRIDE_FLOATS * 4

    /**
     * Generates a high-resolution sculpted 3D cliff mesh directly from [RockSurfaceField].
     * Includes overhanging wings wrapping back into shadow and an upper alpine ridge lip.
     */
    fun buildCliffMesh(
        field: RockSurfaceField,
        cols: Int = if (field.worldWidth >= 20f) 108 else 62,
        rows: Int = 92
    ): MeshData {
        val xMin = -1.6f
        val xMax = field.worldWidth + 1.6f
        val yMin = -0.35f
        val yMax = field.worldHeight + 0.65f

        val vertCount = (cols + 1) * (rows + 1)
        val vertices = FloatArray(vertCount * STRIDE_FLOATS)
        val indices = ShortArray(cols * rows * 6)

        var vi = 0
        for (r in 0..rows) {
            val vFrac = r.toFloat() / rows
            val y = yMin + vFrac * (yMax - yMin)
            for (c in 0..cols) {
                val uFrac = c.toFloat() / cols
                val x = xMin + uFrac * (xMax - xMin)
                val z = field.surfaceZ(x, y)
                val n = field.surfaceNormal(x, y)

                // Exact UV mapped over [0..worldWidth, 0..worldHeight] so grip/chalk texture aligns 1:1
                val u = (x / field.worldWidth).coerceIn(0f, 1f)
                val v = (y / field.worldHeight).coerceIn(0f, 1f)

                vertices[vi++] = x
                vertices[vi++] = y
                vertices[vi++] = z
                vertices[vi++] = n.x
                vertices[vi++] = n.y
                vertices[vi++] = n.z
                vertices[vi++] = u
                vertices[vi++] = v
            }
        }

        var ii = 0
        val stride = cols + 1
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val i0 = (r * stride + c).toShort()
                val i1 = (r * stride + c + 1).toShort()
                val i2 = ((r + 1) * stride + c).toShort()
                val i3 = ((r + 1) * stride + c + 1).toShort()

                indices[ii++] = i0
                indices[ii++] = i1
                indices[ii++] = i2
                indices[ii++] = i1
                indices[ii++] = i3
                indices[ii++] = i2
            }
        }

        return MeshData(vertices, indices)
    }

    /**
     * Builds a unit UV sphere centered at (0,0,0) with radius 1.
     */
    fun buildSphere(stacks: Int = 12, slices: Int = 16): MeshData {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        for (i in 0..stacks) {
            val phi = PI * i / stacks
            val sinP = sin(phi).toFloat()
            val cosP = cos(phi).toFloat()
            val v = i.toFloat() / stacks
            for (j in 0..slices) {
                val theta = 2.0 * PI * j / slices
                val x = (cos(theta) * sinP).toFloat()
                val y = cosP
                val z = (sin(theta) * sinP).toFloat()
                val u = j.toFloat() / slices
                verts.add(x); verts.add(y); verts.add(z)
                verts.add(x); verts.add(y); verts.add(z)
                verts.add(u); verts.add(v)
            }
        }
        val stride = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                inds.add(a); inds.add(b); inds.add(d)
                inds.add(b); inds.add(c); inds.add(d)
            }
        }
        return MeshData(verts.toFloatArray(), inds.toShortArray())
    }

    /**
     * Builds a unit cylinder along Y axis from y=0 to y=1 with radius 1 (for limb segments, torso, rope, bolts).
     */
    fun buildCylinder(slices: Int = 12): MeshData {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        for (i in 0..1) {
            val y = i.toFloat()
            for (j in 0..slices) {
                val theta = 2.0 * PI * j / slices
                val x = cos(theta).toFloat()
                val z = sin(theta).toFloat()
                verts.add(x); verts.add(y); verts.add(z)
                verts.add(x); verts.add(0f); verts.add(z)
                verts.add(j.toFloat() / slices); verts.add(y)
            }
        }
        val stride = slices + 1
        for (j in 0 until slices) {
            val a = j.toShort()
            val b = (j + 1).toShort()
            val c = (stride + j).toShort()
            val d = (stride + j + 1).toShort()
            inds.add(a); inds.add(c); inds.add(b)
            inds.add(b); inds.add(c); inds.add(d)
        }
        return MeshData(verts.toFloatArray(), inds.toShortArray())
    }

    /**
     * Builds an anatomically tapered cylinder along Y axis from y=0 to y=1.
     * Used for muscular thighs, calves, biceps, forearms, and athletic torso!
     */
    fun buildTaperedLimb(
        bottomRadius: Float,
        topRadius: Float,
        slices: Int = 10
    ): MeshData {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        val slopeY = (bottomRadius - topRadius)
        val normLen = kotlin.math.sqrt(1f + slopeY * slopeY)
        val ny = slopeY / normLen
        val nr = 1f / normLen

        val radii = floatArrayOf(bottomRadius, topRadius)
        for (i in 0..1) {
            val y = i.toFloat()
            val rad = radii[i]
            for (j in 0..slices) {
                val theta = 2.0 * PI * j / slices
                val cx = cos(theta).toFloat()
                val cz = sin(theta).toFloat()
                verts.add(cx * rad); verts.add(y); verts.add(cz * rad)
                verts.add(cx * nr); verts.add(ny); verts.add(cz * nr)
                verts.add(j.toFloat() / slices); verts.add(y)
            }
        }
        val stride = slices + 1
        for (j in 0 until slices) {
            val a = j.toShort()
            val b = (j + 1).toShort()
            val c = (stride + j).toShort()
            val d = (stride + j + 1).toShort()
            inds.add(a); inds.add(c); inds.add(b)
            inds.add(b); inds.add(c); inds.add(d)
        }
        return MeshData(verts.toFloatArray(), inds.toShortArray())
    }

    /**
     * Builds a unit box centered at (0,0,0) with half-extent 0.5 (for crash pad, gear straps, etc.).
     */
    fun buildBox(): MeshData {
        val p = 0.5f
        val faces = arrayOf(
            // normal, 4 corners
            Pair(Vec3(0f, 0f, 1f), arrayOf(Vec3(-p, -p, p), Vec3(p, -p, p), Vec3(p, p, p), Vec3(-p, p, p))),
            Pair(Vec3(0f, 0f, -1f), arrayOf(Vec3(p, -p, -p), Vec3(-p, -p, -p), Vec3(-p, p, -p), Vec3(p, p, -p))),
            Pair(Vec3(0f, 1f, 0f), arrayOf(Vec3(-p, p, p), Vec3(p, p, p), Vec3(p, p, -p), Vec3(-p, p, -p))),
            Pair(Vec3(0f, -1f, 0f), arrayOf(Vec3(-p, -p, -p), Vec3(p, -p, -p), Vec3(p, -p, p), Vec3(-p, -p, p))),
            Pair(Vec3(1f, 0f, 0f), arrayOf(Vec3(p, -p, p), Vec3(p, -p, -p), Vec3(p, p, -p), Vec3(p, p, p))),
            Pair(Vec3(-1f, 0f, 0f), arrayOf(Vec3(-p, -p, -p), Vec3(-p, -p, p), Vec3(-p, p, p), Vec3(-p, p, -p)))
        )
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        var base = 0
        for ((n, corners) in faces) {
            val uvs = arrayOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f)
            corners.forEachIndexed { idx, c ->
                verts.add(c.x); verts.add(c.y); verts.add(c.z)
                verts.add(n.x); verts.add(n.y); verts.add(n.z)
                verts.add(uvs[idx].first); verts.add(uvs[idx].second)
            }
            inds.add(base.toShort()); inds.add((base + 1).toShort()); inds.add((base + 2).toShort())
            inds.add(base.toShort()); inds.add((base + 2).toShort()); inds.add((base + 3).toShort())
            base += 4
        }
        return MeshData(verts.toFloatArray(), inds.toShortArray())
    }

    /**
     * Builds a smooth organic cone along Y axis from y=0 (radius 1) to y=1 (apex) for pine trees.
     */
    fun buildCone(slices: Int = 14): MeshData {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        val apex = Vec3(0f, 1f, 0f)
        for (j in 0..slices) {
            val a = (2.0 * PI * j / slices).toFloat()
            val ca = cos(a)
            val sa = sin(a)
            val n = Vec3(ca, 0.45f, sa).normalized()
            verts.add(ca); verts.add(0f); verts.add(sa)
            verts.add(n.x); verts.add(n.y); verts.add(n.z)
            verts.add(j.toFloat() / slices); verts.add(0f)
        }
        val apexStart = (verts.size / STRIDE_FLOATS).toShort()
        for (j in 0..slices) {
            val a = (2.0 * PI * (j + 0.5f) / slices).toFloat()
            val n = Vec3(cos(a), 0.55f, sin(a)).normalized()
            verts.add(apex.x); verts.add(apex.y); verts.add(apex.z)
            verts.add(n.x); verts.add(n.y); verts.add(n.z)
            verts.add(j.toFloat() / slices); verts.add(1f)
        }
        for (j in 0 until slices) {
            inds.add(j.toShort())
            inds.add((j + 1).toShort())
            inds.add((apexStart + j).toShort())
        }
        // Bottom cap
        val centerIdx = (verts.size / STRIDE_FLOATS).toShort()
        verts.add(0f); verts.add(0f); verts.add(0f)
        verts.add(0f); verts.add(-1f); verts.add(0f)
        verts.add(0.5f); verts.add(0.5f)
        for (j in 0 until slices) {
            inds.add(centerIdx)
            inds.add((j + 1).toShort())
            inds.add(j.toShort())
        }
        return MeshData(verts.toFloatArray(), inds.toShortArray())
    }

    /**
     * Builds a single flat 3D triangle mesh from 3 arbitrary world-space corners (used for triangulated indoor walls & volumes).
     */
    fun buildTriangle(a: Vec3, b: Vec3, c: Vec3): MeshData {
        val n = (b - a).cross(c - a).normalized()
        val verts = floatArrayOf(
            a.x, a.y, a.z, n.x, n.y, n.z, 0f, 0f,
            b.x, b.y, b.z, n.x, n.y, n.z, 1f, 0f,
            c.x, c.y, c.z, n.x, n.y, n.z, 0.5f, 1f
        )
        return MeshData(verts, shortArrayOf(0, 1, 2))
    }

    /**
     * Builds a smooth organic alpine mountain range silhouette backdrop.
     */
    fun buildMountainBackdrop(): MeshData {
        val segs = 64
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        val ridgeHs = FloatArray(segs + 1)
        val ridgeZs = FloatArray(segs + 1)
        for (i in 0..segs) {
            val t = i.toFloat() / segs
            val ridgeH = 5.4f + abs(sin(t * 11.2f)) * 4.8f + cos(t * 23.0f) * 1.9f + sin(t * 41.0f) * 0.7f
            ridgeHs[i] = ridgeH
            ridgeZs[i] = -18.5f - abs(t - 0.5f) * 4.5f + sin(t * 17.0f) * 1.6f
        }
        for (i in 0..segs) {
            val t = i.toFloat() / segs
            val x = -30f + t * 72f
            val h = ridgeHs[i]
            val z = ridgeZs[i]
            val hPrev = ridgeHs[(i - 1).coerceAtLeast(0)]
            val hNext = ridgeHs[(i + 1).coerceAtMost(segs)]
            val slopeX = (hPrev - hNext) * 0.25f
            val nTop = Vec3(slopeX, 0.58f, 0.80f).normalized()
            val nBot = Vec3(slopeX * 0.6f, 0.24f, 0.96f).normalized()
            verts.add(x); verts.add(-8f); verts.add(z + 2.8f)
            verts.add(nBot.x); verts.add(nBot.y); verts.add(nBot.z)
            verts.add(t * 3.0f); verts.add(0f)
            verts.add(x); verts.add(h); verts.add(z)
            verts.add(nTop.x); verts.add(nTop.y); verts.add(nTop.z)
            verts.add(t * 3.0f); verts.add(1.4f)
        }
        for (i in 0 until segs) {
            val a = (i * 2).toShort()
            val b = (i * 2 + 1).toShort()
            val c = (i * 2 + 2).toShort()
            val d = (i * 2 + 3).toShort()
            inds.add(a); inds.add(c); inds.add(b)
            inds.add(b); inds.add(c); inds.add(d)
        }
        return MeshData(verts.toFloatArray(), inds.toShortArray())
    }

    /**
     * Generates a seamless, continuous tubular rope mesh using Catmull-Rom spline interpolation
     * and parallel-transport (Bishop) frames to avoid joint kinks or frame flipping.
     */
    fun buildSmoothRopeTube(
        controlPoints: List<Vec3>,
        radius: Float = 0.0125f,
        radialSlices: Int = 8,
        subdivisionsPerSpan: Int = 6,
        uvRepeatPerMeter: Float = 6.5f
    ): MeshData {
        if (controlPoints.size < 2) {
            return MeshData(FloatArray(0), ShortArray(0), 0)
        }

        val n = controlPoints.size
        val maxSamples = (n - 1) * subdivisionsPerSpan + 1
        val sx = FloatArray(maxSamples)
        val sy = FloatArray(maxSamples)
        val sz = FloatArray(maxSamples)
        var ringCount = 0
        for (i in 0 until n - 1) {
            val p0 = controlPoints[(i - 1).coerceAtLeast(0)]
            val p1 = controlPoints[i]
            val p2 = controlPoints[i + 1]
            val p3 = controlPoints[(i + 2).coerceAtMost(n - 1)]
            val steps = if (i == n - 2) subdivisionsPerSpan else subdivisionsPerSpan - 1
            for (s in 0..steps) {
                val t = s.toFloat() / subdivisionsPerSpan
                val t2 = t * t
                val t3 = t2 * t
                sx[ringCount] = 0.5f * ((2f * p1.x) + (-p0.x + p2.x) * t + (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * t2 + (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * t3)
                sy[ringCount] = 0.5f * ((2f * p1.y) + (-p0.y + p2.y) * t + (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * t2 + (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * t3)
                sz[ringCount] = 0.5f * ((2f * p1.z) + (-p0.z + p2.z) * t + (2f * p0.z - 5f * p1.z + 4f * p2.z - p3.z) * t2 + (-p0.z + 3f * p1.z - 3f * p2.z + p3.z) * t3)
                ringCount++
            }
        }

        val strideVerts = radialSlices + 1
        val verts = FloatArray(ringCount * strideVerts * STRIDE_FLOATS)
        val inds = ShortArray((ringCount - 1) * radialSlices * 6)

        // Precompute cos/sin table once per call instead of ringCount * radialSlices trig calls
        val cosTbl = FloatArray(strideVerts)
        val sinTbl = FloatArray(strideVerts)
        val uTbl = FloatArray(strideVerts)
        for (j in 0..radialSlices) {
            val theta = (2.0 * PI * j / radialSlices).toFloat()
            cosTbl[j] = cos(theta)
            sinTbl[j] = sin(theta)
            uTbl[j] = j.toFloat() / radialSlices
        }

        // Precompute initial orthogonal frame
        var tx = sx[1] - sx[0]; var ty = sy[1] - sy[0]; var tz = sz[1] - sz[0]
        var tLen = kotlin.math.sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-5f)
        tx /= tLen; ty /= tLen; tz /= tLen

        val rx = if (abs(tz) < 0.85f) 0f else 1f
        val rz = if (abs(tz) < 0.85f) 1f else 0f
        // normal = seedRef x tang
        var nx0 = -rz * ty; var ny0 = rz * tx - rx * tz; var nz0 = rx * ty
        var nLen = kotlin.math.sqrt(nx0 * nx0 + ny0 * ny0 + nz0 * nz0).coerceAtLeast(1e-5f)
        nx0 /= nLen; ny0 /= nLen; nz0 /= nLen
        // binormal = tang x normal
        var bx0 = ty * nz0 - tz * ny0
        var by0 = tz * nx0 - tx * nz0
        var bz0 = tx * ny0 - ty * nx0
        var arcLen = 0f

        var vi = 0
        for (i in 0 until ringCount) {
            val px = sx[i]; val py = sy[i]; val pz = sz[i]
            if (i > 0) {
                val dx = px - sx[i - 1]; val dy = py - sy[i - 1]; val dz = pz - sz[i - 1]
                arcLen += kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
                val ia = (i - 1).coerceAtLeast(0)
                val ib = (i + 1).coerceAtMost(ringCount - 1)
                tx = sx[ib] - sx[ia]; ty = sy[ib] - sy[ia]; tz = sz[ib] - sz[ia]
                tLen = kotlin.math.sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-5f)
                tx /= tLen; ty /= tLen; tz /= tLen

                // Parallel transport previous normal onto plane perpendicular to tang
                val dot = nx0 * tx + ny0 * ty + nz0 * tz
                val pnx = nx0 - tx * dot; val pny = ny0 - ty * dot; val pnz = nz0 - tz * dot
                val pLen = kotlin.math.sqrt(pnx * pnx + pny * pny + pnz * pnz)
                if (pLen > 1e-4f) {
                    nx0 = pnx / pLen; ny0 = pny / pLen; nz0 = pnz / pLen
                    bx0 = ty * nz0 - tz * ny0
                    by0 = tz * nx0 - tx * nz0
                    bz0 = tx * ny0 - ty * nx0
                }
            }

            val vCoord = arcLen * uvRepeatPerMeter
            for (j in 0..radialSlices) {
                val ct = cosTbl[j]
                val st = sinTbl[j]
                val nx = nx0 * ct + bx0 * st
                val ny = ny0 * ct + by0 * st
                val nz = nz0 * ct + bz0 * st
                verts[vi++] = px + nx * radius
                verts[vi++] = py + ny * radius
                verts[vi++] = pz + nz * radius
                verts[vi++] = nx
                verts[vi++] = ny
                verts[vi++] = nz
                verts[vi++] = uTbl[j]
                verts[vi++] = vCoord
            }
        }

        var ii = 0
        for (i in 0 until ringCount - 1) {
            val rowA = i * strideVerts
            val rowB = (i + 1) * strideVerts
            for (j in 0 until radialSlices) {
                val a = (rowA + j).toShort()
                val b = (rowA + j + 1).toShort()
                val c = (rowB + j).toShort()
                val d = (rowB + j + 1).toShort()
                // Outward CCW winding since (normal x binormal == tang)
                inds[ii++] = a
                inds[ii++] = b
                inds[ii++] = c
                inds[ii++] = b
                inds[ii++] = d
                inds[ii++] = c
            }
        }
        return MeshData(verts, inds, ii)
    }
}
