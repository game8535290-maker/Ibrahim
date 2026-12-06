package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ControlMode
import com.example.data.model.GameMode
import com.example.data.model.GraphicsQuality
import com.example.data.model.MissionProgress
import com.example.data.model.OwnedCar
import com.example.data.model.TransmissionMode
import com.example.data.model.UserProfile
import com.example.data.model.VehicleSpec
import com.example.data.repository.GameRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class GameViewModel(
    private val repository: GameRepository,
    val currentUserId: String,
    initialDisplayName: String?
) : ViewModel() {

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            Log.w(TAG, "Profile observe error", root)
            emit(UiState.Error(root.message ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val garageState: StateFlow<UiState<List<OwnedCar>>> = repository.observeGarage(currentUserId)
        .map<List<OwnedCar>, UiState<List<OwnedCar>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            Log.w(TAG, "Garage observe error", root)
            emit(UiState.Error(root.message ?: "Failed to load garage"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val missionsState: StateFlow<UiState<List<MissionProgress>>> = repository.observeMissions(currentUserId)
        .map<List<MissionProgress>, UiState<List<MissionProgress>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            Log.w(TAG, "Missions observe error", root)
            emit(UiState.Error(root.message ?: "Failed to load missions"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    init {
        viewModelScope.launch {
            val res = repository.ensureInitialized(currentUserId, initialDisplayName)
            res.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Cloud initialization failed"
            }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun selectCar(carId: String) {
        viewModelScope.launch {
            repository.selectCar(currentUserId, carId).onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to select vehicle"
            }
        }
    }

    fun buyCar(spec: VehicleSpec, profile: UserProfile) {
        if (profile.credits < spec.price) {
            _statusBanner.value = "Need ${spec.price - profile.credits} more CR to buy ${spec.name}"
            return
        }
        viewModelScope.launch {
            repository.buyCar(currentUserId, spec, profile.credits).onSuccess {
                _statusBanner.value = "Purchased ${spec.name}!"
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Purchase failed"
            }
        }
    }

    fun sellCar(car: OwnedCar, allOwned: List<OwnedCar>, profile: UserProfile) {
        if (allOwned.size <= 1) {
            _statusBanner.value = "You must keep at least 1 vehicle in your garage"
            return
        }
        val fallback = allOwned.first { it.id != car.id }.id
        val resale = (car.spec().price * 0.65).toLong().coerceAtLeast(1000L)
        viewModelScope.launch {
            repository.sellCar(currentUserId, car.id, resale, profile.credits, fallback).onSuccess {
                _statusBanner.value = "Sold ${car.spec().name} for +$resale CR"
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to sell car"
            }
        }
    }

    fun customizeCar(
        car: OwnedCar,
        paintColor: String = car.paintColor,
        rimStyle: Int = car.rimStyle,
        spoilerStyle: Int = car.spoilerStyle,
        bodyKit: Int = car.bodyKit,
        interiorTrim: Int = car.interiorTrim,
        windowTint: Int = car.windowTint,
        neonColor: String = car.neonColor
    ) {
        viewModelScope.launch {
            repository.customizeCar(
                currentUserId, car.id, paintColor, rimStyle, spoilerStyle, bodyKit, interiorTrim, windowTint, neonColor
            ).onFailure { _statusBanner.value = it.localizedMessage ?: "Customization save failed" }
        }
    }

    fun upgradePart(car: OwnedCar, part: String, profile: UserProfile) {
        val currentLvl = when (part) {
            "engine" -> car.engineLevel
            "brakes" -> car.brakesLevel
            else -> car.suspensionLevel
        }
        if (currentLvl >= 5) {
            _statusBanner.value = "Already at max Level 5"
            return
        }
        val cost = currentLvl * 2500L
        if (profile.credits < cost) {
            _statusBanner.value = "Need $cost CR for upgrade"
            return
        }
        val nextEng = if (part == "engine") currentLvl + 1 else car.engineLevel
        val nextBrk = if (part == "brakes") currentLvl + 1 else car.brakesLevel
        val nextSusp = if (part == "suspension") currentLvl + 1 else car.suspensionLevel

        viewModelScope.launch {
            repository.upgradeCar(currentUserId, car.id, nextEng, nextBrk, nextSusp, profile.credits - cost)
                .onSuccess { _statusBanner.value = "Upgraded $part to Level ${currentLvl + 1}!" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Upgrade failed" }
        }
    }

    fun repairAndRefuel(car: OwnedCar, profile: UserProfile) {
        val cost = ((car.damage * 1500.0) + ((1.0 - car.fuel) * 400.0)).toLong().coerceAtLeast(100L)
        if (profile.credits < cost) {
            _statusBanner.value = "Need $cost CR to service vehicle"
            return
        }
        viewModelScope.launch {
            repository.repairAndRefuelCar(currentUserId, car.id, profile.credits - cost)
                .onSuccess { _statusBanner.value = "Vehicle repaired & refueled!" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Service failed" }
        }
    }

    fun saveSettings(
        graphicsQuality: GraphicsQuality,
        masterVolume: Double,
        musicVolume: Double,
        sfxVolume: Double,
        controlMode: ControlMode,
        transmissionMode: TransmissionMode,
        absEnabled: Boolean,
        tcsEnabled: Boolean
    ) {
        viewModelScope.launch {
            repository.saveSettings(
                currentUserId,
                graphicsQuality,
                masterVolume,
                musicVolume,
                sfxVolume,
                controlMode,
                transmissionMode,
                absEnabled,
                tcsEnabled
            ).onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to save settings"
            }
        }
    }

    fun saveDriveEnd(
        car: OwnedCar,
        profile: UserProfile,
        damage: Float,
        fuel: Float,
        odometerKm: Float,
        bonusCredits: Long
    ) {
        viewModelScope.launch {
            repository.saveDriveTelemetry(
                userId = currentUserId,
                carId = car.id,
                damage = damage.toDouble(),
                fuel = fuel.toDouble(),
                odometerKm = odometerKm.toDouble(),
                newCredits = profile.credits + bonusCredits,
                newXp = profile.xp + (bonusCredits / 5L)
            )
        }
    }

    fun recordMissionComplete(
        mode: GameMode,
        elapsedSec: Float,
        stars: Int,
        rewardCredits: Int,
        existingMissions: List<MissionProgress>,
        profile: UserProfile,
        car: OwnedCar,
        damage: Float,
        fuel: Float,
        odometerKm: Float
    ) {
        val prev = existingMissions.firstOrNull { it.modeId == mode.id }
        viewModelScope.launch {
            repository.recordMissionResult(
                userId = currentUserId,
                modeId = mode.id,
                timeSec = elapsedSec.toDouble(),
                stars = stars,
                existingMission = prev,
                newCredits = profile.credits + rewardCredits,
                newXp = profile.xp + (rewardCredits / 4L)
            )
            repository.saveDriveTelemetry(
                userId = currentUserId,
                carId = car.id,
                damage = damage.toDouble(),
                fuel = fuel.toDouble(),
                odometerKm = odometerKm.toDouble(),
                newCredits = profile.credits + rewardCredits,
                newXp = profile.xp + (rewardCredits / 4L)
            )
        }
    }

    private companion object {
        const val TAG = "GameViewModel"
    }
}
