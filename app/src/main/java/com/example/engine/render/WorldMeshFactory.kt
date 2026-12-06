package com.example.engine.render

import com.example.engine.world.OpenWorldMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class WorldMeshes(
    val terrainMesh: GlMesh,
    val roadMesh: GlMesh,
    val markingsMesh: GlMesh,
    val sidewalkMesh: GlMesh,
    val buildingsMesh: GlMesh,
    val propsSolidMesh: GlMesh,
    val foliageMesh: GlMesh,
    val streetLampBulbMesh: GlMesh,
    val waterMesh: GlMesh,
    val signalBoxMesh: GlMesh,
    val sphereUnitMesh: GlMesh,
    val checkpointRingMesh: GlMesh
) {
    fun release() {
        terrainMesh.release(); roadMesh.release(); markingsMesh.release()
        sidewalkMesh.release(); buildingsMesh.release(); propsSolidMesh.release()
        foliageMesh.release(); streetLampBulbMesh.release(); waterMesh.release()
        signalBoxMesh.release(); sphereUnitMesh.release(); checkpointRingMesh.release()
    }
}

object WorldMeshFactory {

    fun buildWorld(): WorldMeshes {
        // 1. Terrain Heightfield (step = 20m over [-540..540])
        val terrain = MeshBuilder()
        val step = 20f
        val minCoord = -520f
        val maxCoord = 520f
        var x = minCoord
        while (x < maxCoord) {
            var z = minCoord
            while (z < maxCoord) {
                val h00 = rawTerrainY(x, z)
                val h10 = rawTerrainY(x + step, z)
                val h11 = rawTerrainY(x + step, z + step)
                val h01 = rawTerrainY(x, z + step)

                val c0 = terrainColor(x + step * 0.5f, z + step * 0.5f, (h00 + h11) * 0.5f)
                val nx = (h00 - h10) / step
                val nz = (h00 - h01) / step
                val invLen = 1f / kotlin.math.sqrt(nx * nx + 1f + nz * nz)

                terrain.addVertex(x, h00, z, nx * invLen, invLen, nz * invLen, 0f, 0f, c0[0], c0[1], c0[2])
                terrain.addVertex(x + step, h10, z, nx * invLen, invLen, nz * invLen, 1f, 0f, c0[0], c0[1], c0[2])
                terrain.addVertex(x + step, h11, z + step, nx * invLen, invLen, nz * invLen, 1f, 1f, c0[0], c0[1], c0[2])

                terrain.addVertex(x, h00, z, nx * invLen, invLen, nz * invLen, 0f, 0f, c0[0], c0[1], c0[2])
                terrain.addVertex(x + step, h11, z + step, nx * invLen, invLen, nz * invLen, 1f, 1f, c0[0], c0[1], c0[2])
                terrain.addVertex(x, h01, z + step, nx * invLen, invLen, nz * invLen, 0f, 1f, c0[0], c0[1], c0[2])

                z += step
            }
            x += step
        }

        // 2. Asphalt Roads + Bridges + Lane Markings + Sidewalks
        val road = MeshBuilder()
        val marks = MeshBuilder()
        val walks = MeshBuilder()

        // N-S Avenues (split around river unless bridged)
        for (rx in OpenWorldMap.nsRoadXs) {
            val isBridged = OpenWorldMap.bridgeXs.any { abs(it - rx) < 5f }
            if (isBridged) {
                addRoadStripZ(road, marks, walks, rx, -295f, 190f, 16f, 0.04f, hasWalk = true)
                addBridgeDeckZ(road, marks, walks, rx, 190f, 310f, 16f)
                addRoadStripZ(road, marks, walks, rx, 310f, 435f, 16f, 0.04f, hasWalk = true)
            } else {
                addRoadStripZ(road, marks, walks, rx, -295f, 204f, 16f, 0.04f, hasWalk = true)
                addRoadStripZ(road, marks, walks, rx, 296f, 435f, 16f, 0.04f, hasWalk = true)
            }
        }
        // E-W Boulevards
        for (rz in OpenWorldMap.ewRoadZs) {
            addRoadStripX(road, marks, walks, rz, -305f, 305f, 16f, 0.045f, hasWalk = true)
        }
        // Outer Highway Loop
        addRoadStripZ(road, marks, walks, OpenWorldMap.HIGHWAY_WEST_X, -295f, 190f, 20f, 0.05f, hasWalk = false)
        addBridgeDeckZ(road, marks, walks, OpenWorldMap.HIGHWAY_WEST_X, 190f, 310f, 20f)
        addRoadStripZ(road, marks, walks, OpenWorldMap.HIGHWAY_WEST_X, 310f, 435f, 20f, 0.05f, hasWalk = false)

        addRoadStripZ(road, marks, walks, OpenWorldMap.HIGHWAY_EAST_X, -295f, 190f, 20f, 0.05f, hasWalk = false)
        addBridgeDeckZ(road, marks, walks, OpenWorldMap.HIGHWAY_EAST_X, 190f, 310f, 20f)
        addRoadStripZ(road, marks, walks, OpenWorldMap.HIGHWAY_EAST_X, 310f, 435f, 20f, 0.05f, hasWalk = false)

        addRoadStripX(road, marks, walks, OpenWorldMap.HIGHWAY_NORTH_Z, -310f, 310f, 20f, 0.05f, hasWalk = false)
        addRoadStripX(road, marks, walks, OpenWorldMap.HIGHWAY_SOUTH_Z, -310f, 310f, 20f, 0.05f, hasWalk = false)

        // Mall Parking Lot Apron + Bay Lines
        road.addQuad(92f, 0.03f, -4f, 148f, 0.03f, -4f, 148f, 0.03f, 42f, 92f, 0.03f, 42f, 0f, 1f, 0f, 0.16f, 0.17f, 0.19f)
        for (bx in listOf(102f, 110f, 118f, 126f, 134f, 142f)) {
            marks.addQuad(bx - 0.12f, 0.06f, 16f, bx + 0.12f, 0.06f, 16f, bx + 0.12f, 0.06f, 32f, bx - 0.12f, 0.06f, 32f, 0f, 1f, 0f, 0.94f, 0.94f, 0.94f)
        }
        // Petrol station aprons
        road.addQuad(-142f, 0.03f, -6f, -92f, 0.03f, -6f, -92f, 0.03f, 34f, -142f, 0.03f, 34f, 0f, 1f, 0f, 0.17f, 0.18f, 0.20f)

        // Crosswalk stripes at main intersections
        for (sig in OpenWorldMap.trafficSignals) {
            for (stripe in -3..3) {
                val offset = stripe * 1.8f
                marks.addQuad(sig.x + offset - 0.45f, 0.06f, sig.z - 12f, sig.x + offset + 0.45f, 0.06f, sig.z - 12f, sig.x + offset + 0.45f, 0.06f, sig.z - 9.2f, sig.x + offset - 0.45f, 0.06f, sig.z - 9.2f, 0f, 1f, 0f, 0.96f, 0.96f, 0.96f)
                marks.addQuad(sig.x + offset - 0.45f, 0.06f, sig.z + 9.2f, sig.x + offset + 0.45f, 0.06f, sig.z + 9.2f, sig.x + offset + 0.45f, 0.06f, sig.z + 12f, sig.x + offset - 0.45f, 0.06f, sig.z + 12f, 0f, 1f, 0f, 0.96f, 0.96f, 0.96f)
            }
        }

        // 3. Buildings (skyscrapers, mall, restaurants, village houses, barn)
        val buildings = MeshBuilder()
        val props = MeshBuilder()
        val lamps = MeshBuilder()

        for (col in OpenWorldMap.colliders) {
            val h = col.height
            val (cr, cg, cb) = when {
                col.label.contains("Mall") -> Triple(0.28f, 0.34f, 0.44f)
                col.label.contains("Petrol") -> Triple(0.86f, 0.88f, 0.90f)
                col.label.contains("Bistro") -> Triple(0.62f, 0.38f, 0.28f)
                col.label.contains("Village") -> Triple(0.82f, 0.76f, 0.65f)
                col.label.contains("Barn") -> Triple(0.68f, 0.16f, 0.14f)
                col.label.contains("Silo") -> Triple(0.70f, 0.72f, 0.76f)
                else -> Triple(0.20f, 0.25f, 0.33f)
            }
            buildings.addBox(col.cx, h * 0.5f, col.cz, col.halfW * 2f, h, col.halfD * 2f, cr, cg, cb)
            if (col.label.contains("Village") || col.label.contains("Barn")) {
                props.addSlopedBox(col.cx, h, col.cz, col.halfW * 2.15f, 0.5f, 2.8f, col.halfD * 2.15f, col.halfD * 1.8f, 0f, 0.48f, 0.22f, 0.16f)
            }
        }

        // Petrol station illuminated canopies & pumps
        for (zone in OpenWorldMap.serviceZones.filter { it.isPetrolStation }) {
            props.addBox(zone.x, 5.2f, zone.z, 16f, 0.7f, 10f, 0.92f, 0.15f, 0.18f)
            props.addBox(zone.x - 5.5f, 2.5f, zone.z - 3f, 0.6f, 5f, 0.6f, 0.85f, 0.86f, 0.88f)
            props.addBox(zone.x + 5.5f, 2.5f, zone.z - 3f, 0.6f, 5f, 0.6f, 0.85f, 0.86f, 0.88f)
            props.addBox(zone.x - 2.5f, 1.1f, zone.z, 1.1f, 2.2f, 0.8f, 0.15f, 0.58f, 0.90f)
            props.addBox(zone.x + 2.5f, 1.1f, zone.z, 1.1f, 2.2f, 0.8f, 0.15f, 0.58f, 0.90f)
            lamps.addBox(zone.x, 4.78f, zone.z, 14f, 0.15f, 8f, 1f, 0.95f, 0.80f)
        }

        // Mountain Tunnel Shell & Interior Light Strips
        val tx0 = OpenWorldMap.TUNNEL_X_MIN
        val tx1 = OpenWorldMap.TUNNEL_X_MAX
        val tz = OpenWorldMap.TUNNEL_Z
        props.addBox((tx0 + tx1) * 0.5f, 4.5f, tz - 11.2f, tx1 - tx0, 9f, 1.4f, 0.28f, 0.30f, 0.32f)
        props.addBox((tx0 + tx1) * 0.5f, 4.5f, tz + 11.2f, tx1 - tx0, 9f, 1.4f, 0.28f, 0.30f, 0.32f)
        props.addBox((tx0 + tx1) * 0.5f, 9.2f, tz, tx1 - tx0, 1.6f, 23.8f, 0.24f, 0.26f, 0.28f)
        var lx = tx0 + 14f
        while (lx < tx1 - 10f) {
            lamps.addBox(lx, 8.2f, tz, 4.5f, 0.22f, 1.2f, 1f, 0.86f, 0.55f)
            lx += 24f
        }

        // Bridge Suspension Towers & Guardrails
        for (bx in OpenWorldMap.bridgeXs) {
            for (pz in listOf(220f, 280f)) {
                props.addBox(bx - 9.2f, 12f, pz, 1.4f, 24f, 1.4f, 0.72f, 0.75f, 0.80f)
                props.addBox(bx + 9.2f, 12f, pz, 1.4f, 24f, 1.4f, 0.72f, 0.75f, 0.80f)
                props.addBox(bx, 22f, pz, 19.8f, 1.4f, 1.4f, 0.72f, 0.75f, 0.80f)
                lamps.addBox(bx, 23.2f, pz, 1.2f, 0.6f, 1.2f, 1f, 0.45f, 0.25f)
            }
        }

        // Streetlights + Road Signs along City Grid
        for (rx in OpenWorldMap.nsRoadXs) {
            var sz = -220f
            while (sz <= 390f) {
                if (sz !in 190f..310f && abs(sz + 60f) > 15f && abs(sz - 60f) > 15f && abs(sz + 180f) > 15f) {
                    val px = rx + 10.2f
                    props.addCylinderY(px, 0f, sz, 0.14f, 0.10f, 6.5f, 6, 0.35f, 0.38f, 0.42f)
                    props.addBox(px - 0.9f, 6.4f, sz, 1.8f, 0.15f, 0.25f, 0.35f, 0.38f, 0.42f)
                    lamps.addBox(px - 1.5f, 6.26f, sz, 0.8f, 0.12f, 0.32f, 1f, 0.90f, 0.68f)
                }
                sz += 55f
            }
        }
        // Traffic signs (Speed Limit / Stop)
        for (rx in listOf(-60f, 60f)) {
            for (rz in listOf(-85f, 85f, 340f)) {
                props.addCylinderY(rx - 9.8f, 0f, rz, 0.08f, 0.08f, 3.0f, 6, 0.65f, 0.66f, 0.68f)
                props.addBox(rx - 9.8f, 3.0f, rz, 0.9f, 0.9f, 0.08f, 0.92f, 0.14f, 0.16f)
            }
        }

        // 4. Forest & Countryside Trees
        val foliage = MeshBuilder()
        val treeCoords = ArrayList<Pair<Float, Float>>()
        // Forest clusters West & East & South
        for (i in 0 until 95) {
            val angle = i * 2.39996f
            val tx = if (i % 3 == 0) -255f - (i % 7) * 14f else if (i % 3 == 1) 245f + (i % 7) * 14f else -210f + (i * 19f) % 420f
            val tz = if (i % 3 == 2) 325f + (i % 6) * 16f else -240f + (i * 23f) % 430f
            if (!OpenWorldMap.isOnPavedRoad(tx, tz) && tz !in 202f..298f && abs(tx) < 440f) {
                treeCoords.add(tx + cos(angle) * 5f to tz + sin(angle) * 5f)
            }
        }
        for ((tx, tz) in treeCoords) {
            val ty = rawTerrainY(tx, tz)
            props.addCylinderY(tx, ty, tz, 0.45f, 0.32f, 3.4f, 6, 0.38f, 0.24f, 0.14f)
            foliage.addCylinderY(tx, ty + 2.8f, tz, 2.8f, 0.4f, 4.2f, 7, 0.13f, 0.42f, 0.18f)
            foliage.addCylinderY(tx, ty + 5.2f, tz, 2.1f, 0.2f, 3.2f, 7, 0.17f, 0.50f, 0.22f)
        }

        // 5. Water Mesh (River across [-520..520] x [210..290])
        val water = MeshBuilder()
        val wxStep = 40f
        var wx = -520f
        while (wx < 520f) {
            water.addQuad(
                wx, OpenWorldMap.WATER_LEVEL, OpenWorldMap.RIVER_Z_MIN,
                wx + wxStep, OpenWorldMap.WATER_LEVEL, OpenWorldMap.RIVER_Z_MIN,
                wx + wxStep, OpenWorldMap.WATER_LEVEL, OpenWorldMap.RIVER_Z_MAX,
                wx, OpenWorldMap.WATER_LEVEL, OpenWorldMap.RIVER_Z_MAX,
                0f, 1f, 0f, 0.05f, 0.30f, 0.48f
            )
            wx += wxStep
        }

        // 6. Reusable Signal Pole & Unit Sphere & Checkpoint Gate
        val signalBox = MeshBuilder().apply {
            addCylinderY(0f, 0f, 0f, 0.14f, 0.12f, 5.2f, 6, 0.24f, 0.26f, 0.28f)
            addBox(0f, 4.6f, 0f, 0.55f, 1.55f, 0.55f, 0.12f, 0.13f, 0.15f)
        }
        val sphere = MeshBuilder().apply {
            addBox(0f, 0f, 0f, 0.34f, 0.34f, 0.34f, 1f, 1f, 1f)
        }
        val gate = MeshBuilder().apply {
            addCylinderY(-4.5f, 0f, 0f, 0.25f, 0.25f, 6.5f, 8, 1f, 0.72f, 0.12f)
            addCylinderY(4.5f, 0f, 0f, 0.25f, 0.25f, 6.5f, 8, 1f, 0.72f, 0.12f)
            addBox(0f, 6.4f, 0f, 9.6f, 0.6f, 0.4f, 1f, 0.72f, 0.12f)
        }

        return WorldMeshes(
            terrainMesh = terrain.build(),
            roadMesh = road.build(),
            markingsMesh = marks.build(),
            sidewalkMesh = walks.build(),
            buildingsMesh = buildings.build(),
            propsSolidMesh = props.build(),
            foliageMesh = foliage.build(),
            streetLampBulbMesh = lamps.build(),
            waterMesh = water.build(),
            signalBoxMesh = signalBox.build(),
            sphereUnitMesh = sphere.build(),
            checkpointRingMesh = gate.build()
        )
    }

    private fun rawTerrainY(x: Float, z: Float): Float {
        if (OpenWorldMap.isOnPavedRoad(x, z)) return -0.05f
        return OpenWorldMap.terrainHeightAt(x, z)
    }

    private fun terrainColor(x: Float, z: Float, y: Float): FloatArray {
        return when {
            z in OpenWorldMap.RIVER_Z_MIN..OpenWorldMap.RIVER_Z_MAX -> floatArrayOf(0.45f, 0.40f, 0.30f) // Sand/riverbank
            abs(x) < 200f && z in -200f..200f -> floatArrayOf(0.22f, 0.42f, 0.22f) // Urban parks
            x > 205f && z > 305f -> floatArrayOf(0.46f, 0.42f, 0.20f) // Farm golden fields
            y > 8f -> floatArrayOf(0.32f, 0.36f, 0.30f) // Mountain slope
            else -> floatArrayOf(0.18f, 0.46f, 0.20f) // Countryside grass
        }
    }

    private fun addRoadStripZ(
        road: MeshBuilder, marks: MeshBuilder, walks: MeshBuilder,
        cx: Float, z0: Float, z1: Float, width: Float, y: Float, hasWalk: Boolean
    ) {
        val hw = width * 0.5f
        road.addQuad(cx - hw, y, z0, cx + hw, y, z0, cx + hw, y, z1, cx - hw, y, z1, 0f, 1f, 0f, 0.14f, 0.15f, 0.17f)
        // Yellow center double-line
        marks.addQuad(cx - 0.15f, y + 0.02f, z0, cx + 0.15f, y + 0.02f, z0, cx + 0.15f, y + 0.02f, z1, cx - 0.15f, y + 0.02f, z1, 0f, 1f, 0f, 0.96f, 0.78f, 0.16f)
        // Edge solid white lines
        marks.addQuad(cx - hw + 0.35f, y + 0.02f, z0, cx - hw + 0.55f, y + 0.02f, z0, cx - hw + 0.55f, y + 0.02f, z1, cx - hw + 0.35f, y + 0.02f, z1, 0f, 1f, 0f, 0.92f, 0.92f, 0.94f)
        marks.addQuad(cx + hw - 0.55f, y + 0.02f, z0, cx + hw - 0.35f, y + 0.02f, z0, cx + hw - 0.35f, y + 0.02f, z1, cx + hw - 0.55f, y + 0.02f, z1, 0f, 1f, 0f, 0.92f, 0.92f, 0.94f)

        if (hasWalk) {
            walks.addBox(cx - hw - 1.4f, y + 0.10f, (z0 + z1) * 0.5f, 2.8f, 0.22f, z1 - z0, 0.56f, 0.58f, 0.60f)
            walks.addBox(cx + hw + 1.4f, y + 0.10f, (z0 + z1) * 0.5f, 2.8f, 0.22f, z1 - z0, 0.56f, 0.58f, 0.60f)
        }
    }

    private fun addRoadStripX(
        road: MeshBuilder, marks: MeshBuilder, walks: MeshBuilder,
        cz: Float, x0: Float, x1: Float, width: Float, y: Float, hasWalk: Boolean
    ) {
        val hw = width * 0.5f
        road.addQuad(x0, y, cz - hw, x1, y, cz - hw, x1, y, cz + hw, x0, y, cz + hw, 0f, 1f, 0f, 0.14f, 0.15f, 0.17f)
        marks.addQuad(x0, y + 0.02f, cz - 0.15f, x1, y + 0.02f, cz - 0.15f, x1, y + 0.02f, cz + 0.15f, x0, y + 0.02f, cz + 0.15f, 0f, 1f, 0f, 0.96f, 0.78f, 0.16f)
        if (hasWalk) {
            walks.addBox((x0 + x1) * 0.5f, y + 0.10f, cz - hw - 1.4f, x1 - x0, 0.22f, 2.8f, 0.56f, 0.58f, 0.60f)
            walks.addBox((x0 + x1) * 0.5f, y + 0.10f, cz + hw + 1.4f, x1 - x0, 0.22f, 2.8f, 0.56f, 0.58f, 0.60f)
        }
    }

    private fun addBridgeDeckZ(
        road: MeshBuilder, marks: MeshBuilder, walks: MeshBuilder,
        cx: Float, z0: Float, z1: Float, width: Float
    ) {
        val segs = 16
        val hw = width * 0.5f
        val dz = (z1 - z0) / segs
        for (i in 0 until segs) {
            val za = z0 + i * dz
            val zb = za + dz
            val ya = sin((i.toFloat() / segs) * PI.toFloat()) * 6.5f + 0.05f
            val yb = sin(((i + 1).toFloat() / segs) * PI.toFloat()) * 6.5f + 0.05f
            road.addQuad(cx - hw, ya, za, cx + hw, ya, za, cx + hw, yb, zb, cx - hw, yb, zb, 0f, 1f, 0f, 0.16f, 0.17f, 0.20f)
            marks.addQuad(cx - 0.15f, ya + 0.03f, za, cx + 0.15f, ya + 0.03f, za, cx + 0.15f, yb + 0.03f, zb, cx - 0.15f, yb + 0.03f, zb, 0f, 1f, 0f, 0.96f, 0.78f, 0.16f)
            walks.addBox(cx - hw - 0.5f, (ya + yb) * 0.5f + 0.55f, (za + zb) * 0.5f, 0.7f, 1.1f, dz, 0.62f, 0.64f, 0.68f)
            walks.addBox(cx + hw + 0.5f, (ya + yb) * 0.5f + 0.55f, (za + zb) * 0.5f, 0.7f, 1.1f, dz, 0.62f, 0.64f, 0.68f)
        }
    }
}
