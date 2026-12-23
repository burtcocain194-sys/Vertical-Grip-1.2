package com.example.ui.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Water
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine3d.RenderOverlayState
import com.example.engine3d.RockSurfaceField
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.model.CharacterVisualProfile
import com.example.model.ClimbPhase
import com.example.model.ClimbTrainingReport
import com.example.model.HeartRateZone
import com.example.model.LoweringMood
import com.example.model.MuscleGroup
import com.example.model.ClimbingEvent
import com.example.model.LimbType
import com.example.model.PhysicsSnapshot
import com.example.model.SkillType
import com.example.model.TrainingCategoryScore
import com.example.model.Vec2
import com.example.ui.formatClimbTime
import com.example.ui.theme.CarabinerGold
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.GripModerate
import com.example.ui.theme.GripOverhang
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateDeep
import com.example.ui.theme.SlateSurface
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.SharedFlow
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun ClimbingGameScreen(
    surfaceField: RockSurfaceField,
    snapshot: PhysicsSnapshot,
    events: SharedFlow<ClimbingEvent>,
    isNewBest: Boolean,
    isFirstAscent: Boolean,
    showFirstTip: Boolean,
    showGripHeatmap: Boolean,
    orbitYawDeg: Float,
    orbitPitchDeg: Float,
    characterVisual: CharacterVisualProfile?,
    trainingReport: ClimbTrainingReport? = null,
    useNextGenCharacter: Boolean = true,
    onPhysicsStep: (Float) -> PhysicsSnapshot,
    onJoystickDragStart: (LimbType) -> Unit,
    onJoystickDrag: (LimbType, Vec2) -> Unit,
    onJoystickRelease: (LimbType) -> Unit,
    onJoystickShakeOut: (LimbType, Boolean) -> Unit,
    onGrabRopePad: (LimbType) -> Unit,
    onCancelRopeClip: () -> Unit,
    onToggleGripHeatmap: () -> Unit,
    onOrbitDrag: (Float, Float) -> Unit,
    onResetOrbit: () -> Unit,
    onDismissFirstTip: () -> Unit,
    onSkipLowering: () -> Unit,
    onResumeFromBolt: () -> Unit,
    onLowerOffAfterFall: () -> Unit,
    onRestart: () -> Unit,
    onNextRoute: () -> Unit,
    onReturnToCrag: () -> Unit,
    onBack: () -> Unit,
    onOpenGuide: () -> Unit
) {
    BackHandler(onBack = onBack)

    val haptic = LocalHapticFeedback.current

    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is ClimbingEvent.HoldGrabbed -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                is ClimbingEvent.ShakeStarted -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                is ClimbingEvent.BoltClipped -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                is ClimbingEvent.LimbSlipped,
                ClimbingEvent.FallStarted -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                ClimbingEvent.SummitReached,
                is ClimbingEvent.LoweringStarted -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                else -> Unit
            }
        }
    }

    val overlayState = RenderOverlayState(
        snapshot = snapshot,
        showHeatmap = showGripHeatmap,
        brushActive = false,
        orbitYawDeg = orbitYawDeg,
        orbitPitchDeg = orbitPitchDeg,
        characterVisual = characterVisual,
        useNextGenCharacter = useNextGenCharacter
    )

    val density = LocalDensity.current
    var lhBounds by remember { mutableStateOf(Rect.Zero) }
    var rhBounds by remember { mutableStateOf(Rect.Zero) }
    var lfBounds by remember { mutableStateOf(Rect.Zero) }
    var rfBounds by remember { mutableStateOf(Rect.Zero) }
    val canSwipeToClip = snapshot.phase == ClimbPhase.CLIMBING &&
        snapshot.hasClippingUI &&
        snapshot.ropeClip.canGrabRope &&
        !snapshot.ropeClip.isHoldingRope

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(canSwipeToClip) {
                if (!canSwipeToClip) return@pointerInput
                val minSwipeDistPx = with(density) { 64.dp.toPx() }
                val minUpDeltaPx = with(density) { 36.dp.toPx() }
                val targetInflatePx = with(density) { 42.dp.toPx() }
                val joyPadGuardPx = with(density) { 10.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = true,
                        pass = PointerEventPass.Initial
                    )
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val start = down.position
                    val inLowerCenterZone = start.x in (w * 0.16f)..(w * 0.84f) &&
                        start.y in (h * 0.64f)..(h * 0.98f)
                    val startedOnJoystick = listOf(lhBounds, rhBounds, lfBounds, rfBounds)
                        .any { !it.isEmpty && it.inflate(joyPadGuardPx).contains(start) }
                    if (!inLowerCenterZone || startedOnJoystick) return@awaitEachGesture

                    val rhTarget = if (!rhBounds.isEmpty) rhBounds.inflate(targetInflatePx) else Rect.Zero
                    val lhTarget = if (!lhBounds.isEmpty) lhBounds.inflate(targetInflatePx) else Rect.Zero
                    var triggered = false

                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val cur = change.position
                        val dx = cur.x - start.x
                        val dy = cur.y - start.y
                        val dist = hypot(dx, dy)
                        if (!triggered && dist >= minSwipeDistPx && dy <= -minUpDeltaPx) {
                            when {
                                !rhTarget.isEmpty && rhTarget.contains(cur) && dx > 0f -> {
                                    triggered = true
                                    change.consume()
                                    onGrabRopePad(LimbType.RIGHT_HAND)
                                }
                                !lhTarget.isEmpty && lhTarget.contains(cur) && dx < 0f -> {
                                    triggered = true
                                    change.consume()
                                    onGrabRopePad(LimbType.LEFT_HAND)
                                }
                            }
                        } else if (triggered) {
                            change.consume()
                        }
                    }
                }
            }
    ) {
        // 1. Real OpenGL ES 3.0 3D World Engine (physics runs directly on GL vsync)
        ClimbingGLView(
            surfaceField = surfaceField,
            overlayState = overlayState,
            onPhysicsStep = onPhysicsStep,
            onOrbitDrag = onOrbitDrag,
            onResetOrbit = onResetOrbit,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Clean Broadcast Telemetry Header (NO Pinsel button, NO Camera View button!)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateDeep.copy(alpha = 0.84f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("game_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = ChalkWhite
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = snapshot.route.name.uppercase(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = ChalkWhite,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = SafetyOrange
                            ) {
                                Text(
                                    text = snapshot.route.grade,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = ChalkWhite,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LinearProgressIndicator(
                                progress = { snapshot.progressFraction },
                                color = CarabinerGold,
                                trackColor = ChalkWhite.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${snapshot.altitudeMeters.roundToInt()}/${snapshot.route.anchorBolt.y.roundToInt()}m · ${formatClimbTime(snapshot.elapsedMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SandMuted
                            )
                        }
                    }

                    IconButton(
                        onClick = onRestart,
                        modifier = Modifier.testTag("game_restart_button")
                    ) {
                        Icon(Icons.Filled.Refresh, stringResource(R.string.cd_restart), tint = ChalkWhite)
                    }

                    IconButton(
                        onClick = onOpenGuide,
                        modifier = Modifier.testTag("game_guide_button")
                    ) {
                        Icon(Icons.Filled.HelpOutline, stringResource(R.string.cd_guide), tint = ChalkWhite)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val slopeColor = when {
                    snapshot.surfaceSlopeDegrees >= 106 -> GripOverhang
                    snapshot.surfaceSlopeDegrees >= 96 -> GripModerate
                    else -> GripExcellent
                }
                val clippedIntermediate = snapshot.route.bolts.count { !it.isAnchor && it.id in snapshot.clippedBoltIds }
                val totalIntermediate = snapshot.route.bolts.count { !it.isAnchor }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SlateDeep.copy(alpha = 0.80f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "${snapshot.surfaceSlopeDegrees}°",
                            style = MaterialTheme.typography.labelSmall,
                            color = slopeColor
                        )
                        if (snapshot.hasClippingUI && totalIntermediate > 0) {
                            Text("  ·  EXEN $clippedIntermediate/$totalIntermediate", style = MaterialTheme.typography.labelSmall, color = SandMuted)
                        }
                        val hrColor = when (snapshot.heartRateZone) {
                            HeartRateZone.OPTIMAL -> GripExcellent
                            HeartRateZone.HIGH -> GripOverhang
                            HeartRateZone.LOW -> SandMuted
                        }
                        val anyMuscleLow = snapshot.muscleFatigue.forearm < 35f ||
                            snapshot.muscleFatigue.upperArm < 35f ||
                            snapshot.muscleFatigue.thigh < 35f ||
                            snapshot.muscleFatigue.calf < 35f ||
                            snapshot.muscleFatigue.core < 35f
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = "Puls",
                            tint = hrColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${snapshot.heartRateBpm}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = hrColor,
                            modifier = Modifier.testTag("hud_pulse_bpm")
                        )
                        if (anyMuscleLow) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(GripOverhang)
                            )
                        }
                    }
                }

                // Grip Heatmap Analysis toggle on outdoor rock cliffs
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (showGripHeatmap) GripExcellent.copy(alpha = 0.90f) else SlateDeep.copy(alpha = 0.80f),
                    border = BorderStroke(1.dp, if (showGripHeatmap) GripExcellent else Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleGripHeatmap)
                        .testTag("tool_analysis_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Filled.Layers, stringResource(R.string.tool_analysis), tint = if (showGripHeatmap) SlateDeep else ChalkWhite, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.tool_analysis), style = MaterialTheme.typography.labelSmall, color = if (showGripHeatmap) SlateDeep else ChalkWhite)
                    }
                }
            }

            if (snapshot.phase == ClimbPhase.CLIMBING && snapshot.fallEffectSecondsRemaining > 0f) {
                Spacer(modifier = Modifier.height(6.dp))
                val secsLeft = ceil(snapshot.fallEffectSecondsRemaining).toInt().coerceIn(1, 40)
                val adrPct = (snapshot.adrenalineLevel * 100f).roundToInt().coerceIn(0, 100)
                val mutDelta = snapshot.courageDelta.roundToInt()
                val krfBoost = snapshot.strengthBoostPct.roundToInt()
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SlateDeep.copy(alpha = 0.86f),
                    border = BorderStroke(1.dp, GripOverhang.copy(alpha = 0.72f)),
                    modifier = Modifier.testTag("fall_adrenaline_hud")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "ADR $adrPct%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = GripOverhang
                        )
                        Text(
                            text = "MUT $mutDelta",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = CarabinerGold
                        )
                        Text(
                            text = "KRF +$krfBoost%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = GripExcellent
                        )
                        Text(
                            text = "${secsLeft}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = SandMuted
                        )
                    }
                }
            }
        }

        // Subtle live target surface grip pill while dragging a hand/foot
        val featureName = snapshot.activeDragFeatureName
        val gripPct = snapshot.activeDragGripPct
        val rcTop = snapshot.ropeClip
        val statusTopOffset = if (snapshot.phase == ClimbPhase.CLIMBING && snapshot.fallEffectSecondsRemaining > 0f) 142.dp else 112.dp
        if (snapshot.phase == ClimbPhase.CLIMBING && !rcTop.isHoldingRope && snapshot.isHangingFromRope) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SlateDeep.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, CarabinerGold.copy(alpha = 0.85f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = statusTopOffset)
                    .testTag("hanging_status_pill")
            ) {
                Text(
                    text = if (snapshot.wallSwingOffset > 0.45f) {
                        "Im Seil gesichert · schwingt zur Wand..."
                    } else {
                        "Im Seil gesichert (kaum Kraft) · ruhig greifen"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = CarabinerGold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        } else if (snapshot.phase == ClimbPhase.CLIMBING && snapshot.isStandingOnGround) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SlateDeep.copy(alpha = 0.82f),
                border = BorderStroke(1.dp, GripExcellent.copy(alpha = 0.7f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = statusTopOffset)
                    .testTag("ground_start_pill")
            ) {
                Text(
                    text = "Auf festem Boden · Hände & Füße an den Fels",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChalkWhite,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        } else if (featureName != null && gripPct != null && snapshot.phase == ClimbPhase.CLIMBING) {
            val gCol = when {
                gripPct >= 72 -> GripExcellent
                gripPct >= 48 -> GripModerate
                else -> GripOverhang
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SlateDeep.copy(alpha = 0.86f),
                border = BorderStroke(1.dp, gCol.copy(alpha = 0.8f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = statusTopOffset)
            ) {
                Text(
                    text = "$featureName · GRIP $gripPct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = gCol,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        // Subtle pulsing strain/pump edge vignette while clipping with fatigued supporting limbs!
        if (snapshot.phase == ClimbPhase.CLIMBING && rcTop.isHoldingRope && rcTop.clipTremorFactor > 0.35f) {
            val vigAlpha = ((rcTop.clipTremorFactor - 0.35f) * 0.42f).coerceIn(0f, 0.28f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            colors = listOf(Color.Transparent, GripOverhang.copy(alpha = vigAlpha)),
                            radius = 900f
                        )
                    )
            )
        }

        // Top-Rope 1.0s hold progress pill when touching the top hold!
        if (snapshot.phase == ClimbPhase.CLIMBING && snapshot.isTopRope && snapshot.topHoldProgress > 0f) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SlateDeep.copy(alpha = 0.90f),
                border = BorderStroke(1.5.dp, CarabinerGold),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 148.dp)
                    .testTag("toprope_hold_pill")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "TOP HALTEN ${(snapshot.topHoldProgress * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = CarabinerGold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { snapshot.topHoldProgress },
                        color = GripExcellent,
                        trackColor = ChalkWhite.copy(alpha = 0.18f),
                        modifier = Modifier
                            .width(128.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        }

        // Animated Arc/Hook Clipping Tutorial Overlay for Level 4 first 2 quickdraws!
        AnimatedVisibility(
            visible = snapshot.phase == ClimbPhase.CLIMBING &&
                snapshot.hasClippingUI &&
                snapshot.showClipTutorialOverlay &&
                (snapshot.ropeClip.canGrabRope || snapshot.ropeClip.isHoldingRope),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 80.dp)
        ) {
            ClipArcTutorialOverlay(isHoldingRope = snapshot.ropeClip.isHoldingRope)
        }

        // 3. Lower Ergonomic Stacked Control Deck (LH above LF, RH above RF)
        if (snapshot.phase == ClimbPhase.CLIMBING) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                // Left Stack: LH directly above LF
                Column(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    LimbJoystick(
                        limbType = LimbType.LEFT_HAND,
                        limbState = snapshot.limbs[LimbType.LEFT_HAND],
                        onDragStart = { onJoystickDragStart(LimbType.LEFT_HAND) },
                        onDrag = { onJoystickDrag(LimbType.LEFT_HAND, it) },
                        onRelease = { onJoystickRelease(LimbType.LEFT_HAND) },
                        onShakeOut = { onJoystickShakeOut(LimbType.LEFT_HAND, it) },
                        joystickSize = 104.dp,
                        isClipping = rcTop.isHoldingRope,
                        modifier = Modifier.onGloballyPositioned { lhBounds = it.boundsInRoot() }
                    )
                    LimbJoystick(
                        limbType = LimbType.LEFT_FOOT,
                        limbState = snapshot.limbs[LimbType.LEFT_FOOT],
                        onDragStart = { onJoystickDragStart(LimbType.LEFT_FOOT) },
                        onDrag = { onJoystickDrag(LimbType.LEFT_FOOT, it) },
                        onRelease = { onJoystickRelease(LimbType.LEFT_FOOT) },
                        onShakeOut = { onJoystickShakeOut(LimbType.LEFT_FOOT, it) },
                        joystickSize = 104.dp,
                        modifier = Modifier.onGloballyPositioned { lfBounds = it.boundsInRoot() }
                    )
                }

                // Center: Optional Abbrechen button while clipping + compact SPANNUNG telemetry pill
                val tensionPct = (snapshot.coreTension * 100f).roundToInt()
                val showCancelClipBtn = snapshot.hasClippingUI && !snapshot.isTopRope && rcTop.isHoldingRope
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                ) {
                    if (showCancelClipBtn) {
                        OutlinedButton(
                            onClick = onCancelRopeClip,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, GripOverhang.copy(alpha = 0.85f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SlateDeep.copy(alpha = 0.88f),
                                contentColor = ChalkWhite
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("cancel_clip_button")
                        ) {
                            Text(
                                text = "Abbrechen",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    if (!rcTop.isHoldingRope) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SlateDeep.copy(alpha = 0.84f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            Text(
                                text = "SPANNUNG $tensionPct%",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = if (tensionPct >= 60) GripExcellent else GripOverhang,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Right Stack: RH directly above RF
                Column(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.BottomEnd)
                ) {
                    LimbJoystick(
                        limbType = LimbType.RIGHT_HAND,
                        limbState = snapshot.limbs[LimbType.RIGHT_HAND],
                        onDragStart = { onJoystickDragStart(LimbType.RIGHT_HAND) },
                        onDrag = { onJoystickDrag(LimbType.RIGHT_HAND, it) },
                        onRelease = { onJoystickRelease(LimbType.RIGHT_HAND) },
                        onShakeOut = { onJoystickShakeOut(LimbType.RIGHT_HAND, it) },
                        joystickSize = 104.dp,
                        isClipping = rcTop.isHoldingRope,
                        modifier = Modifier.onGloballyPositioned { rhBounds = it.boundsInRoot() }
                    )
                    LimbJoystick(
                        limbType = LimbType.RIGHT_FOOT,
                        limbState = snapshot.limbs[LimbType.RIGHT_FOOT],
                        onDragStart = { onJoystickDragStart(LimbType.RIGHT_FOOT) },
                        onDrag = { onJoystickDrag(LimbType.RIGHT_FOOT, it) },
                        onRelease = { onJoystickRelease(LimbType.RIGHT_FOOT) },
                        onShakeOut = { onJoystickShakeOut(LimbType.RIGHT_FOOT, it) },
                        joystickSize = 104.dp,
                        modifier = Modifier.onGloballyPositioned { rfBounds = it.boundsInRoot() }
                    )
                }
            }
        }

        // First-climb compact hint pill
        AnimatedVisibility(
            visible = showFirstTip && snapshot.phase == ClimbPhase.CLIMBING,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 152.dp, start = 20.dp, end = 20.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateDeep.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onDismissFirstTip)
                    .testTag("first_climb_tip")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text("Hand/Fuß ziehen · Mittig wischen für Kamera (2× Tippen = Reset)", style = MaterialTheme.typography.labelSmall, color = ChalkWhite, textAlign = TextAlign.Center)
                    if (snapshot.hasClippingUI) {
                        Text("An Exen: Vom Seil unten schräg auf RH/LH wischen → Seilspitze von außen gegen den Schnapper drücken", style = MaterialTheme.typography.labelSmall, color = CarabinerGold, textAlign = TextAlign.Center)
                    }
                }
            }
        }

        // 4. Caught on Rope / Fell in Water Overlay Card
        AnimatedVisibility(
            visible = snapshot.phase == ClimbPhase.CAUGHT_ON_ROPE,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val isWater = snapshot.fellInWater
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SlateSurface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, SlateBorder),
                shadowElevation = 12.dp,
                modifier = Modifier.padding(horizontal = 28.dp).fillMaxWidth()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background((if (isWater) Color(0xFF1A96B8) else GripOverhang).copy(alpha = 0.22f))
                    ) {
                        Icon(
                            if (isWater) Icons.Filled.Water else Icons.Filled.WarningAmber,
                            null,
                            tint = if (isWater) Color(0xFF42C5E8) else GripOverhang,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (isWater) "Platsch! Ins Meer!" else stringResource(R.string.fallen_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = ChalkWhite
                    )
                    if (isWater) {
                        Text(
                            text = "Kein Problem — schwimm zurück an den Fels und versuch es nochmal!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SandMuted,
                            textAlign = TextAlign.Center
                        )
                    } else if (snapshot.fallEffectSecondsRemaining > 0f) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val secsLeft = ceil(snapshot.fallEffectSecondsRemaining).toInt().coerceIn(1, 40)
                        val adrPct = (snapshot.adrenalineLevel * 100f).roundToInt().coerceIn(0, 100)
                        val mutDelta = snapshot.courageDelta.roundToInt()
                        val krfBoost = snapshot.strengthBoostPct.roundToInt()
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(SlateDeep.copy(alpha = 0.9f))
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("fallen_stats_row")
                        ) {
                            Text("ADR $adrPct%", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = GripOverhang)
                            Text("MUT $mutDelta", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = CarabinerGold)
                            Text("KRF +$krfBoost%", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = GripExcellent)
                            Text("${secsLeft}s", style = MaterialTheme.typography.labelSmall, color = SandMuted)
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    if (snapshot.hasRope) {
                        Button(
                            onClick = onResumeFromBolt,
                            colors = ButtonDefaults.buttonColors(containerColor = SafetyOrange),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("resume_bolt_button")
                        ) {
                            Text(stringResource(R.string.continue_climbing), style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onLowerOffAfterFall,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, CarabinerGold.copy(alpha = 0.78f)),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fallen_lower_off_button")
                        ) {
                            Text("Ablassen", color = CarabinerGold, style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    OutlinedButton(
                        onClick = onRestart,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fallen_restart_button")
                    ) {
                        Text(if (isWater) "Nochmal klettern" else stringResource(R.string.restart_route), color = ChalkWhite)
                    }
                }
            }
        }

        // 4b. Animated 3D Lowering ("Ablassen") Overlay
        AnimatedVisibility(
            visible = snapshot.phase == ClimbPhase.LOWERING,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 18.dp)
        ) {
            val moodAccent = when (snapshot.loweringMood) {
                LoweringMood.EXHAUSTED_LIMP -> GripOverhang
                LoweringMood.CELEBRATING -> CarabinerGold
                LoweringMood.CALM_ROUTINE -> GripExcellent
            }
            val moodTitle = when {
                !snapshot.loweringFromSummit -> "Ablassen"
                snapshot.loweringMood == LoweringMood.EXHAUSTED_LIMP -> "Völlig ausgepowert!"
                snapshot.loweringMood == LoweringMood.CELEBRATING -> if (snapshot.isFirstAscent || isFirstAscent) "Erstbegehung geschafft!" else "Was für eine Route!"
                else -> "Sauber abgelassen"
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SlateDeep.copy(alpha = 0.88f),
                border = BorderStroke(1.5.dp, moodAccent.copy(alpha = 0.80f)),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lowering_overlay")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = moodTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = moodAccent
                            )
                            Text(
                                text = "${snapshot.loweringMood.badge} · Ablassen ${(snapshot.loweringProgress * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = SandMuted
                            )
                        }
                        OutlinedButton(
                            onClick = onSkipLowering,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ChalkWhite.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("skip_lowering_button")
                        ) {
                            Text("Überspringen", color = ChalkWhite, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    LinearProgressIndicator(
                        progress = { snapshot.loweringProgress.coerceIn(0f, 1f) },
                        color = moodAccent,
                        trackColor = ChalkWhite.copy(alpha = 0.16f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        }

        // 5. Post-Climb Evaluation Overlay Card (Performance Score, UIAA Grade Recommendation & Skill Deltas)
        AnimatedVisibility(
            visible = snapshot.phase == ClimbPhase.SUMMIT,
            enter = fadeIn() + scaleIn(initialScale = 0.90f),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val report = trainingReport
            val isAborted = report?.isSummit == false
            val showFirstAscent = !isAborted && (isFirstAscent || (report?.isFirstAscent == true))
            val perfColor = when {
                isAborted -> SafetyOrange
                (report?.performanceScore ?: 70) >= 82 -> GripExcellent
                (report?.performanceScore ?: 70) >= 58 -> CarabinerGold
                else -> SafetyOrange
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SlateSurface.copy(alpha = 0.97f),
                border = BorderStroke(1.dp, SlateBorder),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .padding(horizontal = 18.dp, vertical = 18.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(perfColor.copy(alpha = 0.22f))
                    ) {
                        Icon(
                            imageVector = if (isAborted) Icons.Filled.Flag else Icons.Filled.EmojiEvents,
                            contentDescription = "Auswertung",
                            tint = perfColor,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showFirstAscent) {
                            Surface(shape = RoundedCornerShape(6.dp), color = CarabinerGold) {
                                Text(
                                    text = "ERSTBEGEHUNG",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = SlateDeep,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (isNewBest) {
                            Surface(shape = RoundedCornerShape(6.dp), color = GripExcellent) {
                                Text(
                                    text = stringResource(R.string.new_best),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = SlateDeep,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = when {
                            isAborted -> report?.performanceLabel?.ifBlank { "Route abgebrochen" } ?: "Route abgebrochen"
                            report != null -> report.performanceLabel
                            else -> stringResource(R.string.summit_reached)
                        },
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = ChalkWhite,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "${snapshot.route.name} · UIAA ${snapshot.route.grade}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SandMuted,
                        textAlign = TextAlign.Center
                    )
                    if (!report?.performanceDetail.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = report!!.performanceDetail,
                            style = MaterialTheme.typography.labelSmall,
                            color = ChalkWhite.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    // Core KPI strip
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SlateDeep)
                            .padding(vertical = 10.dp)
                    ) {
                        SummitStat("Leistung", "${report?.performanceScore ?: 0}/100")
                        SummitStat(stringResource(R.string.label_time), formatClimbTime(snapshot.elapsedMs))
                        SummitStat(stringResource(R.string.label_falls), snapshot.falls.toString())
                        SummitStat("Energie", "${snapshot.averageStamina.roundToInt()}%")
                    }

                    if (report != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        EvaluationSkillMatchSection(report = report)
                        Spacer(modifier = Modifier.height(10.dp))
                        TrainingReportSection(report = report)
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = onNextRoute,
                        colors = ButtonDefaults.buttonColors(containerColor = SafetyOrange),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("summit_next_route_button")
                    ) {
                        Text(
                            text = stringResource(R.string.next_route),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onRestart,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("summit_restart_button")
                        ) {
                            Text("Nochmal", color = ChalkWhite)
                        }
                        OutlinedButton(
                            onClick = onReturnToCrag,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("summit_routes_button")
                        ) {
                            Text("Zur 3D-Felsansicht", color = ChalkWhite, maxLines = 1, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EvaluationSkillMatchSection(report: ClimbTrainingReport) {
    val rec = report.gradeRecommendation
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateDeep.copy(alpha = 0.90f))
            .padding(12.dp)
            .testTag("evaluation_skill_match_card")
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "SKILLS VS. ROUTE",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = CarabinerGold
            )
            Text(
                text = "Eff. ${report.climberEffectiveSkill} · Empf. ${report.routeRecommendedSkill}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = ChalkWhite
            )
        }
        if (rec != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                RecChip("Komfort", rec.comfortRange.removePrefix("UIAA "), GripExcellent, Modifier.weight(1f))
                RecChip("Optimal", rec.optimalRange.removePrefix("UIAA "), CarabinerGold, Modifier.weight(1f))
                RecChip("Limit", rec.challengeRange.removePrefix("UIAA "), SafetyOrange, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RecChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = SandMuted)
            Text(value, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp), color = color)
        }
    }
}

@Composable
private fun TrainingReportSection(report: ClimbTrainingReport) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateDeep.copy(alpha = 0.90f))
            .padding(12.dp)
            .testTag("training_report_card")
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "TRAININGS-AUSWERTUNG",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = CarabinerGold
            )
            Text(
                text = "Gesamt +${"%.1f".format(report.totalGain)} Pkt",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = GripExcellent
            )
        }
        report.categories.forEach { cat ->
            TrainingCategoryRow(cat)
        }
        if (report.avgHeartRateBpm > 0 || report.fatDeltaKg != 0f) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(SlateCard.copy(alpha = 0.65f))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "Ø Puls ${report.avgHeartRateBpm} BPM",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChalkWhite
                )
                val fatText = if (report.fatDeltaKg <= 0f) {
                    "Fett ${"%.2f".format(report.fatDeltaKg)} kg"
                } else {
                    "Fett +${"%.2f".format(report.fatDeltaKg)} kg"
                }
                Text(
                    text = fatText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (report.fatDeltaKg < 0f) GripExcellent else SandMuted
                )
            }
        }
        // Vorher -> Nachher deltas for all 7 skills
        val before = report.beforeSkills
        val after = report.afterSkills
        if (before != null && after != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "SKILLS VORHER → NACHHER",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                color = SandMuted
            )
            val displaySkills = listOf(
                SkillType.AUSDAUER,
                SkillType.KRAFT,
                SkillType.GELENKIGKEIT,
                SkillType.BALANCE,
                SkillType.GRIFFKRAFT,
                SkillType.KONZENTRATION,
                SkillType.MUT
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                displaySkills.forEach { st ->
                    val bVal = before[st]
                    val aVal = after[st]
                    val delta = aVal - bVal
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(st.displayName, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = SandMuted)
                        Text(
                            text = "${"%.1f".format(bVal)} → ${"%.1f".format(aVal)}" +
                                if (delta >= 0.05f) " (+${"%.1f".format(delta)})" else "",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (delta >= 0.05f) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (delta >= 0.05f) GripExcellent else ChalkWhite
                        )
                    }
                }
            }
        }
        if (report.muscleGains.isNotEmpty() || (before != null && after != null)) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MuscleGroup.entries.forEach { group ->
                    val g = report.muscleGains[group] ?: 0f
                    val afterVal = after?.getMuscle(group)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = SlateCard.copy(alpha = 0.7f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp)
                        ) {
                            Text(group.shortName, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = SandMuted)
                            if (afterVal != null) {
                                Text(
                                    text = "${afterVal.roundToInt()}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    color = ChalkWhite
                                )
                            }
                            Text(
                                text = "+${"%.1f".format(g)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = if (g >= 0.2f) GripExcellent else CarabinerGold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrainingCategoryRow(category: TrainingCategoryScore) {
    val barColor = when {
        category.scorePct >= 75 -> GripExcellent
        category.scorePct >= 45 -> CarabinerGold
        else -> SafetyOrange
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "${category.label} · ${category.scorePct}%",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = ChalkWhite
            )
            Text(
                text = category.skillGainLabel,
                style = MaterialTheme.typography.labelSmall,
                color = barColor
            )
        }
        LinearProgressIndicator(
            progress = { (category.scorePct / 100f).coerceIn(0f, 1f) },
            color = barColor,
            trackColor = ChalkWhite.copy(alpha = 0.14f),
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
        )
        Text(
            text = category.detailText,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = SandMuted
        )
    }
}

@Composable
private fun ClipArcTutorialOverlay(isHoldingRope: Boolean) {
    val transition = rememberInfiniteTransition(label = "clip_arc")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart),
        label = "arc_progress"
    )
    // Completely transparent overlay so the 3D wall and Exe stay 100% visible!
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SlateDeep.copy(alpha = 0.52f),
            border = BorderStroke(1.dp, CarabinerGold.copy(alpha = 0.65f))
        ) {
            Text(
                text = if (!isHoldingRope) "1. Vom Seil unten schräg auf RH oder LH wischen" else "2. Seilspitze von außen gegen den Schnapper drücken!",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = CarabinerGold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(modifier = Modifier.size(width = 188.dp, height = 96.dp)) {
            val start = Offset(size.width * 0.20f, size.height * 0.84f)
            val ctrl = Offset(size.width * 0.88f, size.height * 0.56f)
            val end = Offset(size.width * 0.52f, size.height * 0.14f)

            val path = Path().apply {
                moveTo(start.x, start.y)
                quadraticTo(ctrl.x, ctrl.y, end.x, end.y)
            }
            // Subtle dark outline underneath for readability over bright rock/holds with ZERO card background
            drawPath(
                path = path,
                color = Color.Black.copy(alpha = 0.42f),
                style = Stroke(width = 9f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 11f)))
            )
            drawPath(
                path = path,
                color = ChalkWhite.copy(alpha = 0.88f),
                style = Stroke(width = 4.5f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 11f)))
            )
            // Exe target ring with subtle contrast halo
            drawCircle(color = Color.Black.copy(alpha = 0.35f), radius = 17f, center = end, style = Stroke(width = 7f))
            drawCircle(color = CarabinerGold, radius = 17f, center = end, style = Stroke(width = 3.5f))

            // Animated hand-with-rope dot following the curved hook path
            val inv = 1f - t
            val px = inv * inv * start.x + 2f * inv * t * ctrl.x + t * t * end.x
            val py = inv * inv * start.y + 2f * inv * t * ctrl.y + t * t * end.y
            drawCircle(color = Color.Black.copy(alpha = 0.35f), radius = 15f, center = Offset(px, py))
            drawCircle(color = SafetyOrange, radius = 12.5f, center = Offset(px, py))
            drawCircle(color = ChalkWhite, radius = 5f, center = Offset(px, py))
        }
    }
}

@Composable
private fun SummitStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = ChalkWhite)
        Text(label, style = MaterialTheme.typography.labelSmall, color = SandMuted)
    }
}
