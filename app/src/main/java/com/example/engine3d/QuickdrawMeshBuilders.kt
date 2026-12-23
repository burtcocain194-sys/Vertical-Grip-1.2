package com.example.engine3d

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Realistic 3D meshes for a sport-climbing quickdraw (Expressschlinge) modeled after the reference photo:
 * - Stainless steel teardrop hanger eye & 6-sided hex expansion nut (Bohrhakenlasche)
 * - Upper slim forged D-shaped cobalt-blue carabiner with straight polished silver gate
 * - Lower forged cobalt-blue rope carabiner with ergonomic curved bent silver gate
 * - Flat off-white sewn dogbone webbing sling (Bandschlinge) UV-mapped for 3 stripes + 4 bar-tacks
 *
 * All carabiner meshes are built in the XY plane with the gate opening on +X;
 * to face the gate left (-X), rotate 180° around Y (NEVER scaleX = -1f!) so CCW winding stays valid.
 */
internal object QuickdrawMeshBuilders {

    /**
     * Compact forged aluminum carabiner frame (~9.6cm tall) matching reference photos:
     * - Upper green carabiner: asymmetric offset-D with broader curved top bolt basket, tapered bottom sling slot, bottom hinge
     * - Lower blue carabiner: sleek spine, top hinge lug right below keeper, broad rounded rope basket & catchless hook nose
     */
    fun buildCarabinerFrame(isLowerRopeBiner: Boolean): MeshData {
        val radius = if (isLowerRopeBiner) 0.0050f else 0.0047f
        val pts = if (isLowerRopeBiner) {
            // Lower blue rope carabiner (~9.8cm tall, -0.049..+0.049) with TOP hinge at (0.024, +0.027)
            listOf(
                Vec3(0.024f,  0.025f, 0f),  // Top gate hinge lug
                Vec3(0.024f,  0.031f, 0f),
                Vec3(0.017f,  0.042f, 0f),
                Vec3(0.004f,  0.049f, 0f),  // Compact rounded top slot inside white rubber keeper
                Vec3(-0.011f, 0.046f, 0f),
                Vec3(-0.023f, 0.032f, 0f),
                Vec3(-0.026f, 0.012f, 0f),  // Straight rigid spine
                Vec3(-0.026f,-0.014f, 0f),
                Vec3(-0.022f,-0.034f, 0f),
                Vec3(-0.011f,-0.046f, 0f),
                Vec3(0.005f, -0.049f, 0f),  // Deep broad rounded rope basket bottom
                Vec3(0.021f, -0.044f, 0f),
                Vec3(0.030f, -0.032f, 0f),
                Vec3(0.028f, -0.020f, 0f),  // Smooth outward hook curve into bottom keylock nose
                Vec3(0.021f, -0.021f, 0f)
            )
        } else {
            // Upper green bolt carabiner (~9.4cm tall, -0.047..+0.047) with BOTTOM hinge at (0.020, -0.025)
            listOf(
                Vec3(0.020f, -0.023f, 0f),  // Bottom gate hinge lug
                Vec3(0.020f, -0.029f, 0f),
                Vec3(0.014f, -0.040f, 0f),
                Vec3(0.002f, -0.047f, 0f),  // Narrower lower sling loop
                Vec3(-0.014f,-0.043f, 0f),
                Vec3(-0.023f,-0.028f, 0f),
                Vec3(-0.025f,-0.005f, 0f),  // Straight spine
                Vec3(-0.025f, 0.020f, 0f),
                Vec3(-0.018f, 0.038f, 0f),
                Vec3(-0.002f, 0.047f, 0f),  // Broader curved top bolt basket
                Vec3(0.016f,  0.042f, 0f),
                Vec3(0.026f,  0.029f, 0f),
                Vec3(0.024f,  0.021f, 0f)   // Upper keylock nose
            )
        }
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = radius,
            radialSlices = 10,
            subdivisionsPerSpan = 3,
            uvRepeatPerMeter = 4f
        )
    }

    /**
     * Polished silver carabiner gate bar spanning strictly from hinge lug to keylock nose:
     * - Straight gate (upper green biner): bottom hinge (0.020, -0.025) -> top nose (0.024, +0.022)
     * - Curved bent wire gate (lower blue biner): TOP hinge (0.024, +0.027) -> bottom nose (0.021, -0.021)
     */
    fun buildCarabinerGate(isBent: Boolean): MeshData {
        val pts = if (isBent) {
            listOf(
                Vec3(0.024f,  0.027f, 0f), // Top hinge pin (pivot side toward white dogbone)
                Vec3(0.025f,  0.014f, 0f),
                Vec3(0.028f,  0.001f, 0f), // Gentle ergonomic outward-curved bend
                Vec3(0.026f, -0.011f, 0f),
                Vec3(0.021f, -0.021f, 0f)  // Snaps cleanly into bottom keylock nose
            )
        } else {
            listOf(
                Vec3(0.020f, -0.025f, 0f), // Bottom hinge pin
                Vec3(0.022f, -0.001f, 0f),
                Vec3(0.024f,  0.022f, 0f)  // Upper keylock nose
            )
        }
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = if (isBent) 0.0034f else 0.0038f,
            radialSlices = 9,
            subdivisionsPerSpan = 3,
            uvRepeatPerMeter = 4f
        )
    }

    /**
     * Compact stainless steel Bohrhaken eye sticking out smoothly from the hanger plate.
     */
    fun buildBoltHangerEye(): MeshData {
        val pts = listOf(
            Vec3(-0.018f, 0.004f, -0.002f),
            Vec3(-0.019f,-0.008f,  0.020f),
            Vec3(-0.011f,-0.012f,  0.036f),
            Vec3(0.0f,   -0.013f,  0.041f),
            Vec3(0.011f, -0.012f,  0.036f),
            Vec3(0.019f, -0.008f,  0.020f),
            Vec3(0.018f,  0.004f, -0.002f)
        )
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = 0.0058f,
            radialSlices = 10,
            subdivisionsPerSpan = 4,
            uvRepeatPerMeter = 4f
        )
    }

    /**
     * Crisp 6-sided stainless expansion bolt hex nut seated on the Bohrhaken plate.
     */
    fun buildHexNut(): MeshData {
        return MeshBuilders.buildCylinder(slices = 6)
    }

    /**
     * Compact 10cm flat sewn nylon/Dyneema dogbone webbing sling (Bandschlinge) connecting upper and lower carabiners:
     * tapers wider across the middle bartack zone and narrows cleanly at top/bottom loops.
     */
    fun buildDogboneSling(
        halfLength: Float = 0.050f,
        maxHalfWidth: Float = 0.0132f,
        minHalfWidth: Float = 0.0098f,
        halfThickness: Float = 0.0032f,
        lengthSteps: Int = 10,
        ringSlices: Int = 14
    ): MeshData {
        val stride = MeshBuilders.STRIDE_FLOATS
        val cols = ringSlices + 1
        val verts = FloatArray((lengthSteps + 1) * cols * stride)
        val inds = ShortArray(lengthSteps * ringSlices * 6)

        var vi = 0
        for (i in 0..lengthSteps) {
            val u = i.toFloat() / lengthSteps
            val y = -halfLength + u * (halfLength * 2f)
            // Classic dogbone silhouette from photo: slightly wider sewn center over 5 red bartacks, narrower ends
            val midBulge = kotlin.math.sin(u * PI).toFloat()
            val rx = minHalfWidth + (maxHalfWidth - minHalfWidth) * midBulge
            val rz = halfThickness * (0.94f + 0.14f * midBulge)

            for (j in 0..ringSlices) {
                val theta = (2.0 * PI * j / ringSlices).toFloat()
                val ct = cos(theta)
                val st = sin(theta)
                val sx = kotlin.math.sign(ct) * kotlin.math.sqrt(kotlin.math.abs(ct))
                val sz = kotlin.math.sign(st) * kotlin.math.sqrt(kotlin.math.abs(st))
                val px = sx * rx
                val pz = sz * rz
                val n = Vec3(ct / rx.coerceAtLeast(1e-4f), 0f, st / rz.coerceAtLeast(1e-4f)).normalized()
                verts[vi++] = px
                verts[vi++] = y
                verts[vi++] = pz
                verts[vi++] = n.x
                verts[vi++] = n.y
                verts[vi++] = n.z
                verts[vi++] = j.toFloat() / ringSlices
                verts[vi++] = u
            }
        }

        var ii = 0
        for (i in 0 until lengthSteps) {
            for (j in 0 until ringSlices) {
                val a = (i * cols + j).toShort()
                val b = ((i + 1) * cols + j).toShort()
                val c = ((i + 1) * cols + j + 1).toShort()
                val d = (i * cols + j + 1).toShort()
                inds[ii++] = a; inds[ii++] = b; inds[ii++] = c
                inds[ii++] = a; inds[ii++] = c; inds[ii++] = d
            }
        }
        return MeshData(verts, inds, inds.size)
    }

    /**
     * Forged stainless-steel oval chain link oriented vertically in the XY plane.
     */
    fun buildChainLink(): MeshData {
        val pts = mutableListOf<Vec3>()
        val segs = 16
        val halfW = 0.015f
        val halfH = 0.032f
        for (i in 0..segs) {
            val a = (2.0 * PI * i / segs).toFloat()
            pts.add(Vec3(cos(a) * halfW, sin(a) * halfH, 0f))
        }
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = 0.0072f,
            radialSlices = 9,
            subdivisionsPerSpan = 2,
            uvRepeatPerMeter = 4f
        )
    }

    /**
     * Heavy welded stainless-steel master ring (torus) oriented in the XY plane.
     */
    fun buildMasterRing(): MeshData {
        val pts = mutableListOf<Vec3>()
        val segs = 22
        val ringR = 0.042f
        for (i in 0..segs) {
            val a = (2.0 * PI * i / segs).toFloat()
            pts.add(Vec3(cos(a) * ringR, sin(a) * ringR, 0f))
        }
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = 0.0096f,
            radialSlices = 10,
            subdivisionsPerSpan = 2,
            uvRepeatPerMeter = 4f
        )
    }

    /**
     * Exact French twisted double-rod glue-in eye bolt ("broche scellée" from reference Image 4):
     * twin stainless rods twisted helically straight into the rock along -Z, forming a vertical
     * welded eye loop in the YZ plane at the rock surface (+Z) so the Sauschwanz hangs freely inside it.
     */
    fun buildGlueInEyeBolt(): MeshData {
        val pts = mutableListOf<Vec3>()
        // Twisted upper stem running from inside the rock (z = -0.095) forward into the eye loop
        val twistSteps = 14
        for (i in 0..twistSteps) {
            val t = i.toFloat() / twistSteps
            val z = -0.095f + t * 0.095f
            val twist = t * PI.toFloat() * 3.0f
            pts.add(Vec3(cos(twist) * 0.006f, 0.022f + sin(twist) * 0.006f, z))
        }
        // Vertical eye loop protruding outward in the YZ plane (opening faces ±X, matching Images 2-4!)
        pts.add(Vec3(0f, 0.024f, 0.022f))
        pts.add(Vec3(0f, 0.014f, 0.044f))
        pts.add(Vec3(0f, -0.006f, 0.054f))
        pts.add(Vec3(0f, -0.028f, 0.048f))
        pts.add(Vec3(0f, -0.040f, 0.028f))
        pts.add(Vec3(0f, -0.038f, 0.006f))
        pts.add(Vec3(0f, -0.018f, -0.004f))
        // Second return strand curving back up into the rock wall along the twisted stem
        for (i in twistSteps downTo 0) {
            val t = i.toFloat() / twistSteps
            val z = -0.095f + t * 0.095f
            val twist = t * PI.toFloat() * 3.0f + PI.toFloat()
            pts.add(Vec3(cos(twist) * 0.006f, 0.022f + sin(twist) * 0.006f, z))
        }
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = 0.0072f,
            radialSlices = 10,
            subdivisionsPerSpan = 2,
            uvRepeatPerMeter = 4f
        )
    }

    /**
     * Exact symmetric double-wire French Sauschwanz ("queue de cochon" from reference Images 2, 3, and 4):
     * Single continuous stainless-steel wire forming:
     *  - Top teardrop/oval eye hanging perpendicular (XY plane) through the glue-in eye bolt
     *  - Pinched figure-8 double-wire vertical center neck (both legs touching tightly!)
     *  - Twin bottom U-cradles (rope saddle sits directly at y = -0.096f, z = +0.020f!)
     *  - Symmetric curved J-hook horns flaring outward (±X), upward (+Y), and slightly back (-Z)
     *
     * Origin (0, 0, 0) is the center of the top hanging eye where it loops through the glue-in bolt.
     */
    fun buildSauschwanzHook(): MeshData {
        val pts = mutableListOf<Vec3>()
        // Left horn tip (swept outward left, slightly forward-upward & curled back, Image 2 & 3)
        pts.add(Vec3(-0.048f, -0.056f, 0.004f))
        pts.add(Vec3(-0.056f, -0.072f, 0.022f))
        pts.add(Vec3(-0.050f, -0.096f, 0.036f))
        pts.add(Vec3(-0.030f, -0.114f, 0.032f))
        // Bottom left rope-cradle U-bend (curves tightly back & upward right into the center neck!)
        pts.add(Vec3(-0.011f, -0.112f, 0.014f))
        pts.add(Vec3(-0.009f, -0.088f, -0.002f))
        // Pinched vertical left waist leg rising into upper teardrop eye
        pts.add(Vec3(-0.009f, -0.056f, -0.002f))
        pts.add(Vec3(-0.019f, -0.028f, -0.001f))
        pts.add(Vec3(-0.024f, -0.004f, 0.000f))
        // Upper hanging eye arch (threads perpendicular through the vertical glue-in eye bolt!)
        pts.add(Vec3(-0.016f,  0.018f, 0.000f))
        pts.add(Vec3( 0.000f,  0.025f, 0.000f))
        pts.add(Vec3( 0.016f,  0.018f, 0.000f))
        pts.add(Vec3( 0.024f, -0.004f, 0.000f))
        pts.add(Vec3( 0.019f, -0.028f, -0.001f))
        // Pinched vertical right waist leg descending tightly beside left leg
        pts.add(Vec3( 0.009f, -0.056f, -0.002f))
        pts.add(Vec3( 0.009f, -0.088f, -0.002f))
        // Bottom right rope-cradle U-bend curving forward & outward into right horn!
        pts.add(Vec3( 0.011f, -0.112f, 0.014f))
        pts.add(Vec3( 0.030f, -0.114f, 0.032f))
        pts.add(Vec3( 0.050f, -0.096f, 0.036f))
        pts.add(Vec3( 0.056f, -0.072f, 0.022f))
        pts.add(Vec3( 0.048f, -0.056f, 0.004f))
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = 0.0086f,
            radialSlices = 12,
            subdivisionsPerSpan = 3,
            uvRepeatPerMeter = 4f
        )
    }
}
