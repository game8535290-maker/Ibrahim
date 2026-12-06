package com.example.engine.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.model.OwnedCar
import com.example.data.model.VehicleCatalog
import com.example.data.model.VehicleSpec
import com.example.engine.math.Mat4Buffer
import com.example.engine.math.lerp
import com.example.engine.math.parseHexColor
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

class GarageRenderer(
    initialCar: OwnedCar
) : GLSurfaceView.Renderer {

    @Volatile var currentCar: OwnedCar = initialCar
        private set
    @Volatile var openDoors: Boolean = false
    @Volatile var openHood: Boolean = false
    @Volatile var openTrunk: Boolean = false
    @Volatile var autoRotate: Boolean = true

    @Volatile private var orbitYaw = 0.65f
    @Volatile private var orbitPitch = 0.24f
    @Volatile private var pendingRebuildModelId: String? = null

    private var mainProgram = 0
    private var floorMesh: GlMesh? = null
    private var carRig: CarRig? = null
    private var builtModelId: String = initialCar.modelId

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val viewProjMatrix = FloatArray(16)
    private val modelMat = Mat4Buffer()
    private val mvpMat = Mat4Buffer()

    private var lastNs = System.nanoTime()
    private var doorAnim = 0f
    private var hoodAnim = 0f
    private var trunkAnim = 0f

    fun updateCar(car: OwnedCar) {
        if (car.modelId != currentCar.modelId) {
            pendingRebuildModelId = car.modelId
        }
        currentCar = car
    }

    fun addOrbitDelta(dx: Float, dy: Float) {
        autoRotate = false
        orbitYaw -= dx * 0.009f
        orbitPitch = (orbitPitch + dy * 0.006f).coerceIn(0.08f, 0.85f)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        mainProgram = Shaders.compileProgram(Shaders.MAIN_VERTEX, Shaders.MAIN_FRAGMENT)

        // Polished reflective garage turntable floor
        val fb = MeshBuilder()
        fb.addBox(0f, -0.08f, 0f, 40f, 0.16f, 40f, 0.09f, 0.11f, 0.15f)
        fb.addCylinderY(0f, 0.01f, 0f, 4.1f, 4.1f, 0.08f, 36, 0.16f, 0.19f, 0.25f)
        fb.addCylinderY(0f, 0.02f, 0f, 4.25f, 4.25f, 0.04f, 36, 0.95f, 0.45f, 0.12f)
        floorMesh = fb.build()

        carRig = CarMeshFactory.buildCarRig(currentCar.spec())
        builtModelId = currentCar.modelId
        lastNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / max(height, 1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 48f, aspect, 0.2f, 120f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastNs = now

        val rebuild = pendingRebuildModelId
        if (rebuild != null && rebuild != builtModelId) {
            carRig?.release()
            carRig = CarMeshFactory.buildCarRig(VehicleCatalog.byId(rebuild))
            builtModelId = rebuild
            pendingRebuildModelId = null
        }

        if (autoRotate) {
            orbitYaw += dt * 0.42f
        }
        doorAnim = lerp(doorAnim, if (openDoors) 1f else 0f, dt * 6f)
        hoodAnim = lerp(hoodAnim, if (openHood) 1f else 0f, dt * 6f)
        trunkAnim = lerp(trunkAnim, if (openTrunk) 1f else 0f, dt * 6f)

        GLES30.glClearColor(0.05f, 0.07f, 0.11f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val spec: VehicleSpec = currentCar.spec()
        val dist = max(spec.lengthMeters * 1.42f, 5.8f)
        val camX = sin(orbitYaw) * cos(orbitPitch) * dist
        val camY = 0.85f + sin(orbitPitch) * dist
        val camZ = cos(orbitYaw) * cos(orbitPitch) * dist

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, 0f, 0.72f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES30.glUseProgram(mainProgram)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uCameraPos"), camX, camY, camZ)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uSunDir"), 0.45f, 0.85f, 0.35f)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uSunColor"), 1.0f, 0.96f, 0.90f)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uAmbientSky"), 0.35f, 0.44f, 0.58f)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uAmbientGround"), 0.12f, 0.13f, 0.16f)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uFogColor"), 0.05f, 0.07f, 0.11f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uFogDensity"), 0.015f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uRainWetness"), 0.35f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uHeadlightOn"), 0f)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uShadowPos"), 0f, 0f, 0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uShadowRadius"), spec.lengthMeters * 0.62f)

        val neonRgb = if (currentCar.neonColor == "NONE") floatArrayOf(0f, 0f, 0f) else parseHexColor(currentCar.neonColor)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uNeonPos"), 0f, 0.08f, 0f)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uNeonColor"), neonRgb[0], neonRgb[1], neonRgb[2])

        modelMat.setIdentity()
        floorMesh?.let { drawMesh(it, modelMat, 0f, 0.25f, 0.22f, 0f, 0) }

        val rig = carRig ?: return
        val paint = parseHexColor(currentCar.paintColor)
        val patternMode = if (spec.isTruckArt) 4 else 0

        modelMat.setIdentity().translate(0f, 0.08f, 0f)
        drawMesh(rig.bodyMesh, modelMat, 1f, 0.78f, 0.12f, 0f, patternMode, paint)
        drawMesh(rig.trimMesh, modelMat, 0f, 0.40f, 0.38f, 0f, 0)
        val tintRgb = when (currentCar.windowTint) {
            0 -> floatArrayOf(0.28f, 0.42f, 0.56f) // Clear factory
            1 -> floatArrayOf(0.11f, 0.16f, 0.22f) // Smoke 35%
            2 -> floatArrayOf(0.03f, 0.04f, 0.06f) // Limo Dark
            else -> floatArrayOf(0.32f, 0.28f, 0.14f) // VIP Gold Mirror
        }
        drawMesh(rig.glassMesh, modelMat, 1f, if (currentCar.windowTint == 3) 0.96f else 0.90f, 0.05f, 0f, 0, tintRgb)
        drawMesh(rig.headlightMesh, modelMat, 0f, 0f, 0.1f, 1.35f, 0)
        drawMesh(rig.brakeLightMesh, modelMat, 0f, 0f, 0.1f, 0.95f, 0)
        rig.spoilerMeshes.getOrNull(currentCar.spoilerStyle)?.let { drawMesh(it, modelMat, 0f, 0.45f, 0.25f, 0f, 0) }
        rig.bodyKitMeshes.getOrNull(currentCar.bodyKit)?.let { drawMesh(it, modelMat, 0f, 0.35f, 0.30f, 0f, 0) }

        val wHalf = spec.widthMeters * 0.46f
        val lHalf = spec.lengthMeters * 0.44f
        modelMat.setIdentity().translate(-wHalf, 0.08f + spec.suspensionHeight + 0.44f, 0.45f).rotateYDeg(-doorAnim * 55f)
        drawMesh(rig.leftDoorMesh, modelMat, 1f, 0.72f, 0.15f, 0f, 0, paint)
        modelMat.setIdentity().translate(wHalf, 0.08f + spec.suspensionHeight + 0.44f, 0.45f).rotateYDeg(doorAnim * 55f)
        drawMesh(rig.rightDoorMesh, modelMat, 1f, 0.72f, 0.15f, 0f, 0, paint)
        modelMat.setIdentity().translate(0f, 0.08f + spec.suspensionHeight + 0.62f, lHalf * 0.45f).rotateXDeg(-hoodAnim * 42f)
        drawMesh(rig.hoodMesh, modelMat, 1f, 0.72f, 0.15f, 0f, 0, paint)
        modelMat.setIdentity().translate(0f, 0.08f + spec.suspensionHeight + 0.62f, -lHalf * 0.45f).rotateXDeg(trunkAnim * 48f)
        drawMesh(rig.trunkMesh, modelMat, 1f, 0.72f, 0.15f, 0f, 0, paint)

        val wheelMesh = rig.wheelMeshes[currentCar.rimStyle.coerceIn(0, 4)]
        val wx = spec.widthMeters * 0.48f
        val wzF = spec.lengthMeters * 0.31f
        val wzR = -spec.lengthMeters * 0.31f
        val wy = 0.08f + if (spec.category.name in listOf("SUV", "PICKUP", "PAKISTANI_TRUCK")) 0.42f else 0.34f
        for ((px, pz) in listOf(-wx to wzF, wx to wzF, -wx to wzR, wx to wzR)) {
            modelMat.setIdentity().translate(px, wy, pz)
            drawMesh(wheelMesh, modelMat, 0f, 0.55f, 0.25f, 0f, 0)
        }
    }

    private fun drawMesh(
        mesh: GlMesh,
        model: Mat4Buffer,
        useTint: Float,
        metallic: Float,
        roughness: Float,
        emissive: Float,
        patternMode: Int,
        tintRgb: FloatArray = floatArrayOf(1f, 1f, 1f)
    ) {
        mvpMat.multiplyFrom(viewProjMatrix, model.data)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(mainProgram, "uMvpMatrix"), 1, false, mvpMat.data, 0)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(mainProgram, "uModelMatrix"), 1, false, model.data, 0)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uTintColor"), tintRgb[0], tintRgb[1], tintRgb[2])
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uUseTint"), useTint)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uMetallic"), metallic)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uRoughness"), roughness)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uEmissive"), emissive)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(mainProgram, "uPatternMode"), patternMode)
        mesh.draw()
    }
}
