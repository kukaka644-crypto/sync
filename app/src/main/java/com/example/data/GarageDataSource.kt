package com.example.data

import com.example.model.GarageVehicle
import com.example.model.RaceRecord
import com.example.model.UpgradeType
import com.example.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface GarageDataSource {
    fun observeProfile(userId: String): Flow<UserProfile?>
    fun observeGarageVehicles(userId: String): Flow<List<GarageVehicle>>
    fun observeRaceRecords(userId: String): Flow<List<RaceRecord>>
    suspend fun ensurePlayerInitialized(userId: String, displayName: String?): Result<Unit>
    suspend fun selectVehicle(userId: String, vehicleId: String): Result<Unit>
    suspend fun purchaseVehicle(userId: String, vehicleId: String, price: Long): Result<Unit>
    suspend fun upgradeVehicle(
        userId: String,
        vehicleId: String,
        upgradeType: UpgradeType,
        newLevel: Int,
        cost: Long
    ): Result<Unit>
    suspend fun customizeVehicle(
        userId: String,
        vehicleId: String,
        paintId: String,
        rimId: String,
        aeroLevel: Int,
        underglowId: String
    ): Result<Unit>
    suspend fun recordRaceSession(
        userId: String,
        record: RaceRecord,
        isWin: Boolean,
        distanceKm: Double
    ): Result<Unit>
}
