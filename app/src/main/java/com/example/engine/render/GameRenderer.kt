package com.example.engine.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.model.CameraMode
import com.example.data.model.ControlMode
import com.example.data.model.GameMode
import com.example.data.model.GraphicsQuality
import com.example.data.model.OwnedCar
import com.example.data.model.TransmissionMode
import com.example.data.model.VehicleCatalog
import com.example.data.model.VehicleSpec
import com.example.data.model.WeatherType
import com.example.engine.audio.SoundEngine
import com.example.engine.math.Mat4Buffer
import com.example.engine.math.Vec3
import com.example.engine.math.forwardVecFromYaw
import com.example.engine.math.lerp
import com.example.engine.math.parseHexColor
import com.example.engine.physics.DriverInput
import com.example.engine.physics.VehiclePhysicsEngine
import com.example.engine.physics.VehicleState
import com.example.engine.traffic.TrafficSystem
import com.example.engine.traffic.TrafficVehicleType
import com.example.engine.world.MissionCheckpoint
import com.example.engine.world.OpenWorldMap
import com.example.engine.world.SignalPhase
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

data class MinimapBlip(val x: Float, val z: Float, val isTarget: Boolean = false)

data class HudSnapshot(
    val speedKmh: Int = 0,
    val rpm: Float = 850f,
    val gearLabel: String = "1",
    val fuel: Float = 1f,
    val engineHealth: Float = 1f,
    val playerX: Float = 0f,
    val playerZ: Float = 0f,
    val playerYawRad: Float = 0f,
    val cameraMode: CameraMode = CameraMode.THIRD_PERSON,
    val weather: WeatherType = WeatherType.SUNNY,
    val timeOfDayHours: Float = 14.5f,
    val headlightsOn: Boolean = true,
    val leftIndicatorOn: Boolean = false,
    val rightIndicatorOn: Boolean = false,
    val engineRunning: Boolean = true,
    val doorsOpen: Boolean = false,
    val hoodOpen: Boolean = false,
    val trunkOpen: Boolean = false,
    val absActive: Boolean = false,
    val tcsActive: Boolean = false,
    val nearServiceName: String? = null,
    val nearPetrolStation: Boolean = false,
    val activeCheckpointIndex: Int = 0,
    val totalCheckpoints: Int = 0,
    val activeCheckpointLabel: String? = null,
    val nextCheckpointX: Float? = null,
    val nextCheckpointZ: Float? = null,
    val missionElapsedSec: Float = 0f,
    val missionCompleted: Boolean = false,
    val missionRewardCredits: Int = 0,
    val missionStars: Int = 0,
    val trafficBlips: List<MinimapBlip> = emptyList(),
    val odometerKm: Float = 0f,
    val driftScore: Int = 0,
    val zoneName: String = "Downtown Apex"
)

class GameRenderer(
    private val initialCar: OwnedCar,
    private val initialMode: GameMode,
    private val initialQuality: GraphicsQuality,
    private val transmissionMode: TransmissionMode,
    private val absEnabled: Boolean,
    private val tcsEnabled: Boolean,
    private val soundEngine: SoundEngine,
    private val onHudUpdate: (HudSnapshot) -> Unit,
    private val onMissionFinished: (mode: GameMode, elapsedSec: Float, stars: Int, rewardCredits: Int, damage: Float, fuel: Float, odometerKm: Float) -> Unit
) : GLSurfaceView.Renderer {

    @Volatile var isPaused: Boolean = false
    @Volatile var weather: WeatherType = WeatherType.SUNNY
    @Volatile var timeOfDayHours: Float = 14.5f
    @Volatile var cameraMode: CameraMode = CameraMode.THIRD_PERSON
    @Volatile var graphicsQuality: GraphicsQuality = initialQuality

    private var activeCar: OwnedCar = initialCar
    private var spec: VehicleSpec = initialCar.spec()
    private val physics = VehiclePhysicsEngine()
    private val traffic = TrafficSystem()
    private val state = VehicleState().apply {
        val (startPos, startYaw) = OpenWorldMap.startPoseFor(initialMode)
        pos = startPos
        yawRad = startYaw
        damage = initialCar.damage.toFloat().coerceIn(0f, 1f)
        fuel = initialCar.fuel.toFloat().coerceIn(0.05f, 1f)
        odometerKm = initialCar.odometerKm.toFloat()
    }

    private val inputRef = AtomicReference(DriverInput())
    @Volatile private var freeOrbitYaw = 0.45f
    @Volatile private var freeOrbitPitch = 0.25f

    private var checkpoints: List<MissionCheckpoint> = OpenWorldMap.missionCheckpointsFor(initialMode)
    private var currentCpIndex = 0
    private var missionElapsedSec = 0f
    private var missionFinished = false
    private var driftPoints = 0f

    // OpenGL handles
    private var mainProgram = 0
    private var waterProgram = 0
    private var particleProgram = 0

    private var worldMeshes: WorldMeshes? = null
    private var playerCarRig: CarRig? = null
    private var trafficSedanRig: CarRig? = null
    private var trafficTruckRig: CarRig? = null
    private var pedestrianMesh: GlMesh? = null

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val viewProjMatrix = FloatArray(16)
    private val modelMat = Mat4Buffer()
    private val mvpMat = Mat4Buffer()

    // Smooth camera state
    private var camPos = Vec3(-60f, 6f, 130f)
    private var camTarget = Vec3(-60f, 1.5f, 115f)
    private var lastFrameNs = System.nanoTime()
    private var simWorldSec = 0f
    private var lastHudEmitMs = 0L
    private var lightningFlash = 0f

    // Weather particles buffer
    private val maxRainParticles = 240
    private val rainPositions = Array(maxRainParticles) { Vec3() }
    private var rainBuffer: FloatBuffer = ByteBuffer.allocateDirect(maxRainParticles * 8 * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()

    // Drift tire smoke & exhaust flame particles
    private class FxParticle(
        var active: Boolean = false,
        var x: Float = 0f,
        var y: Float = 0f,
        var z: Float = 0f,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var vz: Float = 0f,
        var r: Float = 0.85f,
        var g: Float = 0.85f,
        var b: Float = 0.88f,
        var alpha: Float = 0.6f,
        var size: Float = 10f,
        var age: Float = 0f,
        var maxLife: Float = 1.0f,
        var growRate: Float = 14f
    )

    private val maxFxParticles = 96
    private val fxParticles = Array(maxFxParticles) { FxParticle() }
    private var fxCursor = 0
    private var fxBuffer: FloatBuffer = ByteBuffer.allocateDirect(maxFxParticles * 8 * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var lastSimGear = 1
    private var missionStarsEarned = 0
    private val rng = Random(101)

    // Hinge animation values (0..1)
    private var doorAnim = 0f
    private var hoodAnim = 0f
    private var trunkAnim = 0f

    init {
        soundEngine.basePitchHz = spec.enginePitchBaseHz
        soundEngine.isElectric = spec.isElectric
        soundEngine.isTruck = spec.isTruckArt
        traffic.reset(isRacingMode = (initialMode == GameMode.RACING))
    }

    fun setInput(input: DriverInput) {
        inputRef.set(input)
    }

    fun addOrbitDelta(dx: Float, dy: Float) {
        freeOrbitYaw += dx * 0.008f
        freeOrbitPitch = (freeOrbitPitch + dy * 0.006f).coerceIn(0.05f, 1.1f)
    }

    fun shiftUp() {
        if (state.gear < 6) {
            state.gear += 1
            soundEngine.triggerGearShift()
        }
    }

    fun shiftDown() {
        if (state.gear > -1) {
            state.gear -= 1
            soundEngine.triggerGearShift()
        }
    }

    fun toggleEngine() {
        state.engineRunning = !state.engineRunning
        if (state.engineRunning) soundEngine.triggerStarter()
    }

    fun toggleHeadlights() { state.headlightsOn = !state.headlightsOn }
    fun toggleLeftIndicator() { state.leftIndicatorOn = !state.leftIndicatorOn; if (state.leftIndicatorOn) state.rightIndicatorOn = false }
    fun toggleRightIndicator() { state.rightIndicatorOn = !state.rightIndicatorOn; if (state.rightIndicatorOn) state.leftIndicatorOn = false }
    fun toggleDoors() { state.doorsOpen = !state.doorsOpen }
    fun toggleHood() { state.hoodOpen = !state.hoodOpen }
    fun toggleTrunk() { state.trunkOpen = !state.trunkOpen }

    fun cycleCamera() {
        val all = CameraMode.entries
        cameraMode = all[(cameraMode.ordinal + 1) % all.size]
    }

    fun cycleWeather() {
        val all = WeatherType.entries
        weather = all[(weather.ordinal + 1) % all.size]
    }

    fun advanceTimeOfDay(hoursDelta: Float) {
        timeOfDayHours = (timeOfDayHours + hoursDelta + 24f) % 24f
    }

    fun refuelAndRepairInstant() {
        state.fuel = 1f
        state.damage = 0f
    }

    fun currentTelemetry(): Triple<Float, Float, Float> =
        Triple(state.damage, state.fuel, state.odometerKm)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        mainProgram = Shaders.compileProgram(Shaders.MAIN_VERTEX, Shaders.MAIN_FRAGMENT)
        waterProgram = Shaders.compileProgram(Shaders.WATER_VERTEX, Shaders.WATER_FRAGMENT)
        particleProgram = Shaders.compileProgram(Shaders.PARTICLE_VERTEX, Shaders.PARTICLE_FRAGMENT)

        worldMeshes = WorldMeshFactory.buildWorld()
        playerCarRig = CarMeshFactory.buildCarRig(spec)
        trafficSedanRig = CarMeshFactory.buildCarRig(VehicleCatalog.byId("luxury_sedan"))
        trafficTruckRig = CarMeshFactory.buildCarRig(VehicleCatalog.byId("pak_bedford"))
        pedestrianMesh = MeshBuilder().apply {
            addBox(0f, 0.85f, 0f, 0.42f, 0.72f, 0.28f, 1f, 1f, 1f)
            addBox(0f, 1.40f, 0f, 0.26f, 0.28f, 0.26f, 0.88f, 0.70f, 0.56f)
            addBox(-0.11f, 0.28f, 0f, 0.16f, 0.56f, 0.18f, 0.16f, 0.20f, 0.30f)
            addBox(0.11f, 0.28f, 0f, 0.16f, 0.56f, 0.18f, 0.16f, 0.20f, 0.30f)
        }.build()

        for (i in 0 until maxRainParticles) {
            rainPositions[i] = Vec3(
                (rng.nextFloat() - 0.5f) * 34f,
                rng.nextFloat() * 18f,
                (rng.nextFloat() - 0.5f) * 34f
            )
        }
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / max(height, 1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 58f, aspect, 0.2f, graphicsQuality.drawDistance)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = nowNs

        if (!isPaused) {
            stepSimulation(dt)
        }

        renderFrame()
    }

    private fun stepSimulation(dt: Float) {
        simWorldSec += dt
        // Gentle automatic day/night progression (1 full day = ~12 min)
        timeOfDayHours = (timeOfDayHours + dt * 0.032f) % 24f

        val rainWetness = when (weather) {
            WeatherType.RAIN -> 0.85f
            WeatherType.THUNDERSTORM -> 1.0f
            else -> 0f
        }
        if (weather == WeatherType.THUNDERSTORM && rng.nextFloat() < 0.0045f) {
            lightningFlash = 1.0f
        }
        lightningFlash = (lightningFlash - dt * 3.5f).coerceAtLeast(0f)

        val input = inputRef.get()
        physics.step(
            dt = dt,
            state = state,
            input = input,
            car = activeCar,
            spec = spec,
            transmissionMode = transmissionMode,
            absEnabled = absEnabled,
            tcsEnabled = tcsEnabled,
            rainWetness = rainWetness
        )

        traffic.update(dt, simWorldSec, state, spec.widthMeters * 0.55f)

        if (state.lastCollisionImpulse > 2f) {
            soundEngine.triggerCollision(state.lastCollisionImpulse)
        }

        // Update SoundEngine telemetry
        soundEngine.rpm = state.rpm
        soundEngine.speedKmh = state.speedKmh
        soundEngine.throttle = input.throttle
        soundEngine.braking = input.brake
        soundEngine.driftIntensity = state.driftIntensity
        soundEngine.rainIntensity = rainWetness
        soundEngine.hornActive = input.hornPressed || traffic.activeHonkEvent
        soundEngine.engineRunning = state.engineRunning

        // Accumulate drift score
        if (state.driftIntensity > 0.15f) {
            driftPoints += state.driftIntensity * state.speedKmh * dt * 0.6f
        }

        // Spawn tire drift smoke & exhaust flame/boost particles
        val fwd = forwardVecFromYaw(state.yawRad)
        val right = Vec3(cos(state.yawRad), 0f, -sin(state.yawRad))
        if (state.driftIntensity > 0.15f && state.speedKmh > 12f) {
            val rearCenter = state.pos - fwd * (spec.lengthMeters * 0.31f)
            val halfW = spec.widthMeters * 0.45f
            for (side in listOf(-1f, 1f)) {
                val wx = rearCenter.x + right.x * halfW * side + (rng.nextFloat() - 0.5f) * 0.25f
                val wy = state.pos.y + 0.18f
                val wz = rearCenter.z + right.z * halfW * side + (rng.nextFloat() - 0.5f) * 0.25f
                spawnFxParticle(
                    x = wx, y = wy, z = wz,
                    vx = (rng.nextFloat() - 0.5f) * 1.4f,
                    vy = 0.9f + rng.nextFloat() * 0.9f,
                    vz = (rng.nextFloat() - 0.5f) * 1.4f,
                    r = 0.88f, g = 0.90f, b = 0.94f,
                    alpha = (0.35f + state.driftIntensity * 0.35f).coerceAtMost(0.75f),
                    size = 11f + state.driftIntensity * 8f,
                    maxLife = 0.85f + rng.nextFloat() * 0.4f,
                    growRate = 18f
                )
            }
        }
        val gearChanged = state.gear != lastSimGear
        lastSimGear = state.gear
        if (!spec.isElectric && state.engineRunning && ((input.throttle > 0.7f && state.rpm > 5200f) || (gearChanged && state.rpm > 3600f))) {
            val tailBase = state.pos - fwd * (spec.lengthMeters * 0.50f)
            val pipeOffset = spec.widthMeters * 0.28f
            val isFlame = gearChanged || state.rpm > 6200f
            for (side in listOf(-1f, 1f)) {
                val ex = tailBase.x + right.x * pipeOffset * side
                val ey = state.pos.y + spec.suspensionHeight + 0.16f
                val ez = tailBase.z + right.z * pipeOffset * side
                spawnFxParticle(
                    x = ex, y = ey, z = ez,
                    vx = -fwd.x * 5.5f + (rng.nextFloat() - 0.5f) * 0.8f,
                    vy = 0.4f + rng.nextFloat() * 0.5f,
                    vz = -fwd.z * 5.5f + (rng.nextFloat() - 0.5f) * 0.8f,
                    r = if (isFlame) 1.0f else 0.72f,
                    g = if (isFlame) (0.45f + rng.nextFloat() * 0.35f) else 0.75f,
                    b = if (isFlame) 0.14f else 0.82f,
                    alpha = if (isFlame) 0.88f else 0.42f,
                    size = if (isFlame) 9.5f else 6.5f,
                    maxLife = if (isFlame) 0.24f else 0.45f,
                    growRate = if (isFlame) -8f else 9f
                )
            }
        }
        for (p in fxParticles) {
            if (!p.active) continue
            p.age += dt
            if (p.age >= p.maxLife) {
                p.active = false
            } else {
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.z += p.vz * dt
                p.size = (p.size + p.growRate * dt).coerceAtLeast(2f)
            }
        }

        // Door/Hood/Trunk smooth animations
        doorAnim = lerp(doorAnim, if (state.doorsOpen) 1f else 0f, dt * 6f)
        hoodAnim = lerp(hoodAnim, if (state.hoodOpen) 1f else 0f, dt * 6f)
        trunkAnim = lerp(trunkAnim, if (state.trunkOpen) 1f else 0f, dt * 6f)

        // Check service zones (Petrol Station auto-refuel & repair when slowed)
        var nearZoneName: String? = null
        var nearPetrol = false
        for (zone in OpenWorldMap.serviceZones) {
            if (state.pos.xzDistTo(Vec3(zone.x, 0f, zone.z)) <= zone.radius) {
                nearZoneName = zone.name
                nearPetrol = zone.isPetrolStation
                if (zone.isPetrolStation && state.speedKmh < 12f) {
                    state.fuel = (state.fuel + dt * 0.32f).coerceAtMost(1f)
                    state.damage = (state.damage - dt * 0.25f).coerceAtLeast(0f)
                }
            }
        }

        // Checkpoints & Missions (including 75s VIP Drift Challenge)
        if (!missionFinished) {
            if (initialMode == GameMode.DRIFT_CHALLENGE) {
                missionElapsedSec += dt
                if (missionElapsedSec >= 75f) {
                    missionFinished = true
                    missionStarsEarned = when {
                        driftPoints >= 3500f -> 3
                        driftPoints >= 1800f -> 2
                        else -> 1
                    }
                    val reward = (initialMode.rewardCredits * (0.6f + missionStarsEarned * 0.25f)).toInt()
                    onMissionFinished(initialMode, missionElapsedSec, missionStarsEarned, reward, state.damage, state.fuel, state.odometerKm)
                }
            } else if (checkpoints.isNotEmpty()) {
                missionElapsedSec += dt
                val cp = checkpoints[currentCpIndex]
                val dist = state.pos.xzDistTo(Vec3(cp.x, 0f, cp.z))
                val clearRequired = if (initialMode == GameMode.PARKING) state.speedKmh < 6f else true
                if (dist <= cp.radius && clearRequired) {
                    if (currentCpIndex < checkpoints.lastIndex) {
                        currentCpIndex++
                    } else {
                        missionFinished = true
                        val target = initialMode.targetTimeSec
                        missionStarsEarned = when {
                            target <= 0f || missionElapsedSec <= target * 0.9f -> 3
                            missionElapsedSec <= target * 1.25f -> 2
                            else -> 1
                        }
                        val reward = (initialMode.rewardCredits * (0.6f + missionStarsEarned * 0.25f)).toInt()
                        onMissionFinished(initialMode, missionElapsedSec, missionStarsEarned, reward, state.damage, state.fuel, state.odometerKm)
                    }
                }
            }
        }

        // Rain particle simulation around player
        if (rainWetness > 0f) {
            val count = graphicsQuality.particleCount
            for (i in 0 until count) {
                var p = rainPositions[i]
                p = Vec3(p.x, p.y - 24f * dt, p.z)
                if (p.y < -1f) {
                    p = Vec3(
                        state.pos.x + (rng.nextFloat() - 0.5f) * 34f,
                        state.pos.y + 14f + rng.nextFloat() * 5f,
                        state.pos.z + (rng.nextFloat() - 0.5f) * 34f
                    )
                }
                rainPositions[i] = p
            }
        }

        // Emit HUD snapshot at ~25Hz
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastHudEmitMs >= 40L) {
            lastHudEmitMs = nowMs
            val activeCp = checkpoints.getOrNull(currentCpIndex)
            val gearStr = when (state.gear) {
                -1 -> "R"
                0 -> "N"
                else -> state.gear.toString()
            }
            val zoneTitle = when {
                OpenWorldMap.isInsideTunnel(state.pos.x, state.pos.z) -> "North Mountain Tunnel"
                state.pos.z in 195f..305f -> "Apex River Bridge"
                state.pos.z > 305f -> "Countryside Village & Farms"
                abs(state.pos.x) > 225f -> "Coastal Expressway & Hills"
                else -> "Downtown Apex City"
            }
            val blips = traffic.agents.take(24).map { MinimapBlip(it.pos.x, it.pos.z, false) }
            onHudUpdate(
                HudSnapshot(
                    speedKmh = state.speedKmh.toInt(),
                    rpm = state.rpm,
                    gearLabel = gearStr,
                    fuel = state.fuel,
                    engineHealth = (1f - state.damage).coerceIn(0f, 1f),
                    playerX = state.pos.x,
                    playerZ = state.pos.z,
                    playerYawRad = state.yawRad,
                    cameraMode = cameraMode,
                    weather = weather,
                    timeOfDayHours = timeOfDayHours,
                    headlightsOn = state.headlightsOn,
                    leftIndicatorOn = state.leftIndicatorOn,
                    rightIndicatorOn = state.rightIndicatorOn,
                    engineRunning = state.engineRunning,
                    doorsOpen = state.doorsOpen,
                    hoodOpen = state.hoodOpen,
                    trunkOpen = state.trunkOpen,
                    absActive = state.absActive,
                    tcsActive = state.tcsActive,
                    nearServiceName = nearZoneName,
                    nearPetrolStation = nearPetrol,
                    activeCheckpointIndex = currentCpIndex,
                    totalCheckpoints = checkpoints.size,
                    activeCheckpointLabel = activeCp?.label,
                    nextCheckpointX = activeCp?.x,
                    nextCheckpointZ = activeCp?.z,
                    missionElapsedSec = missionElapsedSec,
                    missionCompleted = missionFinished,
                    missionRewardCredits = initialMode.rewardCredits,
                    missionStars = if (missionFinished) missionStarsEarned else 0,
                    trafficBlips = blips,
                    odometerKm = state.odometerKm,
                    driftScore = driftPoints.toInt(),
                    zoneName = zoneTitle
                )
            )
        }
    }

    private fun computeLighting(): LightingParams {
        val angle = ((timeOfDayHours - 6f) / 24f) * 2f * PI.toFloat()
        val sunY = sin(angle)
        val sunX = cos(angle) * 0.7f
        val sunZ = 0.45f
        val dayFactor = ((sunY + 0.12f) / 0.65f).coerceIn(0f, 1f)
        val golden = (1f - abs(sunY) * 3.5f).coerceIn(0f, 1f)

        val weatherDark = when (weather) {
            WeatherType.SUNNY -> 1.0f
            WeatherType.CLOUDY -> 0.74f
            WeatherType.FOG -> 0.68f
            WeatherType.RAIN -> 0.56f
            WeatherType.THUNDERSTORM -> 0.42f
        }

        val skyR = lerp(0.04f, lerp(0.45f, 0.85f, golden), dayFactor) * weatherDark + lightningFlash * 0.6f
        val skyG = lerp(0.06f, lerp(0.68f, 0.54f, golden), dayFactor) * weatherDark + lightningFlash * 0.65f
        val skyB = lerp(0.14f, lerp(0.96f, 0.44f, golden), dayFactor) * weatherDark + lightningFlash * 0.8f

        val sunR = lerp(0.18f, lerp(1.0f, 1.0f, golden), dayFactor) * weatherDark + lightningFlash
        val sunG = lerp(0.22f, lerp(0.95f, 0.65f, golden), dayFactor) * weatherDark + lightningFlash
        val sunB = lerp(0.38f, lerp(0.88f, 0.42f, golden), dayFactor) * weatherDark + lightningFlash

        val fogDensity = when (weather) {
            WeatherType.SUNNY -> 0.0022f
            WeatherType.CLOUDY -> 0.0036f
            WeatherType.FOG -> 0.0155f
            WeatherType.RAIN -> 0.0068f
            WeatherType.THUNDERSTORM -> 0.0092f
        }

        val inTunnel = OpenWorldMap.isInsideTunnel(state.pos.x, state.pos.z)
        return LightingParams(
            sunDir = if (sunY > 0.05f) Vec3(sunX, sunY, sunZ).normalized() else Vec3(-sunX, 0.35f, -sunZ).normalized(),
            sunColor = Vec3(sunR, sunG, sunB) * (if (inTunnel) 0.25f else 1f),
            skyColor = Vec3(skyR, skyG, skyB),
            ambientSky = Vec3(skyR * 0.65f + 0.12f, skyG * 0.65f + 0.14f, skyB * 0.72f + 0.18f),
            ambientGround = Vec3(0.10f, 0.11f, 0.13f),
            fogColor = Vec3(skyR * 0.9f, skyG * 0.9f, skyB * 0.95f),
            fogDensity = fogDensity,
            rainWetness = when (weather) {
                WeatherType.RAIN -> 0.85f
                WeatherType.THUNDERSTORM -> 1.0f
                else -> 0f
            },
            isNight = dayFactor < 0.35f || inTunnel
        )
    }

    private data class LightingParams(
        val sunDir: Vec3,
        val sunColor: Vec3,
        val skyColor: Vec3,
        val ambientSky: Vec3,
        val ambientGround: Vec3,
        val fogColor: Vec3,
        val fogDensity: Float,
        val rainWetness: Float,
        val isNight: Boolean
    )

    private fun updateCamera() {
        val fwd = forwardVecFromYaw(state.yawRad)
        val right = Vec3(cos(state.yawRad), 0f, -sin(state.yawRad))
        val carY = state.pos.y

        when (cameraMode) {
            CameraMode.THIRD_PERSON -> {
                val dist = spec.lengthMeters * 1.45f + 1.2f
                val desiredPos = Vec3(
                    state.pos.x - fwd.x * dist,
                    carY + spec.heightMeters + 1.55f,
                    state.pos.z - fwd.z * dist
                )
                val desiredTarget = Vec3(state.pos.x + fwd.x * 4.5f, carY + 1.15f, state.pos.z + fwd.z * 4.5f)
                camPos = Vec3(lerp(camPos.x, desiredPos.x, 0.16f), lerp(camPos.y, desiredPos.y, 0.16f), lerp(camPos.z, desiredPos.z, 0.16f))
                camTarget = Vec3(lerp(camTarget.x, desiredTarget.x, 0.25f), lerp(camTarget.y, desiredTarget.y, 0.25f), lerp(camTarget.z, desiredTarget.z, 0.25f))
            }
            CameraMode.COCKPIT -> {
                val seatY = carY + spec.suspensionHeight + spec.heightMeters * 0.56f
                camPos = state.pos - right * 0.34f + Vec3(0f, seatY - carY, 0f) - fwd * 0.10f
                camTarget = camPos + fwd * 18f + Vec3(0f, -0.35f, 0f)
            }
            CameraMode.FIRST_PERSON -> {
                val eyeY = carY + spec.suspensionHeight + spec.heightMeters * 0.64f
                camPos = state.pos - right * 0.32f + Vec3(0f, eyeY - carY, 0f) + fwd * 0.28f
                camTarget = camPos + fwd * 22f + Vec3(0f, -0.25f, 0f)
            }
            CameraMode.BUMPER -> {
                camPos = state.pos + fwd * (spec.lengthMeters * 0.52f) + Vec3(0f, spec.suspensionHeight + 0.42f, 0f)
                camTarget = camPos + fwd * 24f
            }
            CameraMode.CINEMATIC -> {
                val sweep = simWorldSec * 0.42f
                val dist = 8.5f
                camPos = Vec3(state.pos.x + sin(sweep) * dist, carY + 3.2f, state.pos.z + cos(sweep) * dist)
                camTarget = state.pos + Vec3(0f, 1.0f, 0f)
            }
            CameraMode.FREE_ORBIT -> {
                val dist = 7.8f
                val cx = state.pos.x + sin(freeOrbitYaw) * cos(freeOrbitPitch) * dist
                val cy = carY + 1.4f + sin(freeOrbitPitch) * dist
                val cz = state.pos.z + cos(freeOrbitYaw) * cos(freeOrbitPitch) * dist
                camPos = Vec3(cx, cy, cz)
                camTarget = state.pos + Vec3(0f, 0.9f, 0f)
            }
        }
        Matrix.setLookAtM(viewMatrix, 0, camPos.x, camPos.y, camPos.z, camTarget.x, camTarget.y, camTarget.z, 0f, 1f, 0f)
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)
    }

    private fun renderFrame() {
        val light = computeLighting()
        GLES30.glClearColor(light.skyColor.x, light.skyColor.y, light.skyColor.z, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        updateCamera()
        val world = worldMeshes ?: return

        GLES30.glUseProgram(mainProgram)
        bindCommonUniforms(light)

        // Draw World Geometry
        modelMat.setIdentity()
        drawMesh(world.terrainMesh, modelMat, useTint = 0f, metallic = 0f, roughness = 0.9f, emissive = 0f, patternMode = 3)
        drawMesh(world.roadMesh, modelMat, useTint = 0f, metallic = 0.08f, roughness = 0.72f, emissive = 0f, patternMode = 1)
        drawMesh(world.markingsMesh, modelMat, useTint = 0f, metallic = 0f, roughness = 0.7f, emissive = 0.05f, patternMode = 0)
        drawMesh(world.sidewalkMesh, modelMat, useTint = 0f, metallic = 0f, roughness = 0.85f, emissive = 0f, patternMode = 0)
        drawMesh(world.buildingsMesh, modelMat, useTint = 0f, metallic = 0.25f, roughness = 0.35f, emissive = 0f, patternMode = 2)
        drawMesh(world.propsSolidMesh, modelMat, useTint = 0f, metallic = 0.15f, roughness = 0.65f, emissive = 0f, patternMode = 0)
        drawMesh(world.foliageMesh, modelMat, useTint = 0f, metallic = 0f, roughness = 0.85f, emissive = 0f, patternMode = 0)
        drawMesh(world.streetLampBulbMesh, modelMat, useTint = 0f, metallic = 0f, roughness = 0.2f, emissive = if (light.isNight) 1.35f else 0.15f, patternMode = 0)

        // Draw Traffic Lights with live Red/Amber/Green signals
        for (sig in OpenWorldMap.trafficSignals) {
            modelMat.setIdentity().translate(sig.x + 9.2f, 0f, sig.z + 9.2f)
            drawMesh(world.signalBoxMesh, modelMat, 0f, 0.2f, 0.5f, 0f, 0)
            val nsPhase = sig.phaseNS(simWorldSec)
            val (sr, sg, sb) = when (nsPhase) {
                SignalPhase.GREEN -> Triple(0.1f, 0.95f, 0.25f)
                SignalPhase.AMBER -> Triple(1.0f, 0.72f, 0.08f)
                SignalPhase.RED -> Triple(0.98f, 0.12f, 0.12f)
            }
            val bulbY = when (nsPhase) {
                SignalPhase.RED -> 5.0f
                SignalPhase.AMBER -> 4.6f
                SignalPhase.GREEN -> 4.2f
            }
            modelMat.setIdentity().translate(sig.x + 9.2f, bulbY, sig.z + 8.85f)
            drawMesh(world.sphereUnitMesh, modelMat, 1f, 0f, 0.2f, 1.4f, 0, floatArrayOf(sr, sg, sb))
        }

        // Draw Mission Checkpoints
        if (!missionFinished && currentCpIndex < checkpoints.size) {
            val cp = checkpoints[currentCpIndex]
            val cy = OpenWorldMap.terrainHeightAt(cp.x, cp.z)
            modelMat.setIdentity().translate(cp.x, cy, cp.z).rotateYDeg((simWorldSec * 40f) % 360f)
            drawMesh(world.checkpointRingMesh, modelMat, 0f, 0.4f, 0.2f, 0.85f, 0)
        }

        // Draw AI Traffic Vehicles
        val sedanRig = trafficSedanRig
        val truckRig = trafficTruckRig
        if (sedanRig != null && truckRig != null) {
            for (agent in traffic.agents) {
                val rig = if (agent.type in listOf(TrafficVehicleType.BUS, TrafficVehicleType.TRUCK, TrafficVehicleType.AMBULANCE)) truckRig else sedanRig
                val scaleX = if (agent.type == TrafficVehicleType.MOTORCYCLE || agent.type == TrafficVehicleType.BICYCLE) 0.36f else 1f
                val scaleZ = if (agent.type == TrafficVehicleType.BUS) 1.25f else if (agent.type == TrafficVehicleType.MOTORCYCLE || agent.type == TrafficVehicleType.BICYCLE) 0.48f else 1f
                modelMat.setIdentity()
                    .translate(agent.pos.x, agent.pos.y, agent.pos.z)
                    .rotateYDeg(Math.toDegrees(agent.yawRad.toDouble()).toFloat())
                    .scale(scaleX, 1f, scaleZ)
                drawMesh(rig.bodyMesh, modelMat, 1f, 0.45f, 0.28f, 0f, 0, agent.colorRgb)
                drawMesh(rig.glassMesh, modelMat, 0f, 0.6f, 0.1f, 0f, 0)
                drawMesh(rig.headlightMesh, modelMat, 0f, 0f, 0.2f, if (light.isNight) 1.3f else 0.3f, 0)
                if (agent.brakeLightsOn) {
                    drawMesh(rig.brakeLightMesh, modelMat, 0f, 0f, 0.2f, 1.4f, 0)
                }
                if (agent.type == TrafficVehicleType.POLICE || agent.type == TrafficVehicleType.AMBULANCE) {
                    val flashRed = ((simWorldSec * 6f).toInt() % 2 == 0)
                    val sCol = if (flashRed) floatArrayOf(1f, 0.1f, 0.1f) else floatArrayOf(0.1f, 0.4f, 1f)
                    modelMat.setIdentity().translate(agent.pos.x, agent.pos.y + 1.85f, agent.pos.z)
                    drawMesh(world.sphereUnitMesh, modelMat, 1f, 0f, 0.2f, 1.6f, 0, sCol)
                }
            }
        }

        // Draw Pedestrians
        pedestrianMesh?.let { pm ->
            for (ped in traffic.pedestrians) {
                modelMat.setIdentity()
                    .translate(ped.pos.x, ped.pos.y, ped.pos.z)
                    .rotateYDeg(Math.toDegrees(ped.yawRad.toDouble()).toFloat())
                drawMesh(pm, modelMat, 1f, 0f, 0.8f, 0f, 0, ped.shirtRgb)
            }
        }

        // Draw Player Car (or Detailed First-Person Cockpit)
        playerCarRig?.let { rig ->
            drawPlayerCar(rig, light)
        }

        // Draw Animated Reflective River Water
        GLES30.glUseProgram(waterProgram)
        val wMvpLoc = GLES30.glGetUniformLocation(waterProgram, "uMvpMatrix")
        val wModLoc = GLES30.glGetUniformLocation(waterProgram, "uModelMatrix")
        modelMat.setIdentity()
        mvpMat.multiplyFrom(viewProjMatrix, modelMat.data)
        GLES30.glUniformMatrix4fv(wMvpLoc, 1, false, mvpMat.data, 0)
        GLES30.glUniformMatrix4fv(wModLoc, 1, false, modelMat.data, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(waterProgram, "uTime"), simWorldSec)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(waterProgram, "uCameraPos"), camPos.x, camPos.y, camPos.z)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(waterProgram, "uSunDir"), light.sunDir.x, light.sunDir.y, light.sunDir.z)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(waterProgram, "uSunColor"), light.sunColor.x, light.sunColor.y, light.sunColor.z)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(waterProgram, "uAmbientSky"), light.ambientSky.x, light.ambientSky.y, light.ambientSky.z)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(waterProgram, "uFogColor"), light.fogColor.x, light.fogColor.y, light.fogColor.z)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(waterProgram, "uFogDensity"), light.fogDensity)
        world.waterMesh.draw()

        // Draw Rain Particles
        if (light.rainWetness > 0f) {
            drawRainParticles()
        }

        // Draw Drift Smoke & Exhaust Flame Particles
        drawFxParticles()
    }

    private fun drawPlayerCar(rig: CarRig, light: LightingParams) {
        val paint = parseHexColor(activeCar.paintColor)
        val yawDeg = Math.toDegrees(state.yawRad.toDouble()).toFloat()
        val patternMode = if (spec.isTruckArt) 4 else 0

        if (cameraMode == CameraMode.COCKPIT || cameraMode == CameraMode.FIRST_PERSON) {
            // Draw Cockpit Interior + Rotating Steering Wheel + Visible Hood ahead
            val eyeOffset = if (cameraMode == CameraMode.COCKPIT) 0.56f else 0.64f
            modelMat.setIdentity()
                .translate(state.pos.x, state.pos.y + spec.suspensionHeight + eyeOffset - 0.14f, state.pos.z)
                .rotateYDeg(yawDeg)
                .rotateXDeg(state.pitchDeg * 0.5f)
                .rotateZDeg(state.rollDeg * 0.5f)
            drawMesh(rig.cockpitDashMesh, modelMat, 0f, 0.15f, 0.55f, 0.08f, 0)
            val interiorMesh = rig.interiorTrimMeshes[activeCar.interiorTrim.coerceIn(0, 3)]
            drawMesh(interiorMesh, modelMat, 0f, 0.05f, 0.72f, 0f, 0)

            // Animated steering wheel on driver left side
            modelMat.setIdentity()
                .translate(state.pos.x, state.pos.y + spec.suspensionHeight + eyeOffset - 0.10f, state.pos.z)
                .rotateYDeg(yawDeg)
                .translate(-0.34f, 0f, 0.22f)
                .rotateZDeg(-Math.toDegrees(state.steerAngleRad.toDouble()).toFloat() * 2.4f)
            drawMesh(rig.steeringWheelMesh, modelMat, 0f, 0.25f, 0.45f, 0f, 0)

            // Also draw hood outside windshield
            modelMat.setIdentity()
                .translate(state.pos.x, state.pos.y, state.pos.z)
                .rotateYDeg(yawDeg)
                .translate(0f, spec.suspensionHeight + 0.64f, spec.lengthMeters * 0.18f)
                .rotateXDeg(-hoodAnim * 38f)
            drawMesh(rig.hoodMesh, modelMat, 1f, 0.65f, 0.18f, 0f, patternMode, paint)
            return
        }

        // Exterior 3D Chassis
        modelMat.setIdentity()
            .translate(state.pos.x, state.pos.y, state.pos.z)
            .rotateYDeg(yawDeg)
            .rotateXDeg(state.pitchDeg)
            .rotateZDeg(state.rollDeg)

        drawMesh(rig.bodyMesh, modelMat, 1f, 0.70f, 0.16f, 0f, patternMode, paint)
        drawMesh(rig.trimMesh, modelMat, 0f, 0.35f, 0.42f, 0f, 0)
        val tintRgb = when (activeCar.windowTint) {
            0 -> floatArrayOf(0.28f, 0.42f, 0.56f)
            1 -> floatArrayOf(0.11f, 0.16f, 0.22f)
            2 -> floatArrayOf(0.03f, 0.04f, 0.06f)
            else -> floatArrayOf(0.32f, 0.28f, 0.14f)
        }
        drawMesh(rig.glassMesh, modelMat, 1f, if (activeCar.windowTint == 3) 0.96f else 0.88f, 0.06f, 0f, 0, tintRgb)

        rig.spoilerMeshes.getOrNull(activeCar.spoilerStyle)?.let {
            drawMesh(it, modelMat, 0f, 0.4f, 0.3f, 0f, 0)
        }
        rig.bodyKitMeshes.getOrNull(activeCar.bodyKit)?.let {
            drawMesh(it, modelMat, 0f, 0.3f, 0.35f, 0f, 0)
        }

        // Headlights / Brake / Reverse / Indicators
        drawMesh(rig.headlightMesh, modelMat, 0f, 0f, 0.1f, if (state.headlightsOn) 1.6f else 0.1f, 0)
        val input = inputRef.get()
        val braking = input.brake > 0.05f || input.handbrake
        drawMesh(rig.brakeLightMesh, modelMat, 0f, 0f, 0.1f, if (braking) 1.7f else 0.35f, 0)
        if (state.gear == -1) {
            drawMesh(rig.reverseLightMesh, modelMat, 0f, 0f, 0.1f, 1.5f, 0)
        }
        val blinkOn = ((simWorldSec * 3.2f).toInt() % 2 == 0)
        if (state.leftIndicatorOn && blinkOn) drawMesh(rig.leftIndicatorMesh, modelMat, 0f, 0f, 0.1f, 1.5f, 0)
        if (state.rightIndicatorOn && blinkOn) drawMesh(rig.rightIndicatorMesh, modelMat, 0f, 0f, 0.1f, 1.5f, 0)

        // Articulated Doors / Hood / Trunk
        val wHalf = spec.widthMeters * 0.46f
        val lHalf = spec.lengthMeters * 0.44f
        modelMat.setIdentity().translate(state.pos.x, state.pos.y, state.pos.z).rotateYDeg(yawDeg)
            .translate(-wHalf, spec.suspensionHeight + 0.44f, 0.45f)
            .rotateYDeg(-doorAnim * 55f)
        drawMesh(rig.leftDoorMesh, modelMat, 1f, 0.65f, 0.18f, 0f, 0, paint)

        modelMat.setIdentity().translate(state.pos.x, state.pos.y, state.pos.z).rotateYDeg(yawDeg)
            .translate(wHalf, spec.suspensionHeight + 0.44f, 0.45f)
            .rotateYDeg(doorAnim * 55f)
        drawMesh(rig.rightDoorMesh, modelMat, 1f, 0.65f, 0.18f, 0f, 0, paint)

        modelMat.setIdentity().translate(state.pos.x, state.pos.y, state.pos.z).rotateYDeg(yawDeg)
            .translate(0f, spec.suspensionHeight + 0.62f, lHalf * 0.45f)
            .rotateXDeg(-hoodAnim * 42f)
        drawMesh(rig.hoodMesh, modelMat, 1f, 0.65f, 0.18f, 0f, 0, paint)

        modelMat.setIdentity().translate(state.pos.x, state.pos.y, state.pos.z).rotateYDeg(yawDeg)
            .translate(0f, spec.suspensionHeight + 0.62f, -lHalf * 0.45f)
            .rotateXDeg(trunkAnim * 48f)
        drawMesh(rig.trunkMesh, modelMat, 1f, 0.65f, 0.18f, 0f, 0, paint)

        // 4 Animated Wheels (front pair steers + all spin)
        val wheelMesh = rig.wheelMeshes[activeCar.rimStyle.coerceIn(0, 4)]
        val wx = spec.widthMeters * 0.48f
        val wzFront = spec.lengthMeters * 0.31f
        val wzRear = -spec.lengthMeters * 0.31f
        val wy = if (spec.category.name in listOf("SUV", "PICKUP", "PAKISTANI_TRUCK")) 0.42f else 0.34f
        val spinDeg = Math.toDegrees(state.wheelSpinRad.toDouble()).toFloat()
        val steerDeg = Math.toDegrees(state.steerAngleRad.toDouble()).toFloat()

        val wheelConfigs = listOf(
            Triple(-wx, wy, wzFront) to steerDeg,
            Triple(wx, wy, wzFront) to steerDeg,
            Triple(-wx, wy, wzRear) to 0f,
            Triple(wx, wy, wzRear) to 0f
        )
        for ((posTuple, stDeg) in wheelConfigs) {
            modelMat.setIdentity()
                .translate(state.pos.x, state.pos.y, state.pos.z)
                .rotateYDeg(yawDeg)
                .translate(posTuple.first, posTuple.second, posTuple.third)
                .rotateYDeg(stDeg)
                .rotateXDeg(spinDeg)
            drawMesh(wheelMesh, modelMat, 0f, 0.45f, 0.35f, 0f, 0)
        }
    }

    private fun bindCommonUniforms(light: LightingParams) {
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uCameraPos"), camPos.x, camPos.y, camPos.z)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uSunDir"), light.sunDir.x, light.sunDir.y, light.sunDir.z)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uSunColor"), light.sunColor.x, light.sunColor.y, light.sunColor.z)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uAmbientSky"), light.ambientSky.x, light.ambientSky.y, light.ambientSky.z)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uAmbientGround"), light.ambientGround.x, light.ambientGround.y, light.ambientGround.z)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uFogColor"), light.fogColor.x, light.fogColor.y, light.fogColor.z)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uFogDensity"), light.fogDensity)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uRainWetness"), light.rainWetness)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uTime"), simWorldSec)

        val fwd = forwardVecFromYaw(state.yawRad)
        val hlPos = state.pos + fwd * (spec.lengthMeters * 0.45f) + Vec3(0f, 0.65f, 0f)
        val hlDir = (fwd + Vec3(0f, -0.14f, 0f)).normalized()
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uHeadlightPos"), hlPos.x, hlPos.y, hlPos.z)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uHeadlightDir"), hlDir.x, hlDir.y, hlDir.z)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uHeadlightOn"), if (state.headlightsOn && (light.isNight || light.rainWetness > 0.2f)) 1f else 0f)

        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uShadowPos"), state.pos.x, state.pos.y, state.pos.z)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(mainProgram, "uShadowRadius"), spec.lengthMeters * 0.62f)

        val neonRgb = if (activeCar.neonColor == "NONE") floatArrayOf(0f, 0f, 0f) else parseHexColor(activeCar.neonColor)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uNeonPos"), state.pos.x, state.pos.y + 0.05f, state.pos.z)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(mainProgram, "uNeonColor"), neonRgb[0], neonRgb[1], neonRgb[2])
    }

    private fun spawnFxParticle(
        x: Float, y: Float, z: Float,
        vx: Float, vy: Float, vz: Float,
        r: Float, g: Float, b: Float,
        alpha: Float, size: Float, maxLife: Float, growRate: Float
    ) {
        val p = fxParticles[fxCursor]
        fxCursor = (fxCursor + 1) % maxFxParticles
        p.active = true
        p.x = x; p.y = y; p.z = z
        p.vx = vx; p.vy = vy; p.vz = vz
        p.r = r; p.g = g; p.b = b
        p.alpha = alpha; p.size = size
        p.age = 0f; p.maxLife = maxLife
        p.growRate = growRate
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

    private fun drawRainParticles() {
        val count = graphicsQuality.particleCount.coerceAtMost(maxRainParticles)
        rainBuffer.clear()
        for (i in 0 until count) {
            val p = rainPositions[i]
            rainBuffer.put(p.x); rainBuffer.put(p.y); rainBuffer.put(p.z)
            rainBuffer.put(0.75f); rainBuffer.put(0.85f); rainBuffer.put(1.0f); rainBuffer.put(0.55f)
            rainBuffer.put(if (weather == WeatherType.THUNDERSTORM) 6.0f else 4.2f)
        }
        rainBuffer.flip()
        drawPointSprites(rainBuffer, count)
    }

    private fun drawFxParticles() {
        var count = 0
        fxBuffer.clear()
        for (p in fxParticles) {
            if (!p.active) continue
            val lifeFrac = (1f - p.age / p.maxLife).coerceIn(0f, 1f)
            fxBuffer.put(p.x); fxBuffer.put(p.y); fxBuffer.put(p.z)
            fxBuffer.put(p.r); fxBuffer.put(p.g); fxBuffer.put(p.b); fxBuffer.put(p.alpha * lifeFrac)
            fxBuffer.put(p.size)
            count++
        }
        if (count == 0) return
        fxBuffer.flip()
        drawPointSprites(fxBuffer, count)
    }

    private fun drawPointSprites(buffer: FloatBuffer, count: Int) {
        GLES30.glUseProgram(particleProgram)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(particleProgram, "uViewProjMatrix"), 1, false, viewProjMatrix, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        val stride = 8 * 4
        buffer.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, buffer)
        buffer.position(3)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, stride, buffer)
        buffer.position(7)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, stride, buffer)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, count)
    }
}
