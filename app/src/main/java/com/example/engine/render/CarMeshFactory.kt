package com.example.engine.render

import com.example.data.model.VehicleCategory
import com.example.data.model.VehicleSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class CarRig(
    val bodyMesh: GlMesh,
    val trimMesh: GlMesh,
    val glassMesh: GlMesh,
    val headlightMesh: GlMesh,
    val brakeLightMesh: GlMesh,
    val reverseLightMesh: GlMesh,
    val leftIndicatorMesh: GlMesh,
    val rightIndicatorMesh: GlMesh,
    val wheelMeshes: List<GlMesh>, // 5 rim styles
    val spoilerMeshes: List<GlMesh?>, // 0=none, 1=lip, 2=gt wing, 3=track swan
    val bodyKitMeshes: List<GlMesh?>, // 0=stock, 1=aero, 2=widebody
    val leftDoorMesh: GlMesh,
    val rightDoorMesh: GlMesh,
    val hoodMesh: GlMesh,
    val trunkMesh: GlMesh,
    val cockpitDashMesh: GlMesh,
    val steeringWheelMesh: GlMesh,
    val interiorTrimMeshes: List<GlMesh>
) {
    fun release() {
        bodyMesh.release(); trimMesh.release(); glassMesh.release()
        headlightMesh.release(); brakeLightMesh.release(); reverseLightMesh.release()
        leftIndicatorMesh.release(); rightIndicatorMesh.release()
        wheelMeshes.forEach { it.release() }
        spoilerMeshes.forEach { it?.release() }
        bodyKitMeshes.forEach { it?.release() }
        leftDoorMesh.release(); rightDoorMesh.release(); hoodMesh.release(); trunkMesh.release()
        cockpitDashMesh.release(); steeringWheelMesh.release()
        interiorTrimMeshes.forEach { it.release() }
    }
}

object CarMeshFactory {

    fun buildCarRig(spec: VehicleSpec): CarRig {
        val w = spec.widthMeters
        val l = spec.lengthMeters
        val h = spec.heightMeters
        val baseY = spec.suspensionHeight

        // 1. Main sculpted chassis body (painted via uTintColor)
        val body = MeshBuilder()
        when (spec.category) {
            VehicleCategory.PAKISTANI_TRUCK -> {
                // Cab + Ornate Taj Crown + Painted Cargo Box
                body.addBox(0f, baseY + 0.72f, l * 0.28f, w * 0.92f, 1.25f, l * 0.34f, 1f, 1f, 1f)
                body.addSlopedBox(0f, baseY + 1.35f, l * 0.28f, w * 0.9f, w * 0.7f, 0.45f, l * 0.25f, l * 0.14f, -0.08f, 1f, 0.85f, 0.2f)
                // Rear painted cargo container
                body.addBox(0f, baseY + 1.15f, -l * 0.17f, w * 0.98f, 1.95f, l * 0.56f, 0.95f, 0.95f, 0.95f)
            }
            VehicleCategory.RACING -> {
                // Formula / LeMans prototype low wedge + sidepods + shark fin
                body.addSlopedBox(0f, baseY + 0.18f, 0f, w * 0.96f, w * 0.52f, 0.42f, l * 0.96f, l * 0.65f, -0.25f, 1f, 1f, 1f)
                body.addBox(-w * 0.36f, baseY + 0.22f, -0.1f, w * 0.24f, 0.30f, l * 0.52f, 1f, 1f, 1f)
                body.addBox(w * 0.36f, baseY + 0.22f, -0.1f, w * 0.24f, 0.30f, l * 0.52f, 1f, 1f, 1f)
                body.addBox(0f, baseY + 0.68f, -l * 0.22f, 0.08f, 0.42f, l * 0.32f, 1f, 1f, 1f)
            }
            VehicleCategory.SUPERCAR -> {
                // Aggressive wedge + low greenhouse + rear deck
                body.addSlopedBox(0f, baseY + 0.16f, 0.05f, w * 0.98f, w * 0.90f, 0.46f, l * 0.96f, l * 0.88f, -0.10f, 1f, 1f, 1f)
                body.addSlopedBox(0f, baseY + 0.60f, -0.18f, w * 0.78f, w * 0.60f, 0.38f, l * 0.46f, l * 0.28f, -0.10f, 1f, 1f, 1f)
            }
            VehicleCategory.PICKUP -> {
                // Crew cab + open cargo bed walls
                body.addBox(0f, baseY + 0.38f, 0f, w * 0.96f, 0.58f, l * 0.95f, 1f, 1f, 1f)
                body.addSlopedBox(0f, baseY + 0.94f, l * 0.08f, w * 0.88f, w * 0.78f, 0.62f, l * 0.36f, l * 0.28f, -0.04f, 1f, 1f, 1f)
                // Bed sides
                body.addBox(-w * 0.44f, baseY + 0.80f, -l * 0.28f, 0.10f, 0.35f, l * 0.36f, 1f, 1f, 1f)
                body.addBox(w * 0.44f, baseY + 0.80f, -l * 0.28f, 0.10f, 0.35f, l * 0.36f, 1f, 1f, 1f)
                body.addBox(0f, baseY + 0.80f, -l * 0.45f, w * 0.96f, 0.35f, 0.10f, 1f, 1f, 1f)
            }
            VehicleCategory.SUV -> {
                // Tall rugged SUV body
                body.addBox(0f, baseY + 0.40f, 0f, w * 0.96f, 0.62f, l * 0.94f, 1f, 1f, 1f)
                body.addSlopedBox(0f, baseY + 0.98f, -l * 0.08f, w * 0.88f, w * 0.78f, 0.66f, l * 0.58f, l * 0.48f, -0.05f, 1f, 1f, 1f)
            }
            VehicleCategory.PAKISTANI_CAR -> {
                // Boxy iconic compact hatchback (Mehran style)
                body.addBox(0f, baseY + 0.30f, 0f, w * 0.96f, 0.46f, l * 0.94f, 1f, 1f, 1f)
                body.addSlopedBox(0f, baseY + 0.76f, -l * 0.08f, w * 0.90f, w * 0.80f, 0.52f, l * 0.56f, l * 0.42f, -0.08f, 1f, 1f, 1f)
            }
            else -> {
                // Sports / Luxury / Classic / EV sleek silhouette
                body.addSlopedBox(0f, baseY + 0.22f, 0f, w * 0.96f, w * 0.92f, 0.46f, l * 0.96f, l * 0.90f, -0.04f, 1f, 1f, 1f)
                body.addSlopedBox(0f, baseY + 0.68f, -l * 0.05f, w * 0.82f, w * 0.68f, 0.45f, l * 0.48f, l * 0.34f, -0.08f, 1f, 1f, 1f)
            }
        }

        // 2. Dark trim (bumpers, grille, diffusers, side mirrors, exhausts)
        val trim = MeshBuilder()
        trim.addBox(0f, baseY + 0.16f, l * 0.48f, w * 0.90f, 0.18f, 0.12f, 0.10f, 0.11f, 0.13f)
        trim.addBox(0f, baseY + 0.16f, -l * 0.48f, w * 0.90f, 0.20f, 0.12f, 0.10f, 0.11f, 0.13f)
        // Grille
        trim.addBox(0f, baseY + 0.36f, l * 0.485f, w * 0.48f, 0.18f, 0.06f, 0.15f, 0.16f, 0.18f)
        // Left & Right side mirrors
        trim.addBox(-w * 0.52f, baseY + 0.72f, l * 0.14f, 0.18f, 0.10f, 0.14f, 0.12f, 0.12f, 0.14f)
        trim.addBox(w * 0.52f, baseY + 0.72f, l * 0.14f, 0.18f, 0.10f, 0.14f, 0.12f, 0.12f, 0.14f)
        // Twin exhaust pipes
        if (!spec.isElectric) {
            trim.addCylinderY(-w * 0.28f, baseY + 0.12f, -l * 0.50f, 0.06f, 0.06f, 0.14f, 8, 0.72f, 0.74f, 0.78f)
            trim.addCylinderY(w * 0.28f, baseY + 0.12f, -l * 0.50f, 0.06f, 0.06f, 0.14f, 8, 0.72f, 0.74f, 0.78f)
        }

        // 3. Tinted glass greenhouse
        val glass = MeshBuilder()
        val glassY = if (spec.category == VehicleCategory.PAKISTANI_TRUCK) baseY + 0.95f else baseY + 0.70f
        val glassZ = if (spec.category == VehicleCategory.PAKISTANI_TRUCK) l * 0.28f else -l * 0.05f
        val glassH = if (spec.category == VehicleCategory.RACING) 0.30f else 0.40f
        glass.addSlopedBox(0f, glassY, glassZ, w * 0.84f, w * 0.68f, glassH, l * 0.44f, l * 0.30f, -0.06f, 0.08f, 0.14f, 0.22f)

        // 4. Lighting clusters
        val hl = MeshBuilder()
        val hlY = if (spec.category == VehicleCategory.PAKISTANI_TRUCK) baseY + 0.46f else baseY + 0.38f
        hl.addBox(-w * 0.33f, hlY, l * 0.485f, 0.28f, 0.11f, 0.06f, 1f, 0.97f, 0.86f)
        hl.addBox(w * 0.33f, hlY, l * 0.485f, 0.28f, 0.11f, 0.06f, 1f, 0.97f, 0.86f)

        val bl = MeshBuilder()
        bl.addBox(-w * 0.33f, hlY, -l * 0.485f, 0.28f, 0.10f, 0.06f, 0.95f, 0.08f, 0.10f)
        bl.addBox(w * 0.33f, hlY, -l * 0.485f, 0.28f, 0.10f, 0.06f, 0.95f, 0.08f, 0.10f)

        val rl = MeshBuilder()
        rl.addBox(-w * 0.18f, hlY, -l * 0.485f, 0.12f, 0.08f, 0.06f, 0.96f, 0.98f, 1.0f)
        rl.addBox(w * 0.18f, hlY, -l * 0.485f, 0.12f, 0.08f, 0.06f, 0.96f, 0.98f, 1.0f)

        val indL = MeshBuilder()
        indL.addBox(-w * 0.45f, hlY, l * 0.47f, 0.09f, 0.08f, 0.08f, 1f, 0.62f, 0.05f)
        indL.addBox(-w * 0.45f, hlY, -l * 0.47f, 0.09f, 0.08f, 0.08f, 1f, 0.62f, 0.05f)

        val indR = MeshBuilder()
        indR.addBox(w * 0.45f, hlY, l * 0.47f, 0.09f, 0.08f, 0.08f, 1f, 0.62f, 0.05f)
        indR.addBox(w * 0.45f, hlY, -l * 0.47f, 0.09f, 0.08f, 0.08f, 1f, 0.62f, 0.05f)

        // 5. 5 Wheel & Rim styles
        val wheelRadius = if (spec.category in listOf(VehicleCategory.SUV, VehicleCategory.PICKUP, VehicleCategory.PAKISTANI_TRUCK)) 0.42f else 0.34f
        val wheelWidth = if (spec.category == VehicleCategory.RACING) 0.30f else 0.24f
        val wheels = (0..4).map { style ->
            val wb = MeshBuilder()
            // Tire
            wb.addCylinderX(0f, 0f, 0f, wheelRadius, wheelWidth, 18, 0.09f, 0.09f, 0.10f)
            // Rim hub color by style
            val (rr, rg, rb) = when (style) {
                1 -> Triple(0.12f, 0.13f, 0.15f) // Gloss black
                2 -> Triple(0.88f, 0.70f, 0.22f) // Motorsport gold
                3 -> Triple(0.78f, 0.14f, 0.18f) // Track crimson
                4 -> Triple(0.16f, 0.72f, 0.88f) // Electric cyan
                else -> Triple(0.82f, 0.84f, 0.88f) // Machined silver
            }
            wb.addCylinderX(0f, 0f, 0f, wheelRadius * 0.64f, wheelWidth + 0.02f, 14, rr, rg, rb)
            // Brake caliper & spokes accent
            val spokes = 5 + style
            for (s in 0 until spokes) {
                val ang = (2.0 * PI * s / spokes).toFloat()
                val sy = cos(ang) * wheelRadius * 0.34f
                val sz = sin(ang) * wheelRadius * 0.34f
                wb.addBox(0f, sy, sz, wheelWidth + 0.04f, 0.045f, 0.045f, rr * 0.6f, rg * 0.6f, rb * 0.6f)
            }
            wb.build()
        }

        // 6. 4 Spoiler options (0=none, 1=lip, 2=GT wing, 3=track swan-neck)
        val spoilers: List<GlMesh?> = listOf(
            null,
            MeshBuilder().apply {
                addBox(0f, baseY + 0.69f, -l * 0.45f, w * 0.84f, 0.06f, 0.18f, 0.12f, 0.12f, 0.14f)
            }.build(),
            MeshBuilder().apply {
                addBox(-w * 0.30f, baseY + 0.82f, -l * 0.44f, 0.06f, 0.28f, 0.10f, 0.12f, 0.12f, 0.14f)
                addBox(w * 0.30f, baseY + 0.82f, -l * 0.44f, 0.06f, 0.28f, 0.10f, 0.12f, 0.12f, 0.14f)
                addBox(0f, baseY + 0.98f, -l * 0.45f, w * 0.94f, 0.05f, 0.24f, 0.15f, 0.16f, 0.19f)
            }.build(),
            MeshBuilder().apply {
                addBox(-w * 0.26f, baseY + 0.88f, -l * 0.46f, 0.05f, 0.40f, 0.12f, 0.14f, 0.14f, 0.16f)
                addBox(w * 0.26f, baseY + 0.88f, -l * 0.46f, 0.05f, 0.40f, 0.12f, 0.14f, 0.14f, 0.16f)
                addBox(0f, baseY + 1.08f, -l * 0.47f, w * 1.04f, 0.06f, 0.30f, 0.08f, 0.09f, 0.11f)
            }.build()
        )

        // 7. 3 Body kits (0=stock, 1=aero splitter+skirts, 2=widebody fenders+canards)
        val bodyKits: List<GlMesh?> = listOf(
            null,
            MeshBuilder().apply {
                addBox(0f, baseY + 0.08f, l * 0.50f, w * 0.98f, 0.05f, 0.24f, 0.12f, 0.13f, 0.15f)
                addBox(-w * 0.50f, baseY + 0.10f, 0f, 0.10f, 0.06f, l * 0.62f, 0.12f, 0.13f, 0.15f)
                addBox(w * 0.50f, baseY + 0.10f, 0f, 0.10f, 0.06f, l * 0.62f, 0.12f, 0.13f, 0.15f)
            }.build(),
            MeshBuilder().apply {
                addBox(0f, baseY + 0.07f, l * 0.51f, w * 1.06f, 0.06f, 0.28f, 0.10f, 0.11f, 0.13f)
                addBox(-w * 0.53f, baseY + 0.22f, l * 0.30f, 0.14f, 0.28f, 0.56f, 0.14f, 0.15f, 0.17f)
                addBox(w * 0.53f, baseY + 0.22f, l * 0.30f, 0.14f, 0.28f, 0.56f, 0.14f, 0.15f, 0.17f)
                addBox(-w * 0.53f, baseY + 0.22f, -l * 0.30f, 0.14f, 0.28f, 0.56f, 0.14f, 0.15f, 0.17f)
                addBox(w * 0.53f, baseY + 0.22f, -l * 0.30f, 0.14f, 0.28f, 0.56f, 0.14f, 0.15f, 0.17f)
            }.build()
        )

        // 8. Articulated Doors, Hood, Trunk (origin at hinge!)
        val leftDoor = MeshBuilder().apply {
            addBox(0f, 0f, -0.45f, 0.08f, 0.48f, 0.90f, 1f, 1f, 1f)
            addBox(0.05f, 0.08f, -0.68f, 0.03f, 0.05f, 0.14f, 0.15f, 0.15f, 0.17f)
        }.build()
        val rightDoor = MeshBuilder().apply {
            addBox(0f, 0f, -0.45f, 0.08f, 0.48f, 0.90f, 1f, 1f, 1f)
            addBox(-0.05f, 0.08f, -0.68f, 0.03f, 0.05f, 0.14f, 0.15f, 0.15f, 0.17f)
        }.build()
        val hood = MeshBuilder().apply {
            addBox(0f, 0.02f, 0.50f, w * 0.72f, 0.05f, 1.0f, 1f, 1f, 1f)
        }.build()
        val trunk = MeshBuilder().apply {
            addBox(0f, 0.02f, -0.38f, w * 0.70f, 0.05f, 0.76f, 1f, 1f, 1f)
        }.build()

        // 9. Detailed First-Person Cockpit Dash + Steering Wheel + 4 Interior Trim themes
        val dash = MeshBuilder().apply {
            // Main dashboard cowl
            addBox(0f, -0.18f, 0.42f, w * 0.86f, 0.24f, 0.38f, 0.12f, 0.13f, 0.15f)
            // Instrument binnacle + glowing digital gauges
            addBox(-0.34f, -0.02f, 0.36f, 0.42f, 0.16f, 0.10f, 0.06f, 0.07f, 0.09f)
            addBox(-0.34f, -0.02f, 0.305f, 0.34f, 0.10f, 0.01f, 0.08f, 0.72f, 0.95f)
            // Center infotainment screen
            addBox(0.05f, -0.03f, 0.32f, 0.24f, 0.14f, 0.04f, 0.06f, 0.35f, 0.48f)
            // Left & right A-pillars
            addSlopedBox(-w * 0.42f, 0.04f, 0.32f, 0.06f, 0.06f, 0.46f, 0.08f, 0.08f, -0.22f, 0.11f, 0.11f, 0.12f)
            addSlopedBox(w * 0.42f, 0.04f, 0.32f, 0.06f, 0.06f, 0.46f, 0.08f, 0.08f, -0.22f, 0.11f, 0.11f, 0.12f)
            // Rear-view mirror
            addBox(0f, 0.44f, 0.16f, 0.24f, 0.07f, 0.04f, 0.16f, 0.18f, 0.22f)
        }.build()

        val wheelMesh = MeshBuilder().apply {
            // Steering wheel rim segments
            val segs = 16
            val rad = 0.165f
            for (i in 0 until segs) {
                val a = (2.0 * PI * i / segs).toFloat()
                val px = cos(a) * rad
                val py = sin(a) * rad
                addBox(px, py, 0f, 0.034f, 0.034f, 0.03f, 0.14f, 0.14f, 0.16f)
            }
            // Top center stripe
            addBox(0f, rad, 0f, 0.03f, 0.038f, 0.034f, 0.95f, 0.22f, 0.15f)
            // Spokes & center horn pad
            addBox(0f, 0f, 0f, 0.10f, 0.08f, 0.04f, 0.18f, 0.19f, 0.22f)
            addBox(-0.08f, 0f, 0f, 0.14f, 0.03f, 0.02f, 0.55f, 0.58f, 0.62f)
            addBox(0.08f, 0f, 0f, 0.14f, 0.03f, 0.02f, 0.55f, 0.58f, 0.62f)
            addBox(0f, -0.08f, 0f, 0.03f, 0.14f, 0.02f, 0.55f, 0.58f, 0.62f)
        }.build()

        val interiors = listOf(
            Triple(0.14f, 0.14f, 0.16f), // Obsidian Charcoal
            Triple(0.45f, 0.24f, 0.12f), // Saddle Tan Leather
            Triple(0.68f, 0.10f, 0.14f), // Motorsport Crimson
            Triple(0.84f, 0.82f, 0.76f)  // Cream Ivory Luxury
        ).map { (ir, ig, ib) ->
            MeshBuilder().apply {
                addBox(-0.34f, -0.35f, -0.05f, 0.44f, 0.42f, 0.52f, ir, ig, ib)
                addBox(0.34f, -0.35f, -0.05f, 0.44f, 0.42f, 0.52f, ir, ig, ib)
                addBox(0f, -0.26f, 0.10f, 0.18f, 0.14f, 0.68f, ir * 0.7f, ig * 0.7f, ib * 0.7f)
            }.build()
        }

        return CarRig(
            bodyMesh = body.build(),
            trimMesh = trim.build(),
            glassMesh = glass.build(),
            headlightMesh = hl.build(),
            brakeLightMesh = bl.build(),
            reverseLightMesh = rl.build(),
            leftIndicatorMesh = indL.build(),
            rightIndicatorMesh = indR.build(),
            wheelMeshes = wheels,
            spoilerMeshes = spoilers,
            bodyKitMeshes = bodyKits,
            leftDoorMesh = leftDoor,
            rightDoorMesh = rightDoor,
            hoodMesh = hood,
            trunkMesh = trunk,
            cockpitDashMesh = dash,
            steeringWheelMesh = wheelMesh,
            interiorTrimMeshes = interiors
        )
    }
}
