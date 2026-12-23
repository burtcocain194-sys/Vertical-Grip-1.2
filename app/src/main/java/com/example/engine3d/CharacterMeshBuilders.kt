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
     * Smooth sculpted human head facing **+Z** (rotate 180° around Y to face -Z wall).
     * 11-ring anatomical cranium, jaw, rounded chin, cheekbones, recessed temples, smooth nose & ears.
     */
    fun buildSculptedHeadMesh(): MeshData {
        val b = Builder()
        val s = 20
        val rings = listOf(
            ringSmooth(-0.112f, 0.022f, 0.032f, 0.012f, zOff = 0.024f, chinPinch = 0.28f, sides = s), // rounded chin bottom
            ringSmooth(-0.098f, 0.044f, 0.062f, 0.028f, zOff = 0.020f, chinPinch = 0.28f, sides = s), // chin tip
            ringSmooth(-0.076f, 0.066f, 0.088f, 0.056f, zOff = 0.012f, chinPinch = 0.16f, sides = s), // jawline
            ringSmooth(-0.046f, 0.084f, 0.100f, 0.080f, zOff = 0.005f, chinPinch = 0.07f, cheekPinch = 0.04f, sides = s), // lower cheek / mouth
            ringSmooth(-0.014f, 0.092f, 0.104f, 0.096f, zOff = 0.001f, cheekPinch = 0.06f, sides = s), // cheekbones
            ringSmooth( 0.018f, 0.095f, 0.106f, 0.104f, zOff = -0.002f, sides = s),                   // eye sockets / temples
            ringSmooth( 0.050f, 0.097f, 0.107f, 0.108f, zOff = -0.004f, sides = s),                   // brow / lower forehead
            ringSmooth( 0.082f, 0.092f, 0.100f, 0.105f, zOff = -0.006f, sides = s),                   // upper forehead
            ringSmooth( 0.108f, 0.076f, 0.082f, 0.090f, zOff = -0.008f, sides = s),                   // upper cranium
            ringSmooth( 0.125f, 0.048f, 0.052f, 0.058f, zOff = -0.010f, sides = s),                   // crown curve
            ringSmooth( 0.132f, 0.018f, 0.020f, 0.022f, zOff = -0.010f, sides = s)                    // smooth apex
        )
        b.addLoft(rings, capBottom = true, capTop = true)

        // Smooth sculpted nose bridge, tip & subtle nostril wings (zero cubes)
        b.addSmoothEllipsoid(Vec3(0f, -0.004f, 0.106f), 0.012f, 0.028f, 0.016f, latSegs = 6, lonSegs = 10, tiltXDeg = -14f)
        b.addSmoothEllipsoid(Vec3(0f, -0.022f, 0.114f), 0.014f, 0.010f, 0.012f, latSegs = 6, lonSegs = 10)
        b.addSmoothEllipsoid(Vec3(-0.011f, -0.025f, 0.106f), 0.007f, 0.006f, 0.008f, latSegs = 5, lonSegs = 8)
        b.addSmoothEllipsoid(Vec3( 0.011f, -0.025f, 0.106f), 0.007f, 0.006f, 0.008f, latSegs = 5, lonSegs = 8)

        // Smooth rounded ears tucked naturally against sides of head
        for (side in listOf(-1f, 1f)) {
            b.addSmoothEllipsoid(
                Vec3(side * 0.095f, -0.002f, -0.008f),
                0.011f, 0.026f, 0.017f,
                latSegs = 6, lonSegs = 10,
                tiltZDeg = side * 12f
            )
        }
        return b.build()
    }

    /**
     * Full-coverage sculpted hair base facing +Z with strict outer clearance over buildSculptedHeadMesh
     * across crown, temples, sides, and nape. Only opens cleanly over the face (brow down to chin),
     * preventing ANY scalp gap from side, rear, or top-down climbing camera angles.
     */
    fun buildHairMesh(): MeshData {
        val b = Builder()
        val s = 32
        fun skullRing(y: Float, rx: Float, rzFront: Float, rzBack: Float, zOff: Float, waveAmp: Float, liftFront: Float = 0f): List<Vec3> =
            List(s) { i ->
                val a = (i.toFloat() / s) * 2f * PI.toFloat()
                val ca = cos(a); val sa = sin(a)
                val backMask = (0.5f - sa * 0.5f).coerceIn(0f, 1f)
                val faceCut = ((sa - 0.34f) / 0.66f).coerceIn(0f, 1f)
                val ridge = ((sin(a * 14f) * 0.55f + sin(a * 28f + 0.7f) * 0.45f) * 0.5f + 0.5f) * waveAmp
                val rScale = 1f + ridge * (0.45f + 0.55f * backMask)
                val rz = if (sa >= 0f) rzFront else rzBack
                Vec3(ca * rx * rScale, y + faceCut * faceCut * liftFront - backMask * 0.010f, zOff + sa * rz * rScale)
            }
        val rings = listOf(
            skullRing(0.010f, 0.112f, 0.114f, 0.120f, -0.008f, 0.025f, liftFront = 0.064f),
            skullRing(0.044f, 0.115f, 0.118f, 0.124f, -0.006f, 0.028f, liftFront = 0.036f),
            skullRing(0.078f, 0.111f, 0.114f, 0.120f, -0.006f, 0.028f, liftFront = 0.010f),
            skullRing(0.106f, 0.095f, 0.099f, 0.106f, -0.008f, 0.024f),
            skullRing(0.128f, 0.068f, 0.072f, 0.078f, -0.010f, 0.020f),
            skullRing(0.144f, 0.032f, 0.034f, 0.038f, -0.010f, 0.012f)
        )
        b.addLoft(rings, capBottom = false, capTop = true)
        return b.build()
    }

    /**
     * Julia: completely new continuous sculpted wavy shoulder-length bob facing +Z.
     * Lush rounded crown, smooth side waves framing cheeks/temples (zero scalp visible!),
     * flowing seamlessly down to the upper shoulders with gentle natural S-wave contour — NO sausages!
     */
    fun buildCurlyBobHairMesh(): MeshData {
        val b = Builder()
        val s = 36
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
            // Smooth front-face parting curve so forehead, eyes & cheeks stay cleanly visible while sides drape down!
            val fMask = ((sa - faceOpen) / (1f - faceOpen).coerceAtLeast(0.1f)).coerceIn(0f, 1f)
            val frontRetreat = if (sa > faceOpen) 1f - fMask * fMask * 0.42f else 1f
            // Multi-harmonic organic wave locks sculpted smoothly into the hair volume (always >= 0 outside head)
            val wave = ((sin(a * 9f + phase) * 0.55f + sin(a * 17f - phase * 0.8f) * 0.30f + sin(a * 25f + phase * 1.4f) * 0.15f) * 0.5f + 0.5f) * waveAmp
            val rScale = 1f + wave * (0.35f + 0.65f * backMask)
            val rz = (if (sa >= 0f) rzFront else rzBack) * frontRetreat
            val rxEff = rx * rScale * (1f + if (fMask > 0f) fMask * 0.08f else 0f)
            val yEff = y + fMask * fMask * frontLift - backMask * backDrop - (sin(a * 9f + phase) * 0.008f * backMask)
            Vec3(ca * rxEff, yEff, zOff + sa * rz * rScale)
        }
        val rings = listOf(
            bobRing(-0.140f, 0.128f, 0.036f, 0.148f, -0.022f, 0.085f, 2.2f, faceOpen = 0.06f, frontLift = 0.080f, backDrop = 0.028f),
            bobRing(-0.102f, 0.136f, 0.056f, 0.152f, -0.018f, 0.095f, 1.8f, faceOpen = 0.10f, frontLift = 0.088f, backDrop = 0.024f),
            bobRing(-0.056f, 0.140f, 0.072f, 0.150f, -0.014f, 0.092f, 1.3f, faceOpen = 0.16f, frontLift = 0.094f, backDrop = 0.020f),
            bobRing(-0.004f, 0.138f, 0.090f, 0.146f, -0.010f, 0.084f, 0.8f, faceOpen = 0.24f, frontLift = 0.078f, backDrop = 0.016f),
            bobRing( 0.044f, 0.130f, 0.118f, 0.140f, -0.008f, 0.068f, 0.4f, faceOpen = 0.36f, frontLift = 0.040f, backDrop = 0.012f),
            bobRing( 0.082f, 0.118f, 0.122f, 0.130f, -0.008f, 0.052f, 0.1f, faceOpen = 0.56f, frontLift = 0.014f, backDrop = 0.008f),
            bobRing( 0.114f, 0.098f, 0.104f, 0.112f, -0.008f, 0.040f, -0.2f, faceOpen = 0.85f),
            bobRing( 0.136f, 0.068f, 0.074f, 0.080f, -0.010f, 0.030f, -0.4f, faceOpen = 0.95f),
            bobRing( 0.150f, 0.032f, 0.034f, 0.038f, -0.010f, 0.014f, -0.6f, faceOpen = 1.0f)
        )
        b.addLoft(rings, capBottom = true, capTop = true)
        return b.build()
    }

    /**
     * Sunny: sleek continuous sculpted long flowing hair facing +Z.
     * Dense center-part crown + temple-hugging curtain bangs + smooth flowing back drape to upper back.
     */
    fun buildLongFlowingHairMesh(): MeshData {
        val b = Builder()
        val s = 32
        fun capRing(y: Float, rx: Float, rzFront: Float, rzBack: Float, zOff: Float, waveAmp: Float, liftFront: Float = 0f, phase: Float = 0f): List<Vec3> =
            List(s) { i ->
                val a = (i.toFloat() / s) * 2f * PI.toFloat()
                val ca = cos(a); val sa = sin(a)
                val backMask = (0.5f - sa * 0.5f).coerceIn(0f, 1f)
                val faceMask = ((sa - 0.34f) / 0.66f).coerceIn(0f, 1f)
                val ridge = ((sin(a * 12f + phase) * 0.6f + sin(a * 24f) * 0.4f) * 0.5f + 0.5f) * waveAmp
                val rScale = 1f + ridge * (0.35f + 0.65f * backMask)
                val rz = (if (sa >= 0f) rzFront else rzBack) * (if (sa > 0.34f) 1f - faceMask * 0.10f else 1f)
                Vec3(ca * rx * rScale, y + faceMask * faceMask * liftFront, zOff + sa * rz * rScale)
            }
        val capRings = listOf(
            capRing(0.014f, 0.114f, 0.110f, 0.124f, -0.008f, 0.022f, liftFront = 0.068f, phase = 0.2f),
            capRing(0.048f, 0.118f, 0.116f, 0.128f, -0.006f, 0.024f, liftFront = 0.038f, phase = 0.4f),
            capRing(0.082f, 0.113f, 0.114f, 0.124f, -0.006f, 0.024f, liftFront = 0.012f, phase = 0.6f),
            capRing(0.110f, 0.096f, 0.100f, 0.110f, -0.008f, 0.022f, phase = 0.8f),
            capRing(0.132f, 0.068f, 0.072f, 0.080f, -0.010f, 0.018f, phase = 1.0f),
            capRing(0.146f, 0.032f, 0.035f, 0.038f, -0.010f, 0.010f, phase = 1.2f)
        )
        b.addLoft(capRings, capBottom = false, capTop = true)

        // Continuous sculpted long back sheet flowing smoothly down past shoulders
        val sheetRings = ArrayList<List<Vec3>>()
        val cols = 16
        val rows = 8
        for (r in 0..rows) {
            val t = r.toFloat() / rows
            val y = 0.076f - t * 0.42f
            val halfW = (0.118f + sin(t * PI.toFloat() * 0.8f) * 0.026f) * (1f - t * 0.20f)
            val zCenter = -0.114f - sin(t * PI.toFloat() * 0.72f) * 0.038f - t * 0.024f
            val thick = 0.032f * (1f - t * 0.48f)
            val ring = ArrayList<Vec3>(cols)
            for (i in 0 until cols) {
                val a = (i.toFloat() / cols) * 2f * PI.toFloat()
                val ca = cos(a); val sa = sin(a)
                val ripple = sin(ca * 5f + t * 3.5f) * 0.008f * (0.4f + t * 0.6f)
                ring.add(Vec3(ca * halfW, y + ripple * 0.5f, zCenter + sa * thick - (1f - ca * ca) * 0.020f + ripple))
            }
            sheetRings.add(ring)
        }
        b.addLoft(sheetRings, capBottom = true, capTop = true)
        return b.build()
    }

    /**
     * Gary: modern sculpted swept-back topknot / man-bun facing +Z.
     * Dense full-coverage cranium shell with brushed-back grooves merging cleanly into a smooth coiled bun.
     */
    fun buildManBunHairMesh(): MeshData {
        val b = Builder()
        val s = 30
        fun sweptRing(y: Float, rx: Float, rzFront: Float, rzBack: Float, zOff: Float, liftFront: Float = 0f): List<Vec3> =
            List(s) { i ->
                val a = (i.toFloat() / s) * 2f * PI.toFloat()
                val ca = cos(a); val sa = sin(a)
                val backMask = (0.5f - sa * 0.5f).coerceIn(0f, 1f)
                val faceMask = ((sa - 0.36f) / 0.64f).coerceIn(0f, 1f)
                val groove = ((sin(a * 16f) * 0.5f + 0.5f) * 0.024f)
                val rScale = 1f + groove * (0.45f + 0.55f * backMask)
                val rz = if (sa >= 0f) rzFront else rzBack
                Vec3(ca * rx * rScale, y + faceMask * faceMask * liftFront - backMask * 0.008f, zOff + sa * rz * rScale)
            }
        val rings = listOf(
            sweptRing(0.014f, 0.110f, 0.112f, 0.118f, -0.008f, liftFront = 0.068f),
            sweptRing(0.048f, 0.114f, 0.116f, 0.122f, -0.006f, liftFront = 0.036f),
            sweptRing(0.082f, 0.110f, 0.112f, 0.118f, -0.006f, liftFront = 0.010f),
            sweptRing(0.110f, 0.094f, 0.098f, 0.105f, -0.008f),
            sweptRing(0.132f, 0.068f, 0.072f, 0.078f, -0.010f),
            sweptRing(0.146f, 0.032f, 0.035f, 0.038f, -0.010f)
        )
        b.addLoft(rings, capBottom = false, capTop = true)
        // Smooth sculpted topknot bun anchored seamlessly at the upper back crown
        b.addSmoothEllipsoid(Vec3(0f, 0.098f, -0.132f), 0.048f, 0.044f, 0.044f, latSegs = 8, lonSegs = 14)
        b.addSmoothEllipsoid(Vec3(0f, 0.106f, -0.148f), 0.034f, 0.030f, 0.028f, latSegs = 7, lonSegs = 12)
        return b.build()
    }

    /**
     * Johnny: modern sculpted French crop / taper-fade quiff facing +Z.
     * Dense full-coverage cranium shell with subtle elevated forward-swept textured crown volume.
     */
    fun buildShortCropHairMesh(): MeshData {
        val b = Builder()
        val s = 30
        fun cropRing(y: Float, rx: Float, rzFront: Float, rzBack: Float, zOff: Float, topBump: Float = 0f, liftFront: Float = 0f): List<Vec3> =
            List(s) { i ->
                val a = (i.toFloat() / s) * 2f * PI.toFloat()
                val ca = cos(a); val sa = sin(a)
                val backMask = (0.5f - sa * 0.5f).coerceIn(0f, 1f)
                val faceMask = ((sa - 0.36f) / 0.64f).coerceIn(0f, 1f)
                val tex = ((sin(a * 14f) * 0.6f + sin(a * 22f + 0.5f) * 0.4f) * 0.5f + 0.5f) * 0.028f
                val frontQuiff = (sa.coerceAtLeast(0f)) * topBump * (1f - ca * ca * 0.45f)
                val rScale = 1f + tex * (0.4f + 0.6f * backMask)
                val rz = if (sa >= 0f) rzFront else rzBack
                Vec3(ca * rx * rScale, y + frontQuiff + faceMask * faceMask * liftFront - backMask * 0.010f, zOff + sa * rz * rScale + frontQuiff * 0.65f)
            }
        val rings = listOf(
            cropRing(0.014f, 0.110f, 0.112f, 0.118f, -0.008f, liftFront = 0.066f),
            cropRing(0.048f, 0.115f, 0.117f, 0.123f, -0.006f, liftFront = 0.036f),
            cropRing(0.084f, 0.112f, 0.116f, 0.120f, -0.006f, topBump = 0.016f, liftFront = 0.008f),
            cropRing(0.114f, 0.098f, 0.106f, 0.108f, -0.006f, topBump = 0.024f),
            cropRing(0.138f, 0.072f, 0.082f, 0.082f, -0.006f, topBump = 0.026f),
            cropRing(0.156f, 0.034f, 0.040f, 0.042f, -0.004f, topBump = 0.018f)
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

        // Smooth flared wrist overlapping seamlessly into rounded forearm cap
        val sPalm = 16
        val palmRings = listOf(
            ringSmooth(-0.044f, 0.028f, 0.022f, 0.022f, sides = sPalm), // rounded wrist base
            ringSmooth(-0.016f, 0.032f, 0.024f, 0.023f, sides = sPalm), // wrist / carpal
            ringSmooth( 0.016f, 0.039f, 0.023f, 0.022f, sides = sPalm), // mid metacarpal
            ringSmooth( 0.048f, 0.043f, 0.020f, 0.021f, sides = sPalm), // upper palm
            ringSmooth( 0.068f, 0.040f, 0.016f, 0.017f, sides = sPalm)  // MCP knuckle ridge
        )
        b.addLoft(palmRings, capBottom = true, capTop = true)

        // Anatomical palmar muscle pads: thenar eminence (thumb side) & hypothenar pad (pinky side)
        b.addSmoothEllipsoid(
            Vec3(thumbSide * 0.023f, 0.016f, 0.015f),
            0.020f, 0.028f, 0.014f, 6, 10,
            tiltZDeg = thumbSide * 22f
        )
        b.addSmoothEllipsoid(
            Vec3(-thumbSide * 0.024f, 0.014f, 0.012f),
            0.015f, 0.028f, 0.011f, 6, 10,
            tiltZDeg = -thumbSide * 10f
        )

        // 4 distinct individual curled fingers ordered anatomically from thumb side (radial) -> pinky side (ulnar):
        // Index, Middle (longest, highest MCP), Ring, Pinky (shortest, lowest MCP)
        data class FingerSpec(
            val baseX: Float, val baseY: Float, val len: Float, val rad: Float, val splay: Float, val curlZ: Float
        )
        val fingers = listOf(
            FingerSpec(thumbSide * 0.029f, 0.063f, 0.046f, 0.0094f, thumbSide * 0.005f, 0.044f),  // Index
            FingerSpec(thumbSide * 0.010f, 0.067f, 0.052f, 0.0098f, thumbSide * 0.001f, 0.048f),  // Middle (longest)
            FingerSpec(-thumbSide * 0.010f, 0.064f, 0.048f, 0.0092f, -thumbSide * 0.002f, 0.050f),// Ring
            FingerSpec(-thumbSide * 0.028f, 0.057f, 0.037f, 0.0080f, -thumbSide * 0.006f, 0.048f) // Pinky (shortest)
        )
        for (f in fingers) {
            // Subtle rounded dorsal MCP knuckle dome
            b.addSmoothEllipsoid(Vec3(f.baseX, f.baseY, -0.009f), f.rad * 1.16f, f.rad * 1.12f, f.rad * 0.92f, 5, 8)
            val p0 = Vec3(f.baseX, f.baseY - 0.004f, 0.001f)
            val p1 = Vec3(f.baseX + f.splay * 0.45f, f.baseY + f.len * 0.56f, 0.012f)
            val p2 = Vec3(f.baseX + f.splay * 0.85f, f.baseY + f.len * 0.98f, f.curlZ * 0.68f)
            val p3 = Vec3(f.baseX + f.splay, f.baseY + f.len * 1.12f, f.curlZ)
            b.addSmoothTube(
                points = listOf(p0, p1, p2, p3),
                radii = listOf(f.rad, f.rad * 0.89f, f.rad * 0.78f, f.rad * 0.64f),
                sides = 10,
                capStart = true,
                capEnd = true,
                domeEndRadius = f.rad * 0.64f
            )
        }

        // Anatomically angled opposable thumb emerging from radial thenar eminence toward palm/index
        val t0 = Vec3(thumbSide * 0.024f, 0.006f, 0.010f)
        val t1 = Vec3(thumbSide * 0.046f, 0.026f, 0.022f)
        val t2 = Vec3(thumbSide * 0.056f, 0.048f, 0.036f)
        val t3 = Vec3(thumbSide * 0.048f, 0.066f, 0.045f)
        b.addSmoothTube(
            points = listOf(t0, t1, t2, t3),
            radii = listOf(0.0138f, 0.0118f, 0.0098f, 0.0080f),
            sides = 10,
            capStart = true,
            capEnd = true,
            domeEndRadius = 0.0080f
        )
        return b.build()
    }

    /**
     * Dedicated Klipp-Modus gripping hand holding the stiff climbing rope loop!
     * Exact same corrected medial thumb orientation: `thumbSide = if (isLeft) -1f else 1f`.
     * All 4 fingers wrap smoothly forward (+Z local -> -Z wall) around the rope while the thumb
     * opposes index/middle cleanly across the front of the rope shaft.
     */
    fun buildClipHandMesh(isLeft: Boolean): MeshData {
        val b = Builder()
        val thumbSide = if (isLeft) -1f else 1f

        val sPalm = 16
        val palmRings = listOf(
            ringSmooth(-0.058f, 0.028f, 0.022f, 0.022f, sides = sPalm),
            ringSmooth(-0.022f, 0.033f, 0.024f, 0.023f, sides = sPalm),
            ringSmooth( 0.016f, 0.040f, 0.023f, 0.022f, sides = sPalm),
            ringSmooth( 0.046f, 0.042f, 0.020f, 0.020f, sides = sPalm),
            ringSmooth( 0.058f, 0.038f, 0.017f, 0.017f, sides = sPalm)
        )
        b.addLoft(palmRings, capBottom = true, capTop = true)

        // Thenar & hypothenar pads
        b.addSmoothEllipsoid(Vec3(thumbSide * 0.023f, 0.006f, 0.016f), 0.020f, 0.026f, 0.014f, 6, 10, tiltZDeg = thumbSide * 22f)
        b.addSmoothEllipsoid(Vec3(-thumbSide * 0.023f, 0.006f, 0.013f), 0.015f, 0.026f, 0.011f, 6, 10)

        val fingers = listOf(
            Triple(thumbSide * 0.028f, 0.052f, 0.0096f) to 0.005f,  // index (guiding top of rope)
            Triple(thumbSide * 0.009f, 0.056f, 0.0098f) to 0.000f,  // middle
            Triple(-thumbSide * 0.010f, 0.053f, 0.0092f) to -0.006f,// ring
            Triple(-thumbSide * 0.028f, 0.046f, 0.0082f) to -0.010f // pinky
        )
        for ((spec, curlDrop) in fingers) {
            val (fx, baseY, r0) = spec
            b.addSmoothEllipsoid(Vec3(fx, baseY, -0.009f), r0 * 1.15f, r0 * 1.10f, r0 * 0.90f, 5, 8)
            val p0 = Vec3(fx, baseY - 0.004f, 0.002f)
            val p1 = Vec3(fx, baseY + 0.024f, 0.018f)
            val p2 = Vec3(fx * 0.94f, baseY + 0.018f + curlDrop, 0.042f)
            val p3 = Vec3(fx * 0.88f, baseY - 0.006f + curlDrop, 0.044f)
            b.addSmoothTube(
                points = listOf(p0, p1, p2, p3),
                radii = listOf(r0, r0 * 0.90f, r0 * 0.78f, r0 * 0.64f),
                sides = 10,
                capStart = true,
                capEnd = true,
                domeEndRadius = r0 * 0.64f
            )
        }

        // Opposable thumb wrapping across the front of the rope shaft to pinch it securely
        val th0 = Vec3(thumbSide * 0.024f, -0.004f, 0.012f)
        val th1 = Vec3(thumbSide * 0.046f, 0.018f, 0.030f)
        val th2 = Vec3(thumbSide * 0.036f, 0.044f, 0.048f)
        val th3 = Vec3(thumbSide * 0.012f, 0.056f, 0.046f)
        b.addSmoothTube(
            points = listOf(th0, th1, th2, th3),
            radii = listOf(0.0138f, 0.0118f, 0.0098f, 0.0080f),
            sides = 10,
            capStart = true,
            capEnd = true,
            domeEndRadius = 0.0080f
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
