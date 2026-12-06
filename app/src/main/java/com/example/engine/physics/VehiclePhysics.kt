package com.example.engine.physics

import com.example.data.model.ControlMode
import com.example.data.model.Drivetrain
import com.example.data.model.OwnedCar
import com.example.data.model.TransmissionMode
import com.example.data.model.VehicleSpec
import com.example.engine.math.Vec3
import com.example.engine.math.clamp
import com.example.engine.math.forwardVecFromYaw
import com.example.engine.math.lerp
import com.example.engine.math.rightVecFromYaw
import com.example.engine.world.OpenWorldMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class DriverInput(
    val throttle: Float = 0f,
    val brake: Float = 0f,
    val reverse: Boolean = false,
    val handbrake: Boolean = false,
    val steer: Float = 0f, // -1 (left) to +1 (right)
    val hornPressed: Boolean = false
)

data class VehicleState(
    var pos: Vec3 = Vec3(-60f, 0f, 115f),
    var vel: Vec3 = Vec3(0f, 0f, 0f),
    var yawRad: Float = 3.14159f,
    var angularVel: Float = 0f,
    var steerAngleRad: Float = 0f,
    var wheelSpinRad: Float = 0f,
    var speedKmh: Float = 0f,
    var rpm: Float = 850f,
    var gear: Int = 1, // -1=R, 0=N, 1..6=Forward
    var engineRunning: Boolean = true,
    var headlightsOn: Boolean = true,
    var leftIndicatorOn: Boolean = false,
    var rightIndicatorOn: Boolean = false,
    var doorsOpen: Boolean = false,
    var hoodOpen: Boolean = false,
    var trunkOpen: Boolean = false,
    var pitchDeg: Float = 0f,
    var rollDeg: Float = 0f,
    var driftIntensity: Float = 0f,
    var absActive: Boolean = false,
    var tcsActive: Boolean = false,
    var damage: Float = 0f,
    var fuel: Float = 1f,
    var odometerKm: Float = 0f,
    var lastCollisionImpulse: Float = 0f
)

class VehiclePhysicsEngine {

    private val gearRatios = floatArrayOf(-3.2f, 0f, 3.45f, 2.20f, 1.55f, 1.18f, 0.94f, 0.78f) // index 0=R, 1=N, 2..7=G1..G6
    private var shiftCooldown = 0f

    fun step(
        dt: Float,
        state: VehicleState,
        input: DriverInput,
        car: OwnedCar,
        spec: VehicleSpec,
        transmissionMode: TransmissionMode,
        absEnabled: Boolean,
        tcsEnabled: Boolean,
        rainWetness: Float
    ) {
        val safeDt = dt.coerceIn(0.001f, 0.05f)
        state.lastCollisionImpulse = 0f
        if (shiftCooldown > 0f) shiftCooldown -= safeDt

        // Fuel check
        val hasFuel = state.fuel > 0.002f && state.engineRunning
        val effectiveThrottle = if (hasFuel) input.throttle.coerceIn(0f, 1f) else 0f

        // Upgrades multipliers
        val engineMult = 1f + (car.engineLevel - 1) * 0.14f
        val brakeMult = 1f + (car.brakesLevel - 1) * 0.14f
        val suspMult = 1f + (car.suspensionLevel - 1) * 0.10f
        val healthMult = 1f - state.damage * 0.35f

        val forward = forwardVecFromYaw(state.yawRad)
        val right = rightVecFromYaw(state.yawRad)

        val forwardSpeed = state.vel.dot(forward)
        val lateralSpeed = state.vel.dot(right)
        val absSpeedMs = abs(forwardSpeed)
        state.speedKmh = state.vel.length() * 3.6f

        // Smooth speed-sensitive steering
        val speedFactor = (1f - (state.speedKmh / 280f) * 0.55f).coerceIn(0.32f, 1f)
        val targetSteer = input.steer.coerceIn(-1f, 1f) * 0.54f * speedFactor
        state.steerAngleRad = lerp(state.steerAngleRad, targetSteer, safeDt * 9.5f)

        // Automatic / Reverse transmission logic
        if (input.reverse) {
            state.gear = -1
        } else if (state.gear == -1 && !input.reverse && absSpeedMs < 3.5f && effectiveThrottle > 0.1f) {
            state.gear = 1
        }

        if (transmissionMode == TransmissionMode.AUTOMATIC && state.gear >= 1 && shiftCooldown <= 0f) {
            val topMs = (spec.topSpeedKmh * engineMult * healthMult) / 3.6f
            val ratioSpeed = absSpeedMs / max(topMs, 10f)
            val targetGear = when {
                ratioSpeed < 0.17f -> 1
                ratioSpeed < 0.33f -> 2
                ratioSpeed < 0.52f -> 3
                ratioSpeed < 0.72f -> 4
                ratioSpeed < 0.88f -> 5
                else -> 6
            }
            if (targetGear != state.gear) {
                state.gear = targetGear
                shiftCooldown = 0.35f
            }
        }

        // Engine RPM calculation
        val gearIdx = (state.gear + 1).coerceIn(0, gearRatios.lastIndex)
        val ratio = abs(gearRatios[gearIdx])
        val maxMs = (spec.topSpeedKmh * engineMult * healthMult) / 3.6f
        val targetRpm = if (!state.engineRunning || !hasFuel) {
            0f
        } else if (state.gear == 0) {
            850f + effectiveThrottle * 5800f
        } else {
            val wheelRpmNorm = (absSpeedMs / max(maxMs, 8f)) * (ratio / 1.4f)
            val baseRpm = 900f + wheelRpmNorm * 6200f + effectiveThrottle * 850f
            baseRpm.coerceIn(850f, 7800f)
        }
        state.rpm = lerp(state.rpm, targetRpm, safeDt * 8f)

        // Drive Force
        val surfaceGrip = OpenWorldMap.surfaceGripAt(state.pos.x, state.pos.z, rainWetness)
        val totalGrip = spec.gripFactor * suspMult * surfaceGrip

        val powerWatts = spec.maxHorsepower * 745.7f * engineMult * healthMult
        val torqueBoost = if (spec.isElectric) 1.32f else (0.75f + 0.45f * (state.rpm / 6500f).coerceIn(0f, 1.1f))
        val maxDriveForce = (powerWatts / max(absSpeedMs, 5.5f)).coerceAtMost(spec.massKg * 11.5f) * torqueBoost

        var longForce = 0f
        state.tcsActive = false
        if (state.gear == -1 && (effectiveThrottle > 0.02f || input.reverse)) {
            val revAmount = max(effectiveThrottle, if (input.reverse) 0.72f else 0f)
            longForce = -maxDriveForce * 0.55f * revAmount
        } else if (state.gear >= 1 && effectiveThrottle > 0.02f) {
            val rawForce = maxDriveForce * effectiveThrottle
            val gripLimit = spec.massKg * 9.81f * totalGrip * if (spec.drivetrain == Drivetrain.AWD) 1.2f else 0.92f
            if (rawForce > gripLimit && tcsEnabled) {
                longForce = gripLimit * 0.96f
                state.tcsActive = true
            } else {
                longForce = rawForce
            }
        }

        // Top speed limiter
        if (state.speedKmh > spec.topSpeedKmh * engineMult * healthMult && longForce > 0f) {
            longForce *= 0.05f
        }

        // Braking & ABS
        state.absActive = false
        if (input.brake > 0.02f && state.vel.length() > 0.25f) {
            val brakeDir = if (forwardSpeed >= 0f) -1f else 1f
            var brakeForce = spec.massKg * 13.5f * brakeMult * input.brake
            val maxFriction = spec.massKg * 9.81f * totalGrip
            if (brakeForce > maxFriction) {
                if (absEnabled) {
                    brakeForce = maxFriction * 0.98f
                    state.absActive = true
                } else {
                    brakeForce = maxFriction * 0.72f // wheel lockup loses braking power
                }
            }
            longForce += brakeDir * brakeForce
        }

        // Handbrake
        if (input.handbrake && state.vel.length() > 0.4f) {
            val hbDir = if (forwardSpeed >= 0f) -1f else 1f
            longForce += hbDir * spec.massKg * 7.5f * totalGrip
        }

        // Aerodynamic drag & rolling resistance
        val dragForce = -0.44f * forwardSpeed * abs(forwardSpeed)
        val rollRes = -forwardSpeed * spec.massKg * 0.14f
        val netLongAccel = (longForce + dragForce + rollRes) / spec.massKg

        // Lateral tire friction & realistic drifting
        val lateralGripMult = if (input.handbrake) {
            0.34f
        } else if (spec.drivetrain == Drivetrain.RWD && !tcsEnabled && effectiveThrottle > 0.7f) {
            0.66f
        } else {
            1.0f
        }
        val maxLatAccel = 11.5f * totalGrip * lateralGripMult
        val desiredLatKill = -lateralSpeed / safeDt
        val appliedLatAccel = desiredLatKill.coerceIn(-maxLatAccel, maxLatAccel)

        // Drift intensity for audio & tire smoke
        state.driftIntensity = ((abs(lateralSpeed) - 2.2f) / 10f).coerceIn(0f, 1f) *
            if (state.speedKmh > 18f) 1f else 0f

        // Update linear velocity
        val newForwardSpeed = forwardSpeed + netLongAccel * safeDt
        val newLateralSpeed = lateralSpeed + appliedLatAccel * safeDt
        state.vel = forward * newForwardSpeed + right * newLateralSpeed

        // Steering yaw rate (bicycle model)
        val wheelbase = spec.lengthMeters * 0.62f
        val turnAuthority = (absSpeedMs / 5f).coerceIn(0f, 1f)
        val directionSign = if (forwardSpeed >= -0.2f) 1f else -1f
        val targetYawRate = if (absSpeedMs > 0.25f) {
            (absSpeedMs / wheelbase) * sin(state.steerAngleRad) * directionSign * turnAuthority *
                (if (input.handbrake) 1.45f else 1.0f)
        } else 0f
        state.angularVel = lerp(state.angularVel, targetYawRate, safeDt * 10f)
        state.yawRad += state.angularVel * safeDt

        // Integrate position & clamp inside open-world valley
        val prevPos = state.pos
        var nextX = (state.pos.x + state.vel.x * safeDt).coerceIn(-460f, 460f)
        var nextZ = (state.pos.z + state.vel.z * safeDt).coerceIn(-460f, 460f)

        // Tunnel wall guard
        if (nextX in OpenWorldMap.TUNNEL_X_MIN..OpenWorldMap.TUNNEL_X_MAX && abs(state.pos.z - OpenWorldMap.TUNNEL_Z) < 12f) {
            if (nextZ < OpenWorldMap.TUNNEL_Z - 9.2f) {
                nextZ = OpenWorldMap.TUNNEL_Z - 9.2f
                state.vel = state.vel.copy(z = abs(state.vel.z) * 0.4f)
            } else if (nextZ > OpenWorldMap.TUNNEL_Z + 9.2f) {
                nextZ = OpenWorldMap.TUNNEL_Z + 9.2f
                state.vel = state.vel.copy(z = -abs(state.vel.z) * 0.4f)
            }
        }

        // Solid World Building Collisions
        val carRadius = spec.widthMeters * 0.56f
        for (col in OpenWorldMap.colliders) {
            val minX = col.cx - col.halfW - carRadius
            val maxX = col.cx + col.halfW + carRadius
            val minZ = col.cz - col.halfD - carRadius
            val maxZ = col.cz + col.halfD + carRadius
            if (nextX in minX..maxX && nextZ in minZ..maxZ) {
                val dxL = abs(nextX - minX)
                val dxR = abs(maxX - nextX)
                val dzB = abs(nextZ - minZ)
                val dzT = abs(maxZ - nextZ)
                val minPen = min(min(dxL, dxR), min(dzB, dzT))
                val impactSpeed = state.vel.length()
                if (minPen == dxL) {
                    nextX = minX
                    state.vel = state.vel.copy(x = -abs(state.vel.x) * 0.35f)
                } else if (minPen == dxR) {
                    nextX = maxX
                    state.vel = state.vel.copy(x = abs(state.vel.x) * 0.35f)
                } else if (minPen == dzB) {
                    nextZ = minZ
                    state.vel = state.vel.copy(z = -abs(state.vel.z) * 0.35f)
                } else {
                    nextZ = maxZ
                    state.vel = state.vel.copy(z = abs(state.vel.z) * 0.35f)
                }
                if (impactSpeed > 4.5f) {
                    val dmg = ((impactSpeed - 4.5f) / 75f).coerceIn(0.01f, 0.22f)
                    state.damage = (state.damage + dmg).coerceAtMost(1f)
                    state.lastCollisionImpulse = max(state.lastCollisionImpulse, impactSpeed)
                }
            }
        }

        val groundY = OpenWorldMap.terrainHeightAt(nextX, nextZ)
        val clampedY = max(groundY, OpenWorldMap.WATER_LEVEL + 0.15f)
        state.pos = Vec3(nextX, clampedY, nextZ)

        // Wheel spin & suspension body pitch/roll
        state.wheelSpinRad += (forwardSpeed / 0.35f) * safeDt
        val targetPitch = clamp(-netLongAccel * 0.42f / spec.suspensionStiffness, -4.5f, 4.5f)
        val targetRoll = clamp(state.angularVel * forwardSpeed * 0.22f / spec.suspensionStiffness, -5.5f, 5.5f)
        state.pitchDeg = lerp(state.pitchDeg, targetPitch, safeDt * 8f)
        state.rollDeg = lerp(state.rollDeg, targetRoll, safeDt * 8f)

        // Odometer & Fuel burn
        val distMeters = prevPos.xzDistTo(state.pos)
        state.odometerKm += distMeters / 1000f
        if (hasFuel) {
            val burnRate = (0.00025f + effectiveThrottle * 0.00085f) * (if (spec.isElectric) 0.7f else 1.0f)
            state.fuel = (state.fuel - burnRate * safeDt).coerceAtLeast(0f)
        }
    }
}
