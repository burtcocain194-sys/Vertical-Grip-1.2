package com.example.engine3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-detail smooth sculpted 3D character mesh kit with:
 * - Seamless cylindrical/spherical UV wrapping (duplicated seam vertex at u=1.0f, zero backward wrap)
 * - True area-weighted smooth averaged vertex normals across rings (zero flat-faceted edges)
 * - Zero boxy cubes: sculpted nose, ears, hair, beard, helmet, boots & harness belt are all smooth lofts/ellipsoids
 * - Hemispherical joint overlap domes (-0.10..1.10) on every limb segment so elbows & knees NEVER show gaps
 * - Anatomically accurate hands with CORRECT medial thumb orientation for both left & right hands
 *   (thumbSide = if (isLeft) -1f else 1f so rotY=180° wall-facing AND rotY=0° front-facing match real human hands!)
 */
object CharacterMeshBuilders {

    private class Builder {
        val verts = ArrayList<Float>(4096)
        val inds = ArrayList<Short>(4096)

        fun addVertex(p: Vec3, n: Vec3, u: Float, v: Float): Short {
            val idx = (verts.size / MeshBuilders.STRIDE_FLOATS).toShort()
            verts.add(p.x); verts.add(p.y); verts.add(p.z)
            verts.add(n.x); verts.add(n.y); verts.add(n.z)
            verts.add(u); verts.add(v)
            return idx
        }

        fun addTriIdx(a: Short, b: Short, c: Short) {
            inds.add(a); inds.add(b); inds.add(c)
        }

        /**
         * Smooth closed loft connecting horizontal rings (bottom to top) with:
         * - Outward CCW winding matching ringSmooth (+X at a=0, +Z at a=pi/2)
         * - Seamless UV wrap (emits sides+1 columns so last quad interpolates to u=1.0f)
         * - True area-weighted smooth averaged vertex normals (seam column shares column 0 normal!)
         */
        fun addLoft(
            rings: List<List<Vec3>>,
            capBottom: Boolean = true,
            capTop: Boolean = true,
            uScale: Float = 1f,
            vScale: Float = 1f
        ) {
            val ringCount = rings.size
            if (ringCount < 2) return
            val sides = rings[0].size
            if (sides < 3) return

            val cols = sides + 1
            val normals = Array(ringCount) { Array(sides) { Vec3(0f, 0f, 0f) } }

            // Accumulate area-weighted face normals for every quad around the loft
            for (r in 0 until ringCount - 1) {
                val r0 = rings[r]
                val r1 = rings[r + 1]
                for (i in 0 until sides) {
                    val j = (i + 1) % sides
                    val p0j = r0[j]
                    val p0i = r0[i]
                    val p1i = r1[i]
                    val p1j = r1[j]
                    val n1 = (p0i - p0j).cross(p1i - p0j)
                    val n2 = (p1i - p0j).cross(p1j - p0j)
                    normals[r][j] = normals[r][j] + n1 + n2
                    normals[r][i] = normals[r][i] + n1
                    normals[r + 1][i] = normals[r + 1][i] + n1 + n2
                    normals[r + 1][j] = normals[r + 1][j] + n2
                }
            }

            // Include bottom/top cap contributions gently so rim normals round naturally into domes
            var botCenter = Vec3(0f, 0f, 0f)
            if (capBottom) {
                val bot = rings.first()
                for (p in bot) botCenter = botCenter + p
                botCenter = botCenter * (1f / sides)
                for (i in 0 until sides) {
                    val j = (i + 1) % sides
                    val cn = (bot[i] - botCenter).cross(bot[j] - botCenter)
                    normals[0][i] = normals[0][i] + cn * 0.6f
                    normals[0][j] = normals[0][j] + cn * 0.6f
                }
            }
            var topCenter = Vec3(0f, 0f, 0f)
            if (capTop) {
                val top = rings.last()
                for (p in top) topCenter = topCenter + p
                topCenter = topCenter * (1f / sides)
                for (i in 0 until sides) {
                    val j = (i + 1) % sides
                    val cn = (top[j] - topCenter).cross(top[i] - topCenter)
                    normals[ringCount - 1][i] = normals[ringCount - 1][i] + cn * 0.6f
                    normals[ringCount - 1][j] = normals[ringCount - 1][j] + cn * 0.6f
                }
            }

            // Compute cumulative arc length V so UV aspect stays uniform across unequal ring spacings
            val vCoords = FloatArray(ringCount)
            var totalLen = 0f
            for (r in 1 until ringCount) {
                var c0 = Vec3(0f, 0f, 0f)
                var c1 = Vec3(0f, 0f, 0f)
                for (i in 0 until sides) {
                    c0 = c0 + rings[r - 1][i]
                    c1 = c1 + rings[r][i]
                }
                val seg = ((c1 - c0) * (1f / sides)).length()
                totalLen += if (seg > 1e-4f) seg else 0.001f
                vCoords[r] = totalLen
            }
            val invLen = if (totalLen > 1e-5f) 1f / totalLen else 1f

            val baseIdx = (verts.size / MeshBuilders.STRIDE_FLOATS).toInt()
            for (r in 0 until ringCount) {
                val ring = rings[r]
                val v = vCoords[r] * invLen * vScale
                for (i in 0 until cols) {
                    val wrapI = i % sides
                    val p = ring[wrapI]
                    val rawN = normals[r][wrapI]
                    val n = if (rawN.length() > 1e-6f) rawN.normalized() else Vec3(0f, 1f, 0f)
                    val u = (i.toFloat() / sides) * uScale
                    addVertex(p, n, u, v)
                }
            }

            for (r in 0 until ringCount - 1) {
                val o0 = baseIdx + r * cols
                val o1 = baseIdx + (r + 1) * cols
                for (i in 0 until sides) {
                    val a = (o0 + i + 1).toShort()
                    val b = (o0 + i).toShort()
                    val c = (o1 + i).toShort()
                    val d = (o1 + i + 1).toShort()
                    addTriIdx(a, b, c)
                    addTriIdx(a, c, d)
                }
            }

            if (capBottom) {
                val cIdx = addVertex(botCenter, Vec3(0f, -1f, 0f), 0.5f, 0f)
                val o0 = baseIdx
                for (i in 0 until sides) {
                    addTriIdx(cIdx, (o0 + i).toShort(), (o0 + i + 1).toShort())
                }
            }
            if (capTop) {
                val cIdx = addVertex(topCenter, Vec3(0f, 1f, 0f), 0.5f, vScale)
                val oTop = baseIdx + (ringCount - 1) * cols
                for (i in 0 until sides) {
                    addTriIdx(cIdx, (oTop + i + 1).toShort(), (oTop + i).toShort())
                }
            }
        }

        /** Smooth parametric ellipsoid with analytic outward normals and seamless spherical UVs. */
        fun addSmoothEllipsoid(
            center: Vec3,
            rx: Float,
            ry: Float,
            rz: Float,
            latSegs: Int = 8,
            lonSegs: Int = 12,
            tiltXDeg: Float = 0f,
            tiltZDeg: Float = 0f
        ) {
            val cols = lonSegs + 1
            val baseIdx = (verts.size / MeshBuilders.STRIDE_FLOATS).toInt()
            val tx = Math.toRadians(tiltXDeg.toDouble()).toFloat()
            val tz = Math.toRadians(tiltZDeg.toDouble()).toFloat()
            val cxr = cos(tx); val sxr = sin(tx)
            val czr = cos(tz); val szr = sin(tz)

            fun rot(v: Vec3): Vec3 {
                // Rotate X then Z
                val y1 = v.y * cxr - v.z * sxr
                val z1 = v.y * sxr + v.z * cxr
                val x2 = v.x * czr - y1 * szr
                val y2 = v.x * szr + y1 * czr
                return Vec3(x2, y2, z1)
            }

            for (r in 0..latSegs) {
                val v = r.toFloat() / latSegs
                val phi = (v - 0.5f) * PI.toFloat()
                val cp = cos(phi)
                val sp = sin(phi)
                for (c in 0 until cols) {
                    val u = c.toFloat() / lonSegs
                    val theta = u * 2f * PI.toFloat()
                    val ct = cos(theta)
                    val st = sin(theta)
                    val local = Vec3(cp * ct * rx, sp * ry, cp * st * rz)
                    val normLocal = Vec3(
                        cp * ct / rx.coerceAtLeast(1e-4f),
                        sp / ry.coerceAtLeast(1e-4f),
                        cp * st / rz.coerceAtLeast(1e-4f)
                    ).normalized()
                    addVertex(center + rot(local), rot(normLocal).normalized(), u, v)
                }
            }
            for (r in 0 until latSegs) {
                val o0 = baseIdx + r * cols
                val o1 = baseIdx + (r + 1) * cols
                for (c in 0 until lonSegs) {
                    val a = (o0 + c + 1).toShort()
                    val b = (o0 + c).toShort()
                    val cIdx = (o1 + c).toShort()
                    val d = (o1 + c + 1).toShort()
                    addTriIdx(a, b, cIdx)
                    addTriIdx(a, cIdx, d)
                }
            }
        }

        /** Smooth curved tubular loft along a 3D centerline with parallel-transport frames (zero twist!). */
        fun addSmoothTube(
            points: List<Vec3>,
            radii: List<Float>,
            sides: Int = 10,
            capStart: Boolean = true,
            capEnd: Boolean = true,
            domeEndRadius: Float = 0f
        ) {
            if (points.size < 2) return
            val allPts = ArrayList<Vec3>(points.size + 4)
            val allRads = ArrayList<Float>(radii.size + 4)
            allPts.addAll(points)
            allRads.addAll(radii)

            if (domeEndRadius > 0f) {
                val dirEnd = (points.last() - points[points.lastIndex - 1]).normalized()
                val tip = points.last()
                allPts.add(tip + dirEnd * (domeEndRadius * 0.55f))
                allRads.add(domeEndRadius * 0.78f)
                allPts.add(tip + dirEnd * (domeEndRadius * 0.92f))
                allRads.add(domeEndRadius * 0.34f)
            }

            // Build twist-free parallel-transport rings
            val rings = ArrayList<List<Vec3>>(allPts.size)
            var prevTang = (allPts[1] - allPts[0]).normalized()
            val initRef = if (abs(prevTang.z) < 0.85f) Vec3(0f, 0f, 1f) else Vec3(1f, 0f, 0f)
            var u = prevTang.cross(initRef).normalized()
            var v = prevTang.cross(u).normalized()

            for (k in allPts.indices) {
                val p = allPts[k]
                val r = allRads[k]
                val tang = when (k) {
                    0 -> (allPts[1] - p).normalized()
                    allPts.lastIndex -> (p - allPts[k - 1]).normalized()
                    else -> {
                        val t = (allPts[k + 1] - allPts[k - 1])
                        if (t.length() > 1e-5f) t.normalized() else prevTang
                    }
                }
                if (k > 0) {
                    // Gram-Schmidt orthogonalize previous U against new tangent to prevent sudden flips
                    var nu = u - tang * u.dot(tang)
                    if (nu.length() < 1e-4f) {
                        val ref = if (abs(tang.z) < 0.85f) Vec3(0f, 0f, 1f) else Vec3(1f, 0f, 0f)
                        nu = tang.cross(ref)
                    }
                    u = nu.normalized()
                    v = tang.cross(u).normalized()
                }
                prevTang = tang
                val ring = ArrayList<Vec3>(sides)
                for (i in 0 until sides) {
                    val a = (2.0 * PI * i / sides).toFloat()
                    ring.add(p + u * (cos(a) * r) + v * (sin(a) * r))
                }
                rings.add(ring)
            }
            addLoft(rings, capBottom = capStart, capTop = capEnd)
        }

        /** Smooth open-or-closed ring band (ideal for waist belt & padded leg loops with clean UV webbing!). */
        fun addRingBand(
            rings: List<List<Vec3>>,
            uScale: Float = 1f,
            vScale: Float = 1f
        ) {
            addLoft(rings, capBottom = true, capTop = true, uScale = uScale, vScale = vScale)
        }

        fun build(): MeshData = MeshData(verts.toFloatArray(), inds.toShortArray())
    }

    /** Generates a smooth elliptical contour ring at height y (+X at a=0, +Z face-forward at a=pi/2). */
    private fun ringSmooth(
        y: Float,
        rx: Float,
        rzFront: Float,
        rzBack: Float,
        zOff: Float = 0f,
        chinPinch: Float = 0f,
        cheekPinch: Float = 0f,
        sides: Int = 18
    ): List<Vec3> {
        val out = ArrayList<Vec3>(sides)
        for (i in 0 until sides) {
            val a = (2.0 * PI * i / sides).toFloat()
            val sa = sin(a)
            val ca = cos(a)
            val rz = if (sa >= 0f) rzFront else rzBack
            val pinch = if (sa > 0.25f) (1f - chinPinch * (sa * sa)) else 1f
            val cheek = if (cheekPinch != 0f) (1f + cheekPinch * abs(ca) * sa.coerceIn(-0.1f, 1f)) else 1f
            out.add(Vec3(ca * rx * pinch * cheek, y, zOff + sa * rz))
        }
        return out
    }

    /**
     * High-resolution sculpted human head facing **+Z** (rotate 180° around Y to face -Z wall).
     * 36 radial sides × 19 anatomical rings with contoured jawline, chin, cheeks, cheekbones,
     * subtle eye socket recess, brow ridge, temples, forehead & cranium dome, refined multi-part
     * nose (bridge, tip, nostril wings) and sculpted contoured ears (helix, concha, lobe).
     */
    fun buildSculptedHeadMesh(): MeshData {
        val b = Builder()
        val s = 36

        fun headRing(
            y: Float,
            rx: Float,
            rzFront: Float,
            rzBack: Float,
            zOff: Float = 0f,
            chinPinch: Float = 0f,
            cheekFill: Float = 0f,
            browRidge: Float = 0f,
            eyeRecess: Float = 0f,
            templeInset: Float = 0f,
            jawSquare: Float = 0f
        ): List<Vec3> {
            val out = ArrayList<Vec3>(s)
            for (i in 0 until s) {
                val a = (2.0 * PI * i / s).toFloat()
                val sa = sin(a)
                val ca = cos(a)
                val frontMask = sa.coerceIn(0f, 1f)
                val sideMask = abs(ca)

                var rX = rx
                var rZ = if (sa >= 0f) rzFront else rzBack

                // Chin taper at bottom front
                if (chinPinch > 0f && sa > 0.15f) {
                    rX *= (1f - chinPinch * sa * sa)
                }
                // Subtle mandibular angle width on lower jaw sides
                if (jawSquare > 0f && sa in -0.25f..0.45f) {
                    val jawBand = (1f - abs(sa - 0.10f) / 0.35f).coerceIn(0f, 1f)
                    rX += jawSquare * sideMask * jawBand
                }
                // Soft zygomatic cheekbone fullness
                if (cheekFill > 0f && sa > 0.10f) {
                    val cheekBell = sin(sideMask * PI.toFloat()).coerceIn(0f, 1f) * frontMask
                    rX += cheekFill * cheekBell * 0.65f
                    rZ += cheekFill * cheekBell * 0.85f
                }
                // Subtle bilateral eye-socket hollow framing the nose bridge
                if (eyeRecess > 0f && sa > 0.45f) {
                    val socketX = abs(abs(ca) - 0.34f)
                    if (socketX < 0.24f) {
                        val sBell = cos((socketX / 0.24f) * (PI.toFloat() * 0.5f))
                        rZ -= eyeRecess * sBell * sBell * frontMask
                    }
                }
                // Natural supraorbital brow ridge
                if (browRidge > 0f && sa > 0.52f) {
                    val bBell = cos((sideMask / 0.72f).coerceIn(0f, 1f) * (PI.toFloat() * 0.5f))
                    rZ += browRidge * bBell * frontMask
                }
                // Subtle temple flatten above outer brow
                if (templeInset > 0f && sa in 0.12f..0.68f) {
                    rX -= templeInset * sideMask * frontMask
                }

                out.add(Vec3(ca * rX, y, zOff + sa * rZ))
            }
            return out
        }

        val rings = listOf(
            // Sealed neck transition tucking naturally into collar/torso
            headRing(-0.124f, 0.044f, 0.042f, 0.046f, zOff = -0.012f),
            headRing(-0.114f, 0.048f, 0.048f, 0.050f, zOff = -0.008f),
            // Rounded submental / chin bottom
            headRing(-0.106f, 0.036f, 0.054f, 0.034f, zOff = 0.016f, chinPinch = 0.26f),
            // Chin tip
            headRing(-0.094f, 0.050f, 0.072f, 0.046f, zOff = 0.016f, chinPinch = 0.26f),
            // Lower jaw contour
            headRing(-0.078f, 0.068f, 0.088f, 0.060f, zOff = 0.012f, chinPinch = 0.16f, jawSquare = 0.005f),
            // Mid jaw / mandibular angle
            headRing(-0.060f, 0.080f, 0.097f, 0.074f, zOff = 0.007f, chinPinch = 0.10f, jawSquare = 0.006f),
            // Lower cheek & mouth band
            headRing(-0.042f, 0.087f, 0.101f, 0.085f, zOff = 0.004f, chinPinch = 0.05f, cheekFill = 0.004f),
            // Mid cheek / upper lip
            headRing(-0.026f, 0.092f, 0.103f, 0.093f, zOff = 0.002f, cheekFill = 0.007f),
            // Zygomatic cheekbones
            headRing(-0.010f, 0.095f, 0.104f, 0.099f, zOff = 0.000f, cheekFill = 0.009f),
            // Infraorbital / lower eye socket
            headRing( 0.006f, 0.096f, 0.104f, 0.103f, zOff = -0.001f, eyeRecess = 0.0055f),
            // Eye line
            headRing( 0.021f, 0.096f, 0.105f, 0.106f, zOff = -0.002f, eyeRecess = 0.0065f, templeInset = 0.002f),
            // Supraorbital brow ridge
            headRing( 0.036f, 0.097f, 0.107f, 0.108f, zOff = -0.003f, browRidge = 0.0055f, templeInset = 0.003f),
            // Lower forehead
            headRing( 0.054f, 0.097f, 0.107f, 0.109f, zOff = -0.004f, templeInset = 0.002f),
            // Mid forehead
            headRing( 0.072f, 0.094f, 0.104f, 0.107f, zOff = -0.005f),
            // Upper forehead / hairline zone
            headRing( 0.090f, 0.088f, 0.096f, 0.101f, zOff = -0.006f),
            // Upper cranium curve
            headRing( 0.106f, 0.076f, 0.082f, 0.090f, zOff = -0.008f),
            // High crown
            headRing( 0.119f, 0.058f, 0.062f, 0.068f, zOff = -0.009f),
            // Crown taper
            headRing( 0.128f, 0.035f, 0.038f, 0.042f, zOff = -0.010f),
            // Smooth apex
            headRing( 0.133f, 0.014f, 0.015f, 0.017f, zOff = -0.010f)
        )
        b.addLoft(rings, capBottom = true, capTop = true)

        // Sculpted multi-part nose: root, bridge, tip, philtrum column & delicate alar wings
        b.addSmoothEllipsoid(Vec3(0f,  0.010f, 0.103f), 0.0095f, 0.014f, 0.012f, latSegs = 10, lonSegs = 16, tiltXDeg = -10f)
        b.addSmoothEllipsoid(Vec3(0f, -0.005f, 0.109f), 0.0105f, 0.024f, 0.015f, latSegs = 12, lonSegs = 18, tiltXDeg = -16f)
        b.addSmoothEllipsoid(Vec3(0f, -0.021f, 0.116f), 0.0125f, 0.0095f, 0.0115f, latSegs = 12, lonSegs = 18)
        b.addSmoothEllipsoid(Vec3(-0.0105f, -0.024f, 0.108f), 0.0068f, 0.0058f, 0.0080f, latSegs = 10, lonSegs = 14, tiltZDeg = 16f)
        b.addSmoothEllipsoid(Vec3( 0.0105f, -0.024f, 0.108f), 0.0068f, 0.0058f, 0.0080f, latSegs = 10, lonSegs = 14, tiltZDeg = -16f)
        // Subtle sculpted chin prominence
        b.addSmoothEllipsoid(Vec3(0f, -0.086f, 0.082f), 0.019f, 0.011f, 0.010f, latSegs = 8, lonSegs = 14)

        // Detailed anatomical ears (base, outer helix rim curve, lower soft earlobe)
        for (side in listOf(-1f, 1f)) {
            b.addSmoothEllipsoid(
                Vec3(side * 0.094f, -0.001f, -0.008f),
                0.0095f, 0.025f, 0.015f,
                latSegs = 10, lonSegs = 16,
                tiltZDeg = side * 12f
            )
            val helixPts = listOf(
                Vec3(side * 0.096f,  0.016f,  0.002f),
                Vec3(side * 0.103f,  0.023f, -0.008f),
                Vec3(side * 0.104f,  0.010f, -0.020f),
                Vec3(side * 0.100f, -0.010f, -0.020f),
                Vec3(side * 0.096f, -0.023f, -0.010f)
            )
            b.addSmoothTube(
                points = helixPts,
                radii = listOf(0.0038f, 0.0044f, 0.0042f, 0.0038f, 0.0046f),
                sides = 10,
                capStart = true,
                capEnd = true,
                domeEndRadius = 0.0045f
            )
            b.addSmoothEllipsoid(
                Vec3(side * 0.096f, -0.024f, -0.008f),
                0.0068f, 0.0072f, 0.0080f,
                latSegs = 8, lonSegs = 12,
                tiltZDeg = side * 8f
            )
        }
        return b.build()
    }

    /**
     * Ultra-fine full-coverage sculpted hair base facing +Z with strict outer clearance over buildSculptedHeadMesh
     * across crown, temples, sides, and nape. Only opens cleanly over the face (brow down to chin),
     * preventing ANY scalp gap from side, rear, or top-down climbing camera angles.
     */
    fun buildHairMesh(): MeshData {
        val b = Builder()
        val s = 52
        fun skullRing(
            y: Float,
            rx: Float,
            rzFront: Float,
            rzBack: Float,
            zOff: Float,
            waveAmp: Float,
            liftFront: Float = 0f,
            phase: Float = 0f
        ): List<Vec3> = List(s) { i ->
            val a = (i.toFloat() / s) * 2f * PI.toFloat()
            val ca = cos(a); val sa = sin(a)
            val backMask = (0.5f - sa * 0.5f).coerceIn(0f, 1f)
            val faceCut = ((sa - 0.36f) / 0.64f).coerceIn(0f, 1f)
            val fineStrand = (sin(a * 22f + phase) * 0.45f + sin(a * 38f - phase * 1.2f) * 0.35f + sin(a * 54f + phase * 0.7f) * 0.20f)
            val rScale = 1f + (fineStrand * 0.5f + 0.5f) * waveAmp * (0.45f + 0.55f * backMask)
            val rz = if (sa >= 0f) rzFront else rzBack
            Vec3(
                ca * rx * rScale,
                y + faceCut * faceCut * liftFront - backMask * 0.010f,
                zOff + sa * rz * rScale
            )
        }
        val rings = listOf(
            skullRing(0.008f, 0.112f, 0.114f, 0.120f, -0.008f, 0.022f, liftFront = 0.068f, phase = 0.0f),
            skullRing(0.028f, 0.115f, 0.117f, 0.123f, -0.007f, 0.025f, liftFront = 0.052f, phase = 0.3f),
            skullRing(0.050f, 0.116f, 0.119f, 0.125f, -0.006f, 0.027f, liftFront = 0.032f, phase = 0.6f),
            skullRing(0.074f, 0.113f, 0.116f, 0.122f, -0.006f, 0.027f, liftFront = 0.014f, phase = 0.9f),
            skullRing(0.096f, 0.105f, 0.109f, 0.115f, -0.007f, 0.025f, liftFront = 0.004f, phase = 1.2f),
            skullRing(0.114f, 0.091f, 0.095f, 0.102f, -0.008f, 0.022f, phase = 1.5f),
            skullRing(0.129f, 0.071f, 0.075f, 0.081f, -0.009f, 0.018f, phase = 1.8f),
            skullRing(0.140f, 0.046f, 0.049f, 0.053f, -0.010f, 0.013f, phase = 2.1f),
            skullRing(0.147f, 0.020f, 0.022f, 0.024f, -0.010f, 0.008f, phase = 2.4f)
        )
        b.addLoft(rings, capBottom = false, capTop = true)
        return b.build()
    }

    /**
     * Julia: ultra-fine continuous sculpted wavy shoulder-length bob facing +Z.
     * Lush full-coverage crown, silky fine multi-strand locks draping around temples & shoulders,
     * zero visible scalp from any angle.
     */
    fun buildCurlyBobHairMesh(): MeshData {
        val b = Builder()
        val s = 56
        fun bobRing(
            y: Float,
            rx: Float,
            rzFront: Float,
            rzBack: Float,
            zOff: Float,
            waveAmp: Float,
            phase: Float,
            faceOpen: Float,
            frontLift: Float = 0f,
            backDrop: Float = 0f
        ): List<Vec3> = List(s) { i ->
            val a = (i.toFloat() / s) * 2f * PI.toFloat()
            val ca = cos(a); val sa = sin(a)
            val backMask = (0.5f - sa * 0.5f).coerceIn(0f, 1f)
            val fMask = ((sa - faceOpen) / (1f - faceOpen).coerceAtLeast(0.1f)).coerceIn(0f, 1f)
            val frontRetreat = if (sa > faceOpen) 1f - fMask * fMask * 0.40f else 1f
            // Fine layered wave locks (never coarse sausages!)
            val wave = ((sin(a * 14f + phase) * 0.42f + sin(a * 26f - phase * 0.9f) * 0.34f + sin(a * 42f + phase * 1.5f) * 0.24f) * 0.5f + 0.5f) * waveAmp
            val rScale = 1f + wave * (0.36f + 0.64f * backMask)
            val rz = (if (sa >= 0f) rzFront else rzBack) * frontRetreat
            val rxEff = rx * rScale * (1f + if (fMask > 0f) fMask * 0.08f else 0f)
            val edgeCurl = (sin(a * 14f + phase) * 0.0055f + sin(a * 28f - phase) * 0.0028f) * backMask
            val yEff = y + fMask * fMask * frontLift - backMask * backDrop - edgeCurl
            Vec3(ca * rxEff, yEff, zOff + sa * rz * rScale)
        }
        val rings = listOf(
            bobRing(-0.146f, 0.126f, 0.036f, 0.146f, -0.022f, 0.068f, 2.8f, faceOpen = 0.06f, frontLift = 0.084f, backDrop = 0.030f),
            bobRing(-0.118f, 0.135f, 0.052f, 0.152f, -0.019f, 0.074f, 2.3f, faceOpen = 0.09f, frontLift = 0.090f, backDrop = 0.026f),
            bobRing(-0.084f, 0.140f, 0.066f, 0.152f, -0.016f, 0.074f, 1.8f, faceOpen = 0.13f, frontLift = 0.094f, backDrop = 0.022f),
            bobRing(-0.044f, 0.141f, 0.080f, 0.150f, -0.012f, 0.070f, 1.3f, faceOpen = 0.19f, frontLift = 0.086f, backDrop = 0.018f),
            bobRing(-0.004f, 0.138f, 0.096f, 0.146f, -0.010f, 0.062f, 0.9f, faceOpen = 0.26f, frontLift = 0.072f, backDrop = 0.014f),
            bobRing( 0.034f, 0.132f, 0.118f, 0.140f, -0.008f, 0.054f, 0.5f, faceOpen = 0.36f, frontLift = 0.044f, backDrop = 0.012f),
            bobRing( 0.068f, 0.123f, 0.124f, 0.133f, -0.008f, 0.046f, 0.2f, faceOpen = 0.50f, frontLift = 0.022f, backDrop = 0.008f),
            bobRing( 0.096f, 0.110f, 0.115f, 0.123f, -0.008f, 0.038f, -0.1f, faceOpen = 0.72f, frontLift = 0.006f),
            bobRing( 0.118f, 0.094f, 0.100f, 0.108f, -0.008f, 0.030f, -0.3f, faceOpen = 0.90f),
            bobRing( 0.135f, 0.070f, 0.076f, 0.082f, -0.010f, 0.022f, -0.5f, faceOpen = 0.96f),
            bobRing( 0.146f, 0.042f, 0.046f, 0.050f, -0.010f, 0.014f, -0.7f, faceOpen = 1.0f),
            bobRing( 0.152f, 0.018f, 0.020f, 0.022f, -0.010f, 0.008f, -0.9f, faceOpen = 1.0f)
        )
        b.addLoft(rings, capBottom = true, capTop = true)
        return b.build()
    }

    /**
     * Sunny: ultra-fine continuous sculpted long flowing hair facing +Z.
     * Full-coverage center-part crown + temple-hugging curtain bangs + silky flowing multi-ring back drape.
     */
    fun buildLongFlowingHairMesh(): MeshData {
        val b = Builder()
        val s = 52
        fun capRing(y: Float, rx: Float, rzFront: Float, rzBack: Float, zOff: Float, waveAmp: Float, liftFront: Float = 0f, phase: Float = 0f): List<Vec3> =
            List(s) { i ->
                val a = (i.toFloat() / s) * 2f * PI.toFloat()
                val ca = cos(a); val sa = sin(a)
                val backMask = (0.5f - sa * 0.5f).coerceIn(0f, 1f)
                val faceMask = ((sa - 0.36f) / 0.64f).coerceIn(0f, 1f)
                val strand = (sin(a * 18f + phase) * 0.45f + sin(a * 32f - phase * 0.8f) * 0.35f + sin(a * 48f) * 0.20f)
                val rScale = 1f + (strand * 0.5f + 0.5f) * waveAmp * (0.38f + 0.62f * backMask)
                val rz = (if (sa >= 0f) rzFront else rzBack) * (if (sa > 0.36f) 1f - faceMask * 0.09f else 1f)
                Vec3(ca * rx * rScale, y + faceMask * faceMask * liftFront - backMask * 0.006f, zOff + sa * rz * rScale)
            }
        val capRings = listOf(
            capRing(0.010f, 0.114f, 0.112f, 0.124f, -0.008f, 0.020f, liftFront = 0.070f, phase = 0.1f),
            capRing(0.032f, 0.117f, 0.115f, 0.127f, -0.007f, 0.022f, liftFront = 0.052f, phase = 0.3f),
            capRing(0.056f, 0.118f, 0.117f, 0.128f, -0.006f, 0.023f, liftFront = 0.030f, phase = 0.5f),
            capRing(0.080f, 0.114f, 0.115f, 0.125f, -0.006f, 0.023f, liftFront = 0.012f, phase = 0.7f),
            capRing(0.102f, 0.104f, 0.107f, 0.116f, -0.007f, 0.021f, liftFront = 0.003f, phase = 0.9f),
            capRing(0.120f, 0.088f, 0.092f, 0.100f, -0.008f, 0.018f, phase = 1.1f),
            capRing(0.135f, 0.066f, 0.070f, 0.077f, -0.009f, 0.015f, phase = 1.3f),
            capRing(0.145f, 0.038f, 0.041f, 0.045f, -0.010f, 0.011f, phase = 1.5f),
            capRing(0.149f, 0.016f, 0.018f, 0.020f, -0.010f, 0.006f, phase = 1.7f)
        )
        b.addLoft(capRings, capBottom = false, capTop = true)

        // Silky high-res flowing back hair drape with fine layered longitudinal strands
        val sheetRings = ArrayList<List<Vec3>>()
        val cols = 32
        val rows = 14
        for (r in 0..rows) {
            val t = r.toFloat() / rows
            val y = 0.084f - t * 0.43f
            val halfW = (0.120f + sin(t * PI.toFloat() * 0.82f) * 0.028f) * (1f - t * 0.22f)
            val zCenter = -0.112f - sin(t * PI.toFloat() * 0.74f) * 0.040f - t * 0.026f
            val thick = 0.032f * (1f - t * 0.50f)
            val ring = ArrayList<Vec3>(cols)
            for (i in 0 until cols) {
                val a = (i.toFloat() / cols) * 2f * PI.toFloat()
                val ca = cos(a); val sa = sin(a)
                val fineRipple = (sin(ca * 10f + t * 4.2f) * 0.0045f + sin(ca * 21f - t * 2.5f) * 0.0022f) * (0.35f + t * 0.65f)
                ring.add(Vec3(ca * halfW, y + fineRipple * 0.4f, zCenter + sa * thick - (1f - ca * ca) * 0.022f + fineRipple))
            }
            sheetRings.add(ring)
        }
        b.addLoft(sheetRings, capBottom = true, capTop = true)
        return b.build()
    }

    /**
     * Gary: ultra-fine sculpted swept-back topknot / man-bun facing +Z.
     * Dense full-coverage cranium shell with fine brushed-back strands converging into a detailed coiled bun.
     */
    fun buildManBunHairMesh(): MeshData {
        val b = Builder()
        val s = 52
        fun sweptRing(y: Float, rx: Float, rzFront: Float, rzBack: Float, zOff: Float, liftFront: Float = 0f, phase: Float = 0f): List<Vec3> =
            List(s) { i ->
                val a = (i.toFloat() / s) * 2f * PI.toFloat()
                val ca = cos(a); val sa = sin(a)
                val backMask = (0.5f - sa * 0.5f).coerceIn(0f, 1f)
                val faceMask = ((sa - 0.38f) / 0.62f).coerceIn(0f, 1f)
                val groove = ((sin(a * 24f + phase) * 0.55f + sin(a * 40f - phase) * 0.45f) * 0.5f + 0.5f) * 0.020f
                val rScale = 1f + groove * (0.45f + 0.55f * backMask)
                val rz = if (sa >= 0f) rzFront else rzBack
                Vec3(ca * rx * rScale, y + faceMask * faceMask * liftFront - backMask * 0.008f, zOff + sa * rz * rScale)
            }
        val rings = listOf(
            sweptRing(0.012f, 0.110f, 0.112f, 0.118f, -0.008f, liftFront = 0.070f, phase = 0.0f),
            sweptRing(0.032f, 0.114f, 0.115f, 0.121f, -0.007f, liftFront = 0.052f, phase = 0.25f),
            sweptRing(0.054f, 0.115f, 0.117f, 0.123f, -0.006f, liftFront = 0.032f, phase = 0.50f),
            sweptRing(0.078f, 0.112f, 0.114f, 0.120f, -0.006f, liftFront = 0.012f, phase = 0.75f),
            sweptRing(0.100f, 0.102f, 0.106f, 0.113f, -0.007f, phase = 1.00f),
            sweptRing(0.118f, 0.088f, 0.092f, 0.099f, -0.008f, phase = 1.25f),
            sweptRing(0.133f, 0.068f, 0.072f, 0.078f, -0.009f, phase = 1.50f),
            sweptRing(0.144f, 0.042f, 0.045f, 0.049f, -0.010f, phase = 1.75f),
            sweptRing(0.149f, 0.018f, 0.020f, 0.022f, -0.010f, phase = 2.00f)
        )
        b.addLoft(rings, capBottom = false, capTop = true)
        // Refined high-res coiled topknot bun + elastic wrap ring
        b.addSmoothEllipsoid(Vec3(0f, 0.098f, -0.132f), 0.048f, 0.044f, 0.044f, latSegs = 14, lonSegs = 24)
        b.addSmoothEllipsoid(Vec3(0f, 0.106f, -0.148f), 0.034f, 0.030f, 0.028f, latSegs = 12, lonSegs = 20)
        b.addSmoothEllipsoid(Vec3(0f, 0.096f, -0.116f), 0.032f, 0.028f, 0.014f, latSegs = 8, lonSegs = 18)
        return b.build()
    }

    /**
     * Johnny: ultra-fine modern sculpted French crop / taper-fade quiff facing +Z.
     * Dense full-coverage cranium shell with fine textured forward-swept crown locks.
     */
    fun buildShortCropHairMesh(): MeshData {
        val b = Builder()
        val s = 52
        fun cropRing(y: Float, rx: Float, rzFront: Float, rzBack: Float, zOff: Float, topBump: Float = 0f, liftFront: Float = 0f, phase: Float = 0f): List<Vec3> =
            List(s) { i ->
                val a = (i.toFloat() / s) * 2f * PI.toFloat()
                val ca = cos(a); val sa = sin(a)
                val backMask = (0.5f - sa * 0.5f).coerceIn(0f, 1f)
                val faceMask = ((sa - 0.38f) / 0.62f).coerceIn(0f, 1f)
                val tex = ((sin(a * 22f + phase) * 0.45f + sin(a * 36f - phase * 0.7f) * 0.35f + sin(a * 52f) * 0.20f) * 0.5f + 0.5f) * 0.024f
                val frontQuiff = (sa.coerceAtLeast(0f)) * topBump * (1f - ca * ca * 0.42f)
                val rScale = 1f + tex * (0.42f + 0.58f * backMask)
                val rz = if (sa >= 0f) rzFront else rzBack
                Vec3(
                    ca * rx * rScale,
                    y + frontQuiff + faceMask * faceMask * liftFront - backMask * 0.010f,
                    zOff + sa * rz * rScale + frontQuiff * 0.62f
                )
            }
        val rings = listOf(
            cropRing(0.012f, 0.110f, 0.112f, 0.118f, -0.008f, liftFront = 0.068f, phase = 0.0f),
            cropRing(0.034f, 0.114f, 0.116f, 0.122f, -0.007f, liftFront = 0.050f, phase = 0.3f),
            cropRing(0.058f, 0.116f, 0.118f, 0.123f, -0.006f, topBump = 0.006f, liftFront = 0.028f, phase = 0.6f),
            cropRing(0.082f, 0.112f, 0.116f, 0.120f, -0.006f, topBump = 0.015f, liftFront = 0.010f, phase = 0.9f),
            cropRing(0.104f, 0.104f, 0.110f, 0.114f, -0.006f, topBump = 0.022f, phase = 1.2f),
            cropRing(0.124f, 0.090f, 0.099f, 0.102f, -0.006f, topBump = 0.026f, phase = 1.5f),
            cropRing(0.140f, 0.068f, 0.078f, 0.080f, -0.006f, topBump = 0.026f, phase = 1.8f),
            cropRing(0.152f, 0.042f, 0.049f, 0.050f, -0.005f, topBump = 0.020f, phase = 2.1f),
            cropRing(0.159f, 0.018f, 0.021f, 0.022f, -0.004f, topBump = 0.012f, phase = 2.4f)
        )
        b.addLoft(rings, capBottom = false, capTop = true)
        return b.build()
    }

    /**
     * Smooth sculpted jaw-hugging beard & mustache facing +Z.
     */
    fun buildBeardMesh(): MeshData {
        val b = Builder()
        b.addSmoothEllipsoid(Vec3(0f, -0.080f, 0.058f), 0.058f, 0.034f, 0.046f, 7, 12)
        b.addSmoothEllipsoid(Vec3(-0.068f, -0.040f, 0.032f), 0.020f, 0.044f, 0.038f, 6, 10, tiltZDeg = -14f)
        b.addSmoothEllipsoid(Vec3( 0.068f, -0.040f, 0.032f), 0.020f, 0.044f, 0.038f, 6, 10, tiltZDeg = 14f)
        b.addSmoothEllipsoid(Vec3(0f, -0.038f, 0.098f), 0.038f, 0.010f, 0.014f, 5, 10)
        return b.build()
    }

    /**
     * Smooth molded climbing helmet shell facing +Z.
     */
    fun buildHelmetMesh(): MeshData {
        val b = Builder()
        val s = 20
        val rings = listOf(
            ringSmooth(0.038f, 0.116f, 0.118f, 0.132f, zOff = -0.008f, sides = s),
            ringSmooth(0.072f, 0.123f, 0.124f, 0.130f, zOff = -0.006f, sides = s),
            ringSmooth(0.110f, 0.114f, 0.112f, 0.118f, zOff = -0.006f, sides = s),
            ringSmooth(0.142f, 0.084f, 0.084f, 0.088f, zOff = -0.006f, sides = s),
            ringSmooth(0.160f, 0.038f, 0.038f, 0.042f, zOff = -0.006f, sides = s)
        )
        b.addLoft(rings, capBottom = true, capTop = true)
        b.addSmoothEllipsoid(Vec3(0f, 0.044f, 0.114f), 0.078f, 0.012f, 0.032f, 5, 12, tiltXDeg = 12f)
        b.addSmoothEllipsoid(Vec3(0f, 0.042f, -0.122f), 0.074f, 0.012f, 0.022f, 5, 10)
        return b.build()
    }

    /**
     * Smooth athletic V-tapered torso loft from y=-0.04 (waist overlap into pelvis) to y=1.04 (collar overlap).
     * Clean cylindrical UVs wrap smoothly around the waist/chest for modern clothing textures.
     */
    fun buildTorsoMesh(): MeshData {
        val b = Builder()
        val s = 18
        val rings = listOf(
            ringSmooth(-0.04f, 0.130f, 0.088f, 0.089f, sides = s), // tucked neatly into pelvis
            ringSmooth( 0.08f, 0.130f, 0.090f, 0.090f, sides = s), // waist
            ringSmooth( 0.28f, 0.136f, 0.095f, 0.092f, sides = s), // lower ribcage
            ringSmooth( 0.50f, 0.154f, 0.106f, 0.100f, sides = s), // mid torso / lats
            ringSmooth( 0.72f, 0.174f, 0.116f, 0.108f, sides = s), // broad chest / pectorals
            ringSmooth( 0.88f, 0.172f, 0.108f, 0.104f, sides = s), // shoulder crest
            ringSmooth( 0.98f, 0.122f, 0.084f, 0.084f, sides = s), // trapezius slope
            ringSmooth( 1.04f, 0.088f, 0.070f, 0.070f, sides = s)  // collar / neck base
        )
        b.addLoft(rings, capBottom = true, capTop = true)
        return b.build()
    }

    /**
     * Smooth sculpted limb segment along Y with FULL-RADIUS HEMISPHERICAL OVERLAP DOMES (-0.10..1.10).
     * Because the end domes extend 10% past y=0 and y=1 without pinching prematurely, elbows, knees,
     * shoulders, hips, wrists, and ankles stay 100% SEALED with ZERO gaps at ANY bend angle!
     */
    fun buildSculptedLimb(rStart: Float, rMid: Float, rEnd: Float, midT: Float = 0.42f): MeshData {
        val b = Builder()
        val s = 16
        val rings = listOf(
            ringSmooth(-0.100f, rStart * 0.58f, rStart * 0.58f, rStart * 0.58f, sides = s),
            ringSmooth(-0.068f, rStart * 0.88f, rStart * 0.88f, rStart * 0.88f, sides = s),
            ringSmooth(-0.025f, rStart * 0.99f, rStart * 0.99f, rStart * 0.99f, sides = s),
            ringSmooth( 0.060f, rStart * 1.02f, rStart * 1.03f, rStart * 1.01f, sides = s),
            ringSmooth( midT * 0.72f, rMid * 0.98f, rMid * 1.03f, rMid * 0.98f, sides = s),
            ringSmooth( midT,   rMid,           rMid * 1.06f,   rMid * 1.01f,   sides = s),
            ringSmooth( midT + (1f - midT) * 0.52f, rMid * 0.80f + rEnd * 0.20f, rMid * 0.80f + rEnd * 0.24f, rMid * 0.80f + rEnd * 0.22f, sides = s),
            ringSmooth( 0.935f, rEnd * 1.04f,   rEnd * 1.03f,   rEnd * 1.02f,   sides = s),
            ringSmooth( 1.025f, rEnd * 0.99f,   rEnd * 0.99f,   rEnd * 0.99f,   sides = s),
            ringSmooth( 1.068f, rEnd * 0.88f,   rEnd * 0.88f,   rEnd * 0.88f,   sides = s),
            ringSmooth( 1.100f, rEnd * 0.56f,   rEnd * 0.56f,   rEnd * 0.56f,   sides = s)
        )
        b.addLoft(rings, capBottom = true, capTop = true)
        return b.build()
    }

    /**
     * Dedicated high-resolution anatomical forearm mesh (28 sides × 18 rings) along Y (-0.10..1.10).
     * Features elbow overlap dome, sculpted brachioradialis belly, subtle dorsal ulna flattening,
     * smooth distal musculotendinous taper, flattened oval wrist, and sealed wrist joint dome.
     */
    fun buildSculptedForearmMesh(): MeshData {
        val b = Builder()
        val s = 28
        fun forearmRing(
            y: Float,
            rx: Float,
            rzFront: Float,
            rzBack: Float,
            radialBias: Float = 0f,
            dorsalFlat: Float = 0f
        ): List<Vec3> {
            val out = ArrayList<Vec3>(s)
            for (i in 0 until s) {
                val a = (2.0 * PI * i / s).toFloat()
                val ca = cos(a)
                val sa = sin(a)
                var rX = rx
                var rZ = if (sa >= 0f) rzFront else rzBack
                if (radialBias > 0f && ca > 0f) {
                    rX += radialBias * ca * (0.7f + 0.3f * sa.coerceIn(0f, 1f))
                }
                if (dorsalFlat > 0f && sa < 0f) {
                    rZ *= (1f - dorsalFlat * abs(sa))
                }
                out.add(Vec3(ca * rX, y, sa * rZ))
            }
            return out
        }

        val rings = listOf(
            forearmRing(-0.100f, 0.031f, 0.031f, 0.031f),
            forearmRing(-0.072f, 0.044f, 0.044f, 0.044f),
            forearmRing(-0.034f, 0.052f, 0.051f, 0.052f),
            forearmRing( 0.008f, 0.053f, 0.052f, 0.052f),
            forearmRing( 0.065f, 0.054f, 0.052f, 0.050f, radialBias = 0.003f),
            forearmRing( 0.145f, 0.055f, 0.053f, 0.049f, radialBias = 0.0055f),
            forearmRing( 0.235f, 0.054f, 0.052f, 0.048f, radialBias = 0.0065f, dorsalFlat = 0.04f),
            forearmRing( 0.330f, 0.052f, 0.049f, 0.045f, radialBias = 0.0058f, dorsalFlat = 0.06f),
            forearmRing( 0.435f, 0.048f, 0.045f, 0.042f, radialBias = 0.0040f, dorsalFlat = 0.08f),
            forearmRing( 0.545f, 0.044f, 0.040f, 0.038f, radialBias = 0.0022f, dorsalFlat = 0.10f),
            forearmRing( 0.655f, 0.040f, 0.035f, 0.034f, dorsalFlat = 0.12f),
            forearmRing( 0.760f, 0.037f, 0.031f, 0.030f, dorsalFlat = 0.14f),
            forearmRing( 0.855f, 0.036f, 0.028f, 0.028f, dorsalFlat = 0.14f),
            forearmRing( 0.935f, 0.037f, 0.027f, 0.027f, dorsalFlat = 0.12f),
            forearmRing( 0.995f, 0.036f, 0.026f, 0.026f, dorsalFlat = 0.10f),
            forearmRing( 1.035f, 0.033f, 0.025f, 0.025f),
            forearmRing( 1.072f, 0.028f, 0.022f, 0.022f),
            forearmRing( 1.100f, 0.019f, 0.016f, 0.016f)
        )
        b.addLoft(rings, capBottom = true, capTop = true)
        return b.build()
    }

    /**
     * Smooth closed sphere for elbow / knee / wrist / ankle / shoulder joint sealing.
     */
    fun buildJointCapMesh(): MeshData {
        return MeshBuilders.buildSphere(14, 16)
    }

    /**
     * Sculpted ergonomic climbing harness waist belt (sits cleanly around pelvis with zero boxy edges)
     * with continuous horizontal UV mapping so the woven harness webbing & bar-tack stitches wrap sharply!
     */
    fun buildBeltRingMesh(): MeshData {
        val b = Builder()
        val s = 22
        val rings = listOf(
            ringSmooth(-0.042f, 0.146f, 0.098f, 0.114f, zOff = -0.004f, sides = s),
            ringSmooth(-0.028f, 0.156f, 0.107f, 0.123f, zOff = -0.004f, sides = s),
            ringSmooth( 0.000f, 0.160f, 0.110f, 0.126f, zOff = -0.004f, sides = s),
            ringSmooth( 0.028f, 0.156f, 0.107f, 0.122f, zOff = -0.004f, sides = s),
            ringSmooth( 0.042f, 0.144f, 0.096f, 0.112f, zOff = -0.004f, sides = s)
        )
        b.addRingBand(rings, uScale = 2f, vScale = 1f)
        return b.build()
    }

    /**
     * Smooth padded climbing harness leg-loop band wrapping naturally around the upper thigh.
     */
    fun buildLegLoopMesh(): MeshData {
        val b = Builder()
        val s = 18
        val rings = listOf(
            ringSmooth(-0.028f, 0.094f, 0.094f, 0.094f, sides = s),
            ringSmooth(-0.018f, 0.104f, 0.104f, 0.104f, sides = s),
            ringSmooth( 0.018f, 0.104f, 0.104f, 0.104f, sides = s),
            ringSmooth( 0.028f, 0.094f, 0.094f, 0.094f, sides = s)
        )
        b.addRingBand(rings, uScale = 1.5f, vScale = 1f)
        return b.build()
    }

    /**
     * Anatomically accurate climbing hand in local space:
     * - Palm faces **+Z**, dorsal knuckles face **-Z**, fingers extend toward **+Y** and curl toward palm (**+Z**).
     * - CORRECT medial thumb side: `thumbSide = if (isLeft) -1f else 1f`
     *   - Check with climber facing -Z wall (drawHand applies `rotY = 180°`, flipping X->-X, Z->-Z):
     *     - Left hand (`isLeft=true`, at -X shoulder): thumb lands at **+X (inward/medial)**, pinky at -X (outer)!
     *     - Right hand (`isLeft=false`, at +X shoulder): thumb lands at **-X (inward/medial)**, pinky at +X (outer)!
     *   - Check with palm facing camera (`rotY = 0°`):
     *     - Hold real left hand palm toward you fingers up -> thumb is on LEFT (**-X**)!
     *     - Hold real right hand palm toward you fingers up -> thumb is on RIGHT (**+X**)!
     * - Sculpted rounded wrist cuff, contoured palm, thenar & hypothenar muscle pads, 4 dorsal MCP knuckle domes,
     *   4 anatomically proportioned tapered smooth 10-sided fingers (Middle > Ring >= Index > Pinky) + opposable thumb!
     */
    fun buildHandMesh(isLeft: Boolean): MeshData {
        val b = Builder()
        val thumbSide = if (isLeft) -1f else 1f

        // Fine 28-sided × 9-ring anatomical palm with concave hollow & contoured metacarpal arch
        val sPalm = 28
        fun palmRing(y: Float, rx: Float, rzFront: Float, rzBack: Float, palmHollow: Float = 0f, dorsalTendon: Float = 0f): List<Vec3> =
            List(sPalm) { i ->
                val a = (2.0 * PI * i / sPalm).toFloat()
                val ca = cos(a); val sa = sin(a)
                var rZ = if (sa >= 0f) rzFront else rzBack
                if (palmHollow > 0f && sa > 0.2f) {
                    val mid = (1f - abs(ca)).coerceIn(0f, 1f)
                    rZ -= palmHollow * mid * mid * sa
                }
                if (dorsalTendon > 0f && sa < -0.35f) {
                    rZ += dorsalTendon * (cos(ca * 10f) * 0.5f + 0.5f) * abs(sa)
                }
                Vec3(ca * rx, y, sa * rZ)
            }

        val palmRings = listOf(
            palmRing(-0.048f, 0.025f, 0.020f, 0.020f),
            palmRing(-0.036f, 0.029f, 0.022f, 0.022f),
            palmRing(-0.018f, 0.033f, 0.024f, 0.023f),
            palmRing( 0.002f, 0.037f, 0.024f, 0.022f, palmHollow = 0.0025f),
            palmRing( 0.020f, 0.041f, 0.023f, 0.021f, palmHollow = 0.0038f, dorsalTendon = 0.0012f),
            palmRing( 0.038f, 0.043f, 0.021f, 0.020f, palmHollow = 0.0032f, dorsalTendon = 0.0016f),
            palmRing( 0.052f, 0.043f, 0.019f, 0.019f, palmHollow = 0.0018f, dorsalTendon = 0.0018f),
            palmRing( 0.064f, 0.041f, 0.017f, 0.017f, dorsalTendon = 0.0015f),
            palmRing( 0.071f, 0.038f, 0.014f, 0.014f)
        )
        b.addLoft(palmRings, capBottom = true, capTop = true)

        // Refined palmar muscle pads: thenar eminence (thumb side) & hypothenar pad (pinky side)
        b.addSmoothEllipsoid(
            Vec3(thumbSide * 0.023f, 0.016f, 0.015f),
            0.020f, 0.029f, 0.0145f, 10, 16,
            tiltZDeg = thumbSide * 22f
        )
        b.addSmoothEllipsoid(
            Vec3(-thumbSide * 0.024f, 0.014f, 0.012f),
            0.015f, 0.029f, 0.0115f, 10, 16,
            tiltZDeg = -thumbSide * 10f
        )

        // 4 anatomically proportioned curled fingers (14-sided, 7 smooth points with PIP/DIP joint swells & fingertip pads)
        data class FingerSpec(
            val baseX: Float, val baseY: Float, val len: Float, val rad: Float, val splay: Float, val curlZ: Float
        )
        val fingers = listOf(
            FingerSpec(thumbSide * 0.029f, 0.063f, 0.046f, 0.0094f, thumbSide * 0.005f, 0.044f),
            FingerSpec(thumbSide * 0.010f, 0.067f, 0.052f, 0.0098f, thumbSide * 0.001f, 0.048f),
            FingerSpec(-thumbSide * 0.010f, 0.064f, 0.048f, 0.0092f, -thumbSide * 0.002f, 0.050f),
            FingerSpec(-thumbSide * 0.028f, 0.057f, 0.037f, 0.0080f, -thumbSide * 0.006f, 0.048f)
        )
        for (f in fingers) {
            // Contoured dorsal MCP knuckle dome
            b.addSmoothEllipsoid(Vec3(f.baseX, f.baseY, -0.0095f), f.rad * 1.18f, f.rad * 1.14f, f.rad * 0.94f, 8, 14)
            // Subtle palmar MCP pad cushion
            b.addSmoothEllipsoid(Vec3(f.baseX, f.baseY - 0.004f, 0.012f), f.rad * 1.10f, f.rad * 0.92f, f.rad * 0.68f, 6, 12)
            val pts = listOf(
                Vec3(f.baseX, f.baseY - 0.005f, 0.001f),
                Vec3(f.baseX + f.splay * 0.22f, f.baseY + f.len * 0.26f, 0.005f),
                Vec3(f.baseX + f.splay * 0.45f, f.baseY + f.len * 0.54f, 0.012f), // PIP joint
                Vec3(f.baseX + f.splay * 0.66f, f.baseY + f.len * 0.78f, f.curlZ * 0.42f),
                Vec3(f.baseX + f.splay * 0.85f, f.baseY + f.len * 0.96f, f.curlZ * 0.70f), // DIP joint
                Vec3(f.baseX + f.splay * 0.96f, f.baseY + f.len * 1.08f, f.curlZ * 0.90f),
                Vec3(f.baseX + f.splay, f.baseY + f.len * 1.13f, f.curlZ)
            )
            val rads = listOf(
                f.rad * 1.02f,
                f.rad * 0.92f,
                f.rad * 0.96f, // PIP joint slight swell
                f.rad * 0.82f,
                f.rad * 0.85f, // DIP joint slight swell
                f.rad * 0.73f,
                f.rad * 0.62f
            )
            b.addSmoothTube(
                points = pts,
                radii = rads,
                sides = 14,
                capStart = true,
                capEnd = true,
                domeEndRadius = f.rad * 0.62f
            )
        }

        // Detailed opposable thumb with MCP & IP joint articulation
        val thumbPts = listOf(
            Vec3(thumbSide * 0.023f, 0.005f, 0.010f),
            Vec3(thumbSide * 0.036f, 0.016f, 0.017f),
            Vec3(thumbSide * 0.047f, 0.028f, 0.023f), // thumb MCP
            Vec3(thumbSide * 0.054f, 0.040f, 0.031f),
            Vec3(thumbSide * 0.056f, 0.051f, 0.038f), // thumb IP
            Vec3(thumbSide * 0.052f, 0.061f, 0.043f),
            Vec3(thumbSide * 0.048f, 0.067f, 0.046f)
        )
        val thumbRads = listOf(0.0142f, 0.0128f, 0.0124f, 0.0106f, 0.0104f, 0.0090f, 0.0078f)
        b.addSmoothTube(
            points = thumbPts,
            radii = thumbRads,
            sides = 14,
            capStart = true,
            capEnd = true,
            domeEndRadius = 0.0078f
        )
        return b.build()
    }

    /**
     * Dedicated high-resolution Klipp-Modus gripping hand holding the stiff climbing rope loop.
     * Exact same corrected medial thumb orientation: `thumbSide = if (isLeft) -1f else 1f`.
     */
    fun buildClipHandMesh(isLeft: Boolean): MeshData {
        val b = Builder()
        val thumbSide = if (isLeft) -1f else 1f

        val sPalm = 28
        fun palmRing(y: Float, rx: Float, rzFront: Float, rzBack: Float, palmHollow: Float = 0f, dorsalTendon: Float = 0f): List<Vec3> =
            List(sPalm) { i ->
                val a = (2.0 * PI * i / sPalm).toFloat()
                val ca = cos(a); val sa = sin(a)
                var rZ = if (sa >= 0f) rzFront else rzBack
                if (palmHollow > 0f && sa > 0.2f) {
                    val mid = (1f - abs(ca)).coerceIn(0f, 1f)
                    rZ -= palmHollow * mid * mid * sa
                }
                if (dorsalTendon > 0f && sa < -0.35f) {
                    rZ += dorsalTendon * (cos(ca * 10f) * 0.5f + 0.5f) * abs(sa)
                }
                Vec3(ca * rx, y, sa * rZ)
            }

        val palmRings = listOf(
            palmRing(-0.060f, 0.025f, 0.020f, 0.020f),
            palmRing(-0.044f, 0.029f, 0.022f, 0.022f),
            palmRing(-0.022f, 0.034f, 0.024f, 0.023f),
            palmRing(-0.002f, 0.038f, 0.024f, 0.022f, palmHollow = 0.0025f),
            palmRing( 0.016f, 0.041f, 0.023f, 0.021f, palmHollow = 0.0036f, dorsalTendon = 0.0012f),
            palmRing( 0.034f, 0.042f, 0.021f, 0.020f, palmHollow = 0.0028f, dorsalTendon = 0.0016f),
            palmRing( 0.048f, 0.041f, 0.019f, 0.019f, dorsalTendon = 0.0016f),
            palmRing( 0.059f, 0.037f, 0.016f, 0.016f)
        )
        b.addLoft(palmRings, capBottom = true, capTop = true)

        b.addSmoothEllipsoid(Vec3(thumbSide * 0.023f, 0.006f, 0.016f), 0.020f, 0.027f, 0.0145f, 10, 16, tiltZDeg = thumbSide * 22f)
        b.addSmoothEllipsoid(Vec3(-thumbSide * 0.023f, 0.006f, 0.013f), 0.015f, 0.027f, 0.0115f, 10, 16)

        val fingers = listOf(
            Triple(thumbSide * 0.028f, 0.052f, 0.0096f) to 0.005f,
            Triple(thumbSide * 0.009f, 0.056f, 0.0098f) to 0.000f,
            Triple(-thumbSide * 0.010f, 0.053f, 0.0092f) to -0.006f,
            Triple(-thumbSide * 0.028f, 0.046f, 0.0082f) to -0.010f
        )
        for ((spec, curlDrop) in fingers) {
            val (fx, baseY, r0) = spec
            b.addSmoothEllipsoid(Vec3(fx, baseY, -0.0095f), r0 * 1.16f, r0 * 1.12f, r0 * 0.92f, 8, 14)
            val pts = listOf(
                Vec3(fx, baseY - 0.004f, 0.002f),
                Vec3(fx, baseY + 0.014f, 0.009f),
                Vec3(fx, baseY + 0.024f, 0.019f),
                Vec3(fx * 0.97f, baseY + 0.023f + curlDrop * 0.5f, 0.032f),
                Vec3(fx * 0.94f, baseY + 0.017f + curlDrop, 0.042f),
                Vec3(fx * 0.91f, baseY + 0.005f + curlDrop, 0.045f),
                Vec3(fx * 0.88f, baseY - 0.007f + curlDrop, 0.044f)
            )
            val rads = listOf(r0 * 1.02f, r0 * 0.93f, r0 * 0.96f, r0 * 0.84f, r0 * 0.85f, r0 * 0.72f, r0 * 0.62f)
            b.addSmoothTube(
                points = pts,
                radii = rads,
                sides = 14,
                capStart = true,
                capEnd = true,
                domeEndRadius = r0 * 0.62f
            )
        }

        val thumbPts = listOf(
            Vec3(thumbSide * 0.023f, -0.004f, 0.012f),
            Vec3(thumbSide * 0.036f,  0.008f, 0.022f),
            Vec3(thumbSide * 0.046f,  0.020f, 0.031f),
            Vec3(thumbSide * 0.044f,  0.033f, 0.042f),
            Vec3(thumbSide * 0.035f,  0.045f, 0.048f),
            Vec3(thumbSide * 0.023f,  0.052f, 0.048f),
            Vec3(thumbSide * 0.012f,  0.056f, 0.046f)
        )
        val thumbRads = listOf(0.0142f, 0.0128f, 0.0124f, 0.0108f, 0.0104f, 0.0090f, 0.0078f)
        b.addSmoothTube(
            points = thumbPts,
            radii = thumbRads,
            sides = 14,
            capStart = true,
            capEnd = true,
            domeEndRadius = 0.0078f
        )
        return b.build()
    }

    /**
     * Smooth contoured climbing shoe upper facing +Z (snug ankle collar, sloped instep, sleek rounded toe box).
     * Built with smooth lofts and ellipsoids — zero boxy cubes!
     */
    fun buildBootUpperMesh(): MeshData {
        val b = Builder()
        // Sleek sculpted foot body from heel (-Z) to downturned climbing toe (+Z)
        b.addSmoothEllipsoid(Vec3(0f, 0.018f, 0.044f), 0.047f, 0.032f, 0.098f, latSegs = 8, lonSegs = 16, tiltXDeg = 5f)
        // Tapered climbing toe box curving gently forward
        b.addSmoothEllipsoid(Vec3(0f, 0.010f, 0.116f), 0.038f, 0.022f, 0.044f, latSegs = 7, lonSegs = 14)
        // Snug padded ankle collar rising smoothly to seal around calf ankle cap
        val s = 16
        val collar = listOf(
            ringSmooth(0.016f, 0.044f, 0.056f, 0.054f, zOff = -0.014f, sides = s),
            ringSmooth(0.048f, 0.043f, 0.048f, 0.048f, zOff = -0.012f, sides = s),
            ringSmooth(0.078f, 0.040f, 0.042f, 0.042f, zOff = -0.010f, sides = s)
        )
        b.addLoft(collar, capBottom = true, capTop = true)
        return b.build()
    }

    /**
     * Smooth curved climbing rubber sole & heel rand matching buildBootUpperMesh() facing +Z.
     */
    fun buildBootSoleMesh(): MeshData {
        val b = Builder()
        b.addSmoothEllipsoid(Vec3(0f, -0.010f, 0.046f), 0.050f, 0.014f, 0.106f, latSegs = 6, lonSegs = 16)
        b.addSmoothEllipsoid(Vec3(0f, -0.016f, -0.024f), 0.044f, 0.014f, 0.038f, latSegs = 6, lonSegs = 12)
        b.addSmoothEllipsoid(Vec3(0f, -0.004f, 0.120f), 0.040f, 0.014f, 0.042f, latSegs = 6, lonSegs = 12)
        return b.build()
    }

    /**
     * Smooth sculpted pelvis & dual-rounded glutes facing +Z meeting the torso bottom seamlessly.
     */
    fun buildPelvisGlutesMesh(): MeshData {
        val b = Builder()
        val s = 18
        val rings = listOf(
            ringSmooth(-0.122f, 0.142f, 0.086f, 0.114f, zOff = -0.012f, sides = s),
            ringSmooth(-0.082f, 0.160f, 0.098f, 0.130f, zOff = -0.016f, sides = s),
            ringSmooth(-0.036f, 0.168f, 0.104f, 0.136f, zOff = -0.018f, sides = s),
            ringSmooth( 0.018f, 0.160f, 0.100f, 0.118f, zOff = -0.010f, sides = s),
            ringSmooth( 0.068f, 0.144f, 0.094f, 0.100f, zOff = -0.004f, sides = s),
            ringSmooth( 0.104f, 0.132f, 0.090f, 0.091f, zOff =  0.000f, sides = s)
        )
        b.addLoft(rings, capBottom = true, capTop = true)
        return b.build()
    }

    /**
     * Smooth sculpted upper-chest / trapezius / rounded deltoid shoulder girdle.
     */
    fun buildShoulderGirdleMesh(): MeshData {
        val b = Builder()
        val s = 18
        val rings = listOf(
            ringSmooth(-0.072f, 0.180f, 0.108f, 0.106f, sides = s),
            ringSmooth(-0.032f, 0.214f, 0.112f, 0.108f, sides = s),
            ringSmooth( 0.008f, 0.228f, 0.106f, 0.104f, sides = s),
            ringSmooth( 0.044f, 0.194f, 0.096f, 0.094f, sides = s),
            ringSmooth( 0.076f, 0.142f, 0.084f, 0.084f, sides = s),
            ringSmooth( 0.104f, 0.088f, 0.070f, 0.070f, sides = s)
        )
        b.addLoft(rings, capBottom = true, capTop = true)
        return b.build()
    }

    /**
     * Smooth curved C-shaped tubular gear loop hanging from left (-1) or right (+1) hip of the harness.
     */
    fun buildGearLoopMesh(side: Float): MeshData {
        val b = Builder()
        val pts = listOf(
            Vec3(0f, 0.020f, -0.064f),
            Vec3(side * 0.034f, -0.042f, -0.048f),
            Vec3(side * 0.054f, -0.084f, -0.018f),
            Vec3(side * 0.056f, -0.092f, 0.012f),
            Vec3(side * 0.036f, -0.048f, 0.050f),
            Vec3(0f, 0.020f, 0.064f)
        )
        val rads = listOf(0.012f, 0.013f, 0.013f, 0.013f, 0.013f, 0.012f)
        b.addSmoothTube(pts, rads, sides = 10, capStart = true, capEnd = true)
        return b.build()
    }
}
