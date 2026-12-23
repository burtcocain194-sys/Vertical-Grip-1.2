package com.example.engine3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Refined high-resolution procedural meshes with clean, stretch-free UV maps for
 * outdoor climbing scenery: river water, Mediterranean plants/trees/reeds, sculpted
 * limestone boulders, terraced pebble beaches/hillsides, gorge mountains, kayaks,
 * medieval village houses with pitched roofs, and true open-vault stone bridge arches.
 */
object SceneryMeshBuilders {

    private fun hash(x: Float, y: Float, z: Float, seed: Int): Float {
        val h = sin(x * 12.9898f + y * 78.233f + z * 37.719f + seed * 19.31f) * 43758.5453f
        return h - kotlin.math.floor(h)
    }

    private fun smoothNoise3(x: Float, y: Float, z: Float, seed: Int): Float {
        val ix = kotlin.math.floor(x)
        val iy = kotlin.math.floor(y)
        val iz = kotlin.math.floor(z)
        val fx = x - ix
        val fy = y - iy
        val fz = z - iz
        val ux = fx * fx * (3f - 2f * fx)
        val uy = fy * fy * (3f - 2f * fy)
        val uz = fz * fz * (3f - 2f * fz)

        val n000 = hash(ix, iy, iz, seed)
        val n100 = hash(ix + 1f, iy, iz, seed)
        val n010 = hash(ix, iy + 1f, iz, seed)
        val n110 = hash(ix + 1f, iy + 1f, iz, seed)
        val n001 = hash(ix, iy, iz + 1f, seed)
        val n101 = hash(ix + 1f, iy, iz + 1f, seed)
        val n011 = hash(ix, iy + 1f, iz + 1f, seed)
        val n111 = hash(ix + 1f, iy + 1f, iz + 1f, seed)

        val nx00 = n000 + (n100 - n000) * ux
        val nx10 = n010 + (n110 - n010) * ux
        val nx01 = n001 + (n101 - n001) * ux
        val nx11 = n011 + (n111 - n011) * ux
        val nxy0 = nx00 + (nx10 - nx00) * uy
        val nxy1 = nx01 + (nx11 - nx01) * uy
        return nxy0 + (nxy1 - nxy0) * uz
    }

    private fun recomputeSmoothNormals(verts: FloatArray, inds: ShortArray, indexCount: Int) {
        val vCount = verts.size / MeshBuilders.STRIDE_FLOATS
        val nxArr = FloatArray(vCount)
        val nyArr = FloatArray(vCount)
        val nzArr = FloatArray(vCount)
        val stride = MeshBuilders.STRIDE_FLOATS

        var ii = 0
        while (ii < indexCount) {
            val ia = inds[ii].toInt() and 0xFFFF
            val ib = inds[ii + 1].toInt() and 0xFFFF
            val ic = inds[ii + 2].toInt() and 0xFFFF
            val ba = ia * stride
            val bb = ib * stride
            val bc = ic * stride

            val abx = verts[bb] - verts[ba]
            val aby = verts[bb + 1] - verts[ba + 1]
            val abz = verts[bb + 2] - verts[ba + 2]
            val acx = verts[bc] - verts[ba]
            val acy = verts[bc + 1] - verts[ba + 1]
            val acz = verts[bc + 2] - verts[ba + 2]

            val cx = aby * acz - abz * acy
            val cy = abz * acx - abx * acz
            val cz = abx * acy - aby * acx

            nxArr[ia] += cx; nyArr[ia] += cy; nzArr[ia] += cz
            nxArr[ib] += cx; nyArr[ib] += cy; nzArr[ib] += cz
            nxArr[ic] += cx; nyArr[ic] += cy; nzArr[ic] += cz
            ii += 3
        }

        for (i in 0 until vCount) {
            val b = i * stride
            val x = nxArr[i]; val y = nyArr[i]; val z = nzArr[i]
            val len = sqrt(x * x + y * y + z * z)
            if (len > 1e-5f) {
                verts[b + 3] = x / len
                verts[b + 4] = y / len
                verts[b + 5] = z / len
            } else {
                verts[b + 3] = 0f
                verts[b + 4] = 1f
                verts[b + 5] = 0f
            }
        }
    }

    /**
     * Subdivided river water plane centered at (0, 0, 0) in [-0.5..0.5] x 0 x [-0.5..0.5].
     * Clean normalized UVs:
     * - u in [0..1] across river width (used directly for shallow bank & foam transition!)
     * - v in [0..1] along river flow direction
     */
    fun buildRiverWaterMesh(cols: Int = 56, rows: Int = 80): MeshData {
        val stride = cols + 1
        val verts = FloatArray(stride * (rows + 1) * MeshBuilders.STRIDE_FLOATS)
        val inds = ShortArray(cols * rows * 6)
        var vi = 0
        for (r in 0..rows) {
            val v = r.toFloat() / rows
            val z = -0.5f + v
            for (c in 0..cols) {
                val u = c.toFloat() / cols
                val x = -0.5f + u
                // Very subtle natural riverbed swell so sunlight catches micro-facets even at grazing angles
                val y = sin(u * 14f + v * 9f) * 0.015f + cos(u * 23f - v * 17f) * 0.008f
                verts[vi++] = x
                verts[vi++] = y
                verts[vi++] = z
                verts[vi++] = 0f
                verts[vi++] = 1f
                verts[vi++] = 0f
                verts[vi++] = u
                verts[vi++] = v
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
        recomputeSmoothNormals(verts, inds, ii)
        return MeshData(verts, inds, ii)
    }

    /**
     * Sculpted organic Mediterranean tree/shrub crown mesh with multi-lobed leaf clusters,
     * ruffled silhouette, smooth recomputed normals, and pinch-resistant spherical-box UVs.
     */
    fun buildFoliageCrownMesh(
        stacks: Int = 18,
        slices: Int = 24,
        variant: Int = 0
    ): MeshData {
        val verts = FloatArray((stacks + 1) * (slices + 1) * MeshBuilders.STRIDE_FLOATS)
        val inds = ShortArray(stacks * slices * 6)
        val seed = 17 + variant * 31
        val freqA = when (variant) {
            1 -> 3.6f // Graceful airy willow puffs
            2 -> 4.8f // Compact dense garrigue scrub
            else -> 3.2f // Broad holm oak clusters
        }
        val amp = when (variant) {
            1 -> 0.24f
            2 -> 0.20f
            else -> 0.26f
        }
        val droop = if (variant == 1) 0.20f else 0.0f

        var vi = 0
        for (i in 0..stacks) {
            val vFrac = i.toFloat() / stacks
            val phi = PI.toFloat() * vFrac
            val sinP = sin(phi)
            val cosP = cos(phi)
            for (j in 0..slices) {
                val uFrac = j.toFloat() / slices
                val theta = (2.0 * PI * uFrac).toFloat()
                val dx = cos(theta) * sinP
                val dy = cosP
                val dz = sin(theta) * sinP

                // Multi-frequency organic foliage lobes (eliminates smooth plastic egg silhouette!)
                val lobe1 = sin(dx * freqA + variant * 1.1f) * cos(dz * freqA - dy * 1.7f)
                val lobe2 = (smoothNoise3(dx * 2.2f + 3f, dy * 2.2f + 1.5f, dz * 2.2f + 5f, seed) - 0.5f) * 2f
                val lobe3 = (smoothNoise3(dx * 4.5f + 7f, dy * 4.5f, dz * 4.5f + 2f, seed + 13) - 0.5f) * 2f

                // Slightly flatter natural tree base, fuller upper canopy
                val baseFlatten = if (dy < -0.15f) 0.78f + (dy + 1f) * 0.22f else 1.0f
                val willowDrop = if (droop > 0f && dy < 0.25f) {
                    droop * (1f - (dy + 1f) * 0.5f) * (0.5f + 0.5f * sin(theta * 7f))
                } else 0f

                val rad = (0.90f + lobe1 * amp * 0.55f + lobe2 * amp * 0.72f + lobe3 * amp * 0.34f).coerceIn(0.62f, 1.24f)
                val px = dx * rad
                val py = dy * rad * baseFlatten - willowDrop
                val pz = dz * rad

                // Seam-free continuous foliage UV: blend cylindrical wrap smoothly near equator, planar disk on cap
                val u = if (abs(dy) > 0.76f) {
                    (dx * 0.55f + 0.5f)
                } else {
                    uFrac * 2.5f
                }
                val v = if (abs(dy) > 0.76f) {
                    (dz * 0.55f + 0.5f)
                } else {
                    vFrac * 1.85f
                }

                verts[vi++] = px; verts[vi++] = py; verts[vi++] = pz
                // Initial blended outward normal (recomputed after)
                verts[vi++] = dx; verts[vi++] = dy; verts[vi++] = dz
                verts[vi++] = u; verts[vi++] = v
            }
        }

        val stride = slices + 1
        var ii = 0
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                inds[ii++] = a; inds[ii++] = d; inds[ii++] = b
                inds[ii++] = d; inds[ii++] = c; inds[ii++] = b
            }
        }
        recomputeSmoothNormals(verts, inds, ii)

        // Blend geometric normal with soft spherical canopy normal for lush sunlit foliage falloff!
        val vCount = verts.size / MeshBuilders.STRIDE_FLOATS
        for (k in 0 until vCount) {
            val b = k * MeshBuilders.STRIDE_FLOATS
            val px = verts[b]; val py = verts[b + 1]; val pz = verts[b + 2]
            val pLen = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-4f)
            val snx = px / pLen; val sny = (py / pLen * 0.72f + 0.28f); val snz = pz / pLen
            val nx = verts[b + 3] * 0.56f + snx * 0.44f
            val ny = verts[b + 4] * 0.56f + sny * 0.44f
            val nz = verts[b + 5] * 0.56f + snz * 0.44f
            val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
            verts[b + 3] = nx / nLen
            verts[b + 4] = ny / nLen
            verts[b + 5] = nz / nLen
        }
        return MeshData(verts, inds, ii)
    }

    /**
     * Organic gnarled Mediterranean tree trunk along Y in [0..1] with flared root buttresses,
     * subtle twist/taper, and bark-aligned cylindrical UV mapping.
     */
    fun buildGnarledTrunkMesh(rings: Int = 10, slices: Int = 14): MeshData {
        val stride = slices + 1
        val verts = FloatArray((rings + 1) * stride * MeshBuilders.STRIDE_FLOATS)
        val inds = ShortArray(rings * slices * 6)
        var vi = 0
        for (r in 0..rings) {
            val t = r.toFloat() / rings
            val flare = (1f - (t / 0.26f).coerceIn(0f, 1f)).let { it * it } * 0.62f
            val baseRad = (1.0f - t * 0.44f) + flare
            val bendX = sin(t * PI.toFloat() * 1.15f) * 0.26f
            val bendZ = cos(t * PI.toFloat() * 0.9f) * 0.14f - 0.14f
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val theta = (2.0 * PI * u).toFloat()
                // Root ribs near base fade into gentle twisted bark flutes upward
                val ribAmp = (1f - t * 0.7f) * 0.16f + 0.04f
                val rib = sin(theta * 5f + t * 2.1f) * ribAmp
                val rad = (baseRad + rib).coerceAtLeast(0.28f)
                val x = bendX + cos(theta) * rad
                val z = bendZ + sin(theta) * rad
                verts[vi++] = x
                verts[vi++] = t
                verts[vi++] = z
                verts[vi++] = cos(theta)
                verts[vi++] = 0.1f
                verts[vi++] = sin(theta)
                verts[vi++] = u * 1.6f
                verts[vi++] = t * 2.4f
            }
        }
        var ii = 0
        for (r in 0 until rings) {
            for (j in 0 until slices) {
                val a = (r * stride + j).toShort()
                val b = (a + 1).toShort()
                val c = ((r + 1) * stride + j).toShort()
                val d = (c + 1).toShort()
                inds[ii++] = a; inds[ii++] = c; inds[ii++] = b
                inds[ii++] = b; inds[ii++] = c; inds[ii++] = d
            }
        }
        recomputeSmoothNormals(verts, inds, ii)
        return MeshData(verts, inds, ii)
    }

    /**
     * Riverside reed / Mediterranean sedge grass tuft mesh: 11 gracefully curved V-folded blades
     * radiating upward from (0,0,0) with lengthwise UV gradients. Drawn double-sided.
     */
    fun buildReedClumpMesh(blades: Int = 11, segs: Int = 5): MeshData {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        var base = 0
        for (b in 0 until blades) {
            val angle = (2.0 * PI * b / blades + (b % 3) * 0.19).toFloat()
            val ca = cos(angle)
            val sa = sin(angle)
            val tx = -sa
            val tz = ca
            val height = 0.72f + (b % 4) * 0.14f
            val lean = 0.18f + (b % 3) * 0.14f
            val startR = 0.04f + (b % 3) * 0.04f
            val halfW0 = 0.042f

            for (s in 0..segs) {
                val t = s.toFloat() / segs
                val curve = t * t * lean
                val cx = ca * (startR + curve)
                val cy = t * height - t * t * t * 0.09f
                val cz = sa * (startR + curve)
                val w = halfW0 * (1f - t * 0.92f)

                val nUp = Vec3(ca * 0.35f, 0.92f, sa * 0.35f).normalized()
                // Left edge
                verts.add(cx - tx * w); verts.add(cy); verts.add(cz - tz * w)
                verts.add(nUp.x - tx * 0.25f); verts.add(nUp.y); verts.add(nUp.z - tz * 0.25f)
                verts.add(0f); verts.add(t)
                // Right edge
                verts.add(cx + tx * w); verts.add(cy); verts.add(cz + tz * w)
                verts.add(nUp.x + tx * 0.25f); verts.add(nUp.y); verts.add(nUp.z + tz * 0.25f)
                verts.add(1f); verts.add(t)
            }
            for (s in 0 until segs) {
                val i0 = (base + s * 2).toShort()
                val i1 = (i0 + 1).toShort()
                val i2 = (i0 + 2).toShort()
                val i3 = (i0 + 3).toShort()
                inds.add(i0); inds.add(i1); inds.add(i2)
                inds.add(i1); inds.add(i3); inds.add(i2)
            }
            base += (segs + 1) * 2
        }
        return MeshData(verts.toFloatArray(), inds.toShortArray())
    }

    /**
     * Sculpted angular-yet-weathered karst limestone boulder with cleavage planes and
     * distortion-free triplanar/box-projected UVs (no pinched polar texture swirls!).
     */
    fun buildBoulderMesh(stacks: Int = 14, slices: Int = 18, variant: Int = 0): MeshData {
        val verts = FloatArray((stacks + 1) * (slices + 1) * MeshBuilders.STRIDE_FLOATS)
        val inds = ShortArray(stacks * slices * 6)
        val seed = 43 + variant * 59
        var vi = 0
        for (i in 0..stacks) {
            val phi = PI.toFloat() * i / stacks
            val sinP = sin(phi)
            val cosP = cos(phi)
            for (j in 0..slices) {
                val theta = (2.0 * PI * j / slices).toFloat()
                val dx = cos(theta) * sinP
                val dy = cosP
                val dz = sin(theta) * sinP

                val n1 = (smoothNoise3(dx * 1.9f + 2f, dy * 1.9f + 4f, dz * 1.9f + 1f, seed) - 0.5f) * 0.42f
                val n2 = (smoothNoise3(dx * 4.2f + 9f, dy * 4.2f, dz * 4.2f + 6f, seed + 7) - 0.5f) * 0.16f
                // Subtle horizontal karst cleavage shelf & flattened resting base
                val strata = sin(dy * 7.5f + variant * 1.4f) * 0.06f
                val rad = (0.94f + n1 + n2 + strata).coerceIn(0.68f, 1.25f)
                var px = dx * rad
                var py = dy * rad
                var pz = dz * rad
                if (py < -0.55f) py = -0.55f + (py + 0.55f) * 0.35f // Flatten underside on beach
                if (py > 0.62f && variant == 0) py = 0.62f + (py - 0.62f) * 0.45f // Flat weathered crest

                // Box-projected UV based on dominant axis (zero pole pinching!)
                val ax = abs(dx); val ay = abs(dy); val az = abs(dz)
                val u: Float; val v: Float
                when {
                    ay >= ax && ay >= az -> { u = px * 0.65f + 0.5f; v = pz * 0.65f + 0.5f }
                    ax >= az -> { u = pz * 0.65f + 0.5f; v = py * 0.65f + 0.5f }
                    else -> { u = px * 0.65f + 0.5f; v = py * 0.65f + 0.5f }
                }

                verts[vi++] = px; verts[vi++] = py; verts[vi++] = pz
                verts[vi++] = dx; verts[vi++] = dy; verts[vi++] = dz
                verts[vi++] = u; verts[vi++] = v
            }
        }
        val stride = slices + 1
        var ii = 0
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                inds[ii++] = a; inds[ii++] = d; inds[ii++] = b
                inds[ii++] = d; inds[ii++] = c; inds[ii++] = b
            }
        }
        recomputeSmoothNormals(verts, inds, ii)
        return MeshData(verts, inds, ii)
    }

    /**
     * Sculpted pebble beach / wooded hillside mound in [-1..1] x [0..1] x [-1..1] footprint.
     * Gently undulating terrain with tapered perimeter dipping below y=0 and clean planar UVs.
     */
    fun buildTerrainMoundMesh(cols: Int = 26, rows: Int = 18, variant: Int = 0): MeshData {
        val stride = cols + 1
        val verts = FloatArray(stride * (rows + 1) * MeshBuilders.STRIDE_FLOATS)
        val inds = ShortArray(cols * rows * 6)
        val seed = 71 + variant * 41
        var vi = 0
        for (r in 0..rows) {
            val tz = r.toFloat() / rows
            val z = -1f + tz * 2f
            for (c in 0..cols) {
                val tx = c.toFloat() / cols
                val x = -1f + tx * 2f
                val distSq = x * x + z * z
                val radial = sqrt(distSq).coerceAtMost(1.35f)
                // Smooth dome footprint tapering gracefully under river/ground plane
                val envelope = (1f - (radial * radial).coerceIn(0f, 1f)).let {
                    if (variant == 1) sqrt(it) * 0.85f + it * 0.15f else it * (1.25f - 0.25f * it)
                }
                val undul = (smoothNoise3(x * 2.1f + 3f, 0.5f, z * 2.1f + 5f, seed) - 0.5f) * 0.34f
                val fine = (smoothNoise3(x * 4.8f, 1.2f, z * 4.8f, seed + 11) - 0.5f) * 0.10f
                val y = (envelope + (undul + fine) * envelope - (1f - envelope) * 0.22f)

                verts[vi++] = x
                verts[vi++] = y
                verts[vi++] = z
                verts[vi++] = 0f; verts[vi++] = 1f; verts[vi++] = 0f
                // Clean undistorted top-down UVs tiled evenly across the mound
                verts[vi++] = (x + 1f) * 1.4f
                verts[vi++] = (z + 1f) * 1.4f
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
        recomputeSmoothNormals(verts, inds, ii)
        return MeshData(verts, inds, ii)
    }

    /**
     * Multi-layered 3D Ardèche gorge mountain range with real ridges, gullies, stepped limestone
     * escarpments, smooth terrain normals, and world-scaled UV coordinates.
     */
    fun buildGorgeMountainMesh(cols: Int = 72, rows: Int = 14): MeshData {
        val stride = cols + 1
        val verts = FloatArray(stride * (rows + 1) * MeshBuilders.STRIDE_FLOATS)
        val inds = ShortArray(cols * rows * 6)
        var vi = 0
        for (r in 0..rows) {
            val rv = r.toFloat() / rows // 0 = valley floor front, 1 = high distant ridge crest
            for (c in 0..cols) {
                val cu = c.toFloat() / cols
                val x = -34f + cu * 82f
                val ridgeBase = 5.8f + abs(sin(cu * 10.6f + 0.4f)) * 5.2f + cos(cu * 21.5f) * 2.1f + sin(cu * 37.0f) * 0.85f
                val gully = (smoothNoise3(cu * 7.5f, rv * 3.0f, 0.5f, 89) - 0.5f) * 2.6f * (0.25f + 0.75f * rv)
                val terrace = sin(rv * 11f + sin(cu * 14f) * 0.8f) * 0.42f * (1f - rv * 0.5f)
                val y = -7.5f + (ridgeBase + 7.5f) * (rv * 0.86f + rv * rv * 0.14f) + gully * 0.55f + terrace
                val z = -15.0f - rv * 11.5f - abs(cu - 0.5f) * 4.2f + sin(cu * 16.0f + rv * 2.5f) * 1.4f

                verts[vi++] = x
                verts[vi++] = y
                verts[vi++] = z
                verts[vi++] = 0f; verts[vi++] = 0.5f; verts[vi++] = 0.86f
                verts[vi++] = cu * 4.8f
                verts[vi++] = rv * 2.2f
            }
        }
        var ii = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val a = (r * stride + c).toShort()
                val b = (a + 1).toShort()
                val d = ((r + 1) * stride + c).toShort()
                val e = (d + 1).toShort()
                inds[ii++] = a; inds[ii++] = b; inds[ii++] = d
                inds[ii++] = b; inds[ii++] = e; inds[ii++] = d
            }
        }
        recomputeSmoothNormals(verts, inds, ii)
        return MeshData(verts, inds, ii)
    }

    /**
     * Sleek pointed Ardèche touring kayak hull oriented along Z in [-1..1] with upturned bow/stern
     * rocker, flat stable keel, beveled chines, and clean longitudinal hull UVs.
     */
    fun buildKayakHullMesh(lengthSegs: Int = 20, ringSegs: Int = 14): MeshData {
        val stride = ringSegs + 1
        val verts = FloatArray((lengthSegs + 1) * stride * MeshBuilders.STRIDE_FLOATS)
        val inds = ShortArray(lengthSegs * ringSegs * 6)
        var vi = 0
        for (i in 0..lengthSegs) {
            val t = i.toFloat() / lengthSegs // 0 = stern, 1 = bow
            val z = -1f + t * 2f
            val uProfile = abs(z) // 0 at center, 1 at pointed tips
            val width = (1f - uProfile * uProfile).coerceAtLeast(0.03f).let { sqrt(it) * (1f - 0.12f * uProfile) }
            val height = (1f - uProfile * uProfile * 0.72f).coerceAtLeast(0.18f)
            val rockerY = uProfile * uProfile * uProfile * 0.36f
            for (j in 0..ringSegs) {
                val v = j.toFloat() / ringSegs
                val theta = (2.0 * PI * v).toFloat()
                val cx = cos(theta)
                val sy = sin(theta)
                // Flatter hull bottom, slightly peaked foredeck ridge
                val deckShape = if (sy > 0f) sy * (0.72f + 0.28f * (1f - abs(cx))) else sy * 0.52f
                val x = cx * width
                val y = deckShape * height + rockerY
                verts[vi++] = x
                verts[vi++] = y
                verts[vi++] = z
                verts[vi++] = cx; verts[vi++] = sy; verts[vi++] = 0f
                verts[vi++] = v
                verts[vi++] = t * 2.0f
            }
        }
        var ii = 0
        for (i in 0 until lengthSegs) {
            for (j in 0 until ringSegs) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                inds[ii++] = a; inds[ii++] = d; inds[ii++] = b
                inds[ii++] = d; inds[ii++] = c; inds[ii++] = b
            }
        }
        recomputeSmoothNormals(verts, inds, ii)
        return MeshData(verts, inds, ii)
    }

    /**
     * Pitched gable roof mesh centered at base y=0, width [-0.55..0.55], depth [-0.55..0.55],
     * ridge rising to y=1.0 along the X axis, with tile-aligned UVs running straight down each slope.
     */
    fun buildGableRoofMesh(): MeshData {
        val hw = 0.56f
        val hd = 0.58f
        val rh = 1.0f
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        fun addQuad(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, u0: Float, v0: Float, u1: Float, v1: Float) {
            val n = (p1 - p0).cross(p2 - p0).normalized()
            val base = (verts.size / MeshBuilders.STRIDE_FLOATS).toShort()
            verts.add(p0.x); verts.add(p0.y); verts.add(p0.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u0); verts.add(v0)
            verts.add(p1.x); verts.add(p1.y); verts.add(p1.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u1); verts.add(v0)
            verts.add(p2.x); verts.add(p2.y); verts.add(p2.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u0); verts.add(v1)
            verts.add(p3.x); verts.add(p3.y); verts.add(p3.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u1); verts.add(v1)
            inds.add(base); inds.add((base + 1).toShort()); inds.add((base + 2).toShort())
            inds.add((base + 1).toShort()); inds.add((base + 3).toShort()); inds.add((base + 2).toShort())
        }
        fun addTri(p0: Vec3, p1: Vec3, p2: Vec3, u0: Float, v0: Float, u1: Float, v1: Float, u2: Float, v2: Float) {
            val n = (p1 - p0).cross(p2 - p0).normalized()
            val base = (verts.size / MeshBuilders.STRIDE_FLOATS).toShort()
            verts.add(p0.x); verts.add(p0.y); verts.add(p0.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u0); verts.add(v0)
            verts.add(p1.x); verts.add(p1.y); verts.add(p1.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u1); verts.add(v1)
            verts.add(p2.x); verts.add(p2.y); verts.add(p2.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u2); verts.add(v2)
            inds.add(base); inds.add((base + 1).toShort()); inds.add((base + 2).toShort())
        }
        // Front slope (+Z)
        addQuad(Vec3(-hw, 0f, hd), Vec3(hw, 0f, hd), Vec3(-hw, rh, 0f), Vec3(hw, rh, 0f), 0f, 0f, 2.2f, 1.4f)
        // Back slope (-Z)
        addQuad(Vec3(hw, 0f, -hd), Vec3(-hw, 0f, -hd), Vec3(hw, rh, 0f), Vec3(-hw, rh, 0f), 0f, 0f, 2.2f, 1.4f)
        // Left gable triangle
        addTri(Vec3(-hw, 0f, -hd), Vec3(-hw, 0f, hd), Vec3(-hw, rh, 0f), 0f, 0f, 1f, 0f, 0.5f, 1f)
        // Right gable triangle
        addTri(Vec3(hw, 0f, hd), Vec3(hw, 0f, -hd), Vec3(hw, rh, 0f), 0f, 0f, 1f, 0f, 0.5f, 1f)
        // Underside overhang cap
        addQuad(Vec3(-hw, 0f, -hd), Vec3(hw, 0f, -hd), Vec3(-hw, 0f, hd), Vec3(hw, 0f, hd), 0f, 0f, 1f, 1f)
        return MeshData(verts.toFloatArray(), inds.toShortArray())
    }

    /**
     * True hollow vaulted masonry bridge arch bay (spandrel walls + semicircular inner barrel vault)
     * in x in [-0.5..0.5], y in [0..1.0], z in [-0.5..0.5].
     * The river literally shines straight through the open bridge arch!
     */
    fun buildBridgeArchBayMesh(segs: Int = 20): MeshData {
        val innerRx = 0.42f
        val innerRy = 0.68f
        val hz = 0.5f
        val topY = 1.0f
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()

        fun addQuad(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, n: Vec3, u0: Float, v0: Float, u1: Float, v1: Float) {
            val base = (verts.size / MeshBuilders.STRIDE_FLOATS).toShort()
            verts.add(p0.x); verts.add(p0.y); verts.add(p0.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u0); verts.add(v0)
            verts.add(p1.x); verts.add(p1.y); verts.add(p1.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u1); verts.add(v0)
            verts.add(p2.x); verts.add(p2.y); verts.add(p2.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u0); verts.add(v1)
            verts.add(p3.x); verts.add(p3.y); verts.add(p3.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u1); verts.add(v1)
            inds.add(base); inds.add((base + 1).toShort()); inds.add((base + 2).toShort())
            inds.add((base + 1).toShort()); inds.add((base + 3).toShort()); inds.add((base + 2).toShort())
        }

        val nFront = Vec3(0f, 0f, 1f)
        val nBack = Vec3(0f, 0f, -1f)
        for (i in 0 until segs) {
            val t0 = i.toFloat() / segs
            val t1 = (i + 1).toFloat() / segs
            val a0 = PI.toFloat() * (1f - t0)
            val a1 = PI.toFloat() * (1f - t1)
            val ax0 = cos(a0) * innerRx; val ay0 = sin(a0) * innerRy
            val ax1 = cos(a1) * innerRx; val ay1 = sin(a1) * innerRy
            val ox0 = -0.5f + t0
            val ox1 = -0.5f + t1

            // Front spandrel wall above arch curve
            addQuad(
                Vec3(ax0, ay0, hz), Vec3(ax1, ay1, hz),
                Vec3(ox0, topY, hz), Vec3(ox1, topY, hz),
                nFront, ax0 + 0.5f, ay0, ax1 + 0.5f, topY
            )
            // Back spandrel wall above arch curve
            addQuad(
                Vec3(ax1, ay1, -hz), Vec3(ax0, ay0, -hz),
                Vec3(ox1, topY, -hz), Vec3(ox0, topY, -hz),
                nBack, ax1 + 0.5f, ay1, ax0 + 0.5f, topY
            )
            // Curved stone soffit barrel vault underside
            val midA = (a0 + a1) * 0.5f
            val nVault = Vec3(-cos(midA), -sin(midA), 0f).normalized()
            addQuad(
                Vec3(ax0, ay0, -hz), Vec3(ax1, ay1, -hz),
                Vec3(ax0, ay0, hz), Vec3(ax1, ay1, hz),
                nVault, t0 * 2.2f, 0f, t1 * 2.2f, 1.0f
            )
        }
        fun addTri(p0: Vec3, p1: Vec3, p2: Vec3, n: Vec3, u0: Float, v0: Float, u1: Float, v1: Float, u2: Float, v2: Float) {
            val base = (verts.size / MeshBuilders.STRIDE_FLOATS).toShort()
            verts.add(p0.x); verts.add(p0.y); verts.add(p0.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u0); verts.add(v0)
            verts.add(p1.x); verts.add(p1.y); verts.add(p1.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u1); verts.add(v1)
            verts.add(p2.x); verts.add(p2.y); verts.add(p2.z); verts.add(n.x); verts.add(n.y); verts.add(n.z); verts.add(u2); verts.add(v2)
            inds.add(base); inds.add((base + 1).toShort()); inds.add((base + 2).toShort())
        }
        // Left & right spandrel cheek fills down to springing line (y=0)
        val lEdgeX = -innerRx
        val rEdgeX = innerRx
        addTri(Vec3(-0.5f, 0f, hz), Vec3(lEdgeX, 0f, hz), Vec3(-0.5f, topY, hz), nFront, 0f, 0f, 0.1f, 0f, 0f, 1f)
        addTri(Vec3(rEdgeX, 0f, hz), Vec3(0.5f, 0f, hz), Vec3(0.5f, topY, hz), nFront, 0.9f, 0f, 1f, 0f, 1f, 1f)
        addTri(Vec3(lEdgeX, 0f, -hz), Vec3(-0.5f, 0f, -hz), Vec3(-0.5f, topY, -hz), nBack, 0.1f, 0f, 0f, 0f, 0f, 1f)
        addTri(Vec3(0.5f, 0f, -hz), Vec3(rEdgeX, 0f, -hz), Vec3(0.5f, topY, -hz), nBack, 1f, 0f, 0.9f, 0f, 1f, 1f)

        return MeshData(verts.toFloatArray(), inds.toShortArray())
    }
}
