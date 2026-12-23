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
     * Sleek forged aluminum D-shaped carabiner frame centered around (0, 0, 0).
     * Narrow elongated silhouette with broad smooth rope-bearing bottom basket and clean keylock nose.
     */
    fun buildCarabinerFrame(isLowerRopeBiner: Boolean): MeshData {
        val wSpine = if (isLowerRopeBiner) -0.041f else -0.036f
        val topW = if (isLowerRopeBiner) 0.035f else 0.031f
        val botW = if (isLowerRopeBiner) 0.033f else 0.030f
        val radius = if (isLowerRopeBiner) 0.0082f else 0.0072f
        val topY = if (isLowerRopeBiner) 0.078f else 0.072f
        val botY = if (isLowerRopeBiner) -0.078f else -0.072f

        val pts = listOf(
            // Hinge lug bottom-right (flush seat for gate pin)
            Vec3(botW, -0.038f, 0f),
            Vec3(botW, -0.048f, 0f),
            // Deep smooth rope basket at bottom
            Vec3(botW * 0.42f, botY + 0.006f, 0f),
            Vec3(-0.010f, botY, 0f),
            Vec3(wSpine * 0.78f, botY + 0.014f, 0f),
            // Sleek rigid back spine (slightly recessed toward the center)
            Vec3(wSpine, -0.030f, 0f),
            Vec3(wSpine, 0.026f, 0f),
            Vec3(wSpine * 0.78f, topY - 0.014f, 0f),
            // Broad smooth top basket into keylock nose notch
            Vec3(-0.008f, topY, 0f),
            Vec3(topW * 0.56f, topY - 0.006f, 0f),
            Vec3(topW, 0.049f, 0f),
            Vec3(topW, 0.039f, 0f)
        )
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = radius,
            radialSlices = 10,
            subdivisionsPerSpan = 5,
            uvRepeatPerMeter = 4f
        )
    }

    /**
     * Polished silver carabiner gate bar spanning strictly from hinge lug to keylock nose.
     * Lower rope carabiner has the signature deep ergonomic inward bend from the photo.
     */
    fun buildCarabinerGate(isBent: Boolean): MeshData {
        val pts = if (isBent) {
            listOf(
                Vec3(0.033f, -0.045f, 0f),
                Vec3(0.034f, -0.031f, 0f),
                Vec3(0.042f, -0.012f, 0f),
                Vec3(0.047f,  0.006f, 0f),
                Vec3(0.041f,  0.024f, 0f),
                Vec3(0.036f,  0.037f, 0f),
                Vec3(0.035f,  0.046f, 0f)
            )
        } else {
            listOf(
                Vec3(0.030f, -0.044f, 0f),
                Vec3(0.0305f, 0.000f, 0f),
                Vec3(0.031f,  0.046f, 0f)
            )
        }
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = if (isBent) 0.0068f else 0.0058f,
            radialSlices = 9,
            subdivisionsPerSpan = 5,
            uvRepeatPerMeter = 4f
        )
    }

    /**
     * Rounded stainless steel Bohrhaken eye sticking out smoothly from the hanger plate.
     */
    fun buildBoltHangerEye(): MeshData {
        val pts = listOf(
            Vec3(-0.024f, 0.006f, -0.002f),
            Vec3(-0.026f, -0.010f, 0.028f),
            Vec3(-0.015f, -0.016f, 0.050f),
            Vec3(0.0f, -0.017f, 0.056f),
            Vec3(0.015f, -0.016f, 0.050f),
            Vec3(0.026f, -0.010f, 0.028f),
            Vec3(0.024f, 0.006f, -0.002f)
        )
        return MeshBuilders.buildSmoothRopeTube(
            controlPoints = pts,
            radius = 0.0076f,
            radialSlices = 10,
            subdivisionsPerSpan = 5,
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
     * Flat sewn nylon/Dyneema dogbone webbing sling (Bandschlinge) connecting upper and lower carabiners.
     * Oriented along Y from -halfLen to +halfLen; U wraps symmetrically around front & back flat faces
     * so ProceduralTextureSet.dogboneSling displays crisp 3 center stripes and 4 black bar-tacks!
     */
    fun buildDogboneSling(
        halfLength: Float = 0.072f,
        maxHalfWidth: Float = 0.0175f,
        minHalfWidth: Float = 0.0148f,
        halfThickness: Float = 0.0044f,
        lengthSteps: Int = 8,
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
            // Subtle realistic flat strap pinch near bottom carabiner keeper & gentle waist
            val endTaper = kotlin.math.sqrt((1f - (u * 2f - 1f) * (u * 2f - 1f) * 0.22f).coerceAtLeast(0.08f))
            val waist = 1f - kotlin.math.sin(u * PI).toFloat() * ((maxHalfWidth - minHalfWidth) / maxHalfWidth)
            val rx = maxHalfWidth * waist * endTaper
            val rz = halfThickness * (0.94f + 0.12f * (1f - kotlin.math.abs(u * 2f - 1f)))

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
                // Offset U by 0.25 so flat front (+Z) & back (-Z) sit cleanly on the stripes/bar-tacks!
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
