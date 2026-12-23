package com.example.engine3d

import android.content.Context
import android.opengl.GLES30
import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Dedicated modern OpenGL ES 3.0 **Single-Surface GPU-Skinned** renderer for
 * **Elena (22 J., junge Pro-Kletterin)**.
 *
 * Guarantees that fix every visual defect from the screenshot:
 * 1. **ZERO wooden-doll parts**: Renders one continuous 16-bone Linear Blend Skinned body —
 *    shoulders, sleeves, elbows, wrists, hips, knees, ankles, neck, and face bend smoothly
 *    with zero cracks, zero floating balls, and zero disconnected tubes!
 * 2. **ZERO rubber-stretched limbs**: Every bone matrix is a strictly orthonormal rigid rotation
 *    (`det = +1`, uniform scale = `heightScale`). Every arm & leg joint is clamped to its exact
 *    fixed anatomical length (`UPPER_ARM_LEN`, `FOREARM_LEN`, `THIGH_LEN`, `CALF_LEN`).
 * 3. **100% Wall-Facing Orientation**: Local `+Z` (face, eyes, nose, chest, belly, knees, buckle,
 *    toes) maps strictly to `desiredFwd` (`-Z` toward the rock wall). Ponytail & chalkbag face camera (`+Z`).
 * 4. **Watertight Fixed High Ponytail ("feste Haube")**: Solid sculpted espresso hair dome strictly
 *    outside the skull crown and cleanly above the eyebrows — zero bald spot, zero forehead bar, no physics.
 */
internal class ElenaCharacterRenderer {

    private var skinProg = 0
    private var su: SkinnedPbrUniforms? = null

    val textures = PbrCharacterTextures()

    private var headAndNeckMesh: SkinnedGlMesh? = null
    private var eyeballsMesh: SkinnedGlMesh? = null
    private var lashesMesh: SkinnedGlMesh? = null
    private var browsMesh: SkinnedGlMesh? = null
    private var hairMesh: SkinnedGlMesh? = null
    private var hairbandMesh: SkinnedGlMesh? = null

    private var shirtMesh: SkinnedGlMesh? = null
    private var armLMesh: SkinnedGlMesh? = null
    private var armRMesh: SkinnedGlMesh? = null
    private var shortsMesh: SkinnedGlMesh? = null
    private var legLMesh: SkinnedGlMesh? = null
    private var legRMesh: SkinnedGlMesh? = null
    private var shoeUpperMesh: SkinnedGlMesh? = null
    private var shoeSoleMesh: SkinnedGlMesh? = null
    private var harnessBeltMesh: SkinnedGlMesh? = null
    private var harnessAccMesh: SkinnedGlMesh? = null

    private val boneMats = FloatArray(SkinnedPbrShader.BONE_COUNT * 16)
    private val tmpMat = FloatArray(16)
    private var ready = false

    private var lastPosture: ClimbingPostureSolver.PostureResult? = null
    private var lastTimeSec = -1f

    fun init(context: Context) {
        if (ready && skinProg != 0) return
        release()
        textures.init(context)
        skinProg = PbrCharacterShaders.createProgram(
            SkinnedPbrShader.VERTEX,
            PbrCharacterShaders.PBR_CHAR_FRAGMENT
        )
        su = SkinnedPbrUniforms(skinProg)

        headAndNeckMesh = SkinnedGlMesh(ElenaSkinnedModel.buildHeadAndNeckSkin())
        eyeballsMesh = SkinnedGlMesh(ElenaSkinnedModel.buildEyeballs())
        lashesMesh = SkinnedGlMesh(ElenaSkinnedModel.buildLashesAndBrows(isLash = true))
        browsMesh = SkinnedGlMesh(ElenaSkinnedModel.buildLashesAndBrows(isLash = false))
        hairMesh = SkinnedGlMesh(ElenaSkinnedModel.buildHairHoodAndPonytail())
        hairbandMesh = SkinnedGlMesh(ElenaSkinnedModel.buildHairband())

        shirtMesh = SkinnedGlMesh(ElenaSkinnedModel.buildMerinoShirt())
        armLMesh = SkinnedGlMesh(ElenaSkinnedModel.buildSkinnedArm(isLeft = true))
        armRMesh = SkinnedGlMesh(ElenaSkinnedModel.buildSkinnedArm(isLeft = false))
        shortsMesh = SkinnedGlMesh(ElenaSkinnedModel.buildSoftshellShorts())
        legLMesh = SkinnedGlMesh(ElenaSkinnedModel.buildSkinnedLeg(isLeft = true))
        legRMesh = SkinnedGlMesh(ElenaSkinnedModel.buildSkinnedLeg(isLeft = false))
        shoeUpperMesh = SkinnedGlMesh(ElenaSkinnedModel.buildClimbingShoes(isSole = false))
        shoeSoleMesh = SkinnedGlMesh(ElenaSkinnedModel.buildClimbingShoes(isSole = true))
        val (belt, acc) = ElenaSkinnedModel.buildHarnessAndChalkBag()
        harnessBeltMesh = SkinnedGlMesh(belt)
        harnessAccMesh = SkinnedGlMesh(acc)

        ready = true
    }

    fun release() {
        textures.release()
        if (skinProg != 0) { GLES30.glDeleteProgram(skinProg); skinProg = 0 }
        su = null
        listOf(
            headAndNeckMesh, eyeballsMesh, lashesMesh, browsMesh, hairMesh, hairbandMesh,
            shirtMesh, armLMesh, armRMesh, shortsMesh, legLMesh, legRMesh,
            shoeUpperMesh, shoeSoleMesh, harnessBeltMesh, harnessAccMesh
        ).forEach { it?.release() }
        headAndNeckMesh = null; eyeballsMesh = null; lashesMesh = null; browsMesh = null
        hairMesh = null; hairbandMesh = null
        shirtMesh = null; armLMesh = null; armRMesh = null
        shortsMesh = null; legLMesh = null; legRMesh = null
        shoeUpperMesh = null; shoeSoleMesh = null
        harnessBeltMesh = null; harnessAccMesh = null
        lastPosture = null
        lastTimeSec = -1f
        ready = false
    }

    fun resetSmoothing() {
        lastPosture = null
        lastTimeSec = -1f
    }

    fun render(
        vpMatrix: FloatArray,
        camPos: Vec3,
        sunDir: Vec3,
        targetPosture: ClimbingPostureSolver.PostureResult,
        faceWallNegativeZ: Boolean = true,
        heightScale: Float = 1.0f,
        elapsedSec: Float = 0f,
        chalkAmount: Float = 0.42f,
        skyColor: Vec3 = Vec3(0.56f, 0.72f, 0.94f),
        groundColor: Vec3 = Vec3(0.42f, 0.36f, 0.28f),
        alpha: Float = 1.0f,
        wearsHarness: Boolean = true,
        harnessWebbingTexId: Int = 0,
        enableSmoothing: Boolean = true,
        handTargetOverrideL: Vec3? = null,
        handTargetOverrideR: Vec3? = null,
        footTargetOverrideL: Vec3? = null,
        footTargetOverrideR: Vec3? = null,
        wallZFn: ((Float, Float) -> Float)? = null,
        groundYFn: ((Float, Float) -> Float)? = null,
        directLiveMode: Boolean = false
    ) {
        val u = su ?: return
        if (!ready) return

        val posture = if (enableSmoothing && !directLiveMode) smoothPosture(targetPosture, elapsedSec) else targetPosture
        val hs = heightScale.coerceIn(0.75f, 1.15f)

        // Enforce strict wall orientation: when climbing wall is at -Z, front (+Z bind) maps to -Z!
        val desiredFwd = if (faceWallNegativeZ) {
            if (posture.torsoFwd.z > 0f) posture.torsoFwd * -1f else posture.torsoFwd
        } else {
            if (posture.torsoFwd.z < 0f) posture.torsoFwd * -1f else posture.torsoFwd
        }

        val handL = handTargetOverrideL ?: posture.handL
        val handR = handTargetOverrideR ?: posture.handR
        val footL = footTargetOverrideL ?: posture.footL
        val footR = footTargetOverrideR ?: posture.footR

        // Compute all 16 orthonormal rigid skinning matrices (STRICT fixed bone lengths, ZERO stretch!)
        computeSkinningMatrices(posture, desiredFwd, hs, elapsedSec, handL, handR, footL, footR, wallZFn, groundYFn, directLiveMode)

        // --- Elena Pro-Alpin Material Palette ---
        val skinR = 0.86f; val skinG = 0.69f; val skinB = 0.56f          // warm sunlit skin
        val hairR = 0.21f; val hairG = 0.13f; val hairB = 0.09f          // deep espresso brunette
        val shirtR = 0.27f; val shirtG = 0.42f; val shirtB = 0.35f       // sage / alpine green Merino shirt
        val shortsR = 0.16f; val shortsG = 0.18f; val shortsB = 0.21f    // slate anthracite Softshell shorts
        val harnessR = 0.14f; val harnessG = 0.16f; val harnessB = 0.19f // graphite webbing
        val accentR = 0.40f; val accentG = 0.72f; val accentB = 0.81f    // ice-blue alpine accent
        val shoeR = 0.17f; val shoeG = 0.19f; val shoeB = 0.23f          // matte charcoal climbing shoe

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

        GLES30.glUseProgram(skinProg)
        GLES30.glUniformMatrix4fv(u.uVP, 1, false, vpMatrix, 0)
        GLES30.glUniformMatrix4fv(u.uBoneMatrices, SkinnedPbrShader.BONE_COUNT, false, boneMats, 0)
        GLES30.glUniform3f(u.uCamPos, camPos.x, camPos.y, camPos.z)
        GLES30.glUniform3f(u.uSunDir, sunDir.x, sunDir.y, sunDir.z)
        GLES30.glUniform3f(u.uSkyColor, skyColor.x, skyColor.y, skyColor.z)
        GLES30.glUniform3f(u.uGroundColor, groundColor.x, groundColor.y, groundColor.z)
        GLES30.glUniform1f(u.uAlpha, alpha)
        GLES30.glUniform1f(u.uChalkAmount, 0f)
        GLES30.glUniform1f(u.uFoldAmount, (posture.slabFactor * 0.50f + posture.overhangFactor * 0.22f).coerceIn(0f, 1f))
        GLES30.glUniform1i(u.uAlbedoTex, 0)
        GLES30.glUniform1i(u.uNormalTex, 1)

        // 1. Unified Skin: seamless neck + face + crown, arms/hands, and bare legs
        bindMaterial(
            u, albedoTex = textures.skinAlbedo, normalTex = textures.skinNormal,
            useAlbedo = if (textures.skinAlbedo != 0) 1f else 0f,
            useNormal = if (textures.skinNormal != 0) 1f else 0f,
            texScale = 2.4f, normalStrength = 0.36f,
            mode = 1f, rough = 0.50f, metal = 0f, ao = 0.05f
        )
        headAndNeckMesh?.let { drawSkinned(u, it, skinR, skinG, skinB) }
        legLMesh?.let { drawSkinned(u, it, skinR, skinG, skinB) }
        legRMesh?.let { drawSkinned(u, it, skinR, skinG, skinB) }

        // Slight subtle magnesium dust on gripping hands
        GLES30.glUniform1f(u.uChalkAmount, (chalkAmount * 0.25f).coerceIn(0f, 0.35f))
        armLMesh?.let { drawSkinned(u, it, skinR, skinG, skinB) }
        armRMesh?.let { drawSkinned(u, it, skinR, skinG, skinB) }
        GLES30.glUniform1f(u.uChalkAmount, 0f)

        // 2. Living Hazel Eyeballs, Delicate Upper Lashes & Arched Brows
        bindMaterial(
            u, albedoTex = textures.eyeIrisAlbedo, normalTex = 0,
            useAlbedo = if (textures.eyeIrisAlbedo != 0) 2f else 0f,
            useNormal = 0f, texScale = 1.0f, normalStrength = 0f,
            mode = 4f, rough = 0.05f, metal = 0f, ao = 0.02f
        )
        eyeballsMesh?.let { drawSkinned(u, it, 1f, 1f, 1f) }

        bindMaterial(u, 0, 0, 0f, 0f, 1f, 0f, 5f, 0.80f, 0f, 0.14f)
        lashesMesh?.let { drawSkinned(u, it, 0.07f, 0.05f, 0.04f) }
        browsMesh?.let { drawSkinned(u, it, 0.16f, 0.10f, 0.07f) }

        // 3. Solid Watertight High-Ponytail Hair Hood & Ponytail ("feste Haube", NO physics!)
        bindMaterial(
            u, albedoTex = 0, normalTex = 0,
            useAlbedo = 0f, useNormal = 0f, texScale = 1f, normalStrength = 0f,
            mode = 6f, rough = 0.38f, metal = 0f, ao = 0.08f
        )
        hairMesh?.let { drawSkinned(u, it, hairR, hairG, hairB) }

        bindMaterial(u, 0, 0, 0f, 0f, 1f, 0f, 0f, 0.86f, 0f, 0.18f)
        hairbandMesh?.let { drawSkinned(u, it, 0.10f, 0.11f, 0.14f) }

        // 4. Unified Sage-Green Merino Shirt (Torso + Shoulders + Integrated Short Sleeves!)
        bindMaterial(
            u, albedoTex = textures.knitAlbedo, normalTex = textures.knitNormal,
            useAlbedo = if (textures.knitAlbedo != 0) 1f else 0f,
            useNormal = if (textures.knitNormal != 0) 1f else 0f,
            texScale = 2.0f, normalStrength = 0.72f,
            mode = 2f, rough = 0.86f, metal = 0f, ao = 0.08f
        )
        shirtMesh?.let { drawSkinned(u, it, shirtR, shirtG, shirtB) }

        // 5. Unified Anthracite Softshell Shorts
        bindMaterial(
            u, albedoTex = textures.leggingsAlbedo, normalTex = textures.leggingsNormal,
            useAlbedo = if (textures.leggingsAlbedo != 0) 1f else 0f,
            useNormal = if (textures.leggingsNormal != 0) 1f else 0f,
            texScale = 2.4f, normalStrength = 0.64f,
            mode = 3f, rough = 0.72f, metal = 0f, ao = 0.12f
        )
        shortsMesh?.let { drawSkinned(u, it, shortsR, shortsG, shortsB) }

        // 6. Performance Climbing Shoes (flat rubber sole bottom strictly at y = 0 in bind pose!)
        bindMaterial(
            u, textures.leggingsAlbedo, textures.leggingsNormal,
            useAlbedo = if (textures.leggingsAlbedo != 0) 1f else 0f,
            useNormal = if (textures.leggingsNormal != 0) 1f else 0f,
            texScale = 2.5f, normalStrength = 0.50f,
            mode = 3f, rough = 0.58f, metal = 0f, ao = 0.14f
        )
        shoeUpperMesh?.let { drawSkinned(u, it, shoeR, shoeG, shoeB) }
        bindMaterial(u, 0, 0, 0f, 0f, 1f, 0f, 0f, 0.82f, 0f, 0.12f)
        shoeSoleMesh?.let { drawSkinned(u, it, 0.07f, 0.07f, 0.08f) }

        // 7. Alpine Harness Waistbelt, Chalkbag on Lower Back (+Z camera) & Ice-Blue Front Buckle
        if (wearsHarness) {
            bindMaterial(
                u,
                albedoTex = if (harnessWebbingTexId != 0) harnessWebbingTexId else textures.leggingsAlbedo,
                normalTex = textures.leggingsNormal,
                useAlbedo = 1f,
                useNormal = if (textures.leggingsNormal != 0) 1f else 0f,
                texScale = 1.8f, normalStrength = 0.76f,
                mode = 2f, rough = 0.78f, metal = 0f, ao = 0.22f
            )
            harnessBeltMesh?.let { drawSkinned(u, it, harnessR, harnessG, harnessB) }

            bindMaterial(u, 0, 0, 0f, 0f, 1f, 0f, 0f, 0.26f, 0.85f, 0.04f)
            harnessAccMesh?.let { drawSkinned(u, it, accentR, accentG, accentB) }
        }

        // Restore clean GL state
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
    }

    /**
     * Builds all 16 **strictly rigid orthonormal** skinning matrices (`det = +1`, uniform scale `hs`)
     * directly from fixed anatomical lengths — mathematically guaranteeing **ZERO stretched arms/legs**
     * even if a target hold is momentarily out of reach!
     */
    private fun computeSkinningMatrices(
        posture: ClimbingPostureSolver.PostureResult,
        desiredFwd: Vec3,
        hs: Float,
        elapsedSec: Float,
        targetHandL: Vec3,
        targetHandR: Vec3,
        targetFootL: Vec3,
        targetFootR: Vec3,
        wallZFn: ((Float, Float) -> Float)? = null,
        groundYFn: ((Float, Float) -> Float)? = null,
        directLiveMode: Boolean = false
    ) {
        val spineUp = norm(posture.spineDir)
        var torsoFwd = desiredFwd - spineUp * dot(desiredFwd, spineUp)
        torsoFwd = norm(if (torsoFwd.length() > 1e-4f) torsoFwd else Vec3(0f, 0f, -1f))
        // Right-handed check when facing wall (-Z): cross((0,1,0), (0,0,-1)) = (-1,0,0) = viewer's LEFT!
        val torsoLeft = norm(cross(spineUp, torsoFwd))

        val breathPitch = sin(elapsedSec * 1.85f) * 0.015f
        val spineLen = (ElenaSkinnedModel.SPINE_Y - ElenaSkinnedModel.PELVIS_Y) * hs
        val neckLen = (ElenaSkinnedModel.NECK_Y - ElenaSkinnedModel.SPINE_Y) * hs
        val headLen = (ElenaSkinnedModel.HEAD_CENTER_Y - ElenaSkinnedModel.NECK_Y) * hs
        val upperArmLen = ElenaSkinnedModel.UPPER_ARM_LEN * hs
        val forearmLen = ElenaSkinnedModel.FOREARM_LEN * hs
        val thighLen = ElenaSkinnedModel.THIGH_LEN * hs
        val calfLen = ElenaSkinnedModel.CALF_LEN * hs

        // Solid-body ground floor clamp for feet and pelvis so Elena NEVER sinks into cobblestones
        val footGroundL = groundYFn?.invoke(targetFootL.x, targetFootL.z)
        val footGroundR = groundYFn?.invoke(targetFootR.x, targetFootR.z)
        val ankleClearY = ElenaSkinnedModel.ANKLE_Y * hs
        val safeFootL = if (footGroundL != null && targetFootL.y < footGroundL + ankleClearY) {
            Vec3(targetFootL.x, footGroundL + ankleClearY, targetFootL.z)
        } else targetFootL
        val safeFootR = if (footGroundR != null && targetFootR.y < footGroundR + ankleClearY) {
            Vec3(targetFootR.x, footGroundR + ankleClearY, targetFootR.z)
        } else targetFootR

        var pelvisPos = posture.pelvis
        if (!directLiveMode) {
            val pelvisGround = groundYFn?.invoke(pelvisPos.x, pelvisPos.z)
            if (pelvisGround != null && pelvisPos.y < pelvisGround + 0.44f * hs) {
                pelvisPos = Vec3(pelvisPos.x, pelvisGround + 0.44f * hs, pelvisPos.z)
            }
        }

        val elbowPoleBaseL = norm(torsoFwd * -0.78f + torsoLeft * 0.62f + Vec3(0f, -0.35f, 0f))
        val elbowPoleBaseR = norm(torsoFwd * -0.78f - torsoLeft * 0.62f + Vec3(0f, -0.35f, 0f))

        // Open-hip climbing knee poles: flare knees naturally sideways (+L/-R) instead of stabbing straight into -Z rock!
        val kneeOut = 0.56f + posture.slabFactor * 0.16f + posture.overhangFactor * 0.22f
        val kneePoleBaseL = norm(torsoFwd * 0.42f + torsoLeft * kneeOut + Vec3(0f, 0.14f, 0f))
        val kneePoleBaseR = norm(torsoFwd * 0.42f - torsoLeft * kneeOut + Vec3(0f, 0.14f, 0f))

        fun wristTargetForGrip(shoulder: Vec3, gripTarget: Vec3): Vec3 {
            if (!directLiveMode) return gripTarget
            val diff = gripTarget - shoulder
            val dist = diff.length()
            if (dist <= 0.14f * hs) return gripTarget
            val pullBack = ((dist - 0.14f * hs) * 0.28f).coerceAtMost(0.042f * hs)
            return gripTarget - diff * (pullBack / dist)
        }

        fun solveSkeleton(
            pPos: Vec3,
            kPoleL: Vec3,
            kPoleR: Vec3,
            ePoleL: Vec3 = elbowPoleBaseL,
            ePoleR: Vec3 = elbowPoleBaseR
        ): SkeletonSolve {
            val sp = pPos + spineUp * spineLen
            val nk = sp + spineUp * neckLen
            val hd = nk + spineUp * headLen
            val sL = sp + torsoLeft * (ElenaSkinnedModel.SHOULDER_X * hs) + spineUp * ((ElenaSkinnedModel.SHOULDER_Y - ElenaSkinnedModel.SPINE_Y) * hs)
            val sR = sp - torsoLeft * (ElenaSkinnedModel.SHOULDER_X * hs) + spineUp * ((ElenaSkinnedModel.SHOULDER_Y - ElenaSkinnedModel.SPINE_Y) * hs)
            val hL = pPos + torsoLeft * (ElenaSkinnedModel.HIP_X * hs) + spineUp * ((ElenaSkinnedModel.HIP_Y - ElenaSkinnedModel.PELVIS_Y) * hs)
            val hR = pPos - torsoLeft * (ElenaSkinnedModel.HIP_X * hs) + spineUp * ((ElenaSkinnedModel.HIP_Y - ElenaSkinnedModel.PELVIS_Y) * hs)
            val (eL, wL) = solveFixedTwoBone(sL, wristTargetForGrip(sL, targetHandL), upperArmLen, forearmLen, ePoleL)
            val (eR, wR) = solveFixedTwoBone(sR, wristTargetForGrip(sR, targetHandR), upperArmLen, forearmLen, ePoleR)
            val (kL, aL) = solveFixedTwoBone(hL, safeFootL, thighLen, calfLen, kPoleL)
            val (kR, aR) = solveFixedTwoBone(hR, safeFootR, thighLen, calfLen, kPoleR)
            return SkeletonSolve(pPos, sp, nk, hd, sL, sR, eL, eR, wL, wR, hL, hR, kL, kR, aL, aR)
        }

        var sk = solveSkeleton(pelvisPos, kneePoleBaseL, kneePoleBaseR)

        // Solid-body rock-wall push-out pass: push limbs cleanly out of limestone!
        // In directLiveMode, never shift pelvisPos away from the physics engine — only flare poles outward!
        if (wallZFn != null) {
            fun clearance(p: Vec3, margin: Float): Float = (wallZFn(p.x, p.y) + margin * hs) - p.z
            var kPoleL = kneePoleBaseL
            var kPoleR = kneePoleBaseR
            var ePoleL = elbowPoleBaseL
            var ePoleR = elbowPoleBaseR
            val kPenL = clearance(sk.knL, 0.088f)
            val kPenR = clearance(sk.knR, 0.088f)
            if (kPenL > 0.004f) {
                val flare = (kPenL * 4.5f).coerceIn(0.25f, 1.35f)
                kPoleL = norm(torsoFwd * (0.20f - flare * 0.45f) + torsoLeft * (kneeOut + flare) + Vec3(0f, 0.22f, 0f))
            }
            if (kPenR > 0.004f) {
                val flare = (kPenR * 4.5f).coerceIn(0.25f, 1.35f)
                kPoleR = norm(torsoFwd * (0.20f - flare * 0.45f) - torsoLeft * (kneeOut + flare) + Vec3(0f, 0.22f, 0f))
            }
            if (directLiveMode) {
                val ePenL = clearance(sk.elL, 0.072f)
                val ePenR = clearance(sk.elR, 0.072f)
                if (ePenL > 0.004f) {
                    val flare = (ePenL * 5.0f).coerceIn(0.25f, 1.5f)
                    ePoleL = norm(elbowPoleBaseL + torsoFwd * (-flare))
                }
                if (ePenR > 0.004f) {
                    val flare = (ePenR * 5.0f).coerceIn(0.25f, 1.5f)
                    ePoleR = norm(elbowPoleBaseR + torsoFwd * (-flare))
                }
                if (kPenL > 0.004f || kPenR > 0.004f || ePenL > 0.004f || ePenR > 0.004f) {
                    sk = solveSkeleton(pelvisPos, kPoleL, kPoleR, ePoleL, ePoleR)
                }
            } else {
                if (kPenL > 0.004f || kPenR > 0.004f) {
                    sk = solveSkeleton(pelvisPos, kPoleL, kPoleR)
                }

                // Second pass (Look-Dev / solver mode): push pelvis/torso out if still touching rock
                val pushZ = maxOf(
                    0f,
                    clearance(sk.pelvis, 0.23f),
                    clearance(sk.spine, 0.22f),
                    clearance(sk.head, 0.16f),
                    clearance(sk.knL, 0.085f),
                    clearance(sk.knR, 0.085f),
                    clearance(sk.elL, 0.075f),
                    clearance(sk.elR, 0.075f)
                )
                if (pushZ > 0.002f) {
                    pelvisPos = Vec3(pelvisPos.x, pelvisPos.y, pelvisPos.z + pushZ)
                    sk = solveSkeleton(pelvisPos, kPoleL, kPoleR)
                }
            }
        }

        // Solid-body ground check on solved knees & ankles so knees never pierce cobblestones while crouched
        if (groundYFn != null && !directLiveMode) {
            val gKnL = groundYFn(sk.knL.x, sk.knL.z) + 0.095f * hs
            val gKnR = groundYFn(sk.knR.x, sk.knR.z) + 0.095f * hs
            val kneeLift = maxOf(0f, gKnL - sk.knL.y, gKnR - sk.knR.y)
            if (kneeLift > 0.002f) {
                val liftPoleL = norm(kneePoleBaseL + Vec3(0f, 0.65f, 0.35f))
                val liftPoleR = norm(kneePoleBaseR + Vec3(0f, 0.65f, 0.35f))
                sk = solveSkeleton(Vec3(pelvisPos.x, pelvisPos.y + kneeLift * 0.85f, pelvisPos.z), liftPoleL, liftPoleR)
            }
        }

        // Head looks slightly UP toward high holds in Overhang, slightly down on Slab
        val headPitchRad = Math.toRadians((posture.overhangFactor * 16f - posture.slabFactor * 10f).toDouble()).toFloat() + breathPitch
        val cp = cos(headPitchRad); val sp = sin(headPitchRad)
        val headFwd = norm(torsoFwd * cp + spineUp * sp)
        val headUp = norm(spineUp * cp - torsoFwd * sp)

        // Torso & head rigid frames
        writeBoneMatrix(ElenaSkinnedModel.BONE_PELVIS, sk.pelvis, spineUp, torsoFwd, hs)
        writeBoneMatrix(ElenaSkinnedModel.BONE_SPINE, sk.spine, spineUp, torsoFwd, hs)
        writeBoneMatrix(ElenaSkinnedModel.BONE_NECK, sk.neck, norm(spineUp * 0.6f + headUp * 0.4f), norm(torsoFwd * 0.6f + headFwd * 0.4f), hs)
        writeBoneMatrix(ElenaSkinnedModel.BONE_HEAD, sk.head, headUp, headFwd, hs)

        writeBoneMatrix(ElenaSkinnedModel.BONE_UPPER_ARM_L, sk.shL, norm(sk.elL - sk.shL), torsoFwd, hs)
        writeBoneMatrix(ElenaSkinnedModel.BONE_FOREARM_L, sk.elL, norm(sk.wrL - sk.elL), torsoFwd, hs)
        writeBoneMatrix(ElenaSkinnedModel.BONE_HAND_L, sk.wrL, norm(sk.wrL - sk.elL), torsoFwd, hs)

        writeBoneMatrix(ElenaSkinnedModel.BONE_UPPER_ARM_R, sk.shR, norm(sk.elR - sk.shR), torsoFwd, hs)
        writeBoneMatrix(ElenaSkinnedModel.BONE_FOREARM_R, sk.elR, norm(sk.wrR - sk.elR), torsoFwd, hs)
        writeBoneMatrix(ElenaSkinnedModel.BONE_HAND_R, sk.wrR, norm(sk.wrR - sk.elR), torsoFwd, hs)

        writeBoneMatrix(ElenaSkinnedModel.BONE_THIGH_L, sk.hipL, norm(sk.knL - sk.hipL), torsoFwd, hs)
        writeBoneMatrix(ElenaSkinnedModel.BONE_CALF_L, sk.knL, norm(sk.anL - sk.knL), torsoFwd, hs)

        writeBoneMatrix(ElenaSkinnedModel.BONE_THIGH_R, sk.hipR, norm(sk.knR - sk.hipR), torsoFwd, hs)
        writeBoneMatrix(ElenaSkinnedModel.BONE_CALF_R, sk.knR, norm(sk.anR - sk.knR), torsoFwd, hs)

        // Flat climbing shoes: toes point straight toward wall (-Z), instep strictly UP (+Y)
        val footFwd = norm(Vec3(torsoFwd.x, 0f, torsoFwd.z))
        val footUp = Vec3(0f, 1f, 0f)
        writeBoneMatrix(ElenaSkinnedModel.BONE_FOOT_L, sk.anL, footFwd, footUp, hs)
        writeBoneMatrix(ElenaSkinnedModel.BONE_FOOT_R, sk.anR, footFwd, footUp, hs)
    }

    private data class SkeletonSolve(
        val pelvis: Vec3, val spine: Vec3, val neck: Vec3, val head: Vec3,
        val shL: Vec3, val shR: Vec3, val elL: Vec3, val elR: Vec3, val wrL: Vec3, val wrR: Vec3,
        val hipL: Vec3, val hipR: Vec3, val knL: Vec3, val knR: Vec3, val anL: Vec3, val anR: Vec3
    )

    /**
     * Exact fixed-length 2-bone IK solver.
     * Guarantees `|joint - root| == len1` and `|end - joint| == len2` regardless of target distance!
     */
    private fun solveFixedTwoBone(
        root: Vec3,
        target: Vec3,
        len1: Float,
        len2: Float,
        poleHint: Vec3
    ): Pair<Vec3, Vec3> {
        val raw = target - root
        val rawLen = raw.length()
        val dir = if (rawLen > 1e-4f) raw * (1f / rawLen) else Vec3(0f, -1f, 0f)
        val minD = abs(len1 - len2) + 0.025f
        val maxD = (len1 + len2) * 0.996f
        val d = rawLen.coerceIn(minD, maxD)

        val cosA = ((len1 * len1 + d * d - len2 * len2) / (2f * len1 * d)).coerceIn(-1f, 1f)
        val sinA = sqrt((1f - cosA * cosA).coerceAtLeast(0f))

        var perp = poleHint - dir * dot(poleHint, dir)
        if (perp.length() < 1e-4f) {
            val fallback = if (abs(dir.z) < 0.85f) Vec3(0f, 0f, -1f) else Vec3(1f, 0f, 0f)
            perp = fallback - dir * dot(fallback, dir)
        }
        val perpN = norm(perp)
        val joint = root + dir * (cosA * len1) + perpN * (sinA * len1)
        val endDir = norm((root + dir * d) - joint)
        val end = joint + endDir * len2
        return joint to end
    }

    /**
     * Writes `skinMat[bone] = T(worldPos) * R(bindBasis -> worldBasis) * S(uniformScale) * T(-bindPos)`.
     * Strictly orthonormal rotation (`det = +1`) with uniform scale — zero stretching or shearing!
     */
    private fun writeBoneMatrix(
        boneIdx: Int,
        worldPos: Vec3,
        uWorld: Vec3,
        fWorldHint: Vec3,
        uniformScale: Float
    ) {
        val bindPos = ElenaSkinnedModel.BIND_POSITIONS[boneIdx]
        val uB = norm(ElenaSkinnedModel.BIND_DIRS[boneIdx])
        val fBHint = if (boneIdx == ElenaSkinnedModel.BONE_FOOT_L || boneIdx == ElenaSkinnedModel.BONE_FOOT_R) {
            Vec3(0f, 1f, 0f)
        } else {
            Vec3(0f, 0f, 1f)
        }
        val fB = norm(fBHint - uB * dot(fBHint, uB))
        val rB = norm(cross(uB, fB))

        val uW = norm(uWorld)
        var fW = fWorldHint - uW * dot(fWorldHint, uW)
        if (fW.length() < 1e-4f) {
            val fb = if (abs(uW.z) < 0.85f) Vec3(0f, 0f, -1f) else Vec3(0f, 1f, 0f)
            fW = fb - uW * dot(fb, uW)
        }
        fW = norm(fW)
        val rW = norm(cross(uW, fW))

        // Column-major R = [rW | uW | fW] * [rB | uB | fB]^T
        val r00 = rW.x * rB.x + uW.x * uB.x + fW.x * fB.x
        val r10 = rW.y * rB.x + uW.y * uB.x + fW.y * fB.x
        val r20 = rW.z * rB.x + uW.z * uB.x + fW.z * fB.x

        val r01 = rW.x * rB.y + uW.x * uB.y + fW.x * fB.y
        val r11 = rW.y * rB.y + uW.y * uB.y + fW.y * fB.y
        val r21 = rW.z * rB.y + uW.z * uB.y + fW.z * fB.y

        val r02 = rW.x * rB.z + uW.x * uB.z + fW.x * fB.z
        val r12 = rW.y * rB.z + uW.y * uB.z + fW.y * fB.z
        val r22 = rW.z * rB.z + uW.z * uB.z + fW.z * fB.z

        val s = uniformScale
        tmpMat[0] = r00 * s; tmpMat[1] = r10 * s; tmpMat[2] = r20 * s; tmpMat[3] = 0f
        tmpMat[4] = r01 * s; tmpMat[5] = r11 * s; tmpMat[6] = r21 * s; tmpMat[7] = 0f
        tmpMat[8] = r02 * s; tmpMat[9] = r12 * s; tmpMat[10] = r22 * s; tmpMat[11] = 0f

        val bx = bindPos.x; val by = bindPos.y; val bz = bindPos.z
        tmpMat[12] = worldPos.x - (tmpMat[0] * bx + tmpMat[4] * by + tmpMat[8] * bz)
        tmpMat[13] = worldPos.y - (tmpMat[1] * bx + tmpMat[5] * by + tmpMat[9] * bz)
        tmpMat[14] = worldPos.z - (tmpMat[2] * bx + tmpMat[6] * by + tmpMat[10] * bz)
        tmpMat[15] = 1f

        System.arraycopy(tmpMat, 0, boneMats, boneIdx * 16, 16)
    }

    /** Frame-rate-independent exponential smoothing for fluid, organic climbing motion. */
    private fun smoothPosture(target: ClimbingPostureSolver.PostureResult, elapsedSec: Float): ClimbingPostureSolver.PostureResult {
        val prev = lastPosture
        val dt = if (lastTimeSec < 0f) 0.016f else (elapsedSec - lastTimeSec).coerceIn(0.001f, 0.10f)
        lastTimeSec = elapsedSec

        if (prev == null || (target.pelvis - prev.pelvis).length() > 0.72f) {
            lastPosture = target
            return target
        }

        val alpha = (1f - exp(-dt * 12.5f)).coerceIn(0.08f, 1f)
        fun lerpV(a: Vec3, b: Vec3): Vec3 = a + (b - a) * alpha
        fun lerpF(a: Float, b: Float): Float = a + (b - a) * alpha

        val smoothed = target.copy(
            overhangFactor = lerpF(prev.overhangFactor, target.overhangFactor),
            slabFactor = lerpF(prev.slabFactor, target.slabFactor),
            pelvis = lerpV(prev.pelvis, target.pelvis),
            chest = lerpV(prev.chest, target.chest),
            neckBase = lerpV(prev.neckBase, target.neckBase),
            head = lerpV(prev.head, target.head),
            shoulderL = lerpV(prev.shoulderL, target.shoulderL),
            shoulderR = lerpV(prev.shoulderR, target.shoulderR),
            elbowL = lerpV(prev.elbowL, target.elbowL),
            elbowR = lerpV(prev.elbowR, target.elbowR),
            handL = lerpV(prev.handL, target.handL),
            handR = lerpV(prev.handR, target.handR),
            hipL = lerpV(prev.hipL, target.hipL),
            hipR = lerpV(prev.hipR, target.hipR),
            kneeL = lerpV(prev.kneeL, target.kneeL),
            kneeR = lerpV(prev.kneeR, target.kneeR),
            footL = lerpV(prev.footL, target.footL),
            footR = lerpV(prev.footR, target.footR),
            spineDir = norm(lerpV(prev.spineDir, target.spineDir)),
            torsoRight = norm(lerpV(prev.torsoRight, target.torsoRight)),
            torsoFwd = norm(lerpV(prev.torsoFwd, target.torsoFwd)),
            leftArmAngleDeg = lerpF(prev.leftArmAngleDeg, target.leftArmAngleDeg),
            rightArmAngleDeg = lerpF(prev.rightArmAngleDeg, target.rightArmAngleDeg),
            torsoPitchDeg = lerpF(prev.torsoPitchDeg, target.torsoPitchDeg),
            spineTiltZDeg = lerpF(prev.spineTiltZDeg, target.spineTiltZDeg),
            comWorld = lerpV(prev.comWorld, target.comWorld)
        )
        lastPosture = smoothed
        return smoothed
    }

    private fun bindMaterial(
        u: SkinnedPbrUniforms,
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
        GLES30.glUniform1f(u.uUseAlbedoTex, useAlbedo)
        GLES30.glUniform1f(u.uUseNormalTex, useNormal)
        GLES30.glUniform1f(u.uTexScale, texScale)
        GLES30.glUniform1f(u.uNormalStrength, normalStrength)
        GLES30.glUniform1f(u.uMaterialMode, mode)
        GLES30.glUniform1f(u.uRoughness, rough)
        GLES30.glUniform1f(u.uMetallic, metal)
        GLES30.glUniform1f(u.uContactAO, ao)
        if (albedoTex != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, albedoTex)
        }
        if (normalTex != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, normalTex)
        }
    }

    private fun drawSkinned(u: SkinnedPbrUniforms, mesh: SkinnedGlMesh, r: Float, g: Float, b: Float) {
        GLES30.glUniform3f(u.uColor, r, g, b)
        mesh.draw()
    }

    private fun norm(v: Vec3): Vec3 {
        val l = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
        return if (l > 1e-5f) v * (1f / l) else Vec3(0f, 1f, 0f)
    }

    private fun dot(a: Vec3, b: Vec3) = a.x * b.x + a.y * b.y + a.z * b.z
    private fun cross(a: Vec3, b: Vec3) = Vec3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)
}
