package com.example.engine3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shared biomechanical Center-of-Mass (CoM) climbing posture solver used by BOTH
 * the live climbing renderer and the 360° Look-Dev Viewer.
 *
 * Enforces authentic climbing posture relative to wall geometry (hands vs feet depth in Z):
 * - **Überhang** (feet lie DEEPER in wall than hands -> handZ > footZ):
 *   Hips hang closer & lower beneath hands, shoulders relaxed down, ARMS STRAIGHT (~155°–170°)
 *   so the climber rests on the skeleton instead of wasting forearm strength!
 * - **Platte / Slab** (hands lie DEEPER in wall than feet -> handZ < footZ):
 *   CoM shifts actively forward/up directly OVER the footholds, torso hugs the slab,
 *   ARMS BENT (~68°–105°) in a compact balance & pressure frame!
 * - **Senkrecht** (neutral vertical face): balanced stance with subtle lateral hip shift
 *   over the loaded foot (flagging / outside-edge support).
 */
internal object ClimbingPostureSolver {

    enum class StancePreset(val labelDe: String) {
        OVERHANG("Überhang"),
        VERTICAL("Senkrecht"),
        SLAB("Platte")
    }

    data class LimbTargets(
        val handL: Vec3,
        val handR: Vec3,
        val footL: Vec3,
        val footR: Vec3,
        val handLWeight: Float = 1f,
        val handRWeight: Float = 1f,
        val footLWeight: Float = 1f,
        val footRWeight: Float = 1f
    )

    data class PostureResult(
        val stanceMode: StancePreset,
        val overhangFactor: Float,   // 0..1 (1 = full overhang, straight arms)
        val slabFactor: Float,       // 0..1 (1 = full slab, bent arms)
        val pelvis: Vec3,
        val chest: Vec3,
        val neckBase: Vec3,
        val head: Vec3,
        val shoulderL: Vec3,
        val shoulderR: Vec3,
        val elbowL: Vec3,
        val elbowR: Vec3,
        val handL: Vec3,
        val handR: Vec3,
        val hipL: Vec3,
        val hipR: Vec3,
        val kneeL: Vec3,
        val kneeR: Vec3,
        val footL: Vec3,
        val footR: Vec3,
        val spineDir: Vec3,
        val torsoRight: Vec3,
        val torsoFwd: Vec3,          // points strictly TOWARD the rock wall (-Z)
        val leftArmAngleDeg: Float,
        val rightArmAngleDeg: Float,
        val torsoPitchDeg: Float,
        val spineTiltZDeg: Float,
        val comWorld: Vec3,
        val slopeDeltaZ: Float,
        val activePowerLift: Float = 0f,
        val dynoExtension: Float = 0f
    )

    /**
     * Generates realistic 3D hand/foot target positions for the 360° Look-Dev Viewer presets
     * aligned strictly so the rock wall sits IN FRONT of the climber (-Z):
     * - OVERHANG: hands high and forward (+Z), feet deep under the roof (-Z) -> straight arms!
     * - VERTICAL: hands and feet share the same wall plane.
     * - SLAB (Platte/Unterhang): feet forward (+Z), hands lower & deeper (-Z) -> bent arms!
     */
    fun presetTargets(preset: StancePreset, heightScale: Float = 1.0f): LimbTargets {
        val h = heightScale
        return when (preset) {
            StancePreset.OVERHANG -> LimbTargets(
                handL = Vec3(-0.24f * h, 1.98f * h,  0.34f * h),
                handR = Vec3( 0.22f * h, 2.08f * h,  0.40f * h),
                footL = Vec3(-0.20f * h, 0.42f * h, -0.24f * h),
                footR = Vec3( 0.22f * h, 0.52f * h, -0.18f * h),
                footLWeight = 0.65f,
                footRWeight = 0.85f
            )
            StancePreset.VERTICAL -> LimbTargets(
                handL = Vec3(-0.26f * h, 1.72f * h, -0.02f * h),
                handR = Vec3( 0.28f * h, 1.84f * h, -0.02f * h),
                footL = Vec3(-0.18f * h, 0.22f * h, -0.02f * h),
                footR = Vec3( 0.20f * h, 0.36f * h, -0.02f * h),
                footLWeight = 0.8f,
                footRWeight = 1.0f
            )
            StancePreset.SLAB -> LimbTargets(
                handL = Vec3(-0.22f * h, 1.24f * h, -0.22f * h),
                handR = Vec3( 0.26f * h, 1.36f * h, -0.28f * h),
                footL = Vec3(-0.17f * h, 0.24f * h,  0.24f * h),
                footR = Vec3( 0.19f * h, 0.36f * h,  0.18f * h),
                footLWeight = 0.9f,
                footRWeight = 1.0f
            )
        }
    }

    /**
     * Solves full 3D climber body posture from hand & foot positions using real climbing CoM logic.
     * Coordinate convention: rock wall is on **-Z**, climber hangs/stands on **+Z**, facing **-Z**.
     *
     * @param strengthFactor Real character pull/push capability (0.2..1.35f). Higher strength lets
     *                       the climber pull hips higher & closer under holds; lower strength hangs longer.
     * @param flexibilityFactor Real flexibility skill (0..1f). Controls hip turnout / frog-knee opening.
     * @param energyFactor Current remaining muscle energy (0..1f). Tired climbers sag & drop CoM lower.
     * @param momentumVec Live pelvis velocity (Wish-Stick wind-up dip & dyno extension impulse!).
     */
    fun solve(
        targets: LimbTargets,
        heightScale: Float = 1.0f,
        hipWidthFactor: Float = 1.0f,
        shoulderWidthFactor: Float = 1.0f,
        fatigueSag: Float = 0f,
        isStandingNeutral: Boolean = false,
        strengthFactor: Float = 0.85f,
        flexibilityFactor: Float = 0.65f,
        energyFactor: Float = 1.0f,
        momentumVec: Vec2Like = Vec2Like(0f, 0f)
    ): PostureResult {
        val h = heightScale.coerceIn(0.65f, 1.15f)
        val upperArmLen = 0.29f * h
        val forearmLen = 0.26f * h
        val thighLen = 0.42f * h
        val calfLen = 0.41f * h
        val spineLen = 0.46f * h
        val halfShoulder = 0.170f * h * shoulderWidthFactor
        val halfHip = 0.105f * h * hipWidthFactor

        val clampedStrength = strengthFactor.coerceIn(0.20f, 1.40f)
        val clampedFlex = flexibilityFactor.coerceIn(0.0f, 1.0f)
        val clampedEnergy = energyFactor.coerceIn(0.0f, 1.0f)
        val effPower = (clampedStrength * (0.45f + 0.55f * clampedEnergy)).coerceIn(0.12f, 1.40f)

        val handWSum = (targets.handLWeight + targets.handRWeight).coerceAtLeast(0.01f)
        val footWSum = (targets.footLWeight + targets.footRWeight).coerceAtLeast(0.01f)
        val avgHand = (targets.handL * targets.handLWeight + targets.handR * targets.handRWeight) * (1f / handWSum)
        val avgFoot = (targets.footL * targets.footLWeight + targets.footR * targets.footRWeight) * (1f / footWSum)

        // Core climbing geometry metric:
        // slopeDeltaZ > 0 -> hands stick OUT relative to feet (feet deeper under wall) => ÜBERHANG!
        // slopeDeltaZ < 0 -> hands sit DEEPER back than feet (feet further forward) => PLATTE (SLAB)!
        val slopeDeltaZ = avgHand.z - avgFoot.z
        val overhangFactor = if (isStandingNeutral) 0f else ((slopeDeltaZ - 0.08f) / 0.44f).coerceIn(0f, 1f)
        val slabFactor = if (isStandingNeutral) 0f else ((-slopeDeltaZ - 0.06f) / 0.36f).coerceIn(0f, 1f)
        val stanceMode = when {
            overhangFactor >= 0.32f -> StancePreset.OVERHANG
            slabFactor >= 0.30f -> StancePreset.SLAB
            else -> StancePreset.VERTICAL
        }

        // Dynamic Wish-Stick momentum response:
        // - negative momentum.y -> pre-load squat/dip before dyno launch
        // - positive momentum.y -> explosive upward stretch & hip drive toward target hold
        val dynoUp = (momentumVec.y * (0.042f + 0.030f * effPower)).coerceIn(-0.11f, 0.14f)
        val dynoLat = (momentumVec.x * (0.038f + 0.024f * effPower)).coerceIn(-0.12f, 0.12f)
        val dynoExtension = (momentumVec.y / 2.2f).coerceIn(0f, 1f)
        val powerLift = ((effPower - 0.55f) * 0.085f * h).coerceIn(-0.04f * h, 0.075f * h)

        // Weighted lateral CoM shifts toward loaded foot + Wish-Stick lateral impulse
        val latTargetX = (avgFoot.x * 0.62f + avgHand.x * 0.38f) * (1f - overhangFactor * 0.12f) + dynoLat

        // Vertical pelvis placement:
        // - Overhang: hang low beneath hands so arms straighten (~155–170°); strength/energy limit pull-up height!
        // - Slab: hips stay lifted comfortably OVER footholds so hands stay compact with bent arms (~70–105°)!
        val handReachMax = (upperArmLen + forearmLen) * 0.99f
        val overhangPelvisY = avgHand.y - spineLen - handReachMax * (0.985f - 0.06f * (effPower - 0.6f).coerceIn(0f, 0.6f)) -
            fatigueSag * 0.075f * h + dynoUp * 0.85f
        val verticalPelvisY = (avgFoot.y + 0.72f * h + powerLift * 0.5f + dynoUp).coerceAtLeast(
            avgHand.y - spineLen - handReachMax * 0.80f
        )
        val slabPelvisY = avgFoot.y + 0.76f * h + powerLift * 0.35f + dynoUp * 0.6f
        val blendedPelvisY = verticalPelvisY * (1f - overhangFactor - slabFactor).coerceAtLeast(0f) +
            overhangPelvisY * overhangFactor +
            slabPelvisY * slabFactor

        // Clamp pelvis safely to realistic anatomical leg stretch (flexibility boosts high-step knee clearance)
        val legMaxY = avgFoot.y + (thighLen + calfLen) * (0.93f + dynoExtension * 0.03f)
        val legMinY = avgFoot.y + (0.34f - clampedFlex * 0.09f) * h
        val pelvisY = if (isStandingNeutral) avgFoot.y + 0.86f * h else blendedPelvisY.coerceIn(legMinY, legMaxY)

        // Depth (Z) placement of Center of Mass (strictly on the +Z side of the rock wall so body NEVER clips!):
        val wallMidZ = avgFoot.z * 0.52f + avgHand.z * 0.48f
        val overhangPelvisZ = avgHand.z * 0.56f + avgFoot.z * 0.44f + 0.25f * h + fatigueSag * 0.06f * h - dynoExtension * 0.05f * h
        val verticalPelvisZ = wallMidZ + 0.24f * h - (clampedFlex * 0.035f * h)
        val slabPelvisZ = avgFoot.z + 0.14f * h - (clampedFlex * 0.02f * h)
        val pelvisZ = if (isStandingNeutral) {
            wallMidZ + 0.22f * h
        } else {
            verticalPelvisZ * (1f - overhangFactor - slabFactor).coerceAtLeast(0f) +
                overhangPelvisZ * overhangFactor +
                slabPelvisZ * slabFactor
        }

        val pelvis = Vec3(latTargetX, pelvisY, pelvisZ)

        // Chest orientation & forward lean (tracks rock wall slope relative to pelvis):
        // - Overhang: torso hangs slightly AWAY from the wall (+Z) under steep high holds
        // - Slab: chest leans forward INTO the slab (-Z) shifting CoM over toes & bending elbows!
        val chestLeanZ = when {
            isStandingNeutral -> 0f
            overhangFactor > 0f -> overhangFactor * 0.075f * h
            slabFactor > 0f -> -slabFactor * 0.21f * h
            else -> -0.02f * h
        }
        val chestLatX = (avgHand.x - pelvis.x) * (0.28f + overhangFactor * 0.22f) + dynoLat * 0.45f
        val chestRaw = Vec3(
            pelvis.x + chestLatX,
            pelvis.y + spineLen,
            pelvis.z + chestLeanZ
        )
        val spineVec = chestRaw - pelvis
        val spineLenNow = spineVec.length().coerceAtLeast(1e-4f)
        val spineDir = spineVec * (1f / spineLenNow)
        val chest = pelvis + spineDir * spineLen

        // Subtle torso twist / shoulder tilt matching hand height difference
        val tiltRad = atan2(-spineDir.x, spineDir.y.coerceAtLeast(0.18f)).coerceIn(-0.34f, 0.34f)
        val shoulderTiltZ = ((targets.handR.y - targets.handL.y) * 0.18f).coerceIn(-0.18f, 0.18f)
        val rightRaw = Vec3(cos(tiltRad + shoulderTiltZ), sin(tiltRad + shoulderTiltZ), 0f)
        val torsoRight = normV(rightRaw)
        // Torso forward points STRICTLY INTO THE ROCK WALL (-Z in default climbing orientation)
        val torsoFwd = normV(crossV(torsoRight, spineDir)).let {
            if (it.z > 0f) it * -1f else it
        }

        // Rigid anatomical neck & head orientation: look UP toward holds on overhang, forward/slightly down on slab
        val neckBase = chest + spineDir * (0.048f * h)
        val headPitchShift = overhangFactor * -0.022f * h + slabFactor * 0.012f * h
        val head = neckBase + spineDir * (0.145f * h) + torsoFwd * headPitchShift

        // Shoulder sockets (relaxed lower on overhang hang, engaged on slab / pull-up)
        val shoulderDropY = overhangFactor * -0.015f * h + slabFactor * 0.012f * h + dynoExtension * 0.018f * h
        val shoulderL = chest - torsoRight * halfShoulder + Vec3(0f, shoulderDropY, 0f)
        val shoulderR = chest + torsoRight * halfShoulder + Vec3(0f, shoulderDropY, 0f)

        // Hip sockets
        val hipL = pelvis - torsoRight * halfHip - spineDir * (0.032f * h)
        val hipR = pelvis + torsoRight * halfHip - spineDir * (0.032f * h)

        // Arm IK pole vectors: elbows bend anatomically outward & BACK away from the rock wall (+Z)
        val elbowPoleSpread = 0.65f + slabFactor * 0.35f
        val elbowPoleBack = 0.56f + overhangFactor * 0.25f
        val elbowL = solveTwoBone(
            root = shoulderL,
            target = targets.handL,
            lenA = upperArmLen,
            lenB = forearmLen,
            poleHint = normV(Vec3(-elbowPoleSpread, -0.35f, elbowPoleBack)),
            maxExtRatio = if (overhangFactor > 0.25f) 0.992f else 0.965f
        )
        val elbowR = solveTwoBone(
            root = shoulderR,
            target = targets.handR,
            lenA = upperArmLen,
            lenB = forearmLen,
            poleHint = normV(Vec3(elbowPoleSpread, -0.35f, elbowPoleBack)),
            maxExtRatio = if (overhangFactor > 0.25f) 0.992f else 0.965f
        )

        // Leg IK pole vectors: human knees bend FORWARD toward the rock wall (-Z) and open outward scaled by flexibility!
        val kneeOut = 0.34f + clampedFlex * (0.30f + overhangFactor * 0.14f + slabFactor * 0.10f)
        val kneeL = solveTwoBone(
            root = hipL,
            target = targets.footL,
            lenA = thighLen,
            lenB = calfLen,
            poleHint = normV(Vec3(-kneeOut, 0f, -1.0f)),
            maxExtRatio = 0.975f
        )
        val kneeR = solveTwoBone(
            root = hipR,
            target = targets.footR,
            lenA = thighLen,
            lenB = calfLen,
            poleHint = normV(Vec3(kneeOut, 0f, -1.0f)),
            maxExtRatio = 0.975f
        )

        val leftArmAngle = jointAngleDeg(shoulderL, elbowL, targets.handL)
        val rightArmAngle = jointAngleDeg(shoulderR, elbowR, targets.handR)
        val pitchDeg = Math.toDegrees(atan2(spineDir.z.toDouble(), spineDir.y.coerceAtLeast(0.05f).toDouble())).toFloat()
        val comWorld = pelvis * 0.58f + chest * 0.30f + head * 0.12f

        return PostureResult(
            stanceMode = stanceMode,
            overhangFactor = overhangFactor,
            slabFactor = slabFactor,
            pelvis = pelvis,
            chest = chest,
            neckBase = neckBase,
            head = head,
            shoulderL = shoulderL,
            shoulderR = shoulderR,
            elbowL = elbowL,
            elbowR = elbowR,
            handL = targets.handL,
            handR = targets.handR,
            hipL = hipL,
            hipR = hipR,
            kneeL = kneeL,
            kneeR = kneeR,
            footL = targets.footL,
            footR = targets.footR,
            spineDir = spineDir,
            torsoRight = torsoRight,
            torsoFwd = torsoFwd,
            leftArmAngleDeg = leftArmAngle,
            rightArmAngleDeg = rightArmAngle,
            torsoPitchDeg = pitchDeg,
            spineTiltZDeg = Math.toDegrees(tiltRad.toDouble()).toFloat(),
            comWorld = comWorld,
            slopeDeltaZ = slopeDeltaZ,
            activePowerLift = powerLift + dynoUp,
            dynoExtension = dynoExtension
        )
    }

    /** Lightweight 2D momentum carrier avoiding unnecessary cross-package model coupling. */
    data class Vec2Like(val x: Float, val y: Float)

    /**
     * Exact analytical 3D two-bone IK solver with pole vector hint so elbows and knees
     * bend anatomically cleanly in overhangs, vertical faces, and slabs.
     */
    private fun solveTwoBone(
        root: Vec3,
        target: Vec3,
        lenA: Float,
        lenB: Float,
        poleHint: Vec3,
        maxExtRatio: Float = 0.975f
    ): Vec3 {
        val toTarget = target - root
        val rawDist = toTarget.length().coerceAtLeast(1e-4f)
        val minD = abs(lenA - lenB) + 0.04f
        val maxD = (lenA + lenB) * maxExtRatio
        val d = rawDist.coerceIn(minD, maxD)
        val dir = toTarget * (1f / rawDist)

        // Law of cosines for distance along root->target axis
        val cosA = ((lenA * lenA + d * d - lenB * lenB) / (2f * lenA * d)).coerceIn(-1f, 1f)
        val along = cosA * lenA
        val perpLen = sqrt((lenA * lenA - along * along).coerceAtLeast(0f))

        // Gram-Schmidt orthogonal pole direction
        var bendDir = poleHint - dir * dotV(poleHint, dir)
        val bendLen = bendDir.length()
        bendDir = if (bendLen > 1e-4f) {
            bendDir * (1f / bendLen)
        } else {
            val fallback = if (abs(dir.y) < 0.8f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
            normV(fallback - dir * dotV(fallback, dir))
        }
        return root + dir * along + bendDir * perpLen
    }

    private fun jointAngleDeg(a: Vec3, joint: Vec3, b: Vec3): Float {
        val v1 = normV(a - joint)
        val v2 = normV(b - joint)
        val d = dotV(v1, v2).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(d.toDouble())).toFloat()
    }

    private fun normV(v: Vec3): Vec3 {
        val l = v.length()
        return if (l > 1e-5f) v * (1f / l) else Vec3(0f, 1f, 0f)
    }

    private fun dotV(a: Vec3, b: Vec3): Float = a.x * b.x + a.y * b.y + a.z * b.z
    private fun crossV(a: Vec3, b: Vec3): Vec3 = Vec3(
        a.y * b.z - a.z * b.y,
        a.z * b.x - a.x * b.z,
        a.x * b.y - a.y * b.x
    )
}
