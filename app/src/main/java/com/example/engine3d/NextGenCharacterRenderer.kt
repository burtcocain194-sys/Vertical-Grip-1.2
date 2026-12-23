package com.example.engine3d

import android.content.Context
import android.opengl.GLES30
import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Multi-pass OpenGL ES 3.0 PBR + 2-Pass Anisotropic Hair-Card Renderer for the **Julia** prototype.
 *
 * Render pass order:
 * 1. Opaque PBR pass (`GL_DEPTH_TEST`, `GL_CULL_FACE` back):
 *    - Athletic knit torso + raised collar band + waist hem + sleeve cuffs
 *    - Matte charcoal stretch leggings + waistband + glute/pelvis contour
 *    - Flush woven climbing harness + anodized aluminum buckle + gear loops + chalk bag
 *    - High-res sculpted skin forearms/hands (with subtle chalk dust on fingertips) + climbing shoes
 *    - Seamless sculpted head (NO floating eye spheres!) + dark feathered root scalp base
 *    - Recessed eyeballs mapped cleanly to hazel-brown iris/sclera with Fresnel cornea gloss
 * 2. Hair Core Pass (alpha-cutout `discard`, depth-write ON, double-sided):
 *    - Dense wavy inner locks & medium curl cards for solid depth & self-occlusion
 * 3. Hair Fringe Pass (soft alpha-blend, depth-write OFF, double-sided):
 *    - Wispy airy outer flyaways & cheek-framing tendrils with warm backlit translucency
 */
internal class NextGenCharacterRenderer {

    private var pbrProg = 0
    private var hairProg = 0
    private var pbrU: PbrCharUniforms? = null
    private var hairU: HairCardUniforms? = null

    val textures = PbrCharacterTextures()

    private var headMesh: GlMesh? = null
    private var eyeballMesh: GlMesh? = null
    private var lashMesh: GlMesh? = null
    private var browMesh: GlMesh? = null
    private var scalpMesh: GlMesh? = null
    private var hairCoreMesh: GlMesh? = null
    private var hairMidMesh: GlMesh? = null
    private var hairWispsMesh: GlMesh? = null
    private var torsoMesh: GlMesh? = null
    private var collarMesh: GlMesh? = null
    private var hemMesh: GlMesh? = null
    private var waistbandMesh: GlMesh? = null
    private var upperArmMesh: GlMesh? = null
    private var forearmMesh: GlMesh? = null
    private var thighMesh: GlMesh? = null
    private var calfMesh: GlMesh? = null
    private var handLeftMesh: GlMesh? = null
    private var handRightMesh: GlMesh? = null
    private var pelvisMesh: GlMesh? = null
    private var jointCapMesh: GlMesh? = null
    private var bootUpperMesh: GlMesh? = null
    private var bootSoleMesh: GlMesh? = null
    private var beltRingMesh: GlMesh? = null
    private var gearLoopLMesh: GlMesh? = null
    private var gearLoopRMesh: GlMesh? = null

    private val modelMat = FloatArray(16)
    private val mvpMat = FloatArray(16)
    private var ready = false

    fun init(context: Context) {
        if (ready && pbrProg != 0 && hairProg != 0) return
        release()
        textures.init(context)
        pbrProg = PbrCharacterShaders.createProgram(
            PbrCharacterShaders.PBR_CHAR_VERTEX,
            PbrCharacterShaders.PBR_CHAR_FRAGMENT
        )
        hairProg = PbrCharacterShaders.createProgram(
            PbrCharacterShaders.HAIR_CARD_VERTEX,
            PbrCharacterShaders.HAIR_CARD_FRAGMENT
        )
        pbrU = PbrCharUniforms(pbrProg)
        hairU = HairCardUniforms(hairProg)

        headMesh = GlMesh(NextGenJuliaMeshes.buildSeamlessHead())
        eyeballMesh = GlMesh(NextGenJuliaMeshes.buildEyeballMesh())
        lashMesh = GlMesh(NextGenJuliaMeshes.buildLashAndBrowMesh(isUpperLash = true))
        browMesh = GlMesh(NextGenJuliaMeshes.buildLashAndBrowMesh(isUpperLash = false))
        scalpMesh = GlMesh(NextGenJuliaMeshes.buildScalpCap())
        val (hCore, hMid, hWisps) = NextGenJuliaMeshes.buildJuliaHairCardLayers()
        hairCoreMesh = GlMesh(hCore)
        hairMidMesh = GlMesh(hMid)
        hairWispsMesh = GlMesh(hWisps)
        torsoMesh = GlMesh(NextGenJuliaMeshes.buildAthleticTorso())
        collarMesh = GlMesh(NextGenJuliaMeshes.buildRibbedRing(0.068f, 0.056f, 0.032f, 0.14f))
        hemMesh = GlMesh(NextGenJuliaMeshes.buildRibbedRing(0.142f, 0.097f, 0.028f, 0.06f))
        waistbandMesh = GlMesh(NextGenJuliaMeshes.buildRibbedRing(0.144f, 0.102f, 0.058f, 0.06f))
        upperArmMesh = GlMesh(CharacterMeshBuilders.buildSculptedLimb(0.052f, 0.048f, 0.043f, midT = 0.42f))
        forearmMesh = GlMesh(CharacterMeshBuilders.buildSculptedForearmMesh())
        thighMesh = GlMesh(CharacterMeshBuilders.buildSculptedLimb(0.088f, 0.080f, 0.064f, midT = 0.44f))
        calfMesh = GlMesh(CharacterMeshBuilders.buildSculptedLimb(0.062f, 0.058f, 0.042f, midT = 0.36f))
        handLeftMesh = GlMesh(CharacterMeshBuilders.buildHandMesh(isLeft = true))
        handRightMesh = GlMesh(CharacterMeshBuilders.buildHandMesh(isLeft = false))
        pelvisMesh = GlMesh(CharacterMeshBuilders.buildPelvisGlutesMesh())
        jointCapMesh = GlMesh(CharacterMeshBuilders.buildJointCapMesh())
        bootUpperMesh = GlMesh(CharacterMeshBuilders.buildBootUpperMesh())
        bootSoleMesh = GlMesh(CharacterMeshBuilders.buildBootSoleMesh())
        beltRingMesh = GlMesh(CharacterMeshBuilders.buildBeltRingMesh())
        gearLoopLMesh = GlMesh(CharacterMeshBuilders.buildGearLoopMesh(-1f))
        gearLoopRMesh = GlMesh(CharacterMeshBuilders.buildGearLoopMesh(1f))
        ready = true
    }

    fun release() {
        textures.release()
        if (pbrProg != 0) { GLES30.glDeleteProgram(pbrProg); pbrProg = 0 }
        if (hairProg != 0) { GLES30.glDeleteProgram(hairProg); hairProg = 0 }
        pbrU = null; hairU = null
        listOf(
            headMesh, eyeballMesh, lashMesh, browMesh, scalpMesh,
            hairCoreMesh, hairMidMesh, hairWispsMesh,
            torsoMesh, collarMesh, hemMesh, waistbandMesh,
            upperArmMesh, forearmMesh, thighMesh, calfMesh,
            handLeftMesh, handRightMesh, pelvisMesh, jointCapMesh,
            bootUpperMesh, bootSoleMesh, beltRingMesh, gearLoopLMesh, gearLoopRMesh
        ).forEach { it?.release() }
        headMesh = null; eyeballMesh = null; lashMesh = null; browMesh = null; scalpMesh = null
        hairCoreMesh = null; hairMidMesh = null; hairWispsMesh = null
        torsoMesh = null; collarMesh = null; hemMesh = null; waistbandMesh = null
        upperArmMesh = null; forearmMesh = null; thighMesh = null; calfMesh = null
        handLeftMesh = null; handRightMesh = null; pelvisMesh = null; jointCapMesh = null
        bootUpperMesh = null; bootSoleMesh = null; beltRingMesh = null; gearLoopLMesh = null; gearLoopRMesh = null
        ready = false
    }

    fun render(
        vpMatrix: FloatArray,
        camPos: Vec3,
        sunDir: Vec3,
        posture: ClimbingPostureSolver.PostureResult,
        faceTowardPositiveZ: Boolean,
        heightScale: Float = 1.0f,
        hairSwayX: Float = 0f,
        hairSwayY: Float = 0f,
        hairBounce: Float = 0f,
        elapsedSec: Float = 0f,
        chalkAmount: Float = 0.45f,
        skyColor: Vec3 = Vec3(0.56f, 0.72f, 0.94f),
        groundColor: Vec3 = Vec3(0.42f, 0.36f, 0.28f),
        alpha: Float = 1.0f,
        wearsHarness: Boolean = true,
        harnessWebbingTexId: Int = 0
    ) {
        val pu = pbrU ?: return
        val hu = hairU ?: return
        if (!ready) return

        val hs = heightScale.coerceIn(0.75f, 1.15f)
        val rotY = if (faceTowardPositiveZ) 0f else 180f
        val faceSignZ = if (faceTowardPositiveZ) 1f else -1f

        // --- Colors (Julia Prototype: warm olive skin, dusty berry knit top, matte charcoal leggings) ---
        val skinR = 0.87f; val skinG = 0.69f; val skinB = 0.56f
        val topR = 0.76f; val topG = 0.34f; val topB = 0.44f
        val legR = 0.16f; val legG = 0.17f; val legB = 0.20f
        val hairTintR = 0.48f; val hairTintG = 0.30f; val hairTintB = 0.20f
        val harnessR = 0.16f; val harnessG = 0.18f; val harnessB = 0.22f
        val harnessAccR = 0.88f; val harnessAccG = 0.34f; val harnessAccB = 0.46f

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        if (alpha < 0.99f) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        } else {
            GLES30.glDisable(GLES30.GL_BLEND)
        }

        // ==================== PASS 1: OPAQUE PBR CHARACTER ====================
        GLES30.glUseProgram(pbrProg)
        GLES30.glUniform3f(pu.uCamPos, camPos.x, camPos.y, camPos.z)
        GLES30.glUniform3f(pu.uSunDir, sunDir.x, sunDir.y, sunDir.z)
        GLES30.glUniform3f(pu.uSkyColor, skyColor.x, skyColor.y, skyColor.z)
        GLES30.glUniform3f(pu.uGroundColor, groundColor.x, groundColor.y, groundColor.z)
        GLES30.glUniform1f(pu.uAlpha, alpha)
        GLES30.glUniform1f(pu.uChalkAmount, 0f)
        GLES30.glUniform1f(pu.uFoldAmount, (posture.slabFactor * 0.55f + posture.overhangFactor * 0.25f).coerceIn(0f, 1f))
        GLES30.glUniform1i(pu.uAlbedoTex, 0)
        GLES30.glUniform1i(pu.uNormalTex, 1)

        // Subtle torso breathing expansion
        val breath = 1f + sin(elapsedSec * 1.9f) * 0.012f
        val spineCenter = (posture.pelvis + posture.chest) * 0.5f

        // 1a. Athletic Knit Jersey Torso + Collar + Hem
        bindMaterial(
            pu,
            albedoTex = textures.knitAlbedo, normalTex = textures.knitNormal,
            useAlbedo = if (textures.knitAlbedo != 0) 2f else 0f,
            useNormal = if (textures.knitNormal != 0) 1f else 0f,
            texScale = 1.6f, normalStrength = 0.72f,
            mode = 2f, rough = 0.86f, metal = 0f, ao = 0.08f
        )
        torsoMesh?.let {
            setAlignedTransform(spineCenter, posture.spineDir, posture.torsoRight, hs * breath, hs, hs * breath)
            drawPbr(pu, vpMatrix, it, topR, topG, topB)
        }
        collarMesh?.let {
            setAlignedTransform(posture.chest + posture.spineDir * (0.042f * hs), posture.spineDir, posture.torsoRight, hs, hs, hs)
            drawPbr(pu, vpMatrix, it, topR * 0.84f, topG * 0.84f, topB * 0.84f)
        }
        hemMesh?.let {
            setAlignedTransform(posture.pelvis + posture.spineDir * (0.024f * hs), posture.spineDir, posture.torsoRight, hs, hs, hs)
            drawPbr(pu, vpMatrix, it, topR * 0.88f, topG * 0.88f, topB * 0.88f)
        }

        // 1b. Matte Charcoal High-Waist Climbing Leggings + Pelvis + Waistband
        bindMaterial(
            pu,
            albedoTex = textures.leggingsAlbedo, normalTex = textures.leggingsNormal,
            useAlbedo = if (textures.leggingsAlbedo != 0) 2f else 0f,
            useNormal = if (textures.leggingsNormal != 0) 1f else 0f,
            texScale = 2.2f, normalStrength = 0.60f,
            mode = 3f, rough = 0.72f, metal = 0f, ao = 0.14f
        )
        pelvisMesh?.let {
            setAlignedTransform(posture.pelvis + Vec3(0f, -0.025f * hs, 0f), posture.spineDir, posture.torsoRight, hs * 0.96f, hs * 0.92f, hs * 0.98f)
            drawPbr(pu, vpMatrix, it, legR, legG, legB)
        }
        waistbandMesh?.let {
            setAlignedTransform(posture.pelvis + posture.spineDir * (0.052f * hs), posture.spineDir, posture.torsoRight, hs * 0.96f, hs * 0.92f, hs * 0.96f)
            drawPbr(pu, vpMatrix, it, legR * 0.82f, legG * 0.82f, legB * 0.82f)
        }
        // Left & Right Legs (Thighs + Knee caps + Calves)
        for ((hip, knee, foot) in listOf(
            Triple(posture.hipL, posture.kneeL, posture.footL),
            Triple(posture.hipR, posture.kneeR, posture.footR)
        )) {
            thighMesh?.let {
                setSegmentTransform(hip, knee, hs * 0.94f, hs * 0.94f)
                drawPbr(pu, vpMatrix, it, legR, legG, legB)
            }
            jointCapMesh?.let {
                setSimpleTransform(knee, rotY, hs * 0.062f, hs * 0.062f, hs * 0.062f)
                drawPbr(pu, vpMatrix, it, legR * 0.94f, legG * 0.94f, legB * 0.94f)
            }
            calfMesh?.let {
                setSegmentTransform(knee, foot, hs * 0.92f, hs * 0.92f)
                drawPbr(pu, vpMatrix, it, legR, legG, legB)
            }
        }

        // 1c. Arms: short knit sleeve on upper arm + PBR skin forearm & chalked articulated hands
        val armPairs = listOf(
            Triple(posture.shoulderL, posture.elbowL, posture.handL) to true,
            Triple(posture.shoulderR, posture.elbowR, posture.handR) to false
        )
        for ((pts, isLeft) in armPairs) {
            val (sh, el, ha) = pts
            val sleeveEnd = sh + (el - sh) * 0.42f
            // Knit short sleeve cap
            bindMaterial(
                pu, textures.knitAlbedo, textures.knitNormal,
                useAlbedo = if (textures.knitAlbedo != 0) 2f else 0f,
                useNormal = if (textures.knitNormal != 0) 1f else 0f,
                texScale = 1.8f, normalStrength = 0.65f,
                mode = 2f, rough = 0.85f, metal = 0f, ao = 0.10f
            )
            upperArmMesh?.let {
                setSegmentTransform(sh, sleeveEnd, hs * 1.12f, hs * 1.12f)
                drawPbr(pu, vpMatrix, it, topR, topG, topB)
            }
            // PBR skin bare arm
            bindMaterial(
                pu, textures.skinAlbedo, textures.skinNormal,
                useAlbedo = if (textures.skinAlbedo != 0) 1f else 0f,
                useNormal = if (textures.skinNormal != 0) 1f else 0f,
                texScale = 2.4f, normalStrength = 0.45f,
                mode = 1f, rough = 0.56f, metal = 0f, ao = 0.04f
            )
            GLES30.glUniform1f(pu.uChalkAmount, 0f)
            upperArmMesh?.let {
                setSegmentTransform(sleeveEnd - (el - sh) * 0.06f, el, hs * 0.94f, hs * 0.94f)
                drawPbr(pu, vpMatrix, it, skinR, skinG, skinB)
            }
            jointCapMesh?.let {
                setSimpleTransform(el, rotY, hs * 0.042f, hs * 0.042f, hs * 0.042f)
                drawPbr(pu, vpMatrix, it, skinR * 0.97f, skinG * 0.96f, skinB * 0.96f)
            }
            forearmMesh?.let {
                setSegmentTransform(el, ha, hs * 0.86f, hs * 0.86f)
                drawPbr(pu, vpMatrix, it, skinR, skinG, skinB)
            }
            // Subtle magnesium chalk dust on climbing hands
            GLES30.glUniform1f(pu.uChalkAmount, chalkAmount)
            val hm = if (isLeft) handLeftMesh else handRightMesh
            hm?.let {
                setSimpleTransform(ha, rotY, hs * 1.04f, hs * 1.04f, hs * 1.04f)
                drawPbr(pu, vpMatrix, it, skinR, skinG, skinB)
            }
            GLES30.glUniform1f(pu.uChalkAmount, 0f)
        }

        // 1d. Climbing Shoes (rose-charcoal technical upper + matte rubber sole)
        for (foot in listOf(posture.footL, posture.footR)) {
            bindMaterial(pu, textures.leggingsAlbedo, textures.leggingsNormal, 2f, 1f, 2.5f, 0.55f, 3f, 0.62f, 0f, 0.14f)
            bootUpperMesh?.let {
                setSimpleTransform(foot, rotY, hs, hs, hs)
                drawPbr(pu, vpMatrix, it, 0.24f, 0.26f, 0.30f)
            }
            bindMaterial(pu, 0, 0, 0f, 0f, 1f, 0f, 0f, 0.92f, 0f, 0.20f)
            bootSoleMesh?.let {
                setSimpleTransform(foot, rotY, hs, hs, hs)
                drawPbr(pu, vpMatrix, it, 0.08f, 0.08f, 0.09f)
            }
        }

        // 1e. Flush Woven Climbing Harness + Metal Buckle + Gear Loops
        if (wearsHarness) {
            bindMaterial(
                pu,
                albedoTex = if (harnessWebbingTexId != 0) harnessWebbingTexId else textures.leggingsAlbedo,
                normalTex = textures.leggingsNormal,
                useAlbedo = 1f, useNormal = if (textures.leggingsNormal != 0) 1f else 0f,
                texScale = 1.8f, normalStrength = 0.78f,
                mode = 2f, rough = 0.78f, metal = 0f, ao = 0.24f
            )
            beltRingMesh?.let {
                setAlignedTransform(posture.pelvis + posture.spineDir * (0.044f * hs), posture.spineDir, posture.torsoRight, hs * 1.04f, hs * 0.96f, hs * 1.06f)
                drawPbr(pu, vpMatrix, it, harnessR, harnessG, harnessB)
            }
            // Anodized metal buckle & gear loops
            bindMaterial(pu, 0, 0, 0f, 0f, 1f, 0f, 0f, 0.26f, 0.88f, 0.04f)
            gearLoopLMesh?.let {
                setSimpleTransform(posture.pelvis + Vec3(-0.15f * hs, 0.025f * hs, 0f), rotY, hs, hs, hs)
                drawPbr(pu, vpMatrix, it, harnessAccR, harnessAccG, harnessAccB)
            }
            gearLoopRMesh?.let {
                setSimpleTransform(posture.pelvis + Vec3(0.15f * hs, 0.025f * hs, 0f), rotY, hs, hs, hs)
                drawPbr(pu, vpMatrix, it, harnessAccR, harnessAccG, harnessAccB)
            }
        }

        // 1f. Seamless Sculpted Head + Recessed Living Eyeballs + Delicate Lash/Brow Contours + Dark Scalp Base
        val headPitchDeg = (posture.overhangFactor * -18f + posture.slabFactor * 10f)
        val headPos = posture.head
        bindMaterial(
            pu, textures.skinAlbedo, textures.skinNormal,
            useAlbedo = if (textures.skinAlbedo != 0) 1f else 0f,
            useNormal = if (textures.skinNormal != 0) 1f else 0f,
            texScale = 2.6f, normalStrength = 0.36f,
            mode = 1f, rough = 0.50f, metal = 0f, ao = 0.06f
        )
        headMesh?.let {
            setHeadTransform(headPos, rotY, headPitchDeg, hs)
            drawPbr(pu, vpMatrix, it, skinR, skinG, skinB)
        }

        // Recessed UV-mapped eyeballs (hazel-brown iris + veined sclera + Fresnel cornea specular!)
        bindMaterial(
            pu, textures.eyeIrisAlbedo, 0,
            useAlbedo = if (textures.eyeIrisAlbedo != 0) 2f else 0f,
            useNormal = 0f, texScale = 1.0f, normalStrength = 0f,
            mode = 4f, rough = 0.06f, metal = 0f, ao = 0.02f
        )
        for (side in listOf(-1f, 1f)) {
            eyeballMesh?.let {
                val eyeOffset = Vec3(side * 0.0325f * hs, 0.0155f * hs, 0.0885f * hs * faceSignZ)
                setHeadTransform(headPos + eyeOffset, rotY, headPitchDeg, hs)
                drawPbr(pu, vpMatrix, it, 1f, 1f, 1f)
            }
        }

        // Subtle flush lash rims & sculpted brow arches
        bindMaterial(pu, 0, 0, 0f, 0f, 1f, 0f, 5f, 0.80f, 0f, 0.16f)
        for (side in listOf(-1f, 1f)) {
            lashMesh?.let {
                setHeadTransform(headPos + Vec3(side * 0.0325f * hs, 0.0225f * hs, 0.0985f * hs * faceSignZ), rotY, headPitchDeg, hs)
                drawPbr(pu, vpMatrix, it, 0.09f, 0.07f, 0.06f)
            }
            browMesh?.let {
                setHeadTransform(headPos + Vec3(side * 0.0335f * hs, 0.0385f * hs, 0.1005f * hs * faceSignZ), rotY, headPitchDeg, hs)
                drawPbr(pu, vpMatrix, it, 0.24f, 0.15f, 0.10f)
            }
        }

        // Tight feathered dark root scalp base (ZERO bald-spot bleed-through!)
        bindMaterial(pu, 0, 0, 0f, 0f, 1f, 0f, 5f, 0.88f, 0f, 0.28f)
        scalpMesh?.let {
            setHeadTransform(headPos, rotY, headPitchDeg, hs)
            drawPbr(pu, vpMatrix, it, 0.14f, 0.09f, 0.06f)
        }

        // ==================== PASS 2 & 3: 3-LAYER ANISOTROPIC ALPHA HAIR CARDS ====================
        if (textures.hairCardsRgba != 0) {
            GLES30.glUseProgram(hairProg)
            GLES30.glDisable(GLES30.GL_CULL_FACE) // thin hair ribbons render cleanly double-sided!
            setHeadTransform(headPos, rotY, headPitchDeg, hs)
            Matrix.multiplyMM(mvpMat, 0, vpMatrix, 0, modelMat, 0)
            GLES30.glUniformMatrix4fv(hu.uMVP, 1, false, mvpMat, 0)
            GLES30.glUniformMatrix4fv(hu.uModel, 1, false, modelMat, 0)
            GLES30.glUniform3f(hu.uHairSway, hairSwayX, hairSwayY, hairBounce)
            GLES30.glUniform1f(hu.uTime, elapsedSec)
            GLES30.glUniform3f(hu.uHairTint, hairTintR, hairTintG, hairTintB)
            GLES30.glUniform3f(hu.uCamPos, camPos.x, camPos.y, camPos.z)
            GLES30.glUniform3f(hu.uSunDir, sunDir.x, sunDir.y, sunDir.z)
            GLES30.glUniform3f(hu.uSkyColor, skyColor.x, skyColor.y, skyColor.z)
            GLES30.glUniform3f(hu.uGroundColor, groundColor.x, groundColor.y, groundColor.z)

            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures.hairCardsRgba)
            GLES30.glUniform1i(hu.uHairTex, 0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures.hairCardsNormal)
            GLES30.glUniform1i(hu.uHairNormalTex, 1)

            // Pass 2: Depth-writing Alpha-Cutout Core (Layer 1 & Layer 2 dense curls)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glDepthMask(true)
            GLES30.glUniform1f(hu.uAlphaPass, 0f)
            GLES30.glUniform1f(hu.uAlphaCutoff, 0.34f)
            GLES30.glUniform1f(hu.uOpacityScale, 1.0f)
            hairCoreMesh?.draw()
            hairMidMesh?.draw()

            // Pass 3: Soft Backlit Alpha-Blended Wispy Fringe & Flyaways (Layer 3)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(false)
            GLES30.glUniform1f(hu.uAlphaPass, 1f)
            GLES30.glUniform1f(hu.uAlphaCutoff, 0.03f)
            GLES30.glUniform1f(hu.uOpacityScale, 0.96f * alpha)
            hairWispsMesh?.draw()
            // Soft outer halo fringe on medium locks for natural airy edges
            GLES30.glUniform1f(hu.uOpacityScale, 0.60f * alpha)
            hairMidMesh?.draw()
        }

        // Restore GL state cleanly so rock, rope, water & trees remain untouched!
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
    }

    private fun bindMaterial(
        pu: PbrCharUniforms,
        albedoTex: Int,
        normalTex: Int,
        useAlbedo: Float,
        useNormal: Float,
        texScale: Float,
        normalStrength: Float,
        mode: Float,
        rough: Float,
        metal: Float,
        ao: Float
    ) {
        GLES30.glUniform1f(pu.uUseAlbedoTex, useAlbedo)
        GLES30.glUniform1f(pu.uUseNormalTex, useNormal)
        GLES30.glUniform1f(pu.uTexScale, texScale)
        GLES30.glUniform1f(pu.uNormalStrength, normalStrength)
        GLES30.glUniform1f(pu.uMaterialMode, mode)
        GLES30.glUniform1f(pu.uRoughness, rough)
        GLES30.glUniform1f(pu.uMetallic, metal)
        GLES30.glUniform1f(pu.uContactAO, ao)
        if (albedoTex != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, albedoTex)
        }
        if (normalTex != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, normalTex)
        }
    }

    private fun drawPbr(pu: PbrCharUniforms, vpMatrix: FloatArray, mesh: GlMesh, r: Float, g: Float, b: Float) {
        Matrix.multiplyMM(mvpMat, 0, vpMatrix, 0, modelMat, 0)
        GLES30.glUniformMatrix4fv(pu.uMVP, 1, false, mvpMat, 0)
        GLES30.glUniformMatrix4fv(pu.uModel, 1, false, modelMat, 0)
        GLES30.glUniform3f(pu.uColor, r, g, b)
        mesh.draw()
    }

    private fun setSimpleTransform(pos: Vec3, rotYDeg: Float, sx: Float, sy: Float, sz: Float) {
        Matrix.setIdentityM(modelMat, 0)
        Matrix.translateM(modelMat, 0, pos.x, pos.y, pos.z)
        if (rotYDeg != 0f) Matrix.rotateM(modelMat, 0, rotYDeg, 0f, 1f, 0f)
        Matrix.scaleM(modelMat, 0, sx, sy, sz)
    }

    private fun setHeadTransform(pos: Vec3, rotYDeg: Float, pitchDeg: Float, scale: Float) {
        Matrix.setIdentityM(modelMat, 0)
        Matrix.translateM(modelMat, 0, pos.x, pos.y, pos.z)
        if (rotYDeg != 0f) Matrix.rotateM(modelMat, 0, rotYDeg, 0f, 1f, 0f)
        if (pitchDeg != 0f) Matrix.rotateM(modelMat, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.scaleM(modelMat, 0, scale, scale, scale)
    }

    private fun setAlignedTransform(center: Vec3, upDir: Vec3, rightHint: Vec3, sx: Float, sy: Float, sz: Float) {
        val u = norm(upDir)
        val wallFwd = norm(Vec3(0f, 0f, -1f) - u * dot(Vec3(0f, 0f, -1f), u))
        var r = norm(cross(u, wallFwd))
        if (r.length() <= 1e-4f) {
            r = norm(rightHint - u * dot(rightHint, u))
        }
        val f = norm(cross(r, u))
        modelMat[0] = r.x * sx; modelMat[1] = r.y * sx; modelMat[2] = r.z * sx; modelMat[3] = 0f
        modelMat[4] = u.x * sy; modelMat[5] = u.y * sy; modelMat[6] = u.z * sy; modelMat[7] = 0f
        modelMat[8] = f.x * sz; modelMat[9] = f.y * sz; modelMat[10] = f.z * sz; modelMat[11] = 0f
        modelMat[12] = center.x; modelMat[13] = center.y; modelMat[14] = center.z; modelMat[15] = 1f
    }

    private fun setSegmentTransform(start: Vec3, end: Vec3, radiusScaleX: Float, radiusScaleZ: Float) {
        val d = end - start
        val len = d.length().coerceAtLeast(1e-4f)
        val u = d * (1f / len)
        val ref = if (abs(u.x) < 0.85f) Vec3(1f, 0f, 0f) else Vec3(0f, 0f, 1f)
        val f = norm(cross(ref, u))
        val r = norm(cross(u, f))
        modelMat[0] = r.x * radiusScaleX; modelMat[1] = r.y * radiusScaleX; modelMat[2] = r.z * radiusScaleX; modelMat[3] = 0f
        modelMat[4] = u.x * len; modelMat[5] = u.y * len; modelMat[6] = u.z * len; modelMat[7] = 0f
        modelMat[8] = f.x * radiusScaleZ; modelMat[9] = f.y * radiusScaleZ; modelMat[10] = f.z * radiusScaleZ; modelMat[11] = 0f
        modelMat[12] = start.x; modelMat[13] = start.y; modelMat[14] = start.z; modelMat[15] = 1f
    }

    private fun norm(v: Vec3): Vec3 {
        val l = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
        return if (l > 1e-5f) v * (1f / l) else Vec3(0f, 1f, 0f)
    }

    private fun dot(a: Vec3, b: Vec3) = a.x * b.x + a.y * b.y + a.z * b.z
    private fun cross(a: Vec3, b: Vec3) = Vec3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)
}
