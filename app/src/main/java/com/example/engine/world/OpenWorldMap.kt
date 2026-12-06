package com.example.engine.world

import com.example.data.model.GameMode
import com.example.engine.math.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class WorldCollider(
    val cx: Float,
    val cz: Float,
    val halfW: Float,
    val halfD: Float,
    val height: Float,
    val label: String
)

enum class SignalPhase { GREEN, AMBER, RED }

data class TrafficSignal(
    val id: String,
    val x: Float,
    val z: Float,
    val cycleOffsetSec: Float
) {
    fun phaseNS(worldSec: Float): SignalPhase {
        val t = ((worldSec + cycleOffsetSec) % 16f)
        return when {
            t < 6.5f -> SignalPhase.GREEN
            t < 8.0f -> SignalPhase.AMBER
            else -> SignalPhase.RED
        }
    }

    fun phaseEW(worldSec: Float): SignalPhase {
        val t = ((worldSec + cycleOffsetSec) % 16f)
        return when {
            t < 8.0f -> SignalPhase.RED
            t < 14.5f -> SignalPhase.GREEN
            else -> SignalPhase.AMBER
        }
    }
}

data class ServiceZone(
    val id: String,
    val name: String,
    val x: Float,
    val z: Float,
    val radius: Float,
    val isPetrolStation: Boolean
)

data class MissionCheckpoint(
    val x: Float,
    val z: Float,
    val radius: Float,
    val label: String
)

object OpenWorldMap {
    const val WORLD_HALF = 560f

    // Major N-S avenues (X coordinates) and E-W boulevards (Z coordinates)
    val nsRoadXs = listOf(-180f, -60f, 60f, 180f)
    val ewRoadZs = listOf(-180f, -60f, 60f, 360f)

    // Highway loop runs around outer ring at +-300 on X, Z=-290 to Z=430, with bridge over river Z in [205..295]
    const val HIGHWAY_WEST_X = -300f
    const val HIGHWAY_EAST_X = 300f
    const val HIGHWAY_NORTH_Z = -290f
    const val HIGHWAY_SOUTH_Z = 430f

    // River channel spans Z in [210, 290] across entire X
    const val RIVER_Z_MIN = 210f
    const val RIVER_Z_MAX = 290f
    const val WATER_LEVEL = -1.2f

    // Bridges cross the river at X = -60, X = 60, and Highway X = -300, X = 300
    val bridgeXs = listOf(-300f, -60f, 60f, 300f)

    // Mountain tunnel on North Highway segment (X in [-130, 130], Z = -290)
    const val TUNNEL_Z = -290f
    const val TUNNEL_X_MIN = -110f
    const val TUNNEL_X_MAX = 110f

    val trafficSignals = listOf(
        TrafficSignal("sig_nw", -60f, -60f, 0f),
        TrafficSignal("sig_ne", 60f, -60f, 4f),
        TrafficSignal("sig_sw", -60f, 60f, 8f),
        TrafficSignal("sig_se", 60f, 60f, 2f),
        TrafficSignal("sig_w", -180f, 60f, 5f),
        TrafficSignal("sig_e", 180f, -60f, 10f)
    )

    val serviceZones = listOf(
        ServiceZone("petrol_city", "Shell City Petrol & Wash", -115f, 12f, 13f, true),
        ServiceZone("petrol_hwy", "Apex Highway Fuel Stop", 255f, 125f, 14f, true),
        ServiceZone("petrol_village", "Village Pump & Chai", -110f, 395f, 13f, true),
        ServiceZone("mall_parking", "Grand Metro Mall Parking", 118f, 18f, 16f, false),
        ServiceZone("restaurant_river", "Riverside Grill", 118f, 180f, 14f, false)
    )

    val colliders: List<WorldCollider> by lazy { buildColliders() }

    private fun buildColliders(): List<WorldCollider> {
        val list = ArrayList<WorldCollider>(128)
        // Downtown city block buildings (in quadrants between -180, -60, 60, 180 and Z -180, -60, 60)
        val blockCentersX = listOf(-120f, 0f, 120f)
        val blockCentersZ = listOf(-120f, 0f, 125f)
        for (bx in blockCentersX) {
            for (bz in blockCentersZ) {
                // Leave central plaza / mall parking / petrol station clear
                if (bx == -120f && bz == 0f) {
                    // Petrol station building back offset
                    list.add(WorldCollider(-126f, -14f, 9f, 5f, 6f, "Petrol Station Office"))
                    continue
                }
                if (bx == 120f && bz == 0f) {
                    // Shopping mall main hall (leave parking apron open at z = 12..32)
                    list.add(WorldCollider(120f, -20f, 24f, 14f, 18f, "Apex Shopping Mall"))
                    continue
                }
                if (bx == 0f && bz == 125f) {
                    // Restaurant + Plaza
                    list.add(WorldCollider(-14f, 122f, 10f, 8f, 8f, "Grand Bistro"))
                    continue
                }
                // Two buildings per city block
                list.add(WorldCollider(bx - 18f, bz - 14f, 12f, 12f, 34f, "Tower A"))
                list.add(WorldCollider(bx + 18f, bz + 14f, 13f, 11f, 26f, "Tower B"))
            }
        }
        // Village houses south of river (Z in [320..410])
        val villageSpots = listOf(
            -130f to 332f, -95f to 332f, 110f to 332f, 148f to 336f,
            -145f to 398f, 125f to 400f
        )
        for ((hx, hz) in villageSpots) {
            list.add(WorldCollider(hx, hz, 7f, 6f, 6f, "Village House"))
        }
        // Farm barn & silo in SE countryside
        list.add(WorldCollider(235f, 365f, 11f, 8f, 10f, "Countryside Barn"))
        list.add(WorldCollider(255f, 372f, 4f, 4f, 15f, "Grain Silo"))
        return list
    }

    fun isOnPavedRoad(x: Float, z: Float): Boolean {
        val roadHalf = 8.8f
        val hwyHalf = 10.5f
        for (rx in nsRoadXs) {
            if (abs(x - rx) <= roadHalf && z >= -295f && z <= 435f) {
                if (z > RIVER_Z_MIN && z < RIVER_Z_MAX && bridgeXs.none { abs(x - it) <= 12f }) continue
                return true
            }
        }
        for (rz in ewRoadZs) {
            if (abs(z - rz) <= roadHalf && x >= -305f && x <= 305f) return true
        }
        // Outer highway loop
        if ((abs(x - HIGHWAY_WEST_X) <= hwyHalf || abs(x - HIGHWAY_EAST_X) <= hwyHalf) && z >= HIGHWAY_NORTH_Z - 10f && z <= HIGHWAY_SOUTH_Z + 10f) return true
        if ((abs(z - HIGHWAY_NORTH_Z) <= hwyHalf || abs(z - HIGHWAY_SOUTH_Z) <= hwyHalf) && x >= HIGHWAY_WEST_X - 10f && x <= HIGHWAY_EAST_X + 10f) return true
        // Mall parking apron & petrol station bays
        if (x in 92f..148f && z in -4f..42f) return true
        if (x in -142f..-92f && z in -6f..34f) return true
        return false
    }

    fun isInsideTunnel(x: Float, z: Float): Boolean =
        x in TUNNEL_X_MIN..TUNNEL_X_MAX && abs(z - TUNNEL_Z) < 12f

    fun bridgeElevationAt(x: Float, z: Float): Float {
        // Gentle bridge arch over river Z in [195..305] on bridge Xs
        val onBridgeX = bridgeXs.any { abs(x - it) <= 12.5f }
        if (onBridgeX && z in 190f..310f) {
            val t = (z - 190f) / 120f
            return sin(t * PI.toFloat()) * 6.5f
        }
        return 0f
    }

    fun terrainHeightAt(x: Float, z: Float): Float {
        // Check bridge first
        val bridgeY = bridgeElevationAt(x, z)
        if (bridgeY > 0.05f) return bridgeY

        // River bed depression
        if (z in RIVER_Z_MIN..RIVER_Z_MAX) {
            val center = (RIVER_Z_MIN + RIVER_Z_MAX) * 0.5f
            val dist = abs(z - center) / 40f
            val depth = (1f - dist * dist).coerceIn(0f, 1f) * 3.8f
            return -depth
        }

        // Flat urban/village basin inside [-245..245] x [-245..410]
        if (isOnPavedRoad(x, z)) return 0f

        val edgeDist = max(
            max(abs(x) - 315f, 0f),
            max(if (z < -305f) -305f - z else if (z > 445f) z - 445f else 0f, 0f)
        )
        val mountainFactor = (edgeDist / 160f).coerceIn(0f, 1.5f)
        val rollingHills = if (abs(x) > 215f && z > 20f && z < 195f) {
            // Offroad hill zone on West/East flanks
            (sin(x * 0.045f) * cos(z * 0.045f) + 1f) * 3.6f
        } else 0f

        val mountainPeak = if (mountainFactor > 0f) {
            val ridge = abs(sin(x * 0.018f + z * 0.012f)) * 28f + cos(x * 0.032f - z * 0.024f) * 10f + 12f
            ridge * mountainFactor * mountainFactor
        } else 0f

        // Mountain ridge over tunnel
        val tunnelHill = if (x in -125f..125f && z in -325f..-255f && !isInsideTunnel(x, z)) {
            val dx = 1f - (abs(x) / 125f)
            val dz = 1f - (abs(z - TUNNEL_Z) / 35f)
            (dx * dz).coerceIn(0f, 1f) * 19f
        } else 0f

        return rollingHills + mountainPeak + tunnelHill
    }

    fun surfaceGripAt(x: Float, z: Float, rainWetness: Float): Float {
        val base = if (isOnPavedRoad(x, z)) 1.0f else if (z in RIVER_Z_MIN..RIVER_Z_MAX && bridgeElevationAt(x, z) < 0.2f) 0.55f else 0.78f
        return base * (1f - rainWetness * 0.22f)
    }

    fun missionCheckpointsFor(mode: GameMode): List<MissionCheckpoint> = when (mode) {
        GameMode.FREE_ROAM, GameMode.DRIFT_CHALLENGE -> emptyList()
        GameMode.CAREER -> listOf(
            MissionCheckpoint(-60f, -60f, 11f, "Downtown Plaza"),
            MissionCheckpoint(60f, -60f, 11f, "Financial District"),
            MissionCheckpoint(180f, 60f, 11f, "East Boulevard"),
            MissionCheckpoint(300f, 250f, 12f, "Coastal Bridge"),
            MissionCheckpoint(60f, 360f, 11f, "Village Square"),
            MissionCheckpoint(-60f, 60f, 11f, "Finish Gate")
        )
        GameMode.RACING -> listOf(
            MissionCheckpoint(-60f, -180f, 12f, "Sector 1"),
            MissionCheckpoint(180f, -180f, 12f, "Hairpin East"),
            MissionCheckpoint(180f, 60f, 12f, "Apex Chicane"),
            MissionCheckpoint(60f, 60f, 12f, "Mall Straight"),
            MissionCheckpoint(-60f, 60f, 12f, "Checkered Finish")
        )
        GameMode.PARKING -> listOf(
            MissionCheckpoint(110f, 24f, 6.5f, "Mall Bay 1"),
            MissionCheckpoint(132f, 24f, 6.5f, "Mall Bay 2 (Reverse/Clean)")
        )
        GameMode.DRIVING_SCHOOL -> listOf(
            MissionCheckpoint(-60f, 0f, 9f, "Smooth Acceleration"),
            MissionCheckpoint(-60f, -60f, 9f, "Signal Stop Zone"),
            MissionCheckpoint(60f, -60f, 9f, "Right Turn Lane"),
            MissionCheckpoint(60f, 60f, 9f, "Crosswalk Yield")
        )
        GameMode.HIGHWAY -> listOf(
            MissionCheckpoint(300f, -120f, 14f, "Highway Entry"),
            MissionCheckpoint(300f, 250f, 14f, "Suspension Bridge"),
            MissionCheckpoint(0f, 430f, 14f, "South Expressway"),
            MissionCheckpoint(-300f, 120f, 14f, "West Tollway"),
            MissionCheckpoint(0f, -290f, 14f, "Mountain Tunnel Finish")
        )
        GameMode.OFFROAD -> listOf(
            MissionCheckpoint(-240f, 110f, 13f, "Dirt Trailhead"),
            MissionCheckpoint(-260f, 185f, 13f, "River Bank Crossing"),
            MissionCheckpoint(245f, 165f, 13f, "East Ridge Climb"),
            MissionCheckpoint(235f, 345f, 13f, "Farmstead Finish")
        )
        GameMode.TIME_TRIAL -> listOf(
            MissionCheckpoint(-180f, -60f, 11f, "Gate 1"),
            MissionCheckpoint(-180f, -180f, 11f, "Gate 2"),
            MissionCheckpoint(60f, -180f, 11f, "Gate 3"),
            MissionCheckpoint(60f, 60f, 11f, "Final Gate")
        )
        GameMode.DELIVERY -> listOf(
            MissionCheckpoint(-120f, 125f, 12f, "Pickup: Central Depot"),
            MissionCheckpoint(120f, 22f, 12f, "Drop: Metro Mall"),
            MissionCheckpoint(235f, 345f, 12f, "Final Drop: Farm Market")
        )
        GameMode.TAXI -> listOf(
            MissionCheckpoint(-60f, 12f, 10f, "Pickup Passenger"),
            MissionCheckpoint(118f, 180f, 11f, "Drop: Riverside Grill"),
            MissionCheckpoint(-60f, 360f, 11f, "Drop: Village Station")
        )
    }

    fun startPoseFor(mode: GameMode): Pair<Vec3, Float> = when (mode) {
        GameMode.PARKING -> Vec3(72f, 0f, 24f) to (PI.toFloat() * 0.5f)
        GameMode.HIGHWAY -> Vec3(300f, 0f, -250f) to 0f
        GameMode.OFFROAD -> Vec3(-210f, 0f, 55f) to (PI.toFloat() * 0.85f)
        GameMode.RACING -> Vec3(-140f, 0f, -180f) to (PI.toFloat() * 0.5f)
        GameMode.DRIFT_CHALLENGE -> Vec3(118f, 0f, 22f) to 0f
        else -> Vec3(-60f, 0f, 115f) to PI.toFloat() // Facing North down main avenue
    }
}
