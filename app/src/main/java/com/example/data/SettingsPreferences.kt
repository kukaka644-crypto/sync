package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CameraViewMode
import com.example.model.LightingMode
import com.example.model.SteeringMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.apexPrefsDataStore by preferencesDataStore(name = "apex_drive_settings")

data class ControlSettings(
    val steeringMode: SteeringMode = SteeringMode.TAP_BUTTONS,
    val lightingMode: LightingMode = LightingMode.DUSK,
    val cameraViewMode: CameraViewMode = CameraViewMode.CHASE_FAR,
    val steeringSensitivity: Float = 1.0f,
    val tractionAssist: Boolean = true,
    val cameraZoom: Float = 1.0f,
    val hapticsEnabled: Boolean = true
)

class SettingsPreferences(private val context: Context) {
    private object Keys {
        val STEERING_MODE = stringPreferencesKey("steering_mode")
        val LIGHTING_MODE = stringPreferencesKey("lighting_mode")
        val CAMERA_VIEW_MODE = stringPreferencesKey("camera_view_mode")
        val SENSITIVITY = floatPreferencesKey("steering_sensitivity")
        val TRACTION_ASSIST = booleanPreferencesKey("traction_assist")
        val CAMERA_ZOOM = floatPreferencesKey("camera_zoom")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
    }

    val settingsFlow: Flow<ControlSettings> = context.apexPrefsDataStore.data.map { prefs ->
        val lightRaw = prefs[Keys.LIGHTING_MODE] ?: LightingMode.DUSK.name
        val camRaw = prefs[Keys.CAMERA_VIEW_MODE] ?: CameraViewMode.CHASE_FAR.name
        ControlSettings(
            steeringMode = SteeringMode.TAP_BUTTONS,
            lightingMode = LightingMode.entries.firstOrNull { it.name == lightRaw } ?: LightingMode.DUSK,
            cameraViewMode = CameraViewMode.entries.firstOrNull { it.name == camRaw } ?: CameraViewMode.CHASE_FAR,
            steeringSensitivity = (prefs[Keys.SENSITIVITY] ?: 1.0f).coerceIn(0.6f, 1.5f),
            tractionAssist = prefs[Keys.TRACTION_ASSIST] ?: true,
            cameraZoom = (prefs[Keys.CAMERA_ZOOM] ?: 1.0f).coerceIn(0.75f, 1.35f),
            hapticsEnabled = prefs[Keys.HAPTICS] ?: true
        )
    }

    suspend fun setSteeringMode(mode: SteeringMode) {
        context.apexPrefsDataStore.edit { it[Keys.STEERING_MODE] = mode.name }
    }

    suspend fun setLightingMode(mode: LightingMode) {
        context.apexPrefsDataStore.edit { it[Keys.LIGHTING_MODE] = mode.name }
    }

    suspend fun setCameraViewMode(mode: CameraViewMode) {
        context.apexPrefsDataStore.edit { it[Keys.CAMERA_VIEW_MODE] = mode.name }
    }

    suspend fun setSensitivity(value: Float) {
        context.apexPrefsDataStore.edit { it[Keys.SENSITIVITY] = value.coerceIn(0.6f, 1.5f) }
    }

    suspend fun setTractionAssist(enabled: Boolean) {
        context.apexPrefsDataStore.edit { it[Keys.TRACTION_ASSIST] = enabled }
    }

    suspend fun setCameraZoom(zoom: Float) {
        context.apexPrefsDataStore.edit { it[Keys.CAMERA_ZOOM] = zoom.coerceIn(0.75f, 1.35f) }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.apexPrefsDataStore.edit { it[Keys.HAPTICS] = enabled }
    }
}
