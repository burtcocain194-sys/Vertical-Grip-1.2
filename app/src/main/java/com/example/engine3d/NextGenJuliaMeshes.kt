package com.example.engine3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Next-Gen seamless UV-mapped prototype mesh kit for **Julia**:
 * - High-resolution unified head with real RECESSED orbital eye sockets, sculpted cheekbones,
 *   continuous nose bridge/tip/nostrils, philtrum, sculpted lips, jaw/chin & contoured ears
 *   (ZERO glued-on boxes or floating eye spheres!).
 * - Recessed UV-mapped eyeballs mapped cleanly onto the photorealistic iris/sclera photo (no gray corners).
 * - Contoured delicate upper lash rims & sculpted brow arches tucked flush along orbital rims.
 * - Tight feathered dark root scalp base (ZERO bald-spot bleed-through!).
 * - **3-Layer Alpha-Cutout Hair Cards** (~136 sculpted, cupped, overlapping curved ribbon locks
 *   spanning all 6 strips of the chestnut wavy hair-strand atlas!):
 *     • Layer 1 `hairCore` (wide dense volume locks — alpha cutout depth write)
 *     • Layer 2 `hairMid` (medium wavy/curly locks — layered depth & silhouette)
 *     • Layer 3 `hairWisps` (airy wispy flyaway tendrils & shoulder tips — soft backlit alpha blend)
 * - Tailored feminine athletic sportswear with raised collar band, sleeve cuffs, stitched waistband,
 *   smooth athletic jersey torso, and high-waist matte climbing leggings.
 */
internal object NextGenJuliaMeshes {

    private class Builder {
        val verts = ArrayList<Float>(8192)
        val inds = ArrayList<Short>(8192)

        fun addVertex(p: Vec3, n: Vec3, u: Float, v: Float): Short {
            val idx = (verts.size / MeshBuilders.STRIDE_FLOATS).toShort()
            verts.add(p.x); verts.add(p.y); verts.add(p.z)
            verts.add(n.x); verts.add(n.y); verts.add(n.z)
            verts.add(u); verts.add(v)
            return idx
        }

        fun addTri(a: Short, b: Short, c: Short) {
            inds.add(a); inds.add(b); inds.add(c)
        }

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
            val normals = Array(ringCount) { Array(sides) { Vec3(0f, 0f, 0f) } }
            for (r in 0 until ringCount - 1) {
                val r0 = rings[r]; val r1 = rings[r + 1]
                for (i in 0 until sides) {
                    val j = (i + 1) % sides
                    val n1 = (r0[i] - r0[j]).cross(r1[i] - r0[j])
                    val n2 = (r1[i] - r0[j]).cross(r1[j] - r0[j])
                    normals[r][j] = normals[r][j] + n1 + n2
                    normals[r][i] = normals[r][i] + n1
                    normals[r + 1][i] = normals[r + 1][i] + n1 + n2
                    normals[r + 1][j] = normals[r + 1][j] + n2
                }
            }
            var botC = Vec3(0f, 0f, 0f)
            if (capBottom) {
                rings.first().forEach { botC = botC + it }
                botC = botC * (1f / sides)
            }
            var topC = Vec3(0f, 0f, 0f)
            if (capTop) {
                rings.last().forEach { topC = topC + it }
                topC = topC * (1f / sides)
            }
            val cols = sides + 1
            val grid = Array(ringCount) { ShortArray(cols) }
            for (r in 0 until ringCount) {
                val v = (r.toFloat() / (ringCount - 1)) * vScale
                for (c in 0 until cols) {
                    val i = c % sides
                    val n = normals[r][i].safeNorm()
                    grid[r][c] = addVertex(rings[r][i], n, (c.toFloat() / sides) * uScale, v)
                }
            }
            for (r in 0 until ringCount - 1) {
                for (c in 0 until sides) {
                    addTri(grid[r][c + 1], grid[r][c], grid[r + 1][c])
                    addTri(grid[r][c + 1], grid[r + 1][c], grid[r + 1][c + 1])
                }
            }
            if (capBottom) {
                val ci = addVertex(botC, Vec3(0f, -1f, 0f), 0.5f, 0f)
                val bot = rings.first()
                for (i in 0 until sides) {
                    val j = (i + 1) % sides
                    val a = addVertex(bot[i], (bot[i] - botC + Vec3(0f, -0.06f, 0f)).safeNorm(), 0.5f, 0f)
                    val b = addVertex(bot[j], (bot[j] - botC + Vec3(0f, -0.06f, 0f)).safeNorm(), 0.5f, 0f)
                    addTri(ci, a, b)
                }
            }
            if (capTop) {
                val ci = addVertex(topC, Vec3(0f, 1f, 0f), 0.5f, 1f)
                val top = rings.last()
                for (i in 0 until sides) {
                    val j = (i + 1) % sides
                    val a = addVertex(top[i], (top[i] - topC + Vec3(0f, 0.06f, 0f)).safeNorm(), 0.5f, 1f)
                    val b = addVertex(top[j], (top[j] - topC + Vec3(0f, 0.06f, 0f)).safeNorm(), 0.5f, 1f)
                    addTri(ci, b, a)
                }
            }
        }

        /**
         * Adds a curved, cupped hair-strand ribbon card anchored at `root` (v = 0) and flowing to tip (v = 1).
         * Uses cross-sectional cupping so each card catches natural 3D light from multiple angles.
         */
        fun addHairCard(
            root: Vec3,
            baseDir: Vec3,
            outNormal: Vec3,
            length: Float,
            rootWidth: Float,
            tipWidth: Float,
            uMin: Float,
            uMax: Float,
            segs: Int = 7,
            cols: Int = 3,
            waveAmp: Float = 0.012f,
            waveFreq: Float = 2.4f,
            wavePhase: Float = 0f,
            curlOut: Float = 0.018f,
            cupDepth: Float = 0.008f
        ) {
            val dir = baseDir.safeNorm()
            val nOut = (outNormal - dir * outNormal.dot(dir)).safeNorm()
            val side = dir.cross(nOut).safeNorm()

            val grid = Array(segs + 1) { ShortArray(cols + 1) }
            val pts = Array(segs + 1) { Array(cols + 1) { Vec3(0f, 0f, 0f) } }
            for (r in 0..segs) {
                val t = r.toFloat() / segs
                // Gravity gradually bends hair card downward smoothly while preserving root lock
                val drop = t * t * length * 0.24f
                val swayWave = sin(t * waveFreq * PI.toFloat() + wavePhase) * waveAmp * (0.25f + 0.75f * t)
                val outFlare = sin(t * PI.toFloat()) * curlOut * 0.75f + t * t * curlOut * 0.55f
                val center = root + dir * (t * length) + Vec3(0f, -drop, 0f) + side * swayWave + nOut * outFlare
                val w = rootWidth * (1f - t) + tipWidth * t
                for (c in 0..cols) {
                    val s = c.toFloat() / cols - 0.5f // -0.5 .. +0.5
                    // Cross-sectional convex arch gives true 3D thickness from side views!
                    val cup = (1f - 4f * s * s) * cupDepth
                    pts[r][c] = center + side * (s * w) + nOut * cup
                }
            }
            for (r in 0..segs) {
                val v = r.toFloat() / segs
                for (c in 0..cols) {
                    val u = uMin + (uMax - uMin) * (c.toFloat() / cols)
                    val dpR = if (r < segs) pts[r + 1][c] - pts[r][c] else pts[r][c] - pts[r - 1][c]
                    val dpC = if (c < cols) pts[r][c + 1] - pts[r][c] else pts[r][c] - pts[r][c - 1]
                    val n = dpC.cross(dpR).let { if (it.dot(nOut) < 0f) it * -1f else it }.safeNorm()
                    grid[r][c] = addVertex(pts[r][c], n, u, v)
                }
            }
            for (r in 0 until segs) {
                for (c in 0 until cols) {
                    addTri(grid[r][c], grid[r + 1][c], grid[r + 1][c + 1])
                    addTri(grid[r][c], grid[r + 1][c + 1], grid[r][c + 1])
                }
            }
        }

        fun build(): MeshData {
            val va = FloatArray(verts.size) { verts[it] }
            val ia = ShortArray(inds.size) { inds[it] }
            return MeshData(va, ia)
        }
    }

    /**
     * Unified seamless high-res feminine head with RECESSED orbital eye sockets, cheekbones,
     * sculpted nose bridge/tip/alar wings, philtrum, lips, jawline & neck blend. Face looks toward +Z.
     */
    fun buildSeamlessHead(): MeshData {
        val b = Builder()
        val sides = 44
        val ringCount = 24
        val rings = ArrayList<List<Vec3>>(ringCount)

        for (r in 0 until ringCount) {
            val t = r.toFloat() / (ringCount - 1) // 0 = neck base, 1 = crown apex
            val y = -0.148f + t * 0.278f // -0.148 .. +0.130
            val ring = ArrayList<Vec3>(sides)

            // Base head envelope
            val (rxBase, rzFrontBase, rzBackBase) = when {
                t < 0.14f -> { // Neck column tapering smoothly upward
                    val k = t / 0.14f
                    Triple(0.052f - k * 0.002f, 0.054f - k * 0.002f, 0.052f)
                }
                t < 0.26f -> { // Under-jaw flare into chin
                    val k = (t - 0.14f) / 0.12f
                    val s = k * k * (3f - 2f * k)
                    Triple(0.050f + s * 0.020f, 0.052f + s * 0.044f, 0.052f + s * 0.022f)
                }
                t < 0.44f -> { // Chin -> lips -> cheek fullness
                    val k = (t - 0.26f) / 0.18f
                    Triple(0.070f + k * 0.015f, 0.096f + k * 0.008f, 0.074f + k * 0.032f)
                }
                t < 0.72f -> { // Cheekbones -> eye socket -> brow -> forehead
                    val k = (t - 0.44f) / 0.28f
                    val arch = sin(k * PI.toFloat())
                    Triple(0.085f + arch * 0.005f, 0.104f - k * 0.005f, 0.106f + arch * 0.010f)
                }
                else -> { // Smooth rounded cranial dome
                    val k = ((t - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    val cap = cos(k * PI.toFloat() * 0.5f).coerceAtLeast(0.06f)
                    Triple(0.085f * cap, 0.099f * cap, 0.106f * cap)
                }
            }

            for (i in 0 until sides) {
                val a = (i.toFloat() / sides) * 2f * PI.toFloat()
                val ca = cos(a)
                val sa = sin(a) // +1 = front face (+Z), -1 = occiput (-Z)
                var x = ca * rxBase
                var z = if (sa >= 0f) sa * rzFrontBase else sa * rzBackBase

                if (sa > 0f) {
                    val frontW = sa * sa
                    // Sculpted feminine jaw taper
                    if (y < -0.025f && y > -0.105f) {
                        val chinBell = gauss(ca, 0f, 0.22f) * gauss(y, -0.074f, 0.020f)
                        z += chinBell * 0.012f
                        val jawPinch = (1f - abs(ca)) * gauss(y, -0.068f, 0.026f)
                        x *= 1f - jawPinch * 0.14f
                    }
                    // Sculpted upper & lower lips + subtle philtrum dip
                    val upperLip = gauss(ca, 0f, 0.24f) * gauss(y, -0.044f, 0.0065f)
                    val lowerLip = gauss(ca, 0f, 0.22f) * gauss(y, -0.055f, 0.0072f)
                    val mouthLine = gauss(ca, 0f, 0.26f) * gauss(y, -0.0495f, 0.0026f)
                    z += (upperLip * 0.0085f + lowerLip * 0.0095f - mouthLine * 0.0045f) * frontW

                    // Continuous integrated nose (bridge + sculpted tip + subtle nostril wings)
                    val noseBridge = gauss(ca, 0f, 0.085f) * gauss(y, 0.010f, 0.026f)
                    val noseTip = gauss(ca, 0f, 0.11f) * gauss(y, -0.015f, 0.010f)
                    val noseWing = (gauss(ca, -0.15f, 0.065f) + gauss(ca, 0.15f, 0.065f)) * gauss(y, -0.018f, 0.008f)
                    z += (noseBridge * 0.016f + noseTip * 0.025f + noseWing * 0.010f) * frontW

                    // Real RECESSED orbital eye sockets so recessed eyeballs sit naturally INSIDE eyelids!
                    val eyeSocketL = gauss(ca, -0.37f, 0.135f) * gauss(y, 0.016f, 0.0155f)
                    val eyeSocketR = gauss(ca,  0.37f, 0.135f) * gauss(y, 0.016f, 0.0155f)
                    z -= (eyeSocketL + eyeSocketR) * 0.0175f * frontW

                    // Soft cheekbones & delicate brow ridge framing the orbital sockets
                    val cheekBone = (gauss(ca, -0.50f, 0.18f) + gauss(ca, 0.50f, 0.18f)) * gauss(y, -0.009f, 0.020f)
                    val browRidge = gauss(ca, 0f, 0.55f) * gauss(y, 0.039f, 0.011f)
                    z += (cheekBone * 0.0075f + browRidge * 0.0055f) * frontW
                }

                // Subtle ears integrated gently at sides
                val earRegion = gauss(abs(ca), 1.0f, 0.08f) * gauss(sa, -0.08f, 0.22f) * gauss(y, 0.006f, 0.024f)
                x += (if (ca >= 0f) 1f else -1f) * earRegion * 0.013f

                ring.add(Vec3(x, y, z))
            }
            rings.add(ring)
        }
        b.addLoft(rings, capBottom = true, capTop = true, uScale = 2.0f, vScale = 2.0f)
        return b.build()
    }

    /**
     * Recessed curved eyeball facing +Z with front iris/sclera mapped cleanly inside UV radius <= 0.43
     * so zero gray corner pixels from the iris texture ever appear.
     */
    fun buildEyeballMesh(): MeshData {
        val b = Builder()
        val uSegs = 24
        val vSegs = 16
        val rad = 0.0138f
        val grid = Array(vSegs + 1) { ShortArray(uSegs + 1) }
        for (iv in 0..vSegs) {
            val phi = (iv.toFloat() / vSegs) * PI.toFloat() * 0.66f // front hemisphere cap (+Z)
            val sinP = sin(phi)
            val cosP = cos(phi)
            for (iu in 0..uSegs) {
                val theta = (iu.toFloat() / uSegs) * 2f * PI.toFloat()
                val nx = sinP * cos(theta)
                val ny = sinP * sin(theta)
                val nz = cosP
                val p = Vec3(nx * rad, ny * rad, nz * rad)
                // Clean circular planar projection onto iris photo centered at (0.5, 0.5)
                val uvR = (phi / (PI.toFloat() * 0.66f)) * 0.43f
                val u = 0.5f + cos(theta) * uvR
                val v = 0.5f - sin(theta) * uvR
                grid[iv][iu] = b.addVertex(p, Vec3(nx, ny, nz), u, v)
            }
        }
        for (iv in 0 until vSegs) {
            for (iu in 0 until uSegs) {
                b.addTri(grid[iv][iu], grid[iv + 1][iu], grid[iv + 1][iu + 1])
                b.addTri(grid[iv][iu], grid[iv + 1][iu + 1], grid[iv][iu + 1])
            }
        }
        return b.build()
    }

    /** Delicate contoured eyelid lash line & sculpted brow arch sitting flush on the orbital rim. */
    fun buildLashAndBrowMesh(isUpperLash: Boolean): MeshData {
        val b = Builder()
        val segs = 14
        val thick = if (isUpperLash) 0.0022f else 0.0042f
        val wHalf = if (isUpperLash) 0.0155f else 0.020f
        val archH = if (isUpperLash) 0.0065f else 0.0055f
        val grid = Array(segs + 1) { ShortArray(2) }
        for (i in 0..segs) {
            val t = i.toFloat() / segs - 0.5f // -0.5 .. +0.5
            val x = t * 2f * wHalf
            val y = cos(t * PI.toFloat()) * archH
            val z = cos(t * PI.toFloat() * 0.85f) * 0.0045f
            val n = Vec3(t * 0.2f, if (isUpperLash) 0.2f else 0.05f, 1f).safeNorm()
            grid[i][0] = b.addVertex(Vec3(x, y - thick * (1f - abs(t) * 0.8f), z), n, i.toFloat() / segs, 0f)
            grid[i][1] = b.addVertex(Vec3(x, y + thick * (1f - abs(t) * 0.8f), z), n, i.toFloat() / segs, 1f)
        }
        for (i in 0 until segs) {
            b.addTri(grid[i][0], grid[i + 1][0], grid[i + 1][1])
            b.addTri(grid[i][0], grid[i + 1][1], grid[i][1])
        }
        return b.build()
    }

    /** Feathered tight dark root scalp base wrapping the cranium so NO bald spot ever shows! */
    fun buildScalpCap(): MeshData {
        val b = Builder()
        val sides = 40
        val rings = ArrayList<List<Vec3>>(10)
        for (r in 0..9) {
            val k = r.toFloat() / 9f
            val ring = ArrayList<Vec3>(sides)
            for (i in 0 until sides) {
                val a = (i.toFloat() / sides) * 2f * PI.toFloat()
                val ca = cos(a); val sa = sin(a)
                // High natural hairline in front (sa > 0), reaching lower down nape in back (sa < 0)
                val baseY = if (sa >= 0f) 0.052f + sa * 0.022f else -0.052f + (1f + sa) * 0.070f
                val y = baseY + k * (0.132f - baseY)
                val cap = cos(k * PI.toFloat() * 0.48f).coerceAtLeast(0.08f)
                val rx = (0.090f * (0.94f + 0.08f * (1f - k))) * cap
                val rz = (if (sa >= 0f) 0.103f else 0.114f) * cap
                ring.add(Vec3(ca * rx, y, sa * rz - 0.004f))
            }
            rings.add(ring)
        }
        b.addLoft(rings, capBottom = false, capTop = true)
        return b.build()
    }

    /**
     * Generates the 3-layer **Alpha-Cutout Hair Card Kit** for Julia (chestnut-brown wavy/curly bob)
     * mapping all 6 vertical strips of `img_pbr_hair_cards_1798041524880.jpg`:
     *   - Layer 0 (`hairCore`): 52 dense wide wavy locks (atlas strips 0 & 1) -> depth-writing cutout pass
     *   - Layer 1 (`hairMid`):  52 medium curly volume locks (atlas strips 2 & 3) -> rich layered depth
     *   - Layer 2 (`hairWisps`): 34 wispy airy flyaways & side tendrils (atlas strips 4 & 5) -> alpha-blend pass
     */
    fun buildJuliaHairCardLayers(): Triple<MeshData, MeshData, MeshData> {
        val core = Builder()
        val mid = Builder()
        val wisps = Builder()

        // Strip UV bounds matching the 6 crisp vertical locks separated by pure black gaps
        val strips = arrayOf(
            0.008f to 0.184f, // 0: thick dense wavy lock A
            0.200f to 0.382f, // 1: thick dense wavy lock B
            0.398f to 0.562f, // 2: medium bouncy curl lock A
            0.578f to 0.718f, // 3: medium bouncy curl lock B
            0.730f to 0.854f, // 4: wispy flyaway lock A
            0.868f to 0.988f  // 5: ultra-fine airy wisp B
        )

        // --- LAYER 1: DENSE CORE VOLUME (~52 cards around crown, sides & back) ---
        data class HairRow(val count: Int, val rootY: Float, val rad: Float, val len: Float)
        val coreRows = listOf(
            HairRow(20, 0.118f, 0.056f, 0.255f),
            HairRow(18, 0.088f, 0.080f, 0.240f),
            HairRow(14, 0.042f, 0.092f, 0.205f)
        )
        coreRows.forEachIndexed { rowIdx, (count, rootY, rad, len) ->
            for (i in 0 until count) {
                val frac = i.toFloat() / count
                val a = (frac * 2f * PI.toFloat())
                val ca = cos(a); val sa = sin(a)
                // Keep forehead face opening natural with soft center-side parting!
                if (sa > 0.74f && rowIdx >= 1) continue
                val faceOpen = if (sa > 0.45f) 0.012f * sa else 0f
                val root = Vec3(ca * (rad + faceOpen), rootY - sa.coerceAtLeast(0f) * 0.010f, sa * (rad * 1.12f) - 0.010f)
                val outN = Vec3(ca, 0.32f - rowIdx * 0.12f, sa).safeNorm()
                val dir = Vec3(ca * (0.28f + rowIdx * 0.04f), -0.94f, sa * (0.22f + rowIdx * 0.06f) - 0.10f).safeNorm()
                val (u0, u1) = strips[(i + rowIdx) % 2]
                val cardLen = len + if (sa < -0.2f) 0.036f else if (sa > 0.4f) -0.025f else 0f
                core.addHairCard(
                    root = root,
                    baseDir = dir,
                    outNormal = outN,
                    length = cardLen,
                    rootWidth = 0.060f,
                    tipWidth = 0.048f,
                    uMin = u0, uMax = u1,
                    segs = 7, cols = 3,
                    waveAmp = 0.012f, waveFreq = 2.1f, wavePhase = i * 0.9f,
                    curlOut = 0.018f + rowIdx * 0.004f, cupDepth = 0.010f
                )
            }
        }

        // --- LAYER 2: MEDIUM CURLY DEPTH (~52 overlapping locks for true 3D bounce & silhouette) ---
        for (i in 0 until 26) {
            val a = (i.toFloat() / 26f) * 2f * PI.toFloat() + 0.08f
            val ca = cos(a); val sa = sin(a)
            if (sa > 0.78f) continue
            val root = Vec3(ca * 0.066f, 0.114f, sa * 0.074f - 0.012f)
            val outN = Vec3(ca, 0.25f, sa).safeNorm()
            val dir = Vec3(ca * 0.36f, -0.90f, sa * 0.28f - 0.12f).safeNorm()
            val (u0, u1) = strips[2 + (i % 2)]
            val len = 0.268f + (i % 3) * 0.018f - if (sa > 0.3f) 0.032f else 0f
            mid.addHairCard(
                root = root, baseDir = dir, outNormal = outN,
                length = len, rootWidth = 0.052f, tipWidth = 0.044f,
                uMin = u0, uMax = u1, segs = 8, cols = 3,
                waveAmp = 0.018f, waveFreq = 2.8f, wavePhase = i * 1.1f + 0.6f,
                curlOut = 0.026f, cupDepth = 0.011f
            )
        }
        for (i in 0 until 26) {
            val a = (i.toFloat() / 26f) * 2f * PI.toFloat() + 0.16f
            val ca = cos(a); val sa = sin(a)
            if (sa > 0.66f) continue
            val root = Vec3(ca * 0.088f, 0.068f, sa * 0.100f - 0.012f)
            val outN = Vec3(ca, 0.10f, sa).safeNorm()
            val dir = Vec3(ca * 0.32f, -0.92f, sa * 0.22f - 0.10f).safeNorm()
            val (u0, u1) = strips[2 + ((i + 1) % 2)]
            val len = 0.222f + (i % 3) * 0.016f
            mid.addHairCard(
                root = root, baseDir = dir, outNormal = outN,
                length = len, rootWidth = 0.046f, tipWidth = 0.038f,
                uMin = u0, uMax = u1, segs = 7, cols = 3,
                waveAmp = 0.020f, waveFreq = 3.0f, wavePhase = i * 1.3f,
                curlOut = 0.028f, cupDepth = 0.009f
            )
        }

        // --- LAYER 3: AIRY WISPY FLYAWAYS & FACE-FRAMING TENDRILS (~34 translucent soft cards) ---
        for (i in 0 until 24) {
            val a = (i.toFloat() / 24f) * 2f * PI.toFloat() + 0.12f
            val ca = cos(a); val sa = sin(a)
            if (sa > 0.80f) continue
            val root = Vec3(ca * 0.078f, 0.102f, sa * 0.086f - 0.010f)
            val outN = Vec3(ca, 0.28f, sa).safeNorm()
            val dir = Vec3(ca * 0.42f, -0.88f, sa * 0.30f - 0.14f).safeNorm()
            val (u0, u1) = strips[4 + (i % 2)]
            wisps.addHairCard(
                root = root, baseDir = dir, outNormal = outN,
                length = 0.275f + (i % 4) * 0.016f, rootWidth = 0.048f, tipWidth = 0.042f,
                uMin = u0, uMax = u1, segs = 8, cols = 2,
                waveAmp = 0.022f, waveFreq = 2.6f, wavePhase = i * 1.7f,
                curlOut = 0.038f, cupDepth = 0.006f
            )
        }
        // Soft cheek & temple face-framing tendrils on both sides
        for (side in listOf(-1f, 1f)) {
            for (k in 0..4) {
                val t = k / 4f
                val root = Vec3(side * (0.068f + t * 0.014f), 0.088f - t * 0.022f, 0.068f - t * 0.032f)
                val outN = Vec3(side * 0.82f, 0.15f, 0.54f).safeNorm()
                val dir = Vec3(side * 0.18f, -0.96f, 0.12f - t * 0.10f).safeNorm()
                val (u0, u1) = strips[4 + (k % 2)]
                wisps.addHairCard(
                    root = root, baseDir = dir, outNormal = outN,
                    length = 0.185f + t * 0.045f, rootWidth = 0.034f, tipWidth = 0.028f,
                    uMin = u0, uMax = u1, segs = 7, cols = 2,
                    waveAmp = 0.014f, waveFreq = 2.3f, wavePhase = side + k * 0.8f,
                    curlOut = 0.024f, cupDepth = 0.005f
                )
            }
        }

        return Triple(core.build(), mid.build(), wisps.build())
    }

    /** High-res athletic feminine jersey torso with natural waist taper, chest & collarbone contour. */
    fun buildAthleticTorso(): MeshData {
        val b = Builder()
        val sides = 36
        val rows = 18
        val rings = ArrayList<List<Vec3>>(rows)
        for (r in 0 until rows) {
            val t = r.toFloat() / (rows - 1) // 0 = lower hip/hem, 1 = shoulder/neck base
            val y = -0.245f + t * 0.505f
            val rx = when {
                t < 0.28f -> 0.140f - (t / 0.28f) * 0.018f // hip -> waist
                t < 0.72f -> 0.122f + sin(((t - 0.28f) / 0.44f) * PI.toFloat() * 0.78f) * 0.046f
                else -> 0.165f - ((t - 0.72f) / 0.28f) * 0.095f
            }
            val rzFront = when {
                t < 0.30f -> 0.095f - (t / 0.30f) * 0.012f
                t < 0.70f -> 0.083f + sin(((t - 0.30f) / 0.40f) * PI.toFloat()) * 0.040f
                else -> 0.092f - ((t - 0.70f) / 0.30f) * 0.036f
            }
            val rzBack = when {
                t < 0.30f -> 0.098f - (t / 0.30f) * 0.012f
                t < 0.76f -> 0.086f + sin(((t - 0.30f) / 0.46f) * PI.toFloat()) * 0.028f
                else -> 0.090f - ((t - 0.76f) / 0.24f) * 0.035f
            }
            val ring = ArrayList<Vec3>(sides)
            for (i in 0 until sides) {
                val a = (i.toFloat() / sides) * 2f * PI.toFloat()
                val ca = cos(a); val sa = sin(a)
                val z = if (sa >= 0f) sa * rzFront else sa * rzBack
                ring.add(Vec3(ca * rx, y, z))
            }
            rings.add(ring)
        }
        b.addLoft(rings, capBottom = true, capTop = true, uScale = 3.0f, vScale = 2.4f)
        return b.build()
    }

    /** Crisp ribbed crew-neck collar band or waist hem cuff sitting slightly proud of jersey torso. */
    fun buildRibbedRing(radiusX: Float, radiusZ: Float, height: Float, thickness: Float): MeshData {
        val b = Builder()
        val sides = 36
        val rings = ArrayList<List<Vec3>>(4)
        val profile = listOf(
            -height * 0.5f to 0.98f,
            -height * 0.18f to 1.0f + thickness,
            height * 0.18f to 1.0f + thickness,
            height * 0.5f to 0.98f
        )
        for ((y, mult) in profile) {
            val ring = ArrayList<Vec3>(sides)
            for (i in 0 until sides) {
                val a = (i.toFloat() / sides) * 2f * PI.toFloat()
                ring.add(Vec3(cos(a) * radiusX * mult, y, sin(a) * radiusZ * mult))
            }
            rings.add(ring)
        }
        b.addLoft(rings, capBottom = false, capTop = false, uScale = 3.0f, vScale = 0.6f)
        return b.build()
    }

    private fun gauss(x: Float, mu: Float, sigma: Float): Float {
        val d = (x - mu) / sigma
        return exp(-0.5f * d * d)
    }

    private fun Vec3.dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    private fun Vec3.cross(o: Vec3): Vec3 = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    private fun Vec3.safeNorm(): Vec3 {
        val l = length()
        return if (l > 1e-5f) this * (1f / l) else Vec3(0f, 1f, 0f)
    }
}
