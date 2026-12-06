package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ControlMode
import com.example.data.model.GraphicsQuality
import com.example.data.model.MissionProgress
import com.example.data.model.OwnedCar
import com.example.data.model.TransmissionMode
import com.example.data.model.UserProfile
import com.example.data.model.VehicleCatalog
import com.example.data.model.VehicleSpec
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class GameRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeGarage(userId: String): Flow<List<OwnedCar>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val colRef = db.collection("users").document(userId).collection("garage")
        emitAll(
            colRef.snapshots()
                .map { snap -> snap.toObjects(OwnedCar::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeMissions(userId: String): Flow<List<MissionProgress>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val colRef = db.collection("users").document(userId).collection("missions")
        emitAll(
            colRef.snapshots()
                .map { snap -> snap.toObjects(MissionProgress::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureInitialized(userId: String, rawDisplayName: String?): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userRef = db.collection("users").document(userId)
            val existing = userRef.get().await()
            if (!existing.exists()) {
                val safeName = (rawDisplayName ?: "Apex Driver").trim().ifEmpty { "Apex Driver" }.take(50)
                val starterSports = VehicleCatalog.byId("sports_gt")
                val starterMehran = VehicleCatalog.byId("pak_mehran")

                val batch = db.batch()
                batch.set(
                    userRef,
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "credits" to 35000L,
                        "xp" to 0L,
                        "selectedCarId" to "starter_sports",
                        "graphicsQuality" to GraphicsQuality.HIGH.name,
                        "masterVolume" to 0.85,
                        "musicVolume" to 0.55,
                        "sfxVolume" to 0.90,
                        "controlMode" to ControlMode.WHEEL.name,
                        "transmissionMode" to TransmissionMode.AUTOMATIC.name,
                        "absEnabled" to true,
                        "tcsEnabled" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    userRef.collection("garage").document("starter_sports"),
                    buildCarMap(uid, starterSports)
                )
                batch.set(
                    userRef.collection("garage").document("starter_mehran"),
                    buildCarMap(uid, starterMehran)
                )
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun buildCarMap(uid: String, spec: VehicleSpec): Map<String, Any> = mapOf(
        "userId" to uid,
        "modelId" to spec.modelId,
        "paintColor" to spec.defaultColor,
        "rimStyle" to 0,
        "spoilerStyle" to if (spec.category.name in listOf("SPORTS", "SUPERCAR", "RACING")) 1 else 0,
        "bodyKit" to 0,
        "interiorTrim" to 0,
        "windowTint" to 1,
        "neonColor" to "NONE",
        "engineLevel" to 1,
        "brakesLevel" to 1,
        "suspensionLevel" to 1,
        "damage" to 0.0,
        "fuel" to 1.0,
        "odometerKm" to 0.0,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    suspend fun selectCar(userId: String, carId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(carId.isNotBlank())
            db.collection("users").document(uid).update(
                mapOf(
                    "selectedCarId" to carId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun buyCar(userId: String, spec: VehicleSpec, currentCredits: Long): Result<String> {
        val path = "users/$userId/garage"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(currentCredits >= spec.price) { "Insufficient credits" }
            val carId = "car_${spec.modelId}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
            val newCredits = (currentCredits - spec.price).coerceAtLeast(0L)
            val userRef = db.collection("users").document(uid)
            val batch = db.batch()
            batch.set(userRef.collection("garage").document(carId), buildCarMap(uid, spec))
            batch.update(
                userRef,
                mapOf(
                    "credits" to newCredits,
                    "selectedCarId" to carId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(carId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sellCar(
        userId: String,
        carId: String,
        resaleValue: Long,
        currentCredits: Long,
        nextSelectedCarId: String
    ): Result<Unit> {
        val path = "users/$userId/garage/$carId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(nextSelectedCarId.isNotBlank())
            val userRef = db.collection("users").document(uid)
            val batch = db.batch()
            batch.delete(userRef.collection("garage").document(carId))
            batch.update(
                userRef,
                mapOf(
                    "credits" to (currentCredits + resaleValue).coerceAtMost(100_000_000L),
                    "selectedCarId" to nextSelectedCarId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun customizeCar(
        userId: String,
        carId: String,
        paintColor: String,
        rimStyle: Int,
        spoilerStyle: Int,
        bodyKit: Int,
        interiorTrim: Int,
        windowTint: Int,
        neonColor: String
    ): Result<Unit> {
        val path = "users/$userId/garage/$carId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(paintColor.matches(Regex("^#[0-9A-Fa-f]{6}$")))
            require(neonColor == "NONE" || neonColor.matches(Regex("^#[0-9A-Fa-f]{6}$")))
            db.collection("users").document(uid).collection("garage").document(carId).update(
                mapOf(
                    "paintColor" to paintColor,
                    "rimStyle" to rimStyle.coerceIn(0, 4),
                    "spoilerStyle" to spoilerStyle.coerceIn(0, 3),
                    "bodyKit" to bodyKit.coerceIn(0, 2),
                    "interiorTrim" to interiorTrim.coerceIn(0, 3),
                    "windowTint" to windowTint.coerceIn(0, 3),
                    "neonColor" to neonColor,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun upgradeCar(
        userId: String,
        carId: String,
        engineLevel: Int,
        brakesLevel: Int,
        suspensionLevel: Int,
        newCredits: Long
    ): Result<Unit> {
        val path = "users/$userId/garage/$carId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userRef = db.collection("users").document(uid)
            val batch = db.batch()
            batch.update(
                userRef.collection("garage").document(carId),
                mapOf(
                    "engineLevel" to engineLevel.coerceIn(1, 5),
                    "brakesLevel" to brakesLevel.coerceIn(1, 5),
                    "suspensionLevel" to suspensionLevel.coerceIn(1, 5),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "credits" to newCredits.coerceIn(0L, 100_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun repairAndRefuelCar(
        userId: String,
        carId: String,
        newCredits: Long
    ): Result<Unit> {
        val path = "users/$userId/garage/$carId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userRef = db.collection("users").document(uid)
            val batch = db.batch()
            batch.update(
                userRef.collection("garage").document(carId),
                mapOf(
                    "damage" to 0.0,
                    "fuel" to 1.0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "credits" to newCredits.coerceIn(0L, 100_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveDriveTelemetry(
        userId: String,
        carId: String,
        damage: Double,
        fuel: Double,
        odometerKm: Double,
        newCredits: Long,
        newXp: Long
    ): Result<Unit> {
        val path = "users/$userId/garage/$carId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userRef = db.collection("users").document(uid)
            val batch = db.batch()
            batch.update(
                userRef.collection("garage").document(carId),
                mapOf(
                    "damage" to damage.coerceIn(0.0, 1.0),
                    "fuel" to fuel.coerceIn(0.0, 1.0),
                    "odometerKm" to odometerKm.coerceIn(0.0, 1_000_000.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "credits" to newCredits.coerceIn(0L, 100_000_000L),
                    "xp" to newXp.coerceIn(0L, 100_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveSettings(
        userId: String,
        graphicsQuality: GraphicsQuality,
        masterVolume: Double,
        musicVolume: Double,
        sfxVolume: Double,
        controlMode: ControlMode,
        transmissionMode: TransmissionMode,
        absEnabled: Boolean,
        tcsEnabled: Boolean
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).update(
                mapOf(
                    "graphicsQuality" to graphicsQuality.name,
                    "masterVolume" to masterVolume.coerceIn(0.0, 1.0),
                    "musicVolume" to musicVolume.coerceIn(0.0, 1.0),
                    "sfxVolume" to sfxVolume.coerceIn(0.0, 1.0),
                    "controlMode" to controlMode.name,
                    "transmissionMode" to transmissionMode.name,
                    "absEnabled" to absEnabled,
                    "tcsEnabled" to tcsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordMissionResult(
        userId: String,
        modeId: String,
        timeSec: Double,
        stars: Int,
        existingMission: MissionProgress?,
        newCredits: Long,
        newXp: Long
    ): Result<Unit> {
        val path = "users/$userId/missions/$modeId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userRef = db.collection("users").document(uid)
            val missionRef = userRef.collection("missions").document(modeId)
            val batch = db.batch()
            val clampedTime = timeSec.coerceIn(0.0, 86400.0)
            val clampedStars = stars.coerceIn(0, 3)

            if (existingMission == null) {
                batch.set(
                    missionRef,
                    mapOf(
                        "userId" to uid,
                        "modeId" to modeId,
                        "bestTimeSec" to clampedTime,
                        "stars" to clampedStars,
                        "completions" to 1,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val best = if (existingMission.bestTimeSec <= 0.0) clampedTime
                else if (clampedTime > 0.0) minOf(existingMission.bestTimeSec, clampedTime)
                else existingMission.bestTimeSec
                batch.update(
                    missionRef,
                    mapOf(
                        "bestTimeSec" to best,
                        "stars" to maxOf(existingMission.stars, clampedStars),
                        "completions" to (existingMission.completions + 1).coerceAtMost(100_000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.update(
                userRef,
                mapOf(
                    "credits" to newCredits.coerceIn(0L, 100_000_000L),
                    "xp" to newXp.coerceIn(0L, 100_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
