package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VehicleCategory(val label: String) {
    SPORTS("Sports Car"),
    LUXURY("Luxury Sedan"),
    SUV("SUV"),
    SUPERCAR("Supercar"),
    PICKUP("Pickup Truck"),
    RACING("Racing Car"),
    CLASSIC("Classic Car"),
    ELECTRIC("Electric EV"),
    PAKISTANI_CAR("Pakistani Compact"),
    PAKISTANI_TRUCK("Pakistani Truck")
}

enum class Drivetrain { RWD, FWD, AWD }

enum class GraphicsQuality(val label: String, val renderScale: Float, val particleCount: Int, val drawDistance: Float) {
    LOW("Low", 0.72f, 45, 220f),
    MEDIUM("Medium", 0.85f, 90, 320f),
    HIGH("High", 1.0f, 150, 440f),
    ULTRA("Ultra", 1.0f, 240, 560f);

    companion object {
        fun fromRaw(raw: String?): GraphicsQuality =
            entries.firstOrNull { it.name == raw } ?: HIGH
    }
}

enum class ControlMode(val label: String) {
    WHEEL("Steering Wheel"),
    ARROWS("Left / Right Arrows");

    companion object {
        fun fromRaw(raw: String?): ControlMode =
            entries.firstOrNull { it.name == raw } ?: WHEEL
    }
}

enum class TransmissionMode(val label: String) {
    AUTOMATIC("Automatic"),
    MANUAL("Manual");

    companion object {
        fun fromRaw(raw: String?): TransmissionMode =
            entries.firstOrNull { it.name == raw } ?: AUTOMATIC
    }
}

enum class WeatherType(val label: String) {
    SUNNY("Clear Sunny"),
    CLOUDY("Overcast Clouds"),
    FOG("Dense Fog"),
    RAIN("Heavy Rain"),
    THUNDERSTORM("Thunderstorm")
}

enum class CameraMode(val label: String, val shortLabel: String) {
    THIRD_PERSON("Third-Person Chase", "CHASE"),
    COCKPIT("Realistic Cockpit", "COCKPIT"),
    FIRST_PERSON("First-Person Driver", "DRIVER"),
    BUMPER("Front Bumper", "BUMPER"),
    CINEMATIC("Cinematic Follow", "CINE"),
    FREE_ORBIT("Free Orbit Camera", "FREE")
}

enum class GameMode(
    val id: String,
    val title: String,
    val subtitle: String,
    val rewardCredits: Int,
    val targetTimeSec: Float
) {
    FREE_ROAM("free_roam", "Open World Free Roam", "Explore city, highways, mountains, tunnels & villages", 500, 0f),
    DRIFT_CHALLENGE("drift_challenge", "VIP Drift Challenge", "Chain high-angle drifts across city corners for target score", 5500, 75f),
    CAREER("career", "Career Grand Tour", "Complete multi-checkpoint urban & highway tour", 4500, 110f),
    RACING("racing", "Street Circuit Race", "Battle 4 AI rivals across the downtown & bridge loop", 6500, 95f),
    PARKING("parking", "Precision Parking", "Thread tight mall & lot bays without scraping", 2800, 55f),
    DRIVING_SCHOOL("driving_school", "Driving Academy", "Obey signals, lane changes & clean braking zones", 2400, 75f),
    HIGHWAY("highway", "Coastal Highway Run", "High-speed expressway sprint through traffic", 3600, 70f),
    OFFROAD("offroad", "Mountain & Forest Trail", "Conquer dirt climbs, river banks & mud", 4200, 90f),
    TIME_TRIAL("time_trial", "Apex Time Attack", "Beat the clock across technical sectors", 5000, 65f),
    DELIVERY("delivery", "Cargo Express Delivery", "Transport fragile goods from depot to market", 3800, 85f),
    TAXI("taxi", "Metro Taxi Dispatch", "Pick up passengers & drop at mall, station, village", 3200, 80f)
}

data class VehicleSpec(
    val modelId: String,
    val name: String,
    val category: VehicleCategory,
    val price: Long,
    val defaultColor: String,
    val massKg: Float,
    val maxHorsepower: Float,
    val topSpeedKmh: Float,
    val gripFactor: Float,
    val suspensionStiffness: Float,
    val suspensionHeight: Float,
    val lengthMeters: Float,
    val widthMeters: Float,
    val heightMeters: Float,
    val drivetrain: Drivetrain,
    val enginePitchBaseHz: Float,
    val engineCylinders: Int,
    val isElectric: Boolean = false,
    val isTruckArt: Boolean = false,
    val description: String
)

object VehicleCatalog {
    val all: List<VehicleSpec> = listOf(
        VehicleSpec(
            modelId = "sports_gt",
            name = "Apex Veloce GT",
            category = VehicleCategory.SPORTS,
            price = 22000L,
            defaultColor = "#E11D48",
            massKg = 1420f,
            maxHorsepower = 385f,
            topSpeedKmh = 278f,
            gripFactor = 1.08f,
            suspensionStiffness = 1.1f,
            suspensionHeight = 0.24f,
            lengthMeters = 4.45f,
            widthMeters = 1.90f,
            heightMeters = 1.28f,
            drivetrain = Drivetrain.RWD,
            enginePitchBaseHz = 76f,
            engineCylinders = 6,
            description = "Balanced twin-turbo coupe built for crisp cornering and controlled drifts."
        ),
        VehicleSpec(
            modelId = "pak_mehran",
            name = "Mehran Classic VX",
            category = VehicleCategory.PAKISTANI_CAR,
            price = 6500L,
            defaultColor = "#F1F5F9",
            massKg = 740f,
            maxHorsepower = 72f,
            topSpeedKmh = 142f,
            gripFactor = 0.90f,
            suspensionStiffness = 0.78f,
            suspensionHeight = 0.27f,
            lengthMeters = 3.35f,
            widthMeters = 1.52f,
            heightMeters = 1.42f,
            drivetrain = Drivetrain.FWD,
            enginePitchBaseHz = 95f,
            engineCylinders = 3,
            description = "Iconic Pakistani compact hatchback—featherweight, nimble in bazaar traffic, unstoppable spirit."
        ),
        VehicleSpec(
            modelId = "pak_bedford",
            name = "Lahore Express Bedford",
            category = VehicleCategory.PAKISTANI_TRUCK,
            price = 34000L,
            defaultColor = "#0EA5E9",
            massKg = 5400f,
            maxHorsepower = 310f,
            topSpeedKmh = 136f,
            gripFactor = 0.86f,
            suspensionStiffness = 0.75f,
            suspensionHeight = 0.44f,
            lengthMeters = 6.95f,
            widthMeters = 2.42f,
            heightMeters = 2.95f,
            drivetrain = Drivetrain.RWD,
            enginePitchBaseHz = 44f,
            engineCylinders = 6,
            isTruckArt = true,
            description = "Hand-painted Pakistani highway truck with ornate crown, vibrant motifs, and thunderous diesel torque."
        ),
        VehicleSpec(
            modelId = "luxury_sedan",
            name = "Sovereign L760",
            category = VehicleCategory.LUXURY,
            price = 48000L,
            defaultColor = "#1E293B",
            massKg = 1980f,
            maxHorsepower = 460f,
            topSpeedKmh = 262f,
            gripFactor = 1.05f,
            suspensionStiffness = 0.88f,
            suspensionHeight = 0.26f,
            lengthMeters = 5.10f,
            widthMeters = 1.95f,
            heightMeters = 1.44f,
            drivetrain = Drivetrain.AWD,
            enginePitchBaseHz = 62f,
            engineCylinders = 8,
            description = "Whisper-quiet adaptive air suspension and effortless twin-turbo V8 highway composure."
        ),
        VehicleSpec(
            modelId = "suv_titan",
            name = "Atlas Overland 4x4",
            category = VehicleCategory.SUV,
            price = 39000L,
            defaultColor = "#15803D",
            massKg = 2350f,
            maxHorsepower = 410f,
            topSpeedKmh = 218f,
            gripFactor = 1.02f,
            suspensionStiffness = 0.82f,
            suspensionHeight = 0.38f,
            lengthMeters = 4.92f,
            widthMeters = 2.04f,
            heightMeters = 1.82f,
            drivetrain = Drivetrain.AWD,
            enginePitchBaseHz = 56f,
            engineCylinders = 8,
            description = "Long-travel off-road 4WD suspension engineered for mountain trails and river crossings."
        ),
        VehicleSpec(
            modelId = "pickup_ranger",
            name = "Sierra Trail Hauler",
            category = VehicleCategory.PICKUP,
            price = 31000L,
            defaultColor = "#D97706",
            massKg = 2240f,
            maxHorsepower = 390f,
            topSpeedKmh = 205f,
            gripFactor = 0.98f,
            suspensionStiffness = 0.84f,
            suspensionHeight = 0.36f,
            lengthMeters = 5.35f,
            widthMeters = 2.02f,
            heightMeters = 1.78f,
            drivetrain = Drivetrain.AWD,
            enginePitchBaseHz = 54f,
            engineCylinders = 6,
            description = "Heavy-duty crew-cab pickup with torque-rich hauling power and off-road bite."
        ),
        VehicleSpec(
            modelId = "classic_pony",
            name = "1969 Stallion V8",
            category = VehicleCategory.CLASSIC,
            price = 42000L,
            defaultColor = "#B91C1C",
            massKg = 1540f,
            maxHorsepower = 425f,
            topSpeedKmh = 248f,
            gripFactor = 0.92f,
            suspensionStiffness = 0.90f,
            suspensionHeight = 0.25f,
            lengthMeters = 4.72f,
            widthMeters = 1.88f,
            heightMeters = 1.33f,
            drivetrain = Drivetrain.RWD,
            enginePitchBaseHz = 58f,
            engineCylinders = 8,
            description = "Classic iron-block muscle fastback with big-block rumble and smoky rear-wheel slides."
        ),
        VehicleSpec(
            modelId = "ev_photon",
            name = "Voltura Photon S",
            category = VehicleCategory.ELECTRIC,
            price = 64000L,
            defaultColor = "#06B6D4",
            massKg = 1860f,
            maxHorsepower = 670f,
            topSpeedKmh = 295f,
            gripFactor = 1.15f,
            suspensionStiffness = 1.15f,
            suspensionHeight = 0.22f,
            lengthMeters = 4.68f,
            widthMeters = 1.94f,
            heightMeters = 1.32f,
            drivetrain = Drivetrain.AWD,
            enginePitchBaseHz = 180f,
            engineCylinders = 0,
            isElectric = true,
            description = "Dual-motor electric hyper-sedan delivering instant 0-100 launch and futuristic whine."
        ),
        VehicleSpec(
            modelId = "supercar_apex",
            name = "Valkyrie X12 Carbon",
            category = VehicleCategory.SUPERCAR,
            price = 125000L,
            defaultColor = "#F97316",
            massKg = 1340f,
            maxHorsepower = 790f,
            topSpeedKmh = 345f,
            gripFactor = 1.24f,
            suspensionStiffness = 1.32f,
            suspensionHeight = 0.19f,
            lengthMeters = 4.58f,
            widthMeters = 2.02f,
            heightMeters = 1.14f,
            drivetrain = Drivetrain.AWD,
            enginePitchBaseHz = 88f,
            engineCylinders = 12,
            description = "Mid-engine V12 flagship with active aero, razor-sharp steering, and blistering top speed."
        ),
        VehicleSpec(
            modelId = "race_formula",
            name = "Apex R9 Prototype",
            category = VehicleCategory.RACING,
            price = 180000L,
            defaultColor = "#3B82F6",
            massKg = 980f,
            maxHorsepower = 860f,
            topSpeedKmh = 368f,
            gripFactor = 1.42f,
            suspensionStiffness = 1.55f,
            suspensionHeight = 0.16f,
            lengthMeters = 4.75f,
            widthMeters = 1.98f,
            heightMeters = 1.04f,
            drivetrain = Drivetrain.RWD,
            enginePitchBaseHz = 104f,
            engineCylinders = 10,
            description = "Full track-spec endurance prototype with massive downforce and sequential gearbox."
        )
    )

    fun byId(modelId: String): VehicleSpec =
        all.firstOrNull { it.modelId == modelId } ?: all.first()
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Apex Driver",
    val credits: Long = 25000L,
    val xp: Long = 0L,
    val selectedCarId: String = "starter_sports",
    val graphicsQuality: String = GraphicsQuality.HIGH.name,
    val masterVolume: Double = 0.85,
    val musicVolume: Double = 0.55,
    val sfxVolume: Double = 0.90,
    val controlMode: String = ControlMode.WHEEL.name,
    val transmissionMode: String = TransmissionMode.AUTOMATIC.name,
    val absEnabled: Boolean = true,
    val tcsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OwnedCar(
    @DocumentId val id: String = "",
    val userId: String = "",
    val modelId: String = "sports_gt",
    val paintColor: String = "#E11D48",
    val rimStyle: Int = 0,
    val spoilerStyle: Int = 1,
    val bodyKit: Int = 0,
    val interiorTrim: Int = 0,
    val windowTint: Int = 1,
    val neonColor: String = "NONE",
    val engineLevel: Int = 1,
    val brakesLevel: Int = 1,
    val suspensionLevel: Int = 1,
    val damage: Double = 0.0,
    val fuel: Double = 1.0,
    val odometerKm: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun spec(): VehicleSpec = VehicleCatalog.byId(modelId)
}

@Keep
@IgnoreExtraProperties
data class MissionProgress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val modeId: String = "",
    val bestTimeSec: Double = 0.0,
    val stars: Int = 0,
    val completions: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
