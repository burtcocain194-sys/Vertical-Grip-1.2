package com.example.engine3d

import android.content.Context
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.R
import com.example.model.CharacterVisualProfile
import com.example.model.ClimbPhase
import com.example.model.ClimbingRoute
import com.example.model.EnvironmentTheme
import com.example.model.LimbType
import com.example.model.LoweringMood
import com.example.model.PantsStyle
import com.example.model.ParticleKind
import com.example.model.PhysicsSnapshot
import com.example.model.QuickdrawBolt
import com.example.model.TopStyle
import com.example.model.Vec2
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

enum class CameraViewMode(val label: String) {
    FRONT("Frontal"),
    PROFILE("Profil 3D"),
    LOW_ANGLE("Blick hoch")
}

data class CragRouteMarkerPos(
    val routeId: String,
    val screenX: Float,
    val screenY: Float,
    val visible: Boolean
)

data class RenderOverlayState(
    val snapshot: PhysicsSnapshot,
    val showHeatmap: Boolean = false,
    val brushActive: Boolean = false,
    val brushWorldPos: Vec3? = null,
    val brushRadius: Float = 0.55f,
    val brushMode: BrushMode = BrushMode.GRIP_PLUS,
    val cameraMode: CameraViewMode = CameraViewMode.FRONT,
    val pitchStop: CameraPitchStop = CameraPitchStop.FRONT,
    val yawStop: CameraYawStop = CameraYawStop.CENTER,
    val orbitYawDeg: Float = 0f,
    val orbitPitchDeg: Float = 0f,
    val cameraHeightOffset: Float = 0f,
    val characterVisual: CharacterVisualProfile? = null,
    val cragBrowseMode: Boolean = false,
    val cragPanX: Float = 14.5f,
    val cragZoom: Float = 1.0f,
    val cragSelectedRouteId: String? = null,
    val cragRoutes: List<ClimbingRoute> = emptyList(),
    val useNextGenCharacter: Boolean = true
)

internal class GlMesh(data: MeshData) {
    val vao: Int
    val vbo: Int
    val ibo: Int
    val indexCount: Int = data.indexCount

    init {
        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        vao = vaos[0]; vbo = bufs[0]; ibo = bufs[1]

        val vb: FloatBuffer = ByteBuffer.allocateDirect(data.vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(data.vertices); position(0)
            }
        val ib: ShortBuffer = ByteBuffer.allocateDirect(data.indices.size * 2)
            .order(ByteOrder.nativeOrder()).asShortBuffer().apply {
                put(data.indices); position(0)
            }

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.vertices.size * 4, vb, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, data.indices.size * 2, ib, GLES30.GL_STATIC_DRAW)

        val stride = MeshBuilders.STRIDE_BYTES
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 24)
        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        GLES30.glDeleteBuffers(2, intArrayOf(vbo, ibo), 0)
        GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
    }
}

internal class DynamicGlMesh {
    private var vao = 0
    private var vbo = 0
    private var ibo = 0
    private var vb: FloatBuffer? = null
    private var ib: ShortBuffer? = null
    private var indexCount = 0
    private var vboCapacityBytes = 0
    private var iboCapacityBytes = 0

    fun init() {
        if (vao != 0) return
        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        vao = vaos[0]; vbo = bufs[0]; ibo = bufs[1]

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        val stride = MeshBuilders.STRIDE_BYTES
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 24)
        GLES30.glBindVertexArray(0)
    }

    fun uploadAndDraw(data: MeshData) {
        if (vao == 0 || data.indexCount <= 0) return
        indexCount = data.indexCount
        val vBytes = data.vertices.size * 4
        val iBytes = data.indices.size * 2

        var curVb = vb
        if (curVb == null || curVb.capacity() < data.vertices.size) {
            curVb = ByteBuffer.allocateDirect((vBytes * 3) / 2)
                .order(ByteOrder.nativeOrder()).asFloatBuffer()
            vb = curVb
        }
        curVb.clear()
        curVb.put(data.vertices)
        curVb.position(0)

        var curIb = ib
        if (curIb == null || curIb.capacity() < data.indices.size) {
            curIb = ByteBuffer.allocateDirect((iBytes * 3) / 2)
                .order(ByteOrder.nativeOrder()).asShortBuffer()
            ib = curIb
        }
        curIb.clear()
        curIb.put(data.indices)
        curIb.position(0)

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        if (vBytes <= vboCapacityBytes) {
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, vBytes, curVb)
        } else {
            val alloc = (vBytes * 3) / 2
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, alloc, null, GLES30.GL_DYNAMIC_DRAW)
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, vBytes, curVb)
            vboCapacityBytes = alloc
        }
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        if (iBytes <= iboCapacityBytes) {
            GLES30.glBufferSubData(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0, iBytes, curIb)
        } else {
            val alloc = (iBytes * 3) / 2
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, alloc, null, GLES30.GL_DYNAMIC_DRAW)
            GLES30.glBufferSubData(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0, iBytes, curIb)
            iboCapacityBytes = alloc
        }
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
        GLES30.glBindVertexArray(0)
    }
}

private class RockUniforms(prog: Int) {
    val uMVP = GLES30.glGetUniformLocation(prog, "uMVP")
    val uModel = GLES30.glGetUniformLocation(prog, "uModel")
    val uCamPos = GLES30.glGetUniformLocation(prog, "uCamPos")
    val uSunDir = GLES30.glGetUniformLocation(prog, "uSunDir")
    val uClimberTorso = GLES30.glGetUniformLocation(prog, "uClimberTorso")
    val uClimberLH = GLES30.glGetUniformLocation(prog, "uClimberLH")
    val uClimberRH = GLES30.glGetUniformLocation(prog, "uClimberRH")
    val uHeatmapAlpha = GLES30.glGetUniformLocation(prog, "uHeatmapAlpha")
    val uBrushActive = GLES30.glGetUniformLocation(prog, "uBrushActive")
    val uBrushPos = GLES30.glGetUniformLocation(prog, "uBrushPos")
    val uBrushRadius = GLES30.glGetUniformLocation(prog, "uBrushRadius")
    val uBrushColor = GLES30.glGetUniformLocation(prog, "uBrushColor")
    val uAimActive = GLES30.glGetUniformLocation(prog, "uAimActive")
    val uAimPos = GLES30.glGetUniformLocation(prog, "uAimPos")
    val uAimGrip = GLES30.glGetUniformLocation(prog, "uAimGrip")
    val uRockTex = GLES30.glGetUniformLocation(prog, "uRockTex")
    val uRockMixTex = GLES30.glGetUniformLocation(prog, "uRockMixTex")
    val uGripTex = GLES30.glGetUniformLocation(prog, "uGripTex")
    val uTexTileScale = GLES30.glGetUniformLocation(prog, "uTexTileScale")
    val uWetBaseHeight = GLES30.glGetUniformLocation(prog, "uWetBaseHeight")
    val uWetness = GLES30.glGetUniformLocation(prog, "uWetness")
    val uBumpStrength = GLES30.glGetUniformLocation(prog, "uBumpStrength")
    val uRockTint = GLES30.glGetUniformLocation(prog, "uRockTint")
    val uFogColor = GLES30.glGetUniformLocation(prog, "uFogColor")
}

private class SkyUniforms(prog: Int) {
    val uSkyZenith = GLES30.glGetUniformLocation(prog, "uSkyZenith")
    val uSkyHorizon = GLES30.glGetUniformLocation(prog, "uSkyHorizon")
    val uSunScreenPos = GLES30.glGetUniformLocation(prog, "uSunScreenPos")
}

internal class SolidUniforms(prog: Int) {
    val uMVP = GLES30.glGetUniformLocation(prog, "uMVP")
    val uModel = GLES30.glGetUniformLocation(prog, "uModel")
    val uVP = GLES30.glGetUniformLocation(prog, "uVP")
    val uColor = GLES30.glGetUniformLocation(prog, "uColor")
    val uCamPos = GLES30.glGetUniformLocation(prog, "uCamPos")
    val uSunDir = GLES30.glGetUniformLocation(prog, "uSunDir")
    val uRoughness = GLES30.glGetUniformLocation(prog, "uRoughness")
    val uAlpha = GLES30.glGetUniformLocation(prog, "uAlpha")
    val uTex = GLES30.glGetUniformLocation(prog, "uTex")
    val uUseTex = GLES30.glGetUniformLocation(prog, "uUseTex")
    val uTexScale = GLES30.glGetUniformLocation(prog, "uTexScale")
    val uTexStrength = GLES30.glGetUniformLocation(prog, "uTexStrength")
    val uMaterialMode = GLES30.glGetUniformLocation(prog, "uMaterialMode")
    val uFoldAmount = GLES30.glGetUniformLocation(prog, "uFoldAmount")
    val uFogColor = GLES30.glGetUniformLocation(prog, "uFogColor")
    val uTime = GLES30.glGetUniformLocation(prog, "uTime")

    private var lastUseTex = -1f
    private var lastTexId = -1
    private var lastScale = -1f
    private var lastStrength = -1f
    private var lastMaterialMode = -1f
    private var lastFoldAmount = -1f

    fun invalidateCache() {
        lastUseTex = -1f
        lastTexId = -1
        lastScale = -1f
        lastStrength = -1f
        lastMaterialMode = -1f
        lastFoldAmount = -1f
    }

    fun setMaterialMode(mode: Float, foldAmount: Float = 0f) {
        if (lastMaterialMode != mode) {
            GLES30.glUniform1f(uMaterialMode, mode)
            lastMaterialMode = mode
        }
        val clampedFold = foldAmount.coerceIn(0f, 1f)
        if (kotlin.math.abs(lastFoldAmount - clampedFold) > 0.02f) {
            GLES30.glUniform1f(uFoldAmount, clampedFold)
            lastFoldAmount = clampedFold
        }
    }

    fun bindNoTex() {
        if (lastUseTex == 0f) return
        GLES30.glUniform1f(uUseTex, 0f)
        lastUseTex = 0f
    }

    fun bindWorldTex(texId: Int, scale: Float, strength: Float) {
        if (texId == 0) { bindNoTex(); return }
        if (lastUseTex == 1f && lastTexId == texId && lastScale == scale && lastStrength == strength) return
        if (lastTexId != texId) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
            GLES30.glUniform1i(uTex, 0)
            lastTexId = texId
        }
        if (lastUseTex != 1f) { GLES30.glUniform1f(uUseTex, 1f); lastUseTex = 1f }
        if (lastScale != scale) { GLES30.glUniform1f(uTexScale, scale); lastScale = scale }
        if (lastStrength != strength) { GLES30.glUniform1f(uTexStrength, strength); lastStrength = strength }
    }

    fun bindUvTex(texId: Int, scale: Float, strength: Float) {
        if (texId == 0) { bindNoTex(); return }
        if (lastUseTex == 2f && lastTexId == texId && lastScale == scale && lastStrength == strength) return
        if (lastTexId != texId) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
            GLES30.glUniform1i(uTex, 0)
            lastTexId = texId
        }
        if (lastUseTex != 2f) { GLES30.glUniform1f(uUseTex, 2f); lastUseTex = 2f }
        if (lastScale != scale) { GLES30.glUniform1f(uTexScale, scale); lastScale = scale }
        if (lastStrength != strength) { GLES30.glUniform1f(uTexStrength, strength); lastStrength = strength }
    }
}

class ClimbingGLRenderer(
    private val context: Context,
    initialField: RockSurfaceField
) : GLSurfaceView.Renderer {

    @Volatile
    private var surfaceField: RockSurfaceField = initialField
    private val pendingField = AtomicReference<RockSurfaceField?>(null)
    private val overlayRef = AtomicReference<RenderOverlayState?>(null)

    private var physicsCallback: ((Float) -> PhysicsSnapshot)? = null
    private var lastFrameNanos = 0L

    private var rockProgram = 0
    private var solidProgram = 0
    private var skyProgram = 0
    private var skyVao = 0

    private var rockU: RockUniforms? = null
    private var solidU: SolidUniforms? = null
    private var skyU: SkyUniforms? = null
    private var onCragMarkersProjected: ((List<CragRouteMarkerPos>) -> Unit)? = null
    private var lastMarkerEmitNanos = 0L

    private val rockPhotoTexIds = mutableMapOf<Int, Int>()
    private var texClothingId = 0
    private var texRibbedFabricId = 0
    private var texSkinId = 0
    private var texGroundId = 0
    private var texPlantsId = 0
    private var texLimestoneId = 0
    private var texSoffitId = 0
    private var maxAnisotropy = 0f
    private var anisoChecked = false
    private var cachedClippedRouteId: String = ""
    private var cachedClippedIds: Set<String> = emptySet()
    private var cachedClippedBolts: List<QuickdrawBolt> = emptyList()
    private var gripTexId = 0
    private var gripBuffer: ByteBuffer? = null
    private val textures = ProceduralTextureSet()
    private val sceneryTex = SceneryTextureSet()
    private val charMeshes = CharacterMeshSet()
    private val nextGenJulia = NextGenCharacterRenderer()
    private val elenaRenderer = ElenaCharacterRenderer()

    // Scene meshes (refined high-resolution UV-mapped outdoor scenery!)
    private var cliffMesh: GlMesh? = null
    private var soffitMesh: GlMesh? = null
    private var sphereMesh: GlMesh? = null
    private var puffMesh: GlMesh? = null
    private var cylinderMesh: GlMesh? = null
    private var boxMesh: GlMesh? = null
    private var coneMesh: GlMesh? = null
    private var mountainMesh: GlMesh? = null
    private var waterMesh: GlMesh? = null
    private val foliageCrowns = arrayOfNulls<GlMesh>(3)
    private var trunkMesh: GlMesh? = null
    private var reedClumpMesh: GlMesh? = null
    private val boulderMeshes = arrayOfNulls<GlMesh>(2)
    private val terrainMounds = arrayOfNulls<GlMesh>(2)
    private var kayakMesh: GlMesh? = null
    private var gableRoofMesh: GlMesh? = null
    private var bridgeArchBayMesh: GlMesh? = null
    private var balazucSlopeMesh: GlMesh? = null
    private var balazucTrailMesh: GlMesh? = null
    private var upperBinerFrameMesh: GlMesh? = null
    private var upperBinerGateMesh: GlMesh? = null
    private var lowerBinerFrameMesh: GlMesh? = null
    private var lowerBinerGateMesh: GlMesh? = null
    private var boltHangerEyeMesh: GlMesh? = null
    private var dogboneSlingMesh: GlMesh? = null
    private var hexNutMesh: GlMesh? = null
    private var chainLinkMesh: GlMesh? = null
    private var masterRingMesh: GlMesh? = null
    private var glueInEyeBoltMesh: GlMesh? = null
    private var sauschwanzMesh: GlMesh? = null
    private val quickdrawEnvCache = HashMap<Long, Triple<Float, Float, Float>>()
    private val anchorEnvCache = HashMap<Long, Float>()
    private val quickdrawPoses = HashMap<String, QuickdrawChainPose>()
    private data class QuickdrawChainPose(
        val hangerEye: Vec3,
        val joint1: Vec3,
        val joint2: Vec3,
        val lowerCenter: Vec3,
        val ropeSeat: Vec3,
        val dir1: Vec3,
        val dir2: Vec3,
        val dir3: Vec3,
        val qScale: Float
    )
    private val mainRopeMesh = DynamicGlMesh()
    private val clipRopeMesh = DynamicGlMesh()
    private val topRopeMesh = DynamicGlMesh()

    private var viewportW = 1
    private var viewportH = 1

    // Pre-allocated matrices & scratch arrays (zero GC pressure inside onDrawFrame!)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val invVpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val tmpNearIn = FloatArray(4)
    private val tmpFarIn = FloatArray(4)
    private val tmpNearOut = FloatArray(4)
    private val tmpFarOut = FloatArray(4)

    private var lastCamPos = Vec3(3.5f, 3f, 8f)
    private var heatmapBlend = 0f

    private val sunDir = Vec3(0.58f, 0.80f, 0.42f).normalized()
    private val matrixLock = Any()

    private var curCamPos = Vec3(3.5f, 2.5f, 7.6f)
    private var curTarget = Vec3(3.5f, 2.5f, 0.0f)
    private var lastFrameDt = 0.016f
    private val smoothLimbRelJoint = mutableMapOf<LimbType, Vec3>()
    private val smoothLimbRelTip = mutableMapOf<LimbType, Vec3>()
    private val smoothLimbTip = mutableMapOf<LimbType, Vec3>()
    private var smoothPelvisZ: Float? = null
    private var smoothChestZ: Float? = null
    private var lastSmoothRouteId: String? = null

    fun setPhysicsStepper(stepper: (Float) -> PhysicsSnapshot) {
        physicsCallback = stepper
    }

    fun setMarkerProjectionCallback(cb: ((List<CragRouteMarkerPos>) -> Unit)?) {
        onCragMarkersProjected = cb
    }

    fun setSurfaceField(field: RockSurfaceField) {
        pendingField.set(field)
    }

    fun updateState(state: RenderOverlayState) {
        overlayRef.set(state)
    }

    fun raycastRock(viewX: Float, viewY: Float): Vec3? {
        val w = viewportW.toFloat().coerceAtLeast(1f)
        val h = viewportH.toFloat().coerceAtLeast(1f)
        val ndcX = (2f * viewX) / w - 1f
        val ndcY = 1f - (2f * viewY) / h

        tmpNearIn[0] = ndcX; tmpNearIn[1] = ndcY; tmpNearIn[2] = -1f; tmpNearIn[3] = 1f
        tmpFarIn[0] = ndcX; tmpFarIn[1] = ndcY; tmpFarIn[2] = 1f; tmpFarIn[3] = 1f
        synchronized(matrixLock) {
            Matrix.multiplyMV(tmpNearOut, 0, invVpMatrix, 0, tmpNearIn, 0)
            Matrix.multiplyMV(tmpFarOut, 0, invVpMatrix, 0, tmpFarIn, 0)
        }
        if (kotlin.math.abs(tmpNearOut[3]) < 1e-6f || kotlin.math.abs(tmpFarOut[3]) < 1e-6f) return null
        val origin = Vec3(tmpNearOut[0] / tmpNearOut[3], tmpNearOut[1] / tmpNearOut[3], tmpNearOut[2] / tmpNearOut[3])
        val far = Vec3(tmpFarOut[0] / tmpFarOut[3], tmpFarOut[1] / tmpFarOut[3], tmpFarOut[2] / tmpFarOut[3])
        return surfaceField.raycast(origin, (far - origin).normalized())
    }

    /** Intersects a screen tap ray with the flat indoor climbing wall plane z = 0.04f. */
    fun raycastWallPlane(viewX: Float, viewY: Float, planeZ: Float = 0.04f): Vec3? {
        val w = viewportW.toFloat().coerceAtLeast(1f)
        val h = viewportH.toFloat().coerceAtLeast(1f)
        val ndcX = (2f * viewX) / w - 1f
        val ndcY = 1f - (2f * viewY) / h

        tmpNearIn[0] = ndcX; tmpNearIn[1] = ndcY; tmpNearIn[2] = -1f; tmpNearIn[3] = 1f
        tmpFarIn[0] = ndcX; tmpFarIn[1] = ndcY; tmpFarIn[2] = 1f; tmpFarIn[3] = 1f
        synchronized(matrixLock) {
            Matrix.multiplyMV(tmpNearOut, 0, invVpMatrix, 0, tmpNearIn, 0)
            Matrix.multiplyMV(tmpFarOut, 0, invVpMatrix, 0, tmpFarIn, 0)
        }
        if (kotlin.math.abs(tmpNearOut[3]) < 1e-6f || kotlin.math.abs(tmpFarOut[3]) < 1e-6f) return null
        val origin = Vec3(tmpNearOut[0] / tmpNearOut[3], tmpNearOut[1] / tmpNearOut[3], tmpNearOut[2] / tmpNearOut[3])
        val far = Vec3(tmpFarOut[0] / tmpFarOut[3], tmpFarOut[1] / tmpFarOut[3], tmpFarOut[2] / tmpFarOut[3])
        val dir = (far - origin).normalized()
        if (kotlin.math.abs(dir.z) < 1e-4f) return null
        val t = (planeZ - origin.z) / dir.z
        if (t <= 0f) return null
        return origin + dir * t
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glClearColor(0.18f, 0.25f, 0.32f, 1f)

        rockProgram = ClimbingShaders.linkProgram(ClimbingShaders.ROCK_VERTEX, ClimbingShaders.ROCK_FRAGMENT)
        solidProgram = ClimbingShaders.linkProgram(ClimbingShaders.SOLID_VERTEX, ClimbingShaders.SOLID_FRAGMENT)
        skyProgram = ClimbingShaders.linkProgram(ClimbingShaders.SKY_VERTEX, ClimbingShaders.SKY_FRAGMENT)

        rockU = RockUniforms(rockProgram)
        solidU = SolidUniforms(solidProgram)
        skyU = SkyUniforms(skyProgram)

        val skyVaos = IntArray(1)
        GLES30.glGenVertexArrays(1, skyVaos, 0)
        skyVao = skyVaos[0]

        // Lean scenery meshes + cohesive sculpted character mesh bundle
        sphereMesh = GlMesh(MeshBuilders.buildSphere(8, 10))
        puffMesh = GlMesh(MeshBuilders.buildSphere(5, 6))
        cylinderMesh = GlMesh(MeshBuilders.buildCylinder(10))
        boxMesh = GlMesh(MeshBuilders.buildBox())
        coneMesh = GlMesh(MeshBuilders.buildCone(12))
        mountainMesh = GlMesh(SceneryMeshBuilders.buildGorgeMountainMesh())
        waterMesh = GlMesh(SceneryMeshBuilders.buildRiverWaterMesh())
        foliageCrowns[0] = GlMesh(SceneryMeshBuilders.buildFoliageCrownMesh(variant = 0))
        foliageCrowns[1] = GlMesh(SceneryMeshBuilders.buildFoliageCrownMesh(variant = 1))
        foliageCrowns[2] = GlMesh(SceneryMeshBuilders.buildFoliageCrownMesh(variant = 2))
        trunkMesh = GlMesh(SceneryMeshBuilders.buildGnarledTrunkMesh())
        reedClumpMesh = GlMesh(SceneryMeshBuilders.buildReedClumpMesh())
        boulderMeshes[0] = GlMesh(SceneryMeshBuilders.buildBoulderMesh(variant = 0))
        boulderMeshes[1] = GlMesh(SceneryMeshBuilders.buildBoulderMesh(variant = 1))
        terrainMounds[0] = GlMesh(SceneryMeshBuilders.buildTerrainMoundMesh(variant = 0))
        terrainMounds[1] = GlMesh(SceneryMeshBuilders.buildTerrainMoundMesh(variant = 1))
        kayakMesh = GlMesh(SceneryMeshBuilders.buildKayakHullMesh())
        gableRoofMesh = GlMesh(SceneryMeshBuilders.buildGableRoofMesh())
        bridgeArchBayMesh = GlMesh(SceneryMeshBuilders.buildBridgeArchBayMesh())
        balazucSlopeMesh = GlMesh(BalazucSceneryHelper.buildSteepSlopeMesh())
        balazucTrailMesh = GlMesh(BalazucSceneryHelper.buildSwitchbackTrailMesh())
        charMeshes.init()
        nextGenJulia.init(context)
        elenaRenderer.init(context)
        upperBinerFrameMesh = GlMesh(QuickdrawMeshBuilders.buildCarabinerFrame(isLowerRopeBiner = false))
        upperBinerGateMesh = GlMesh(QuickdrawMeshBuilders.buildCarabinerGate(isBent = false))
        lowerBinerFrameMesh = GlMesh(QuickdrawMeshBuilders.buildCarabinerFrame(isLowerRopeBiner = true))
        lowerBinerGateMesh = GlMesh(QuickdrawMeshBuilders.buildCarabinerGate(isBent = true))
        boltHangerEyeMesh = GlMesh(QuickdrawMeshBuilders.buildBoltHangerEye())
        dogboneSlingMesh = GlMesh(QuickdrawMeshBuilders.buildDogboneSling())
        hexNutMesh = GlMesh(QuickdrawMeshBuilders.buildHexNut())
        chainLinkMesh = GlMesh(QuickdrawMeshBuilders.buildChainLink())
        masterRingMesh = GlMesh(QuickdrawMeshBuilders.buildMasterRing())
        glueInEyeBoltMesh = GlMesh(QuickdrawMeshBuilders.buildGlueInEyeBolt())
        sauschwanzMesh = GlMesh(QuickdrawMeshBuilders.buildSauschwanzHook())

        rockPhotoTexIds.clear()
        texClothingId = 0
        texRibbedFabricId = 0
        texSkinId = 0
        anisoChecked = false
        texLimestoneId = getOrLoadRockPhotoTexture(RockPhotoStyles.LIMESTONE_TEX_RES)
        texSoffitId = getOrLoadRockPhotoTexture(RockPhotoStyles.SOFFIT_TEX_RES)
        texGroundId = getOrLoadRockPhotoTexture(RockPhotoStyles.PEBBLES_TEX_RES)
        texPlantsId = getOrLoadRockPhotoTexture(RockPhotoStyles.FOLIAGE_TEX_RES)
        textures.init()
        sceneryTex.release()
        sceneryTex.init(maxAnisotropy)
        mainRopeMesh.init()
        clipRopeMesh.init()
        topRopeMesh.init()
        initGripTexture(surfaceField)
        val archBundle = if (surfaceField.route.cragId == BalazucGeometry.CRAG_ID) {
            BalazucGeometry.buildCliffMeshes(surfaceField)
        } else {
            PontDarcGeometry.buildArchMeshes(surfaceField, surfaceField.route.archSide)
        }
        cliffMesh = GlMesh(archBundle.faceMesh)
        soffitMesh = GlMesh(archBundle.soffitMesh)
        lastFrameNanos = 0L
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportW, viewportH)
        val aspect = viewportW.toFloat() / viewportH.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 50f, aspect, 0.25f, 125f)
    }

    override fun onDrawFrame(gl: GL10?) {
        // Step physics directly inside GL thread vsync for silky zero-jitter 60 FPS motion!
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 0.016f else ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.120f)
        lastFrameNanos = now
        lastFrameDt = dt

        pendingField.getAndSet(null)?.let { newField ->
            surfaceField = newField
            cliffMesh?.release()
            soffitMesh?.release()
            val archBundle = if (newField.route.cragId == BalazucGeometry.CRAG_ID) {
                BalazucGeometry.buildCliffMeshes(newField)
            } else {
                PontDarcGeometry.buildArchMeshes(newField, newField.route.archSide)
            }
            cliffMesh = GlMesh(archBundle.faceMesh)
            soffitMesh = GlMesh(archBundle.soffitMesh)
            initGripTexture(newField)
            smoothLimbRelJoint.clear()
            smoothLimbRelTip.clear()
            smoothLimbTip.clear()
            smoothPelvisZ = null
            smoothChestZ = null
            quickdrawEnvCache.clear()
            anchorEnvCache.clear()
        }

        val field = surfaceField
        if (field.textureDirty) {
            uploadGripTexture(field)
            field.markTextureUploaded()
        }

        val state = overlayRef.get()
        if (state == null) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            return
        }
        if (!state.cragBrowseMode && texClothingId == 0) {
            texClothingId = getOrLoadRockPhotoTexture(R.drawable.tex_clothing_photo)
            texRibbedFabricId = getOrLoadRockPhotoTexture(R.drawable.tex_ribbed_fabric)
            texSkinId = getOrLoadRockPhotoTexture(R.drawable.tex_skin_photo)
        }
        val snap = if (state.cragBrowseMode) state.snapshot else (physicsCallback?.invoke(dt) ?: state.snapshot)
        val activeCragId = snap.route.cragId
        val nature = RockPhotoStyles.natureForCragId(activeCragId)

        val targetHeat = if (!state.cragBrowseMode && (state.showHeatmap || state.brushActive)) 1f else 0f
        heatmapBlend += (targetHeat - heatmapBlend) * 0.14f

        val focusX = if (state.cragBrowseMode) {
            state.cragPanX.coerceIn(2.0f, (field.worldWidth - 2.0f).coerceAtLeast(2.0f))
        } else {
            snap.pelvis.x.coerceIn(1.2f, field.worldWidth - 1.2f)
        }
        val focusY = if (state.cragBrowseMode) {
            (6.4f + state.cameraHeightOffset).coerceIn(3.0f, field.worldHeight - 2.5f)
        } else if (snap.isStandingOnGround) {
            (snap.pelvis.y + 0.56f + state.cameraHeightOffset).coerceIn(1.32f, field.worldHeight - 1.0f)
        } else {
            (snap.chest.y + 0.16f + state.cameraHeightOffset).coerceIn(1.55f, (field.worldHeight - 0.5f).coerceAtLeast(1.8f))
        }
        val focusZ = if (state.cragBrowseMode) -2.2f else wallSurfaceZ(field, snap.environmentTheme, focusX, focusY)

        // Smooth continuous orbital angles controlled by touch-dragging
        val baseYawRad = Math.toRadians(state.orbitYawDeg.toDouble()).toFloat()
        val basePitchRad = Math.toRadians(state.orbitPitchDeg.toDouble()).toFloat()

        val aspect = viewportW.toFloat() / viewportH.toFloat()
        val camDist = when {
            state.cragBrowseMode -> (if (aspect < 0.7f) 28.5f else 22.0f) / state.cragZoom.coerceIn(0.6f, 2.2f)
            snap.phase == ClimbPhase.LOWERING -> if (aspect < 0.7f) 7.4f else 6.1f
            snap.isStandingOnGround -> if (aspect < 0.7f) 6.8f else 5.6f
            else -> if (aspect < 0.7f) 6.3f else 5.2f
        }

        val isFpvClip = snap.ropeClip.isHoldingRope &&
            (snap.ropeClip.nearbyBoltPos ?: snap.ropeClip.clippedSnapBoltPos) != null &&
            !state.cragBrowseMode &&
            snap.phase != ClimbPhase.LOWERING
        val shakeX = if (snap.screenShake > 0f && !state.cragBrowseMode) sin(snap.elapsedMs * 0.08f) * snap.screenShake * 0.12f else 0f
        val shakeY = if (snap.screenShake > 0f && !state.cragBrowseMode) cos(snap.elapsedMs * 0.11f) * snap.screenShake * 0.09f else 0f

        val targetPos: Vec3
        val desiredCam: Vec3
        val camLerp: Float
        if (isFpvClip) {
            val bp = snap.ropeClip.nearbyBoltPos ?: snap.ropeClip.clippedSnapBoltPos!!
            val (_, _, binerZ) = quickdrawWallEnvelope(field, snap.environmentTheme, bp.x, bp.y)
            val clipHand = snap.ropeClip.holdingRopeLimb?.let { snap.limbs[it]?.position }
                ?: Vec2(bp.x, bp.y - 0.245f - 0.24f)
            val clipTip = snap.ropeClip.clipRopeTip ?: (clipHand + Vec2(0f, 0.145f))
            val tremor = snap.ropeClip.clipTremorFactor
            val tSec = snap.elapsedMs * 0.001f
            val fpvShakeX = sin(tSec * 22f) * tremor * 0.008f + shakeX * 0.2f
            val fpvShakeY = cos(tSec * 26f) * tremor * 0.007f + shakeY * 0.2f
            val sideSign = if (snap.ropeClip.quickdrawGateOnRight) 1f else -1f
            val binerY = bp.y - 0.245f
            val midX = bp.x * 0.68f + clipTip.x * 0.32f
            val midY = bp.y * 0.12f + binerY * 0.56f + clipHand.y * 0.32f
            val midZ = binerZ
            val clipDist = if (aspect < 0.7f) 1.56f else 1.32f
            targetPos = Vec3(midX, midY, midZ)
            desiredCam = Vec3(
                midX + sideSign * 0.14f + fpvShakeX,
                midY - 0.03f + fpvShakeY,
                midZ + clipDist
            )
            camLerp = (dt * 28.0f).coerceIn(0.45f, 0.92f)
        } else {
            targetPos = Vec3(focusX, focusY, focusZ + 0.18f)
            desiredCam = Vec3(
                x = targetPos.x + sin(baseYawRad) * cos(basePitchRad) * camDist + shakeX,
                y = (targetPos.y + sin(basePitchRad) * camDist + (if (state.cragBrowseMode) -0.4f else 0.25f) + shakeY).coerceAtLeast(0.95f),
                z = targetPos.z + cos(baseYawRad) * cos(basePitchRad) * camDist
            )
            camLerp = (dt * (if (state.cragBrowseMode) 12.0f else 26.0f)).coerceIn(0.22f, 0.90f)
        }

        curCamPos += (desiredCam - curCamPos) * camLerp
        curTarget += (targetPos - curTarget) * (dt * (if (isFpvClip) 30.0f else if (state.cragBrowseMode) 14.0f else 24.0f)).coerceIn(0.24f, 0.92f)
        lastCamPos = curCamPos

        Matrix.setLookAtM(
            viewMatrix, 0,
            curCamPos.x, curCamPos.y, curCamPos.z,
            curTarget.x, curTarget.y, curTarget.z,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        synchronized(matrixLock) {
            Matrix.invertM(invVpMatrix, 0, vpMatrix, 0)
        }

        // Project 3D route markers onto screen space during Crag Browse Mode (active side only!)
        if (state.cragBrowseMode && state.cragRoutes.isNotEmpty() && (now - lastMarkerEmitNanos) >= 32_000_000L) {
            lastMarkerEmitNanos = now
            val sideRoutes = state.cragRoutes.filter { it.archSide == snap.route.archSide }
            val projected = sideRoutes.map { rt ->
                val midBolt = rt.bolts.getOrNull(rt.bolts.size / 2) ?: rt.bolts.firstOrNull()
                val rx = midBolt?.x ?: rt.laneCenterX
                val ry = (midBolt?.y ?: 6.2f).coerceIn(2.6f, field.worldHeight - 1.6f)
                val rz = field.surfaceZ(rx, ry) + 0.55f
                val outVec = FloatArray(4)
                Matrix.multiplyMV(outVec, 0, vpMatrix, 0, floatArrayOf(rx, ry, rz, 1f), 0)
                if (outVec[3] > 0.1f) {
                    val ndcX = outVec[0] / outVec[3]
                    val ndcY = outVec[1] / outVec[3]
                    val sx = (ndcX * 0.5f + 0.5f) * viewportW
                    val sy = (0.5f - ndcY * 0.5f) * viewportH
                    val vis = ndcX in -1.15f..1.15f && ndcY in -1.15f..1.15f
                    CragRouteMarkerPos(rt.id, sx, sy, vis)
                } else {
                    CragRouteMarkerPos(rt.id, -999f, -999f, false)
                }
            }
            onCragMarkersProjected?.invoke(projected)
        }

        EnvironmentRenderer.clearColorFor(snap.environmentTheme, activeCragId)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // 1. Atmospheric per-crag sky gradient with custom zenith/horizon colors
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glUseProgram(skyProgram)
        skyU?.let { sk ->
            GLES30.glUniform3f(sk.uSkyZenith, nature.skyZenith.first, nature.skyZenith.second, nature.skyZenith.third)
            GLES30.glUniform3f(sk.uSkyHorizon, nature.skyHorizon.first, nature.skyHorizon.second, nature.skyHorizon.third)
            GLES30.glUniform2f(sk.uSunScreenPos, 0.78f, 0.84f)
        }
        GLES30.glBindVertexArray(skyVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)

        // 2. Active Outdoor Crag Nature Scenery
        val sceneTimeMs = if (state.cragBrowseMode) System.currentTimeMillis() % 1_000_000L else snap.elapsedMs
        val su = solidU ?: return
        GLES30.glUseProgram(solidProgram)
        setSolidGlobals(su, 1f, nature.fogColor, sceneTimeMs * 0.001f)

        EnvironmentRenderer.renderBackdrop(
            theme = snap.environmentTheme,
            elapsedMs = sceneTimeMs,
            worldWidth = field.worldWidth,
            worldHeight = field.worldHeight,
            archSide = snap.route.archSide,
            drawBox = { pos, sx, sy, sz, r, g, b, rough ->
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
                Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
                drawSolidMesh(su, boxMesh!!, r, g, b, rough)
            },
            drawSphere = { pos, rad, r, g, b, rough ->
                drawSphere(su, pos, rad, r, g, b, rough)
            },
            drawCyl = { a, b, rad, r, g, bCol, rough ->
                drawCylSegment(su, a, b, rad, r, g, bCol, rough)
            },
            drawMountains = {
                val mTex = texLimestoneId.takeIf { it != 0 } ?: textures.rockDetail
                if (activeCragId == BalazucGeometry.CRAG_ID) {
                    // Sunlit distant Ardèche plateau & ridge flanking the Balazuc valley village
                    su.bindNoTex()
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, 26.0f, 3.6f, -48.0f)
                    Matrix.scaleM(modelMatrix, 0, 1.95f, 1.38f, 1.0f)
                    drawSolidMesh(su, mountainMesh!!, 0.70f, 0.83f, 0.94f, 0.98f)
                    su.bindUvTex(mTex, 1.0f, 0.38f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, 52.0f, 2.2f, -38.0f)
                    Matrix.scaleM(modelMatrix, 0, 1.42f, 1.18f, 1.0f)
                    drawSolidMesh(su, mountainMesh!!, 0.56f, 0.64f, 0.62f, 0.96f)
                    su.bindNoTex()
                } else {
                    // Distant hazy Ardèche limestone gorge ridges placed cleanly behind the arch!
                    su.bindNoTex()
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, 12.0f, 3.8f, -44.0f)
                    Matrix.scaleM(modelMatrix, 0, 1.55f, 1.52f, 1.0f)
                    drawSolidMesh(su, mountainMesh!!, 0.72f, 0.82f, 0.92f, 0.98f)
                    su.bindUvTex(mTex, 1.0f, 0.38f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, 13.0f, 1.4f, -32.0f)
                    Matrix.scaleM(modelMatrix, 0, 1.25f, 1.15f, 1.0f)
                    drawSolidMesh(su, mountainMesh!!, 0.44f, 0.54f, 0.56f, 0.96f)
                    su.bindNoTex()
                }
            },
            drawRockCliff = {
                renderRockCliff(field, state, snap, nature.fogColor, sceneTimeMs * 0.001f)
                GLES30.glUseProgram(solidProgram)
                setSolidGlobals(su, 1f, nature.fogColor, sceneTimeMs * 0.001f)
            },
            drawPine = { pos, scale ->
                drawPineTree(su, pos, scale)
            },
            drawCloud = { pos, scale ->
                drawCloud(su, pos, scale)
            },
            drawEllipsoid = { pos, rx, ry, rz, r, g, b, rough ->
                drawEllipsoid(su, pos, rx, ry, rz, r, g, b, rough)
            },
            drawCone = { pos, rad, height, r, g, b, rough ->
                coneMesh?.let { cm ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
                    Matrix.scaleM(modelMatrix, 0, rad, height, rad)
                    drawSolidMesh(su, cm, r, g, b, rough)
                }
            },
            drawWater = { pos, sx, sz, r, g, b ->
                waterMesh?.let { wm ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
                    Matrix.scaleM(modelMatrix, 0, sx, 1f, sz)
                    drawSolidMesh(su, wm, r, g, b, 0.06f)
                }
            },
            drawFoliage = { pos, rx, ry, rz, yawDeg, variant, r, g, b ->
                foliageCrowns[variant.coerceIn(0, 2)]?.let { fm ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
                    Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, rx, ry, rz)
                    drawSolidMesh(su, fm, r, g, b, 0.90f)
                }
            },
            drawTrunk = { pos, radius, height, yawDeg, r, g, b ->
                trunkMesh?.let { tm ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
                    Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, radius, height, radius)
                    drawSolidMesh(su, tm, r, g, b, 0.96f)
                }
            },
            drawReeds = { pos, scale, yawDeg, r, g, b ->
                reedClumpMesh?.let { rm ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
                    Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, scale, scale, scale)
                    drawSolidMesh(su, rm, r, g, b, 0.88f)
                }
            },
            drawBoulder = { pos, rx, ry, rz, yawDeg, variant, r, g, b ->
                boulderMeshes[variant.coerceIn(0, 1)]?.let { bm ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
                    Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, rx, ry, rz)
                    drawSolidMesh(su, bm, r, g, b, 0.94f)
                }
            },
            drawTerrainMound = { pos, sx, sy, sz, variant, r, g, b, rough ->
                terrainMounds[variant.coerceIn(0, 1)]?.let { tm ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
                    Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
                    drawSolidMesh(su, tm, r, g, b, rough)
                }
            },
            drawKayak = { pos, sx, sy, sz, yawDeg, r, g, b ->
                kayakMesh?.let { km ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
                    Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
                    drawSolidMesh(su, km, r, g, b, 0.30f)
                }
            },
            drawGableRoof = { pos, w, h, d, r, g, b ->
                gableRoofMesh?.let { gm ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
                    Matrix.scaleM(modelMatrix, 0, w, h, d)
                    drawSolidMesh(su, gm, r, g, b, 0.92f)
                }
            },
            drawBridgeArchBay = { pos, w, h, d, r, g, b ->
                bridgeArchBayMesh?.let { bm ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
                    Matrix.scaleM(modelMatrix, 0, w, h, d)
                    drawSolidMesh(su, bm, r, g, b, 0.94f)
                }
            },
            drawBalazucSlope = { r, g, b ->
                balazucSlopeMesh?.let { sm ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    drawSolidMesh(su, sm, r, g, b, 0.96f)
                }
            },
            drawBalazucTrail = { r, g, b ->
                balazucTrailMesh?.let { tm ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    drawSolidMesh(su, tm, r, g, b, 0.95f)
                }
            },
            drawShadeSpot = { pos, rx, rz, alpha ->
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                GLES30.glDepthMask(false)
                GLES30.glUniform1f(su.uAlpha, alpha)
                drawEllipsoid(su, pos, rx, 0.02f, rz, 0.08f, 0.12f, 0.14f, 1.0f)
                GLES30.glUniform1f(su.uAlpha, 1.0f)
                GLES30.glDepthMask(true)
                GLES30.glDisable(GLES30.GL_BLEND)
            },
            drawBalazucPeople = { tSec ->
                su.bindNoTex()
                su.setMaterialMode(0f)
                BalazucPeopleRenderer.render(
                    tSec = tSec,
                    meshes = charMeshes,
                    drawMesh = { mesh, pos, sx, sy, sz, rotY, r, g, bCol, rough ->
                        Matrix.setIdentityM(modelMatrix, 0)
                        Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
                        if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
                        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
                        drawSolidMesh(su, mesh, r, g, bCol, rough)
                    },
                    drawTapered = { mesh, from, to, r, g, bCol, rough, thick ->
                        drawTaperedSegment(su, mesh, from, to, r, g, bCol, rough, thick)
                    },
                    drawSphere = { pos, rad, r, g, bCol, rough -> drawSphere(su, pos, rad, r, g, bCol, rough) },
                    drawCyl = { a, b, rad, r, g, bCol, rough -> drawCylSegment(su, a, b, rad, r, g, bCol, rough) },
                    drawEllipsoid = { pos, rx, ry, rz, r, g, bCol, rough -> drawEllipsoid(su, pos, rx, ry, rz, r, g, bCol, rough) },
                    setMaterialMode = { mode -> su.setMaterialMode(mode) }
                )
                su.setMaterialMode(0f)
                su.bindNoTex()
            },
            textures = textures,
            sceneryTex = sceneryTex,
            groundTexId = texGroundId,
            plantsTexId = texPlantsId,
            limestoneTexId = texLimestoneId,
            bindWorldTex = { id, scale, strength -> su.bindWorldTex(id, scale, strength) },
            bindUvTex = { id, scale, strength -> su.bindUvTex(id, scale, strength) },
            bindNoTex = { su.bindNoTex() },
            cragId = activeCragId,
            setMaterialMode = { mode -> su.setMaterialMode(mode) }
        )

        // 3. Hardware, Rope, Clipping Arc, Lifelike Character (or route lines in browse mode)
        GLES30.glUseProgram(solidProgram)
        setSolidGlobals(su, 1f, nature.fogColor)
        su.bindNoTex()

        if (state.cragBrowseMode) {
            renderCragBrowseRouteLines(su, field, state)
        } else {
            if (snap.hasRope) {
                renderQuickdrawsAndAnchor(su, field, snap)
                renderDynamicRope(su, field, snap)
            }
            if (isFpvClip) {
                renderClipHandCloseUp(su, field, snap, state.characterVisual)
            } else if (state.characterVisual?.characterId == "elena") {
                renderElenaNextGen(field, snap, state.characterVisual)
            } else if (state.useNextGenCharacter && (state.characterVisual?.characterId == "julia")) {
                renderJuliaNextGen(field, snap, state.characterVisual)
            } else {
                renderClimberHuman3D(su, field, snap, state.characterVisual, isFpvClip = false)
            }
        }

        // 4. Translucent rock-dust smoke wisps (rebind solidProgram cleanly after GPU-skinned Elena!)
        if (!state.cragBrowseMode && snap.particles.isNotEmpty()) {
            GLES30.glUseProgram(solidProgram)
            setSolidGlobals(su, 1f, nature.fogColor, snap.elapsedMs * 0.001f)
            su.bindNoTex()
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(false)
            renderParticles(su, field, snap, nature)
            GLES30.glDepthMask(true)
            su.setMaterialMode(0f)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun renderCragBrowseRouteLines(su: SolidUniforms, field: RockSurfaceField, state: RenderOverlayState) {
        su.bindNoTex()
        su.setMaterialMode(0f)
        for (rt in state.cragRoutes.filter { it.archSide == state.snapshot.route.archSide }) {
            val isSelected = rt.id == state.cragSelectedRouteId
            val r = if (isSelected) 0.98f else 0.90f
            val g = if (isSelected) 0.72f else 0.90f
            val b = if (isSelected) 0.18f else 0.88f
            val rad = if (isSelected) 0.036f else 0.018f
            val sortedBolts = rt.bolts.sortedBy { it.y }
            for (i in sortedBolts.indices) {
                val bolt = sortedBolts[i]
                val bz = field.surfaceZ(bolt.x, bolt.y) + 0.14f
                drawSphere(su, Vec3(bolt.x, bolt.y, bz), if (bolt.isAnchor) (if (isSelected) 0.16f else 0.11f) else (if (isSelected) 0.09f else 0.06f), r, g, b, 0.25f)
                if (i + 1 < sortedBolts.size) {
                    val nb = sortedBolts[i + 1]
                    val nbz = field.surfaceZ(nb.x, nb.y) + 0.14f
                    drawCylSegment(su, Vec3(bolt.x, bolt.y, bz), Vec3(nb.x, nb.y, nbz), rad, r, g, b, 0.45f)
                }
            }
        }
    }

    private fun renderRockCliff(
        field: RockSurfaceField,
        state: RenderOverlayState,
        snap: PhysicsSnapshot,
        fogColor: Triple<Float, Float, Float>,
        timeSec: Float = 0f
    ) {
        val ru = rockU ?: return
        GLES30.glUseProgram(rockProgram)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES30.glUniformMatrix4fv(ru.uMVP, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(ru.uModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(ru.uCamPos, lastCamPos.x, lastCamPos.y, lastCamPos.z)
        GLES30.glUniform3f(ru.uSunDir, sunDir.x, sunDir.y, sunDir.z)
        GLES30.glUniform3f(ru.uFogColor, fogColor.first, fogColor.second, fogColor.third)

        val lh = snap.limbs[LimbType.LEFT_HAND]?.position ?: snap.chest
        val rh = snap.limbs[LimbType.RIGHT_HAND]?.position ?: snap.chest
        GLES30.glUniform3f(ru.uClimberTorso, snap.chest.x, snap.chest.y, 0f)
        GLES30.glUniform3f(ru.uClimberLH, lh.x, lh.y, 0f)
        GLES30.glUniform3f(ru.uClimberRH, rh.x, rh.y, 0f)
        GLES30.glUniform1f(ru.uHeatmapAlpha, heatmapBlend)

        val bp = state.brushWorldPos
        GLES30.glUniform1f(ru.uBrushActive, if (state.brushActive && bp != null) 1f else 0f)
        if (bp != null) {
            GLES30.glUniform3f(ru.uBrushPos, bp.x, bp.y, bp.z)
        }
        GLES30.glUniform1f(ru.uBrushRadius, state.brushRadius)
        when (state.brushMode) {
            BrushMode.GRIP_PLUS -> GLES30.glUniform3f(ru.uBrushColor, 0.25f, 0.85f, 0.56f)
            BrushMode.GRIP_MINUS -> GLES30.glUniform3f(ru.uBrushColor, 0.88f, 0.36f, 0.30f)
            BrushMode.CHALK_ONLY -> GLES30.glUniform3f(ru.uBrushColor, 0.95f, 0.94f, 0.90f)
        }

        val dragLimb = snap.activeDragLimb?.let { snap.limbs[it] }
        if (dragLimb != null && !state.brushActive && !snap.ropeClip.isHoldingRope && !state.cragBrowseMode) {
            val s = field.sampleSurface(dragLimb.position.x, dragLimb.position.y)
            GLES30.glUniform1f(ru.uAimActive, 1f)
            GLES30.glUniform3f(ru.uAimPos, dragLimb.position.x, dragLimb.position.y, s.z)
            GLES30.glUniform1f(ru.uAimGrip, s.grip)
        } else {
            GLES30.glUniform1f(ru.uAimActive, 0f)
        }

        val style = RockPhotoStyles.forCragId(snap.route.cragId)
        val primaryTex = getOrLoadRockPhotoTexture(style.primaryResId)
        val secondaryTex = if (style.wetBaseHeight > 0.01f) getOrLoadRockPhotoTexture(style.secondaryResId) else primaryTex

        GLES30.glUniform1f(ru.uTexTileScale, style.tileScale)
        GLES30.glUniform1f(ru.uWetBaseHeight, style.wetBaseHeight)
        GLES30.glUniform1f(ru.uWetness, style.wetness)
        GLES30.glUniform1f(ru.uBumpStrength, style.bumpStrength)
        GLES30.glUniform3f(ru.uRockTint, style.tintR, style.tintG, style.tintB)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, primaryTex)
        GLES30.glUniform1i(ru.uRockTex, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, gripTexId)
        GLES30.glUniform1i(ru.uGripTex, 1)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, secondaryTex)
        GLES30.glUniform1i(ru.uRockMixTex, 2)

        cliffMesh?.draw()

        // Render the sculpted hollow inner arch vault (soffit), crest crown & flank end-caps
        // with warm ochre-beige UV-mapped limestone!
        val su = solidU
        if (soffitMesh != null && su != null) {
            val isBalazuc = snap.route.cragId == BalazucGeometry.CRAG_ID
            GLES30.glDisable(GLES30.GL_CULL_FACE)
            GLES30.glUseProgram(solidProgram)
            setSolidGlobals(su, 1f, fogColor, timeSec)
            su.setMaterialMode(0f, 0f)
            val capTex = if (isBalazuc) {
                texLimestoneId.takeIf { it != 0 } ?: texSoffitId
            } else {
                texSoffitId.takeIf { it != 0 } ?: texLimestoneId
            }
            su.bindUvTex(capTex, 1.0f, 0.94f)
            Matrix.setIdentityM(modelMatrix, 0)
            if (isBalazuc) {
                drawSolidMesh(su, soffitMesh!!, 0.98f, 0.94f, 0.86f, 0.94f)
            } else {
                drawSolidMesh(su, soffitMesh!!, 0.94f, 0.88f, 0.78f, 0.94f)
            }
            GLES30.glEnable(GLES30.GL_CULL_FACE)
        }
    }

    private fun envCacheKey(theme: EnvironmentTheme, bx: Float, by: Float): Long {
        val ix = (bx * 100f).toInt().toLong() and 0xFFFFFL
        val iy = (by * 100f).toInt().toLong() and 0xFFFFFL
        return (theme.ordinal.toLong() shl 40) or (ix shl 20) or iy
    }

    private fun quickdrawWallEnvelope(
        field: RockSurfaceField,
        theme: EnvironmentTheme,
        bx: Float,
        by: Float
    ): Triple<Float, Float, Float> {
        val key = envCacheKey(theme, bx, by)
        quickdrawEnvCache[key]?.let { return it }

        val zBolt = wallSurfaceZ(field, theme, bx, by)
        val result = run {
            var maxNearBolt = zBolt
            var ox = -0.16f
            while (ox <= 0.161f) {
                var oy = -0.12f
                while (oy <= 0.101f) {
                    val wz = wallSurfaceZ(field, theme, bx + ox, by + oy)
                    if (wz > maxNearBolt) maxNearBolt = wz
                    oy += 0.075f
                }
                ox += 0.08f
            }
            var maxLower = maxNearBolt
            ox = -0.18f
            while (ox <= 0.181f) {
                var oy = -0.38f
                while (oy <= -0.139f) {
                    val wz = wallSurfaceZ(field, theme, bx + ox, by + oy)
                    if (wz > maxLower) maxLower = wz
                    oy += 0.08f
                }
                ox += 0.09f
            }
            val hangerZ = maxOf(zBolt + 0.085f, maxNearBolt + 0.075f, maxLower - 0.015f)
            val lowerZ = maxOf(hangerZ + 0.165f, maxLower + 0.22f)
            Triple(zBolt, hangerZ, lowerZ)
        }
        quickdrawEnvCache[key] = result
        return result
    }

    /** Computes a right-handed column-major transform aligning local -Y along [downDir] and +X toward [gateRightHint]. */
    private fun setLinkTransform(
        out: FloatArray,
        center: Vec3,
        downDir: Vec3,
        gateRightHint: Vec3,
        scaleX: Float,
        scaleY: Float,
        scaleZ: Float
    ) {
        val axisY = (downDir * -1f).normalized()
        var side = gateRightHint - axisY * (gateRightHint.x * axisY.x + gateRightHint.y * axisY.y + gateRightHint.z * axisY.z)
        if (side.length() < 1e-4f) {
            val fb = if (kotlin.math.abs(axisY.x) < 0.85f) Vec3(1f, 0f, 0f) else Vec3(0f, 0f, 1f)
            side = fb - axisY * (fb.x * axisY.x + fb.y * axisY.y + fb.z * axisY.z)
        }
        val axisX = side.normalized()
        val axisZ = Vec3(
            axisX.y * axisY.z - axisX.z * axisY.y,
            axisX.z * axisY.x - axisX.x * axisY.z,
            axisX.x * axisY.y - axisX.y * axisY.x
        ).normalized()

        out[0] = axisX.x * scaleX; out[1] = axisX.y * scaleX; out[2] = axisX.z * scaleX; out[3] = 0f
        out[4] = axisY.x * scaleY; out[5] = axisY.y * scaleY; out[6] = axisY.z * scaleY; out[7] = 0f
        out[8] = axisZ.x * scaleZ; out[9] = axisZ.y * scaleZ; out[10] = axisZ.z * scaleZ; out[11] = 0f
        out[12] = center.x;        out[13] = center.y;        out[14] = center.z;        out[15] = 1f
    }

    /**
     * Exact **3-link, 2-joint physical quickdraw chain** (Glied 1: upper green biner,
     * Glied 2: white red-bar dogbone + keeper, Glied 3: lower blue biner).
     * Swings horizontally/outward smoothly in response to real rope tension & pull vector!
     */
    private fun solveQuickdraw3Link(
        field: RockSurfaceField,
        snap: PhysicsSnapshot,
        bolt: QuickdrawBolt,
        qScale: Float,
        isTarget: Boolean,
        isClipped: Boolean,
        tieInPos: Vec3,
        prevClippedPos: Vec3?,
        nextClippedPos: Vec3?
    ): QuickdrawChainPose {
        val (_, hangerZ, lowerZ) = quickdrawWallEnvelope(field, snap.environmentTheme, bolt.x, bolt.y)
        val hangerEye = Vec3(bolt.x, bolt.y - 0.010f * qScale, hangerZ + 0.036f * qScale)
        val l1 = 0.078f * qScale // compact upper green carabiner span (hanger eye -> sling top)
        val l2 = 0.094f * qScale // 10cm white dogbone sling span (joint1 -> joint2)
        val l3 = 0.088f * qScale // compact lower blue rope carabiner span (joint2 -> bottom curve)

        // Base natural hang direction slightly angled forward so links clear rock ledges cleanly
        val wallFwdBias = ((lowerZ - hangerEye.z) * 0.65f).coerceIn(0.06f, 0.24f)
        val restDir = Vec3(0f, -1f, wallFwdBias).normalized()

        val forceDir: Vec3 = if (isClipped) {
            val tension = snap.ropeTension.coerceIn(0.18f, 1.0f)
            val fromAnchor = hangerEye + restDir * (l1 + l2 + l3 * 0.78f)
            val upTarget = prevClippedPos ?: tieInPos
            val downTarget = nextClippedPos ?: Vec3(bolt.x + 0.10f, 0.05f, hangerEye.z + 0.50f)
            val pullUp = (upTarget - fromAnchor).normalized()
            val pullDown = (downTarget - fromAnchor).normalized()
            // Resultant rope force pulling on lower blue carabiner basket
            val ropePullRaw = pullUp * (0.58f + tension * 0.72f) + pullDown * (0.36f + tension * 0.25f)
            val ropePull = if (ropePullRaw.length() > 1e-4f) ropePullRaw.normalized() else restDir
            val gravWeight = (1.15f - tension * 0.78f).coerceAtLeast(0.18f)
            val pullWeight = 0.22f + tension * 1.65f
            val combined = restDir * gravWeight + ropePull * pullWeight
            val safeZ = maxOf(combined.z, 0.02f)
            Vec3(combined.x, combined.y, safeZ).normalized()
        } else if (isTarget) {
            val sr = Math.toRadians(snap.ropeClip.binerSwingAngleDeg.toDouble()).toFloat()
            val pr = Math.toRadians((-snap.ropeClip.binerPitchDeg).toDouble()).toFloat()
            val cs = cos(sr); val ss = sin(sr)
            val cp = cos(pr); val sp = sin(pr)
            val dy1 = restDir.y * cp - restDir.z * sp
            val dz1 = (restDir.y * sp + restDir.z * cp).coerceAtLeast(0.02f)
            Vec3(restDir.x * cs - dy1 * ss, restDir.x * ss + dy1 * cs, dz1).normalized()
        } else {
            restDir
        }

        // Progressive 2-joint hinge articulation: Glied 1 resists most, Glied 2 bends more, Glied 3 aligns with pull!
        val dir1 = (restDir * 0.62f + forceDir * 0.38f).let { Vec3(it.x, it.y, maxOf(it.z, 0.03f)).normalized() }
        val dir2 = (restDir * 0.26f + forceDir * 0.74f).let { Vec3(it.x, it.y, maxOf(it.z, 0.03f)).normalized() }
        val dir3 = forceDir

        val joint1 = hangerEye + dir1 * l1
        val joint2 = joint1 + dir2 * l2
        val lowerCenter = joint2 + dir3 * (l3 * 0.50f)
        // Exact inner bottom rope-bearing basket inside the forged blue carabiner!
        val ropeSeat = joint2 + dir3 * (l3 * 0.88f)
        return QuickdrawChainPose(hangerEye, joint1, joint2, lowerCenter, ropeSeat, dir1, dir2, dir3, qScale)
    }

    private fun quickdrawLowerCenter(
        field: RockSurfaceField,
        snap: PhysicsSnapshot,
        bx: Float,
        by: Float,
        isTarget: Boolean
    ): Vec3 {
        snap.route.bolts.firstOrNull { kotlin.math.abs(it.x - bx) < 0.02f && kotlin.math.abs(it.y - by) < 0.02f }?.let { b ->
            quickdrawPoses[b.id]?.let { return it.lowerCenter }
        }
        val (_, _, lowerZ) = quickdrawWallEnvelope(field, snap.environmentTheme, bx, by)
        return Vec3(bx, by - 0.226f, lowerZ)
    }

    private fun renderQuickdrawsAndAnchor(su: SolidUniforms, field: RockSurfaceField, snap: PhysicsSnapshot) {
        quickdrawPoses.clear()
        val targetBoltId = snap.ropeClip.nearbyBoltId
        val isFpvClip = snap.ropeClip.isHoldingRope
        val hasSiblings = snap.route.companionBolts.isNotEmpty()
        val mainCount = snap.route.bolts.size
        val totalCount = mainCount + if (hasSiblings) snap.route.companionBolts.size else 0
        // Precompute tie-in & ordered clipped bolt positions for authentic 3-link rope-tension pull!
        val pEnvZ = maxOf(
            wallSurfaceZ(field, snap.environmentTheme, snap.pelvis.x, snap.pelvis.y),
            wallSurfaceZ(field, snap.environmentTheme, snap.chest.x, snap.chest.y)
        )
        val tieInEst = Vec3(snap.pelvis.x, snap.pelvis.y, (smoothPelvisZ ?: (pEnvZ + 0.22f)).coerceAtLeast(pEnvZ + 0.18f))
        val clippedSorted = snap.route.bolts.filter { !it.isAnchor && it.id in snap.clippedBoltIds }.sortedByDescending { it.y }
        for (bi in 0 until totalCount) {
            val isSiblingRoute = bi >= mainCount
            val bolt = if (isSiblingRoute) snap.route.companionBolts[bi - mainCount] else snap.route.bolts[bi]
            val (zBolt, hangerZ, _) = quickdrawWallEnvelope(field, snap.environmentTheme, bolt.x, bolt.y)
            val isClipped = !isSiblingRoute && bolt.id in snap.clippedBoltIds
            val snapBoltPos = snap.ropeClip.clippedSnapBoltPos
            val isSnapTarget = !isSiblingRoute &&
                snap.ropeClip.clipSnapConfirmTimer > 0f &&
                snapBoltPos != null &&
                kotlin.math.abs(bolt.x - snapBoltPos.x) < 0.02f &&
                kotlin.math.abs(bolt.y - snapBoltPos.y) < 0.02f
            val isTarget = (!isSiblingRoute && bolt.id == targetBoltId && !isClipped) || isSnapTarget
            val gateOnRight = if (isTarget) snap.ropeClip.quickdrawGateOnRight else ((bolt.id.hashCode() and 1) == 0)
            val gateSign = if (gateOnRight) 1f else -1f

            if (bolt.isAnchor) {
                // Exact French double-wire Sauschwanz ("queue de cochon") matching reference Images 2, 3, and 4:
                // 1) Twisted double-rod glue-in eye bolt ("broche scellée") protruding in YZ plane
                // 2) Symmetric single-wire twin-pigtail hook hanging vertically in XY plane inside the eye
                val aScale = if (isTarget) 1.55f else 1.42f
                val eyeOrigin = sauschwanzEyeOrigin(field, snap, bolt.x, bolt.y)
                val steelR = 0.80f; val steelG = 0.82f; val steelB = 0.85f

                su.bindNoTex()
                // 1. Twisted stainless glue-in eye bolt entering straight back into the limestone rock
                glueInEyeBoltMesh?.let { eyeBolt ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, eyeOrigin.x, eyeOrigin.y + 0.014f * aScale, eyeOrigin.z - 0.024f * aScale)
                    Matrix.scaleM(modelMatrix, 0, aScale, aScale, aScale)
                    drawSolidMesh(su, eyeBolt, steelR * 0.94f, steelG * 0.94f, steelB * 0.94f, 0.20f)
                }
                // Subtle resin cement collar ring flush at the rock hole
                drawEllipsoid(
                    su,
                    Vec3(eyeOrigin.x, eyeOrigin.y + 0.028f * aScale, zBolt + 0.008f),
                    0.022f * aScale, 0.022f * aScale, 0.008f * aScale,
                    0.44f, 0.43f, 0.40f, 0.88f
                )

                // 2. Symmetric double-wire Sauschwanz hanging straight down inside the glue-in eye bolt
                sauschwanzMesh?.let { hook ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, eyeOrigin.x, eyeOrigin.y, eyeOrigin.z)
                    Matrix.scaleM(modelMatrix, 0, aScale, aScale, aScale)
                    drawSolidMesh(su, hook, steelR * 1.03f, steelG * 1.03f, steelB * 1.03f, 0.14f)
                }
                // Smooth rounded blunt stainless caps sealing both horn tips symmetrically
                for (side in listOf(-1f, 1f)) {
                    drawSphere(
                        su,
                        eyeOrigin + Vec3(side * 0.048f * aScale, -0.056f * aScale, 0.004f * aScale),
                        0.0088f * aScale, steelR * 1.04f, steelG * 1.04f, steelB * 1.04f, 0.14f
                    )
                }
            } else if (isSiblingRoute) {
                su.bindNoTex()
                val hanger = Vec3(bolt.x, bolt.y, hangerZ + 0.01f)
                drawCylSegment(su, Vec3(bolt.x, bolt.y, zBolt - 0.04f), hanger, 0.013f, 0.58f, 0.61f, 0.65f, 0.28f)
                drawEllipsoid(su, hanger, 0.044f, 0.032f, 0.016f, 0.66f, 0.69f, 0.72f, 0.22f)
                drawSphere(su, hanger + Vec3(0f, 0f, 0.015f), 0.016f, 0.46f, 0.48f, 0.52f, 0.26f)
            } else {
                // Authentic compact 10cm 3-link sport-climbing Expressschlinge matching reference photos:
                // Glied 1: Emerald GREEN anodized upper carabiner + silver gate & black hinge collar
                // Glied 2: Crisp WHITE 10cm woven dogbone sling with 5 vivid RED bartack bars + contoured WHITE keeper
                // Glied 3: Bright AZURE BLUE anodized lower carabiner + silver bent wire gate (TOP hinge!)
                val qScale = if (isTarget && isFpvClip) 1.28f else if (isTarget) 1.06f else 1.00f
                val hangerPlate = Vec3(bolt.x, bolt.y, hangerZ)
                val clipIdx = clippedSorted.indexOfFirst { it.id == bolt.id }
                val prevClippedPos = if (clipIdx > 0) {
                    val nb = clippedSorted[clipIdx - 1]
                    Vec3(nb.x, nb.y - 0.226f, quickdrawWallEnvelope(field, snap.environmentTheme, nb.x, nb.y).third)
                } else null
                val nextClippedPos = if (clipIdx >= 0 && clipIdx < clippedSorted.lastIndex) {
                    val nb = clippedSorted[clipIdx + 1]
                    Vec3(nb.x, nb.y - 0.226f, quickdrawWallEnvelope(field, snap.environmentTheme, nb.x, nb.y).third)
                } else null

                val pose = solveQuickdraw3Link(
                    field = field,
                    snap = snap,
                    bolt = bolt,
                    qScale = qScale,
                    isTarget = isTarget,
                    isClipped = isClipped,
                    tieInPos = tieInEst,
                    prevClippedPos = prevClippedPos,
                    nextClippedPos = nextClippedPos
                )
                quickdrawPoses[bolt.id] = pose
                val gateHint = Vec3(gateSign, 0f, 0f)

                su.bindNoTex()
                // Stainless expansion stud anchoring the hanger back into the rock behind any ledge
                if (hangerZ > zBolt + 0.015f) {
                    drawCylSegment(
                        su,
                        Vec3(bolt.x, bolt.y, zBolt - 0.05f),
                        hangerPlate + Vec3(0f, 0f, 0.003f),
                        0.011f * qScale, 0.66f, 0.65f, 0.62f, 0.28f
                    )
                }

                // 1. Compact brushed steel teardrop hanger plate, washer, 6-sided hex nut & D-eye
                drawEllipsoid(su, hangerPlate, 0.030f * qScale, 0.035f * qScale, 0.007f * qScale, 0.72f, 0.70f, 0.66f, 0.26f)
                drawCylSegment(
                    su,
                    hangerPlate + Vec3(0f, 0.009f * qScale, 0.003f),
                    hangerPlate + Vec3(0f, 0.009f * qScale, 0.011f * qScale),
                    0.016f * qScale, 0.78f, 0.76f, 0.72f, 0.20f
                )
                hexNutMesh?.let { nut ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, hangerPlate.x, hangerPlate.y + 0.009f * qScale, hangerPlate.z + 0.012f * qScale)
                    Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
                    Matrix.scaleM(modelMatrix, 0, 0.0115f * qScale, 0.010f * qScale, 0.0115f * qScale)
                    drawSolidMesh(su, nut, 0.80f, 0.78f, 0.74f, 0.18f)
                }
                drawSphere(su, hangerPlate + Vec3(0f, 0.009f * qScale, 0.021f * qScale), 0.0065f * qScale, 0.56f, 0.55f, 0.52f, 0.24f)
                boltHangerEyeMesh?.let { eye ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, hangerPlate.x, hangerPlate.y - 0.009f * qScale, hangerPlate.z + 0.003f)
                    Matrix.scaleM(modelMatrix, 0, qScale, qScale, qScale)
                    drawSolidMesh(su, eye, 0.76f, 0.76f, 0.74f, 0.18f)
                }

                // 2. Glied 1: Upper anodized EMERALD GREEN carabiner + straight silver gate + black hinge collar
                val greenR = 0.20f; val greenG = 0.58f; val greenB = 0.27f
                val topCenter = (pose.hangerEye + pose.joint1) * 0.5f
                val topScale = 1.0f * qScale
                upperBinerFrameMesh?.let { frame ->
                    setLinkTransform(modelMatrix, topCenter, pose.dir1, gateHint, topScale, topScale, topScale)
                    drawSolidMesh(su, frame, greenR, greenG, greenB, 0.14f)
                }
                upperBinerGateMesh?.let { gate ->
                    setLinkTransform(modelMatrix, topCenter, pose.dir1, gateHint, topScale, topScale, topScale)
                    drawSolidMesh(su, gate, 0.85f, 0.88f, 0.91f, 0.11f)
                }
                // Black anodized hinge collar sleeve at lower end of green carabiner gate (Bild 4!)
                setLinkTransform(modelMatrix, topCenter, pose.dir1, gateHint, topScale, topScale, topScale)
                Matrix.translateM(modelMatrix, 0, 0.020f, -0.025f, 0f)
                Matrix.scaleM(modelMatrix, 0, 0.0068f, 0.0102f, 0.0068f)
                drawSolidMesh(su, sphereMesh!!, 0.08f, 0.09f, 0.11f, 0.30f)

                // 3. Glied 2: Crisp WHITE 10cm woven dogbone sling with 5 vivid RED horizontal bar-tacks
                val slingMid = (pose.joint1 + pose.joint2) * 0.5f
                val slingLen = (pose.joint2 - pose.joint1).length().coerceAtLeast(0.06f)
                val slingScaleY = slingLen / 0.090f
                su.bindUvTex(textures.dogboneSling, 1.0f, 0.96f)
                dogboneSlingMesh?.let { sling ->
                    setLinkTransform(modelMatrix, slingMid, pose.dir2, gateHint, qScale * 1.04f, slingScaleY, qScale * 1.04f)
                    drawSolidMesh(su, sling, 1.0f, 1.0f, 1.0f, 0.86f)
                }
                su.bindNoTex()
                // Contoured MATTE WHITE flared rubber keeper collar stabilizing lower blue carabiner
                setLinkTransform(modelMatrix, pose.joint2 + pose.dir2 * (0.004f * qScale), pose.dir2, gateHint, qScale, qScale, qScale)
                Matrix.scaleM(modelMatrix, 0, 0.0142f, 0.0155f, 0.0085f)
                drawSolidMesh(su, sphereMesh!!, 0.95f, 0.95f, 0.93f, 0.68f)
                drawCylSegment(
                    su,
                    pose.joint2 - pose.dir2 * (0.011f * qScale),
                    pose.joint2 + pose.dir2 * (0.010f * qScale),
                    0.0118f * qScale, 0.94f, 0.94f, 0.92f, 0.70f
                )

                // 4. Glied 3: Lower anodized AZURE BLUE carabiner + bent silver gate (TOP hinge -> Bild 4!)
                val blueR = 0.05f; val blueG = 0.44f; val blueB = 0.80f
                val gR = 0.85f; val gG = 0.88f; val gB = 0.91f
                val openAngleDeg = if (isTarget) snap.ropeClip.gateOpenAngleDeg.coerceIn(0f, 44f) else 0f

                lowerBinerFrameMesh?.let { frame ->
                    setLinkTransform(modelMatrix, pose.lowerCenter, pose.dir3, gateHint, qScale, qScale, qScale)
                    drawSolidMesh(su, frame, blueR, blueG, blueB, 0.13f)
                }
                lowerBinerGateMesh?.let { gate ->
                    setLinkTransform(modelMatrix, pose.lowerCenter, pose.dir3, gateHint, qScale, qScale, qScale)
                    if (openAngleDeg != 0f) {
                        // Hinge strictly at TOP lug directly below keeper, swinging bottom tip INWARD (-openAngleDeg)
                        val hx = 0.024f
                        val hy = 0.027f
                        Matrix.translateM(modelMatrix, 0, hx, hy, 0f)
                        Matrix.rotateM(modelMatrix, 0, -openAngleDeg, 0f, 0f, 1f)
                        Matrix.translateM(modelMatrix, 0, -hx, -hy, 0f)
                    }
                    drawSolidMesh(su, gate, gR, gG, gB, 0.11f)
                }
                // Dark metal hinge pin at TOP lug (facing white dogbone)
                setLinkTransform(modelMatrix, pose.lowerCenter, pose.dir3, gateHint, qScale, qScale, qScale)
                Matrix.translateM(modelMatrix, 0, 0.024f, 0.027f, 0f)
                Matrix.scaleM(modelMatrix, 0, 0.0056f, 0.0056f, 0.0056f)
                drawSolidMesh(su, sphereMesh!!, 0.16f, 0.18f, 0.22f, 0.20f)

                // Keylock nose rivet at BOTTOM (where bent wire gate snaps closed)
                setLinkTransform(modelMatrix, pose.lowerCenter, pose.dir3, gateHint, qScale, qScale, qScale)
                Matrix.translateM(modelMatrix, 0, 0.021f, -0.021f, 0f)
                Matrix.scaleM(modelMatrix, 0, 0.0054f, 0.0054f, 0.0054f)
                drawSolidMesh(su, sphereMesh!!, blueR * 1.15f, blueG * 1.15f, blueB, 0.14f)
            }
        }
    }



    private fun sauschwanzEyeOrigin(field: RockSurfaceField, snap: PhysicsSnapshot, bx: Float, by: Float): Vec3 {
        val zBolt = wallSurfaceZ(field, snap.environmentTheme, bx, by)
        val aKey = envCacheKey(snap.environmentTheme, bx, by)
        val maxAnchorEnv = anchorEnvCache.getOrPut(aKey) {
            var mx = zBolt
            var ox = -0.14f
            while (ox <= 0.141f) {
                var oy = -0.22f
                while (oy <= 0.081f) {
                    val wz = wallSurfaceZ(field, snap.environmentTheme, bx + ox, by + oy)
                    if (wz > mx) mx = wz
                    oy += 0.10f
                }
                ox += 0.10f
            }
            mx
        }
        return Vec3(bx, by + 0.012f, maxAnchorEnv + 0.060f)
    }

    /** Exact twin bottom U-cradle rope saddle inside the Sauschwanz matching reference Image 3! */
    private fun sauschwanzRopeSaddle(field: RockSurfaceField, snap: PhysicsSnapshot, bx: Float, by: Float, scale: Float = 1.42f): Vec3 {
        val eye = sauschwanzEyeOrigin(field, snap, bx, by)
        return eye + Vec3(0f, -0.098f * scale, 0.026f * scale)
    }

    private fun renderDynamicRope(su: SolidUniforms, field: RockSurfaceField, snap: PhysicsSnapshot) {
        val coreSag = (1f - snap.coreTension) * 0.08f
        val isLowering = snap.phase == ClimbPhase.LOWERING
        val hangSwing = if (isLowering || snap.isHangingFromRope || snap.phase == ClimbPhase.FALLING || snap.phase == ClimbPhase.CAUGHT_ON_ROPE) {
            if (isLowering) snap.wallSwingOffset * 0.72f + 0.06f else snap.wallSwingOffset * 0.72f
        } else 0f
        val pelvisEnvZ = maxOf(
            wallSurfaceZ(field, snap.environmentTheme, snap.pelvis.x, snap.pelvis.y),
            wallSurfaceZ(field, snap.environmentTheme, snap.pelvis.x - 0.16f, snap.pelvis.y),
            wallSurfaceZ(field, snap.environmentTheme, snap.pelvis.x + 0.16f, snap.pelvis.y),
            wallSurfaceZ(field, snap.environmentTheme, snap.chest.x, snap.chest.y)
        )
        val pelvisZ = (smoothPelvisZ ?: (pelvisEnvZ + 0.21f + coreSag + hangSwing)).coerceAtLeast(pelvisEnvZ + 0.17f)
        val tieIn = Vec3(snap.pelvis.x, snap.pelvis.y, pelvisZ)
        val tSec = snap.elapsedMs * 0.001f

        val tensionNorm = snap.ropeTension.coerceIn(0f, 1f)
        val taut = tensionNorm > 0.22f || snap.phase == ClimbPhase.CAUGHT_ON_ROPE || isLowering
        val rCol = if (taut) 0.96f else 0.88f
        val gCol = if (taut) 0.54f else 0.38f
        val bCol = if (taut) 0.22f else 0.16f

        val ropeTex = textures.ropeOutdoor
        su.bindUvTex(ropeTex, 2.2f, 0.85f)

        if (snap.isTopRope || isLowering) {
            // Exact Sauschwanz rope routing matching reference Image 3:
            // Both strands exit cleanly down from the twin bottom U-cradle saddles (NO yellow sphere!)
            val anchor = snap.route.bolts.firstOrNull { it.isAnchor } ?: snap.route.bolts.lastOrNull()
            if (anchor != null) {
                val aScale = 1.42f
                val saddle = sauschwanzRopeSaddle(field, snap, anchor.x, anchor.y, aScale)
                val saddleLeft = saddle + Vec3(-0.022f * aScale, -0.004f * aScale, 0.004f * aScale)
                val saddleRight = saddle + Vec3(0.022f * aScale, -0.004f * aScale, 0.004f * aScale)
                val saddleApex = saddle + Vec3(0f, 0.012f * aScale, -0.008f * aScale)

                su.bindUvTex(ropeTex, 1.0f, 0.88f)
                val slackFactor = (1f - tensionNorm).coerceIn(0f, 1f)
                val swayX = sin(tSec * 1.9f) * 0.022f * slackFactor
                val climberMid = (tieIn + saddleLeft) * 0.5f + Vec3(swayX, -0.04f * slackFactor, if (taut) 0.005f else 0.07f * slackFactor)
                val belayFoot = Vec3(anchor.x + 0.34f, 0.05f, wallSurfaceZ(field, snap.environmentTheme, anchor.x, 0.1f) + 0.44f)
                val belayMid = (saddleRight + belayFoot) * 0.5f + Vec3(0.04f + swayX * 0.7f, -0.04f * slackFactor, 0.06f * slackFactor)
                val ropeData = MeshBuilders.buildSmoothRopeTube(
                    controlPoints = listOf(tieIn, climberMid, saddleLeft, saddleApex, saddleRight, belayMid, belayFoot),
                    radius = 0.012f,
                    radialSlices = 8,
                    subdivisionsPerSpan = 5,
                    uvRepeatPerMeter = 7.0f
                )
                drawDynamicRopeMesh(su, topRopeMesh, ropeData, rCol, gCol, bCol, 0.78f)
            }
            su.bindNoTex()
            return
        }

        if (snap.route.id != cachedClippedRouteId || snap.clippedBoltIds != cachedClippedIds) {
            cachedClippedRouteId = snap.route.id
            cachedClippedIds = snap.clippedBoltIds
            cachedClippedBolts = snap.route.bolts.filter { it.id in snap.clippedBoltIds }.sortedByDescending { it.y }
        }
        val clipped = cachedClippedBolts
        val holdLimb = snap.ropeClip.holdingRopeLimb
        val hand3 = holdLimb?.let { hl ->
            val hp = snap.limbs[hl]?.position ?: snap.chest
            smoothLimbTip[hl] ?: Vec3(hp.x, hp.y, wallSurfaceZ(field, snap.environmentTheme, hp.x, hp.y) + 0.19f)
        }
        val snapBolt = snap.ropeClip.clippedSnapBoltPos
        val snapConfirm = snap.ropeClip.clipSnapConfirmTimer > 0f && holdLimb == null && snapBolt != null
        val clipApex3 = when {
            holdLimb != null -> {
                val tip2 = snap.ropeClip.clipRopeTip
                val binerBolt = snap.ropeClip.nearbyBoltPos
                val bz = binerBolt?.let { quickdrawLowerCenter(field, snap, it.x, it.y, isTarget = true).z }
                    ?: (hand3?.z ?: (pelvisZ + 0.04f))
                if (tip2 != null) {
                    Vec3(tip2.x, tip2.y, bz)
                } else if (hand3 != null) {
                    Vec3(hand3.x, hand3.y + 0.145f, bz)
                } else null
            }
            snapConfirm -> {
                val sb = snap.route.bolts.firstOrNull { kotlin.math.abs(it.x - snapBolt.x) < 0.02f && kotlin.math.abs(it.y - snapBolt.y) < 0.02f }
                val seat = sb?.let { quickdrawPoses[it.id]?.ropeSeat }
                seat ?: run {
                    val lc = quickdrawLowerCenter(field, snap, snapBolt.x, snapBolt.y, isTarget = true)
                    Vec3(lc.x, lc.y - 0.038f, lc.z)
                }
            }
            else -> null
        }

        // During clipping mode, draw ONE continuous stiff-yet-flexible climbing rope bight anchored down to the climber!
        val anchorPts = if ((holdLimb != null || snapConfirm) && clipApex3 != null) {
            val gateSign = if (snap.ropeClip.quickdrawGateOnRight) 1f else -1f
            val baseX = clipApex3.x
            val apexY = clipApex3.y
            val apexZ = clipApex3.z
            val flexX = if (snapConfirm) 0f else snap.ropeClip.ropeFlexOffsetX
            val flexY = if (snapConfirm) 0f else snap.ropeClip.ropeFlexOffsetY
            val handY = apexY - 0.145f - flexY * 0.6f
            val baseZ = maxOf(apexZ + 0.02f, pelvisZ)
            val tieX = if (snapConfirm) tieIn.x else (baseX * 0.55f + tieIn.x * 0.45f)
            val tieY = minOf(handY - 0.80f, tieIn.y + 0.05f)
            mutableListOf(
                Vec3(tieX - gateSign * 0.032f, tieY, baseZ),
                Vec3(baseX - flexX * 0.90f - gateSign * 0.052f, handY - 0.36f, baseZ * 0.55f + apexZ * 0.45f),
                Vec3(baseX - flexX * 0.45f - gateSign * 0.022f, handY - 0.04f, apexZ + 0.010f),
                Vec3(baseX - flexX * 0.20f - gateSign * 0.018f, handY + 0.045f, apexZ + 0.004f),
                Vec3(baseX - gateSign * 0.018f, apexY - 0.042f, apexZ + 0.002f),
                clipApex3,
                Vec3(baseX + gateSign * 0.018f, apexY - 0.042f, apexZ + 0.002f),
                Vec3(baseX - flexX * 0.20f + gateSign * 0.018f, handY + 0.045f, apexZ + 0.004f),
                Vec3(baseX - flexX * 0.45f + gateSign * 0.022f, handY - 0.04f, apexZ + 0.010f),
                Vec3(baseX - flexX * 0.90f + gateSign * 0.052f, handY - 0.36f, baseZ * 0.55f + apexZ * 0.45f),
                Vec3(tieX + gateSign * 0.032f, tieY, baseZ)
            )
        } else {
            val pts = mutableListOf(tieIn)
            for (b in clipped) {
                if (b.isAnchor) {
                    val saddle = sauschwanzRopeSaddle(field, snap, b.x, b.y)
                    pts += saddle + Vec3(-0.028f, -0.004f, 0.004f)
                    pts += saddle + Vec3(0f, 0.014f, -0.008f)
                    pts += saddle + Vec3(0.028f, -0.004f, 0.004f)
                } else {
                    val seat = quickdrawPoses[b.id]?.ropeSeat
                    if (seat != null) {
                        pts += seat
                    } else {
                        val (_, _, bLowerZ) = quickdrawWallEnvelope(field, snap.environmentTheme, b.x, b.y)
                        pts += Vec3(b.x, b.y - 0.226f, bLowerZ)
                    }
                }
            }
            val groundX = clipped.lastOrNull()?.x ?: snap.pelvis.x
            val groundZ = if (snap.isStandingOnGround) {
                pelvisZ
            } else {
                maxOf(
                    wallSurfaceZ(field, snap.environmentTheme, groundX, 0.1f),
                    wallSurfaceZ(field, snap.environmentTheme, groundX, 0.9f)
                ) + 0.56f
            }
            pts += Vec3(groundX + 0.10f, 0.02f, groundZ)
            pts
        }

        // Smooth catenary control points scaled continuously by real rope tension (razor-taut under fall/seated load!)
        val ctrlPts = mutableListOf<Vec3>()
        if ((holdLimb != null || snapConfirm) && clipApex3 != null) {
            ctrlPts += anchorPts
        } else {
            val slackFactor = (1f - tensionNorm).coerceIn(0f, 1f)
            for (i in 0 until anchorPts.size - 1) {
                val a = anchorPts[i]
                val b = anchorPts[i + 1]
                if (i == 0) ctrlPts += a
                val spanLen = (b - a).length()
                val slackSag = (spanLen * 0.082f).coerceIn(0.03f, 0.22f)
                val sagAmt = 0.004f + (slackSag - 0.004f) * slackFactor * slackFactor
                val swayAmt = (spanLen * 0.014f).coerceIn(0.008f, 0.032f) * slackFactor
                val swayX = sin(tSec * 2.0f + i * 1.35f) * swayAmt
                val swayZ = cos(tSec * 1.65f + i * 0.95f) * swayAmt * 0.55f
                val m1 = Vec3(
                    a.x + (b.x - a.x) * 0.33f + swayX * 0.8f,
                    a.y + (b.y - a.y) * 0.33f - sagAmt * 0.82f,
                    a.z + (b.z - a.z) * 0.33f + sagAmt * 0.36f + swayZ * 0.7f
                )
                val m2 = Vec3(
                    a.x + (b.x - a.x) * 0.67f + swayX,
                    a.y + (b.y - a.y) * 0.67f - sagAmt * 0.82f,
                    a.z + (b.z - a.z) * 0.67f + sagAmt * 0.36f + swayZ
                )
                ctrlPts += m1
                ctrlPts += m2
                ctrlPts += b
            }
        }

        su.bindUvTex(ropeTex, 1.0f, 0.90f)
        val mainTube = MeshBuilders.buildSmoothRopeTube(
            controlPoints = ctrlPts,
            radius = 0.0125f,
            radialSlices = if (holdLimb != null || snapConfirm) 8 else 7,
            subdivisionsPerSpan = if (holdLimb != null || snapConfirm) 6 else 4,
            uvRepeatPerMeter = 7.5f
        )
        drawDynamicRopeMesh(su, mainRopeMesh, mainTube, rCol, gCol, bCol, 0.80f)

        // Show harness tie-in figure-eight knot only outside clip mode (when climber is visible!)
        if (holdLimb == null && !snapConfirm) {
            su.bindNoTex()
            drawSphere(su, tieIn, 0.024f, rCol * 0.92f, gCol * 0.92f, bCol * 0.92f, 0.82f)
        }
    }

    /**
     * Renders the crisp close-up hand (with 4 distinct curled fingers & opposable thumb) firmly
     * gripping the stiff climbing rope loop inside Klipp-Modus so the player sees their own hand
     * pushing the rope tip from outside to inside against the carabiner gate!
     */
    private fun renderClipHandCloseUp(
        su: SolidUniforms,
        field: RockSurfaceField,
        snap: PhysicsSnapshot,
        visual: CharacterVisualProfile?
    ) {
        val holdLimb = snap.ropeClip.holdingRopeLimb ?: return
        val tip2 = snap.ropeClip.clipRopeTip ?: return
        val binerBolt = snap.ropeClip.nearbyBoltPos ?: return
        val lc = quickdrawLowerCenter(field, snap, binerBolt.x, binerBolt.y, isTarget = true)
        val bz = lc.z
        val flexX = snap.ropeClip.ropeFlexOffsetX
        val flexY = snap.ropeClip.ropeFlexOffsetY
        val tremor = snap.ropeClip.clipTremorFactor
        val tSec = snap.elapsedMs * 0.001f
        val wristJitterX = sin(tSec * 24f) * tremor * 0.005f
        val wristJitterY = cos(tSec * 28f) * tremor * 0.004f
        val handCenter = Vec3(
            tip2.x - flexX * 0.6f + wristJitterX,
            tip2.y - 0.145f - flexY * 0.5f + wristJitterY,
            bz + 0.028f
        )
        // Tilt wrist naturally toward the carabiner gate & rope bow for realistic thumb-push leverage
        val toBinerX = lc.x - handCenter.x
        val toBinerY = (lc.y - handCenter.y).coerceAtLeast(0.06f)
        val approachAngle = Math.toDegrees(kotlin.math.atan2(toBinerX.toDouble(), toBinerY.toDouble())).toFloat()
        val wristRotZDeg = (-approachAngle * 0.36f - snap.ropeClip.binerSwingAngleDeg * 0.55f + flexX * 140f).coerceIn(-26f, 26f)

        val pal = LowPolyCharacterRenderer.resolvePalette(
            characterId = visual?.characterId,
            appearance = visual?.appearance,
            stage = visual?.lifeStage,
            fallbackHasHarness = true
        )
        val ls = snap.limbs[holdLimb]
        val hr: Float; val hg: Float; val hb: Float
        when {
            ls?.isShaking == true || ls?.hasShakeBoost == true -> { hr = 0.94f; hg = 0.76f; hb = 0.34f }
            ls?.isLowStamina == true -> { hr = 0.86f; hg = 0.34f; hb = 0.28f }
            else -> { hr = pal.skinR * 1.03f; hg = pal.skinG * 1.03f; hb = pal.skinB * 1.04f }
        }
        val hs = visual?.heightScale?.coerceIn(0.58f, 1.14f) ?: 1.0f
        val pelvisBulk = 0.76f + hs * 0.28f
        val isLeft = holdLimb.isLeft

        val skinTex = if (texSkinId != 0) texSkinId else textures.skinMicro
        su.setMaterialMode(1f, 0f)
        su.bindUvTex(skinTex, 1.8f, 0.48f)
        GLES30.glUniform1f(su.uAlpha, 1f)

        val drawCharMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit = { mesh, p, sx, sy, sz, ry, r, g, b, ro ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            Matrix.rotateM(modelMatrix, 0, wristRotZDeg, 0f, 0f, 1f)
            if (ry != 0f) Matrix.rotateM(modelMatrix, 0, ry, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
            drawSolidMesh(su, mesh, r, g, b, ro)
        }
        val drawCharBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit = { p, sx, sy, sz, r, g, b, ro ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            Matrix.rotateM(modelMatrix, 0, wristRotZDeg, 0f, 0f, 1f)
            Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
            drawSolidMesh(su, boxMesh!!, r, g, b, ro)
        }

        // Seamless wrist cap + angled forearm flowing directly into the hand's wrist cuff
        val wristPos = handCenter + Vec3(sin(Math.toRadians(wristRotZDeg.toDouble())).toFloat() * 0.044f * pelvisBulk, -0.046f * pelvisBulk, 0.010f)
        val elbowStub = wristPos + Vec3(
            (if (isLeft) -0.14f else 0.14f) * pelvisBulk + (snap.pelvis.x - binerBolt.x) * 0.16f,
            -0.36f * pelvisBulk,
            0.14f
        )
        val jointM = charMeshes.jointCap ?: sphereMesh
        jointM?.let {
            drawCharMesh(it, wristPos, 0.040f * pelvisBulk, 0.040f * pelvisBulk, 0.040f * pelvisBulk, 0f, hr, hg, hb, 0.62f)
        }
        charMeshes.forearm?.let { fm ->
            drawTaperedSegment(su, fm, elbowStub, wristPos, pal.skinR, pal.skinG, pal.skinB, 0.62f, pelvisBulk * 1.04f)
        }
        // Solid gripping hand with 4 smooth fingers & anatomically correct opposable thumb around the rope!
        LowPolyCharacterRenderer.drawHand(
            meshes = charMeshes,
            handPos = handCenter,
            pelvisBulk = pelvisBulk,
            forwardSignZ = -1f,
            r = hr, g = hg, b = hb,
            drawMesh = drawCharMesh,
            drawBox = drawCharBox,
            isLeft = isLeft,
            holdingRope = true
        )
        su.bindNoTex()
    }


    private fun drawDynamicRopeMesh(
        su: SolidUniforms,
        mesh: DynamicGlMesh,
        data: MeshData,
        r: Float,
        g: Float,
        b: Float,
        roughness: Float
    ) {
        if (data.indexCount <= 0) return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(su.uMVP, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(su.uModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(su.uColor, r, g, b)
        GLES30.glUniform1f(su.uRoughness, roughness)
        mesh.uploadAndDraw(data)
    }

    /**
     * Sculpted, anatomically accurate 3D human climber whose height, head proportion, muscle mass,
     * clothing (kid tee / swimwear / gym kit / pro alpine kit + helmet + harness) evolve across the Career!
     * Uses rigid torso-anchored neck/head, rounded shoulder girdle & pelvis/glutes, midpoint rock Z clearance,
     * and FPV translucency on torso/neck/head during quickdraw clipping so the carabiner stays 100% unobstructed.
     */
    /**
     * Renders **Julia** using the Next-Gen OpenGL ES 3.0 PBR & 2-pass alpha-cutout hair-card
     * prototype driven by the live biomechanical [ClimbingPostureSolver] (straight arms on overhangs,
     * bent arms on slabs/Platte, authentic CoM shift over active footholds).
     */
    private fun renderJuliaNextGen(
        field: RockSurfaceField,
        snap: PhysicsSnapshot,
        visual: CharacterVisualProfile?
    ) {
        val hs = (visual?.heightScale ?: 1.0f).coerceIn(0.75f, 1.15f)
        fun wZ(x: Float, y: Float): Float = wallSurfaceZ(field, snap.environmentTheme, x, y)
        fun limbPos(type: LimbType, fallbackX: Float, fallbackY: Float): Vec3 {
            val l = snap.limbs[type]
            val p = l?.position ?: Vec2(fallbackX, fallbackY)
            val clearance = if (snap.isStandingOnGround && !type.isHand) 0.56f else if (type.isHand) 0.08f else 0.09f
            return Vec3(p.x, p.y, wZ(p.x, p.y) + clearance)
        }
        val targets = ClimbingPostureSolver.LimbTargets(
            handL = limbPos(LimbType.LEFT_HAND, snap.pelvis.x - 0.24f, snap.pelvis.y + 0.65f),
            handR = limbPos(LimbType.RIGHT_HAND, snap.pelvis.x + 0.24f, snap.pelvis.y + 0.72f),
            footL = limbPos(LimbType.LEFT_FOOT, snap.pelvis.x - 0.16f, (snap.pelvis.y - 0.80f).coerceAtLeast(0.05f)),
            footR = limbPos(LimbType.RIGHT_FOOT, snap.pelvis.x + 0.16f, (snap.pelvis.y - 0.76f).coerceAtLeast(0.05f)),
            footLWeight = if (snap.limbs[LimbType.LEFT_FOOT]?.attachedHoldId != null) 1.0f else 0.35f,
            footRWeight = if (snap.limbs[LimbType.RIGHT_FOOT]?.attachedHoldId != null) 1.0f else 0.35f
        )
        val posture = ClimbingPostureSolver.solve(
            targets = targets,
            heightScale = hs,
            fatigueSag = (1f - snap.coreTension).coerceIn(0f, 1f),
            isStandingNeutral = snap.isStandingOnGround
        )
        // Enforce comfortable standing clearance away from the wall on start/finish
        val shiftZ = if (snap.isStandingOnGround) {
            val minStandZ = maxOf(
                wZ(posture.pelvis.x, 0.25f) + 0.62f,
                wZ(posture.pelvis.x, posture.pelvis.y) + 0.56f,
                wZ(posture.head.x, posture.head.y) + 0.52f
            )
            (minStandZ - posture.pelvis.z).coerceAtLeast(0f)
        } else 0f
        val finalPosture = if (shiftZ > 0.001f) {
            val dz = Vec3(0f, 0f, shiftZ)
            posture.copy(
                pelvis = posture.pelvis + dz,
                chest = posture.chest + dz,
                neckBase = posture.neckBase + dz,
                head = posture.head + dz,
                shoulderL = posture.shoulderL + dz,
                shoulderR = posture.shoulderR + dz,
                elbowL = posture.elbowL + dz,
                elbowR = posture.elbowR + dz,
                handL = posture.handL + dz,
                handR = posture.handR + dz,
                hipL = posture.hipL + dz,
                hipR = posture.hipR + dz,
                kneeL = posture.kneeL + dz,
                kneeR = posture.kneeR + dz,
                footL = posture.footL + dz,
                footR = posture.footR + dz
            )
        } else posture

        nextGenJulia.render(
            vpMatrix = vpMatrix,
            camPos = lastCamPos,
            sunDir = sunDir,
            posture = finalPosture,
            faceTowardPositiveZ = false,
            heightScale = hs,
            hairSwayX = snap.hairSwayX,
            hairSwayY = snap.hairSwayY,
            hairBounce = snap.hairBounce,
            elapsedSec = snap.elapsedMs * 0.001f,
            chalkAmount = 0.45f,
            wearsHarness = snap.hasRope,
            harnessWebbingTexId = textures.harnessWebbing
        )
    }

    /**
     * Renders **Elena (22 J., Pro-Alpin)** using her continuous 16-bone GPU-skinned body,
     * watertight fixed high-ponytail hood (NO physics!), strict wall-facing orientation (-Z),
     * and **1:1 identical physics & control response** to [renderClimberHuman3D] (direct `snap.pelvis`,
     * `snap.chest`, rock-envelope Z clearance, and snappy 85 Hz limb tip tracking).
     */
    private fun renderElenaNextGen(
        field: RockSurfaceField,
        snap: PhysicsSnapshot,
        visual: CharacterVisualProfile?
    ) {
        val hs = (visual?.heightScale ?: 0.97f).coerceIn(0.75f, 1.15f)
        fun wallZ(x: Float, y: Float): Float = wallSurfaceZ(field, snap.environmentTheme, x, y)
        fun safeWallZ(x: Float, y: Float, clearance: Float): Float = wallZ(x, y) + clearance
        val isBalazuc = snap.route.cragId == BalazucGeometry.CRAG_ID

        val isLowering = snap.phase == ClimbPhase.LOWERING
        val jumpArcZ = if (isLowering) 0.18f else 0f

        val basePelvisX = snap.pelvis.x
        val basePelvisY = snap.pelvis.y
        val baseChestX = snap.chest.x
        val baseChestY = snap.chest.y

        val hangSwing = if (isLowering || snap.isHangingFromRope || snap.phase == ClimbPhase.FALLING || snap.phase == ClimbPhase.CAUGHT_ON_ROPE) {
            snap.wallSwingOffset * 0.72f
        } else 0f
        val feetOnGround = snap.limbs.values.count { !it.type.isHand && it.attachedHoldId == "ground" }
        val hipSag = if (snap.isStandingOnGround) 0f else (1f - snap.coreTension) * 0.05f + hangSwing
        val chestSag = if (snap.isStandingOnGround) 0f else (1f - snap.coreTension) * 0.025f + hangSwing

        // Identical rock-wall envelope clearance to renderClimberHuman3D
        val midTorsoX = (basePelvisX + baseChestX) * 0.5f
        val midTorsoY = (basePelvisY + baseChestY) * 0.5f
        val footZoneWall = maxOf(
            wallZ(basePelvisX, 0.18f),
            wallZ(basePelvisX - 0.22f, 0.20f),
            wallZ(basePelvisX + 0.22f, 0.20f),
            wallZ(basePelvisX, 0.48f)
        )
        val pelvisWall = maxOf(
            wallZ(basePelvisX, basePelvisY),
            wallZ(basePelvisX - 0.18f, basePelvisY),
            wallZ(basePelvisX + 0.18f, basePelvisY),
            wallZ(basePelvisX, basePelvisY - 0.12f)
        )
        val chestWall = maxOf(
            wallZ(baseChestX, baseChestY),
            wallZ(baseChestX - 0.20f, baseChestY),
            wallZ(baseChestX + 0.20f, baseChestY),
            wallZ(baseChestX, baseChestY + 0.12f)
        )
        val midWall = maxOf(
            wallZ(midTorsoX, midTorsoY),
            wallZ(midTorsoX - 0.18f, midTorsoY),
            wallZ(midTorsoX + 0.18f, midTorsoY)
        )
        val standingHeadProbeY = (baseChestY + 0.36f * hs).coerceAtLeast(1.45f)
        val standingHeadWall = maxOf(
            wallZ(baseChestX, standingHeadProbeY),
            wallZ(baseChestX - 0.16f, standingHeadProbeY),
            wallZ(baseChestX + 0.16f, standingHeadProbeY),
            wallZ(baseChestX, standingHeadProbeY + 0.16f)
        )
        val torsoEnvelopeZ = maxOf(pelvisWall, chestWall, midWall)
        val groundPlaneZ = maxOf(
            footZoneWall + 0.62f,
            torsoEnvelopeZ + 0.56f,
            standingHeadWall + 0.52f
        )

        // Subtle slab/overhang chest lean derived strictly from ATTACHED holds (never moves X/Y or drags from cursor!)
        val attachedHandsZ = listOfNotNull(
            snap.limbs[LimbType.LEFT_HAND]?.takeIf { it.isAttached }?.position?.let { wallZ(it.x, it.y) },
            snap.limbs[LimbType.RIGHT_HAND]?.takeIf { it.isAttached }?.position?.let { wallZ(it.x, it.y) }
        )
        val attachedFeetZ = listOfNotNull(
            snap.limbs[LimbType.LEFT_FOOT]?.takeIf { it.isAttached && it.attachedHoldId != "ground" }?.position?.let { wallZ(it.x, it.y) },
            snap.limbs[LimbType.RIGHT_FOOT]?.takeIf { it.isAttached && it.attachedHoldId != "ground" }?.position?.let { wallZ(it.x, it.y) }
        )
        val slopeDeltaZ = if (!snap.isStandingOnGround && attachedHandsZ.isNotEmpty() && attachedFeetZ.isNotEmpty()) {
            attachedHandsZ.average().toFloat() - attachedFeetZ.average().toFloat()
        } else 0f
        val overhangFactor = if (snap.isStandingOnGround) 0f else ((slopeDeltaZ - 0.08f) / 0.44f).coerceIn(0f, 1f)
        val slabFactor = if (snap.isStandingOnGround) 0f else ((-slopeDeltaZ - 0.06f) / 0.36f).coerceIn(0f, 1f)

        var targetPelvisZ = when {
            snap.isStandingOnGround -> groundPlaneZ
            feetOnGround >= 1 -> maxOf(groundPlaneZ - 0.04f, torsoEnvelopeZ + 0.24f) + jumpArcZ
            else -> maxOf(pelvisWall + 0.24f, torsoEnvelopeZ + 0.21f) + hipSag + jumpArcZ
        }
        var targetChestZ = when {
            snap.isStandingOnGround -> groundPlaneZ
            feetOnGround >= 1 -> maxOf(groundPlaneZ - 0.05f, torsoEnvelopeZ + 0.22f) + jumpArcZ
            else -> maxOf(chestWall + 0.22f, torsoEnvelopeZ + 0.20f) + chestSag + jumpArcZ +
                overhangFactor * 0.032f * hs - slabFactor * 0.042f * hs
        }

        val maxLeanZ = 0.085f * hs
        if (targetChestZ > targetPelvisZ + maxLeanZ) targetPelvisZ = targetChestZ - maxLeanZ
        if (targetChestZ < targetPelvisZ - maxLeanZ) targetChestZ = targetPelvisZ - maxLeanZ

        if (lastSmoothRouteId != field.route.id) {
            smoothLimbRelJoint.clear()
            smoothLimbRelTip.clear()
            smoothLimbTip.clear()
            smoothPelvisZ = null
            smoothChestZ = null
            lastSmoothRouteId = field.route.id
        }
        val torsoZAlpha = (1f - kotlin.math.exp((-24.0 * lastFrameDt).coerceAtLeast(-20.0))).toFloat().coerceIn(0.22f, 1f)
        val rawSmoothedPelvisZ = smoothPelvisZ?.takeIf { kotlin.math.abs(it - targetPelvisZ) < 1.2f }
            ?.let { it + (targetPelvisZ - it) * torsoZAlpha } ?: targetPelvisZ
        val rawSmoothedChestZ = smoothChestZ?.takeIf { kotlin.math.abs(it - targetChestZ) < 1.2f }
            ?.let { it + (targetChestZ - it) * torsoZAlpha } ?: targetChestZ
        val minTorsoZ = if (snap.isStandingOnGround) {
            maxOf(groundPlaneZ - 0.02f, torsoEnvelopeZ + 0.42f)
        } else {
            torsoEnvelopeZ + 0.19f + jumpArcZ
        }
        val pelvisZ = maxOf(rawSmoothedPelvisZ, minTorsoZ)
        val chestZ = maxOf(rawSmoothedChestZ, minTorsoZ).coerceIn(pelvisZ - maxLeanZ, pelvisZ + maxLeanZ)
        smoothPelvisZ = pelvisZ
        smoothChestZ = chestZ

        val standGroundBiasY = if (snap.isStandingOnGround && isBalazuc) {
            BalazucSceneryHelper.groundHeight(basePelvisX, pelvisZ) + 0.03f
        } else 0f
        val pelvis3 = Vec3(basePelvisX, basePelvisY + standGroundBiasY, pelvisZ)
        val chest3 = Vec3(baseChestX, baseChestY + standGroundBiasY, chestZ)
        val spineRaw = chest3 - pelvis3
        val spineDir = spineRaw * (1f / spineRaw.length().coerceAtLeast(1e-4f))
        val spineTiltZDeg = (-Math.toDegrees(kotlin.math.atan2(spineDir.x.toDouble(), spineDir.y.coerceAtLeast(0.15f).toDouble()))).toFloat().coerceIn(-20f, 20f)
        val spineTiltRad = Math.toRadians(spineTiltZDeg.toDouble()).toFloat()
        val torsoRight = Vec3(cos(spineTiltRad), sin(spineTiltRad), 0f)
        val torsoFwd = Vec3(
            torsoRight.y * spineDir.z - torsoRight.z * spineDir.y,
            torsoRight.z * spineDir.x - torsoRight.x * spineDir.z,
            torsoRight.x * spineDir.y - torsoRight.y * spineDir.x
        ).normalized().let { if (it.z > 0f) it * -1f else it }

        // Snappy 85 Hz XY / 55 Hz Z limb-tip tracking identical to renderClimberHuman3D
        val xyAlpha = (1f - kotlin.math.exp((-85.0 * lastFrameDt).coerceAtLeast(-20.0))).toFloat().coerceIn(0.72f, 1f)
        val zAlpha = (1f - kotlin.math.exp((-55.0 * lastFrameDt).coerceAtLeast(-20.0))).toFloat().coerceIn(0.55f, 1f)
        fun smoothRelV3(prev: Vec3?, target: Vec3): Vec3 {
            if (prev == null || (prev - target).length() > 0.9f) return target
            return Vec3(
                prev.x + (target.x - prev.x) * xyAlpha,
                prev.y + (target.y - prev.y) * xyAlpha,
                prev.z + (target.z - prev.z) * zAlpha
            )
        }

        fun resolveDirectTip(type: LimbType): Vec3 {
            val ls = snap.limbs[type]
            val sideSign = if (type.isLeft) -1f else 1f
            val anchor = if (type.isHand) {
                chest3 + torsoRight * (sideSign * ElenaSkinnedModel.SHOULDER_X * hs)
            } else {
                pelvis3 + torsoRight * (sideSign * ElenaSkinnedModel.HIP_X * hs)
            }
            val shakeOffX = if (ls?.isShaking == true) sin(ls.shakePhase) * 0.06f else 0f
            val shakeOffY = if (ls?.isShaking == true) cos(ls.shakePhase * 1.3f) * 0.03f else 0f
            val rawX = (ls?.position?.x ?: (basePelvisX + sideSign * 0.16f)) + shakeOffX
            val rawY = (ls?.position?.y ?: basePelvisY) + shakeOffY + standGroundBiasY

            val isGroundFoot = !type.isHand && ls?.isDragging != true && ls?.attachedHoldId == "ground"
            val isBracedFoot = !type.isHand && ls?.attachedHoldId == "wall_brace" && hangSwing <= 0.46f
            val isStandingFree = snap.isStandingOnGround && ls?.isDragging != true && (ls?.isAttached != true || ls.attachedHoldId == "ground")
            val tipClear = when {
                ls?.isDragging == true -> 0.052f
                isBracedFoot -> 0.028f
                ls?.isAttached == true || ls?.isSmearing == true -> if (type.isHand) 0.024f else 0.032f
                snap.isHangingFromRope || snap.phase == ClimbPhase.FALLING || snap.phase == ClimbPhase.CAUGHT_ON_ROPE -> 0.085f + hangSwing * 0.45f
                else -> 0.095f
            }
            val rawZ = when {
                isStandingFree -> groundPlaneZ
                isGroundFoot -> groundPlaneZ
                else -> safeWallZ(rawX, rawY, tipClear) + jumpArcZ
            }
            val groundYAtTip = if (isBalazuc) BalazucSceneryHelper.groundHeight(rawX, rawZ) + 0.03f else 0f
            val tipY = if (isGroundFoot || (isStandingFree && !type.isHand)) {
                maxOf(rawY, groundYAtTip + ElenaSkinnedModel.ANKLE_Y * hs)
            } else {
                rawY
            }
            val rawTip = Vec3(rawX, tipY, rawZ)
            val relT = smoothRelV3(smoothLimbRelTip[type], rawTip - anchor)
            smoothLimbRelTip[type] = relT
            var candidate = anchor + relT
            if (!isStandingFree && !isGroundFoot) {
                val minTz = safeWallZ(candidate.x, candidate.y, tipClear * 0.9f) + jumpArcZ
                if (candidate.z < minTz) candidate = Vec3(candidate.x, candidate.y, minTz)
            }
            smoothLimbTip[type] = candidate
            return candidate
        }

        val handL3 = resolveDirectTip(LimbType.LEFT_HAND)
        val handR3 = resolveDirectTip(LimbType.RIGHT_HAND)
        val footL3 = resolveDirectTip(LimbType.LEFT_FOOT)
        val footR3 = resolveDirectTip(LimbType.RIGHT_FOOT)

        val neckBase3 = chest3 + spineDir * (0.048f * hs)
        val head3 = neckBase3 + spineDir * (0.145f * hs)
        val stanceMode = when {
            overhangFactor >= 0.32f -> ClimbingPostureSolver.StancePreset.OVERHANG
            slabFactor >= 0.30f -> ClimbingPostureSolver.StancePreset.SLAB
            else -> ClimbingPostureSolver.StancePreset.VERTICAL
        }

        val livePosture = ClimbingPostureSolver.PostureResult(
            stanceMode = stanceMode,
            overhangFactor = overhangFactor,
            slabFactor = slabFactor,
            pelvis = pelvis3,
            chest = chest3,
            neckBase = neckBase3,
            head = head3,
            shoulderL = chest3 - torsoRight * (ElenaSkinnedModel.SHOULDER_X * hs),
            shoulderR = chest3 + torsoRight * (ElenaSkinnedModel.SHOULDER_X * hs),
            elbowL = handL3,
            elbowR = handR3,
            handL = handL3,
            handR = handR3,
            hipL = pelvis3 - torsoRight * (ElenaSkinnedModel.HIP_X * hs),
            hipR = pelvis3 + torsoRight * (ElenaSkinnedModel.HIP_X * hs),
            kneeL = footL3,
            kneeR = footR3,
            footL = footL3,
            footR = footR3,
            spineDir = spineDir,
            torsoRight = torsoRight,
            torsoFwd = torsoFwd,
            leftArmAngleDeg = 120f,
            rightArmAngleDeg = 120f,
            torsoPitchDeg = Math.toDegrees(kotlin.math.atan2(spineDir.z.toDouble(), spineDir.y.coerceAtLeast(0.05f).toDouble())).toFloat(),
            spineTiltZDeg = spineTiltZDeg,
            comWorld = pelvis3 * 0.58f + chest3 * 0.30f + head3 * 0.12f,
            slopeDeltaZ = slopeDeltaZ
        )

        elenaRenderer.render(
            vpMatrix = vpMatrix,
            camPos = lastCamPos,
            sunDir = sunDir,
            targetPosture = livePosture,
            faceWallNegativeZ = true,
            heightScale = hs,
            elapsedSec = snap.elapsedMs * 0.001f,
            chalkAmount = 0.44f,
            wearsHarness = snap.hasRope,
            harnessWebbingTexId = textures.harnessWebbing,
            enableSmoothing = false,
            handTargetOverrideL = handL3,
            handTargetOverrideR = handR3,
            footTargetOverrideL = footL3,
            footTargetOverrideR = footR3,
            wallZFn = { x, y -> wallZ(x, y) },
            groundYFn = { x, z -> if (isBalazuc) BalazucSceneryHelper.groundHeight(x, z) + 0.03f else 0f },
            directLiveMode = true
        )
    }

    private fun renderClimberHuman3D(
        su: SolidUniforms,
        field: RockSurfaceField,
        snap: PhysicsSnapshot,
        visual: CharacterVisualProfile?,
        isFpvClip: Boolean = false
    ) {
        val stage = visual?.lifeStage
        val app = visual?.appearance
        val hs = (visual?.heightScale ?: 1.0f).coerceIn(0.58f, 1.14f)
        val muscle = (visual?.muscleScale ?: 1.0f).coerceIn(0.62f, 1.48f)
        val forearmBulk = (0.58f + (visual?.forearmScale ?: muscle).coerceIn(0.62f, 1.50f) * 0.44f) * (0.72f + hs * 0.28f)
        val upperArmBulk = (0.58f + (visual?.upperArmScale ?: muscle).coerceIn(0.62f, 1.50f) * 0.44f) * (0.72f + hs * 0.28f)
        val thighBulk = (0.58f + (visual?.thighScale ?: muscle).coerceIn(0.62f, 1.50f) * 0.44f) * (0.72f + hs * 0.28f)
        val calfBulk = (0.58f + (visual?.calfScale ?: muscle).coerceIn(0.62f, 1.50f) * 0.44f) * (0.72f + hs * 0.28f)
        val coreScaleVal = (visual?.coreScale ?: muscle).coerceIn(0.62f, 1.55f)
        val headMult = (stage?.headScale ?: 1.0f) * hs.coerceIn(0.76f, 1.06f)
        val wearsHarness = stage?.wearsHarness ?: snap.hasRope
        val isSwimwear = stage?.isSwimwear ?: false

        val isLowering = snap.phase == ClimbPhase.LOWERING
        val jumpArcY = 0f
        val jumpArcZ = if (isLowering) 0.18f else 0f
        val jumpT = 0f
        val isCheeringOrJumping = false

        fun wallZ(x: Float, y: Float): Float = wallSurfaceZ(field, snap.environmentTheme, x, y)
        fun safeWallZ(x: Float, y: Float, clearance: Float): Float = wallZ(x, y) + clearance

        val basePelvisX = snap.pelvis.x
        val basePelvisY = snap.pelvis.y
        val baseChestX = snap.chest.x
        val baseChestY = snap.chest.y

        val hangSwing = if (isLowering || snap.isHangingFromRope || snap.phase == ClimbPhase.FALLING || snap.phase == ClimbPhase.CAUGHT_ON_ROPE) {
            snap.wallSwingOffset * 0.72f
        } else 0f
        val feetOnGround = snap.limbs.values.count { !it.type.isHand && it.attachedHoldId == "ground" }
        val hipSag = if (isCheeringOrJumping || snap.isStandingOnGround) 0f else (1f - snap.coreTension) * 0.05f + hangSwing
        val chestSag = if (isCheeringOrJumping || snap.isStandingOnGround) 0f else (1f - snap.coreTension) * 0.025f + hangSwing

        // Macro true-MAX rock envelope keeps climber realistically close to the limestone without sinking inside!
        val midTorsoX = (basePelvisX + baseChestX) * 0.5f
        val midTorsoY = (basePelvisY + baseChestY) * 0.5f
        val footZoneWall = maxOf(
            wallZ(basePelvisX, 0.18f),
            wallZ(basePelvisX - 0.22f, 0.20f),
            wallZ(basePelvisX + 0.22f, 0.20f),
            wallZ(basePelvisX, 0.48f)
        )
        val pelvisWall = maxOf(
            wallZ(basePelvisX, basePelvisY),
            wallZ(basePelvisX - 0.18f, basePelvisY),
            wallZ(basePelvisX + 0.18f, basePelvisY),
            wallZ(basePelvisX, basePelvisY - 0.12f)
        )
        val chestWall = maxOf(
            wallZ(baseChestX, baseChestY),
            wallZ(baseChestX - 0.20f, baseChestY),
            wallZ(baseChestX + 0.20f, baseChestY),
            wallZ(baseChestX, baseChestY + 0.12f)
        )
        val midWall = maxOf(
            wallZ(midTorsoX, midTorsoY),
            wallZ(midTorsoX - 0.18f, midTorsoY),
            wallZ(midTorsoX + 0.18f, midTorsoY)
        )
        val standingHeadProbeY = (baseChestY + 0.36f * hs).coerceAtLeast(1.45f)
        val standingHeadWall = maxOf(
            wallZ(baseChestX, standingHeadProbeY),
            wallZ(baseChestX - 0.16f, standingHeadProbeY),
            wallZ(baseChestX + 0.16f, standingHeadProbeY),
            wallZ(baseChestX, standingHeadProbeY + 0.16f)
        )
        val torsoEnvelopeZ = maxOf(pelvisWall, chestWall, midWall)
        // Standing start clearance uses the FULL body rock envelope (feet -> pelvis -> chest -> head)
        // so climbers ALWAYS stand comfortably clear of any lower ledge/bulge and never clip into the wall!
        val groundPlaneZ = maxOf(
            footZoneWall + 0.62f,
            torsoEnvelopeZ + 0.56f,
            standingHeadWall + 0.52f
        )

        var targetPelvisZ = when {
            snap.isStandingOnGround -> groundPlaneZ
            feetOnGround >= 1 && !isCheeringOrJumping ->
                maxOf(groundPlaneZ - 0.04f, torsoEnvelopeZ + 0.24f) + jumpArcZ
            else ->
                maxOf(pelvisWall + 0.24f, torsoEnvelopeZ + 0.21f) + hipSag + jumpArcZ
        }
        var targetChestZ = when {
            snap.isStandingOnGround -> groundPlaneZ
            feetOnGround >= 1 && !isCheeringOrJumping ->
                maxOf(groundPlaneZ - 0.05f, torsoEnvelopeZ + 0.22f) + jumpArcZ
            else ->
                maxOf(chestWall + 0.22f, torsoEnvelopeZ + 0.20f) + chestSag + jumpArcZ
        }

        // Strict anatomical spine lean cap (~10° max forward/backward Z tilt) so torso never bends like a banana!
        val maxLeanZ = 0.085f * hs
        if (targetChestZ > targetPelvisZ + maxLeanZ) targetPelvisZ = targetChestZ - maxLeanZ
        if (targetChestZ < targetPelvisZ - maxLeanZ) targetChestZ = targetPelvisZ - maxLeanZ

        if (lastSmoothRouteId != field.route.id) {
            smoothLimbRelJoint.clear()
            smoothLimbRelTip.clear()
            smoothLimbTip.clear()
            smoothPelvisZ = null
            smoothChestZ = null
            lastSmoothRouteId = field.route.id
        }
        val torsoZAlpha = (1f - kotlin.math.exp((-24.0 * lastFrameDt).coerceAtLeast(-20.0))).toFloat().coerceIn(0.22f, 1f)
        val rawSmoothedPelvisZ = smoothPelvisZ?.takeIf { kotlin.math.abs(it - targetPelvisZ) < 1.2f }
            ?.let { it + (targetPelvisZ - it) * torsoZAlpha } ?: targetPelvisZ
        val rawSmoothedChestZ = smoothChestZ?.takeIf { kotlin.math.abs(it - targetChestZ) < 1.2f }
            ?.let { it + (targetChestZ - it) * torsoZAlpha } ?: targetChestZ
        // Hard minimum rock floor even mid-transition so the torso can NEVER clip into a sudden bulge
        val minTorsoZ = if (snap.isStandingOnGround) {
            maxOf(groundPlaneZ - 0.02f, torsoEnvelopeZ + 0.42f)
        } else {
            torsoEnvelopeZ + 0.19f + jumpArcZ
        }
        val pelvisZ = maxOf(rawSmoothedPelvisZ, minTorsoZ)
        val chestZ = maxOf(rawSmoothedChestZ, minTorsoZ).coerceIn(pelvisZ - maxLeanZ, pelvisZ + maxLeanZ)
        smoothPelvisZ = pelvisZ
        smoothChestZ = chestZ

        val pelvis3 = Vec3(basePelvisX, basePelvisY + jumpArcY, pelvisZ)
        val chest3 = Vec3(baseChestX, baseChestY + jumpArcY, chestZ)
        // Rigid spine vector prevents chest/neck from ever stretching or bending like rubber!
        val spineRaw = chest3 - pelvis3
        val spineLenRaw = spineRaw.length().coerceAtLeast(1e-4f)
        val spineDir = spineRaw * (1f / spineLenRaw)

        // Rigidly anchored neck & head along spineDir (completely fixes giraffe-neck bug & overhang head clipping!)
        val neckBase3 = chest3 + spineDir * (0.040f * hs)
        val headOffset = 0.098f * headMult + 0.040f * hs
        val rawHead3 = neckBase3 + spineDir * headOffset
        val headEnvZ = maxOf(
            wallZ(rawHead3.x, rawHead3.y),
            wallZ(rawHead3.x - 0.14f, rawHead3.y),
            wallZ(rawHead3.x + 0.14f, rawHead3.y),
            wallZ(rawHead3.x, rawHead3.y + 0.14f)
        )
        val head3 = if (snap.isStandingOnGround) {
            Vec3(rawHead3.x, rawHead3.y, maxOf(groundPlaneZ, headEnvZ + 0.36f))
        } else {
            val headMinZ = maxOf(chest3.z - 0.04f, headEnvZ + 0.19f + jumpArcZ)
            Vec3(rawHead3.x, rawHead3.y, headMinZ.coerceAtMost(maxOf(chest3.z + 0.22f, headEnvZ + 0.19f + jumpArcZ)))
        }
        val spineTiltZDeg = (-Math.toDegrees(kotlin.math.atan2(spineDir.x.toDouble(), spineDir.y.coerceAtLeast(0.15f).toDouble()))).toFloat().coerceIn(-20f, 20f)
        val spineTiltRad = Math.toRadians(spineTiltZDeg.toDouble()).toFloat()
        val torsoRight = Vec3(cos(spineTiltRad), sin(spineTiltRad), 0f)

        val pal = LowPolyCharacterRenderer.resolvePalette(
            characterId = visual?.characterId,
            appearance = app,
            stage = stage,
            fallbackHasHarness = snap.hasRope
        )
        val skinR = pal.skinR; val skinG = pal.skinG; val skinB = pal.skinB
        val shirtR = pal.shirtR; val shirtG = pal.shirtG; val shirtB = pal.shirtB
        val sleeveR = pal.sleeveR; val sleeveG = pal.sleeveG; val sleeveB = pal.sleeveB
        val pantR = pal.pantR; val pantG = pal.pantG; val pantB = pal.pantB
        val isProStage = pal.isProStage

        val torsoR = shirtR; val torsoG = shirtG; val torsoB = shirtB
        val bottomR = pantR; val bottomG = pantG; val bottomB = pantB

        val drawCharMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit = { mesh, p, sx, sy, sz, rotY, r, g, b, ro ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
            drawSolidMesh(su, mesh, r, g, b, ro)
        }
        val drawTiltedCharMesh: (GlMesh, Vec3, Float, Float, Float, Float, Float, Float, Float, Float, Float) -> Unit = { mesh, p, sx, sy, sz, rotY, rotZ, r, g, b, ro ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            if (rotZ != 0f) Matrix.rotateM(modelMatrix, 0, rotZ, 0f, 0f, 1f)
            if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
            drawSolidMesh(su, mesh, r, g, b, ro)
        }
        val drawCharBox: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit = { p, sx, sy, sz, r, g, b, ro ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
            drawSolidMesh(su, boxMesh!!, r, g, b, ro)
        }
        val drawCharEll: (Vec3, Float, Float, Float, Float, Float, Float, Float) -> Unit = { p, rx, ry, rz, r, g, b, ro ->
            drawEllipsoid(su, p, rx, ry, rz, r, g, b, ro)
        }
        val drawCharCyl: (Vec3, Vec3, Float, Float, Float, Float, Float) -> Unit = { a, b, rad, r, g, bl, ro ->
            drawCylSegment(su, a, b, rad, r, g, bl, ro)
        }

        val pelvisBulk = 0.72f + hs * 0.28f
        val torsoBulk = (0.58f + coreScaleVal * 0.46f) * pelvisBulk
        val uArm = charMeshes.upperArm
        val fArm = charMeshes.forearm
        val thighM = charMeshes.thigh
        val calfM = charMeshes.calf
        val clippingLimb = snap.ropeClip.holdingRopeLimb

        // Helper to compute exact rigid 3D limb joints WITH rock-ridge midpoint clearance so limbs NEVER vanish inside the rock!
        fun solveLimb3D(type: LimbType): Triple<Vec3, Vec3, Vec3>? {
            val ls = snap.limbs[type] ?: return null
            val shakeOffX = if (ls.isShaking) sin(ls.shakePhase) * 0.06f else 0f
            val shakeOffY = if (ls.isShaking) cos(ls.shakePhase * 1.3f) * 0.03f else 0f

            val sideSign = if (type.isLeft) -1f else 1f
            val aZ = if (type.isHand) chestZ else pelvisZ
            // Weld every limb socket rigidly onto the exact rendered torso shoulder/hip mesh —
            // eliminates detached limbs during fast falls, rope catches, and swings!
            val rawAnchor = if (type.isHand) {
                chest3 - spineDir * (0.020f * hs) + torsoRight * (sideSign * 0.165f * hs * pal.shoulderWidthFactor)
            } else {
                pelvis3 - spineDir * (0.042f * hs) + torsoRight * (sideSign * 0.100f * hs * pal.hipWidthFactor)
            }

            val tipX = ls.position.x + shakeOffX
            val tipY = ls.position.y + shakeOffY + jumpArcY
            val isGroundFoot = !type.isHand && !ls.isDragging && ls.attachedHoldId == "ground"
            val isBracedFoot = !type.isHand && ls.attachedHoldId == "wall_brace" && hangSwing <= 0.46f
            val tipClear = when {
                ls.isDragging -> 0.052f
                isBracedFoot -> 0.028f
                ls.isAttached || ls.isSmearing -> if (type.isHand) 0.024f else 0.032f
                snap.isHangingFromRope || snap.phase == ClimbPhase.FALLING || snap.phase == ClimbPhase.CAUGHT_ON_ROPE -> 0.085f + hangSwing * 0.45f
                else -> 0.045f
            }
            val rawTipZ = when {
                snap.isStandingOnGround && !ls.isDragging && (!ls.isAttached || ls.attachedHoldId == "ground") -> groundPlaneZ
                isGroundFoot -> groundPlaneZ
                else -> safeWallZ(tipX, tipY, tipClear) + jumpArcZ
            }

            val jX = ls.jointPoint.x
            val jY = ls.jointPoint.y + jumpArcY
            val boneClear = if (type.isHand) 0.068f else 0.084f
            val midWallA = maxOf(
                wallZ((rawAnchor.x + jX) * 0.5f, (rawAnchor.y + jY) * 0.5f),
                wallZ(rawAnchor.x * 0.3f + jX * 0.7f, rawAnchor.y * 0.3f + jY * 0.7f)
            )
            val midWallB = maxOf(
                wallZ((jX + tipX) * 0.5f, (jY + tipY) * 0.5f),
                wallZ(jX * 0.7f + tipX * 0.3f, jY * 0.7f + tipY * 0.3f),
                wallZ(jX * 0.3f + tipX * 0.7f, jY * 0.3f + tipY * 0.7f)
            )
            val minJointZ = maxOf(
                safeWallZ(jX, jY, boneClear + 0.02f),
                midWallA + boneClear + 0.025f,
                midWallB + boneClear + 0.03f
            ) + jumpArcZ
            val rawJointZ = if (type.isHand) {
                maxOf((aZ + rawTipZ) * 0.5f + 0.04f, minJointZ)
            } else {
                maxOf((aZ + rawTipZ) * 0.5f + 0.025f, minJointZ)
            }

            val isRestingOnGround = (snap.isStandingOnGround && !ls.isDragging && (!ls.isAttached || ls.attachedHoldId == "ground")) || isGroundFoot
            val midX = (rawAnchor.x + tipX) * 0.5f
            val midY = (rawAnchor.y + tipY) * 0.5f
            val rawJoint3 = when {
                isCheeringOrJumping && type.isHand -> rawAnchor + Vec3(sideSign * 0.18f * hs, 0.34f * hs, 0.04f)
                isCheeringOrJumping && jumpT < 0.38f -> rawAnchor + Vec3(sideSign * 0.04f * hs, -0.46f * hs, 0.06f)
                isCheeringOrJumping -> rawAnchor + Vec3(sideSign * 0.12f * hs, -0.28f * hs, 0.22f)
                !type.isHand -> {
                    val isHighStep = tipY > pelvis3.y - 0.48f * hs
                    val naturalJX = if (isHighStep) jX else (midX * 0.55f + jX * 0.45f)
                    Vec3(naturalJX, jY, rawJointZ)
                }
                else -> Vec3(jX, jY, rawJointZ)
            }
            val rawTip3 = when {
                isCheeringOrJumping && type.isHand -> rawJoint3 + Vec3(sideSign * 0.08f * hs, 0.34f * hs, 0.02f)
                isCheeringOrJumping && jumpT < 0.38f -> rawJoint3 + Vec3(sideSign * 0.02f * hs, -0.44f * hs, -0.02f)
                isCheeringOrJumping -> rawJoint3 + Vec3(sideSign * 0.04f * hs, -0.36f * hs, -0.10f)
                else -> Vec3(tipX, tipY, rawTipZ)
            }

            // True 3D 2-bone IK solver with anatomical pole vector so knees NEVER twist backward toward +Z!
            val lenA = (if (type.isHand) 0.39f else 0.48f) * hs
            val lenB = (if (type.isHand) 0.36f else 0.46f) * hs

            if (isRestingOnGround) {
                val d = rawTip3 - rawAnchor
                val distRaw = kotlin.math.sqrt(d.x * d.x + d.y * d.y + d.z * d.z).coerceAtLeast(1e-4f)
                val maxReach = (lenA + lenB) * 0.996f
                val dist = distRaw.coerceIn(0.05f, maxReach)
                val a = ((lenA * lenA - lenB * lenB + dist * dist) / (2f * dist)).coerceIn(0f, lenA)
                val h = kotlin.math.sqrt((lenA * lenA - a * a).coerceAtLeast(0f))
                val mid = rawAnchor + d * (a / distRaw)
                val jFinalMinZ = safeWallZ(mid.x, mid.y, boneClear) + jumpArcZ
                val joint3 = if (!type.isHand) {
                    Vec3(mid.x, mid.y, maxOf(mid.z - h * 0.85f, jFinalMinZ))
                } else {
                    Vec3(mid.x + sideSign * 0.015f * hs, mid.y, maxOf(mid.z + h * 0.92f, jFinalMinZ))
                }
                val tip3 = if (distRaw > maxReach) rawAnchor + d * (maxReach / distRaw) else rawTip3
                return Triple(rawAnchor, joint3, tip3)
            }

            if (isCheeringOrJumping) {
                val vA = rawJoint3 - rawAnchor
                val dA = kotlin.math.sqrt(vA.x * vA.x + vA.y * vA.y + vA.z * vA.z).coerceAtLeast(1e-4f)
                val joint3 = rawAnchor + vA * (lenA / dA)
                val vB = rawTip3 - joint3
                val dB = kotlin.math.sqrt(vB.x * vB.x + vB.y * vB.y + vB.z * vB.z).coerceAtLeast(1e-4f)
                return Triple(rawAnchor, joint3, joint3 + vB * (lenB / dB))
            }

            // Compute exact single-plane 3D hinge IK with realistic anatomical hard-stop (~168° extension, ~35° flexion)!
            // Clear the tip against the wall FIRST, then solve ONCE strictly on the hinge plane so knees/elbows
            // NEVER twist off-plane, hyperextend past straight, or flip near full extension!
            val targetVec = rawTip3 - rawAnchor
            val rawDist = targetVec.length().coerceAtLeast(1e-4f)
            val maxReach = (lenA + lenB) * 0.978f
            val minReach = maxOf(kotlin.math.abs(lenA - lenB) + 0.06f, (lenA + lenB) * 0.30f)
            val dist = rawDist.coerceIn(minReach, maxReach)
            val dir = targetVec * (1f / rawDist)
            val tip3Clamped = rawAnchor + dir * dist

            val pole = if (type.isHand) {
                // Elbows bend outward laterally & slightly downward/away from rock
                Vec3(sideSign * 0.72f, -0.44f, 0.32f).normalized()
            } else {
                val isHighStep = tipY > pelvis3.y - 0.48f * hs
                // Knees ALWAYS bend outward laterally & upward (frog-leg), never backwards toward +Z
                Vec3(sideSign * (if (isHighStep) 0.86f else 0.74f), if (isHighStep) 0.48f else 0.30f, -0.14f).normalized()
            }
            var bendAxis = pole - dir * pole.dot(dir)
            if (bendAxis.length() < 1e-4f) {
                val fallback = Vec3(sideSign, if (type.isHand) -0.25f else 0.25f, if (type.isHand) 0.2f else -0.15f)
                bendAxis = fallback - dir * fallback.dot(dir)
            }
            bendAxis = bendAxis.normalized()
            val along = (lenA * lenA - lenB * lenB + dist * dist) / (2f * dist)
            val h = kotlin.math.sqrt((lenA * lenA - along * along).coerceAtLeast(0f))
            var joint3 = rawAnchor + dir * along + bendAxis * h

            // If the elbow/knee OR either bone midpoint dips inside a rock bulge, lift tip3 outward
            // and RE-SOLVE strictly on the single anatomical hinge plane (zero twist, zero hyperextension).
            fun minClearDeficit(a: Vec3, j: Vec3, t: Vec3): Float {
                val mA = (a + j) * 0.5f
                val mB = (j + t) * 0.5f
                val dJ = (safeWallZ(j.x, j.y, boneClear) + jumpArcZ) - j.z
                val dA = (safeWallZ(mA.x, mA.y, boneClear) + jumpArcZ) - mA.z
                val dB = (safeWallZ(mB.x, mB.y, boneClear) + jumpArcZ) - mB.z
                return maxOf(0f, dJ, dA, dB)
            }
            val deficit = minClearDeficit(rawAnchor, joint3, tip3Clamped)
            if (deficit > 0f) {
                // Keep hand/foot anchored flush against the rock hold — lift ONLY the elbow/knee joint!
                joint3 = Vec3(joint3.x, joint3.y, joint3.z + deficit.coerceAtMost(0.24f))
            }
            return Triple(rawAnchor, joint3, tip3Clamped)
        }

        fun drawSingleLimb(type: LimbType, anchor3: Vec3, joint3: Vec3, tip3: Vec3) {
            val ls = snap.limbs[type] ?: return
            val isTankTop = pal.topStyle == TopStyle.RIBBED_TANK
            val isYellowKneePants = pal.pantsStyle == PantsStyle.YELLOW_KNEE_PATCHES
            val isLeggings = pal.pantsStyle == PantsStyle.LEGGINGS
            val topTex = if (isTankTop) texRibbedFabricId else texClothingId
            val skinTex = if (texSkinId != 0) texSkinId else textures.skinMicro
            val clothTex = if (texClothingId != 0) texClothingId else textures.shoeUpper
            val v1 = (joint3 - anchor3).normalized()
            val v2 = (tip3 - joint3).normalized()
            val bendFold = ((1f - v1.dot(v2)) * 0.65f).coerceIn(0f, 1f)
            if (type.isHand) {
                if (uArm != null && fArm != null) {
                    val jCap = charMeshes.jointCap ?: sphereMesh
                    val shoulderRad = maxOf(0.068f * upperArmBulk, 0.066f * torsoBulk)
                    // Matched sealed elbow radius slightly proud of both upper arm end & forearm start -> ZERO gap at any angle!
                    val elbowRad = maxOf(0.055f * upperArmBulk, 0.055f * forearmBulk) * 1.06f
                    val wristRad = 0.039f * forearmBulk
                    if (isTankTop) {
                        // Johnny: bare athletic tanned shoulders & sculpted UV-mapped upper arms
                        su.setMaterialMode(1f, 0f)
                        su.bindUvTex(skinTex, 1.8f, 0.42f)
                        drawTaperedSegment(su, uArm, anchor3, joint3, skinR, skinG, skinB, 0.60f, upperArmBulk)
                        jCap?.let {
                            drawCharMesh(it, anchor3, shoulderRad, shoulderRad, shoulderRad, 0f, skinR, skinG, skinB, 0.60f)
                        }
                    } else {
                        val sleeveEnd = anchor3 + (joint3 - anchor3) * 0.48f
                        val bareStart = anchor3 + (joint3 - anchor3) * 0.36f // deep overlap inside sleeve hem
                        su.setMaterialMode(2f, bendFold * 0.7f)
                        su.bindUvTex(if (topTex != 0) topTex else clothTex, 2.0f, 0.70f)
                        drawTaperedSegment(su, uArm, anchor3, sleeveEnd, sleeveR, sleeveG, sleeveB, 0.82f, upperArmBulk * 1.15f)
                        jCap?.let {
                            drawCharMesh(it, anchor3, shoulderRad * 1.04f, shoulderRad * 1.04f, shoulderRad * 1.04f, 0f, sleeveR, sleeveG, sleeveB, 0.82f)
                        }
                        su.setMaterialMode(1f, 0f)
                        su.bindUvTex(skinTex, 1.8f, 0.42f)
                        drawTaperedSegment(su, uArm, bareStart, joint3, skinR, skinG, skinB, 0.60f, upperArmBulk)
                    }
                    // Sealed smooth elbow cap + rounded forearm + wrist sphere
                    su.setMaterialMode(1f, 0f)
                    su.bindUvTex(skinTex, 1.8f, 0.42f)
                    if (jCap != null) {
                        drawCharMesh(jCap, joint3, elbowRad, elbowRad, elbowRad, 0f, skinR, skinG, skinB, 0.60f)
                        drawCharMesh(jCap, tip3, wristRad, wristRad, wristRad, 0f, skinR, skinG, skinB, 0.58f)
                    } else {
                        drawSphere(su, joint3, elbowRad, skinR, skinG, skinB, 0.60f)
                    }
                    drawTaperedSegment(su, fArm, joint3, tip3, skinR, skinG, skinB, 0.58f, forearmBulk)
                }

                val hr: Float; val hg: Float; val hb: Float
                when {
                    ls.isShaking || ls.hasShakeBoost -> { hr = 0.94f; hg = 0.76f; hb = 0.34f }
                    ls.isLowStamina -> { hr = 0.86f; hg = 0.34f; hb = 0.28f }
                    else -> { hr = skinR * 1.03f; hg = skinG * 1.03f; hb = skinB * 1.04f }
                }
                // Align hand naturally along the forearm vector without snapping when arms hang downward
                val forearmDy = (tip3.y - joint3.y).coerceAtLeast(0.08f)
                val rawWristTilt = (-Math.toDegrees(kotlin.math.atan2((tip3.x - joint3.x).toDouble(), forearmDy.toDouble()))).toFloat()
                val wristTiltZDeg = if (type == clippingLimb) rawWristTilt.coerceIn(-28f, 28f) else (rawWristTilt * 0.62f).coerceIn(-34f, 34f)
                su.setMaterialMode(1f, 0f)
                su.bindUvTex(skinTex, 1.8f, 0.44f)
                LowPolyCharacterRenderer.drawHand(
                    meshes = charMeshes, handPos = tip3, pelvisBulk = pelvisBulk, forwardSignZ = -1f,
                    r = hr, g = hg, b = hb, drawMesh = drawCharMesh, drawBox = drawCharBox,
                    isLeft = type.isLeft, holdingRope = (type == clippingLimb),
                    wristTiltZDeg = wristTiltZDeg, drawTiltedMesh = drawTiltedCharMesh
                )
            } else {
                val thighColR = bottomR
                val thighColG = bottomG
                val thighColB = bottomB
                val pantRough = if (isLeggings) 0.54f else 0.84f
                val jCap = charMeshes.jointCap ?: sphereMesh
                val hipRad = 0.094f * thighBulk * 0.96f
                // Matched sealed knee cap slightly proud of both thigh end & calf start -> ZERO gap at any bend!
                val kneeRad = maxOf(0.074f * thighBulk, 0.073f * calfBulk) * 1.07f
                val ankleRad = 0.052f * calfBulk
                su.setMaterialMode(2f, bendFold)
                su.bindUvTex(clothTex, 2.2f, 0.70f)
                if (jCap != null) {
                    drawCharMesh(jCap, anchor3, hipRad, hipRad, hipRad, 0f, thighColR, thighColG, thighColB, pantRough)
                } else {
                    drawSphere(su, anchor3, hipRad, thighColR, thighColG, thighColB, pantRough)
                }
                if (thighM != null && calfM != null) {
                    // Continuous full-length thigh mesh with zero cut seam
                    val thighScale = thighBulk * (if (isLeggings) 1.02f else 1.08f)
                    su.setMaterialMode(2f, bendFold)
                    su.bindUvTex(clothTex, 2.2f, 0.70f)
                    drawTaperedSegment(su, thighM, anchor3, joint3, thighColR, thighColG, thighColB, pantRough, thighScale)

                    // Contoured UV-mapped climbing harness leg-loop band hugging the upper thigh
                    if (pal.wearsHarness) {
                        val loopPos = anchor3 + (joint3 - anchor3) * 0.22f
                        val loopMesh = charMeshes.legLoop
                        val dirT = (anchor3 - joint3).normalized()
                        val loopTilt = (-Math.toDegrees(kotlin.math.atan2(dirT.x.toDouble(), dirT.y.toDouble()))).toFloat()
                        su.setMaterialMode(2f, 0.08f)
                        su.bindUvTex(textures.harnessWebbing, 1.5f, 0.86f)
                        if (loopMesh != null) {
                            drawTiltedCharMesh(
                                loopMesh, loopPos,
                                thighScale * 0.98f, thighBulk * 0.95f, thighScale * 0.98f,
                                180f, loopTilt,
                                pal.harnessR, pal.harnessG, pal.harnessB, 0.70f
                            )
                        }
                    }

                    // Sealed knee cap (Gary's black abrasion knee patches on yellow pants!)
                    su.setMaterialMode(2f, bendFold)
                    su.bindUvTex(clothTex, 2.2f, 0.70f)
                    val kneeR = if (isYellowKneePants) 0.11f else thighColR
                    val kneeG = if (isYellowKneePants) 0.11f else thighColG
                    val kneeB = if (isYellowKneePants) 0.13f else thighColB
                    if (jCap != null) {
                        drawCharMesh(jCap, joint3, kneeRad, kneeRad, kneeRad, 0f, kneeR, kneeG, kneeB, pantRough)
                        drawCharMesh(jCap, tip3, ankleRad, ankleRad, ankleRad, 0f, bottomR * 0.86f, bottomG * 0.86f, bottomB * 0.86f, pantRough)
                    } else {
                        drawSphere(su, joint3, kneeRad, kneeR, kneeG, kneeB, pantRough)
                    }
                    val calfR = bottomR * 0.93f
                    val calfG = bottomG * 0.93f
                    val calfB = bottomB * 0.93f
                    val calfScale = calfBulk * (if (isLeggings) 1.02f else 1.08f)
                    drawTaperedSegment(su, calfM, joint3, tip3, calfR, calfG, calfB, pantRough, calfScale)
                    // Subtle trouser cuff ring overlapped snugly around ankle
                    val cuffStart = joint3 + (tip3 - joint3) * 0.80f
                    drawTaperedSegment(su, calfM, cuffStart, tip3, calfR * 0.85f, calfG * 0.85f, calfB * 0.85f, pantRough, calfScale * 1.05f)
                }
                LowPolyCharacterRenderer.drawBoot(
                    meshes = charMeshes, footPos = tip3, pelvisBulk = pelvisBulk, forwardSignZ = -1f,
                    palette = pal, drawMesh = drawCharMesh, drawBox = drawCharBox,
                    onBindShoeTex = {
                        su.setMaterialMode(2f, 0.05f)
                        su.bindUvTex(textures.shoeUpper, 1.8f, 0.72f)
                    },
                    onBindRubberSole = {
                        su.setMaterialMode(0f, 0f)
                        su.bindNoTex()
                    },
                    drawEllipsoid = drawCharEll
                )
            }
        }

        fun drawBodyTorsoAndHead() {
            val isTankTop = pal.topStyle == TopStyle.RIBBED_TANK
            val isLeggings = pal.pantsStyle == PantsStyle.LEGGINGS
            val topTex = if (isTankTop) texRibbedFabricId else texClothingId
            val skinTex = if (texSkinId != 0) texSkinId else textures.skinMicro
            val clothTex = if (texClothingId != 0) texClothingId else textures.shoeUpper
            val pantRough = if (isLeggings) 0.54f else 0.84f
            val torsoFold = (kotlin.math.abs(spineTiltZDeg) / 20f).coerceIn(0f, 0.8f)

            // 1. Sculpted UV-mapped Pelvis & Rounded Glutes
            su.setMaterialMode(2f, torsoFold * 0.6f)
            su.bindUvTex(clothTex, 2.2f, 0.70f)
            val gluteMesh = charMeshes.pelvisGlutes
            val hipScale = coreScaleVal * pelvisBulk * pal.hipWidthFactor
            if (gluteMesh != null) {
                drawTiltedCharMesh(
                    gluteMesh, pelvis3,
                    hipScale * 0.94f, hs * 1.02f, hipScale * 0.98f,
                    180f, spineTiltZDeg * 0.45f,
                    bottomR, bottomG, bottomB, pantRough
                )
            } else {
                drawEllipsoid(su, pelvis3, 0.145f * hipScale, 0.110f * hs, 0.105f * hipScale, bottomR, bottomG, bottomB, pantRough)
            }
            LowPolyCharacterRenderer.drawHarnessDetails(
                meshes = charMeshes, pelvis = pelvis3, hs = hs, muscle = muscle, pelvisBulk = pelvisBulk,
                bagSideZ = 1f, palette = pal,
                drawMesh = drawCharMesh, drawBox = drawCharBox, drawEllipsoid = drawCharEll, drawCyl = drawCharCyl,
                onBindHarnessTex = {
                    su.setMaterialMode(2f, 0.08f)
                    su.bindUvTex(textures.harnessWebbing, 1.0f, 0.88f)
                },
                onBindSolidMetal = {
                    su.setMaterialMode(0f, 0f)
                    su.bindNoTex()
                }
            )

            // 2. Smooth Sculpted Athletic Torso (UV-mapped ribbed jersey for Johnny, woven fabric for others)
            su.setMaterialMode(2f, torsoFold)
            su.bindUvTex(if (topTex != 0) topTex else clothTex, if (isTankTop) 3.2f else 2.2f, if (isTankTop) 0.78f else 0.70f)
            charMeshes.torso?.let { tm ->
                drawTaperedSegment(su, tm, pelvis3 + spineDir * (0.02f * hs), chest3, torsoR, torsoG, torsoB, 0.82f, torsoBulk)
            }

            // 3. Smooth Upper-Chest / Shoulder Girdle (Gary broad shoulders, Johnny bare tanned shoulders)
            val shGirdle = charMeshes.shoulderGirdle
            val shScaleX = torsoBulk * 0.98f * pal.shoulderWidthFactor
            if (isTankTop) {
                su.setMaterialMode(1f, 0f)
                su.bindUvTex(skinTex, 1.8f, 0.42f)
            }
            val shR = if (isTankTop) skinR else torsoR
            val shG = if (isTankTop) skinG else torsoG
            val shB = if (isTankTop) skinB else torsoB
            val shRough = if (isTankTop) 0.60f else 0.82f
            if (shGirdle != null) {
                drawTiltedCharMesh(
                    shGirdle, chest3 - spineDir * (0.02f * hs),
                    shScaleX, hs * 1.02f, torsoBulk * 0.98f,
                    180f, spineTiltZDeg,
                    shR, shG, shB, shRough
                )
            } else {
                val lSh3 = chest3 + Vec3(-0.19f * hs * pal.shoulderWidthFactor, 0f, 0f)
                val rSh3 = chest3 + Vec3(0.19f * hs * pal.shoulderWidthFactor, 0f, 0f)
                drawCylSegment(su, lSh3, rSh3, 0.068f * torsoBulk, shR, shG, shB, shRough)
                drawSphere(su, lSh3, 0.072f * torsoBulk, shR, shG, shB, shRough)
                drawSphere(su, rSh3, 0.072f * torsoBulk, shR, shG, shB, shRough)
            }

            // 4. Short Rigid Neck & Smooth UV-mapped Head + Silky Anisotropic Hair!
            su.setMaterialMode(1f, 0f)
            su.bindUvTex(skinTex, 1.8f, 0.42f)
            drawCylSegment(su, neckBase3, head3 - spineDir * (0.045f * headMult), 0.047f * pelvisBulk, skinR, skinG, skinB, 0.60f)
            LowPolyCharacterRenderer.drawDetailedHead(
                meshes = charMeshes,
                headPos = head3,
                headMult = headMult,
                faceSignZ = -1f,
                palette = pal,
                drawMesh = drawCharMesh,
                drawBox = drawCharBox,
                drawCyl = drawCharCyl,
                drawEllipsoid = drawCharEll,
                hairSwayX = snap.hairSwayX,
                hairSwayY = snap.hairSwayY,
                hairBounce = snap.hairBounce,
                elapsedSec = snap.elapsedMs * 0.001f,
                onBindHair = {
                    su.setMaterialMode(3f, 0f)
                    su.bindNoTex()
                },
                onBindSkin = {
                    su.setMaterialMode(1f, 0f)
                    su.bindUvTex(skinTex, 1.8f, 0.42f)
                }
            )
            su.setMaterialMode(0f, 0f)
        }

        val rawSolvedLimbs = LimbType.entries.mapNotNull { t -> solveLimb3D(t)?.let { t to it } }
        // Smooth ONLY the tip target relative to anchor (never smooth joint independently!)
        // then re-project onto the strict anatomical single-plane hinge with hard extension stop (~168°).
        val xyAlpha = (1f - kotlin.math.exp((-85.0 * lastFrameDt).coerceAtLeast(-20.0))).toFloat().coerceIn(0.72f, 1f)
        val zAlpha = (1f - kotlin.math.exp((-55.0 * lastFrameDt).coerceAtLeast(-20.0))).toFloat().coerceIn(0.55f, 1f)
        fun smoothRelV3(prev: Vec3?, target: Vec3): Vec3 {
            if (prev == null || (prev - target).length() > 0.9f) return target
            return Vec3(
                prev.x + (target.x - prev.x) * xyAlpha,
                prev.y + (target.y - prev.y) * xyAlpha,
                prev.z + (target.z - prev.z) * zAlpha
            )
        }
        val solvedLimbs = rawSolvedLimbs.map { (type, tri) ->
            val sa = tri.first
            val lenA = (if (type.isHand) 0.39f else 0.48f) * hs
            val lenB = (if (type.isHand) 0.36f else 0.46f) * hs
            val relT = smoothRelV3(smoothLimbRelTip[type], tri.third - sa)
            smoothLimbRelTip[type] = relT
            val sideSign = if (type.isLeft) -1f else 1f
            val maxReach = (lenA + lenB) * 0.978f
            val minReach = maxOf(kotlin.math.abs(lenA - lenB) + 0.06f, (lenA + lenB) * 0.30f)

            fun solveOnHinge(targetPos: Vec3): Pair<Vec3, Vec3> {
                val tv = targetPos - sa
                val rDist = tv.length().coerceAtLeast(1e-4f)
                val dist = rDist.coerceIn(minReach, maxReach)
                val dir = tv * (1f / rDist)
                val tClamped = sa + dir * dist
                val pole = if (type.isHand) {
                    Vec3(sideSign * 0.72f, -0.44f, 0.32f).normalized()
                } else {
                    val isHighStep = tClamped.y > pelvis3.y - 0.48f * hs
                    Vec3(sideSign * (if (isHighStep) 0.86f else 0.74f), if (isHighStep) 0.48f else 0.30f, -0.14f).normalized()
                }
                var bendAxis = pole - dir * pole.dot(dir)
                if (bendAxis.length() < 1e-4f) {
                    val fb = Vec3(sideSign, if (type.isHand) -0.25f else 0.25f, if (type.isHand) 0.2f else -0.15f)
                    bendAxis = fb - dir * fb.dot(dir)
                }
                bendAxis = bendAxis.normalized()
                val along = (lenA * lenA - lenB * lenB + dist * dist) / (2f * dist)
                val h = kotlin.math.sqrt((lenA * lenA - along * along).coerceAtLeast(0f))
                return (sa + dir * along + bendAxis * h) to tClamped
            }

            // Keep hands & feet flush on the rock surface (only push elbow/knee joint away from rock bulges!)
            val lsState = snap.limbs[type]
            val tipClearFloor = when {
                lsState?.isDragging == true -> 0.046f
                lsState?.isAttached == true || lsState?.isSmearing == true -> if (type.isHand) 0.022f else 0.028f
                else -> 0.036f
            }
            val boneClearFloor = if (type.isHand) 0.068f else 0.082f
            var candidateTip = sa + relT
            if (!snap.isStandingOnGround) {
                val minTz = safeWallZ(candidateTip.x, candidateTip.y, tipClearFloor) + jumpArcZ
                if (candidateTip.z < minTz) candidateTip = Vec3(candidateTip.x, candidateTip.y, minTz)
            }
            var (sj, st) = solveOnHinge(candidateTip)
            if (!snap.isStandingOnGround) {
                val mA = (sa + sj) * 0.5f
                val mB = (sj + st) * 0.5f
                val deficit = maxOf(
                    0f,
                    (safeWallZ(sj.x, sj.y, boneClearFloor) + jumpArcZ) - sj.z,
                    (safeWallZ(mA.x, mA.y, boneClearFloor) + jumpArcZ) - mA.z,
                    (safeWallZ(mB.x, mB.y, boneClearFloor) + jumpArcZ) - mB.z
                )
                if (deficit > 0f) {
                    sj = Vec3(sj.x, sj.y, sj.z + deficit.coerceAtMost(0.24f))
                }
            }
            smoothLimbRelJoint[type] = sj - sa
            smoothLimbTip[type] = st
            type to Triple(sa, sj, st)
        }

        drawBodyTorsoAndHead()
        for ((type, tri) in solvedLimbs) {
            drawSingleLimb(type, tri.first, tri.second, tri.third)
        }
        su.bindNoTex()
    }

    private fun renderParticles(
        su: SolidUniforms,
        field: RockSurfaceField,
        snap: PhysicsSnapshot,
        nature: CragNatureProfile
    ) {
        val count = snap.particles.size.coerceAtMost(28)
        val rockBase = nature.groundTint
        // Subtle dusty limestone/sandstone rock color for natural translucent smoke wisps
        val dustR = (rockBase.first * 0.45f + 0.34f).coerceIn(0.45f, 0.84f)
        val dustG = (rockBase.second * 0.45f + 0.32f).coerceIn(0.42f, 0.82f)
        val dustB = (rockBase.third * 0.45f + 0.28f).coerceIn(0.38f, 0.78f)
        for (i in 0 until count) {
            val p = snap.particles[i]
            val lifeFrac = (p.life / p.maxLife).coerceIn(0f, 1f)
            val ageFrac = 1f - lifeFrac
            val pz = wallSurfaceZ(field, snap.environmentTheme, p.position.x, p.position.y) + 0.12f + ageFrac * 0.06f
            val pos = Vec3(p.position.x, p.position.y, pz)
            when (p.kind) {
                ParticleKind.CHALK -> {
                    su.setMaterialMode(6f)
                    val expand = 0.85f + ageFrac * 1.45f
                    val smokeAlpha = lifeFrac * lifeFrac * 0.28f
                    GLES30.glUniform1f(su.uAlpha, smokeAlpha)
                    val rWisp = p.radius * expand
                    drawPuff(su, pos, rWisp, dustR, dustG, dustB)
                    drawPuff(su, pos + Vec3(rWisp * 0.38f, rWisp * 0.25f, 0.015f), rWisp * 0.82f, dustR * 0.96f, dustG * 0.96f, dustB * 0.95f)
                }
                ParticleKind.PEBBLE -> {
                    su.setMaterialMode(0f)
                    GLES30.glUniform1f(su.uAlpha, lifeFrac * 0.88f)
                    drawPuff(su, pos, p.radius * 0.58f, dustR * 0.55f, dustG * 0.52f, dustB * 0.48f)
                }
                ParticleKind.SPARK -> {
                    su.setMaterialMode(6f)
                    GLES30.glUniform1f(su.uAlpha, lifeFrac * 0.42f)
                    drawPuff(su, pos, p.radius * 0.72f, 0.96f, 0.84f, 0.52f)
                }
            }
        }
        su.setMaterialMode(0f)
    }

    private fun wallSurfaceZ(field: RockSurfaceField, theme: EnvironmentTheme, x: Float, y: Float): Float =
        field.surfaceZ(x, y)

    private fun setSolidGlobals(su: SolidUniforms, alpha: Float, fogColor: Triple<Float, Float, Float>, timeSec: Float = 0f) {
        su.invalidateCache()
        GLES30.glUniformMatrix4fv(su.uVP, 1, false, vpMatrix, 0)
        GLES30.glUniform3f(su.uCamPos, lastCamPos.x, lastCamPos.y, lastCamPos.z)
        GLES30.glUniform3f(su.uSunDir, sunDir.x, sunDir.y, sunDir.z)
        GLES30.glUniform1f(su.uAlpha, alpha)
        GLES30.glUniform3f(su.uFogColor, fogColor.first, fogColor.second, fogColor.third)
        GLES30.glUniform1f(su.uTime, timeSec)
        su.setMaterialMode(0f, 0f)
    }

    private fun drawSphere(su: SolidUniforms, pos: Vec3, radius: Float, r: Float, g: Float, b: Float, roughness: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
        Matrix.scaleM(modelMatrix, 0, radius, radius, radius)
        drawSolidMesh(su, sphereMesh!!, r, g, b, roughness)
    }

    private fun drawEllipsoid(su: SolidUniforms, pos: Vec3, rx: Float, ry: Float, rz: Float, r: Float, g: Float, b: Float, roughness: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
        Matrix.scaleM(modelMatrix, 0, rx, ry, rz)
        drawSolidMesh(su, sphereMesh!!, r, g, b, roughness)
    }

    private fun drawPuff(su: SolidUniforms, pos: Vec3, radius: Float, r: Float, g: Float, b: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, pos.x, pos.y, pos.z)
        Matrix.scaleM(modelMatrix, 0, radius, radius, radius)
        drawSolidMesh(su, puffMesh!!, r, g, b, 1.0f)
    }

    private fun drawCylSegment(su: SolidUniforms, from: Vec3, to: Vec3, radius: Float, r: Float, g: Float, b: Float, roughness: Float) {
        val diff = to - from
        val len = diff.length()
        if (len < 1e-4f) return
        val dir = diff * (1f / len)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, from.x, from.y, from.z)
        orientYTo(dir)
        Matrix.scaleM(modelMatrix, 0, radius, len, radius)
        drawSolidMesh(su, cylinderMesh!!, r, g, b, roughness)
    }

    private fun drawTaperedSegment(
        su: SolidUniforms,
        mesh: GlMesh,
        from: Vec3,
        to: Vec3,
        r: Float,
        g: Float,
        b: Float,
        roughness: Float,
        thicknessScale: Float = 1f
    ) {
        val diff = to - from
        val len = diff.length()
        if (len < 1e-4f) return
        val dir = diff * (1f / len)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, from.x, from.y, from.z)
        orientYTo(dir)
        Matrix.scaleM(modelMatrix, 0, thicknessScale, len, thicknessScale)
        drawSolidMesh(su, mesh, r, g, b, roughness)
    }

    private fun orientYTo(dir: Vec3) {
        val dot = dir.y.coerceIn(-1f, 1f)
        if (dot < -0.9999f) {
            Matrix.rotateM(modelMatrix, 0, 180f, 1f, 0f, 0f)
        } else if (dot < 0.9999f) {
            val angleDeg = Math.toDegrees(acos(dot.toDouble())).toFloat()
            Matrix.rotateM(modelMatrix, 0, angleDeg, dir.z, 0f, -dir.x)
        }
    }

    private val pineTierY = floatArrayOf(0.55f, 1.08f, 1.56f)
    private val pineTierRad = floatArrayOf(0.76f, 0.60f, 0.42f)
    private val pineTierR = floatArrayOf(0.72f, 0.80f, 0.90f)
    private val pineTierG = floatArrayOf(0.84f, 0.92f, 1.00f)
    private val pineTierB = floatArrayOf(0.68f, 0.74f, 0.82f)

    private fun drawPineTree(su: SolidUniforms, pos: Vec3, scale: Float) {
        val cm = coneMesh ?: return
        su.bindWorldTex(textures.woodGrain, 1.4f, 0.68f)
        drawCylSegment(su, pos, pos + Vec3(0f, 0.65f * scale, 0f), 0.10f * scale, 0.46f, 0.30f, 0.18f, 0.95f)
        val fTex = if (texPlantsId != 0) texPlantsId else textures.parkGrass
        su.bindWorldTex(fTex, 0.78f, 0.86f)
        for (i in pineTierY.indices) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, pos.x, pos.y + pineTierY[i] * scale, pos.z)
            Matrix.scaleM(modelMatrix, 0, pineTierRad[i] * scale, 0.88f * scale, pineTierRad[i] * scale)
            drawSolidMesh(su, cm, pineTierR[i], pineTierG[i], pineTierB[i], 0.92f)
        }
    }

    private fun drawCloud(su: SolidUniforms, pos: Vec3, scale: Float) {
        drawEllipsoid(su, pos, 0.95f * scale, 0.42f * scale, 0.45f * scale, 0.96f, 0.97f, 0.99f, 1.0f)
        drawEllipsoid(su, pos + Vec3(-0.56f * scale, -0.06f * scale, 0.05f), 0.58f * scale, 0.34f * scale, 0.38f * scale, 0.94f, 0.96f, 0.98f, 1.0f)
        drawEllipsoid(su, pos + Vec3(0.58f * scale, -0.04f * scale, -0.04f), 0.62f * scale, 0.36f * scale, 0.38f * scale, 0.95f, 0.97f, 0.99f, 1.0f)
        drawEllipsoid(su, pos + Vec3(0.12f * scale, 0.24f * scale, 0.02f), 0.52f * scale, 0.32f * scale, 0.34f * scale, 0.98f, 0.99f, 1.00f, 1.0f)
    }

    private fun drawSolidMesh(su: SolidUniforms, mesh: GlMesh, r: Float, g: Float, b: Float, roughness: Float) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(su.uMVP, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(su.uModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(su.uColor, r, g, b)
        GLES30.glUniform1f(su.uRoughness, roughness)
        mesh.draw()
    }

    private fun getOrLoadRockPhotoTexture(resId: Int, maxDim: Int = 1024): Int {
        rockPhotoTexIds[resId]?.let { return it }
        val boundsOpts = BitmapFactory.Options().apply {
            inScaled = false
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeResource(context.resources, resId, boundsOpts)
        var sampleSize = 1
        val largest = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        while (largest / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inSampleSize = sampleSize
            inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
        }
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)

        val bmp = BitmapFactory.decodeResource(context.resources, resId, opts)
        if (bmp != null) {
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            if (!anisoChecked) {
                anisoChecked = true
                val exts = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: ""
                if (exts.contains("GL_EXT_texture_filter_anisotropic")) {
                    val buf = FloatArray(1)
                    GLES30.glGetFloatv(0x84FF /* GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT */, buf, 0)
                    maxAnisotropy = buf[0].coerceAtMost(8f)
                } else {
                    maxAnisotropy = 0f
                }
            }
            if (maxAnisotropy >= 2f) {
                GLES30.glTexParameterf(GLES30.GL_TEXTURE_2D, 0x84FE /* GL_TEXTURE_MAX_ANISOTROPY_EXT */, maxAnisotropy)
            }
            bmp.recycle()
        }
        rockPhotoTexIds[resId] = texId
        return texId
    }

    private fun initGripTexture(field: RockSurfaceField) {
        if (gripTexId == 0) {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            gripTexId = ids[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, gripTexId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        }
        val buf = ByteBuffer.allocateDirect(field.rgbaBytes.size).order(ByteOrder.nativeOrder())
        buf.put(field.rgbaBytes)
        buf.position(0)
        gripBuffer = buf

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, gripTexId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA,
            field.mapWidth, field.mapHeight, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf
        )
        field.markTextureUploaded()
    }

    private fun uploadGripTexture(field: RockSurfaceField) {
        val buf = gripBuffer ?: return
        if (buf.capacity() != field.rgbaBytes.size) {
            initGripTexture(field)
            return
        }
        buf.position(0)
        buf.put(field.rgbaBytes)
        buf.position(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, gripTexId)
        GLES30.glTexSubImage2D(
            GLES30.GL_TEXTURE_2D, 0, 0, 0,
            field.mapWidth, field.mapHeight,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf
        )
    }
}
