package com.example.engine.traffic

import com.example.engine.math.Vec3
import com.example.engine.math.clamp
import com.example.engine.math.forwardVecFromYaw
import com.example.engine.math.lerp
import com.example.engine.physics.VehicleState
import com.example.engine.world.OpenWorldMap
import com.example.engine.world.SignalPhase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class TrafficVehicleType(
    val width: Float,
    val length: Float,
    val height: Float,
    val maxSpeedMs: Float
) {
    SEDAN(1.85f, 4.3f, 1.42f, 15.5f),
    BUS(2.45f, 8.8f, 3.1f, 11.5f),
    TRUCK(2.40f, 6.8f, 2.9f, 12.0f),
    MOTORCYCLE(0.75f, 2.1f, 1.15f, 17.5f),
    BICYCLE(0.55f, 1.7f, 1.05f, 5.5f),
    POLICE(1.90f, 4.5f, 1.48f, 18.0f),
    AMBULANCE(2.25f, 5.8f, 2.45f, 16.5f),
    RIVAL_RACER(1.95f, 4.5f, 1.24f, 34.0f)
}

data class TrafficAgent(
    val id: Int,
    val type: TrafficVehicleType,
    val colorRgb: FloatArray,
    val waypoints: List<Vec3>,
    var wpIndex: Int,
    var pos: Vec3,
    var yawRad: Float,
    var speedMs: Float,
    var wheelSpin: Float = 0f,
    var brakeLightsOn: Boolean = false
)

data class PedestrianAgent(
    val id: Int,
    val start: Vec3,
    val end: Vec3,
    var phase: Float,
    val speedMs: Float,
    val shirtRgb: FloatArray,
    var pos: Vec3 = start,
    var yawRad: Float = 0f
)

class TrafficSystem {
    val agents = ArrayList<TrafficAgent>()
    val pedestrians = ArrayList<PedestrianAgent>()
    var activeHonkEvent = false
        private set

    init {
        reset(isRacingMode = false)
    }

    fun reset(isRacingMode: Boolean) {
        agents.clear()
        pedestrians.clear()

        // Loop 1: Inner downtown loop clockwise (-60 -> 60 on X/Z)
        val innerCw = listOf(
            Vec3(-56f, 0f, 160f), Vec3(-56f, 0f, -180f),
            Vec3(64f, 0f, -180f), Vec3(64f, 0f, 160f)
        )
        // Loop 2: Inner downtown loop counter-clockwise
        val innerCcw = listOf(
            Vec3(-64f, 0f, -176f), Vec3(-64f, 0f, 360f),
            Vec3(56f, 0f, 360f), Vec3(56f, 0f, -176f)
        )
        // Loop 3: Wide city loop (-180 to +180)
        val midLoop = listOf(
            Vec3(-176f, 0f, 64f), Vec3(-176f, 0f, -180f),
            Vec3(184f, 0f, -180f), Vec3(184f, 0f, 64f)
        )
        // Loop 4: Highway outer loop (-300 to +300)
        val hwyLoop = listOf(
            Vec3(-295f, 0f, 425f), Vec3(-295f, 0f, -285f),
            Vec3(305f, 0f, -285f), Vec3(305f, 0f, 425f)
        )

        val palette = listOf(
            floatArrayOf(0.86f, 0.88f, 0.90f),
            floatArrayOf(0.14f, 0.24f, 0.44f),
            floatArrayOf(0.75f, 0.16f, 0.18f),
            floatArrayOf(0.18f, 0.20f, 0.23f),
            floatArrayOf(0.88f, 0.64f, 0.12f),
            floatArrayOf(0.12f, 0.56f, 0.36f)
        )

        val types = listOf(
            TrafficVehicleType.SEDAN,
            TrafficVehicleType.BUS,
            TrafficVehicleType.MOTORCYCLE,
            TrafficVehicleType.SEDAN,
            TrafficVehicleType.TRUCK,
            TrafficVehicleType.POLICE,
            TrafficVehicleType.BICYCLE,
            TrafficVehicleType.AMBULANCE
        )

        val loops = listOf(innerCw, innerCcw, midLoop, hwyLoop)
        var idCounter = 1
        for (lIdx in loops.indices) {
            val loop = loops[lIdx]
            val count = if (lIdx == 3) 8 else 6
            for (k in 0 until count) {
                val wpIdx = k % loop.size
                val nextWp = loop[(wpIdx + 1) % loop.size]
                val curWp = loop[wpIdx]
                val frac = (k / loop.size.toFloat()) * 0.6f + 0.12f
                val startPos = Vec3(lerp(curWp.x, nextWp.x, frac), 0f, lerp(curWp.z, nextWp.z, frac))
                val yaw = atan2(nextWp.x - curWp.x, nextWp.z - curWp.z)
                val t = types[(idCounter + lIdx) % types.size]
                val col = when (t) {
                    TrafficVehicleType.POLICE -> floatArrayOf(0.10f, 0.18f, 0.42f)
                    TrafficVehicleType.AMBULANCE -> floatArrayOf(0.95f, 0.96f, 0.98f)
                    TrafficVehicleType.BUS -> floatArrayOf(0.90f, 0.58f, 0.10f)
                    else -> palette[idCounter % palette.size]
                }
                agents.add(
                    TrafficAgent(
                        id = idCounter++,
                        type = t,
                        colorRgb = col,
                        waypoints = loop,
                        wpIndex = (wpIdx + 1) % loop.size,
                        pos = startPos,
                        yawRad = yaw,
                        speedMs = t.maxSpeedMs * 0.7f
                    )
                )
            }
        }

        // Add AI Race Rivals in Racing Mode
        if (isRacingMode) {
            val raceTrack = listOf(
                Vec3(-60f, 0f, -180f), Vec3(180f, 0f, -180f),
                Vec3(180f, 0f, 60f), Vec3(-60f, 0f, 60f)
            )
            val rivalColors = listOf(
                floatArrayOf(0.95f, 0.25f, 0.12f),
                floatArrayOf(0.10f, 0.80f, 0.90f),
                floatArrayOf(0.95f, 0.80f, 0.10f),
                floatArrayOf(0.65f, 0.20f, 0.90f)
            )
            for (r in 0 until 4) {
                agents.add(
                    TrafficAgent(
                        id = idCounter++,
                        type = TrafficVehicleType.RIVAL_RACER,
                        colorRgb = rivalColors[r],
                        waypoints = raceTrack,
                        wpIndex = 0,
                        pos = Vec3(-125f + r * 8f, 0f, -180f + (if (r % 2 == 0) -3f else 3f)),
                        yawRad = PI.toFloat() * 0.5f,
                        speedMs = 10f
                    )
                )
            }
        }

        // Add Crossing Pedestrians at downtown crosswalks
        val shirtColors = listOf(
            floatArrayOf(0.88f, 0.22f, 0.24f),
            floatArrayOf(0.20f, 0.52f, 0.86f),
            floatArrayOf(0.92f, 0.75f, 0.18f),
            floatArrayOf(0.24f, 0.72f, 0.42f),
            floatArrayOf(0.88f, 0.88f, 0.92f)
        )
        for ((idx, sig) in OpenWorldMap.trafficSignals.withIndex()) {
            pedestrians.add(
                PedestrianAgent(
                    id = idx * 2 + 1,
                    start = Vec3(sig.x - 10f, 0f, sig.z - 10.5f),
                    end = Vec3(sig.x + 10f, 0f, sig.z - 10.5f),
                    phase = (idx * 0.23f) % 1f,
                    speedMs = 1.45f,
                    shirtRgb = shirtColors[idx % shirtColors.size]
                )
            )
            pedestrians.add(
                PedestrianAgent(
                    id = idx * 2 + 2,
                    start = Vec3(sig.x - 10f, 0f, sig.z + 10.5f),
                    end = Vec3(sig.x + 10f, 0f, sig.z + 10.5f),
                    phase = ((idx * 0.47f) + 0.5f) % 1f,
                    speedMs = 1.35f,
                    shirtRgb = shirtColors[(idx + 2) % shirtColors.size]
                )
            )
        }
    }

    fun update(dt: Float, worldSec: Float, player: VehicleState, playerRadius: Float) {
        val safeDt = dt.coerceIn(0.001f, 0.05f)
        activeHonkEvent = false

        for (agent in agents) {
            val targetWp = agent.waypoints[agent.wpIndex]
            val dx = targetWp.x - agent.pos.x
            val dz = targetWp.z - agent.pos.z
            val distToWp = kotlin.math.sqrt(dx * dx + dz * dz)
            if (distToWp < 7.5f) {
                agent.wpIndex = (agent.wpIndex + 1) % agent.waypoints.size
            }

            val desiredYaw = atan2(dx, dz)
            var yawDiff = desiredYaw - agent.yawRad
            while (yawDiff > PI) yawDiff -= (2 * PI).toFloat()
            while (yawDiff < -PI) yawDiff += (2 * PI).toFloat()
            agent.yawRad += clamp(yawDiff, -safeDt * 2.8f, safeDt * 2.8f)

            val fwd = forwardVecFromYaw(agent.yawRad)
            var targetSpeed = agent.type.maxSpeedMs

            // Obey Traffic Signals (non-racers)
            if (agent.type != TrafficVehicleType.RIVAL_RACER) {
                val movingMostlyNS = abs(fwd.z) > abs(fwd.x)
                for (sig in OpenWorldMap.trafficSignals) {
                    val dSig = agent.pos.xzDistTo(Vec3(sig.x, 0f, sig.z))
                    if (dSig in 9.5f..26f) {
                        val toSigX = sig.x - agent.pos.x
                        val toSigZ = sig.z - agent.pos.z
                        val dotAhead = toSigX * fwd.x + toSigZ * fwd.z
                        if (dotAhead > 0f) {
                            val phase = if (movingMostlyNS) sig.phaseNS(worldSec) else sig.phaseEW(worldSec)
                            if (phase != SignalPhase.GREEN) {
                                targetSpeed = 0f
                            }
                        }
                    }
                }
            }

            // Traffic Jam / Ahead Vehicle Separation
            for (other in agents) {
                if (other.id == agent.id) continue
                val ox = other.pos.x - agent.pos.x
                val oz = other.pos.z - agent.pos.z
                val distSq = ox * ox + oz * oz
                if (distSq < 280f) {
                    val dist = kotlin.math.sqrt(distSq)
                    val dot = (ox / max(dist, 0.1f)) * fwd.x + (oz / max(dist, 0.1f)) * fwd.z
                    if (dot > 0.80f && dist < 13.5f) {
                        targetSpeed = min(targetSpeed, if (dist < 7.5f) 0f else other.speedMs * 0.7f)
                    }
                }
            }

            // Player yielding & collision
            val px = player.pos.x - agent.pos.x
            val pz = player.pos.z - agent.pos.z
            val playerDist = kotlin.math.sqrt(px * px + pz * pz)
            if (playerDist < 15f) {
                val dotP = (px / max(playerDist, 0.1f)) * fwd.x + (pz / max(playerDist, 0.1f)) * fwd.z
                if (dotP > 0.75f) {
                    targetSpeed = 0f
                    if (playerDist < 8f && player.speedKmh < 12f) activeHonkEvent = true
                }
            }

            // Solid Vehicle-to-Vehicle Collision with Player
            val hitDist = playerRadius + agent.type.width * 0.65f
            if (playerDist < hitDist && playerDist > 0.01f) {
                val nx = (player.pos.x - agent.pos.x) / playerDist
                val nz = (player.pos.z - agent.pos.z) / playerDist
                val push = hitDist - playerDist
                player.pos = player.pos.copy(x = player.pos.x + nx * push * 0.7f, z = player.pos.z + nz * push * 0.7f)
                val relSpeed = player.vel.length()
                player.vel = Vec3(player.vel.x * 0.45f + nx * 3.2f, 0f, player.vel.z * 0.45f + nz * 3.2f)
                if (relSpeed > 3.5f) {
                    player.damage = (player.damage + (relSpeed / 95f).coerceIn(0.01f, 0.15f)).coerceAtMost(1f)
                    player.lastCollisionImpulse = max(player.lastCollisionImpulse, relSpeed)
                }
                agent.speedMs = 0f
            }

            val accel = if (targetSpeed < agent.speedMs) 14f else 6.5f
            agent.brakeLightsOn = targetSpeed < agent.speedMs - 1.2f || agent.speedMs < 0.4f
            agent.speedMs = lerp(agent.speedMs, targetSpeed, safeDt * accel)

            val nx = agent.pos.x + fwd.x * agent.speedMs * safeDt
            val nz = agent.pos.z + fwd.z * agent.speedMs * safeDt
            val ny = OpenWorldMap.terrainHeightAt(nx, nz)
            agent.pos = Vec3(nx, max(ny, OpenWorldMap.WATER_LEVEL + 0.1f), nz)
            agent.wheelSpin += agent.speedMs * safeDt * 2.6f
        }

        // Update Crossing Pedestrians
        for (ped in pedestrians) {
            val totalLen = ped.start.xzDistTo(ped.end)
            ped.phase = (ped.phase + (ped.speedMs / max(totalLen, 1f)) * safeDt * 0.5f) % 1f
            val pingPong = if (ped.phase < 0.5f) ped.phase * 2f else (1f - ped.phase) * 2f
            val px = lerp(ped.start.x, ped.end.x, pingPong)
            val pz = lerp(ped.start.z, ped.end.z, pingPong)
            ped.pos = Vec3(px, OpenWorldMap.terrainHeightAt(px, pz), pz)
            val dir = if (ped.phase < 0.5f) 1f else -1f
            ped.yawRad = atan2((ped.end.x - ped.start.x) * dir, (ped.end.z - ped.start.z) * dir)
        }
    }
}
