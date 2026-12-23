package com.example.engine

import com.example.engine3d.RockSurfaceField
import com.example.model.CalloutStyle
import com.example.model.CareerCatalog
import com.example.model.CharacterSkills
import com.example.model.ClimbPhase
import com.example.model.ClimbTrainingReport
import com.example.model.ClimbingEvent
import com.example.model.ClimbingRoute
import com.example.model.EnvironmentTheme
import com.example.model.FloatingCallout
import com.example.model.HeartRateZone
import com.example.model.HoldType
import com.example.model.LimbState
import com.example.model.LimbType
import com.example.model.LoweringMood
import com.example.model.MuscleFatigue
import com.example.model.MuscleGroup
import com.example.model.Particle
import com.example.model.ParticleKind
import com.example.model.PhysicsSnapshot
import com.example.model.QuickdrawBolt
import com.example.model.RockHold
import com.example.model.RopeClipState
import com.example.model.SkillType
import com.example.model.TrainingCategoryScore
import com.example.model.Vec2
import com.example.model.WallAngle
import com.example.model.solveTwoBoneIKWithPole
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Thread-safe hold-free 3D climbing physics engine:
 * - Anatomically accurate human joint limits & limb spans
 * - Real core tension ("Körperspannung") pulling hips tight to the rock face
 * - Dynamic climbing moves (fast flick / dyno impulse + leg drive)
 * - Manual interactive rope-to-quickdraw clipping ("Seil greifen -> Bogen/Haken zur Exe")
 * - Shake-out recovery ("Ausschütteln") with chalk dust bursts and temporary grip boost
 */
class ClimbingPhysicsEngine(
    initialRoute: ClimbingRoute,
    private val random: Random = Random(42)
) {
    private val lock = Any()

    private var route: ClimbingRoute = initialRoute
    @Volatile
    var rockSurface: RockSurfaceField = RockSurfaceField(initialRoute)
        private set

    private var phase: ClimbPhase = ClimbPhase.CLIMBING
    private var pelvis: Vec2 = Vec2(3.5f, 1.35f)
    private var pelvisVel: Vec2 = Vec2()
    private var torsoAngle: Float = 0f
    private var torsoAngularVel: Float = 0f
    private var coreTension: Float = 1.0f

    private val limbs: MutableMap<LimbType, LimbState> = mutableMapOf()
    private val clippedBolts: MutableSet<String> = mutableSetOf()
    private var ropeLength: Float = 2.0f
    private var ropeTension: Float = 0f
    private var fallCatchTimer: Float = 0f

    private var elapsedMs: Long = 0L
    private var falls: Int = 0
    private var maxHeightReached: Float = 0f
    private var cameraY: Float = 2.4f
    private var screenShake: Float = 0f

    private val particles: MutableList<Particle> = mutableListOf()
    private val callouts: MutableList<FloatingCallout> = mutableListOf()
    private var nextCalloutId: Long = 1L

    private val pendingEvents: MutableList<ClimbingEvent> = mutableListOf()
    private var dragLimb: LimbType? = null
    private val activeJoystickVectors: MutableMap<LimbType, Vec2> = mutableMapOf()
    private val dragTargetPositions: MutableMap<LimbType, Vec2> = mutableMapOf()
    private var lastJoystickVec: Vec2 = Vec2()
    private var lastImpulseMs: Long = 0L
    private var physicsAccum: Float = 0f

    // Interactive Checkpoint Rope-Clipping State
    private var holdingRopeLimb: LimbType? = null
    private var ropeTargetBolt: QuickdrawBolt? = null
    private var ropeGrabOrigin: Vec2 = Vec2()
    private var maxArcOffset: Float = 0f
    private var hadGateApproach: Boolean = false
    private var wrongSideWarningTimer: Float = 0f
    private var wrongSideBounceCooldown: Float = 0f
    private var metalTapCooldown: Float = 0f
    private val prevHandPos: MutableMap<LimbType, Vec2> = mutableMapOf()
    private val lastHandMoveTimeMs: MutableMap<LimbType, Long> = mutableMapOf()
    private val lastHandSwipeSpeed: MutableMap<LimbType, Float> = mutableMapOf()
    private var clipRopeTip: Vec2? = null
    private var gateOpenAngleDeg: Float = 0f
    private var gateTargetAngleDeg: Float = 0f
    private var ropeTouchingGate: Boolean = false
    private var pushedGateFromOutside: Boolean = false
    private var lastClipTipSideFromGate: Float = 1f
    private var clipSnapConfirmTimer: Float = 0f
    private var clippedSnapBoltId: String? = null
    private var clippedSnapBoltPos: Vec2? = null
    private var clippedSnapGateOnRight: Boolean = true
    private var ropeFlexX: Float = 0f
    private var ropeFlexY: Float = 0f
    private var ropeFlexVelX: Float = 0f
    private var ropeFlexVelY: Float = 0f
    private var lastRawClipApex: Vec2? = null
    private var binerSwingAngleDeg: Float = 0f
    private var binerSwingVelDeg: Float = 0f
    private var binerPitchDeg: Float = 0f
    private var binerPitchVelDeg: Float = 0f

    private var environmentTheme: EnvironmentTheme = EnvironmentTheme.OUTDOOR_CRAG
    private var hasRope: Boolean = true
    private var hasClippingUI: Boolean = true
    private var showClipTutorialOverlay: Boolean = false
    private var skills: CharacterSkills = CharacterSkills()
    private var strengthFactor: Float = 1.0f // 0.7f for female, 1.0f for male (hidden physics multiplier)
    private var baseBodyKg: Float = 60.0f
    private var heightScale: Float = 1.0f
    private var fellInWater: Boolean = false
    private var jumpAnimProgress: Float = 0f
    private var isTopRope: Boolean = false
    private var topHoldTimer: Float = 0f
    private var activeIndoorRouteId: String? = null
    private var isStandingOnGround: Boolean = false
    private var isHangingFromRope: Boolean = false
    private var hangBaseY: Float = 0f
    private var hasPlacedBraceFeet: Boolean = false
    private var wallSwingOffset: Float = 0f
    private var hangSwingPhase: Float = 0f

    // Post-route 3D Lowering ("Ablassen") sequence state
    private var loweringProgress: Float = 0f
    private var loweringMood: LoweringMood = LoweringMood.CALM_ROUTINE
    private var loweringStartPos: Vec2 = Vec2()
    private var loweringFromSummit: Boolean = true
    private var isFirstAscent: Boolean = false

    // Real-time spring-damper hair physics state
    private var hairSwayX: Float = 0f
    private var hairSwayY: Float = 0f
    private var hairVelX: Float = 0f
    private var hairVelY: Float = 0f
    private var hairBounce: Float = 0f
    private var prevPelvisVel: Vec2 = Vec2()

    // Real-time heart rate (puls) & adrenaline / post-fall 40s linear decay state
    private var heartRateBpm: Float = 76f
    private var adrenalineLevel: Float = 0f
    private var fearPenalty: Float = 0f     // linear-decaying post-fall intensity (0..1f over 40s)
    private var fallAdrenalineTimer: Float = 0f
    private var fallSeverityPeak: Float = 0f
    private var muscleForearmEnergy: Float = 100f
    private var muscleUpperArmEnergy: Float = 100f
    private var muscleThighEnergy: Float = 100f
    private var muscleCalfEnergy: Float = 100f
    private var muscleCoreEnergy: Float = 100f

    // Wind-up tracking for deliberate dynamic moves (dyno auto-release of blocking limb)
    private var windUpVec: Vec2 = Vec2()
    private var windUpMs: Long = 0L
    private var lastDynoPopMs: Long = 0L

    // Real-time training session evaluation counters
    private var trainTotalMoves: Int = 0
    private var trainCleanMoves: Int = 0
    private var trainCleanStreak: Int = 0
    private var trainMaxCleanStreak: Int = 0
    private var trainSlipsCount: Int = 0
    private var trainDynamicMoves: Int = 0
    private var trainShakeOuts: Int = 0
    private var trainBoltsClipped: Int = 0
    private var trainActiveSeconds: Float = 0f
    private var trainEffortScoreSum: Float = 0f
    private var trainLowStaminaSeconds: Float = 0f
    private var trainSteepSeconds: Float = 0f
    private var trainCourageSeconds: Float = 0f
    private var trainMaxRunoutMeters: Float = 0f
    private var trainStretchSeconds: Float = 0f
    private var trainMaxStretchRatio: Float = 0f
    private var trainHighStepSeconds: Float = 0f
    private var trainHrSum: Float = 0f
    private var trainHrTicks: Int = 0
    private var trainLowHrSeconds: Float = 0f
    private var trainOptimalHrSeconds: Float = 0f
    private var trainHighHrSeconds: Float = 0f
    private var trainBalanceSeconds: Float = 0f
    private var trainSmallHoldLoad: Float = 0f
    private var trainSmallFootSeconds: Float = 0f
    private var trainOverhangLipSeconds: Float = 0f
    private var trainLoadForearm: Float = 0f
    private var trainLoadUpperArm: Float = 0f
    private var trainLoadThigh: Float = 0f
    private var trainLoadCalf: Float = 0f
    private var trainLoadCore: Float = 0f
    private var trainCalmAfterFallSeconds: Float = 0f
    private var hadHardFall: Boolean = false
    private var trainPeakHeightAtFall: Float = 0f
    private var overcameFallCrux: Boolean = false

    companion object {
        // Rigid human climbing proportions (~1.78m athlete) — MAX_*_REACH is strictly <= bone sum!
        const val TORSO_LENGTH = 0.50f
        const val SHOULDER_HALF_WIDTH = 0.20f
        const val HIP_HALF_WIDTH = 0.125f
        const val ARM_UPPER_LEN = 0.30f
        const val ARM_LOWER_LEN = 0.27f
        const val LEG_UPPER_LEN = 0.43f
        const val LEG_LOWER_LEN = 0.40f
        const val MAX_HAND_REACH = 0.56f // realistic climb reach matching rendered arms
        const val MAX_FOOT_REACH = 0.82f // realistic leg reach matching rendered legs
        const val GRAVITY = 9.2f
        const val SHAKE_BOOST_DURATION = 4.2f
        const val CLIP_INTERACT_RADIUS = 0.72f
        const val CLIP_SPAN = 0.36f
        const val ROPE_LOOP_HEIGHT = 0.145f
        const val MIN_ROPE_GRAB_SPEED = 0.72f
        const val GROUND_FLOOR_Y = 0.04f
        const val FIXED_DT = 1f / 120f
    }

    init {
        reset(initialRoute)
    }

    fun reset(
        newRoute: ClimbingRoute = route,
        existingSurface: RockSurfaceField? = null,
        environment: EnvironmentTheme = EnvironmentTheme.OUTDOOR_CRAG,
        hasRope: Boolean = this.hasRope,
        hasClippingUI: Boolean = this.hasClippingUI,
        showClipTutorialOverlay: Boolean = this.showClipTutorialOverlay,
        skills: CharacterSkills = this.skills,
        heightScale: Float = this.heightScale,
        isTopRope: Boolean = this.isTopRope,
        activeIndoorRouteId: String? = null,
        startOnGround: Boolean = !isTopRope,
        strengthFactor: Float = this.strengthFactor,
        baseBodyKg: Float = this.baseBodyKg,
        isFirstAscent: Boolean = false
    ) = synchronized(lock) {
        val routeChanged = newRoute.id != route.id
        route = newRoute
        environmentTheme = environment
        this.hasRope = hasRope
        this.hasClippingUI = hasClippingUI
        this.showClipTutorialOverlay = showClipTutorialOverlay
        this.skills = skills
        this.strengthFactor = strengthFactor.coerceIn(0.5f, 1.2f)
        this.baseBodyKg = baseBodyKg.coerceIn(36f, 100f)
        this.heightScale = heightScale.coerceIn(0.85f, 1.16f)
        this.isTopRope = isTopRope
        this.topHoldTimer = 0f
        this.activeIndoorRouteId = activeIndoorRouteId
        this.isFirstAscent = isFirstAscent
        loweringProgress = 0f
        loweringMood = LoweringMood.CALM_ROUTINE
        loweringFromSummit = true
        hairSwayX = 0f; hairSwayY = 0f; hairVelX = 0f; hairVelY = 0f; hairBounce = 0f
        prevPelvisVel = Vec2()
        rockSurface = when {
            existingSurface != null -> existingSurface
            routeChanged -> RockSurfaceField(newRoute)
            else -> rockSurface
        }
        phase = ClimbPhase.CLIMBING
        clippedBolts.clear()
        particles.clear()
        callouts.clear()
        pendingEvents.clear()
        activeJoystickVectors.clear()
        dragTargetPositions.clear()
        physicsAccum = 0f
        dragLimb = null
        holdingRopeLimb = null
        ropeTargetBolt = null
        maxArcOffset = 0f
        hadGateApproach = false
        wrongSideWarningTimer = 0f
        wrongSideBounceCooldown = 0f
        metalTapCooldown = 0f
        prevHandPos.clear()
        lastHandMoveTimeMs.clear()
        lastHandSwipeSpeed.clear()
        clipRopeTip = null
        gateOpenAngleDeg = 0f
        gateTargetAngleDeg = 0f
        ropeTouchingGate = false
        pushedGateFromOutside = false
        lastClipTipSideFromGate = 1f
        clipSnapConfirmTimer = 0f
        clippedSnapBoltId = null
        clippedSnapBoltPos = null
        ropeFlexX = 0f
        ropeFlexY = 0f
        ropeFlexVelX = 0f
        ropeFlexVelY = 0f
        lastRawClipApex = null
        elapsedMs = 0L
        falls = 0
        screenShake = 0f
        ropeTension = 0f
        coreTension = 1.0f
        fallCatchTimer = 0f
        fellInWater = false
        jumpAnimProgress = 0f
        topHoldTimer = 0f
        torsoAngle = 0f
        torsoAngularVel = 0f
        pelvisVel = Vec2()
        isHangingFromRope = false
        hangBaseY = 0f
        hasPlacedBraceFeet = false
        wallSwingOffset = 0f
        hangSwingPhase = 0f
        heartRateBpm = 76f
        adrenalineLevel = 0f
        fearPenalty = 0f
        fallAdrenalineTimer = 0f
        fallSeverityPeak = 0f
        muscleForearmEnergy = 100f
        muscleUpperArmEnergy = 100f
        muscleThighEnergy = 100f
        muscleCalfEnergy = 100f
        muscleCoreEnergy = 100f
        windUpVec = Vec2()
        windUpMs = 0L
        lastDynoPopMs = 0L
        trainTotalMoves = 0
        trainCleanMoves = 0
        trainCleanStreak = 0
        trainMaxCleanStreak = 0
        trainSlipsCount = 0
        trainDynamicMoves = 0
        trainShakeOuts = 0
        trainBoltsClipped = 0
        trainActiveSeconds = 0f
        trainEffortScoreSum = 0f
        trainLowStaminaSeconds = 0f
        trainSteepSeconds = 0f
        trainCourageSeconds = 0f
        trainMaxRunoutMeters = 0f
        trainStretchSeconds = 0f
        trainMaxStretchRatio = 0f
        trainHighStepSeconds = 0f
        trainHrSum = 0f
        trainHrTicks = 0
        trainLowHrSeconds = 0f
        trainOptimalHrSeconds = 0f
        trainHighHrSeconds = 0f
        trainBalanceSeconds = 0f
        trainSmallHoldLoad = 0f
        trainSmallFootSeconds = 0f
        trainOverhangLipSeconds = 0f
        trainLoadForearm = 0f
        trainLoadUpperArm = 0f
        trainLoadThigh = 0f
        trainLoadCalf = 0f
        trainLoadCore = 0f
        trainCalmAfterFallSeconds = 0f
        hadHardFall = false
        trainPeakHeightAtFall = 0f
        overcameFallCrux = false

        val hs = this.heightScale
        limbs.clear()
        if (startOnGround) {
            isStandingOnGround = true
            val laneX = route.laneCenterX.coerceIn(0.85f, route.widthMeters - 0.85f)
            pelvis = Vec2(laneX, 0.94f * hs)
            val shoulderY = pelvis.y + TORSO_LENGTH * hs
            val lfPos = Vec2(laneX - 0.14f * hs, GROUND_FLOOR_Y)
            val rfPos = Vec2(laneX + 0.14f * hs, GROUND_FLOOR_Y)
            val lhPos = Vec2(laneX - 0.24f * hs, (shoulderY - 0.72f * hs).coerceAtLeast(0.42f))
            val rhPos = Vec2(laneX + 0.24f * hs, (shoulderY - 0.72f * hs).coerceAtLeast(0.42f))

            maxHeightReached = pelvis.y + TORSO_LENGTH * hs
            cameraY = (pelvis.y + 0.68f).coerceAtLeast(1.45f)
            ropeLength = 1.4f

            limbs[LimbType.LEFT_HAND] = initialLimb(LimbType.LEFT_HAND, clampToAnatomy(LimbType.LEFT_HAND, lhPos))
                .copy(attachedHoldId = null, isSmearing = false, gripQuality = 0f)
            limbs[LimbType.RIGHT_HAND] = initialLimb(LimbType.RIGHT_HAND, clampToAnatomy(LimbType.RIGHT_HAND, rhPos))
                .copy(attachedHoldId = null, isSmearing = false, gripQuality = 0f)
            limbs[LimbType.LEFT_FOOT] = initialLimb(LimbType.LEFT_FOOT, clampToAnatomy(LimbType.LEFT_FOOT, lfPos))
                .copy(attachedHoldId = "ground", isSmearing = false, gripQuality = 1f)
            limbs[LimbType.RIGHT_FOOT] = initialLimb(LimbType.RIGHT_FOOT, clampToAnatomy(LimbType.RIGHT_FOOT, rfPos))
                .copy(attachedHoldId = "ground", isSmearing = false, gripQuality = 1f)
        } else {
            isStandingOnGround = false
            val startHolds = route.holds.filter { it.isStart }.ifEmpty { route.holds.sortedBy { it.y }.take(4) }
            val sortedByY = startHolds.sortedBy { it.y }
            val lowerPair = sortedByY.take(2).sortedBy { it.x }
            val upperPair = sortedByY.drop(2).take(2).sortedBy { it.x }

            val lfPos = findHold(route.startLeftFoot)?.position ?: lowerPair.firstOrNull()?.position ?: Vec2(route.laneCenterX - 0.34f, 0.60f)
            val rfPos = findHold(route.startRightFoot)?.position ?: lowerPair.lastOrNull()?.position ?: Vec2(route.laneCenterX + 0.34f, 0.64f)
            val lhPos = findHold(route.startLeftHand)?.position ?: upperPair.firstOrNull()?.position ?: Vec2(route.laneCenterX - 0.46f, 1.85f)
            val rhPos = findHold(route.startRightHand)?.position ?: upperPair.lastOrNull()?.position ?: Vec2(route.laneCenterX + 0.46f, 1.89f)

            val avgFootY = (lfPos.y + rfPos.y) * 0.5f
            val avgHandY = (lhPos.y + rhPos.y) * 0.5f
            val avgX = (lhPos.x + rhPos.x + lfPos.x + rfPos.x) * 0.25f
            pelvis = Vec2(avgX.coerceIn(0.65f, route.widthMeters - 0.65f), (avgFootY + 0.72f).coerceAtMost(avgHandY - 0.52f))
            maxHeightReached = pelvis.y + TORSO_LENGTH * hs
            cameraY = pelvis.y + 0.65f
            ropeLength = pelvis.y + 0.6f

            limbs[LimbType.LEFT_HAND] = initialLimb(LimbType.LEFT_HAND, clampToAnatomy(LimbType.LEFT_HAND, lhPos))
            limbs[LimbType.RIGHT_HAND] = initialLimb(LimbType.RIGHT_HAND, clampToAnatomy(LimbType.RIGHT_HAND, rhPos))
            limbs[LimbType.LEFT_FOOT] = initialLimb(LimbType.LEFT_FOOT, clampToAnatomy(LimbType.LEFT_FOOT, lfPos))
            limbs[LimbType.RIGHT_FOOT] = initialLimb(LimbType.RIGHT_FOOT, clampToAnatomy(LimbType.RIGHT_FOOT, rfPos))
        }

        recomputeKinematics()
    }

    /**
     * Resumes climbing directly FROM the hanging position in the rope (no teleporting above the bolt!).
     * On steep overhangs where the climber hangs beyond arm reach, an automatic pendulum swing brings
     * the climber back toward the rock so they can reach and grab holds again.
     */
    fun resumeFromLastBolt() = synchronized(lock) {
        val lastBolt = highestClippedBolt()
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        phase = ClimbPhase.CLIMBING
        pelvisVel = Vec2()
        torsoAngle = 0f
        torsoAngularVel = 0f
        coreTension = 0.48f
        fallCatchTimer = 0f
        dragLimb = null
        holdingRopeLimb = null
        ropeTargetBolt = null
        clipRopeTip = null
        activeJoystickVectors.clear()
        dragTargetPositions.clear()
        isStandingOnGround = false

        if (lastBolt == null) {
            // Fell without any clipped bolt: back on the solid ground ready to climb again
            isStandingOnGround = true
            isHangingFromRope = false
            hasPlacedBraceFeet = false
            wallSwingOffset = 0f
            ropeTension = 0f
            val laneX = route.laneCenterX.coerceIn(0.85f, route.widthMeters - 0.85f)
            pelvis = Vec2(laneX, 0.94f * hs)
            val shoulderY = pelvis.y + TORSO_LENGTH * hs
            limbs[LimbType.LEFT_HAND] = initialLimb(LimbType.LEFT_HAND, Vec2(laneX - 0.24f * hs, (shoulderY - 0.72f * hs).coerceAtLeast(0.42f)))
                .copy(attachedHoldId = null, isSmearing = false, stamina = 92f)
            limbs[LimbType.RIGHT_HAND] = initialLimb(LimbType.RIGHT_HAND, Vec2(laneX + 0.24f * hs, (shoulderY - 0.72f * hs).coerceAtLeast(0.42f)))
                .copy(attachedHoldId = null, isSmearing = false, stamina = 92f)
            limbs[LimbType.LEFT_FOOT] = initialLimb(LimbType.LEFT_FOOT, Vec2(laneX - 0.14f * hs, GROUND_FLOOR_Y))
                .copy(attachedHoldId = "ground", isSmearing = false, stamina = 96f)
            limbs[LimbType.RIGHT_FOOT] = initialLimb(LimbType.RIGHT_FOOT, Vec2(laneX + 0.14f * hs, GROUND_FLOOR_Y))
                .copy(attachedHoldId = "ground", isSmearing = false, stamina = 96f)
            recomputeKinematics()
            addCallout("Wieder am Boden — greif an die Wand", pelvis + Vec2(0f, 0.9f), CalloutStyle.POSITIVE)
            return@synchronized
        }

        // Keep climber hanging right where the rope caught them, supported by the rope with feet braced shoulder-width!
        val hangY = pelvis.y.coerceIn(0.88f, (lastBolt.y - 0.35f).coerceAtLeast(0.88f))
        pelvis = Vec2(lastBolt.x, hangY)
        hangBaseY = hangY
        isHangingFromRope = true
        ropeTension = 0.82f
        val zone = route.zoneAt(hangY)
        val overhangGap = when (zone.angle) {
            WallAngle.ROOF -> zone.overhangDepth * 1.15f + 0.45f
            WallAngle.OVERHANG -> zone.overhangDepth * 0.92f + 0.28f
            WallAngle.STEEP -> zone.overhangDepth * 0.45f + 0.10f
            else -> 0.12f
        }
        wallSwingOffset = overhangGap
        hangSwingPhase = 0f

        for (type in LimbType.entries) {
            val restOffset = if (type.isHand) {
                Vec2(if (type.isLeft) -0.22f else 0.22f, -0.20f)
            } else {
                // Shoulder-width braced legs resting naturally against the wall
                Vec2(if (type.isLeft) -0.18f else 0.18f, -0.60f)
            }
            val pos = clampToAnatomy(type, anchorFor(type) + restOffset)
            limbs[type] = initialLimb(type, pos).copy(
                attachedHoldId = if (!type.isHand && overhangGap <= 0.46f) "wall_brace" else null,
                isSmearing = !type.isHand && overhangGap <= 0.46f,
                stamina = if (type.isHand) 84f else 92f,
                loadShare = if (!type.isHand) 0.04f else 0.02f
            )
        }
        hasPlacedBraceFeet = overhangGap <= 0.46f

        recomputeKinematics()
        val msg = if (overhangGap > 0.45f) "Hängt frei — schwingt zur Wand!" else "Im Seil — greif ruhig weiter"
        addCallout(msg, pelvis + Vec2(0f, 0.72f), CalloutStyle.POSITIVE)
    }

    private fun placeWallBraceFeet(hs: Float) {
        val shoulderHalf = (SHOULDER_HALF_WIDTH * 0.95f * hs).coerceAtLeast(0.15f)
        for (foot in listOf(LimbType.LEFT_FOOT, LimbType.RIGHT_FOOT)) {
            val s = limbs[foot] ?: continue
            if (s.isDragging) continue
            val side = if (foot.isLeft) -1f else 1f
            val footTarget = Vec2(
                (pelvis.x + side * shoulderHalf).coerceIn(0.45f, route.widthMeters - 0.45f),
                (pelvis.y - 0.62f * hs).coerceAtLeast(GROUND_FLOOR_Y)
            )
            val clamped = clampToAnatomy(foot, footTarget)
            limbs[foot] = s.copy(
                position = s.position.lerp(clamped, 0.65f),
                attachedHoldId = "wall_brace",
                isSmearing = true,
                gripQuality = 0.72f,
                isShaking = false,
                shakeTimer = 0f,
                loadShare = 0.04f
            )
        }
        hasPlacedBraceFeet = true
    }

    /**
     * Enforces realistic human joint limits so limbs never cross through the torso, hyperextend,
     * or bend into unnatural pretzel poses!
     */
    private fun clampToAnatomy(type: LimbType, target: Vec2, isClippingHand: Boolean = false): Vec2 {
        val anchor = anchorFor(type)
        val dx = target.x - anchor.x
        val dy = target.y - anchor.y

        val flexNorm = (skills.gelenkigkeit / 100f).coerceIn(0f, 1f)
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val rigidArmLen = (ARM_UPPER_LEN + ARM_LOWER_LEN) * 0.985f * hs
        val rigidLegLen = (LEG_UPPER_LEN + LEG_LOWER_LEN) * 0.985f * hs

        val clampedDx: Float
        val clampedDy: Float
        val maxReach: Float
        if (type.isHand) {
            // Natural shoulder reach; in Klipp-Modus the climber leans torso & shoulder cleanly toward the gate
            val reachMult = if (isClippingHand) 1.24f else 1.0f
            val armSpan = rigidArmLen * reachMult
            val crossReach = if (isClippingHand) {
                (0.48f + flexNorm * 0.14f) * hs
            } else {
                (0.14f + flexNorm * 0.20f) * hs
            }
            clampedDx = (if (type.isLeft) dx.coerceIn(-armSpan, crossReach) else dx.coerceIn(-crossReach, armSpan))
            clampedDy = dy.coerceIn((-0.68f - flexNorm * 0.06f) * hs, armSpan)
            maxReach = armSpan
        } else {
            // Realistic hip abduction & knee bend (no extreme rubber splits or inhuman high-steps!)
            val spreadScale = 0.32f + flexNorm * 0.42f
            val maxHighStep = (-0.26f + flexNorm * 0.46f) * hs
            val legCross = (0.04f + flexNorm * 0.10f) * hs
            clampedDx = if (type.isLeft) {
                dx.coerceIn(-rigidLegLen * spreadScale, legCross)
            } else {
                dx.coerceIn(-legCross, rigidLegLen * spreadScale)
            }
            clampedDy = dy.coerceIn(-rigidLegLen, maxHighStep)
            maxReach = rigidLegLen
        }

        val vec = Vec2(clampedDx, clampedDy).clampedLength(maxReach)
        val minY = if (type.isHand) 0.25f else GROUND_FLOOR_Y
        return Vec2(
            (anchor.x + vec.x).coerceIn(0.45f, route.widthMeters - 0.45f),
            (anchor.y + vec.y).coerceIn(minY, route.heightMeters - 0.22f)
        )
    }

    private fun initialLimb(type: LimbType, pos: Vec2): LimbState {
        val sample = rockSurface.sampleSurface(pos.x, pos.y)
        return LimbState(
            type = type,
            position = pos,
            restOffset = Vec2(if (type.isLeft) -0.38f else 0.38f, if (type.isHand) 0.56f else -0.68f),
            attachedHoldId = "surface",
            isSmearing = false,
            stamina = 100f,
            gripQuality = sample.grip
        )
    }

    private fun findHold(id: String?): RockHold? =
        if (id == null) null else route.holds.firstOrNull { it.id == id }

    private fun shoulderPos(isLeft: Boolean): Vec2 {
        val side = if (isLeft) -1f else 1f
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val chest = chestPos()
        val rightDir = Vec2(cos(torsoAngle), sin(torsoAngle))
        return chest + rightDir * (SHOULDER_HALF_WIDTH * hs * side)
    }

    private fun hipPos(isLeft: Boolean): Vec2 {
        val side = if (isLeft) -1f else 1f
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val rightDir = Vec2(cos(torsoAngle), sin(torsoAngle))
        return pelvis + rightDir * (HIP_HALF_WIDTH * hs * side)
    }

    private fun chestPos(): Vec2 {
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val up = Vec2(-sin(torsoAngle), cos(torsoAngle))
        return pelvis + up * (TORSO_LENGTH * hs)
    }

    private fun headPos(): Vec2 {
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val up = Vec2(-sin(torsoAngle), cos(torsoAngle))
        return pelvis + up * ((TORSO_LENGTH + 0.25f) * hs)
    }

    private fun highestClippedBolt() = route.bolts
        .filter { !it.isAnchor && it.id in clippedBolts }
        .maxByOrNull { it.y }

    private fun findNearbyUnclippedBolt(): QuickdrawBolt? {
        val chest = chestPos()
        val locked = ropeTargetBolt
        if (holdingRopeLimb != null && locked != null && locked.id !in clippedBolts) {
            if (locked.position.distanceTo(chest) <= 1.95f) return locked
        }
        val maxArmReach = (ARM_UPPER_LEN + ARM_LOWER_LEN) * heightScale.coerceIn(0.58f, 1.14f)
        val keepWindow = holdingRopeLimb != null || limbs.values.any { it.type.isHand && it.isDragging }
        val gateLimit = maxArmReach + if (keepWindow) 0.14f else 0.06f
        val boltLimit = CLIP_INTERACT_RADIUS + if (keepWindow) 0.12f else 0f
        return route.bolts
            .filter { it.id !in clippedBolts }
            .filter {
                val gatePos = if (it.isAnchor) Vec2(it.x, it.y - 0.18f) else Vec2(it.x, it.y - 0.226f)
                gatePos.distanceTo(chest) <= gateLimit &&
                    it.position.distanceTo(chest) <= boltLimit
            }
            .minByOrNull { it.position.distanceTo(chest) }
    }

    private fun anchorFor(type: LimbType): Vec2 =
        if (type.isHand) shoulderPos(type.isLeft) else hipPos(type.isLeft)

    private fun quickdrawGateOnRight(bolt: QuickdrawBolt): Boolean =
        (bolt.id.hashCode() and 1) == 0

    /**
     * Newton's 3rd law load vector exerted BY the limb ONTO the rock surface:
     * - Hanging straight down -> pure (0, -1, -0.18), rewarding horizontal ledges (normal = +Y).
     * - Leaning far left/right relative to the hold -> force turns lateral, unlocking vertical sidepulls!
     */
    private fun computeLimbForceOnRockDir(pos: Vec2, isHand: Boolean): com.example.engine3d.Vec3 {
        val centerOfMass = pelvis * 0.65f + chestPos() * 0.35f
        val lat = (centerOfMass.x - pos.x) * 1.18f
        val vert = if (isHand) -1.0f else -1.15f
        return com.example.engine3d.Vec3(lat, vert, -0.16f).normalized()
    }

    private fun distancePointToSegment(p: Vec2, a: Vec2, b: Vec2): Float {
        val ab = b - a
        val len2 = ab.x * ab.x + ab.y * ab.y
        if (len2 < 1e-6f) return p.distanceTo(a)
        val t = (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / len2).coerceIn(0f, 1f)
        val proj = Vec2(a.x + ab.x * t, a.y + ab.y * t)
        return p.distanceTo(proj)
    }

    private fun segmentsIntersect(p1: Vec2, p2: Vec2, q1: Vec2, q2: Vec2): Boolean {
        fun orient(a: Vec2, b: Vec2, c: Vec2): Float =
            (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
        val o1 = orient(p1, p2, q1)
        val o2 = orient(p1, p2, q2)
        val o3 = orient(q1, q2, p1)
        val o4 = orient(q1, q2, p2)
        return (o1 * o2 <= 0f) && (o3 * o4 <= 0f)
    }

    private fun computeSupportingStamina(excludingLimb: LimbType?): Float {
        val others = limbs.values.filter { it.type != excludingLimb }
        return if (others.isEmpty()) 100f else others.map { it.stamina }.average().toFloat()
    }

    private fun computeClipTremorFactor(excludingLimb: LimbType?): Float {
        // Clipping tremor is driven directly by hidden adrenaline + forearm fatigue (user spec!)
        val forearmFatigue = ((100f - muscleForearmEnergy) / 80f).coerceIn(0f, 1f)
        val limbStam = computeSupportingStamina(excludingLimb)
        val armFatigue = ((100f - limbStam) / 85f).coerceIn(0f, 1f)
        val combinedFatigue = maxOf(forearmFatigue, armFatigue * 0.85f)
        return (combinedFatigue * 0.62f + adrenalineLevel * 0.56f).coerceIn(0f, 1f)
    }

    private fun currentHrZone(): HeartRateZone = when {
        heartRateBpm < 118f -> HeartRateZone.LOW
        heartRateBpm <= 164f -> HeartRateZone.OPTIMAL
        else -> HeartRateZone.HIGH
    }

    fun cancelRopeClip() = synchronized(lock) {
        val hl = holdingRopeLimb ?: return@synchronized
        holdingRopeLimb = null
        ropeTargetBolt = null
        clipRopeTip = null
        gateOpenAngleDeg = 0f
        gateTargetAngleDeg = 0f
        ropeTouchingGate = false
        pushedGateFromOutside = false
        ropeFlexX = 0f
        ropeFlexY = 0f
        ropeFlexVelX = 0f
        ropeFlexVelY = 0f
        lastRawClipApex = null
        binerSwingAngleDeg = 0f
        binerSwingVelDeg = 0f
        binerPitchDeg = 0f
        binerPitchVelDeg = 0f
        maxArcOffset = 0f
        hadGateApproach = false
        wrongSideWarningTimer = 0f
        dragTargetPositions.remove(hl)
        limbs[hl]?.let { cur ->
            limbs[hl] = cur.copy(isDragging = false)
        }
        addCallout("Seil losgelassen", pelvis + Vec2(0f, 0.5f), CalloutStyle.WARNING)
    }

    private fun stagedClipHandPos(handType: LimbType, bolt: QuickdrawBolt): Vec2 {
        val gateSign = if (quickdrawGateOnRight(bolt)) 1f else -1f
        // Start cleanly outside the gate side and slightly below the compact lower bent-gate carabiner
        val outsideBelowExe = Vec2(bolt.x + gateSign * 0.135f, bolt.y - 0.226f - 0.22f)
        return clampToAnatomy(handType, outsideBelowExe, isClippingHand = true)
    }

    /**
     * Explicit grab-rope action (used by the diagonal blue-marker swipe gesture & tests).
     */
    fun triggerGrabRope(preferredLimb: LimbType? = null) = synchronized(lock) {
        if (phase != ClimbPhase.CLIMBING || !hasClippingUI || !hasRope) return@synchronized
        val targetBolt = findNearbyUnclippedBolt() ?: return@synchronized
        val limb = when {
            preferredLimb != null && preferredLimb.isHand -> preferredLimb
            dragLimb != null && dragLimb!!.isHand -> dragLimb!!
            else -> if (targetBolt.x <= pelvis.x) LimbType.LEFT_HAND else LimbType.RIGHT_HAND
        }
        if (holdingRopeLimb == limb) return@synchronized
        val current = limbs[limb] ?: return@synchronized
        val stagedPos = stagedClipHandPos(limb, targetBolt)
        val gateSign = if (quickdrawGateOnRight(targetBolt)) 1f else -1f
        holdingRopeLimb = limb
        ropeTargetBolt = targetBolt
        ropeGrabOrigin = stagedPos
        val initialTip = stagedPos + Vec2(0f, ROPE_LOOP_HEIGHT)
        clipRopeTip = initialTip
        lastRawClipApex = initialTip
        gateOpenAngleDeg = 0f
        gateTargetAngleDeg = 0f
        ropeTouchingGate = false
        pushedGateFromOutside = false
        lastClipTipSideFromGate = gateSign
        clipSnapConfirmTimer = 0f
        clippedSnapBoltId = null
        clippedSnapBoltPos = null
        ropeFlexX = 0f
        ropeFlexY = 0f
        ropeFlexVelX = 0f
        ropeFlexVelY = 0f
        binerSwingAngleDeg = 0f
        binerSwingVelDeg = 0f
        binerPitchDeg = 0f
        binerPitchVelDeg = 0f
        maxArcOffset = 0f
        hadGateApproach = false
        wrongSideWarningTimer = 0f
        wrongSideBounceCooldown = 0f
        dragTargetPositions[limb] = stagedPos
        val gateSide = if (gateSign > 0f) "RECHTS" else "LINKS"
        limbs[limb] = current.copy(position = stagedPos, attachedHoldId = null, isSmearing = false, isDragging = true)
        addCallout("Schlaufe von außen gegen Schnapper ($gateSide)!", targetBolt.position + Vec2(0f, 0.20f), CalloutStyle.GOLD)
        pendingEvents += ClimbingEvent.HoldReleased(limb)
    }

    fun onJoystickDragStart(type: LimbType) = synchronized(lock) {
        if (phase != ClimbPhase.CLIMBING) return@synchronized
        val current = limbs[type] ?: return@synchronized
        val wasAttached = current.isAttached
        dragLimb = type
        activeJoystickVectors[type] = Vec2()
        dragTargetPositions[type] = current.position
        lastJoystickVec = Vec2()
        if (type.isHand) {
            prevHandPos[type] = current.position
            lastHandMoveTimeMs[type] = elapsedMs
            lastHandSwipeSpeed[type] = 0f
        }
        limbs[type] = current.copy(
            isDragging = true,
            isShaking = false,
            shakeTimer = 0f,
            attachedHoldId = null,
            isSmearing = false,
            candidateHoldId = null
        )
        if (wasAttached) {
            spawnChalkBurst(current.position, 4, 0.65f)
            pendingEvents += ClimbingEvent.HoldReleased(type)
        }
    }

    fun onJoystickDrag(type: LimbType, normalizedVector: Vec2) = synchronized(lock) {
        if (phase != ClimbPhase.CLIMBING) return@synchronized
        val current = limbs[type] ?: return@synchronized
        val clamped = normalizedVector.clampedLength(1f)
        val deltaVec = clamped - lastJoystickVec
        lastJoystickVec = clamped
        activeJoystickVectors[type] = clamped

        // Track deliberate wind-up (pulling opposite/down before flicking up/sideways)
        val flickSpeed = deltaVec.length()
        if (clamped.length() > 0.30f && flickSpeed < 0.24f) {
            windUpVec = clamped
            windUpMs = elapsedMs
        }
        val hsNow = heightScale.coerceIn(0.58f, 1.14f)
        val weightLoad = skills.weightLoadFactorFor(baseBodyKg, hsNow)
        val hrDragSlowdown = if (heartRateBpm > 166f) 0.80f else 1.0f

        // Dynamic climbing move powered by UPPER ARM / LEG muscles relative to body weight (kg)
        if (flickSpeed > 0.42f && elapsedMs - lastImpulseMs > 380L) {
            val attachedFeetCount = limbs.values.count { !it.type.isHand && it.isAttached }
            val fallStrengthMult = 1f + fearPenalty * 0.08f
            val muscleDrive = (if (type.isHand) skills.muskelOberarm else skills.muskelOberschenkel) * strengthFactor * fallStrengthMult
            val strengthRatio = ((0.52f + (muscleDrive / 100f) * 1.38f) / weightLoad).coerceIn(0.42f, 1.95f)
            val drivePower = (if (type.isHand && attachedFeetCount > 0) 2.25f else 1.25f) * strengthRatio * hrDragSlowdown
            val impulse = Vec2(deltaVec.x * drivePower * 0.80f, deltaVec.y * drivePower)
            pelvisVel += impulse.clampedLength(3.6f)
            lastImpulseMs = elapsedMs
            trainDynamicMoves++
            if (type.isHand) trainLoadUpperArm += 0.9f else trainLoadThigh += 0.8f
        }

        // Deliberate wind-up Dyno: swift opposing flick releases the blocking foot/hand automatically!
        val hasWindUp = elapsedMs - windUpMs in 60L..850L && windUpVec.length() > 0.28f
        val opposingDot = windUpVec.x * clamped.x + windUpVec.y * clamped.y
        if (
            !isStandingOnGround &&
            holdingRopeLimb != type &&
            flickSpeed > 0.56f &&
            (hasWindUp && opposingDot < 0.15f) &&
            elapsedMs - lastDynoPopMs > 520L
        ) {
            val attachedList = limbs.values.filter { it.type != type && it.isAttached }
            if (attachedList.size >= 2) {
                val blocker = if (type.isHand) {
                    // Pop the lowest/most stretched foot blocking the upward dynamic lunge
                    attachedList.filter { !it.type.isHand }.minByOrNull { it.position.y }
                } else {
                    // Pop the opposite low hand/foot if doing a big dynamic foot swing
                    attachedList.minByOrNull { it.position.y }
                }
                if (blocker != null) {
                    limbs[blocker.type] = blocker.copy(attachedHoldId = null, isSmearing = false)
                    val fallStrengthMult = 1f + fearPenalty * 0.08f
                    val popPower = (0.58f + ((skills.muskelOberarm * 0.5f + skills.muskelOberschenkel * 0.5f) * fallStrengthMult) / 100f * 0.72f) / weightLoad
                    pelvisVel += Vec2(deltaVec.x * 1.4f, deltaVec.y.coerceAtLeast(0.45f) * 2.2f) * popPower * hrDragSlowdown
                    lastDynoPopMs = elapsedMs
                    spawnChalkBurst(blocker.position, 4, 0.7f)
                    addCallout("Schwung! Dynamisch gelöst", pelvis + Vec2(0f, 0.55f), CalloutStyle.GOLD)
                    trainDynamicMoves++
                    trainLoadCore += 0.75f
                }
            }
        }

        val isClippingWithThisHand = holdingRopeLimb == type && type.isHand && hasClippingUI && hasRope
        val desired: Vec2
        val anatomicalPos: Vec2
        var activeRopeApex: Vec2? = null
        if (isClippingWithThisHand && ropeTargetBolt != null) {
            // In Clip Scene: user moves the hand holding the stiff climbing rope loop!
            // The loop tip stays directly above the pinching fingers (with subtle spring flex).
            val bp = ropeTargetBolt!!
            val gateCenter = if (bp.isAnchor) Vec2(bp.x, bp.y - 0.18f) else Vec2(bp.x, bp.y - 0.226f)
            val tremor = computeClipTremorFactor(type)
            val tremorOffset = if (tremor > 0.12f) {
                val tSec = elapsedMs * 0.001f
                Vec2(
                    (sin(tSec * 20.0f) * 0.65f + cos(tSec * 33.0f) * 0.35f) * tremor * 0.024f,
                    (cos(tSec * 24.0f) * 0.60f + sin(tSec * 37.0f) * 0.40f) * tremor * 0.020f
                )
            } else Vec2()
            val rawApex = gateCenter + Vec2(clamped.x * CLIP_SPAN, clamped.y * CLIP_SPAN) + tremorOffset
            val handBelowApex = rawApex - Vec2(0f, ROPE_LOOP_HEIGHT)
            desired = handBelowApex
            anatomicalPos = clampToAnatomy(type, handBelowApex, isClippingHand = true)
            // Compute flexible rope-tip inertia from quick motion of the stiff rope
            val targetApex = anatomicalPos + Vec2(0f, ROPE_LOOP_HEIGHT)
            lastRawClipApex?.let { prev ->
                val dMove = targetApex - prev
                ropeFlexVelX = (ropeFlexVelX - dMove.x * 6.5f).coerceIn(-0.9f, 0.9f)
                ropeFlexVelY = (ropeFlexVelY - dMove.y * 5.0f).coerceIn(-0.7f, 0.7f)
            }
            lastRawClipApex = targetApex
            activeRopeApex = Vec2(
                targetApex.x + ropeFlexX.coerceIn(-0.026f, 0.026f),
                targetApex.y + ropeFlexY.coerceIn(-0.020f, 0.020f)
            )
            clipRopeTip = activeRopeApex
        } else {
            val anchor = anchorFor(type)
            val reach = if (type.isHand) MAX_HAND_REACH else MAX_FOOT_REACH
            val handBiasY = if (type.isHand) {
                if (clamped.y < 0f) clamped.y * 0.06f else 0.04f
            } else {
                -0.12f
            }
            val naturalBias = Vec2(
                if (type.isLeft) -0.04f else 0.04f,
                handBiasY
            )
            desired = anchor + naturalBias + Vec2(clamped.x * reach, clamped.y * reach)
            anatomicalPos = clampToAnatomy(type, desired)
        }

        if (type.isHand) {
            val prevPos = prevHandPos[type] ?: current.position
            val prevMs = lastHandMoveTimeMs[type] ?: elapsedMs
            val dtSec = ((elapsedMs - prevMs).coerceAtLeast(16L)) * 0.001f
            val moveDist = prevPos.distanceTo(anatomicalPos)
            val speed = moveDist / dtSec
            lastHandSwipeSpeed[type] = speed
            lastHandMoveTimeMs[type] = elapsedMs
        }

        dragTargetPositions[type] = anatomicalPos
        val dirForce = computeLimbForceOnRockDir(anatomicalPos, type.isHand)
        val dirGrip = rockSurface.sampleDirectionalGrip(anatomicalPos.x, anatomicalPos.y, dirForce, type.isHand)

        limbs[type] = current.copy(
            isDragging = true,
            gripQuality = dirGrip.grip
        )

        // Check swift swipe rope-grab & precision gate clipping (rope apex enters gate, NOT hand!)
        if (type.isHand && hasClippingUI && hasRope) {
            updateRopeClipGesture(type, activeRopeApex ?: anatomicalPos, anatomicalPos)
        }
        if (type.isHand) {
            prevHandPos[type] = anatomicalPos
        }
    }

    /**
     * Tracks:
     * 1) Brisk/swift swipe of the hand joystick across the rope segment BELOW the climber automatically
     *    grabs the rope and positions the hand ~2 quickdraw lengths beneath the nearby quickdraw.
     * 2) Precision clipping: ONLY the rope apex (above the pinching fingers) curves around the open gate
     *    side (Schnapperöffnung) and slides into the carabiner — the hand stays below/outside the carabiner!
     */
    private fun updateRopeClipGesture(handType: LimbType, testPoint: Vec2, handPos: Vec2) {
        val nearby = findNearbyUnclippedBolt()
        if (nearby == null) {
            if (holdingRopeLimb == handType) {
                holdingRopeLimb = null
                ropeTargetBolt = null
                clipRopeTip = null
                hadGateApproach = false
            }
            return
        }

        // Step 1: Automatic grab requires a SWIFT swipe crossing/touching the rope segment BELOW the climber!
        if (holdingRopeLimb == null) {
            val tieIn = pelvis + Vec2(0f, 0.06f)
            val prevBolt = highestClippedBolt()
            val ropeBelowEnd = if (prevBolt != null) {
                Vec2(prevBolt.x, prevBolt.y - 0.24f)
            } else {
                Vec2(pelvis.x, GROUND_FLOOR_Y)
            }
            val prevPos = prevHandPos[handType] ?: handPos
            val swipeDist = prevPos.distanceTo(handPos)
            val swipeSpeed = lastHandSwipeSpeed[handType] ?: 0f
            val isSwiftSwipe = swipeSpeed >= MIN_ROPE_GRAB_SPEED || swipeDist >= 0.18f
            val isBelowWaist = handPos.y <= pelvis.y + 0.16f
            val crossedRope = isBelowWaist && isSwiftSwipe && (
                segmentsIntersect(prevPos, handPos, tieIn, ropeBelowEnd) ||
                    distancePointToSegment(handPos, tieIn, ropeBelowEnd) <= 0.26f
                )
            if (crossedRope) {
                val stagedPos = stagedClipHandPos(handType, nearby)
                val gateSign = if (quickdrawGateOnRight(nearby)) 1f else -1f
                holdingRopeLimb = handType
                ropeTargetBolt = nearby
                ropeGrabOrigin = stagedPos
                clipRopeTip = stagedPos + Vec2(gateSign * 0.045f, ROPE_LOOP_HEIGHT)
                maxArcOffset = 0f
                hadGateApproach = false
                wrongSideWarningTimer = 0f
                wrongSideBounceCooldown = 0f
                dragTargetPositions[handType] = stagedPos
                val gateSide = if (quickdrawGateOnRight(nearby)) "RECHTS" else "LINKS"
                addCallout("Seil gegriffen · Seilspitze $gateSide einfädeln", nearby.position + Vec2(0f, 0.18f), CalloutStyle.GOLD)
                pendingEvents += ClimbingEvent.HoldReleased(handType)
                return
            }
        }

        // Step 2: Solid-Body Lower Carabiner & Synchronous 1:1 Spring-Loaded Schnapper Collision!
        // The carabiner is treated as an articulated solid aluminum body:
        // - Spine & bottom basket deflect the rope physically (plus subtle metal tap audio).
        // - Pushing from the OUTER gate face rotates the top-hinged bent wire gate synchronously 1:1.
        // - The instant the rope clears past the open gate into the basket (or pulls away), contact drops
        //   and the torsion spring snaps the gate rapidly shut back to 0°.
        if (holdingRopeLimb == handType) {
            val restCenter = if (nearby.isAnchor) Vec2(nearby.x, nearby.y - 0.18f) else Vec2(nearby.x, nearby.y - 0.226f)
            val swingRad = Math.toRadians(binerSwingAngleDeg.toDouble()).toFloat()
            val swingOffset = Vec2(sin(swingRad) * 0.045f, (1f - cos(swingRad)) * 0.032f)
            val targetPos = restCenter + swingOffset

            val line = targetPos - ropeGrabOrigin
            val lineLen = line.length().coerceAtLeast(0.05f)
            val perp = Vec2(-line.y / lineLen, line.x / lineLen)
            val rel = testPoint - ropeGrabOrigin
            val arcOff = abs(rel.x * perp.x + rel.y * perp.y)
            if (arcOff > maxArcOffset) maxArcOffset = arcOff

            val gateOnRight = quickdrawGateOnRight(nearby)
            val gateSign = if (gateOnRight) 1f else -1f
            // Exact match to QuickdrawMeshBuilders compact 10cm lower biner scaled by qScale = 1.28f in FPV close-up!
            val qScale = 1.28f
            val hx = 0.024f * qScale // TOP hinge lug x (~0.0307m)
            val hy = 0.027f * qScale // TOP hinge lug y (~+0.0346m)
            val gateOuterX = 0.028f * qScale // Bent wire gate peak x (~0.0358m)
            val lx = (testPoint.x - targetPos.x) * gateSign // +X = gate side, -X = solid spine
            val ly = testPoint.y - targetPos.y // +Y = top keeper, -Y = bottom rope basket
            val sideFromGate = lx - gateOuterX
            val withinGateHeight = ly in -0.042f..0.044f

            if (nearby.isAnchor) {
                val distToBolt = testPoint.distanceTo(targetPos)
                if (distToBolt <= 0.18f) {
                    clippedSnapBoltId = nearby.id
                    clippedSnapBoltPos = nearby.position
                    clippedSnapGateOnRight = gateOnRight
                    clipSnapConfirmTimer = 0.18f
                    gateTargetAngleDeg = 0f
                    gateOpenAngleDeg = 0f
                    ropeTouchingGate = false
                    pushedGateFromOutside = false
                    clipBolt(nearby.id, isAnchor = true)
                    holdingRopeLimb = null
                    ropeTargetBolt = null
                    clipRopeTip = null
                }
                lastClipTipSideFromGate = sideFromGate
                return
            }

            // Reset approach if rope drops well underneath the bottom basket without clipping
            if (ly < -0.068f && lx < gateOuterX - 0.008f) {
                hadGateApproach = false
            }
            // Track valid outside approach strictly on the outer Schnapper face (never from underneath basket!)
            if (lx >= gateOuterX - 0.005f && lx <= 0.34f && ly in -0.044f..0.066f) {
                hadGateApproach = true
            }

            val ropeRadiusPad = 0.015f
            val isFromOutsideGate = (hadGateApproach || lastClipTipSideFromGate > 0.005f) &&
                lx <= gateOuterX + ropeRadiusPad &&
                lx >= -0.008f &&
                withinGateHeight

            if (isFromOutsideGate) {
                val justTouchedGate = !ropeTouchingGate
                pushedGateFromOutside = true
                ropeTouchingGate = true

                // Exact synchronous 1:1 gate opening pivoting around TOP hinge (hx, hy)
                val innerRopeX = (lx - ropeRadiusPad).coerceAtMost(hx)
                val dxGate = (hx - innerRopeX).coerceAtLeast(0f)
                val dyGate = (hy - ly).coerceAtLeast(0.016f)
                val geoDeg = Math.toDegrees(kotlin.math.atan2(dxGate.toDouble(), dyGate.toDouble())).toFloat()
                val penetration = (gateOuterX + ropeRadiusPad - lx).coerceIn(0f, 0.056f)
                val pushRatio = (penetration / 0.046f).coerceIn(0f, 1.15f)
                val syncAngle = maxOf(geoDeg, pushRatio * 40f).coerceIn(0f, 44f)
                gateTargetAngleDeg = syncAngle
                // Synchronize wire gate angle directly to rope loop contact with zero mushy delay
                gateOpenAngleDeg = if (syncAngle >= gateOpenAngleDeg) {
                    syncAngle
                } else {
                    gateOpenAngleDeg + (syncAngle - gateOpenAngleDeg) * 0.78f
                }

                // Articulated 3-link express moves horizontally/forward away from pressing rope loop
                val targetSwing = -gateSign * pushRatio * 14.5f
                val targetPitch = pushRatio * 10.5f
                binerSwingAngleDeg += (targetSwing - binerSwingAngleDeg) * 0.24f
                binerPitchDeg += (targetPitch - binerPitchDeg) * 0.20f
                val desiredBow = gateSign * pushRatio * 0.009f
                ropeFlexX += (desiredBow - ropeFlexX) * 0.14f
                if (justTouchedGate) {
                    ropeFlexVelX = (ropeFlexVelX + gateSign * 0.12f).coerceIn(-0.40f, 0.40f)
                    ropeFlexVelY = (ropeFlexVelY - 0.045f).coerceIn(-0.28f, 0.28f)
                    binerSwingVelDeg = (binerSwingVelDeg - gateSign * 72f).coerceIn(-140f, 140f)
                    binerPitchVelDeg = (binerPitchVelDeg + 38f).coerceIn(-75f, 75f)
                }

                // Rope clears past the tip of the open gate into the interior basket ->
                // gate loses rope contact and torsion spring snaps it shut with metallic click!
                if (lx <= 0.019f && (pushRatio >= 0.42f || gateOpenAngleDeg >= 14f)) {
                    clippedSnapBoltId = nearby.id
                    clippedSnapBoltPos = nearby.position
                    clippedSnapGateOnRight = gateOnRight
                    clipSnapConfirmTimer = 0.22f
                    gateTargetAngleDeg = 0f // Fast torsion-spring snap shut in step()
                    ropeTouchingGate = false
                    pushedGateFromOutside = false
                    binerSwingVelDeg = (-gateSign * 116f).coerceIn(-160f, 160f)
                    binerPitchVelDeg = 68f
                    clipBolt(nearby.id, isAnchor = false)
                    holdingRopeLimb = null
                    ropeTargetBolt = null
                    clipRopeTip = null
                    maxArcOffset = 0f
                    hadGateApproach = false
                    wrongSideWarningTimer = 0f
                    return
                }
            } else {
                // Contact lost -> torsion spring snaps gate rapidly back to flush 0°
                ropeTouchingGate = false
                gateTargetAngleDeg = 0f
                if (sideFromGate > 0.03f) {
                    pushedGateFromOutside = false
                }
                // Solid-body metal frame collision: spine back bar OR bottom basket curve (without gate approach)
                val onSpineSide = lx < -0.014f && lx > -0.145f && ly in -0.068f..0.068f
                val fromBottomNoGate = ly < -0.028f && ly > -0.135f &&
                    lx in -0.058f..0.032f && !pushedGateFromOutside && !hadGateApproach
                if (onSpineSide || fromBottomNoGate) {
                    if (metalTapCooldown <= 0f) {
                        SoundEffects.playMetalTap()
                        metalTapCooldown = 0.36f
                    }
                    // Continuous solid-body deflection so rope cannot pass through solid aluminum frame
                    val pushedApex = if (onSpineSide) {
                        targetPos + Vec2(-gateSign * 0.072f, ly.coerceIn(-0.048f, 0.048f))
                    } else {
                        targetPos + Vec2(gateSign * 0.056f, -0.098f)
                    }
                    val pushedHand = clampToAnatomy(handType, pushedApex - Vec2(0f, ROPE_LOOP_HEIGHT), isClippingHand = true)
                    clipRopeTip = pushedHand + Vec2(0f, ROPE_LOOP_HEIGHT)
                    dragTargetPositions[handType] = pushedHand
                    limbs[handType]?.let { cur ->
                        limbs[handType] = cur.copy(position = pushedHand)
                    }
                    binerSwingVelDeg = (binerSwingVelDeg + gateSign * 52f).coerceIn(-110f, 110f)
                    if (wrongSideBounceCooldown <= 0f) {
                        wrongSideWarningTimer = 1.05f
                        wrongSideBounceCooldown = 0.55f
                        val gateName = if (gateOnRight) "rechts" else "links"
                        addCallout("Nur von außen am Schnapper ($gateName)!", targetPos + Vec2(0f, 0.22f), CalloutStyle.WARNING)
                        ropeFlexVelX += -gateSign * 0.30f
                    }
                }
            }
            lastClipTipSideFromGate = sideFromGate
        }
    }

    private fun evaluateEffectiveGrip(rawGrip: Float, isHand: Boolean = true): Float {
        return if (isHand) {
            // Griffkraft specifically makes smaller & slipperier HAND holds grabbable/holdable
            val gSkill = (skills.griffkraft / 100f).coerceIn(0f, 1f)
            val bonus = gSkill * 0.42f
            (rawGrip + bonus * (1f - rawGrip)).coerceIn(0.08f, 1.0f)
        } else {
            // Feet NEVER benefit from finger Griffkraft — they rely on Waden + Balance!
            val calfSkill = (skills.muskelWaden / 100f).coerceIn(0f, 1f)
            val balSkill = (skills.balance / 100f).coerceIn(0f, 1f)
            val bonus = calfSkill * 0.16f + balSkill * 0.18f
            (rawGrip + bonus * (1f - rawGrip)).coerceIn(0.10f, 1.0f)
        }
    }

    fun onJoystickRelease(type: LimbType) = synchronized(lock) {
        if (dragLimb == type) dragLimb = null
        activeJoystickVectors.remove(type)
        val snappedTarget = dragTargetPositions.remove(type)
        val rawCurrent = limbs[type] ?: return@synchronized
        val current = if (snappedTarget != null && phase == ClimbPhase.CLIMBING) {
            rawCurrent.copy(position = clampToAnatomy(type, rawCurrent.position.lerp(snappedTarget, 0.85f)))
        } else rawCurrent
        if (holdingRopeLimb == type) {
            holdingRopeLimb = null
            ropeTargetBolt = null
            clipRopeTip = null
            gateOpenAngleDeg = 0f
            gateTargetAngleDeg = 0f
            ropeTouchingGate = false
            pushedGateFromOutside = false
            ropeFlexX = 0f
            ropeFlexY = 0f
            ropeFlexVelX = 0f
            ropeFlexVelY = 0f
            lastRawClipApex = null
            binerSwingAngleDeg = 0f
            binerSwingVelDeg = 0f
            binerPitchDeg = 0f
            binerPitchVelDeg = 0f
            maxArcOffset = 0f
            hadGateApproach = false
        }
        if (phase != ClimbPhase.CLIMBING) {
            limbs[type] = current.copy(isDragging = false)
            return@synchronized
        }

        // Outdoor free climbing precision directional grip evaluation

        // Outdoor precision directional grip evaluation (Konzentration widens subtle magnet settle radius; redline pulse narrows it!)
        val focusNorm = (skills.konzentration / 100f).coerceIn(0f, 1f)
        val hrFocusPenalty = if (currentHrZone() == HeartRateZone.HIGH) (1f - focusNorm * 0.6f) * 0.055f else 0f
        val beginnerBonusRadius = if (route.difficultyLevel <= 2) 0.10f else 0f
        val settleRadius = (0.06f + focusNorm * 0.14f + beginnerBonusRadius - hrFocusPenalty).coerceIn(0.05f, 0.28f)
        val settledRaw = rockSurface.settleOnNearestFeature(current.position, radius = settleRadius)
        val settledPos = clampToAnatomy(type, settledRaw)
        val forceDir = computeLimbForceOnRockDir(settledPos, type.isHand)
        val dirGrip = rockSurface.sampleDirectionalGrip(settledPos.x, settledPos.y, forceDir, type.isHand)
        val sample = rockSurface.sampleSurface(settledPos.x, settledPos.y)
        val boostMult = if (current.shakeBoostTimer > 0f) 1.24f else 1f
        val effectiveGrip = (evaluateEffectiveGrip(dirGrip.grip, type.isHand) * boostMult).coerceIn(0f, 1.15f)

        // Spots with too little directional grip or too small surface area CANNOT be grabbed!
        // Also when swinging far out from an extreme overhang, wait until the pendulum brings you close enough!
        if (isHangingFromRope && wallSwingOffset > 0.56f && type.isHand) {
            limbs[type] = current.copy(
                position = settledPos,
                attachedHoldId = null,
                isSmearing = false,
                isDragging = false,
                gripQuality = effectiveGrip
            )
            addCallout("Schwingt zur Wand — gleich greifen!", settledPos + Vec2(0f, 0.26f), CalloutStyle.GOLD)
            return@synchronized
        }

        val minHandGrabThreshold = 0.42f - (skills.griffkraft / 100f) * 0.28f
        val holdSlipReject = type.isHand && dirGrip.canGrab && effectiveGrip < minHandGrabThreshold
        val effMutNow = (skills.mut - fearPenalty * 28f).coerceIn(0f, 100f)
        val courageFootSlip = !type.isHand && current.position.y > GROUND_FLOOR_Y + 0.18f &&
            dirGrip.sizeFactor < 0.42f && effMutNow < 30f && effectiveGrip < 0.56f

        if (!dirGrip.canGrab || holdSlipReject || courageFootSlip) {
            limbs[type] = current.copy(
                position = settledPos,
                attachedHoldId = null,
                isSmearing = false,
                isDragging = false,
                gripQuality = effectiveGrip
            )
            spawnChalkBurst(settledPos, 2, 0.4f)
            trainSlipsCount++
            trainCleanStreak = 0
            val slipMsg = when {
                holdSlipReject -> "Griffkraft reicht nicht!"
                courageFootSlip -> "Kleiner Tritt — mehr Mut!"
                else -> dirGrip.featureName
            }
            addCallout(slipMsg, settledPos + Vec2(0f, 0.26f), CalloutStyle.WARNING)
            pendingEvents += ClimbingEvent.LimbSlipped(type)
            return@synchronized
        }

        // Ground is a solid physical body: feet released close to ground rest solidly on it!
        if (!type.isHand && current.position.y <= GROUND_FLOOR_Y + 0.18f) {
            val groundedPos = clampToAnatomy(type, Vec2(current.position.x, GROUND_FLOOR_Y))
            limbs[type] = current.copy(
                position = groundedPos,
                attachedHoldId = "ground",
                isSmearing = false,
                isDragging = false,
                gripQuality = 1f
            )
            return@synchronized
        }

        val isStrongFeature = dirGrip.grip >= 0.56f
        limbs[type] = current.copy(
            position = settledPos,
            attachedHoldId = if (isStrongFeature) "edge" else "smear",
            isSmearing = !isStrongFeature,
            isDragging = false,
            gripQuality = effectiveGrip
        )
        // Transition out of ground-start once player grabs a handhold OR steps up onto the wall (> 0.22m)
        if (isStandingOnGround && (type.isHand || settledPos.y > 0.22f)) {
            isStandingOnGround = false
        }
        // Do NOT drop rope support on the very first hand grab while hanging!
        // Only resume live fall physics once the climber firmly establishes climbing (both hands + ≥1 foot attached)!
        if (isHangingFromRope) {
            val handsOn = limbs.values.count { it.type.isHand && it.isAttached && !it.isDragging }
            val feetOn = limbs.values.count { !it.type.isHand && it.isAttached && !it.isDragging }
            if (handsOn >= 2 && feetOn >= 1) {
                isHangingFromRope = false
                hasPlacedBraceFeet = false
                wallSwingOffset = 0f
                ropeTension = 0f
                addCallout("Weiter im Vorstieg!", pelvis + Vec2(0f, 0.55f), CalloutStyle.POSITIVE)
            }
        }

        spawnChalkBurst(settledPos, if (isStrongFeature) 6 else 3, if (isStrongFeature) 0.85f else 0.55f)

        val mappedType = when {
            dirGrip.angleToPlaneDeg >= 55 && dirGrip.sizeFactor >= 0.68f -> HoldType.LEDGE
            dirGrip.grip >= 0.72f -> HoldType.JUG
            sample.slopeDegrees >= 108 -> HoldType.OVERHANG_HOLD
            dirGrip.grip >= 0.54f -> HoldType.CRIMP
            else -> HoldType.SLOPER
        }
        trainTotalMoves++
        if (effectiveGrip >= 0.62f || isStrongFeature) {
            trainCleanMoves++
            trainCleanStreak++
        } else {
            trainCleanStreak = 0
        }
        if (type.isHand && dirGrip.grip < 0.56f) trainSmallHoldLoad += 0.6f
        pendingEvents += ClimbingEvent.HoldGrabbed(type, if (isStrongFeature) mappedType else null)
    }

    fun triggerShakeOut(type: LimbType, fromWiggle: Boolean = false) = synchronized(lock) {
        if (phase != ClimbPhase.CLIMBING) return@synchronized
        val current = limbs[type] ?: return@synchronized
        val duration = if (fromWiggle) 0.92f else 0.78f
        val instantBoost = if (fromWiggle) 14f else 18f
        val newStamina = (current.stamina + instantBoost).coerceAtMost(100f)
        val wasShaking = current.isShaking

        limbs[type] = current.copy(
            isShaking = true,
            shakeTimer = duration,
            shakeBoostTimer = SHAKE_BOOST_DURATION,
            stamina = newStamina,
            slipWarningTimer = 0f
        )

        spawnChalkBurst(current.position, 6, 1.0f)
        if (!wasShaking) {
            trainShakeOuts++
            addCallout(if (type.isHand) "Ausgeschüttelt" else "Entlastet", current.position + Vec2(0f, 0.34f), CalloutStyle.GOLD)
            pendingEvents += ClimbingEvent.ShakeStarted(type)
        }
    }

    fun step(rawDt: Float): List<ClimbingEvent> = synchronized(lock) {
        val frameDt = rawDt.coerceIn(0.001f, 0.120f)
        pendingEvents.clear()
        physicsAccum = (physicsAccum + frameDt).coerceAtMost(0.120f)

        // Adaptive sub-stepping keeps 1:1 real-time physics even at lower frame rates (zero slow-mo delay!)
        val stepDt = if (physicsAccum > FIXED_DT * 6f) (physicsAccum / 6f).coerceAtMost(0.024f) else FIXED_DT
        var subSteps = 0
        while (physicsAccum >= stepDt && subSteps < 6) {
            physicsAccum -= stepDt
            subSteps++
            advancePhysicsTick(stepDt)
        }
        // Fallback so tiny test steps (e.g. 0.005s) still advance cleanly
        if (subSteps == 0) {
            advancePhysicsTick(frameDt)
            physicsAccum = 0f
        }

        val targetCamY = when (phase) {
            ClimbPhase.FALLING, ClimbPhase.CAUGHT_ON_ROPE -> pelvis.y + 0.6f
            ClimbPhase.LOWERING -> (pelvis.y + 0.45f).coerceIn(1.55f, (route.heightMeters - 0.6f).coerceAtLeast(2.0f))
            ClimbPhase.SUMMIT -> if (loweringProgress >= 0.99f) 1.75f else route.anchorBolt.y - 0.8f
            ClimbPhase.CLIMBING -> (chestPos().y + 0.32f).coerceIn(2.0f, (route.heightMeters - 0.8f).coerceAtLeast(2.2f))
        }
        cameraY += (targetCamY - cameraY) * (frameDt * 8.2f).coerceAtMost(1f)
        stepHairPhysics(frameDt)
        screenShake = (screenShake - frameDt * 2.8f).coerceAtLeast(0f)
        wrongSideWarningTimer = (wrongSideWarningTimer - frameDt).coerceAtLeast(0f)
        wrongSideBounceCooldown = (wrongSideBounceCooldown - frameDt).coerceAtLeast(0f)
        metalTapCooldown = (metalTapCooldown - frameDt).coerceAtLeast(0f)

        // Rapid torsion-spring closing when rope leaves gate contact; crisp synchronous tracking when opening!
        val gateSpeed = if (gateTargetAngleDeg < gateOpenAngleDeg) 82f else 54f
        val gateAlpha = (1f - kotlin.math.exp((-gateSpeed * frameDt).toDouble()).toFloat()).coerceIn(0f, 1f)
        gateOpenAngleDeg += (gateTargetAngleDeg - gateOpenAngleDeg) * gateAlpha
        if (gateTargetAngleDeg == 0f && gateOpenAngleDeg < 0.45f) {
            gateOpenAngleDeg = 0f
        }
        if (clipSnapConfirmTimer > 0f) {
            clipSnapConfirmTimer = (clipSnapConfirmTimer - frameDt).coerceAtLeast(0f)
            if (clipSnapConfirmTimer == 0f) {
                clippedSnapBoltId = null
                clippedSnapBoltPos = null
            }
        }
        // Damped spring modeling a realistic stiff-yet-supple dynamic climbing rope bight
        val stiffness = 115f
        val damping = 13.5f
        ropeFlexVelX += (-ropeFlexX * stiffness - ropeFlexVelX * damping) * frameDt
        ropeFlexVelY += (-ropeFlexY * stiffness - ropeFlexVelY * damping) * frameDt
        ropeFlexX = (ropeFlexX + ropeFlexVelX * frameDt).coerceIn(-0.042f, 0.042f)
        ropeFlexY = (ropeFlexY + ropeFlexVelY * frameDt).coerceIn(-0.032f, 0.032f)

        // Realistic underdamped pendulum spring so the blue quickdraw swings naturally 1-2 oscillations!
        val binerK = 82f
        val binerC = 6.2f
        binerSwingVelDeg += (-binerSwingAngleDeg * binerK - binerSwingVelDeg * binerC) * frameDt
        binerPitchVelDeg += (-binerPitchDeg * (binerK * 1.12f) - binerPitchVelDeg * (binerC * 1.12f)) * frameDt
        binerSwingAngleDeg = (binerSwingAngleDeg + binerSwingVelDeg * frameDt).coerceIn(-20f, 20f)
        binerPitchDeg = (binerPitchDeg + binerPitchVelDeg * frameDt).coerceIn(-14f, 18f)
        if (!ropeTouchingGate && kotlin.math.abs(binerSwingAngleDeg) < 0.08f && kotlin.math.abs(binerSwingVelDeg) < 0.45f) {
            binerSwingAngleDeg = 0f
            binerSwingVelDeg = 0f
        }
        if (!ropeTouchingGate && kotlin.math.abs(binerPitchDeg) < 0.08f && kotlin.math.abs(binerPitchVelDeg) < 0.45f) {
            binerPitchDeg = 0f
            binerPitchVelDeg = 0f
        }
        val hl = holdingRopeLimb
        if (hl != null && phase == ClimbPhase.CLIMBING && ropeTargetBolt != null) {
            val targetHandPos = dragTargetPositions[hl] ?: limbs[hl]?.position
            if (targetHandPos != null) {
                val liveApex = Vec2(
                    targetHandPos.x + ropeFlexX.coerceIn(-0.034f, 0.034f),
                    targetHandPos.y + ROPE_LOOP_HEIGHT + ropeFlexY.coerceIn(-0.026f, 0.026f)
                )
                clipRopeTip = liveApex
                updateRopeClipGesture(hl, liveApex, targetHandPos)
            }
        }

        return pendingEvents.toList()
    }

    private fun advancePhysicsTick(dt: Float) {
        if (fallAdrenalineTimer > 0f && phase != ClimbPhase.SUMMIT) {
            fallAdrenalineTimer = (fallAdrenalineTimer - dt).coerceAtLeast(0f)
            val ratio = (fallAdrenalineTimer / 40f).coerceIn(0f, 1f)
            fearPenalty = (fallSeverityPeak * ratio).coerceIn(0f, 1f)
            if (fallAdrenalineTimer == 0f) {
                fallSeverityPeak = 0f
            }
            if (phase == ClimbPhase.CAUGHT_ON_ROPE || phase == ClimbPhase.FALLING) {
                adrenalineLevel = fearPenalty.coerceIn(0f, 1f)
            }
        }
        if (phase == ClimbPhase.CLIMBING) {
            elapsedMs += (dt * 1000f).toLong()
            stepClimbingPhysics(dt)
        } else if (phase == ClimbPhase.FALLING) {
            elapsedMs += (dt * 1000f).toLong()
            stepFallPhysics(dt)
        } else if (phase == ClimbPhase.CAUGHT_ON_ROPE) {
            stepCaughtSwing(dt)
        } else if (phase == ClimbPhase.LOWERING) {
            stepLoweringPhysics(dt)
        }
        stepParticlesAndCallouts(dt)
        recomputeKinematics()
    }

    /**
     * Triggers the post-route 3D lowering sequence ("Ablassen") with mood determined from
     * exhaustion, first-ascent status, and route challenge relative to effective skills.
     */
    fun startLowering(fromSummit: Boolean = true, firstAscent: Boolean = this.isFirstAscent): LoweringMood = synchronized(lock) {
        isFirstAscent = firstAscent
        loweringFromSummit = fromSummit
        loweringStartPos = pelvis
        loweringProgress = 0f
        loweringMood = determineLoweringMood(
            isSummit = fromSummit,
            isFirstAscent = firstAscent,
            avgStamina = averageStaminaNow(),
            forearmEnergy = muscleForearmEnergy,
            avgHeartRate = if (trainHrTicks > 0) trainHrSum / trainHrTicks else heartRateBpm,
            routeRecommendedSkill = route.recommendedSkill,
            effectiveSkill = skills.effectiveAverage(strengthFactor)
        )
        phase = ClimbPhase.LOWERING
        isHangingFromRope = true
        ropeTension = 0.85f
        dragLimb = null
        activeJoystickVectors.clear()
        dragTargetPositions.clear()
        pendingEvents += ClimbingEvent.LoweringStarted(loweringMood)
        val badgeText = when {
            !fromSummit -> "Wird abgelassen"
            loweringMood == LoweringMood.EXHAUSTED_LIMP -> "Puh… völlig ausgepowert!"
            loweringMood == LoweringMood.CELEBRATING -> if (firstAscent) "Erstbegehung!" else "Was für eine Route!"
            else -> "Sauber abgelassen"
        }
        addCallout(badgeText, pelvis + Vec2(0f, 0.55f), if (fromSummit && loweringMood == LoweringMood.CELEBRATING) CalloutStyle.GOLD else CalloutStyle.POSITIVE)
        loweringMood
    }

    fun skipLoweringToSummary() = synchronized(lock) {
        if (phase == ClimbPhase.LOWERING ||
            phase == ClimbPhase.CLIMBING ||
            phase == ClimbPhase.CAUGHT_ON_ROPE ||
            phase == ClimbPhase.FALLING
        ) {
            val groundX = if (phase == ClimbPhase.LOWERING) loweringStartPos.x else pelvis.x
            loweringProgress = 1f
            pelvis = Vec2(groundX, 1.02f * heightScale)
            isHangingFromRope = false
            isStandingOnGround = true
            pelvisVel = Vec2()
            torsoAngularVel = 0f
            dragLimb = null
            activeJoystickVectors.clear()
            dragTargetPositions.clear()
            phase = ClimbPhase.SUMMIT
            recomputeKinematics()
        }
    }

    fun determineLoweringMood(
        isSummit: Boolean,
        isFirstAscent: Boolean,
        avgStamina: Float,
        forearmEnergy: Float,
        avgHeartRate: Float,
        routeRecommendedSkill: Int,
        effectiveSkill: Float
    ): LoweringMood {
        val exhausted = forearmEnergy < 34f || avgStamina < 36f || avgHeartRate >= 156f
        val highChallenge = (routeRecommendedSkill - effectiveSkill) >= 4f
        return when {
            isSummit && (isFirstAscent || highChallenge) && !exhausted -> LoweringMood.CELEBRATING
            exhausted -> LoweringMood.EXHAUSTED_LIMP
            isSummit && (isFirstAscent || highChallenge) -> LoweringMood.CELEBRATING
            else -> LoweringMood.CALM_ROUTINE
        }
    }

    private fun stepLoweringPhysics(dt: Float) {
        val hs = heightScale.coerceIn(0.85f, 1.16f)
        val groundY = 1.02f * hs
        val duration = 3.8f
        loweringProgress = (loweringProgress + dt / duration).coerceAtMost(1f)
        val eased = 1f - (1f - loweringProgress) * (1f - loweringProgress) * 0.4f - (1f - loweringProgress) * 0.6f
        val y = loweringStartPos.y + (groundY - loweringStartPos.y) * eased
        val swayAmp = when (loweringMood) {
            LoweringMood.EXHAUSTED_LIMP -> 0.22f
            LoweringMood.CELEBRATING -> 0.14f
            LoweringMood.CALM_ROUTINE -> 0.09f
        } * (1f - loweringProgress * 0.7f)
        val swayX = sin(loweringProgress * PI.toFloat() * 3.0f) * swayAmp
        val targetX = loweringStartPos.x.lerp(route.anchorBolt.x, 0.35f) + swayX
        val nextPelvis = Vec2(targetX, y.coerceAtLeast(groundY))
        pelvisVel = (nextPelvis - pelvis) / dt.coerceAtLeast(0.001f)
        pelvis = nextPelvis

        torsoAngle = when (loweringMood) {
            LoweringMood.EXHAUSTED_LIMP -> -0.18f + sin(loweringProgress * 9.5f) * 0.08f
            LoweringMood.CELEBRATING -> sin(loweringProgress * 12f) * 0.06f
            LoweringMood.CALM_ROUTINE -> sin(loweringProgress * 6.5f) * 0.04f
        }
        ropeTension = (1f - loweringProgress * 0.65f).coerceIn(0.15f, 0.90f)
        wallSwingOffset = if (loweringProgress < 0.90f) 0.28f * (1f - loweringProgress * 0.65f) else 0f

        // Pose limbs for the emotional lowering mood!
        val tWave = loweringProgress * 14f
        for (type in LimbType.entries) {
            val s = limbs[type] ?: continue
            val anchor = anchorFor(type)
            val sign = if (type.isLeft) -1f else 1f
            val target = when (loweringMood) {
                LoweringMood.EXHAUSTED_LIMP -> {
                    if (type.isHand) anchor + Vec2(sign * 0.16f * hs, -0.56f * hs + sin(tWave + sign) * 0.04f)
                    else anchor + Vec2(sign * 0.14f * hs, -0.78f * hs)
                }
                LoweringMood.CELEBRATING -> {
                    if (type.isHand) anchor + Vec2(sign * 0.28f * hs, 0.56f * hs + sin(tWave * 1.4f + sign * 0.7f) * 0.09f)
                    else anchor + Vec2(sign * 0.18f * hs, -0.74f * hs + cos(tWave + sign) * 0.05f)
                }
                LoweringMood.CALM_ROUTINE -> {
                    if (type.isHand) {
                        if (type.isLeft) anchor + Vec2(0.08f * hs, 0.34f * hs)
                        else anchor + Vec2(0.24f * hs, -0.22f * hs)
                    } else {
                        anchor + Vec2(sign * 0.16f * hs, -0.76f * hs)
                    }
                }
            }
            limbs[type] = s.copy(
                position = s.position.lerp(target, (dt * 7.5f).coerceAtMost(1f)),
                attachedHoldId = null,
                isSmearing = false,
                isDragging = false
            )
        }

        // Heart rate drops smoothly while being lowered comfortably on the rope!
        updateHeartRate(dt, totalMuscleWork = 0.08f, moveBump = 0f, ropeSupport = 0.92f)
        val rec = (0.76f + (skills.ausdauer / 100f) * 0.70f) * 1.4f
        muscleForearmEnergy = (muscleForearmEnergy + 5.2f * rec * dt).coerceIn(0f, 100f)
        muscleUpperArmEnergy = (muscleUpperArmEnergy + 4.8f * rec * dt).coerceIn(0f, 100f)
        muscleThighEnergy = (muscleThighEnergy + 5.0f * rec * dt).coerceIn(0f, 100f)
        muscleCalfEnergy = (muscleCalfEnergy + 4.8f * rec * dt).coerceIn(0f, 100f)
        muscleCoreEnergy = (muscleCoreEnergy + 5.2f * rec * dt).coerceIn(0f, 100f)

        if (loweringProgress >= 1f) {
            pelvis = Vec2(targetX, groundY)
            pelvisVel = Vec2()
            isHangingFromRope = false
            isStandingOnGround = true
            wallSwingOffset = 0f
            phase = ClimbPhase.SUMMIT
            spawnChalkBurst(Vec2(pelvis.x, GROUND_FLOOR_Y + 0.05f), 4, 0.7f)
        }
    }

    private fun Float.lerp(target: Float, t: Float): Float = this + (target - this) * t

    private fun stepHairPhysics(dt: Float) {
        val accelX = ((pelvisVel.x - prevPelvisVel.x) / dt.coerceAtLeast(0.004f)).coerceIn(-28f, 28f)
        val accelY = ((pelvisVel.y - prevPelvisVel.y) / dt.coerceAtLeast(0.004f)).coerceIn(-28f, 28f)
        prevPelvisVel = pelvisVel

        val tSec = elapsedMs * 0.001f
        val breezeX = sin(tSec * 1.45f) * 0.065f + sin(tSec * 3.10f + 1.2f) * 0.028f
        val breezeY = cos(tSec * 2.05f) * 0.018f
        val springK = 28f
        val damping = 3.8f
        // Inertial lag opposite to body motion + natural cliff breeze + gravity droop
        val targetX = (-pelvisVel.x * 0.24f - accelX * 0.024f + breezeX).coerceIn(-0.48f, 0.48f)
        val targetY = (-pelvisVel.y * 0.18f - accelY * 0.020f + breezeY).coerceIn(-0.38f, 0.38f)
        hairVelX += ((targetX - hairSwayX) * springK - hairVelX * damping) * dt
        hairVelY += ((targetY - hairSwayY) * springK - hairVelY * damping) * dt
        hairSwayX = (hairSwayX + hairVelX * dt).coerceIn(-0.52f, 0.52f)
        hairSwayY = (hairSwayY + hairVelY * dt).coerceIn(-0.40f, 0.40f)
        hairBounce = (hairBounce + (kotlin.math.abs(pelvisVel.y) * 0.24f - hairBounce) * (dt * 6.5f).coerceAtMost(1f)).coerceIn(0f, 1f)
    }

    private fun stepClimbingPhysics(dt: Float) {
        val chestSample = rockSurface.sampleSurface(pelvis.x, chestPos().y)
        val zone = route.zoneAt(chestPos().y)
        val angle = zone.angle

        val attachedLimbs = limbs.values.filter { it.isAttached && !it.isDragging }
        val attachedHands = attachedLimbs.filter { it.type.isHand }
        val attachedFeet = attachedLimbs.filter { !it.type.isHand }

        // Dynamic core tension: higher with both feet loaded & good stamina; drops on tired overhangs
        val avgStamina = limbs.values.map { it.stamina }.average().toFloat() / 100f
        val footFactor = when (attachedFeet.size) {
            2 -> 1.0f
            1 -> 0.72f
            else -> 0.34f
        }
        // Instant, crisp limb glide toward joystick target (zero sluggish delay!)
        for ((dl, target) in dragTargetPositions) {
            val ls = limbs[dl] ?: continue
            if (!ls.isDragging) continue
            val isClippingHand = holdingRopeLimb == dl
            val hrPenalty = if (heartRateBpm > 168f) 0.78f else 1.0f
            val baseSpeed = if (isClippingHand) 32.0f else 38.0f
            // Konzentration drives fast, crisp hand placement AND fast rope grabbing!
            val skillSpeed = if (isClippingHand) {
                (skills.konzentration / 100f) * 14.0f
            } else {
                (skills.konzentration / 100f) * 12.0f
            }
            val agilitySpeed = (baseSpeed + skillSpeed) * hrPenalty
            val alpha = 1f - kotlin.math.exp((-agilitySpeed * dt).toDouble()).toFloat()
            val nextPos = clampToAnatomy(dl, ls.position.lerp(target, alpha), isClippingHand = isClippingHand)
            limbs[dl] = ls.copy(position = nextPos)
        }

        // Ground start state: stand calmly ON the solid floor with arms hanging straight down, zero fatigue, zero fall!
        if (isStandingOnGround) {
            val hs = heightScale.coerceIn(0.58f, 1.14f)
            val laneX = route.laneCenterX.coerceIn(0.85f, route.widthMeters - 0.85f)
            val targetPelvis = Vec2(laneX, 0.94f * hs)
            pelvis = pelvis.lerp(targetPelvis, (dt * 10f).coerceAtMost(1f))
            pelvisVel = Vec2()
            torsoAngle += (-torsoAngle) * (dt * 10f).coerceAtMost(1f)
            torsoAngularVel = 0f
            coreTension += (0.92f - coreTension) * (dt * 6f).coerceAtMost(1f)
            ropeTension = 0f
            for (type in LimbType.entries) {
                val s = limbs[type] ?: continue
                if (s.isDragging) continue
                // Keep any foot the climber already stepped onto the rock wall
                if (!type.isHand && s.isAttached && s.attachedHoldId != "ground") continue
                val restPos = if (type.isHand) {
                    val sh = shoulderPos(type.isLeft)
                    Vec2(sh.x + (if (type.isLeft) -0.04f else 0.04f) * hs, (sh.y - 0.72f * hs).coerceAtLeast(0.40f))
                } else {
                    Vec2(laneX + (if (type.isLeft) -0.14f else 0.14f) * hs, GROUND_FLOOR_Y)
                }
                limbs[type] = s.copy(
                    position = s.position.lerp(clampToAnatomy(type, restPos), (dt * 9f).coerceAtMost(1f)),
                    stamina = (s.stamina + 18f * dt).coerceAtMost(100f),
                    isShaking = false,
                    shakeTimer = 0f,
                    loadShare = 0f
                )
            }
            return
        }

        // Hanging-from-rope resume state:
        // - Rope bears ~95% of body weight (minimal force & slow stamina recovery on hands/feet!)
        // - NO accidental re-fall when setting the first hand!
        // - Feet automatically brace shoulder-width apart against the wall once within swing distance.
        // - Extreme overhangs automatically pendulum-swing back to the wall.
        if (isHangingFromRope) {
            val lastBolt = highestClippedBolt()
            if (lastBolt != null) {
                val hs = heightScale.coerceIn(0.58f, 1.14f)
                val hangY = pelvis.y.coerceIn(0.88f, (lastBolt.y - 0.35f).coerceAtLeast(0.88f))
                val zoneHere = route.zoneAt(hangY)
                val baseGap = when (zoneHere.angle) {
                    WallAngle.ROOF -> zoneHere.overhangDepth * 1.15f + 0.42f
                    WallAngle.OVERHANG -> zoneHere.overhangDepth * 0.90f + 0.24f
                    WallAngle.STEEP -> zoneHere.overhangDepth * 0.40f + 0.10f
                    else -> 0.12f
                }
                hangSwingPhase += dt * (if (baseGap > 0.38f) 2.9f else 1.5f)
                val lateralSway = sin(hangSwingPhase * 0.72f) * (if (baseGap > 0.38f) 0.16f else 0.03f)
                val targetX = if (attachedHands.isNotEmpty()) {
                    (attachedHands.map { it.position.x }.average().toFloat() * 0.45f + lastBolt.x * 0.55f)
                } else {
                    lastBolt.x + lateralSway
                }
                val targetPelvis = Vec2(targetX, hangY)
                pelvisVel += ((targetPelvis - pelvis) * 7.5f - pelvisVel * 4.2f) * dt
                pelvis += pelvisVel * dt
                wallSwingOffset = if (attachedHands.isNotEmpty()) {
                    wallSwingOffset * (1f - (dt * 6f).coerceAtMost(1f)) + 0.06f * (dt * 6f).coerceAtMost(1f)
                } else if (baseGap > 0.36f) {
                    val swingNorm = (0.5f + 0.5f * cos(hangSwingPhase)).coerceIn(0f, 1f)
                    (0.08f + swingNorm * (baseGap - 0.08f)).coerceAtLeast(0.06f)
                } else {
                    baseGap * (0.78f + 0.22f * cos(hangSwingPhase))
                }
                ropeTension = if (attachedHands.isNotEmpty()) 0.70f else 0.85f
                torsoAngle += ((-pelvisVel.x * 0.10f).coerceIn(-0.18f, 0.18f) - torsoAngle) * (dt * 7f).coerceAtMost(1f)
                coreTension += (0.70f - coreTension) * (dt * 5f).coerceAtMost(1f)

                if (!hasPlacedBraceFeet && wallSwingOffset <= 0.46f) {
                    placeWallBraceFeet(hs)
                }
                val shoulderHalf = (SHOULDER_HALF_WIDTH * 0.95f * hs).coerceAtLeast(0.15f)
                for (type in LimbType.entries) {
                    val s = limbs[type] ?: continue
                    if (s.isDragging) continue
                    // Preserve any rock hold the climber already placed while safely hanging!
                    if (s.isAttached && s.attachedHoldId != "wall_brace") {
                        limbs[type] = s.copy(
                            stamina = (s.stamina + 4.5f * dt).coerceAtMost(100f),
                            loadShare = 0.05f,
                            isShaking = false,
                            shakeTimer = 0f
                        )
                        continue
                    }
                    val restTarget = if (type.isHand) {
                        clampToAnatomy(type, anchorFor(type) + Vec2(if (type.isLeft) -0.22f else 0.22f, -0.20f))
                    } else {
                        val side = if (type.isLeft) -1f else 1f
                        clampToAnatomy(type, Vec2(pelvis.x + side * shoulderHalf, (pelvis.y - 0.62f * hs).coerceAtLeast(GROUND_FLOOR_Y)))
                    }
                    limbs[type] = s.copy(
                        position = s.position.lerp(restTarget, (dt * 6f).coerceAtMost(1f)),
                        attachedHoldId = if (!type.isHand && wallSwingOffset <= 0.46f) "wall_brace" else s.attachedHoldId,
                        isSmearing = !type.isHand && wallSwingOffset <= 0.46f,
                        stamina = (s.stamina + 5.5f * dt).coerceAtMost(96f),
                        loadShare = if (!type.isHand) 0.04f else 0.02f,
                        isShaking = false,
                        shakeTimer = 0f
                    )
                }
                return
            } else {
                isHangingFromRope = false
            }
        }

        val balanceNorm = (skills.balance / 100f).coerceIn(0f, 1f)
        val coreNorm = (skills.muskelRumpf / 100f).coerceIn(0f, 1f)
        // Core tension comes from Rumpf muscles + Balance (not Flexibilität!)
        val targetTension = (footFactor * (0.50f + avgStamina * 0.28f + coreNorm * 0.30f + balanceNorm * 0.14f) / angle.gravityOutwardFactor.coerceAtLeast(0.85f))
            .coerceIn(0.42f, 1.0f)
        coreTension += (targetTension - coreTension) * (dt * 6.0f).coerceAtMost(1f)

        val shouldFall = attachedLimbs.size < 2 ||
            (attachedHands.isEmpty() && angle.ordinal >= WallAngle.VERTICAL.ordinal && dragLimb == null)

        if (shouldFall) {
            startFall()
            return
        }

        var desiredPelvis = computeEquilibriumPelvis(attachedHands, attachedFeet, angle)
        dragLimb?.let { dl ->
            val jv = activeJoystickVectors[dl] ?: Vec2()
            // Balance lets you safely lean sideways & forward/back to shift center of gravity!
            val leanScale = 0.12f + balanceNorm * 0.14f
            desiredPelvis += Vec2(jv.x * leanScale, jv.y * leanScale)
        }

        // Upper-arm & thigh strength relative to real body weight (kg) drives hip-lifting responsiveness
        val hsNow = heightScale.coerceIn(0.58f, 1.14f)
        val weightLoad = skills.weightLoadFactorFor(baseBodyKg, hsNow)
        val fallStrengthMult = 1f + fearPenalty * 0.08f
        val liftMuscle = (skills.muskelOberschenkel * 0.55f + skills.muskelOberarm * 0.45f) * strengthFactor * fallStrengthMult
        val hrStiffMult = if (heartRateBpm > 168f) 0.84f else 1.0f
        val strengthToWeight = ((0.56f + (liftMuscle / 100f) * 1.34f) / weightLoad).coerceIn(0.46f, 1.86f)
        val stiffness = (if (attachedLimbs.size >= 3) 36f else 26f) * (0.76f + coreTension * 0.34f) * strengthToWeight * hrStiffMult
        val damping = if (attachedLimbs.size >= 3) 10.5f else 8.2f
        val accel = (desiredPelvis - pelvis) * stiffness - pelvisVel * damping
        pelvisVel += accel * dt
        pelvis += pelvisVel * dt

        pelvis = Vec2(
            pelvis.x.coerceIn(0.8f, route.widthMeters - 0.8f),
            pelvis.y.coerceIn(0.85f, route.heightMeters - 0.7f)
        )

        enforceRigidBoneConstraints()

        val currentHeight = chestPos().y
        if (currentHeight > maxHeightReached) maxHeightReached = currentHeight

        val targetTilt = computeTorsoTilt(attachedHands, attachedFeet)
        val balanceWobbleScale = (1.35f - balanceNorm * 0.90f).coerceIn(0.35f, 1.35f)
        val wobble = if (attachedLimbs.size < 4) sin(elapsedMs * 0.0085f) * 0.032f * balanceWobbleScale else 0f
        val tiltAccel = (targetTilt + wobble - torsoAngle) * (36f * (0.76f + coreTension * 0.34f)) - torsoAngularVel * 10.5f
        torsoAngularVel += tiltAccel * dt
        torsoAngle = (torsoAngle + torsoAngularVel * dt).coerceIn(-0.22f, 0.22f)

        enforceRigidBoneConstraints()

        updateLoadAndFatigue(dt, angle, chestSample.slopeDegrees, attachedHands, attachedFeet)
        recordTrainingTelemetry(dt, angle, chestSample.slopeDegrees, avgStamina, attachedLimbs)

        // Top-Rope requires holding the top hold for 1.0 full second;
        // Level 2 Cove requires reaching the RIGHT-HAND top rock plateau before cheering & jumping;
        // other non-clipping modes complete on arrival.
        if (!hasClippingUI) {
            val topTargetX = route.anchorBolt.x
            val topTargetY = route.anchorBolt.y
            val handAtTop = limbs.values.any { it.type.isHand && it.isAttached && it.position.y >= topTargetY - 0.65f }
            if (isTopRope) {
                if (handAtTop) {
                    topHoldTimer = (topHoldTimer + dt).coerceAtMost(1.0f)
                    if (topHoldTimer >= 1.0f) {
                        clipBolt(route.anchorBolt.id, isAnchor = true)
                    }
                } else {
                    topHoldTimer = (topHoldTimer - dt * 1.4f).coerceAtLeast(0f)
                }
            } else if (currentHeight >= topTargetY - 0.45f || (handAtTop && pelvis.y >= topTargetY - 1.1f)) {
                clipBolt(route.anchorBolt.id, isAnchor = true)
            }
        }
    }

    /**
     * Position-Based Dynamics rigid bone solver:
     * Pulls pelvis strictly inside the reachable sphere of every attached hand and foot so
     * NO bone can ever stretch like rubber during climbing, dyno flicks, or high-steps.
     */
    private fun enforceRigidBoneConstraints() {
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val maxArm = (ARM_UPPER_LEN + ARM_LOWER_LEN) * 0.978f * hs
        val maxLeg = (LEG_UPPER_LEN + LEG_LOWER_LEN) * 0.978f * hs

        repeat(5) {
            for (type in LimbType.entries) {
                val ls = limbs[type] ?: continue
                if (!ls.isAttached || ls.isDragging) continue
                val anchor = anchorFor(type)
                val maxLen = if (type.isHand) maxArm else maxLeg
                val diff = ls.position - anchor
                val dist = diff.length()
                if (dist > maxLen && dist > 1e-4f) {
                    val pull = diff * ((dist - maxLen) / dist)
                    pelvis += pull * (if (type.isHand) 0.58f else 0.42f)
                }
            }
            val minPelvisY = if (isStandingOnGround) 0.70f * hs else 0.75f
            pelvis = Vec2(
                pelvis.x.coerceIn(0.6f, route.widthMeters - 0.6f),
                pelvis.y.coerceIn(minPelvisY, route.heightMeters - 0.65f)
            )
        }

        // Final hard guarantee: if opposing holds still exceed rigid anatomical span,
        // clamp the limb endpoint strictly onto the rigid bone sphere (zero rubber stretch!).
        for (type in LimbType.entries) {
            val ls = limbs[type] ?: continue
            val anchor = anchorFor(type)
            val maxLen = if (type.isHand) maxArm else maxLeg
            val diff = ls.position - anchor
            val dist = diff.length()
            if (dist > maxLen && dist > 1e-4f) {
                val rigidPos = anchor + diff * (maxLen / dist)
                limbs[type] = ls.copy(position = rigidPos)
            }
        }
    }

    private fun computeEquilibriumPelvis(
        attachedHands: List<LimbState>,
        attachedFeet: List<LimbState>,
        angle: WallAngle
    ): Vec2 {
        val avgHandX = if (attachedHands.isNotEmpty()) attachedHands.map { it.position.x }.average().toFloat() else null
        val avgHandY = if (attachedHands.isNotEmpty()) attachedHands.map { it.position.y }.average().toFloat() else null
        val avgFootX = if (attachedFeet.isNotEmpty()) attachedFeet.map { it.position.x }.average().toFloat() else null
        val avgFootY = if (attachedFeet.isNotEmpty()) attachedFeet.map { it.position.y }.average().toFloat() else null

        val targetX = when {
            avgHandX != null && avgFootX != null -> avgHandX * 0.55f + avgFootX * 0.45f
            avgHandX != null -> avgHandX
            avgFootX != null -> avgFootX
            else -> pelvis.x
        }

        val sag = (when (angle) {
            WallAngle.SLAB -> 0.02f
            WallAngle.VERTICAL -> 0.05f
            WallAngle.STEEP -> 0.08f
            WallAngle.OVERHANG -> 0.11f
            WallAngle.ROOF -> 0.14f
        }) * (1.16f - coreTension * 0.40f)

        val targetY = when {
            avgHandY != null && avgFootY != null -> {
                val mid = (avgFootY + 0.72f) * 0.58f + (avgHandY - 0.72f) * 0.42f
                val minY = avgFootY + 0.34f
                val maxY = avgHandY - 0.40f
                if (minY <= maxY) {
                    (mid - sag).coerceIn(minY, maxY)
                } else {
                    ((minY + maxY) * 0.5f - sag * 0.5f).coerceAtLeast(0.85f)
                }
            }
            avgHandY != null -> avgHandY - 0.86f - sag
            avgFootY != null -> avgFootY + 0.68f
            else -> pelvis.y
        }

        return Vec2(targetX, targetY)
    }

    private fun computeTorsoTilt(
        attachedHands: List<LimbState>,
        attachedFeet: List<LimbState>
    ): Float {
        var tilt = 0f
        if (attachedHands.size == 1) {
            val h = attachedHands.first()
            tilt += ((h.position.x - pelvis.x) * 0.22f).coerceIn(-0.14f, 0.14f)
        }
        dragLimb?.let { dl ->
            val jv = activeJoystickVectors[dl] ?: Vec2()
            tilt += jv.x * 0.09f
        }
        if (attachedFeet.size == 1) {
            val f = attachedFeet.first()
            tilt += ((pelvis.x - f.position.x) * 0.10f).coerceIn(-0.10f, 0.10f)
        }
        return tilt.coerceIn(-0.20f, 0.20f)
    }

    private fun updateLoadAndFatigue(
        dt: Float,
        angle: WallAngle,
        localSlopeDeg: Int,
        attachedHands: List<LimbState>,
        attachedFeet: List<LimbState>
    ) {
        val totalHandShare = when {
            attachedHands.isEmpty() -> 0f
            attachedFeet.isEmpty() -> 1f
            else -> angle.handLoadBias.coerceIn(0.28f, 0.90f)
        }
        val totalFootShare = if (attachedFeet.isEmpty()) 0f else (1f - totalHandShare)

        val handLoadEach = if (attachedHands.isNotEmpty()) totalHandShare / attachedHands.size else 0f
        val footLoadEach = if (attachedFeet.isNotEmpty()) totalFootShare / attachedFeet.size else 0f
        val slopePenalty = ((localSlopeDeg - 82f) / 38f).coerceIn(0.75f, 2.0f)

        for (type in LimbType.entries) {
            val state = limbs[type] ?: continue
            var newStamina = state.stamina
            var newShakeTimer = (state.shakeTimer - dt).coerceAtLeast(0f)
            var newBoostTimer = (state.shakeBoostTimer - dt).coerceAtLeast(0f)
            var newSlipWarn = (state.slipWarningTimer - dt).coerceAtLeast(0f)
            var newIsShaking = state.isShaking && newShakeTimer > 0f
            var newShakePhase = if (newIsShaking) state.shakePhase + dt * 36f else 0f
            var newAttachedId = state.attachedHoldId
            var newSmearing = state.isSmearing
            var load = 0f
            var gripQuality = state.gripQuality

            if (newIsShaking) {
                val endRecBoost = 0.76f + (skills.ausdauer / 100f) * 0.85f
                newStamina = (newStamina + (if (type.isHand) 32f else 28f) * endRecBoost * dt).coerceAtMost(100f)
                if (random.nextFloat() < 0.14f) spawnChalkBurst(state.position, 1, 0.45f)
            } else if (state.isDragging || !state.isAttached) {
                val endRecBoost = 0.82f + (skills.ausdauer / 100f) * 0.65f
                newStamina = (newStamina + (if (state.isDragging) 10.5f else 13f) * endRecBoost * dt).coerceAtMost(100f)
            } else {
                val liveDirForce = computeLimbForceOnRockDir(state.position, type.isHand)
                val liveDirGrip = rockSurface.sampleDirectionalGrip(state.position.x, state.position.y, liveDirForce, type.isHand)
                gripQuality = liveDirGrip.grip
                val boostFactor = if (newBoostTimer > 0f) 0.52f else 1.0f
                load = if (type.isHand) handLoadEach else footLoadEach
                val flexNorm = (skills.gelenkigkeit / 100f).coerceIn(0f, 1f)
                val highFootBonus = if (!type.isHand && state.position.y > pelvis.y - 0.55f) (0.86f - flexNorm * 0.28f) else 1.0f

                val isRestingLedge = gripQuality >= 0.72f &&
                    angle.ordinal <= WallAngle.VERTICAL.ordinal &&
                    load < 0.42f

                if (isRestingLedge) {
                    val restBonus = 0.80f + (skills.ausdauer / 100f) * 0.90f
                    newStamina = (newStamina + 5.6f * restBonus * dt).coerceAtMost(100f)
                } else {
                    // Balance actively relieves hands/forearms by transferring load onto secure feet!
                    val balNorm = (skills.balance / 100f).coerceIn(0f, 1f)
                    val enduranceFactor = (1.42f - (skills.ausdauer / 100f) * 0.96f).coerceIn(0.46f, 1.42f)
                    val balancePenalty = if (attachedHands.size + attachedFeet.size < 4) {
                        (1.44f - balNorm * 0.56f).coerceIn(0.88f, 1.44f)
                    } else 1.0f
                    val balanceArmRelief = if (type.isHand && attachedFeet.isNotEmpty()) (1.0f - balNorm * 0.30f) else 1.0f
                    // Fixed Top-Rope bug: runoutM ONLY applies on lead climbs (!isTopRope) or unroped climbing!
                    val lastBoltY = highestClippedBolt()?.y ?: 0.5f
                    val runoutM = if (hasRope && !isTopRope) (pelvis.y - lastBoltY).coerceAtLeast(0f) else 0f
                    val exposurePenalty = if (runoutM > 1.6f) (runoutM - 1.6f) * 0.14f else 0f
                    val effectiveMut = (skills.mut - fearPenalty * 28f).coerceIn(0f, 100f)
                    val courageMult = if (angle.ordinal >= WallAngle.STEEP.ordinal || exposurePenalty > 0f) {
                        ((1.30f + exposurePenalty) - (effectiveMut / 100f) * 0.62f).coerceIn(0.68f, 1.55f)
                    } else 1.0f
                    val evalGrip = evaluateEffectiveGrip(gripQuality, type.isHand)
                    val baseDrain = ((1.15f - evalGrip) * 16.5f).coerceIn(1.8f, 18.0f)
                    val fallStrengthMult = 1f + fearPenalty * 0.08f
                    val muscleForLimb = (if (type.isHand) {
                        skills.muskelUnterarm * 0.60f + skills.muskelOberarm * 0.40f
                    } else {
                        skills.muskelWaden * 0.55f + skills.muskelOberschenkel * 0.45f
                    }) * strengthFactor * fallStrengthMult
                    val strengthRelief = (1.30f - (muscleForLimb / 100f) * 0.56f).coerceIn(0.72f, 1.30f)
                    val weightLoad = skills.weightLoadFactorFor(baseBodyKg, heightScale.coerceIn(0.85f, 1.16f))
                    val effectiveLoad = (load * 2.15f * weightLoad * strengthRelief * balanceArmRelief).coerceIn(0.24f, 3.0f)
                    val drain = baseDrain * effectiveLoad * angle.fatigueMultiplier *
                        slopePenalty * 0.38f * boostFactor * highFootBonus *
                        enduranceFactor * balancePenalty * courageMult
                    newStamina = (newStamina - drain * dt).coerceAtLeast(0f)
                }

                // Exhaustion triggers automatic shake-out (detaching that limb's load so remaining limbs must compensate!)
                if (newStamina <= 0.1f) {
                    newAttachedId = null
                    newSmearing = false
                    newIsShaking = true
                    newShakeTimer = 1.05f
                    newShakePhase = 0f
                    newSlipWarn = 1.0f
                    newStamina = 10f
                    screenShake = 0.5f
                    spawnChalkBurst(state.position, 6, 1.1f)
                    addCallout(
                        if (type.isHand) "Erschöpft — Auto-Schütteln!" else "Bein zittert — Entlastet!",
                        state.position + Vec2(0f, 0.34f),
                        CalloutStyle.WARNING
                    )
                    pendingEvents += ClimbingEvent.LimbSlipped(type)
                    pelvisVel += Vec2((random.nextFloat() - 0.5f) * 0.9f, -1.5f)
                }
            }

            var newPos = state.position
            if (!state.isDragging && newAttachedId == null && !newSmearing) {
                val dangleTarget = clampToAnatomy(
                    type,
                    anchorFor(type) + Vec2(if (type.isLeft) -0.22f else 0.22f, if (type.isHand) -0.42f else -0.78f)
                )
                newPos = state.position.lerp(dangleTarget, (dt * 6.5f).coerceAtMost(1f))
            }

            limbs[type] = state.copy(
                position = newPos,
                attachedHoldId = newAttachedId,
                isSmearing = newSmearing,
                stamina = newStamina,
                isShaking = newIsShaking,
                shakeTimer = newShakeTimer,
                shakePhase = newShakePhase,
                shakeBoostTimer = newBoostTimer,
                slipWarningTimer = newSlipWarn,
                loadShare = load,
                gripQuality = gripQuality
            )
        }
    }

    private fun startFall() {
        phase = ClimbPhase.FALLING
        falls++
        fallCatchTimer = 0f
        dragLimb = null
        holdingRopeLimb = null
        ropeTargetBolt = null
        isStandingOnGround = false
        isHangingFromRope = false
        activeJoystickVectors.clear()
        dragTargetPositions.clear()
        val bolt = highestClippedBolt()
        if (bolt != null) {
            // Realistic lead fall distance: ~2x fall distance above bolt plus elastic dynamic rope stretch!
            val aboveBolt = (pelvis.y - bolt.y).coerceAtLeast(0f)
            val dropBelowBolt = (aboveBolt * 1.15f + 0.95f).coerceIn(1.05f, 3.85f)
            ropeLength = dropBelowBolt
        } else {
            ropeLength = 99f // No clipped bolt yet — fall to the ground/crash pad
        }
        val zone = route.zoneAt(pelvis.y)
        wallSwingOffset = if (zone.angle.ordinal >= WallAngle.OVERHANG.ordinal) zone.overhangDepth * 0.65f + 0.16f else 0.10f
        // Fall severity drives adrenaline spike (Mut drops, Kraft rises minimally) decaying linearly over 40s
        val fallDist = if (hasRope && !isTopRope && bolt != null) {
            (pelvis.y - bolt.y).coerceAtLeast(0f) + (ropeLength * 0.50f)
        } else {
            pelvis.y.coerceAtLeast(0.5f)
        }
        val severity = (fallDist / 4.2f).coerceIn(0.22f, 1.0f)
        if (fallDist > 1.35f) {
            hadHardFall = true
            trainPeakHeightAtFall = maxOf(trainPeakHeightAtFall, pelvis.y)
        }
        val activeBefore = if (fallAdrenalineTimer > 0f) {
            fallSeverityPeak * (fallAdrenalineTimer / 40f).coerceIn(0f, 1f)
        } else 0f
        fallSeverityPeak = maxOf(activeBefore, severity).coerceIn(0f, 1f)
        fallAdrenalineTimer = 40f
        fearPenalty = fallSeverityPeak
        adrenalineLevel = maxOf(adrenalineLevel, fallSeverityPeak).coerceAtMost(1.0f)

        screenShake = (0.45f + severity * 0.55f).coerceIn(0.45f, 1.0f)
        pendingEvents += ClimbingEvent.FallStarted

        for (type in LimbType.entries) {
            val s = limbs[type] ?: continue
            limbs[type] = s.copy(attachedHoldId = null, isSmearing = false, isDragging = false, isShaking = false)
        }
    }

    private fun stepFallPhysics(dt: Float) {
        val clippedBolt = highestClippedBolt()
        val anchorPos = clippedBolt?.position ?: Vec2(pelvis.x, 0.2f)
        pelvisVel += Vec2(0f, -GRAVITY) * dt
        pelvis += pelvisVel * dt

        val groundY = 0.85f
        val distToAnchor = pelvis.distanceTo(anchorPos)
        if (hasRope && clippedBolt != null && pelvis.y < anchorPos.y && distToAnchor >= ropeLength) {
            val dir = (pelvis - anchorPos).normalized()
            val stretch = distToAnchor - ropeLength
            val springForce = stretch * 32f
            ropeTension = (0.35f + stretch * 2.2f).coerceIn(0.35f, 1.0f)
            pelvisVel -= dir * (springForce * dt)
            pelvisVel *= 0.94f
            torsoAngularVel += (-pelvisVel.x * 0.48f - torsoAngle * 6.5f) * dt
            torsoAngle = (torsoAngle + torsoAngularVel * dt).coerceIn(-0.28f, 0.28f)
            if (fallCatchTimer == 0f) {
                screenShake = 0.9f
                pendingEvents += ClimbingEvent.RopeCaught
            }
            fallCatchTimer += dt
            if (fallCatchTimer > 0.88f) {
                phase = ClimbPhase.CAUGHT_ON_ROPE
                placeWallBraceFeet(heightScale.coerceIn(0.58f, 1.14f))
            }
        } else if (pelvis.y <= groundY) {
            pelvis = Vec2(pelvis.x, groundY)
            pelvisVel = Vec2(pelvisVel.x * 0.45f, 0f)
            ropeTension = 0f
            phase = ClimbPhase.CAUGHT_ON_ROPE
            pendingEvents += ClimbingEvent.RopeCaught
        } else {
            // Free-fall above the catch point: slack rope!
            ropeTension = (ropeTension - dt * 6f).coerceAtLeast(0f)
        }

        for (type in LimbType.entries) {
            val s = limbs[type] ?: continue
            val trailTarget = clampToAnatomy(
                type,
                anchorFor(type) + Vec2(if (type.isLeft) -0.28f else 0.28f, if (type.isHand) 0.28f else -0.60f)
            )
            limbs[type] = s.copy(position = s.position.lerp(trailTarget, (dt * 7f).coerceAtMost(1f)))
        }
    }

    private fun stepCaughtSwing(dt: Float) {
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val clippedBolt = highestClippedBolt()
        if (clippedBolt != null) {
            val anchorPos = clippedBolt.position
            // Settle realistically DEEP below the last clipped quickdraw with taut static load!
            val restPos = Vec2(anchorPos.x, (anchorPos.y - ropeLength * 0.92f).coerceAtLeast(0.88f))
            val accel = (restPos - pelvis) * 7.0f - pelvisVel * 4.4f
            pelvisVel += accel * dt
            pelvis += pelvisVel * dt
            val speedLoad = (pelvisVel.length() * 0.08f).coerceAtMost(0.18f)
            ropeTension = (0.80f + speedLoad).coerceIn(0.76f, 0.98f)
        } else {
            ropeTension = (ropeTension - dt * 5f).coerceAtLeast(0f)
        }
        torsoAngle += (-torsoAngle) * (dt * 5.5f)
        val shoulderHalf = (SHOULDER_HALF_WIDTH * 0.95f * hs).coerceAtLeast(0.15f)
        for (type in LimbType.entries) {
            val s = limbs[type] ?: continue
            val hangTarget = if (type.isHand) {
                clampToAnatomy(type, anchorFor(type) + Vec2(if (type.isLeft) -0.22f else 0.22f, -0.20f))
            } else {
                // Automatically set feet shoulder-width apart on the wall after a fall!
                val side = if (type.isLeft) -1f else 1f
                clampToAnatomy(type, Vec2(pelvis.x + side * shoulderHalf, (pelvis.y - 0.62f * hs).coerceAtLeast(GROUND_FLOOR_Y)))
            }
            limbs[type] = s.copy(
                position = s.position.lerp(hangTarget, (dt * 6f).coerceAtMost(1f)),
                attachedHoldId = if (!type.isHand && clippedBolt != null) "wall_brace" else null,
                isSmearing = !type.isHand && clippedBolt != null,
                loadShare = if (!type.isHand) 0.04f else 0f
            )
        }
        // Sitting in the rope requires minimal muscular effort: heart rate drops & muscles recover!
        val support = if (clippedBolt != null) 0.92f else 0.65f
        updateHeartRate(dt, totalMuscleWork = 0.05f, moveBump = 0f, ropeSupport = support)
        val recBoost = (0.76f + (skills.ausdauer / 100f) * 0.70f) * 1.45f
        muscleForearmEnergy = (muscleForearmEnergy + 5.6f * recBoost * dt).coerceIn(0f, 100f)
        muscleUpperArmEnergy = (muscleUpperArmEnergy + 5.2f * recBoost * dt).coerceIn(0f, 100f)
        muscleThighEnergy = (muscleThighEnergy + 5.2f * recBoost * dt).coerceIn(0f, 100f)
        muscleCalfEnergy = (muscleCalfEnergy + 4.8f * recBoost * dt).coerceIn(0f, 100f)
        muscleCoreEnergy = (muscleCoreEnergy + 5.5f * recBoost * dt).coerceIn(0f, 100f)
    }

    private fun updateHeartRate(dt: Float, totalMuscleWork: Float, moveBump: Float, ropeSupport: Float) {
        val enduranceNorm = (skills.ausdauer / 100f).coerceIn(0f, 1f)
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val weightLoad = skills.weightLoadFactorFor(baseBodyKg, hs)
        val isShakingAny = limbs.values.any { it.isShaking }
        val supportRelief = (1f - ropeSupport * 0.85f).coerceIn(0.12f, 1.0f)
        val restDrop = when {
            ropeSupport >= 0.70f -> -0.58f
            ropeSupport >= 0.25f -> -0.32f * (ropeSupport / 0.70f)
            isShakingAny || isStandingOnGround -> -0.45f
            else -> 0f
        }
        val targetHr = 72f + (
            (totalMuscleWork + moveBump) * supportRelief * (1.38f - enduranceNorm * 0.62f) * weightLoad * 66f +
                adrenalineLevel * 34f +
                restDrop * 44f
            )
        val hrRate = if (targetHr > heartRateBpm) 0.65f else (0.58f + ropeSupport * 0.45f) * (0.8f + enduranceNorm * 0.6f)
        heartRateBpm = (heartRateBpm + (targetHr.coerceIn(66f, 198f) - heartRateBpm) * (dt * hrRate).coerceAtMost(1f)).coerceIn(66f, 198f)
    }

    private fun clipBolt(boltId: String, isAnchor: Boolean) {
        if (!clippedBolts.add(boltId)) return
        val bolt = route.bolts.firstOrNull { it.id == boltId } ?: return
        SoundEffects.playCarabinerClick()
        spawnSparkBurst(bolt.position, if (isAnchor) 12 else 8)
        pendingEvents += ClimbingEvent.BoltClipped(boltId, isAnchor)
        if (isAnchor) {
            phase = ClimbPhase.SUMMIT
            addCallout("TOP!", bolt.position + Vec2(0f, 0.45f), CalloutStyle.GOLD)
            pendingEvents += ClimbingEvent.SummitReached
        } else {
            trainBoltsClipped++
            addCallout("Klick! Exe geklippt", bolt.position + Vec2(0f, 0.35f), CalloutStyle.POSITIVE)
        }
    }

    private fun recordTrainingTelemetry(
        dt: Float,
        angle: WallAngle,
        localSlopeDeg: Int,
        avgStaminaNorm: Float,
        attachedLimbs: List<LimbState>
    ) {
        val isMoving = dragLimb != null || pelvisVel.length() > 0.08f
        val attachedHands = attachedLimbs.filter { it.type.isHand }
        val attachedFeet = attachedLimbs.filter { !it.type.isHand }
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        val weightLoad = skills.weightLoadFactorFor(baseBodyKg, hs)

        // Check if climber overcame the hard passage after a fall (decay is strictly linear over 40s in advancePhysicsTick)
        if (hadHardFall) {
            trainCalmAfterFallSeconds += dt
            if (pelvis.y > trainPeakHeightAtFall + 0.9f) {
                overcameFallCrux = true
            }
        }

        // Fixed Top-Rope bug: runout only counts on lead (!isTopRope) or unroped climbing!
        val lastBoltY = highestClippedBolt()?.y ?: 0.5f
        val runoutM = if (hasRope && !isTopRope) (pelvis.y - lastBoltY).coerceAtLeast(0f) else 0f
        if (runoutM > trainMaxRunoutMeters) trainMaxRunoutMeters = runoutM
        val isOverhangLip = angle.ordinal >= WallAngle.OVERHANG.ordinal && localSlopeDeg in 90..118
        val isTinyFoot = attachedFeet.any { it.gripQuality < 0.48f }
        val isExposed = runoutM > 1.35f ||
            isOverhangLip ||
            (!hasRope && pelvis.y > 2.0f) ||
            (isTinyFoot && angle.ordinal >= WallAngle.VERTICAL.ordinal)
        if (isExposed) trainCourageSeconds += dt
        if (isOverhangLip) trainOverhangLipSeconds += dt
        if (isTinyFoot) trainSmallFootSeconds += dt

        // Hidden adrenaline (merged directly into heart rate & clip tremor — never shown separately!)
        val mutNorm = (skills.mut / 100f).coerceIn(0f, 1f)
        val targetAdrenaline = maxOf(
            ((runoutM - 0.8f).coerceAtLeast(0f) / 3.0f) * 0.52f +
                (if (!hasRope && pelvis.y > 1.8f) 0.34f else 0f) +
                (if (isOverhangLip) 0.22f else 0f) +
                (if (isTinyFoot) 0.14f else 0f),
            0f
        ) * (1.28f - mutNorm * 0.72f)
        val combinedTargetAdr = maxOf(targetAdrenaline, fearPenalty * 0.92f).coerceIn(0f, 1f)
        val adrRate = if (combinedTargetAdr > adrenalineLevel) 2.2f else 1.2f
        adrenalineLevel += (combinedTargetAdr - adrenalineLevel) * (dt * adrRate).coerceAtMost(1f)

        // Compute per-muscle-group energy drain/recovery & track real training load per muscle!
        val isShakingAny = limbs.values.any { it.isShaking }
        val handGripAvg = if (attachedHands.isEmpty()) 1f else attachedHands.map { it.gripQuality }.average().toFloat()
        val footGripAvg = if (attachedFeet.isEmpty()) 1f else attachedFeet.map { it.gripQuality }.average().toFloat()
        val highStepActive = attachedFeet.any { it.position.y >= pelvis.y - 0.54f * hs }

        val ropeSupport = when {
            isHangingFromRope -> 0.82f
            ropeTension > 0.15f -> (ropeTension * 0.72f).coerceIn(0f, 0.72f)
            else -> 0f
        }
        val loadRelief = 1f - ropeSupport * 0.80f
        val forearmLoad = if (attachedHands.isNotEmpty()) ((1.1f - handGripAvg) * 1.4f + 0.35f) * angle.handLoadBias * weightLoad * loadRelief else 0f
        val upperArmLoad = if (attachedHands.isNotEmpty()) ((if (isMoving) 1.1f else 0.55f) * angle.fatigueMultiplier * weightLoad * loadRelief) else 0f
        val thighLoad = if (attachedFeet.isNotEmpty()) ((if (highStepActive) 1.3f else 0.55f) * (if (isMoving) 1.25f else 0.55f) * weightLoad * loadRelief) else 0f
        val calfLoad = if (attachedFeet.isNotEmpty()) ((1.05f - footGripAvg) * 1.55f + 0.25f) * weightLoad * loadRelief else 0f
        val coreLoad = (if (attachedLimbs.size < 4 || angle.ordinal >= WallAngle.STEEP.ordinal) {
            (angle.gravityOutwardFactor * (if (attachedLimbs.size < 4) 1.15f else 0.65f) * weightLoad)
        } else 0.15f) * loadRelief

        val uaRel = 1.25f - (skills.muskelUnterarm / 100f) * 0.55f
        val oaRel = 1.25f - (skills.muskelOberarm / 100f) * 0.55f
        val osRel = 1.25f - (skills.muskelOberschenkel / 100f) * 0.55f
        val wdRel = 1.25f - (skills.muskelWaden / 100f) * 0.55f
        val ruRel = 1.25f - (skills.muskelRumpf / 100f) * 0.55f
        val recBoost = (0.76f + (skills.ausdauer / 100f) * 0.70f) * (if (isShakingAny) 2.2f else 1.0f) * (1f + ropeSupport * 0.65f)

        muscleForearmEnergy = if (forearmLoad > 0.25f && !isShakingAny && !isHangingFromRope) (muscleForearmEnergy - forearmLoad * uaRel * 3.1f * dt).coerceIn(0f, 100f) else (muscleForearmEnergy + 5.5f * recBoost * dt).coerceIn(0f, 100f)
        muscleUpperArmEnergy = if (upperArmLoad > 0.35f && !isShakingAny && !isHangingFromRope) (muscleUpperArmEnergy - upperArmLoad * oaRel * 2.5f * dt).coerceIn(0f, 100f) else (muscleUpperArmEnergy + 5.0f * recBoost * dt).coerceIn(0f, 100f)
        muscleThighEnergy = if (thighLoad > 0.45f && !isHangingFromRope) (muscleThighEnergy - thighLoad * osRel * 2.0f * dt).coerceIn(0f, 100f) else (muscleThighEnergy + 5.2f * recBoost * dt).coerceIn(0f, 100f)
        muscleCalfEnergy = if (calfLoad > 0.35f && !isHangingFromRope) (muscleCalfEnergy - calfLoad * wdRel * 2.4f * dt).coerceIn(0f, 100f) else (muscleCalfEnergy + 5.0f * recBoost * dt).coerceIn(0f, 100f)
        muscleCoreEnergy = if (coreLoad > 0.40f && !isHangingFromRope) (muscleCoreEnergy - coreLoad * ruRel * 2.3f * dt).coerceIn(0f, 100f) else (muscleCoreEnergy + 5.4f * recBoost * dt).coerceIn(0f, 100f)

        trainLoadForearm += forearmLoad * dt
        trainLoadUpperArm += upperArmLoad * dt
        trainLoadThigh += thighLoad * dt
        trainLoadCalf += calfLoad * dt
        trainLoadCore += coreLoad * dt
        if (attachedHands.any { it.gripQuality < 0.54f }) trainSmallHoldLoad += dt * 0.45f

        // Heart rate (Puls) from muscular work vs Ausdauer — drops smoothly when sitting/supported in rope!
        val totalMuscleWork = (forearmLoad + upperArmLoad + thighLoad + calfLoad + coreLoad) * 0.24f
        val moveBump = if (isMoving && !isHangingFromRope) 0.30f else 0.0f
        updateHeartRate(dt, totalMuscleWork = totalMuscleWork, moveBump = moveBump, ropeSupport = ropeSupport)

        trainHrSum += heartRateBpm
        trainHrTicks++
        when (currentHrZone()) {
            HeartRateZone.LOW -> trainLowHrSeconds += dt
            HeartRateZone.OPTIMAL -> trainOptimalHrSeconds += dt
            HeartRateZone.HIGH -> trainHighHrSeconds += dt
        }

        // Only count real climbing time when actually moving or working under load (no idle ledge farming!)
        if (isMoving || forearmLoad > 0.3f || angle.ordinal >= WallAngle.STEEP.ordinal) {
            trainActiveSeconds += dt
        }
        val slopeFactor = ((localSlopeDeg - 70f) / 45f).coerceIn(0.45f, 1.9f)
        val effortTick = (angle.fatigueMultiplier * slopeFactor * (1.28f - avgStaminaNorm * 0.55f)).coerceIn(0.3f, 2.8f)
        trainEffortScoreSum += effortTick * dt
        if (avgStaminaNorm < 0.58f) trainLowStaminaSeconds += dt
        if (angle.ordinal >= WallAngle.STEEP.ordinal || localSlopeDeg >= 98) trainSteepSeconds += dt

        // Balance training time: controlled 2-/3-point moves or slab balance (NOT idle 4-point rest)
        if ((attachedLimbs.size in 2..3 && !isShakingAny) || (angle == WallAngle.SLAB && isMoving)) {
            trainBalanceSeconds += dt
        }

        // Dehnung / Flexibility relative to the climber's OWN personal flexibility limit (not idle hanging!)
        val flexNorm = (skills.gelenkigkeit / 100f).coerceIn(0f, 1f)
        val personalMaxHighStep = (-0.26f + flexNorm * 0.46f) * hs
        val maxLeg = (LEG_UPPER_LEN + LEG_LOWER_LEN) * hs
        var frameMaxStretch = 0f
        var nearPersonalLimit = false
        for (l in attachedFeet) {
            val anchor = anchorFor(l.type)
            val span = l.position.distanceTo(anchor)
            val ratio = (span / maxLeg).coerceIn(0f, 1.05f)
            if (ratio > frameMaxStretch) frameMaxStretch = ratio
            if (l.position.y - anchor.y >= personalMaxHighStep - 0.14f * hs) {
                nearPersonalLimit = true
            }
        }
        val lf = limbs[LimbType.LEFT_FOOT]?.position
        val rf = limbs[LimbType.RIGHT_FOOT]?.position
        val personalWideSpread = (0.32f + flexNorm * 0.42f) * maxLeg * 1.15f
        val wideFootSpan = lf != null && rf != null && lf.distanceTo(rf) >= personalWideSpread
        if (frameMaxStretch > trainMaxStretchRatio) trainMaxStretchRatio = frameMaxStretch
        if (nearPersonalLimit || highStepActive) trainHighStepSeconds += dt
        if (nearPersonalLimit || wideFootSpan) {
            trainStretchSeconds += dt
        }
    }

    /**
     * Evaluates the climbing session across all 5 dimensions (Bewegungen, Anstrengung, Mut, Ausdauer, Dehnung),
     * computing individual gains for skills, all 5 muscle groups, and optimal-zone fat loss.
     */
    fun buildTrainingReport(isSummit: Boolean): ClimbTrainingReport = synchronized(lock) {
        val diffMult = 0.78f + route.difficultyLevel * 0.16f
        val progressRatio = (maxHeightReached / route.anchorBolt.y.coerceAtLeast(2.0f)).coerceIn(0f, 1f)
        val completionMult = if (isSummit) 1.0f else (0.35f + progressRatio * 0.45f)

        val hasMeaningfulClimb = isSummit || trainTotalMoves >= 2 || trainActiveSeconds >= 6f || falls > 0
        if (!hasMeaningfulClimb) {
            return@synchronized ClimbTrainingReport(
                routeName = route.name,
                grade = route.grade,
                isSummit = false,
                movementScore = 0,
                effortScore = 0,
                courageScore = 0,
                enduranceScore = 0,
                stretchScore = 0,
                totalMoves = trainTotalMoves,
                dynamicMoves = trainDynamicMoves,
                maxRunoutMeters = trainMaxRunoutMeters,
                shakeOuts = trainShakeOuts,
                activeClimbSeconds = trainActiveSeconds,
                skillGains = emptyMap(),
                categories = emptyList()
            )
        }

        // 1. Bewegungen -> Balance (2-/3-point/slab control) & Konzentration (clean first-try streaks)
        val precisionRatio = if (trainTotalMoves > 0) (trainCleanMoves.toFloat() / trainTotalMoves) else 0f
        val slipPenalty = (trainSlipsCount * 7).coerceAtMost(32)
        val balancePts = ((trainBalanceSeconds / 16f) * 58f + (trainTotalMoves / 14f) * 32f).coerceIn(10f, 90f)
        val focusPts = (precisionRatio * 68f + (trainMaxCleanStreak * 4f).coerceAtMost(28f) - slipPenalty).coerceIn(10f, 100f)
        val movementScore = ((balancePts + focusPts) * 0.5f).toInt().coerceIn(10, 100)

        // 2. Anstrengung -> 5 separate muscle groups + hand-only Griffkraft
        val effortIntensity = ((trainEffortScoreSum / 26f) * 56f).coerceIn(8f, 58f)
        val steepBonus = ((trainSteepSeconds / 14f) * 24f).coerceIn(0f, 24f)
        val workBonus = ((trainLoadUpperArm + trainLoadThigh + trainLoadForearm) / 36f * 20f).coerceIn(0f, 20f)
        val effortScore = (effortIntensity + steepBonus + workBonus + if (isSummit) 8f else 0f)
            .toInt().coerceIn(10, 100)

        // 3. Mut -> Runout (lead only!), overhang lips, tiny footholds, moderate post-fall grit (NOT fall farming!)
        val runoutPts = ((trainMaxRunoutMeters / 2.6f) * 36f).coerceIn(0f, 36f)
        val exposurePts = ((trainCourageSeconds / 16f) * 26f).coerceIn(0f, 26f)
        val lipPts = ((trainOverhangLipSeconds / 6f) * 18f).coerceIn(0f, 18f)
        val tinyFootPts = ((trainSmallFootSeconds / 8f) * 14f).coerceIn(0f, 14f)
        val heightPts = (progressRatio * 14f)
        val gritBonus = if (overcameFallCrux) 6f else 0f
        val courageScore = (runoutPts + exposurePts + lipPts + tinyFootPts + heightPts + gritBonus)
            .toInt().coerceIn(10, 100)

        // 4. Ausdauer -> Puls-Zonen! Optimal HR lifts gain, prolonged High HR reduces it, Low HR gives little!
        val avgHr = if (trainHrTicks > 0) (trainHrSum / trainHrTicks).roundToInt() else heartRateBpm.roundToInt()
        val optPts = ((trainOptimalHrSeconds / 24f) * 76f).coerceIn(0f, 76f)
        val lowPts = ((trainLowHrSeconds / 40f) * 14f).coerceIn(0f, 14f)
        val highPenalty = ((trainHighHrSeconds - 10f).coerceAtLeast(0f) * 1.4f).coerceAtMost(28f)
        val enduranceScore = (optPts + lowPts + (if (isSummit) 16f else 8f) - highPenalty)
            .toInt().coerceIn(10, 100)

        // 5. Dehnung -> time near PERSONAL flexibility limit & high steps
        val stretchTimePts = ((trainStretchSeconds / 14f) * 58f).coerceIn(6f, 58f)
        val highStepPts = ((trainHighStepSeconds / 8f) * 24f).coerceIn(0f, 24f)
        val reachPts = (((trainMaxStretchRatio - 0.56f) / 0.40f) * 22f).coerceIn(4f, 22f)
        val stretchScore = (stretchTimePts + highStepPts + reachPts)
            .toInt().coerceIn(10, 100)

        fun roundedGain(raw: Float): Float = ((raw * diffMult * completionMult * 10f).roundToInt() / 10f)
            .coerceIn(0.1f, 3.8f)

        val balanceGain = roundedGain(0.3f + (balancePts / 100f) * 1.5f)
        val focusGain = roundedGain(0.3f + (focusPts / 100f) * 1.35f)
        val courageGain = roundedGain(0.3f + (courageScore / 100f) * 1.6f)
        // Optimal pulse zone clearly boosts endurance gain; mostly low pulse barely helps
        val hrQualityMult = when {
            trainOptimalHrSeconds >= 10f -> 1.18f
            trainHighHrSeconds > 16f -> 0.72f
            trainLowHrSeconds > trainOptimalHrSeconds * 2f -> 0.45f
            else -> 0.85f
        }
        val enduranceGain = roundedGain((0.35f + (enduranceScore / 100f) * 1.55f) * hrQualityMult)
        val flexGain = roundedGain(0.3f + (stretchScore / 100f) * 1.5f)
        // Griffkraft only grows meaningfully when loading small/slippery hand holds!
        val gripGain = roundedGain(0.15f + (trainSmallHoldLoad / 10f).coerceIn(0f, 1.45f))

        // Individual gains for all 5 muscle groups based on actual biomechanical work
        val muscleGains = linkedMapOf(
            MuscleGroup.UNTERARM to roundedGain(0.18f + (trainLoadForearm / 22f).coerceIn(0f, 1.45f)),
            MuscleGroup.OBERARM to roundedGain(0.18f + (trainLoadUpperArm / 26f).coerceIn(0f, 1.45f)),
            MuscleGroup.OBERSCHENKEL to roundedGain(0.18f + (trainLoadThigh / 24f).coerceIn(0f, 1.35f)),
            MuscleGroup.WADEN to roundedGain(0.18f + (trainLoadCalf / 20f).coerceIn(0f, 1.35f)),
            MuscleGroup.RUMPF to roundedGain(0.18f + (trainLoadCore / 22f).coerceIn(0f, 1.40f))
        )
        val avgMuscleGain = ((muscleGains.values.average().toFloat() * 10f).roundToInt() / 10f)

        // Optimal heart-rate zone burns unused fat reserve (down to healthy minimum in CharacterSkills)
        val fatBurnRaw = (trainOptimalHrSeconds * 0.0065f + trainActiveSeconds * 0.002f) * completionMult
        val fatDeltaKg = -((fatBurnRaw * 100f).roundToInt() / 100f).coerceIn(0f, 0.35f)

        val gains = linkedMapOf(
            SkillType.BALANCE to balanceGain,
            SkillType.KONZENTRATION to focusGain,
            SkillType.GRIFFKRAFT to gripGain,
            SkillType.MUT to courageGain,
            SkillType.AUSDAUER to enduranceGain,
            SkillType.GELENKIGKEIT to flexGain
        )

        val precisionPct = (precisionRatio * 100f).roundToInt()
        val categories = listOf(
            TrainingCategoryScore(
                id = "bewegungen",
                label = "Bewegungen",
                scorePct = movementScore,
                detailText = "$trainTotalMoves Züge · $precisionPct% sauber · ${trainBalanceSeconds.roundToInt()}s Balance",
                skillGainLabel = "+${"%.1f".format(balanceGain)} BAL · +${"%.1f".format(focusGain)} KON"
            ),
            TrainingCategoryScore(
                id = "anstrengung",
                label = "Anstrengung",
                scorePct = effortScore,
                detailText = "5 Muskelgruppen · ${trainSteepSeconds.roundToInt()}s steil · ${"%.1f".format(trainSmallHoldLoad)} Leisten",
                skillGainLabel = "+${"%.1f".format(avgMuscleGain)} KRF · +${"%.1f".format(gripGain)} GRF"
            ),
            TrainingCategoryScore(
                id = "mut",
                label = "Mut",
                scorePct = courageScore,
                detailText = "${"%.1f".format(trainMaxRunoutMeters)}m Runout · ${trainOverhangLipSeconds.roundToInt()}s Kante",
                skillGainLabel = "+${"%.1f".format(courageGain)} MUT"
            ),
            TrainingCategoryScore(
                id = "ausdauer",
                label = "Ausdauer",
                scorePct = enduranceScore,
                detailText = "Ø $avgHr BPM · ${trainOptimalHrSeconds.roundToInt()}s optimal · ${trainHighHrSeconds.roundToInt()}s hoch",
                skillGainLabel = "+${"%.1f".format(enduranceGain)} AUS" + if (fatDeltaKg <= -0.02f) " · ${"%.2f".format(fatDeltaKg)} kg" else ""
            ),
            TrainingCategoryScore(
                id = "dehnung",
                label = "Dehnung",
                scorePct = stretchScore,
                detailText = "${trainStretchSeconds.roundToInt()}s am Limit · ${(trainMaxStretchRatio * 100f).roundToInt()}% Spanne",
                skillGainLabel = "+${"%.1f".format(flexGain)} FLX"
            )
        )

        // Performance evaluation: compares actual climb metrics against effective skills (incl. 0.7x female strength) vs route difficulty
        val effSkill = skills.effectiveAverage(strengthFactor)
        val challengeGap = route.recommendedSkill - effSkill
        val fallPenalty = (falls * 11).coerceAtMost(38)
        val timeBonus = when {
            isSummit && trainActiveSeconds < 38f -> 10
            isSummit && trainActiveSeconds < 65f -> 6
            else -> 0
        }
        val basePerf = ((movementScore * 0.30f + effortScore * 0.25f + enduranceScore * 0.25f + courageScore * 0.20f))
        val challengeBonus = (challengeGap * 0.85f).coerceIn(-12f, 22f)
        val perfScore = (basePerf + challengeBonus + timeBonus + (if (isSummit) 8f else -10f) - fallPenalty)
            .roundToInt().coerceIn(15, 100)
        val perfLabel = when {
            isFirstAscent && perfScore >= 82 -> "Überragende Erstbegehung"
            perfScore >= 88 -> "Meisterleistung"
            perfScore >= 74 -> "Starke Begehung"
            perfScore >= 58 -> "Solide Leistung"
            perfScore >= 42 -> "Tapfer erkämpft"
            else -> "Wertvolles Training"
        }
        val perfDetail = when {
            challengeGap >= 10f && isSummit -> "Deutlich über deinem aktuellen Niveau (Anspruch ${route.recommendedSkill} vs. effektiv ${effSkill.roundToInt()})."
            challengeGap >= 2f && isSummit -> "Perfekt im Herausforderungsbereich gemeistert (${route.grade} passt ideal)."
            challengeGap <= -10f && isSummit -> "Souverän unter deinem Limit — probiere eine schwerere Linie!"
            isSummit -> "Sauber auf Augenhöhe mit deinen Skills geklettert."
            else -> "Gute Erfahrung am Fels gesammelt — beim nächsten Versuch klappt der Umlenker."
        }

        // Compute before -> after preview so the evaluation screen displays exact progression
        val beforeSkills = skills.withSyncedWeight(baseBodyKg, heightScale)
        var afterSkills = beforeSkills
        for ((sk, delta) in gains) {
            if (delta > 0f && sk != SkillType.KRAFT && sk != SkillType.GEWICHT) {
                afterSkills = afterSkills.add(sk, delta, baseBodyKg, heightScale)
            }
        }
        for ((mg, delta) in muscleGains) {
            if (delta > 0f) afterSkills = afterSkills.addMuscle(mg, delta, baseBodyKg, heightScale)
        }
        if (fatDeltaKg != 0f) {
            afterSkills = afterSkills.adjustFat(fatDeltaKg, baseBodyKg, heightScale)
        }
        val gradeRec = CareerCatalog.recommendGrades(afterSkills, strengthFactor)

        return@synchronized ClimbTrainingReport(
            routeName = route.name,
            grade = route.grade,
            isSummit = isSummit,
            isFirstAscent = isFirstAscent,
            loweringMood = loweringMood,
            performanceScore = perfScore,
            performanceLabel = perfLabel,
            performanceDetail = perfDetail,
            routeRecommendedSkill = route.recommendedSkill,
            climberEffectiveSkill = effSkill.roundToInt(),
            gradeRecommendation = gradeRec,
            movementScore = movementScore,
            effortScore = effortScore,
            courageScore = courageScore,
            enduranceScore = enduranceScore,
            stretchScore = stretchScore,
            totalMoves = trainTotalMoves,
            dynamicMoves = trainDynamicMoves,
            maxRunoutMeters = trainMaxRunoutMeters,
            shakeOuts = trainShakeOuts,
            activeClimbSeconds = trainActiveSeconds,
            skillGains = gains,
            categories = categories,
            muscleGains = muscleGains,
            beforeSkills = beforeSkills,
            afterSkills = afterSkills,
            fatDeltaKg = fatDeltaKg,
            avgHeartRateBpm = avgHr,
            optimalHrSeconds = trainOptimalHrSeconds,
            highHrSeconds = trainHighHrSeconds
        )
    }

    private fun averageStaminaNow(): Float =
        if (limbs.isEmpty()) 100f else limbs.values.map { it.stamina }.average().toFloat()

    private fun recomputeKinematics() {
        val hs = heightScale.coerceIn(0.58f, 1.14f)
        for (type in LimbType.entries) {
            val s = limbs[type] ?: continue
            val anchor = anchorFor(type)
            val lenA = (if (type.isHand) ARM_UPPER_LEN else LEG_UPPER_LEN) * hs
            val lenB = (if (type.isHand) ARM_LOWER_LEN else LEG_LOWER_LEN) * hs
            // Realistic anatomical hard-stop (~168° max extension) matching solveTwoBoneIKWithPole
            val maxLen = (lenA + lenB) * 0.978f

            val baseClampedPos = anchor + (s.position - anchor).clampedLength(maxLen)
            val shakeOffset = if (s.isShaking) {
                Vec2(sin(s.shakePhase) * 0.06f, cos(s.shakePhase * 1.3f) * 0.03f)
            } else Vec2()
            val visualTarget = anchor + (baseClampedPos + shakeOffset - anchor).clampedLength(maxLen)
            val joint = if (type.isHand) {
                val sideOut = if (isStandingOnGround) 0.16f else 0.44f
                val pole = Vec2(if (type.isLeft) -sideOut else sideOut, -0.36f)
                solveTwoBoneIKWithPole(anchor, visualTarget, lenA, lenB, pole)
            } else {
                val isHighStep = visualTarget.y > pelvis.y - 0.48f * hs
                val sideOut = if (type.isLeft) -1f else 1f
                val kneeOut = when {
                    isStandingOnGround -> 0.08f
                    isHighStep -> 0.56f
                    else -> 0.40f
                }
                // Always bend knee cleanly outward and slightly upward so legs never twist inward/backwards!
                val pole = Vec2(sideOut * kneeOut, if (isHighStep) 0.46f else 0.28f)
                solveTwoBoneIKWithPole(anchor, visualTarget, lenA, lenB, pole)
            }
            limbs[type] = s.copy(position = baseClampedPos, anchorPoint = anchor, jointPoint = joint)
        }
    }

    private fun spawnChalkBurst(origin: Vec2, count: Int, scale: Float) {
        val actualCount = count.coerceAtMost(4)
        repeat(actualCount) {
            val angle = random.nextFloat() * 2f * PI.toFloat()
            val speed = (0.14f + random.nextFloat() * 0.36f) * scale
            particles += Particle(
                position = origin,
                velocity = Vec2(cos(angle) * speed, 0.08f + sin(angle).coerceAtLeast(-0.3f) * speed * 0.45f),
                life = 0.48f + random.nextFloat() * 0.34f,
                maxLife = 0.82f,
                radius = (0.032f + random.nextFloat() * 0.036f) * scale,
                kind = ParticleKind.CHALK
            )
        }
    }

    private fun spawnSparkBurst(origin: Vec2, count: Int) {
        repeat(count) {
            val angle = random.nextFloat() * 2f * PI.toFloat()
            val speed = 0.8f + random.nextFloat() * 1.9f
            particles += Particle(
                position = origin,
                velocity = Vec2(cos(angle) * speed, sin(angle) * speed),
                life = 0.40f + random.nextFloat() * 0.28f,
                maxLife = 0.68f,
                radius = 0.036f + random.nextFloat() * 0.035f,
                kind = ParticleKind.SPARK
            )
        }
    }

    private fun addCallout(text: String, pos: Vec2, style: CalloutStyle) {
        callouts += FloatingCallout(nextCalloutId++, text, pos, life = 1.25f, maxLife = 1.25f, style = style)
        if (callouts.size > 4) callouts.removeAt(0)
    }

    private fun stepParticlesAndCallouts(dt: Float) {
        var pi = 0
        while (pi < particles.size) {
            val p = particles[pi]
            val nextLife = p.life - dt
            if (nextLife <= 0f) {
                particles.removeAt(pi)
            } else {
                val newVel = when (p.kind) {
                    ParticleKind.CHALK -> Vec2(p.velocity.x * 0.90f, p.velocity.y * 0.90f + 0.14f * dt)
                    ParticleKind.PEBBLE -> Vec2(p.velocity.x * 0.96f, p.velocity.y - 6.8f * dt)
                    ParticleKind.SPARK -> Vec2(p.velocity.x * 0.94f, p.velocity.y - 1.4f * dt)
                }
                particles[pi] = p.copy(position = p.position + newVel * dt, velocity = newVel, life = nextLife)
                pi++
            }
        }
        if (particles.size > 28) {
            particles.subList(0, particles.size - 28).clear()
        }

        var ci = 0
        while (ci < callouts.size) {
            val c = callouts[ci]
            val nextLife = c.life - dt
            if (nextLife <= 0f) {
                callouts.removeAt(ci)
            } else {
                callouts[ci] = c.copy(position = c.position + Vec2(0f, 0.35f * dt), life = nextLife)
                ci++
            }
        }
    }

    fun snapshot(): PhysicsSnapshot = synchronized(lock) {
        val sample = rockSurface.sampleSurface(pelvis.x, chestPos().y)
        val dragDirGrip = dragLimb?.let { dl ->
            limbs[dl]?.position?.let {
                rockSurface.sampleDirectionalGrip(it.x, it.y, computeLimbForceOnRockDir(it, dl.isHand), dl.isHand)
            }
        }
        val nearby = if (phase == ClimbPhase.CLIMBING) findNearbyUnclippedBolt() else null
        val gateOnRight = nearby?.let { quickdrawGateOnRight(it) } ?: true
        val activeClipTremor = if (holdingRopeLimb != null) computeClipTremorFactor(holdingRopeLimb) else 0f
        val supportPct = computeSupportingStamina(holdingRopeLimb).roundToInt().coerceIn(0, 100)
        val clipState = RopeClipState(
            nearbyBoltId = nearby?.id ?: clippedSnapBoltId,
            nearbyBoltPos = nearby?.position ?: clippedSnapBoltPos,
            isAnchor = nearby?.isAnchor == true,
            holdingRopeLimb = holdingRopeLimb,
            arcProgress = if (holdingRopeLimb != null && nearby != null) {
                val h = limbs[holdingRopeLimb!!]?.position ?: pelvis
                val d = h.distanceTo(nearby.position)
                (1f - (d / 1.8f)).coerceIn(0f, 1f)
            } else 0f,
            hasCurvedArc = maxArcOffset >= 0.08f,
            quickdrawGateOnRight = if (clipSnapConfirmTimer > 0f && holdingRopeLimb == null) clippedSnapGateOnRight else gateOnRight,
            clipTremorFactor = activeClipTremor,
            supportingStaminaPct = supportPct,
            wrongSideWarningTimer = wrongSideWarningTimer,
            clipRopeTip = if (holdingRopeLimb != null) clipRopeTip else null,
            gateOpenAngleDeg = gateOpenAngleDeg,
            ropeTouchingGate = ropeTouchingGate,
            clipSnapConfirmTimer = clipSnapConfirmTimer,
            ropeFlexOffsetX = ropeFlexX,
            ropeFlexOffsetY = ropeFlexY,
            clippedSnapBoltPos = clippedSnapBoltPos,
            clippedSnapGateOnRight = clippedSnapGateOnRight,
            binerSwingAngleDeg = binerSwingAngleDeg,
            binerPitchDeg = binerPitchDeg
        )

        val readoutName = dragDirGrip?.featureName
        val readoutGripPct = dragDirGrip?.let { (evaluateEffectiveGrip(it.grip, dragLimb?.isHand ?: true) * 100f).roundToInt() }

        return@synchronized PhysicsSnapshot(
            route = route,
            phase = phase,
            pelvis = pelvis,
            pelvisVelocity = pelvisVel,
            chest = chestPos(),
            head = headPos(),
            torsoAngleRad = torsoAngle,
            limbs = limbs.toMap(),
            clippedBoltIds = clippedBolts.toSet(),
            ropeLength = ropeLength,
            ropeTension = ropeTension,
            coreTension = coreTension,
            elapsedMs = elapsedMs,
            falls = falls,
            maxHeightReached = maxHeightReached,
            currentZone = route.zoneAt(chestPos().y).angle,
            cameraY = cameraY,
            particles = particles.toList(),
            callouts = callouts.toList(),
            screenShake = screenShake,
            activeDragLimb = dragLimb,
            surfaceSlopeDegrees = sample.slopeDegrees,
            activeDragFeatureName = readoutName,
            activeDragGripPct = readoutGripPct,
            ropeClip = clipState,
            environmentTheme = environmentTheme,
            hasRope = hasRope,
            hasClippingUI = hasClippingUI,
            showClipTutorialOverlay = showClipTutorialOverlay && clippedBolts.count { !it.endsWith("_top") } < 2,
            fellInWater = fellInWater,
            jumpAnimationProgress = jumpAnimProgress,
            isTopRope = isTopRope,
            topHoldProgress = (topHoldTimer / 1.0f).coerceIn(0f, 1f),
            activeIndoorRouteId = activeIndoorRouteId,
            isStandingOnGround = isStandingOnGround,
            isHangingFromRope = isHangingFromRope,
            wallSwingOffset = wallSwingOffset,
            heartRateBpm = heartRateBpm.roundToInt(),
            heartRateZone = currentHrZone(),
            muscleFatigue = MuscleFatigue(
                forearm = muscleForearmEnergy,
                upperArm = muscleUpperArmEnergy,
                thigh = muscleThighEnergy,
                calf = muscleCalfEnergy,
                core = muscleCoreEnergy
            ),
            fearPenalty = fearPenalty,
            adrenalineLevel = adrenalineLevel,
            fallEffectSecondsRemaining = fallAdrenalineTimer,
            courageDelta = -(fearPenalty * 28f),
            strengthBoostPct = fearPenalty * 8f,
            loweringProgress = loweringProgress,
            loweringMood = loweringMood,
            loweringFromSummit = loweringFromSummit,
            isFirstAscent = isFirstAscent,
            hairVelX = hairVelX,
            hairVelY = hairVelY,
            hairSwayX = hairSwayX,
            hairSwayY = hairSwayY,
            hairBounce = hairBounce
        )
    }
}
