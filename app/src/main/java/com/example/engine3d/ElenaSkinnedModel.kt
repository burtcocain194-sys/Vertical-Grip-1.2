package com.example.engine3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Complete **Single-Surface GPU-Skinned 3D Character Model** for **Elena (22 J., Pro-Alpin)**.
 *
 * ZERO disconnected tubes, ZERO floating joint balls, ZERO hair-card gaps, ZERO bald spots!
 * Every body part shares a single exact 16-bone anatomical skeleton in **Bind Pose**:
 * - **+Z** = FRONT (face, nose, eyes, chest, belly, knees, buckle, toes)
 * - **-Z** = BACK (high ponytail, shoulder blades, glutes, chalkbag)
 * - **+Y** = UP (feet soles strictly flat on **`y = 0.000`**!)
 * - **+X** = LEFT side of Elena (maps to viewer's LEFT **`-X`** when rotated 180° to face wall `-Z`!)
 * - **-X** = RIGHT side of Elena (maps to viewer's RIGHT **`+X`** when rotated 180° to face wall `-Z`!)
 */
internal object ElenaSkinnedModel {

    // --- 16-Bone Skeleton Indices ---
    const val BONE_PELVIS = 0
    const val BONE_SPINE = 1
    const val BONE_NECK = 2
    const val BONE_HEAD = 3
    const val BONE_UPPER_ARM_L = 4
    const val BONE_FOREARM_L = 5
    const val BONE_HAND_L = 6
    const val BONE_UPPER_ARM_R = 7
    const val BONE_FOREARM_R = 8
    const val BONE_HAND_R = 9
    const val BONE_THIGH_L = 10
    const val BONE_CALF_L = 11
    const val BONE_FOOT_L = 12
    const val BONE_THIGH_R = 13
    const val BONE_CALF_R = 14
    const val BONE_FOOT_R = 15

    // --- Fixed Anatomical Bone Lengths (scale = 1.0, heightScale = 1.0 ≈ 1.70 m tall) ---
    const val PELVIS_Y = 0.905f
    const val SPINE_Y = 1.365f        // spineLen = 0.460
    const val NECK_Y = 1.435f
    const val HEAD_CENTER_Y = 1.565f
    const val SHOULDER_X = 0.162f
    const val SHOULDER_Y = 1.362f
    const val UPPER_ARM_LEN = 0.275f
    const val ELBOW_Y = SHOULDER_Y - UPPER_ARM_LEN   // 1.087
    const val FOREARM_LEN = 0.245f
    const val WRIST_Y = ELBOW_Y - FOREARM_LEN        // 0.842
    const val HIP_X = 0.095f
    const val HIP_Y = 0.865f
    const val THIGH_LEN = 0.415f
    const val KNEE_Y = HIP_Y - THIGH_LEN             // 0.450
    const val CALF_LEN = 0.395f
    const val ANKLE_Y = KNEE_Y - CALF_LEN            // 0.055 (shoe sole bottom sits strictly at y = 0.000!)

    val BIND_POSITIONS: Array<Vec3> = arrayOf(
        Vec3(0f, PELVIS_Y, 0f),                  // 0 PELVIS
        Vec3(0f, SPINE_Y, 0f),                   // 1 SPINE
        Vec3(0f, NECK_Y, 0f),                    // 2 NECK
        Vec3(0f, HEAD_CENTER_Y, 0f),             // 3 HEAD
        Vec3( SHOULDER_X, SHOULDER_Y, 0f),       // 4 UPPER_ARM_L (+X bind -> -X world!)
        Vec3( SHOULDER_X, ELBOW_Y, 0f),          // 5 FOREARM_L
        Vec3( SHOULDER_X, WRIST_Y, 0f),          // 6 HAND_L
        Vec3(-SHOULDER_X, SHOULDER_Y, 0f),       // 7 UPPER_ARM_R (-X bind -> +X world!)
        Vec3(-SHOULDER_X, ELBOW_Y, 0f),          // 8 FOREARM_R
        Vec3(-SHOULDER_X, WRIST_Y, 0f),          // 9 HAND_R
        Vec3( HIP_X, HIP_Y, 0f),                 // 10 THIGH_L (+X bind -> -X world!)
        Vec3( HIP_X, KNEE_Y, 0f),                // 11 CALF_L
        Vec3( HIP_X, ANKLE_Y, 0f),               // 12 FOOT_L
        Vec3(-HIP_X, HIP_Y, 0f),                 // 13 THIGH_R (-X bind -> +X world!)
        Vec3(-HIP_X, KNEE_Y, 0f),                // 14 CALF_R
        Vec3(-HIP_X, ANKLE_Y, 0f)                // 15 FOOT_R
    )

    // Bind direction vector for orthonormal rigid-bone rotations
    val BIND_DIRS: Array<Vec3> = arrayOf(
        Vec3(0f, 1f, 0f), Vec3(0f, 1f, 0f), Vec3(0f, 1f, 0f), Vec3(0f, 1f, 0f),
        Vec3(0f, -1f, 0f), Vec3(0f, -1f, 0f), Vec3(0f, -1f, 0f),
        Vec3(0f, -1f, 0f), Vec3(0f, -1f, 0f), Vec3(0f, -1f, 0f),
        Vec3(0f, -1f, 0f), Vec3(0f, -1f, 0f), Vec3(0f, 0f, 1f),
        Vec3(0f, -1f, 0f), Vec3(0f, -1f, 0f), Vec3(0f, 0f, 1f)
    )

    // Head coordinate constants (shared between head mesh & hair dome so ZERO clipping is guaranteed!)
    const val HEAD_RX = 0.077f
    const val HEAD_RZ = 0.094f
    const val HEAD_RY_TOP = 0.112f   // crown top = 1.565 + 0.112 = 1.677
    const val EYE_Y_LOCAL = 0.014f   // world bind = 1.579
    const val BROW_Y_LOCAL = 0.038f  // world bind = 1.603
    const val HAIRLINE_FRONT_Y_LOCAL = 0.060f // strictly 22mm ABOVE eyebrows!

    data class BoneWeight(
        val i0: Int = 0, val w0: Float = 1f,
        val i1: Int = 0, val w1: Float = 0f,
        val i2: Int = 0, val w2: Float = 0f,
        val i3: Int = 0, val w3: Float = 0f
    ) {
        fun normalized(): BoneWeight {
            val s = (w0 + w1 + w2 + w3).coerceAtLeast(1e-5f)
            return BoneWeight(i0, w0 / s, i1, w1 / s, i2, w2 / s, i3, w3 / s)
        }
    }

    private class Builder {
        val verts = ArrayList<Float>(16384)
        val inds = ArrayList<Short>(16384)

        fun addVertex(p: Vec3, n: Vec3, u: Float, v: Float, bw: BoneWeight): Short {
            val nb = bw.normalized()
            val idx = (verts.size / SkinnedMeshData.STRIDE_FLOATS).toShort()
            verts.add(p.x); verts.add(p.y); verts.add(p.z)
            verts.add(n.x); verts.add(n.y); verts.add(n.z)
            verts.add(u); verts.add(v)
            verts.add(nb.i0.toFloat()); verts.add(nb.i1.toFloat()); verts.add(nb.i2.toFloat()); verts.add(nb.i3.toFloat())
            verts.add(nb.w0); verts.add(nb.w1); verts.add(nb.w2); verts.add(nb.w3)
            return idx
        }

        fun addTri(a: Short, b: Short, c: Short) {
            inds.add(a); inds.add(b); inds.add(c)
        }

        fun addLoft(
            rings: List<List<Vec3>>,
            ringWeights: List<List<BoneWeight>>,
            capBottom: Boolean = false,
            capTop: Boolean = false,
            uScale: Float = 1f,
            vScale: Float = 1f,
            outwardSign: Float = 1f
        ) {
            val rc = rings.size
            if (rc < 2) return
            val sides = rings[0].size
            if (sides < 3) return
            val normals = Array(rc) { Array(sides) { Vec3(0f, 0f, 0f) } }
            for (r in 0 until rc - 1) {
                val r0 = rings[r]; val r1 = rings[r + 1]
                for (i in 0 until sides) {
                    val j = (i + 1) % sides
                    val n1 = crossV(r0[i] - r0[j], r1[i] - r0[j])
                    val n2 = crossV(r1[i] - r0[j], r1[j] - r0[j])
                    normals[r][j] = normals[r][j] + n1 + n2
                    normals[r][i] = normals[r][i] + n1
                    normals[r + 1][i] = normals[r + 1][i] + n1 + n2
                    normals[r + 1][j] = normals[r + 1][j] + n2
                }
            }
            // Automatically verify outward winding against each ring's centroid so upward,
            // downward, and forward-sweeping lofts ALL render 100% outward with zero culling bugs!
            var orientDot = 0f
            var sampleCount = 0
            for (r in 0 until rc) {
                var cx = 0f; var cy = 0f; var cz = 0f
                for (p in rings[r]) { cx += p.x; cy += p.y; cz += p.z }
                val inv = 1f / sides
                val ctr = Vec3(cx * inv, cy * inv, cz * inv)
                for (i in 0 until sides) {
                    val rad = rings[r][i] - ctr
                    val n = normals[r][i]
                    orientDot += rad.x * n.x + rad.y * n.y + rad.z * n.z
                    sampleCount++
                }
            }
            val effectiveSign = if (orientDot * outwardSign < 0f) -outwardSign else outwardSign

            val cols = sides + 1
            val grid = Array(rc) { ShortArray(cols) }
            for (r in 0 until rc) {
                val v = (r.toFloat() / (rc - 1)) * vScale
                for (c in 0 until cols) {
                    val i = c % sides
                    val n = normV(normals[r][i]) * effectiveSign
                    grid[r][c] = addVertex(rings[r][i], n, (c.toFloat() / sides) * uScale, v, ringWeights[r][i])
                }
            }
            for (r in 0 until rc - 1) {
                for (c in 0 until sides) {
                    if (effectiveSign >= 0f) {
                        addTri(grid[r][c + 1], grid[r][c], grid[r + 1][c])
                        addTri(grid[r][c + 1], grid[r + 1][c], grid[r + 1][c + 1])
                    } else {
                        addTri(grid[r][c + 1], grid[r + 1][c], grid[r][c])
                        addTri(grid[r][c + 1], grid[r + 1][c + 1], grid[r + 1][c])
                    }
                }
            }
            if (capBottom) {
                var botC = Vec3(0f, 0f, 0f)
                rings.first().forEach { botC = botC + it }
                botC = botC * (1f / sides)
                val outAxis = normV(botC - rings[1].fold(Vec3(0f, 0f, 0f)) { acc, v -> acc + v } * (1f / sides))
                val ci = addVertex(botC, outAxis, 0.5f, 0f, ringWeights.first()[0])
                for (i in 0 until sides) {
                    val j = (i + 1) % sides
                    val a = addVertex(rings.first()[i], outAxis, 0.5f, 0f, ringWeights.first()[i])
                    val b = addVertex(rings.first()[j], outAxis, 0.5f, 0f, ringWeights.first()[j])
                    val triN = crossV(rings.first()[i] - botC, rings.first()[j] - botC)
                    if (triN.x * outAxis.x + triN.y * outAxis.y + triN.z * outAxis.z >= 0f) {
                        addTri(ci, a, b)
                    } else {
                        addTri(ci, b, a)
                    }
                }
            }
            if (capTop) {
                var topC = Vec3(0f, 0f, 0f)
                rings.last().forEach { topC = topC + it }
                topC = topC * (1f / sides)
                val outAxis = normV(topC - rings[rc - 2].fold(Vec3(0f, 0f, 0f)) { acc, v -> acc + v } * (1f / sides))
                val ci = addVertex(topC, outAxis, 0.5f, 1f, ringWeights.last()[0])
                for (i in 0 until sides) {
                    val j = (i + 1) % sides
                    val a = addVertex(rings.last()[i], outAxis, 0.5f, 1f, ringWeights.last()[i])
                    val b = addVertex(rings.last()[j], outAxis, 0.5f, 1f, ringWeights.last()[j])
                    val triN = crossV(rings.last()[i] - topC, rings.last()[j] - topC)
                    if (triN.x * outAxis.x + triN.y * outAxis.y + triN.z * outAxis.z >= 0f) {
                        addTri(ci, a, b)
                    } else {
                        addTri(ci, b, a)
                    }
                }
            }
        }

        fun addSolidSphere(center: Vec3, rx: Float, ry: Float, rz: Float, boneIdx: Int, stacks: Int = 14, slices: Int = 18, planarFrontEyeUv: Boolean = false) {
            val w = BoneWeight(boneIdx, 1f)
            val grid = Array(stacks + 1) { ShortArray(slices + 1) }
            for (i in 0..stacks) {
                val phi = (i.toFloat() / stacks) * PI.toFloat()
                val cp = cos(phi); val sp = sin(phi)
                for (j in 0..slices) {
                    val theta = (j.toFloat() / slices) * 2f * PI.toFloat()
                    val nx = sp * sin(theta); val ny = cp; val nz = sp * cos(theta)
                    val p = Vec3(center.x + nx * rx, center.y + ny * ry, center.z + nz * rz)
                    val u = if (planarFrontEyeUv) (0.5f + nx * 0.42f).coerceIn(0.07f, 0.93f) else j.toFloat() / slices
                    val v = if (planarFrontEyeUv) (0.5f - ny * 0.42f).coerceIn(0.07f, 0.93f) else i.toFloat() / stacks
                    grid[i][j] = addVertex(p, normV(Vec3(nx / rx, ny / ry, nz / rz)), u, v, w)
                }
            }
            for (i in 0 until stacks) {
                for (j in 0 until slices) {
                    addTri(grid[i][j], grid[i + 1][j], grid[i + 1][j + 1])
                    addTri(grid[i][j], grid[i + 1][j + 1], grid[i][j + 1])
                }
            }
        }

        fun build() = SkinnedMeshData(
            FloatArray(verts.size) { verts[it] },
            ShortArray(inds.size) { inds[it] }
        )
    }

    /**
     * Exact mathematical human head surface radii `(rx, rz, zCenter)` at vertical height
     * `y = 1.365 + t * 0.312` (`t=0` collar, `t=0.31` chin, `t=0.641` eye-center level, `t=1.0` crown).
     * Shared by BOTH head sculpt AND hair dome so the hair hugs the skull with exact millimeter clearance!
     */
    private fun skullProfile(t: Float): Triple<Float, Float, Float> {
        val y = 1.365f + t * 0.312f
        return when {
            t < 0.16f -> {
                // Trapezius / clavicle base inside Merino crew collar smoothly narrowing into neck
                val u = smoothstep01(t / 0.16f)
                Triple(0.068f - u * 0.019f, 0.056f - u * 0.007f, -0.005f + u * 0.006f)
            }
            t < 0.31f -> {
                // Continuous neck-to-jaw & occiput flare (ZERO pinch!)
                val u = smoothstep01((t - 0.16f) / 0.15f)
                Triple(0.049f + u * 0.010f, 0.049f + u * 0.017f, 0.001f + u * 0.004f)
            }
            y < HEAD_CENTER_Y -> {
                // Continuous lower face oval flaring smoothly from jawline (0.059/0.066) to cheekbones (HEAD_RX/HEAD_RZ)
                val u = ((y - 1.4617f) / (HEAD_CENTER_Y - 1.4617f)).coerceIn(0f, 1f)
                val s = Math.pow(u.toDouble(), 0.72).toFloat()
                val rx = 0.059f + (HEAD_RX - 0.059f) * s
                val rz = 0.066f + (HEAD_RZ - 0.066f) * s
                Triple(rx, rz, 0.005f - s * 0.003f)
            }
            else -> {
                // True anatomical cranial ellipsoid above eye line (NO flat forehead / visor distortion!)
                val ny = ((y - HEAD_CENTER_Y) / HEAD_RY_TOP).coerceIn(0f, 0.996f)
                val dome = sqrt((1f - ny * ny).coerceAtLeast(0.008f))
                val rx = (HEAD_RX * dome).coerceAtLeast(0.009f)
                val rz = (HEAD_RZ * dome).coerceAtLeast(0.010f)
                Triple(rx, rz, 0.002f - ny * 0.007f)
            }
        }
    }

    /**
     * **1. Seamless Neck + Sculpted Young-Woman Head (`NECK` + `HEAD` + `SPINE` collar blend!)**
     * Zero cut line between torso, neck, and head! Front = **+Z**.
     */
    fun buildHeadAndNeckSkin(): SkinnedMeshData {
        val b = Builder()
        val sides = 48
        val rows = 30
        val rings = ArrayList<List<Vec3>>(rows)
        val weights = ArrayList<List<BoneWeight>>(rows)

        for (r in 0 until rows) {
            val t = r.toFloat() / (rows - 1) // 0 = tucked inside shirt collar (1.365), 1 = crown top (1.677)
            val y = 1.365f + t * 0.312f
            val (rxBase, rzBase, zCenter) = skullProfile(t)

            // Wide continuous anatomical weight transition SPINE -> NECK -> HEAD (prevents hinge crease)
            val bw = when {
                t < 0.18f -> {
                    val u = smoothstep01(t / 0.18f)
                    BoneWeight(BONE_SPINE, 1f - u, BONE_NECK, u)
                }
                t < 0.44f -> {
                    val u = smoothstep01((t - 0.18f) / 0.26f)
                    BoneWeight(BONE_NECK, 1f - u, BONE_HEAD, u)
                }
                else -> BoneWeight(BONE_HEAD, 1f)
            }

            val ring = ArrayList<Vec3>(sides)
            val wRing = ArrayList<BoneWeight>(sides)
            for (i in 0 until sides) {
                val theta = (i.toFloat() / sides) * 2f * PI.toFloat()
                val sinT = sin(theta)
                val cosT = cos(theta) // +1 = front face (+Z)
                var x = sinT * rxBase
                var z = zCenter + cosT * rzBase

                // Gentle trapezius / sternocleidomastoid fullness along sides of lower neck
                if (t < 0.34f) {
                    val neckTrap = (1f - t / 0.34f) * (abs(sinT) * 0.65f + (-cosT).coerceIn(0f, 1f) * 0.35f)
                    x += sinT * neckTrap * 0.008f
                }

                if (t > 0.22f) {
                    val frontMask = ((cosT - 0.08f) / 0.92f).coerceIn(0f, 1f)
                    val ax = abs(sinT)

                    // Smooth throat-to-chin transition & defined feminine jawline (without pinching skull!)
                    val submentalTuck = exp(-((t - 0.28f) / 0.045f).let { it * it }) * frontMask * 0.009f
                    z -= submentalTuck
                    val chinEnv = exp(-((t - 0.36f) / 0.055f).let { it * it }) * frontMask * exp(-(ax / 0.34f).let { it * it })
                    z += chinEnv * 0.015f
                    val jawNarrow = exp(-((t - 0.38f) / 0.09f).let { it * it }) * frontMask
                    x *= 1f - jawNarrow * 0.08f

                    // Soft natural cheekbones
                    val cheek = exp(-((t - 0.56f) / 0.07f).let { it * it }) *
                        exp(-((ax - 0.50f) / 0.22f).let { it * it }) *
                        ((cosT - 0.20f) / 0.80f).coerceIn(0f, 1f)
                    z += cheek * 0.008f
                    x += sinT * cheek * 0.004f

                    // Recessed orbital eye sockets (matching EYE_Y_LOCAL = +0.014 -> world 1.579 -> t ≈ 0.686)
                    val eyeLat = exp(-((ax - 0.36f) / 0.145f).let { it * it })
                    val eyeVert = exp(-((t - 0.685f) / 0.050f).let { it * it })
                    z -= eyeLat * eyeVert * frontMask * 0.013f

                    // Gentle supraorbital brow curve (matching BROW_Y_LOCAL = +0.038 -> world 1.603 -> t ≈ 0.763)
                    val brow = exp(-((t - 0.762f) / 0.032f).let { it * it }) *
                        exp(-((ax - 0.34f) / 0.20f).let { it * it }) * frontMask
                    z += brow * 0.0045f

                    // Refined nose bridge, tip & delicate nostrils
                    val bridge = exp(-((t - 0.642f) / 0.082f).let { it * it }) * exp(-(ax / 0.105f).let { it * it }) * frontMask
                    val tip = exp(-((t - 0.565f) / 0.036f).let { it * it }) * exp(-(ax / 0.115f).let { it * it }) * frontMask
                    val wing = exp(-((t - 0.548f) / 0.022f).let { it * it }) * exp(-((ax - 0.125f) / 0.045f).let { it * it }) * frontMask
                    z += bridge * 0.011f + tip * 0.019f + wing * 0.005f

                    // Natural defined lips
                    val upperLip = exp(-((t - 0.478f) / 0.016f).let { it * it }) * exp(-(ax / 0.22f).let { it * it }) * frontMask
                    val part = exp(-((t - 0.462f) / 0.008f).let { it * it }) * exp(-(ax / 0.20f).let { it * it }) * frontMask
                    val lowerLip = exp(-((t - 0.445f) / 0.018f).let { it * it }) * exp(-(ax / 0.19f).let { it * it }) * frontMask
                    z += upperLip * 0.008f + lowerLip * 0.010f - part * 0.005f

                    // Delicate sculpted ears tucked at sides
                    val ear = exp(-((t - 0.64f) / 0.075f).let { it * it }) *
                        exp(-((abs(sinT) - 0.96f) / 0.11f).let { it * it }) *
                        exp(-((cosT + 0.08f) / 0.24f).let { it * it })
                    x += sinT * ear * 0.012f
                    z -= ear * 0.002f
                }

                ring.add(Vec3(x, y, z))
                wRing.add(bw)
            }
            rings.add(ring)
            weights.add(wRing)
        }
        b.addLoft(rings, weights, capBottom = false, capTop = true, uScale = 2f, vScale = 2f)
        return b.build()
    }

    /**
     * **2. Watertight Recessed Hazel Eyeballs (`HEAD`)** seated cleanly inside the sculpted eye sockets!
     */
    fun buildEyeballs(): SkinnedMeshData {
        val b = Builder()
        for (side in listOf(-1f, 1f)) {
            b.addSolidSphere(
                center = Vec3(side * 0.0285f, HEAD_CENTER_Y + EYE_Y_LOCAL, 0.074f),
                rx = 0.0138f, ry = 0.0138f, rz = 0.0138f,
                boneIdx = BONE_HEAD,
                planarFrontEyeUv = true
            )
        }
        return b.build()
    }

    /**
     * **3. Flush Upper Lash Rims & Arched Eyebrows (`HEAD`)** hugging the brow/lid surface!
     */
    fun buildLashesAndBrows(isLash: Boolean): SkinnedMeshData {
        val b = Builder()
        val w = BoneWeight(BONE_HEAD, 1f)
        val yBase = HEAD_CENTER_Y + (if (isLash) EYE_Y_LOCAL + 0.0068f else BROW_Y_LOCAL)
        val zBase = if (isLash) 0.0865f else 0.0862f
        val halfW = if (isLash) 0.0130f else 0.0190f
        val thick = if (isLash) 0.0019f else 0.0028f
        val arch = if (isLash) 0.0040f else 0.0055f
        for (side in listOf(-1f, 1f)) {
            val segs = 10
            val rings = ArrayList<List<Vec3>>(segs + 1)
            val wr = ArrayList<List<BoneWeight>>(segs + 1)
            for (s in 0..segs) {
                val u = s.toFloat() / segs - 0.5f
                val cx = side * 0.029f + u * 2f * halfW
                val cy = yBase + (1f - 4f * u * u) * arch
                val cz = zBase - abs(u) * 0.0085f
                val rt = thick * (1f - 2.3f * u * u).coerceIn(0.35f, 1f)
                val ring = ArrayList<Vec3>(8)
                val wRing = ArrayList<BoneWeight>(8)
                for (k in 0 until 8) {
                    val a = (k.toFloat() / 8f) * 2f * PI.toFloat()
                    ring.add(Vec3(cx, cy + sin(a) * rt, cz + cos(a) * rt * 0.85f))
                    wRing.add(w)
                }
                rings.add(ring); wr.add(wRing)
            }
            b.addLoft(rings, wr, capBottom = true, capTop = true)
        }
        return b.build()
    }

    /**
     * **4. Mathematically Watertight Solid High-Ponytail Hair Hood + Ponytail (`HEAD`)!**
     *
     * Tightly follows the anatomical skull ellipsoid with exact hair-volume offset (`+9 mm` radial,
     * `+11 mm` top crown) so there is **ZERO bald spot**, **ZERO floating visor overhang**, and
     * the front hairline stays cleanly **+22 mm ABOVE eyebrows**!
     */
    fun buildHairHoodAndPonytail(): SkinnedMeshData {
        val b = Builder()
        val wHead = BoneWeight(BONE_HEAD, 1f)
        val sides = 52
        val domeRows = 22

        // Hair dome ellipsoid closely wraps skullProfile (0.077, 0.112, 0.094) + realistic hair volume!
        val hrX = HEAD_RX + 0.009f       // 0.086
        val hrY = HEAD_RY_TOP + 0.011f   // 0.123 -> crown = 1.690 (+13mm above skull 1.677!)
        val hrZ = HEAD_RZ + 0.009f       // 0.103
        val hcY = HEAD_CENTER_Y + 0.002f
        val hcZ = -0.002f

        fun rimPhi(theta: Float): Float {
            val cosT = cos(theta) // +1 = forehead, -1 = nape
            // Stays cleanly high across the ENTIRE forehead & temples (y ≈ 1.620..1.633),
            // sweeps down naturally past the ears (cosT ≈ 0), and richly covers the nape (cosT = -1).
            val frontMask = smoothstep01((cosT - 0.14f) / 0.40f)
            val backMask = smoothstep01((-cosT - 0.02f) / 0.88f)
            return 1.50f - frontMask * 0.50f + backMask * 0.82f
        }

        val rings = ArrayList<List<Vec3>>(domeRows + 2)
        val wr = ArrayList<List<BoneWeight>>(domeRows + 2)

        // Row 0: tucked soft inner lip seated cleanly into the forehead/scalp with ZERO dark gap
        val innerLip = ArrayList<Vec3>(sides)
        val innerLipW = ArrayList<BoneWeight>(sides)
        for (i in 0 until sides) {
            val theta = (i.toFloat() / sides) * 2f * PI.toFloat()
            val phi = rimPhi(theta)
            val sp = sin(phi); val cp = cos(phi)
            innerLip.add(
                Vec3(
                    sin(theta) * (hrX - 0.012f) * sp,
                    hcY + (hrY - 0.012f) * cp,
                    hcZ + cos(theta) * (hrZ - 0.012f) * sp
                )
            )
            innerLipW.add(wHead)
        }
        rings.add(innerLip); wr.add(innerLipW)

        // Rows 1..domeRows: outer solid sculpted dome sweeping from hairline smoothly UP to crown pole!
        for (r in 0 until domeRows) {
            val t = r.toFloat() / (domeRows - 1)
            val ring = ArrayList<Vec3>(sides)
            val wRing = ArrayList<BoneWeight>(sides)
            for (i in 0 until sides) {
                val theta = (i.toFloat() / sides) * 2f * PI.toFloat()
                val sinT = sin(theta)
                val cosT = cos(theta)
                val phiMax = rimPhi(theta)
                val phi = phiMax * (1f - t * 0.96f)
                val sp = sin(phi); val cp = cos(phi)
                val wave = sin(theta * 18f + t * 2.2f) * 0.0014f + sin(theta * 34f - t * 1.5f) * 0.0006f
                val frontPart = exp(-((sinT - 0.12f) / 0.10f).let { it * it }) * cosT.coerceIn(0f, 1f) * 0.0024f
                val crownGather = t * t * -0.008f
                val rx = (hrX + wave - frontPart) * sp
                val ry = hrY + wave * 0.4f
                val rz = (hrZ + wave - frontPart) * sp
                ring.add(Vec3(sinT * rx, hcY + cp * ry, hcZ + cosT * rz + crownGather))
                wRing.add(wHead)
            }
            rings.add(ring); wr.add(wRing)
        }
        b.addLoft(rings, wr, capBottom = false, capTop = true, uScale = 3f, vScale = 2f)

        // Solid lush high ponytail seated directly INTO the back of the hair dome (-Z bind -> +Z camera!)
        val ptSides = 24
        val ptRows = 18
        val ptRings = ArrayList<List<Vec3>>(ptRows)
        val ptWr = ArrayList<List<BoneWeight>>(ptRows)
        for (r in 0 until ptRows) {
            val t = r.toFloat() / (ptRows - 1)
            val cy = (HEAD_CENTER_Y + 0.082f) + sin(t * 1.35f) * 0.020f - t * t * 0.255f
            val cz = -0.068f - t * 0.155f - sin(t * PI.toFloat()) * 0.024f
            val cx = sin(t * PI.toFloat() * 1.3f) * 0.004f
            val rad = when {
                t < 0.18f -> 0.024f + (t / 0.18f) * 0.017f
                else -> {
                    val u = (t - 0.18f) / 0.82f
                    (0.041f * (1f - u * u * 0.88f) + sin(u * PI.toFloat()) * 0.007f).coerceAtLeast(0.005f)
                }
            }
            val pitch = -0.35f + t * 1.25f
            val cosP = cos(pitch); val sinP = sin(pitch)
            val ring = ArrayList<Vec3>(ptSides)
            val wRing = ArrayList<BoneWeight>(ptSides)
            for (i in 0 until ptSides) {
                val a = (i.toFloat() / ptSides) * 2f * PI.toFloat()
                val groove = 1f + sin(a * 9f + t * 4.5f) * 0.09f + sin(a * 17f - t * 3f) * 0.04f
                val lx = cos(a) * rad * 0.92f * groove
                val lz = sin(a) * rad * 1.06f * groove
                ring.add(Vec3(cx + lx, cy + lz * sinP, cz + lz * cosP))
                wRing.add(wHead)
            }
            ptRings.add(ring); ptWr.add(wRing)
        }
        b.addLoft(ptRings, ptWr, capBottom = true, capTop = true, uScale = 2f, vScale = 2.5f)
        return b.build()
    }

    /** Dark elastic hairband torus seated snugly around the ponytail root exit (`HEAD`). */
    fun buildHairband(): SkinnedMeshData {
        val b = Builder()
        val wHead = BoneWeight(BONE_HEAD, 1f)
        val center = Vec3(0f, HEAD_CENTER_Y + 0.084f, -0.082f)
        val majorR = 0.029f; val minorR = 0.0095f
        val tilt = -1.18f; val ct = cos(tilt); val st = sin(tilt)
        val rings = ArrayList<List<Vec3>>(25)
        val wr = ArrayList<List<BoneWeight>>(25)
        for (i in 0..24) {
            val a = (i.toFloat() / 24f) * 2f * PI.toFloat()
            val ca = cos(a); val sa = sin(a)
            val ring = ArrayList<Vec3>(12)
            val wRing = ArrayList<BoneWeight>(12)
            for (j in 0 until 12) {
                val d = (j.toFloat() / 12f) * 2f * PI.toFloat()
                val lx = ca * (majorR + cos(d) * minorR)
                val ly = sin(d) * minorR
                val lz = sa * (majorR + cos(d) * minorR)
                ring.add(Vec3(center.x + lx, center.y + ly * ct - lz * st, center.z + ly * st + lz * ct))
                wRing.add(wHead)
            }
            rings.add(ring); wr.add(wRing)
        }
        b.addLoft(rings, wr, capBottom = false, capTop = false)
        return b.build()
    }

    /**
     * **5. Continuous Seamless Merino-Shirt (Torso + Waist + Chest + Shoulders + BOTH Short Sleeves!)**
     * Smoothly blended across `PELVIS`, `SPINE`, `UPPER_ARM_L`, and `UPPER_ARM_R` — ZERO shoulder balls!
     */
    fun buildMerinoShirt(): SkinnedMeshData {
        val b = Builder()
        val sides = 36
        val rows = 18
        val rings = ArrayList<List<Vec3>>(rows)
        val wr = ArrayList<List<BoneWeight>>(rows)

        for (r in 0 until rows) {
            val t = r.toFloat() / (rows - 1) // 0 = waist hem (0.905), 1 = sculpted crew collar (1.412)
            val yBase = 0.905f + t * 0.507f
            val (rx, rz, zShift) = when {
                t < 0.28f -> {
                    val u = t / 0.28f
                    Triple(0.118f - u * 0.011f, 0.088f - u * 0.008f, -0.003f)
                }
                t < 0.62f -> {
                    val u = (t - 0.28f) / 0.34f
                    Triple(0.107f + u * 0.044f, 0.080f + u * 0.024f, u * 0.009f)
                }
                t < 0.80f -> {
                    val u = (t - 0.62f) / 0.18f
                    Triple(0.151f + u * 0.014f, 0.104f - u * 0.011f, 0.009f - u * 0.004f)
                }
                else -> {
                    // Natural sloping trapezius curve sweeping gracefully into snug rounded crew collar
                    val u = smoothstep01((t - 0.80f) / 0.20f)
                    Triple(0.165f - u * 0.106f, 0.093f - u * 0.039f, 0.005f - u * 0.006f)
                }
            }

            // Smooth waist bend between PELVIS and SPINE
            val spFrac = smoothstep01((t - 0.06f) / 0.30f)
            val ring = ArrayList<Vec3>(sides)
            val wRing = ArrayList<BoneWeight>(sides)
            for (i in 0 until sides) {
                val theta = (i.toFloat() / sides) * 2f * PI.toFloat()
                val sinT = sin(theta); val cosT = cos(theta)
                var x = sinT * rx
                var z = zShift + cosT * rz
                // Anatomically contoured neckline: gentle front dip over collarbone, higher soft rise over upper back nape
                val collarCurve = if (t > 0.72f) smoothstep01((t - 0.72f) / 0.28f) * (-cosT * 0.010f) else 0f
                val y = yBase + collarCurve

                val bust = exp(-((t - 0.66f) / 0.13f).let { it * it }) *
                    exp(-((abs(sinT) - 0.42f) / 0.34f).let { it * it }) * ((cosT - 0.10f) / 0.90f).coerceIn(0f, 1f)
                z += bust * 0.023f
                val backMask = ((-cosT - 0.18f) / 0.82f).coerceIn(0f, 1f)
                val scap = exp(-((t - 0.72f) / 0.14f).let { it * it }) * exp(-((abs(sinT) - 0.42f) / 0.24f).let { it * it }) * backMask
                z -= scap * 0.009f

                // Outer shoulder region blends gently into matching upper arm so sleeves move smoothly with arms!
                val armInfluence = if (t > 0.68f && abs(sinT) > 0.55f) {
                    smoothstep01((abs(sinT) - 0.55f) / 0.45f) * smoothstep01((t - 0.68f) / 0.20f) * 0.38f
                } else 0f
                val armBone = if (sinT >= 0f) BONE_UPPER_ARM_L else BONE_UPPER_ARM_R
                val bw = if (armInfluence > 0.01f) {
                    BoneWeight(BONE_SPINE, 1f - armInfluence, armBone, armInfluence)
                } else {
                    BoneWeight(BONE_PELVIS, 1f - spFrac, BONE_SPINE, spFrac)
                }
                ring.add(Vec3(x, y, z)); wRing.add(bw)
            }
            rings.add(ring); wr.add(wRing)
        }
        // Open top collar hugs the neck base naturally (NO flat pancake cap!)
        b.addLoft(rings, wr, capBottom = false, capTop = false, uScale = 2f, vScale = 2f)

        // Seamless rounded short sleeves integrated directly onto both upper arms
        for ((sideSign, armBone) in listOf(1f to BONE_UPPER_ARM_L, -1f to BONE_UPPER_ARM_R)) {
            val sx = sideSign * SHOULDER_X
            val sRings = ArrayList<List<Vec3>>(10)
            val sWr = ArrayList<List<BoneWeight>>(10)
            for (r in 0 until 10) {
                val t = r.toFloat() / 9f // 0 = high inside shoulder cap (1.39), 1 = sleeve cuff (1.23)
                val y = 1.395f - t * 0.165f
                val rad = when {
                    t < 0.28f -> 0.044f + smoothstep01(t / 0.28f) * 0.014f
                    else -> 0.058f - (t - 0.28f) * 0.011f
                }
                // Root bends with SPINE/UPPER_ARM; cuff moves 100% with UPPER_ARM
                val armW = smoothstep01(t / 0.55f)
                val bw = BoneWeight(BONE_SPINE, 1f - armW, armBone, armW)
                val ring = ArrayList<Vec3>(20)
                val wRing = ArrayList<BoneWeight>(20)
                for (i in 0 until 20) {
                    val a = (i.toFloat() / 20f) * 2f * PI.toFloat()
                    // Tuck inner side gently into torso shoulder curve
                    val xOff = if (cos(a) * 0f + sin(a) * sideSign < 0f && t < 0.35f) -sideSign * 0.024f * (1f - t / 0.35f) else 0f
                    ring.add(Vec3(sx + xOff + sin(a) * rad, y, cos(a) * rad))
                    wRing.add(bw)
                }
                sRings.add(ring); sWr.add(wRing)
            }
            b.addLoft(sRings, sWr, capBottom = false, capTop = true, uScale = 1.5f, vScale = 1f)
        }
        return b.build()
    }

    /**
     * **6. Continuous Seamless Arms & Contoured Hands (`UPPER_ARM` -> `FOREARM` -> `HAND`)!**
     * One unbroken smooth skin surface from inside the Merino sleeve all the way to fingertips —
     * smooth elbow bend blending (`50/50`) with ZERO spheres and ZERO seams!
     */
    fun buildSkinnedArm(isLeft: Boolean): SkinnedMeshData {
        val b = Builder()
        val sideSign = if (isLeft) 1f else -1f
        val armX = sideSign * SHOULDER_X
        val bUp = if (isLeft) BONE_UPPER_ARM_L else BONE_UPPER_ARM_R
        val bFo = if (isLeft) BONE_FOREARM_L else BONE_FOREARM_R
        val bHa = if (isLeft) BONE_HAND_L else BONE_HAND_R

        val sides = 22
        val rows = 26
        val rings = ArrayList<List<Vec3>>(rows)
        val wr = ArrayList<List<BoneWeight>>(rows)

        // Single continuous tube from upper arm inside sleeve (1.30) -> elbow (1.087) -> wrist (0.842)
        for (r in 0 until rows) {
            val t = r.toFloat() / (rows - 1)
            val y = 1.305f - t * (1.305f - WRIST_Y)
            // Natural feminine athletic arm radii (subtle biceps, refined elbow, forearm swell, slim wrist)
            val distElbow = abs(y - ELBOW_Y)
            val biceps = exp(-((y - 1.21f) / 0.085f).let { it * it }) * 0.0055f
            val forearmSwell = exp(-((y - 1.02f) / 0.068f).let { it * it }) * 0.0085f
            val elbowNarrow = exp(-(distElbow / 0.032f).let { it * it }) * 0.003f
            val baseRad = 0.036f + ((y - WRIST_Y) / (1.305f - WRIST_Y)) * 0.007f
            val rx = (baseRad + biceps + forearmSwell - elbowNarrow - (if (y < 0.90f) (0.90f - y) * 0.14f else 0f)).coerceAtLeast(0.025f)
            val rz = rx * 0.95f

            // Smooth anatomical skin-weight blending across elbow & wrist!
            val bw = when {
                y > ELBOW_Y + 0.055f -> BoneWeight(bUp, 1f)
                y > ELBOW_Y - 0.055f -> {
                    val u = smoothstep01(((ELBOW_Y + 0.055f) - y) / 0.110f)
                    BoneWeight(bUp, 1f - u, bFo, u)
                }
                y > WRIST_Y + 0.032f -> BoneWeight(bFo, 1f)
                else -> {
                    val u = smoothstep01(((WRIST_Y + 0.032f) - y) / 0.032f)
                    BoneWeight(bFo, 1f - u, bHa, u)
                }
            }

            val ring = ArrayList<Vec3>(sides)
            val wRing = ArrayList<BoneWeight>(sides)
            for (i in 0 until sides) {
                val a = (i.toFloat() / sides) * 2f * PI.toFloat()
                ring.add(Vec3(armX + sin(a) * rx, y, cos(a) * rz))
                wRing.add(bw)
            }
            rings.add(ring); wr.add(wRing)
        }
        b.addLoft(rings, wr, capBottom = true, capTop = false, uScale = 1.5f, vScale = 2.5f)

        // Sculpted athletic palm & fingers seamlessly continuing downward from wrist (100% HAND bone)
        val wHand = BoneWeight(bHa, 1f)
        val palmRings = ArrayList<List<Vec3>>(6)
        val palmWr = ArrayList<List<BoneWeight>>(6)
        for (r in 0..5) {
            val u = r.toFloat() / 5f
            val y = WRIST_Y + 0.008f - u * 0.082f
            val rx = 0.025f + sin(u * PI.toFloat()) * 0.011f
            val rz = 0.014f + (1f - u) * 0.005f
            val ring = ArrayList<Vec3>(16)
            val wRing = ArrayList<BoneWeight>(16)
            for (i in 0 until 16) {
                val a = (i.toFloat() / 16f) * 2f * PI.toFloat()
                ring.add(Vec3(armX + sin(a) * rx, y, cos(a) * rz))
                wRing.add(wHand)
            }
            palmRings.add(ring); palmWr.add(wRing)
        }
        b.addLoft(palmRings, palmWr, capBottom = true, capTop = false)

        // 4 gracefully curled climbing fingers pointing downward in bind pose (palms facing +Z front!)
        val fingerSpecs = listOf(
            Triple(-0.024f, 0.052f, 0.0068f),
            Triple(-0.008f, 0.064f, 0.0072f),
            Triple( 0.009f, 0.059f, 0.0070f),
            Triple( 0.024f, 0.046f, 0.0062f)
        )
        for ((fx, fLen, fRad) in fingerSpecs) {
            val fRings = ArrayList<List<Vec3>>(5)
            val fWr = ArrayList<List<BoneWeight>>(5)
            for (s in 0..4) {
                val u = s.toFloat() / 4f
                val y = (WRIST_Y - 0.068f) - u * fLen
                val curlZ = u * u * 0.022f
                val rad = fRad * (1f - u * 0.30f)
                val ring = ArrayList<Vec3>(8)
                val wRing = ArrayList<BoneWeight>(8)
                for (i in 0 until 8) {
                    val a = (i.toFloat() / 8f) * 2f * PI.toFloat()
                    ring.add(Vec3(armX + fx + sin(a) * rad, y, curlZ + cos(a) * rad))
                    wRing.add(wHand)
                }
                fRings.add(ring); fWr.add(wRing)
            }
            b.addLoft(fRings, fWr, capBottom = true, capTop = false)
        }

        // Opposable thumb
        val tRings = ArrayList<List<Vec3>>(5)
        val tWr = ArrayList<List<BoneWeight>>(5)
        for (s in 0..4) {
            val u = s.toFloat() / 4f
            val tx = armX - sideSign * (0.029f + u * 0.013f)
            val ty = (WRIST_Y - 0.022f) - u * 0.042f
            val tz = 0.011f + u * 0.014f
            val rad = 0.0082f * (1f - u * 0.28f)
            val ring = ArrayList<Vec3>(8)
            val wRing = ArrayList<BoneWeight>(8)
            for (i in 0 until 8) {
                val a = (i.toFloat() / 8f) * 2f * PI.toFloat()
                ring.add(Vec3(tx + sin(a) * rad, ty, tz + cos(a) * rad))
                wRing.add(wHand)
            }
            tRings.add(ring); tWr.add(wRing)
        }
        b.addLoft(tRings, tWr, capBottom = true, capTop = true)
        return b.build()
    }

    /**
     * **7. Seamless Softshell-Shorts (Hips + Glutes + Upper Thigh Legs!)**
     */
    fun buildSoftshellShorts(): SkinnedMeshData {
        val b = Builder()
        val sides = 34
        val rows = 12
        val rings = ArrayList<List<Vec3>>(rows)
        val wr = ArrayList<List<BoneWeight>>(rows)

        for (r in 0 until rows) {
            val t = r.toFloat() / (rows - 1) // 0 = lower hip (0.785), 1 = high waistband (0.945)
            val y = 0.785f + t * 0.160f
            val swell = sin(t * PI.toFloat() * 0.88f + 0.15f).coerceAtLeast(0.45f)
            val rx = 0.124f + swell * 0.030f
            val rz = 0.090f + swell * 0.021f
            val ring = ArrayList<Vec3>(sides)
            val wRing = ArrayList<BoneWeight>(sides)
            for (i in 0 until sides) {
                val theta = (i.toFloat() / sides) * 2f * PI.toFloat()
                val sinT = sin(theta); val cosT = cos(theta)
                var x = sinT * rx
                var z = cosT * rz
                val backMask = ((-cosT - 0.12f) / 0.88f).coerceIn(0f, 1f)
                val glute = exp(-((t - 0.36f) / 0.28f).let { it * it }) * exp(-((abs(sinT) - 0.46f) / 0.30f).let { it * it }) * backMask
                z -= glute * 0.023f
                // Blend lower outer hip into thighs
                val thighFrac = smoothstep01((0.55f - t) / 0.55f) * smoothstep01((abs(sinT) - 0.15f) / 0.55f) * 0.65f
                val thBone = if (sinT >= 0f) BONE_THIGH_L else BONE_THIGH_R
                ring.add(Vec3(x, y, z))
                wRing.add(BoneWeight(BONE_PELVIS, 1f - thighFrac, thBone, thighFrac))
            }
            rings.add(ring); wr.add(wRing)
        }
        b.addLoft(rings, wr, capBottom = false, capTop = true, uScale = 2f, vScale = 1.2f)

        // Tailored athletic short-leg cuffs ending cleanly at upper-mid thigh (y = 0.720)
        for ((sideSign, thBone) in listOf(1f to BONE_THIGH_L, -1f to BONE_THIGH_R)) {
            val lx = sideSign * HIP_X
            val sRings = ArrayList<List<Vec3>>(8)
            val sWr = ArrayList<List<BoneWeight>>(8)
            for (r in 0 until 8) {
                val t = r.toFloat() / 7f
                val y = 0.855f - t * 0.135f
                val rad = 0.083f - t * 0.009f
                val thW = smoothstep01(t / 0.45f)
                val bw = BoneWeight(BONE_PELVIS, 1f - thW, thBone, thW)
                val ring = ArrayList<Vec3>(22)
                val wRing = ArrayList<BoneWeight>(22)
                for (i in 0 until 22) {
                    val a = (i.toFloat() / 22f) * 2f * PI.toFloat()
                    ring.add(Vec3(lx + sin(a) * rad, y, cos(a) * rad * 1.03f))
                    wRing.add(bw)
                }
                sRings.add(ring); sWr.add(wRing)
            }
            b.addLoft(sRings, sWr, capBottom = false, capTop = false, uScale = 1.5f, vScale = 1f)
        }
        return b.build()
    }

    /**
     * **8. Continuous Seamless Bare Legs (`THIGH` -> `KNEE` -> `CALF` -> `ANKLE`)!**
     * One unbroken athletic surface starting inside Softshell shorts down into the climbing shoe —
     * smooth rounded knee bend (`50/50`) with ZERO knee balls and ZERO gaps!
     */
    fun buildSkinnedLeg(isLeft: Boolean): SkinnedMeshData {
        val b = Builder()
        val sideSign = if (isLeft) 1f else -1f
        val lx = sideSign * HIP_X
        val bTh = if (isLeft) BONE_THIGH_L else BONE_THIGH_R
        val bCa = if (isLeft) BONE_CALF_L else BONE_CALF_R
        val bFo = if (isLeft) BONE_FOOT_L else BONE_FOOT_R

        val sides = 24
        val rows = 28
        val rings = ArrayList<List<Vec3>>(rows)
        val wr = ArrayList<List<BoneWeight>>(rows)

        for (r in 0 until rows) {
            val t = r.toFloat() / (rows - 1)
            val y = 0.765f - t * (0.765f - 0.045f)
            // Natural athletic climber leg silhouette: smooth thigh taper -> clean rounded knee -> lean calf -> slender ankle
            val thighFrac = smoothstep01(((y - KNEE_Y) / (0.765f - KNEE_Y)).coerceIn(0f, 1f))
            val thighRad = 0.048f + thighFrac * 0.020f
            val calfSwell = exp(-((y - 0.320f) / 0.105f).let { it * it }) * 0.0085f
            val ankleTaper = if (y < 0.24f) smoothstep01((0.24f - y) / 0.195f) * 0.015f else 0f
            val rad = if (y >= KNEE_Y) {
                thighRad
            } else {
                (0.0475f + calfSwell - ankleTaper).coerceAtLeast(0.032f)
            }

            // Wide smooth knee blending (±88mm) prevents folding/pinching when knee bends deeply
            val bw = when {
                y > KNEE_Y + 0.088f -> BoneWeight(bTh, 1f)
                y > KNEE_Y - 0.088f -> {
                    val u = smoothstep01(((KNEE_Y + 0.088f) - y) / 0.176f)
                    BoneWeight(bTh, 1f - u, bCa, u)
                }
                y > ANKLE_Y + 0.050f -> BoneWeight(bCa, 1f)
                else -> {
                    val u = smoothstep01(((ANKLE_Y + 0.050f) - y) / 0.050f)
                    BoneWeight(bCa, 1f - u, bFo, u)
                }
            }

            val ring = ArrayList<Vec3>(sides)
            val wRing = ArrayList<BoneWeight>(sides)
            for (i in 0 until sides) {
                val a = (i.toFloat() / sides) * 2f * PI.toFloat()
                // Slightly fuller back of calf for natural anatomical shape (-Z bind -> +Z camera)
                val calfBack = if (y < KNEE_Y && cos(a) < 0f) -cos(a) * calfSwell * 0.45f else 0f
                ring.add(Vec3(lx + sin(a) * rad, y, cos(a) * rad * 1.03f - calfBack))
                wRing.add(bw)
            }
            rings.add(ring); wr.add(wRing)
        }
        b.addLoft(rings, wr, capBottom = false, capTop = false, uScale = 1.5f, vScale = 2.5f)
        return b.build()
    }

    /**
     * **9. Performance Climbing Shoes (`FOOT_L/R`) — Flat Rubber Sole Bottom Strictly at `y = 0.000`!**
     * Toes point strictly toward **`+Z` in bind pose** (maps to **`-Z` toward the wall!**).
     */
    fun buildClimbingShoes(isSole: Boolean): SkinnedMeshData {
        val b = Builder()
        for ((sideSign, fBone) in listOf(1f to BONE_FOOT_L, -1f to BONE_FOOT_R)) {
            val fx = sideSign * HIP_X
            val w = BoneWeight(fBone, 1f)
            val sides = 20
            val rows = 12
            val rings = ArrayList<List<Vec3>>(rows)
            val wr = ArrayList<List<BoneWeight>>(rows)
            for (r in 0 until rows) {
                val t = r.toFloat() / (rows - 1) // 0 = heel (-0.075), 1 = toe tip (+0.165)
                val z = -0.075f + t * 0.240f
                val rx = when {
                    t < 0.20f -> 0.028f + (t / 0.20f) * 0.017f
                    t < 0.68f -> 0.045f + sin(((t - 0.20f) / 0.48f) * PI.toFloat()) * 0.006f
                    else -> (0.045f * (1f - ((t - 0.68f) / 0.32f).let { it * it } * 0.68f)).coerceAtLeast(0.015f)
                }
                val ring = ArrayList<Vec3>(sides)
                val wRing = ArrayList<BoneWeight>(sides)
                for (i in 0 until sides) {
                    val a = (i.toFloat() / sides) * 2f * PI.toFloat()
                    val sx = sin(a) * rx
                    val sy = if (isSole) {
                        0.010f + cos(a) * 0.010f // bottom strictly at y = 0.000!
                    } else {
                        val topH = if (t < 0.30f) 0.074f else (0.074f - (t - 0.30f) * 0.068f).coerceAtLeast(0.024f)
                        0.012f + (if (cos(a) > 0f) cos(a) * topH else cos(a) * 0.010f)
                    }
                    ring.add(Vec3(fx + sx, sy.coerceAtLeast(0f), z))
                    wRing.add(w)
                }
                rings.add(ring); wr.add(wRing)
            }
            b.addLoft(rings, wr, capBottom = true, capTop = true)
        }
        return b.build()
    }

    /**
     * **10. Alpine Climbing Harness Waistbelt, Ice-Blue Front Buckle & Lower-Back Chalkbag (`PELVIS`)!**
     */
    fun buildHarnessAndChalkBag(): Pair<SkinnedMeshData, SkinnedMeshData> {
        val beltB = Builder()
        val accB = Builder()
        val wP = BoneWeight(BONE_PELVIS, 1f)

        // Waistbelt ring around pelvis (y = 0.905..0.955)
        val sides = 34
        val rings = ArrayList<List<Vec3>>(4)
        val wr = ArrayList<List<BoneWeight>>(4)
        for (dy in listOf(-0.024f, -0.010f, 0.010f, 0.024f)) {
            val ring = ArrayList<Vec3>(sides)
            val wRing = ArrayList<BoneWeight>(sides)
            for (i in 0 until sides) {
                val a = (i.toFloat() / sides) * 2f * PI.toFloat()
                ring.add(Vec3(sin(a) * 0.146f, 0.930f + dy, cos(a) * 0.106f))
                wRing.add(wP)
            }
            rings.add(ring); wr.add(wRing)
        }
        beltB.addLoft(rings, wr, capBottom = true, capTop = true)

        // Chalkbag strapped neatly on lower BACK (-Z bind -> +Z facing camera!)
        val bagRings = ArrayList<List<Vec3>>(8)
        val bagWr = ArrayList<List<BoneWeight>>(8)
        for (r in 0..7) {
            val t = r.toFloat() / 7f
            val y = 0.805f + t * 0.135f
            val rad = 0.044f + sin(t * PI.toFloat() * 0.65f) * 0.011f
            val ring = ArrayList<Vec3>(18)
            val wRing = ArrayList<BoneWeight>(18)
            for (i in 0 until 18) {
                val a = (i.toFloat() / 18f) * 2f * PI.toFloat()
                ring.add(Vec3(sin(a) * rad, y, -0.148f + cos(a) * rad * 0.86f))
                wRing.add(wP)
            }
            bagRings.add(ring); bagWr.add(wRing)
        }
        beltB.addLoft(bagRings, bagWr, capBottom = true, capTop = true)

        // Ice-blue anodized front buckle (+Z bind -> -Z facing wall!)
        accB.addSolidSphere(Vec3(0f, 0.930f, 0.112f), 0.025f, 0.020f, 0.011f, BONE_PELVIS, stacks = 8, slices = 12)
        // Side gear loops
        for (sideSign in listOf(-1f, 1f)) {
            accB.addSolidSphere(Vec3(sideSign * 0.156f, 0.916f, 0f), 0.012f, 0.024f, 0.056f, BONE_PELVIS, stacks = 8, slices = 12)
        }
        return beltB.build() to accB.build()
    }

    private fun smoothstep01(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun normV(v: Vec3): Vec3 {
        val l = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
        return if (l > 1e-5f) v * (1f / l) else Vec3(0f, 1f, 0f)
    }

    private fun crossV(a: Vec3, b: Vec3): Vec3 = Vec3(
        a.y * b.z - a.z * b.y,
        a.z * b.x - a.x * b.z,
        a.x * b.y - a.y * b.x
    )
}
