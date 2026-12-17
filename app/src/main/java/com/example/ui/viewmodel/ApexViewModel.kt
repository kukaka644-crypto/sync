package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ControlSettings
import com.example.data.GarageDataSource
import com.example.data.SettingsPreferences
import com.example.model.CameraViewMode
import com.example.model.GarageVehicle
import com.example.model.LightingMode
import com.example.model.RaceRecord
import com.example.model.SteeringMode
import com.example.model.UpgradeType
import com.example.model.UserProfile
import com.example.model.VehicleCatalog
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class GarageSnapshot(
    val profile: UserProfile,
    val ownedVehicles: Map<String, GarageVehicle>,
    val records: List<RaceRecord>
)

class ApexViewModel(
    private val repository: GarageDataSource,
    private val settingsPrefs: SettingsPreferences,
    private val currentUserId: String,
    private val displayName: String?
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val settingsState: StateFlow<ControlSettings> = settingsPrefs.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ControlSettings()
        )

    val garageState: StateFlow<UiState<GarageSnapshot>> = combine(
        repository.observeProfile(currentUserId),
        repository.observeGarageVehicles(currentUserId),
        repository.observeRaceRecords(currentUserId)
    ) { profile, vehicles, records ->
        if (profile == null) {
            UiState.Loading
        } else {
            val mapped = vehicles.associateBy { it.vehicleId }
            UiState.Success(
                GarageSnapshot(
                    profile = profile,
                    ownedVehicles = mapped,
                    records = records
                )
            )
        }
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing garage snapshot", rootError)
        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load player garage"))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    init {
        viewModelScope.launch {
            repository.ensurePlayerInitialized(currentUserId, displayName)
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Unable to initialize profile"
                }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun selectVehicle(vehicleId: String) {
        viewModelScope.launch {
            repository.selectVehicle(currentUserId, vehicleId)
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Could not switch vehicle"
                }
        }
    }

    fun purchaseVehicle(vehicleId: String) {
        val spec = VehicleCatalog.specById(vehicleId)
        viewModelScope.launch {
            repository.purchaseVehicle(currentUserId, vehicleId, spec.price)
                .onSuccess {
                    _statusMessage.value = "${spec.name} added to your garage!"
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Purchase failed"
                }
        }
    }

    fun upgradeVehicle(vehicleId: String, upgradeType: UpgradeType, currentLevel: Int) {
        if (currentLevel >= 5) return
        val nextLevel = currentLevel + 1
        val cost = upgradeType.levelCost(currentLevel)
        viewModelScope.launch {
            repository.upgradeVehicle(currentUserId, vehicleId, upgradeType, nextLevel, cost)
                .onSuccess {
                    _statusMessage.value = "${upgradeType.label} upgraded to Stage $nextLevel"
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Upgrade failed"
                }
        }
    }

    fun customizeVehicle(
        vehicleId: String,
        paintId: String,
        rimId: String,
        aeroLevel: Int,
        underglowId: String
    ) {
        viewModelScope.launch {
            repository.customizeVehicle(currentUserId, vehicleId, paintId, rimId, aeroLevel, underglowId)
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Customization update failed"
                }
        }
    }

    fun submitRaceResult(
        record: RaceRecord,
        isWin: Boolean,
        distanceKm: Double
    ) {
        viewModelScope.launch {
            repository.recordRaceSession(currentUserId, record, isWin, distanceKm)
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to save race telemetry"
                }
        }
    }

    fun updateSteeringMode(mode: SteeringMode) {
        viewModelScope.launch { settingsPrefs.setSteeringMode(mode) }
    }

    fun updateLightingMode(mode: LightingMode) {
        viewModelScope.launch { settingsPrefs.setLightingMode(mode) }
    }

    fun updateCameraViewMode(mode: CameraViewMode) {
        viewModelScope.launch { settingsPrefs.setCameraViewMode(mode) }
    }

    fun updateSensitivity(value: Float) {
        viewModelScope.launch { settingsPrefs.setSensitivity(value) }
    }

    fun updateTractionAssist(enabled: Boolean) {
        viewModelScope.launch { settingsPrefs.setTractionAssist(enabled) }
    }

    fun updateCameraZoom(zoom: Float) {
        viewModelScope.launch { settingsPrefs.setCameraZoom(zoom) }
    }

    fun updateHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsPrefs.setHapticsEnabled(enabled) }
    }

    private companion object {
        const val TAG = "ApexVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
