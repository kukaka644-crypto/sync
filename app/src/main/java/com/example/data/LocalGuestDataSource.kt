package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.GarageVehicle
import com.example.model.RaceRecord
import com.example.model.UpgradeType
import com.example.model.UserProfile
import com.example.model.VehicleCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.guestDataStore by preferencesDataStore(name = "apex_guest_account")

class LocalGuestDataSource(private val context: Context) : GarageDataSource {

    private object Keys {
        val DRIVER_NAME = stringPreferencesKey("guest_driver_name")
        val CREDITS = longPreferencesKey("guest_credits")
        val TOTAL_RACES = longPreferencesKey("guest_total_races")
        val TOTAL_WINS = longPreferencesKey("guest_total_wins")
        val BEST_LAP_MS = longPreferencesKey("guest_best_lap_ms")
        val OPEN_WORLD_KM = doublePreferencesKey("guest_open_world_km")
        val BEST_DRIFT = longPreferencesKey("guest_best_drift")
        val SELECTED_VEHICLE = stringPreferencesKey("guest_selected_vehicle")
        val VEHICLES_JSON = stringPreferencesKey("guest_vehicles_json")
        val RECORDS_JSON = stringPreferencesKey("guest_records_json")
    }

    override fun observeProfile(userId: String): Flow<UserProfile?> =
        context.guestDataStore.data.map { prefs ->
            UserProfile(
                id = userId,
                userId = userId,
                driverName = prefs[Keys.DRIVER_NAME] ?: "Guest Racer",
                credits = prefs[Keys.CREDITS] ?: 25000L,
                totalRaces = prefs[Keys.TOTAL_RACES] ?: 0L,
                totalWins = prefs[Keys.TOTAL_WINS] ?: 0L,
                bestLapMs = prefs[Keys.BEST_LAP_MS] ?: 0L,
                openWorldDistanceKm = prefs[Keys.OPEN_WORLD_KM] ?: 0.0,
                bestDriftScore = prefs[Keys.BEST_DRIFT] ?: 0L,
                selectedVehicleId = prefs[Keys.SELECTED_VEHICLE] ?: "vortex_gtr"
            )
        }

    override fun observeGarageVehicles(userId: String): Flow<List<GarageVehicle>> =
        context.guestDataStore.data.map { prefs ->
            parseVehicles(prefs[Keys.VEHICLES_JSON], userId)
        }

    override fun observeRaceRecords(userId: String): Flow<List<RaceRecord>> =
        context.guestDataStore.data.map { prefs ->
            parseRecords(prefs[Keys.RECORDS_JSON], userId)
        }

    override suspend fun ensurePlayerInitialized(userId: String, displayName: String?): Result<Unit> =
        runCatching {
            context.guestDataStore.edit { prefs ->
                if (!prefs.contains(Keys.CREDITS)) {
                    prefs[Keys.DRIVER_NAME] = displayName?.takeIf { it.isNotBlank() } ?: "Guest Racer"
                    prefs[Keys.CREDITS] = 25000L
                    prefs[Keys.TOTAL_RACES] = 0L
                    prefs[Keys.TOTAL_WINS] = 0L
                    prefs[Keys.BEST_LAP_MS] = 0L
                    prefs[Keys.OPEN_WORLD_KM] = 0.0
                    prefs[Keys.BEST_DRIFT] = 0L
                    prefs[Keys.SELECTED_VEHICLE] = "vortex_gtr"
                }
                val current = parseVehicles(prefs[Keys.VEHICLES_JSON], userId).associateBy { it.vehicleId }.toMutableMap()
                for (starterId in listOf("vortex_gtr", "kuroi_r1000")) {
                    if (!current.containsKey(starterId)) {
                        val spec = VehicleCatalog.specById(starterId)
                        current[starterId] = GarageVehicle(
                            id = starterId,
                            userId = userId,
                            vehicleId = starterId,
                            unlocked = true,
                            paintId = spec.defaultPaintId
                        )
                    }
                }
                prefs[Keys.VEHICLES_JSON] = encodeVehicles(current.values.toList())
            }
        }

    override suspend fun selectVehicle(userId: String, vehicleId: String): Result<Unit> =
        runCatching {
            require(vehicleId.isNotBlank()) { "Vehicle ID required." }
            context.guestDataStore.edit { prefs ->
                prefs[Keys.SELECTED_VEHICLE] = vehicleId
            }
        }

    override suspend fun purchaseVehicle(userId: String, vehicleId: String, price: Long): Result<Unit> =
        runCatching {
            val spec = VehicleCatalog.specById(vehicleId)
            context.guestDataStore.edit { prefs ->
                val curCredits = prefs[Keys.CREDITS] ?: 25000L
                if (curCredits < price) {
                    throw IllegalStateException("Not enough credits (need $price CR).")
                }
                val vehicles = parseVehicles(prefs[Keys.VEHICLES_JSON], userId).associateBy { it.vehicleId }.toMutableMap()
                vehicles[vehicleId] = GarageVehicle(
                    id = vehicleId,
                    userId = userId,
                    vehicleId = vehicleId,
                    unlocked = true,
                    paintId = spec.defaultPaintId
                )
                prefs[Keys.CREDITS] = curCredits - price
                prefs[Keys.SELECTED_VEHICLE] = vehicleId
                prefs[Keys.VEHICLES_JSON] = encodeVehicles(vehicles.values.toList())
            }
        }

    override suspend fun upgradeVehicle(
        userId: String,
        vehicleId: String,
        upgradeType: UpgradeType,
        newLevel: Int,
        cost: Long
    ): Result<Unit> = runCatching {
        require(newLevel in 1..5) { "Upgrade level must be 1..5." }
        context.guestDataStore.edit { prefs ->
            val curCredits = prefs[Keys.CREDITS] ?: 25000L
            if (curCredits < cost) {
                throw IllegalStateException("Not enough credits (need $cost CR).")
            }
            val vehicles = parseVehicles(prefs[Keys.VEHICLES_JSON], userId).associateBy { it.vehicleId }.toMutableMap()
            val existing = vehicles[vehicleId]
                ?: throw IllegalStateException("Vehicle must be unlocked before upgrading.")

            val updated = when (upgradeType) {
                UpgradeType.ENGINE -> existing.copy(engineLevel = newLevel.toLong())
                UpgradeType.TURBO -> existing.copy(turboLevel = newLevel.toLong())
                UpgradeType.TIRES -> existing.copy(tiresLevel = newLevel.toLong())
                UpgradeType.SUSPENSION -> existing.copy(suspensionLevel = newLevel.toLong())
                UpgradeType.NITRO -> existing.copy(nitroLevel = newLevel.toLong())
            }
            vehicles[vehicleId] = updated
            prefs[Keys.CREDITS] = curCredits - cost
            prefs[Keys.VEHICLES_JSON] = encodeVehicles(vehicles.values.toList())
        }
    }

    override suspend fun customizeVehicle(
        userId: String,
        vehicleId: String,
        paintId: String,
        rimId: String,
        aeroLevel: Int,
        underglowId: String
    ): Result<Unit> = runCatching {
        require(aeroLevel in 0..2) { "Aero level must be 0..2." }
        context.guestDataStore.edit { prefs ->
            val vehicles = parseVehicles(prefs[Keys.VEHICLES_JSON], userId).associateBy { it.vehicleId }.toMutableMap()
            val existing = vehicles[vehicleId]
                ?: throw IllegalStateException("Vehicle not unlocked.")
            vehicles[vehicleId] = existing.copy(
                paintId = paintId,
                rimId = rimId,
                aeroLevel = aeroLevel.toLong(),
                underglowId = underglowId
            )
            prefs[Keys.VEHICLES_JSON] = encodeVehicles(vehicles.values.toList())
        }
    }

    override suspend fun recordRaceSession(
        userId: String,
        record: RaceRecord,
        isWin: Boolean,
        distanceKm: Double
    ): Result<Unit> = runCatching {
        context.guestDataStore.edit { prefs ->
            val curCredits = prefs[Keys.CREDITS] ?: 25000L
            val curRaces = prefs[Keys.TOTAL_RACES] ?: 0L
            val curWins = prefs[Keys.TOTAL_WINS] ?: 0L
            val curBestLap = prefs[Keys.BEST_LAP_MS] ?: 0L
            val curOpenKm = prefs[Keys.OPEN_WORLD_KM] ?: 0.0
            val curBestDrift = prefs[Keys.BEST_DRIFT] ?: 0L

            val newBestLap = when {
                record.bestLapMs <= 0L -> curBestLap
                curBestLap == 0L -> record.bestLapMs
                else -> minOf(curBestLap, record.bestLapMs)
            }

            prefs[Keys.CREDITS] = curCredits + record.creditsEarned.coerceAtLeast(0L)
            prefs[Keys.TOTAL_RACES] = curRaces + 1L
            prefs[Keys.TOTAL_WINS] = curWins + if (isWin) 1L else 0L
            prefs[Keys.BEST_LAP_MS] = newBestLap
            prefs[Keys.OPEN_WORLD_KM] = curOpenKm + distanceKm.coerceAtLeast(0.0)
            prefs[Keys.BEST_DRIFT] = maxOf(curBestDrift, record.driftScore)

            val records = parseRecords(prefs[Keys.RECORDS_JSON], userId).toMutableList()
            val newRec = record.copy(
                id = "guest_rec_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                userId = userId
            )
            records.add(0, newRec)
            prefs[Keys.RECORDS_JSON] = encodeRecords(records.take(25))
        }
    }

    private fun parseVehicles(raw: String?, userId: String): List<GarageVehicle> {
        if (raw.isNullOrBlank()) {
            return listOf("vortex_gtr", "kuroi_r1000").map { id ->
                val spec = VehicleCatalog.specById(id)
                GarageVehicle(
                    id = id,
                    userId = userId,
                    vehicleId = id,
                    unlocked = true,
                    paintId = spec.defaultPaintId
                )
            }
        }
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val vehId = o.optString("vehicleId", "")
                    if (vehId.isNotBlank()) {
                        add(
                            GarageVehicle(
                                id = vehId,
                                userId = userId,
                                vehicleId = vehId,
                                unlocked = o.optBoolean("unlocked", true),
                                paintId = o.optString("paintId", "rosso_corsa"),
                                rimId = o.optString("rimId", "track_forged"),
                                aeroLevel = o.optLong("aeroLevel", 0L),
                                underglowId = o.optString("underglowId", "none"),
                                engineLevel = o.optLong("engineLevel", 1L),
                                turboLevel = o.optLong("turboLevel", 1L),
                                tiresLevel = o.optLong("tiresLevel", 1L),
                                suspensionLevel = o.optLong("suspensionLevel", 1L),
                                nitroLevel = o.optLong("nitroLevel", 1L)
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeVehicles(vehicles: List<GarageVehicle>): String {
        val arr = JSONArray()
        for (v in vehicles) {
            arr.put(
                JSONObject().apply {
                    put("vehicleId", v.vehicleId)
                    put("unlocked", v.unlocked)
                    put("paintId", v.paintId)
                    put("rimId", v.rimId)
                    put("aeroLevel", v.aeroLevel)
                    put("underglowId", v.underglowId)
                    put("engineLevel", v.engineLevel)
                    put("turboLevel", v.turboLevel)
                    put("tiresLevel", v.tiresLevel)
                    put("suspensionLevel", v.suspensionLevel)
                    put("nitroLevel", v.nitroLevel)
                }
            )
        }
        return arr.toString()
    }

    private fun parseRecords(raw: String?, userId: String): List<RaceRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        RaceRecord(
                            id = o.optString("id", "rec_$i"),
                            userId = userId,
                            mode = o.optString("mode", "CIRCUIT_CAR"),
                            vehicleId = o.optString("vehicleId", "vortex_gtr"),
                            position = o.optLong("position", 1L),
                            bestLapMs = o.optLong("bestLapMs", 0L),
                            totalTimeMs = o.optLong("totalTimeMs", 0L),
                            topSpeedKmh = o.optLong("topSpeedKmh", 0L),
                            driftScore = o.optLong("driftScore", 0L),
                            creditsEarned = o.optLong("creditsEarned", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeRecords(records: List<RaceRecord>): String {
        val arr = JSONArray()
        for (r in records) {
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("mode", r.mode)
                    put("vehicleId", r.vehicleId)
                    put("position", r.position)
                    put("bestLapMs", r.bestLapMs)
                    put("totalTimeMs", r.totalTimeMs)
                    put("topSpeedKmh", r.topSpeedKmh)
                    put("driftScore", r.driftScore)
                    put("creditsEarned", r.creditsEarned)
                }
            )
        }
        return arr.toString()
    }
}
