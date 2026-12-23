package com.example.ui.menu

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.engine3d.CharacterMeshSet
import com.example.engine3d.ClimbingPostureSolver
import com.example.engine3d.ClimbingShaders
import com.example.engine3d.ElenaCharacterRenderer
import com.example.engine3d.GlMesh
import com.example.engine3d.LowPolyCharacterRenderer
import com.example.engine3d.MeshBuilders
import com.example.engine3d.SolidUniforms
import com.example.engine3d.Vec3
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.GripExcellent
import com.example.ui.theme.SafetyOrange
import com.example.ui.theme.SandMuted
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateDeep
import com.example.ui.theme.SlateSurface
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

// Camera orbit angles assume Elena FACES the rock wall (-Z), so:
// - yaw = 0°   -> directly behind Elena (ponytail, chalkbag & back)
// - yaw = 90°  -> pure side profile (best view of chest facing wall, knees bending toward wall & Overhang/Slab arms!)
// - yaw = 148° -> 3/4 front-side close-up of face, eyes & pulled-back ponytail
private enum class LookDevFocus(
    val labelDe: String,
    val distance: Float,
    val yawDeg: Float,
    val pitchDeg: Float
) {
    FULL("Ganzkörper", 2.95f, 82f, 8f),
    HEAD("Kopf & Zopf", 0.86f, 132f, 5f),
    CLOTH("Outfit & Gurt", 1.50f, 54f, 6f),
    HANDS("Hände & Schuhe", 1.35f, 96f, 6f)
}

/**
 * Interactive 360° Look-Dev Viewer showcasing **Elena (22 J., junge Pro-Kletterin)**:
 * - Rock wall placed STRICTLY IN FRONT of Elena's face, chest, knees & toes (`-Z` side!)
 * - Side/3/4 opening camera immediately confirms chest -> wall, knees -> wall, fixed high ponytail,
 *   sage-green Merino shirt, anthracite Softshell shorts, and Overhang (straight arms) vs Platte (bent arms).
 */
@Composable
fun CharacterLookDevScreen(
    useNextGen: Boolean,
    onToggleNextGen: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var focus by remember { mutableStateOf(LookDevFocus.FULL) }
    var stance by remember { mutableStateOf(ClimbingPostureSolver.StancePreset.OVERHANG) }
    var studioMode by remember { mutableStateOf(true) }
    var sunAngleDeg by remember { mutableFloatStateOf(46f) }

    var yawDeg by remember { mutableFloatStateOf(focus.yawDeg) }
    var pitchDeg by remember { mutableFloatStateOf(focus.pitchDeg) }
    var distance by remember { mutableFloatStateOf(focus.distance) }
    var targetY by remember { mutableFloatStateOf(1.12f) }

    val posture = remember(stance) {
        ClimbingPostureSolver.solve(
            targets = ClimbingPostureSolver.presetTargets(stance, 0.97f),
            heightScale = 0.97f,
            strengthFactor = 0.72f,
            flexibilityFactor = 0.65f,
            energyFactor = 1.0f
        )
    }

    LaunchedEffect(focus, stance) {
        yawDeg = focus.yawDeg
        pitchDeg = focus.pitchDeg
        distance = focus.distance
        targetY = when (focus) {
            LookDevFocus.HEAD -> posture.head.y + 0.01f
            LookDevFocus.HANDS -> (posture.handL.y + posture.handR.y) * 0.5f - 0.08f
            LookDevFocus.CLOTH -> (posture.pelvis.y + posture.chest.y) * 0.5f
            LookDevFocus.FULL -> (posture.footL.y + posture.head.y) * 0.50f
        }
    }

    val glRenderer = remember { LookDevGLRenderer(context) }

    LaunchedEffect(yawDeg, pitchDeg, distance, targetY, stance, sunAngleDeg, studioMode, useNextGen) {
        glRenderer.updateState(
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            distance = distance,
            targetY = targetY,
            stance = stance,
            sunAngleDeg = sunAngleDeg,
            studioBackdrop = studioMode,
            useNextGen = useNextGen
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(SlateDeep)) {
        AndroidView(
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(3)
                    setRenderer(glRenderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        yawDeg = (yawDeg + pan.x * 0.28f) % 360f
                        pitchDeg = (pitchDeg + pan.y * 0.20f).coerceIn(-38f, 48f)
                        distance = (distance / zoom.coerceIn(0.85f, 1.2f)).coerceIn(0.55f, 4.4f)
                    }
                }
        )

        // Top header bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .align(Alignment.TopCenter)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateSurface.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, SlateBorder)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("lookdev_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Zurück",
                            tint = ChalkWhite
                        )
                    }
                    Column {
                        Text(
                            text = if (useNextGen) "Elena · Pro-Alpin (2027)" else "Altes Modell (Vergleich)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = ChalkWhite
                        )
                        val avgArm = ((posture.leftArmAngleDeg + posture.rightArmAngleDeg) * 0.5f).toInt()
                        Text(
                            text = "${stance.labelDe} · Arme $avgArm° · Brust & Knie → Wand",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (useNextGen) GripExcellent else SandMuted
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (useNextGen) SafetyOrange else SlateSurface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, if (useNextGen) SafetyOrange else SlateBorder),
                onClick = { onToggleNextGen(!useNextGen) },
                modifier = Modifier.testTag("lookdev_toggle_nextgen")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                        contentDescription = "Alt oder Neu umschalten",
                        tint = ChalkWhite,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (useNextGen) "NEU" else "ALT",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = ChalkWhite
                    )
                }
            }
        }

        // Bottom inspection control dock
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = SlateSurface.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                // Camera focus presets
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    LookDevFocus.entries.forEach { preset ->
                        FilterChip(
                            selected = focus == preset,
                            onClick = { focus = preset },
                            label = { Text(preset.labelDe, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SafetyOrange.copy(alpha = 0.25f),
                                selectedLabelColor = ChalkWhite,
                                labelColor = SandMuted
                            ),
                            modifier = Modifier.testTag("lookdev_focus_${preset.name.lowercase()}")
                        )
                    }
                }

                // Climbing posture presets (Überhang / Senkrecht / Platte)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ClimbingPostureSolver.StancePreset.entries.forEach { p ->
                        FilterChip(
                            selected = stance == p,
                            onClick = { stance = p },
                            label = { Text(p.labelDe, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GripExcellent.copy(alpha = 0.24f),
                                selectedLabelColor = ChalkWhite,
                                labelColor = SandMuted
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("lookdev_stance_${p.name.lowercase()}")
                        )
                    }
                }

                // Sunlight angle slider + backdrop switch
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Filled.WbSunny,
                        contentDescription = "Sonnenstand",
                        tint = SafetyOrange,
                        modifier = Modifier.size(18.dp)
                    )
                    Slider(
                        value = sunAngleDeg,
                        onValueChange = { sunAngleDeg = it },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = SafetyOrange,
                            activeTrackColor = SafetyOrange
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { studioMode = !studioMode },
                        modifier = Modifier.testTag("lookdev_backdrop_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Landscape,
                            contentDescription = "Hintergrund wechseln",
                            tint = if (studioMode) SandMuted else GripExcellent
                        )
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { glRenderer.release() }
    }
}

private class LookDevGLRenderer(private val context: Context) : GLSurfaceView.Renderer {

    @Volatile private var yawDeg = 82f
    @Volatile private var pitchDeg = 8f
    @Volatile private var distance = 2.95f
    @Volatile private var targetY = 1.12f
    @Volatile private var stance = ClimbingPostureSolver.StancePreset.OVERHANG
    @Volatile private var sunAngleDeg = 46f
    @Volatile private var studioBackdrop = true
    @Volatile private var useNextGen = true

    private val elena = ElenaCharacterRenderer()
    private val legacyMeshes = CharacterMeshSet()
    private var solidProg = 0
    private var solidU: SolidUniforms? = null
    private var unitBox: GlMesh? = null
    private var unitEllipsoid: GlMesh? = null
    private var unitCyl: GlMesh? = null
    private var wallSlabMesh: GlMesh? = null
    private var holdMesh: GlMesh? = null

    private val viewMat = FloatArray(16)
    private val projMat = FloatArray(16)
    private val vpMat = FloatArray(16)
    private val modelMat = FloatArray(16)
    private val mvpMat = FloatArray(16)
    private var startNs = System.nanoTime()

    fun updateState(
        yawDeg: Float, pitchDeg: Float, distance: Float, targetY: Float,
        stance: ClimbingPostureSolver.StancePreset, sunAngleDeg: Float,
        studioBackdrop: Boolean, useNextGen: Boolean
    ) {
        this.yawDeg = yawDeg; this.pitchDeg = pitchDeg; this.distance = distance
        this.targetY = targetY; this.stance = stance; this.sunAngleDeg = sunAngleDeg
        this.studioBackdrop = studioBackdrop; this.useNextGen = useNextGen
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        elena.init(context)
        legacyMeshes.init()
        solidProg = ClimbingShaders.linkProgram(ClimbingShaders.SOLID_VERTEX, ClimbingShaders.SOLID_FRAGMENT)
        solidU = SolidUniforms(solidProg)
        unitBox = GlMesh(MeshBuilders.buildBox())
        unitEllipsoid = GlMesh(MeshBuilders.buildSphere(10, 14))
        unitCyl = GlMesh(MeshBuilders.buildCylinder(12))
        wallSlabMesh = GlMesh(MeshBuilders.buildBox())
        holdMesh = GlMesh(MeshBuilders.buildSphere(8, 12))
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1)
        Matrix.perspectiveM(projMat, 0, 42f, aspect, 0.08f, 40f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val elapsedSec = ((System.nanoTime() - startNs) / 1e9f)
        if (studioBackdrop) {
            GLES30.glClearColor(0.11f, 0.13f, 0.16f, 1f)
        } else {
            GLES30.glClearColor(0.46f, 0.65f, 0.86f, 1f)
        }
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val yr = Math.toRadians(yawDeg.toDouble())
        val pr = Math.toRadians(pitchDeg.toDouble())
        val camX = (distance * cos(pr) * sin(yr)).toFloat()
        val camY = targetY + (distance * sin(pr)).toFloat()
        val camZ = (distance * cos(pr) * cos(yr)).toFloat()
        val camPos = Vec3(camX, camY, camZ)

        Matrix.setLookAtM(viewMat, 0, camX, camY, camZ, 0f, targetY, 0.08f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMat, 0, projMat, 0, viewMat, 0)

        val sunRad = Math.toRadians(sunAngleDeg.toDouble())
        val sunDir = Vec3(sin(sunRad).toFloat(), 0.62f, cos(sunRad).toFloat())
        val sunNorm = sunDir * (1f / sunDir.length())

        val posture = ClimbingPostureSolver.solve(
            targets = ClimbingPostureSolver.presetTargets(stance, 0.97f),
            heightScale = 0.97f,
            strengthFactor = 0.72f,
            flexibilityFactor = 0.65f,
            energyFactor = 1.0f
        )

        val skyCol = if (studioBackdrop) Vec3(0.48f, 0.56f, 0.68f) else Vec3(0.56f, 0.74f, 0.96f)
        val groundCol = if (studioBackdrop) Vec3(0.24f, 0.22f, 0.20f) else Vec3(0.46f, 0.39f, 0.30f)

        // Draw climbing wall guide STRICTLY IN FRONT of Elena's face, chest, knees & toes (-Z side!)
        drawWallAndHolds(posture, camPos, sunNorm)

        if (useNextGen) {
            elena.render(
                vpMatrix = vpMat,
                camPos = camPos,
                sunDir = sunNorm,
                targetPosture = posture,
                faceWallNegativeZ = true,
                heightScale = 0.97f,
                elapsedSec = elapsedSec,
                chalkAmount = 0.44f,
                skyColor = skyCol,
                groundColor = groundCol,
                alpha = 1.0f,
                wearsHarness = true,
                enableSmoothing = false
            )
        } else {
            drawLegacyComparison(posture, camPos, sunNorm, elapsedSec)
        }
    }

    /**
     * Positions the reference limestone wall directly along the vector from feet -> hands,
     * shifted cleanly slightly into `-Z` so Elena's hands/toes rest right on the rock surface
     * and her face, chest & knees face straight toward it!
     */
    private fun drawWallAndHolds(posture: ClimbingPostureSolver.PostureResult, camPos: Vec3, sunDir: Vec3) {
        val su = solidU ?: return
        val wm = wallSlabMesh ?: return
        GLES30.glUseProgram(solidProg)
        GLES30.glUniform3f(su.uCamPos, camPos.x, camPos.y, camPos.z)
        GLES30.glUniform3f(su.uSunDir, sunDir.x, sunDir.y, sunDir.z)
        GLES30.glUniform3f(su.uFogColor, 0.12f, 0.14f, 0.17f)
        GLES30.glUniform1f(su.uUseTex, 0f)
        GLES30.glUniform1f(su.uMaterialMode, 0f)
        GLES30.glUniform1f(su.uAlpha, 1f)

        val avgHand = (posture.handL + posture.handR) * 0.5f
        val avgFoot = (posture.footL + posture.footR) * 0.5f
        val dy = (avgHand.y - avgFoot.y).coerceAtLeast(0.4f)
        val dz = avgHand.z - avgFoot.z
        // Positive tiltDeg leans top of box toward +Z (overhang roof above Elena!)
        val tiltRad = Math.atan2(dz.toDouble(), dy.toDouble())
        val tiltDeg = Math.toDegrees(tiltRad).toFloat()
        val midY = (avgHand.y + avgFoot.y) * 0.5f
        val midZ = (avgHand.z + avgFoot.z) * 0.5f - 0.11f

        Matrix.setIdentityM(modelMat, 0)
        Matrix.translateM(modelMat, 0, 0f, midY, midZ)
        Matrix.rotateM(modelMat, 0, tiltDeg, 1f, 0f, 0f)
        Matrix.scaleM(modelMat, 0, 1.55f, 2.55f, 0.06f)
        Matrix.multiplyMM(mvpMat, 0, vpMat, 0, modelMat, 0)
        GLES30.glUniformMatrix4fv(su.uMVP, 1, false, mvpMat, 0)
        GLES30.glUniformMatrix4fv(su.uModel, 1, false, modelMat, 0)
        GLES30.glUniform3f(su.uColor, 0.44f, 0.41f, 0.37f)
        GLES30.glUniform1f(su.uRoughness, 0.94f)
        wm.draw()

        // Color-coded marker holds right beneath hands (amber) & feet (ice-blue)
        holdMesh?.let { hm ->
            for (h in listOf(posture.handL, posture.handR)) {
                Matrix.setIdentityM(modelMat, 0)
                Matrix.translateM(modelMat, 0, h.x, h.y, h.z - 0.045f)
                Matrix.scaleM(modelMat, 0, 0.062f, 0.045f, 0.048f)
                Matrix.multiplyMM(mvpMat, 0, vpMat, 0, modelMat, 0)
                GLES30.glUniformMatrix4fv(su.uMVP, 1, false, mvpMat, 0)
                GLES30.glUniformMatrix4fv(su.uModel, 1, false, modelMat, 0)
                GLES30.glUniform3f(su.uColor, 0.92f, 0.52f, 0.22f)
                GLES30.glUniform1f(su.uRoughness, 0.78f)
                hm.draw()
            }
            for (f in listOf(posture.footL, posture.footR)) {
                Matrix.setIdentityM(modelMat, 0)
                Matrix.translateM(modelMat, 0, f.x, f.y - 0.02f, f.z - 0.055f)
                Matrix.scaleM(modelMat, 0, 0.068f, 0.036f, 0.052f)
                Matrix.multiplyMM(mvpMat, 0, vpMat, 0, modelMat, 0)
                GLES30.glUniformMatrix4fv(su.uMVP, 1, false, mvpMat, 0)
                GLES30.glUniformMatrix4fv(su.uModel, 1, false, modelMat, 0)
                GLES30.glUniform3f(su.uColor, 0.36f, 0.68f, 0.80f)
                GLES30.glUniform1f(su.uRoughness, 0.80f)
                hm.draw()
            }
        }
    }

    private fun drawLegacyComparison(
        posture: ClimbingPostureSolver.PostureResult,
        camPos: Vec3, sunDir: Vec3, elapsedSec: Float
    ) {
        val su = solidU ?: return
        GLES30.glUseProgram(solidProg)
        GLES30.glUniform3f(su.uCamPos, camPos.x, camPos.y, camPos.z)
        GLES30.glUniform3f(su.uSunDir, sunDir.x, sunDir.y, sunDir.z)
        GLES30.glUniform3f(su.uFogColor, 0.12f, 0.14f, 0.17f)
        GLES30.glUniform1f(su.uUseTex, 0f)
        GLES30.glUniform1f(su.uAlpha, 1f)

        val pal = LowPolyCharacterRenderer.resolvePalette("julia", null, null, true)
        val drawMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit = { mesh, p, sx, sy, sz, rotY, r, g, b, ro ->
            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, p.x, p.y, p.z)
            if (rotY != 0f) Matrix.rotateM(modelMat, 0, rotY, 0f, 1f, 0f)
            Matrix.scaleM(modelMat, 0, sx, sy, sz)
            Matrix.multiplyMM(mvpMat, 0, vpMat, 0, modelMat, 0)
            GLES30.glUniformMatrix4fv(su.uMVP, 1, false, mvpMat, 0)
            GLES30.glUniformMatrix4fv(su.uModel, 1, false, modelMat, 0)
            GLES30.glUniform3f(su.uColor, r, g, b)
            GLES30.glUniform1f(su.uRoughness, ro)
            mesh.draw()
        }
        val drawEll: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit = { p, sx, sy, sz, r, g, b, ro ->
            unitEllipsoid?.let { drawMesh(it, p, sx, sy, sz, 0f, r, g, b, ro) }
        }
        val drawBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit = { p, sx, sy, sz, r, g, b, ro ->
            unitBox?.let { drawMesh(it, p, sx, sy, sz, 0f, r, g, b, ro) }
        }
        val drawCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit = { a, b, rad, r, g, bl, ro ->
            val d = b - a; val len = d.length().coerceAtLeast(1e-4f)
            unitCyl?.let { drawMesh(it, (a + b) * 0.5f, rad, len, rad, 0f, r, g, bl, ro) }
        }

        GLES30.glUniform1f(su.uMaterialMode, 2f)
        legacyMeshes.torso?.let { drawMesh(it, (posture.pelvis + posture.chest) * 0.5f, 1f, 1f, 1f, 180f, pal.shirtR, pal.shirtG, pal.shirtB, 0.85f) }
        legacyMeshes.pelvisGlutes?.let { drawMesh(it, posture.pelvis, 1f, 1f, 1f, 180f, pal.pantR, pal.pantG, pal.pantB, 0.82f) }
        LowPolyCharacterRenderer.drawDetailedHead(
            meshes = legacyMeshes, headPos = posture.head, headMult = 1f, faceSignZ = -1f,
            palette = pal, drawMesh = drawMesh, drawBox = drawBox, drawCyl = drawCyl,
            drawEllipsoid = drawEll, hairSwayX = 0f, hairSwayY = 0f, hairBounce = 0f, elapsedSec = elapsedSec,
            onBindHair = { GLES30.glUniform1f(su.uMaterialMode, 3f) },
            onBindSkin = { GLES30.glUniform1f(su.uMaterialMode, 1f) }
        )
    }

    fun release() {
        elena.release()
        legacyMeshes.release()
        unitBox?.release(); unitEllipsoid?.release(); unitCyl?.release(); wallSlabMesh?.release(); holdMesh?.release()
        if (solidProg != 0) { GLES30.glDeleteProgram(solidProg); solidProg = 0 }
    }
}
