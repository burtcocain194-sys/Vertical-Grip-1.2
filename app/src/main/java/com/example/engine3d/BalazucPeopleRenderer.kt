package com.example.engine3d

import com.example.model.HairStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders 9 refined, sculpted background climbers in Balazuc using the shared high-detail
 * [CharacterMeshSet] (sculpted head, fine strand-animated hair, beard, torso, pelvis, shoulder
 * girdle, tapered limbs with overlapping joint domes, hands, climbing shoes, harness belt, leg
 * loops, gear loops, chalk bag, backpacks, quickdraws & coiled ropes).
 *
 * Rules:
 * - ALL 9 people stay firmly on the ground (`BalazucSceneryHelper.groundHeight`) — nobody climbs!
 * - Minimal, calm outdoor movement (gentle breathing, tiny slow head/weight shifts, very slow trail pace).
 * - Everyone wears or carries authentic climbing gear (harness, chalk bag, gear loops, rope/pack) without helmets.
 */
internal object BalazucPeopleRenderer {

    private data class ClimberStyle(
        val skin: Triple<Float, Float, Float>,
        val hair: Triple<Float, Float, Float>,
        val shirt: Triple<Float, Float, Float>,
        val pants: Triple<Float, Float, Float>,
        val shoe: Triple<Float, Float, Float>,
        val harness: Triple<Float, Float, Float>,
        val gearAccent: Triple<Float, Float, Float>,
        val hasLongPants: Boolean = false,
        val hasBeard: Boolean = false,
        val hairStyle: HairStyle = HairStyle.SHORT_BLACK,
        val hasPack: Boolean = false,
        val packColor: Triple<Float, Float, Float> = Triple(0.20f, 0.34f, 0.46f),
        val hasShoulderRope: Boolean = false,
        val ropeColor: Triple<Float, Float, Float> = Triple(0.92f, 0.46f, 0.18f),
        val scale: Float = 1.0f,
        val shoulderWidth: Float = 1.0f
    )

    fun render(
        tSec: Float,
        meshes: CharacterMeshSet,
        drawMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawTapered: (GlMesh, Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawSphere: (Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawEllipsoid: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        setMaterialMode: (Float) -> Unit
    ) {
        val g = { x: Float, z: Float -> BalazucSceneryHelper.groundHeight(x, z) }

        // =========================================================================
        // GROUP 1: Left narrow plateau shade group (3 climbers under oak trees)
        // =========================================================================

        // 1. Seated climber resting on a low limestone shelf in cool oak shade
        val c1X = 1.25f; val c1Z = 4.95f
        val c1Y = g(c1X, c1Z)
        drawSculptedPerson(
            feet = Vec3(c1X, c1Y, c1Z),
            yawDeg = 52f + sin(tSec * 0.28f) * 3f,
            headTurnDeg = sin(tSec * 0.35f) * 6f,
            tSec = tSec,
            phase = 0.4f,
            pose = Pose.SEATED,
            style = ClimberStyle(
                skin = Triple(0.86f, 0.67f, 0.54f),
                hair = Triple(0.24f, 0.16f, 0.11f),
                shirt = Triple(0.88f, 0.85f, 0.80f), // Light linen tee
                pants = Triple(0.24f, 0.38f, 0.52f),
                shoe = Triple(0.18f, 0.68f, 0.62f),
                harness = Triple(0.15f, 0.17f, 0.20f),
                gearAccent = Triple(0.95f, 0.72f, 0.18f),
                hairStyle = HairStyle.CURLY_BROWN,
                scale = 0.96f,
                shoulderWidth = 0.92f
            ),
            meshes = meshes, drawMesh = drawMesh, drawTapered = drawTapered,
            drawSphere = drawSphere, drawCyl = drawCyl, drawEllipsoid = drawEllipsoid,
            setMaterialMode = setMaterialMode
        )
        // Coiled blue rope resting right beside her
        drawGroundRopeCoil(Vec3(0.68f, g(0.68f, 5.15f) + 0.055f, 5.15f), 0.22f, Triple(0.18f, 0.54f, 0.84f), drawCyl, setMaterialMode)

        // 2. Standing climber chatting quietly & checking gear beside seated friend
        val c2X = 2.15f; val c2Z = 5.10f
        drawSculptedPerson(
            feet = Vec3(c2X, g(c2X, c2Z), c2Z),
            yawDeg = -108f,
            headTurnDeg = sin(tSec * 0.26f + 1.2f) * 5f,
            tSec = tSec,
            phase = 1.7f,
            pose = Pose.STANDING_GEAR_CHECK,
            style = ClimberStyle(
                skin = Triple(0.80f, 0.60f, 0.47f),
                hair = Triple(0.56f, 0.38f, 0.20f),
                shirt = Triple(0.28f, 0.62f, 0.56f), // Teal sport tee
                pants = Triple(0.18f, 0.20f, 0.24f),
                shoe = Triple(0.90f, 0.38f, 0.16f),
                harness = Triple(0.16f, 0.18f, 0.22f),
                gearAccent = Triple(0.90f, 0.24f, 0.22f),
                hasLongPants = true,
                hairStyle = HairStyle.LONG_BLONDE,
                scale = 0.99f,
                shoulderWidth = 0.96f
            ),
            meshes = meshes, drawMesh = drawMesh, drawTapered = drawTapered,
            drawSphere = drawSphere, drawCyl = drawCyl, drawEllipsoid = drawEllipsoid,
            setMaterialMode = setMaterialMode
        )

        // 3. Standing climber looking calmly up at the cliff with orange coiled rope over shoulder
        val c3X = 3.05f; val c3Z = 4.45f
        drawSculptedPerson(
            feet = Vec3(c3X, g(c3X, c3Z), c3Z),
            yawDeg = 162f, // Facing toward cliff (-Z)
            headTurnDeg = sin(tSec * 0.22f + 2.4f) * 6f,
            tSec = tSec,
            phase = 2.9f,
            pose = Pose.STANDING_LOOKING_UP,
            style = ClimberStyle(
                skin = Triple(0.83f, 0.64f, 0.51f),
                hair = Triple(0.22f, 0.17f, 0.13f),
                shirt = Triple(0.90f, 0.72f, 0.22f), // Warm mustard tee
                pants = Triple(0.30f, 0.30f, 0.26f),
                shoe = Triple(0.20f, 0.42f, 0.74f),
                harness = Triple(0.18f, 0.20f, 0.22f),
                gearAccent = Triple(0.22f, 0.74f, 0.46f),
                hasBeard = true,
                hairStyle = HairStyle.MAN_BUN_BLONDE,
                hasShoulderRope = true,
                ropeColor = Triple(0.94f, 0.44f, 0.16f),
                hasPack = true,
                packColor = Triple(0.26f, 0.34f, 0.28f),
                scale = 1.03f,
                shoulderWidth = 1.04f
            ),
            meshes = meshes, drawMesh = drawMesh, drawTapered = drawTapered,
            drawSphere = drawSphere, drawCyl = drawCyl, drawEllipsoid = drawEllipsoid,
            setMaterialMode = setMaterialMode
        )

        // =========================================================================
        // GROUP 2: Right narrow plateau staging group (3 climbers with gear)
        // =========================================================================

        // 4. Standing climber observing the right pillar from the plateau (NOT climbing!)
        val c4X = 20.65f; val c4Z = 3.65f
        drawSculptedPerson(
            feet = Vec3(c4X, g(c4X, c4Z), c4Z),
            yawDeg = 172f,
            headTurnDeg = sin(tSec * 0.24f + 0.8f) * 5f,
            tSec = tSec,
            phase = 3.5f,
            pose = Pose.STANDING_LOOKING_UP,
            style = ClimberStyle(
                skin = Triple(0.85f, 0.68f, 0.55f),
                hair = Triple(0.36f, 0.22f, 0.14f),
                shirt = Triple(0.36f, 0.56f, 0.38f), // Sage shirt
                pants = Triple(0.46f, 0.38f, 0.28f),
                shoe = Triple(0.82f, 0.24f, 0.20f),
                harness = Triple(0.14f, 0.16f, 0.18f),
                gearAccent = Triple(0.96f, 0.62f, 0.16f),
                hasLongPants = true,
                hairStyle = HairStyle.SHORT_BLACK,
                scale = 1.00f,
                shoulderWidth = 0.98f
            ),
            meshes = meshes, drawMesh = drawMesh, drawTapered = drawTapered,
            drawSphere = drawSphere, drawCyl = drawCyl, drawEllipsoid = drawEllipsoid,
            setMaterialMode = setMaterialMode
        )

        // 5. Partner standing calmly wearing backpack with coiled rope at his boots
        val c5X = 21.55f; val c5Z = 4.15f
        drawSculptedPerson(
            feet = Vec3(c5X, g(c5X, c5Z), c5Z),
            yawDeg = -132f,
            headTurnDeg = sin(tSec * 0.20f + 3.1f) * 4f,
            tSec = tSec,
            phase = 4.2f,
            pose = Pose.STANDING_RELAXED,
            style = ClimberStyle(
                skin = Triple(0.76f, 0.56f, 0.43f),
                hair = Triple(0.16f, 0.13f, 0.11f),
                shirt = Triple(0.24f, 0.44f, 0.68f), // Slate blue tee
                pants = Triple(0.22f, 0.24f, 0.28f),
                shoe = Triple(0.92f, 0.74f, 0.18f),
                harness = Triple(0.18f, 0.18f, 0.20f),
                gearAccent = Triple(0.22f, 0.68f, 0.90f),
                hasBeard = true,
                hairStyle = HairStyle.SHORT_BLACK,
                hasPack = true,
                packColor = Triple(0.72f, 0.28f, 0.22f),
                scale = 1.02f,
                shoulderWidth = 1.05f
            ),
            meshes = meshes, drawMesh = drawMesh, drawTapered = drawTapered,
            drawSphere = drawSphere, drawCyl = drawCyl, drawEllipsoid = drawEllipsoid,
            setMaterialMode = setMaterialMode
        )
        drawGroundRopeCoil(Vec3(21.15f, g(21.15f, 4.35f) + 0.055f, 4.35f), 0.23f, Triple(0.22f, 0.64f, 0.86f), drawCyl, setMaterialMode)

        // 6. Seated climber relaxing on a low plateau stone getting shoes ready
        val c6X = 22.35f; val c6Z = 3.70f
        drawSculptedPerson(
            feet = Vec3(c6X, g(c6X, c6Z), c6Z),
            yawDeg = -55f,
            headTurnDeg = sin(tSec * 0.25f + 4.8f) * 5f,
            tSec = tSec,
            phase = 5.1f,
            pose = Pose.SEATED,
            style = ClimberStyle(
                skin = Triple(0.88f, 0.70f, 0.58f),
                hair = Triple(0.48f, 0.30f, 0.18f),
                shirt = Triple(0.88f, 0.38f, 0.30f), // Coral tank/tee
                pants = Triple(0.20f, 0.24f, 0.26f),
                shoe = Triple(0.20f, 0.72f, 0.58f),
                harness = Triple(0.15f, 0.16f, 0.19f),
                gearAccent = Triple(0.96f, 0.44f, 0.68f),
                hairStyle = HairStyle.LONG_BLONDE,
                scale = 0.95f,
                shoulderWidth = 0.91f
            ),
            meshes = meshes, drawMesh = drawMesh, drawTapered = drawTapered,
            drawSphere = drawSphere, drawCyl = drawCyl, drawEllipsoid = drawEllipsoid,
            setMaterialMode = setMaterialMode
        )

        // =========================================================================
        // GROUP 3: Foreground steep zig-zag trail hikers (3 climbers, VERY calm motion!)
        // =========================================================================

        // 7. Climber walking very slowly uphill along upper zig-zag switchback leg
        val h1T = 0.60f + (sin(tSec * 0.08f) * 0.5f + 0.5f) * 0.16f
        val h1P = BalazucSceneryHelper.trailPoint(h1T)
        val h1Dir = BalazucSceneryHelper.trailTangent(h1T)
        val h1YawDeg = Math.toDegrees(kotlin.math.atan2(h1Dir.x.toDouble(), h1Dir.z.toDouble())).toFloat()
        drawSculptedPerson(
            feet = Vec3(h1P.x, h1P.y + 0.06f, h1P.z),
            yawDeg = h1YawDeg,
            headTurnDeg = sin(tSec * 0.20f) * 4f,
            tSec = tSec,
            phase = 1.1f,
            pose = Pose.SLOW_WALK,
            style = ClimberStyle(
                skin = Triple(0.84f, 0.65f, 0.52f),
                hair = Triple(0.20f, 0.15f, 0.12f),
                shirt = Triple(0.88f, 0.44f, 0.18f), // Burnt orange shirt
                pants = Triple(0.24f, 0.26f, 0.30f),
                shoe = Triple(0.26f, 0.34f, 0.42f),
                harness = Triple(0.16f, 0.18f, 0.20f),
                gearAccent = Triple(0.96f, 0.78f, 0.18f),
                hasLongPants = true,
                hairStyle = HairStyle.MAN_BUN_BLONDE,
                hasPack = true,
                packColor = Triple(0.18f, 0.36f, 0.52f),
                hasShoulderRope = true,
                ropeColor = Triple(0.95f, 0.78f, 0.16f),
                scale = 1.01f
            ),
            meshes = meshes, drawMesh = drawMesh, drawTapered = drawTapered,
            drawSphere = drawSphere, drawCyl = drawCyl, drawEllipsoid = drawEllipsoid,
            setMaterialMode = setMaterialMode
        )

        // 8. Companion trailing slowly behind hiker #7
        val h2T = (h1T - 0.06f).coerceIn(0.42f, 0.85f)
        val h2P = BalazucSceneryHelper.trailPoint(h2T)
        val h2Dir = BalazucSceneryHelper.trailTangent(h2T)
        val h2YawDeg = Math.toDegrees(kotlin.math.atan2(h2Dir.x.toDouble(), h2Dir.z.toDouble())).toFloat()
        drawSculptedPerson(
            feet = Vec3(h2P.x + 0.18f, BalazucSceneryHelper.groundHeight(h2P.x + 0.18f, h2P.z + 0.06f) + 0.06f, h2P.z + 0.06f),
            yawDeg = h2YawDeg,
            headTurnDeg = sin(tSec * 0.22f + 1.5f) * 4f,
            tSec = tSec,
            phase = 2.6f,
            pose = Pose.SLOW_WALK,
            style = ClimberStyle(
                skin = Triple(0.88f, 0.72f, 0.60f),
                hair = Triple(0.48f, 0.30f, 0.16f),
                shirt = Triple(0.24f, 0.60f, 0.64f), // Teal shirt
                pants = Triple(0.48f, 0.40f, 0.30f),
                shoe = Triple(0.76f, 0.26f, 0.22f),
                harness = Triple(0.15f, 0.17f, 0.20f),
                gearAccent = Triple(0.28f, 0.80f, 0.44f),
                hairStyle = HairStyle.LONG_BLONDE,
                hasPack = true,
                packColor = Triple(0.68f, 0.26f, 0.24f),
                scale = 0.96f,
                shoulderWidth = 0.93f
            ),
            meshes = meshes, drawMesh = drawMesh, drawTapered = drawTapered,
            drawSphere = drawSphere, drawCyl = drawCyl, drawEllipsoid = drawEllipsoid,
            setMaterialMode = setMaterialMode
        )

        // 9. Climber standing calmly at a prominent mid-slope zig-zag hairpin looking up at the crag
        val h3P = BalazucSceneryHelper.trailPoint(0.36f)
        drawSculptedPerson(
            feet = Vec3(h3P.x, h3P.y + 0.06f, h3P.z),
            yawDeg = 168f, // Looking uphill at the sunlit climbing cliff
            headTurnDeg = sin(tSec * 0.19f + 4.1f) * 5f,
            tSec = tSec,
            phase = 5.8f,
            pose = Pose.STANDING_RELAXED,
            style = ClimberStyle(
                skin = Triple(0.78f, 0.58f, 0.45f),
                hair = Triple(0.16f, 0.13f, 0.12f),
                shirt = Triple(0.66f, 0.34f, 0.50f), // Plum shirt
                pants = Triple(0.24f, 0.28f, 0.24f),
                shoe = Triple(0.90f, 0.54f, 0.16f),
                harness = Triple(0.14f, 0.16f, 0.18f),
                gearAccent = Triple(0.94f, 0.68f, 0.18f),
                hairStyle = HairStyle.CURLY_BROWN,
                hasPack = true,
                packColor = Triple(0.30f, 0.38f, 0.28f),
                hasShoulderRope = true,
                ropeColor = Triple(0.24f, 0.72f, 0.44f),
                scale = 0.99f
            ),
            meshes = meshes, drawMesh = drawMesh, drawTapered = drawTapered,
            drawSphere = drawSphere, drawCyl = drawCyl, drawEllipsoid = drawEllipsoid,
            setMaterialMode = setMaterialMode
        )
    }

    private enum class Pose {
        STANDING_RELAXED,
        STANDING_LOOKING_UP,
        STANDING_GEAR_CHECK,
        SEATED,
        SLOW_WALK
    }

    private fun drawSculptedPerson(
        feet: Vec3,
        yawDeg: Float,
        headTurnDeg: Float,
        tSec: Float,
        phase: Float,
        pose: Pose,
        style: ClimberStyle,
        meshes: CharacterMeshSet,
        drawMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        drawTapered: (GlMesh, Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawSphere: (Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        drawEllipsoid: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit,
        setMaterialMode: (Float) -> Unit
    ) {
        val sc = style.scale
        val sw = style.shoulderWidth * sc
        val yawRad = (yawDeg * PI / 180.0).toFloat()
        val fx = sin(yawRad); val fz = cos(yawRad)
        val rx = cos(yawRad); val rz = -sin(yawRad)
        val fwd = Vec3(fx, 0f, fz)
        val right = Vec3(rx, 0f, rz)

        // Minimal, natural calm breathing (very low movement!)
        val breath = sin(tSec * 1.6f + phase) * 0.008f * sc
        val walkCycle = if (pose == Pose.SLOW_WALK) sin(tSec * 1.45f + phase) else 0f
        val stride = walkCycle * 0.14f * sc
        val stepLift = if (pose == Pose.SLOW_WALK) abs(cos(tSec * 1.45f + phase)) * 0.018f * sc else 0f

        val isSeated = pose == Pose.SEATED
        val hipY = (if (isSeated) 0.28f else 0.88f) * sc + stepLift
        val hip = feet + Vec3(0f, hipY + breath * 0.35f, 0f)
        val torsoLen = 0.50f * sc
        val shoulderCenter = hip + Vec3(0f, torsoLen + breath, 0f) + fwd * (if (pose == Pose.SLOW_WALK) 0.025f * sc else 0f)
        val headCenter = shoulderCenter + Vec3(0f, 0.205f * sc, 0f) + fwd * (if (pose == Pose.STANDING_LOOKING_UP) 0.01f * sc else 0.015f * sc)

        val lHip = hip - right * (0.095f * sc)
        val rHip = hip + right * (0.095f * sc)
        val lShoulder = shoulderCenter - right * (0.185f * sw)
        val rShoulder = shoulderCenter + right * (0.185f * sw)

        // --- 1. Pelvis, Climbing Harness & Chalk Bag (fabric mode 2f!) ---
        setMaterialMode(2f)
        meshes.pelvisGlutes?.let {
            drawMesh(it, hip, sc, sc, sc, yawDeg, style.pants.first, style.pants.second, style.pants.third, 0.84f)
        }
        // Harness waist belt
        meshes.beltRing?.let {
            setMaterialMode(0f)
            drawMesh(it, hip + Vec3(0f, 0.068f * sc, 0f), sc * 1.01f, sc, sc * 1.01f, yawDeg, style.harness.first, style.harness.second, style.harness.third, 0.72f)
        }
        // Gear loops hanging on hips + tiny silver quickdraw carabiner charms
        meshes.gearLoopL?.let {
            val lp = hip - right * (0.155f * sc) + Vec3(0f, 0.042f * sc, 0f)
            drawMesh(it, lp, sc * 0.96f, sc * 0.96f, sc * 0.96f, yawDeg, style.gearAccent.first, style.gearAccent.second, style.gearAccent.third, 0.36f)
            drawEllipsoid(lp - right * (0.028f * sc) + Vec3(0f, -0.02f * sc, 0f), 0.012f * sc, 0.026f * sc, 0.012f * sc, 0.78f, 0.80f, 0.84f, 0.25f)
        }
        meshes.gearLoopR?.let {
            val rp = hip + right * (0.155f * sc) + Vec3(0f, 0.042f * sc, 0f)
            drawMesh(it, rp, sc * 0.96f, sc * 0.96f, sc * 0.96f, yawDeg, style.gearAccent.first, style.gearAccent.second, style.gearAccent.third, 0.36f)
            drawEllipsoid(rp + right * (0.028f * sc) + Vec3(0f, -0.02f * sc, 0f), 0.012f * sc, 0.026f * sc, 0.012f * sc, 0.78f, 0.80f, 0.84f, 0.25f)
        }
        // Chalk bag on lower back with crisp white magnesium rim
        val bagPos = hip - fwd * (0.140f * sc) + right * (0.022f * sc) + Vec3(0f, 0.01f * sc, 0f)
        drawCyl(bagPos + Vec3(0f, -0.062f * sc, 0f), bagPos + Vec3(0f, 0.052f * sc, 0f), 0.048f * sc, style.harness.first * 0.95f, style.harness.second * 0.95f, style.harness.third * 0.95f, 0.82f)
        drawEllipsoid(bagPos + Vec3(0f, 0.054f * sc, 0f), 0.046f * sc, 0.018f * sc, 0.046f * sc, 0.94f, 0.93f, 0.90f, 0.95f)

        // --- 2. Torso & Shoulder Girdle (fabric mode 2f!) ---
        setMaterialMode(2f)
        meshes.torso?.let {
            drawMesh(it, hip + Vec3(0f, 0.04f * sc, 0f), sw, torsoLen, sc, yawDeg, style.shirt.first, style.shirt.second, style.shirt.third, 0.82f)
        }
        meshes.shoulderGirdle?.let {
            drawMesh(it, shoulderCenter + Vec3(0f, -0.025f * sc, 0f), sw, sc, sc, yawDeg, style.shirt.first, style.shirt.second, style.shirt.third, 0.82f)
        }

        // --- 3. Sculpted Neck, Head, Fine Strand-Animated Hair & Beard ---
        setMaterialMode(1f)
        drawCyl(shoulderCenter + Vec3(0f, 0.03f * sc, 0f), headCenter + Vec3(0f, -0.045f * sc, 0f), 0.052f * sc, style.skin.first, style.skin.second, style.skin.third, 0.62f)
        meshes.head?.let {
            drawMesh(it, headCenter, sc, sc, sc, yawDeg + headTurnDeg, style.skin.first, style.skin.second, style.skin.third, 0.58f)
        }
        setMaterialMode(3f)
        meshes.hairMeshFor(style.hairStyle)?.let {
            drawMesh(it, headCenter, sc, sc, sc, yawDeg + headTurnDeg, style.hair.first * 0.96f, style.hair.second * 0.96f, style.hair.third * 0.96f, 0.68f)
        }
        // Fine dynamic hair strands gently swaying in the Ardèche breeze
        val hYawRad = ((yawDeg + headTurnDeg) * PI / 180.0).toFloat()
        val hFwd = Vec3(sin(hYawRad), 0f, cos(hYawRad))
        val hRight = Vec3(cos(hYawRad), 0f, -sin(hYawRad))
        val breezeSwayX = sin(tSec * 1.4f + phase) * 0.14f + sin(tSec * 2.9f + phase * 1.7f) * 0.05f
        val breezeSwayY = cos(tSec * 1.8f + phase) * 0.04f
        val hairBounce = if (pose == Pose.SLOW_WALK) abs(walkCycle) * 0.12f else 0f
        LowPolyCharacterRenderer.drawDynamicHair(
            headPos = headCenter,
            m = sc,
            backZ = -1f,
            faceSignZ = 1f,
            style = style.hairStyle,
            hR = style.hair.first,
            hG = style.hair.second,
            hB = style.hair.third,
            swayX = breezeSwayX,
            swayY = breezeSwayY,
            bounce = hairBounce,
            elapsedSec = tSec + phase,
            drawEllipsoid = drawEllipsoid,
            drawCyl = drawCyl,
            rightDir = hRight,
            fwdDir = hFwd
        )
        if (style.hasBeard) {
            setMaterialMode(3f)
            meshes.beard?.let {
                drawMesh(it, headCenter, sc, sc, sc, yawDeg + headTurnDeg, style.hair.first, style.hair.second, style.hair.third, 0.78f)
            }
        }

        // --- 4. Optional Climbing Backpack & Shoulder-Slung Rope Coil ---
        if (style.hasPack) {
            setMaterialMode(2f)
            val packPos = shoulderCenter + Vec3(0f, -0.21f * sc, 0f) - fwd * (0.145f * sc)
            drawEllipsoid(packPos, 0.145f * sc, 0.235f * sc, 0.105f * sc, style.packColor.first, style.packColor.second, style.packColor.third, 0.88f)
            drawEllipsoid(packPos + Vec3(0f, 0.16f * sc, 0f), 0.132f * sc, 0.085f * sc, 0.098f * sc, style.packColor.first * 0.85f, style.packColor.second * 0.85f, style.packColor.third * 0.85f, 0.90f)
        }
        if (style.hasShoulderRope) {
            drawShoulderRopeCoil(
                shoulder = shoulderCenter + right * (0.09f * sw) + Vec3(0f, 0.01f * sc, 0f),
                fwd = fwd,
                right = right,
                radius = 0.24f * sc,
                color = style.ropeColor,
                drawCyl = drawCyl,
                setMaterialMode = setMaterialMode
            )
        }

        // --- 5. Legs (Sculpted Thigh + Harness Leg Loops + Calf + Climbing Shoes!) ---
        val lKnee: Vec3; val rKnee: Vec3; val lFoot: Vec3; val rFoot: Vec3
        if (isSeated) {
            lKnee = lHip + fwd * (0.36f * sc) + Vec3(0f, 0.02f * sc, 0f) - right * (0.04f * sc)
            rKnee = rHip + fwd * (0.36f * sc) + Vec3(0f, 0.02f * sc, 0f) + right * (0.04f * sc)
            lFoot = lKnee + Vec3(0f, -0.32f * sc, 0f) + fwd * (0.08f * sc)
            rFoot = rKnee + Vec3(0f, -0.32f * sc, 0f) + fwd * (0.08f * sc)
        } else {
            lKnee = (lHip + (feet - right * (0.095f * sc) + fwd * stride)) * 0.5f + fwd * (0.03f * sc)
            rKnee = (rHip + (feet + right * (0.095f * sc) - fwd * stride)) * 0.5f + fwd * (0.03f * sc)
            lFoot = feet - right * (0.095f * sc) + fwd * stride + Vec3(0f, 0.03f * sc, 0f)
            rFoot = feet + right * (0.095f * sc) - fwd * stride + Vec3(0f, 0.03f * sc, 0f)
        }

        val calfCol = if (style.hasLongPants) style.pants else style.skin
        val calfMode = if (style.hasLongPants) 2f else 1f
        val legs = listOf(Triple(lHip, lKnee, lFoot), Triple(rHip, rKnee, rFoot))
        for ((hp, kn, ft) in legs) {
            setMaterialMode(2f)
            meshes.thigh?.let { drawTapered(it, hp, kn, style.pants.first, style.pants.second, style.pants.third, 0.84f, sc) }
            meshes.jointCap?.let { drawMesh(it, kn, 0.070f * sc, 0.070f * sc, 0.070f * sc, 0f, if (style.hasLongPants) style.pants.first else style.skin.first, if (style.hasLongPants) style.pants.second else style.skin.second, if (style.hasLongPants) style.pants.third else style.skin.third, 0.78f) }
            // Harness leg loop around upper thigh
            val loopPos = hp + (kn - hp) * 0.28f
            meshes.legLoop?.let {
                setMaterialMode(0f)
                drawMesh(it, loopPos, sc * 0.96f, sc, sc * 0.96f, yawDeg, style.harness.first, style.harness.second, style.harness.third, 0.72f)
            }
            setMaterialMode(calfMode)
            meshes.calf?.let { drawTapered(it, kn, ft, calfCol.first, calfCol.second, calfCol.third, 0.72f, sc) }
            // Sculpted climbing shoes (upper + rubber sole!)
            setMaterialMode(0f)
            meshes.bootUpper?.let { drawMesh(it, ft, sc, sc, sc, yawDeg, style.shoe.first, style.shoe.second, style.shoe.third, 0.62f) }
            meshes.bootSole?.let { drawMesh(it, ft, sc, sc, sc, yawDeg, 0.07f, 0.07f, 0.08f, 0.94f) }
        }

        // --- 6. Arms & Hands (Calm, minimal natural poses!) ---
        val gentleArm = sin(tSec * 1.1f + phase) * 0.018f * sc
        val lElbow: Vec3; val rElbow: Vec3; val lHand: Vec3; val rHand: Vec3
        when (pose) {
            Pose.STANDING_GEAR_CHECK -> {
                lElbow = lShoulder + Vec3(0f, -0.25f * sc, 0f) - right * (0.04f * sc) + fwd * (0.08f * sc)
                rElbow = rShoulder + Vec3(0f, -0.25f * sc, 0f) + right * (0.04f * sc) + fwd * (0.08f * sc)
                lHand = hip + fwd * (0.24f * sc) - right * (0.06f * sc) + Vec3(0f, 0.14f * sc + gentleArm, 0f)
                rHand = hip + fwd * (0.24f * sc) + right * (0.06f * sc) + Vec3(0f, 0.16f * sc - gentleArm, 0f)
            }
            Pose.STANDING_LOOKING_UP -> {
                lElbow = lShoulder + Vec3(0f, -0.26f * sc, 0f) - right * (0.05f * sc) + fwd * (0.03f * sc)
                rElbow = rShoulder + Vec3(0f, -0.24f * sc, 0f) + right * (0.06f * sc) + fwd * (0.08f * sc)
                lHand = lHip - right * (0.12f * sc) + fwd * (0.06f * sc) + Vec3(0f, 0.04f * sc + gentleArm * 0.5f, 0f)
                rHand = rShoulder + fwd * (0.14f * sc) + Vec3(0f, -0.05f * sc, 0f) // Resting casually near strap/chin
            }
            Pose.SEATED -> {
                lElbow = lShoulder + Vec3(0f, -0.26f * sc, 0f) + fwd * (0.06f * sc)
                rElbow = rShoulder + Vec3(0f, -0.26f * sc, 0f) + fwd * (0.06f * sc)
                lHand = lKnee - right * (0.02f * sc) + Vec3(0f, 0.06f * sc + gentleArm * 0.4f, 0f)
                rHand = rKnee + right * (0.02f * sc) + Vec3(0f, 0.06f * sc - gentleArm * 0.4f, 0f)
            }
            Pose.SLOW_WALK -> {
                lElbow = lShoulder + Vec3(0f, -0.26f * sc, 0f) - right * (0.04f * sc) - fwd * (stride * 0.45f)
                rElbow = rShoulder + Vec3(0f, -0.26f * sc, 0f) + right * (0.04f * sc) + fwd * (stride * 0.45f)
                lHand = lHip - right * (0.15f * sc) - fwd * (stride * 0.65f) + Vec3(0f, 0.05f * sc, 0f)
                rHand = rHip + right * (0.15f * sc) + fwd * (stride * 0.65f) + Vec3(0f, 0.05f * sc, 0f)
            }
            Pose.STANDING_RELAXED -> {
                lElbow = lShoulder + Vec3(0f, -0.26f * sc, 0f) - right * (0.05f * sc) + fwd * (0.02f * sc)
                rElbow = rShoulder + Vec3(0f, -0.26f * sc, 0f) + right * (0.05f * sc) + fwd * (0.02f * sc)
                lHand = lHip - right * (0.13f * sc) + fwd * (0.06f * sc + gentleArm) + Vec3(0f, 0.02f * sc, 0f)
                rHand = rHip + right * (0.13f * sc) + fwd * (0.05f * sc - gentleArm) + Vec3(0f, 0.02f * sc, 0f)
            }
        }

        // Skin shading on sculpted arms, elbows & hands
        val armData = listOf(Triple(lShoulder, lElbow, lHand) to true, Triple(rShoulder, rElbow, rHand) to false)
        for ((pts, isLeft) in armData) {
            val (sh, el, ha) = pts
            setMaterialMode(2f)
            meshes.jointCap?.let { drawMesh(it, sh, 0.058f * sc, 0.058f * sc, 0.058f * sc, 0f, style.shirt.first, style.shirt.second, style.shirt.third, 0.82f) }
            setMaterialMode(1f)
            meshes.upperArm?.let { drawTapered(it, sh, el, style.skin.first, style.skin.second, style.skin.third, 0.60f, sc) }
            meshes.jointCap?.let { drawMesh(it, el, 0.048f * sc, 0.048f * sc, 0.048f * sc, 0f, style.skin.first, style.skin.second, style.skin.third, 0.60f) }
            meshes.forearm?.let { drawTapered(it, el, ha, style.skin.first, style.skin.second, style.skin.third, 0.60f, sc) }
            val hm = if (isLeft) meshes.handLeft else meshes.handRight
            hm?.let { drawMesh(it, ha, sc, sc, sc, yawDeg, style.skin.first, style.skin.second, style.skin.third, 0.58f) }
                ?: drawSphere(ha, 0.040f * sc, style.skin.first, style.skin.second, style.skin.third, 0.60f)
        }
        setMaterialMode(0f)
    }

    private fun drawGroundRopeCoil(
        center: Vec3,
        radius: Float,
        color: Triple<Float, Float, Float>,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        setMaterialMode: (Float) -> Unit
    ) {
        setMaterialMode(0f)
        val segs = 12
        for (layer in 0..1) {
            val r = radius * (1f - layer * 0.22f)
            val yOff = layer * 0.026f
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
                val p0 = center + Vec3(cos(a0) * r, yOff, sin(a0) * r)
                val p1 = center + Vec3(cos(a1) * r, yOff, sin(a1) * r)
                drawCyl(p0, p1, 0.022f, color.first, color.second, color.third, 0.78f)
            }
        }
    }

    private fun drawShoulderRopeCoil(
        shoulder: Vec3,
        fwd: Vec3,
        right: Vec3,
        radius: Float,
        color: Triple<Float, Float, Float>,
        drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit,
        setMaterialMode: (Float) -> Unit
    ) {
        setMaterialMode(0f)
        val segs = 12
        val loopCenter = shoulder - Vec3(0f, radius * 0.88f, 0f) + right * 0.03f
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
            val p0 = loopCenter + fwd * (cos(a0) * radius * 0.68f) + Vec3(0f, sin(a0) * radius, 0f) - right * (cos(a0) * 0.06f)
            val p1 = loopCenter + fwd * (cos(a1) * radius * 0.68f) + Vec3(0f, sin(a1) * radius, 0f) - right * (cos(a1) * 0.06f)
            drawCyl(p0, p1, 0.024f, color.first, color.second, color.third, 0.76f)
        }
    }
}
