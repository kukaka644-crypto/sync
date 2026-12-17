package com.example.data

import android.content.Context
import com.example.R
import com.example.model.GarageVehicle
import com.example.model.RaceRecord
import com.example.model.UpgradeType
import com.example.model.UserProfile
import com.example.model.VehicleCatalog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class GarageRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : GarageDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    override fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val docPath = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docPath)
                    }
                    throw error
                }
        )
    }

    override fun observeGarageVehicles(userId: String): Flow<List<GarageVehicle>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val colPath = "users/$userId/vehicles"
        emitAll(
            db.collection("users").document(userId).collection("vehicles")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(GarageVehicle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, colPath)
                    }
                    throw error
                }
        )
    }

    override fun observeRaceRecords(userId: String): Flow<List<RaceRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val colPath = "users/$userId/race_records"
        emitAll(
            db.collection("users").document(userId).collection("race_records")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(25)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RaceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, colPath)
                    }
                    throw error
                }
        )
    }

    override suspend fun ensurePlayerInitialized(userId: String, displayName: String?): Result<Unit> {
        val userDocPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            val cleanName = (displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "Apex Driver").take(36)

            if (!snap.exists()) {
                val batch = db.batch()
                val profileMap = mapOf(
                    "userId" to uid,
                    "driverName" to cleanName,
                    "credits" to 25000L,
                    "totalRaces" to 0L,
                    "totalWins" to 0L,
                    "bestLapMs" to 0L,
                    "openWorldDistanceKm" to 0.0,
                    "bestDriftScore" to 0L,
                    "selectedVehicleId" to "vortex_gtr",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(userRef, profileMap)

                // Unlock starter Car and starter Superbike immediately
                val starters = listOf("vortex_gtr", "kuroi_r1000")
                for (vehId in starters) {
                    val spec = VehicleCatalog.specById(vehId)
                    val vehRef = userRef.collection("vehicles").document(vehId)
                    batch.set(vehRef, defaultVehicleMap(uid, vehId, spec.defaultPaintId))
                }
                batch.commit().await()
            } else {
                // Ensure starter superbike & car exist if missing
                val vehCol = userRef.collection("vehicles")
                for (vehId in listOf("vortex_gtr", "kuroi_r1000")) {
                    val vDoc = vehCol.document(vehId).get().await()
                    if (!vDoc.exists()) {
                        val spec = VehicleCatalog.specById(vehId)
                        vehCol.document(vehId).set(defaultVehicleMap(uid, vehId, spec.defaultPaintId)).await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userDocPath)
            Result.failure(e)
        }
    }

    override suspend fun selectVehicle(userId: String, vehicleId: String): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(vehicleId.isNotBlank()) { "Vehicle ID required." }
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "selectedVehicleId" to vehicleId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun purchaseVehicle(userId: String, vehicleId: String, price: Long): Result<Unit> {
        val docPath = "users/$userId/vehicles/$vehicleId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(price >= 0L) { "Invalid vehicle price." }
            val spec = VehicleCatalog.specById(vehicleId)

            val userRef = db.collection("users").document(uid)
            val vehRef = userRef.collection("vehicles").document(vehicleId)

            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val currentCredits = userSnap.getLong("credits") ?: 0L
                if (currentCredits < price) {
                    throw IllegalStateException("Not enough credits (need $price CR).")
                }
                val vehSnap = tx.get(vehRef)
                tx.update(
                    userRef,
                    mapOf(
                        "credits" to (currentCredits - price),
                        "selectedVehicleId" to vehicleId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (!vehSnap.exists()) {
                    tx.set(vehRef, defaultVehicleMap(uid, vehicleId, spec.defaultPaintId))
                } else {
                    tx.update(
                        vehRef,
                        mapOf(
                            "unlocked" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun upgradeVehicle(
        userId: String,
        vehicleId: String,
        upgradeType: UpgradeType,
        newLevel: Int,
        cost: Long
    ): Result<Unit> {
        val docPath = "users/$userId/vehicles/$vehicleId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(newLevel in 1..5) { "Upgrade level must be 1..5." }
            require(cost >= 0L) { "Invalid cost." }

            val userRef = db.collection("users").document(uid)
            val vehRef = userRef.collection("vehicles").document(vehicleId)

            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val currentCredits = userSnap.getLong("credits") ?: 0L
                if (currentCredits < cost) {
                    throw IllegalStateException("Not enough credits (need $cost CR).")
                }
                val vehSnap = tx.get(vehRef)
                if (!vehSnap.exists()) {
                    throw IllegalStateException("Vehicle must be unlocked before upgrading.")
                }
                tx.update(
                    userRef,
                    mapOf(
                        "credits" to (currentCredits - cost),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    vehRef,
                    mapOf(
                        upgradeType.firestoreField to newLevel.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun customizeVehicle(
        userId: String,
        vehicleId: String,
        paintId: String,
        rimId: String,
        aeroLevel: Int,
        underglowId: String
    ): Result<Unit> {
        val docPath = "users/$userId/vehicles/$vehicleId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(aeroLevel in 0..2) { "Aero level must be 0..2." }
            db.collection("users").document(uid)
                .collection("vehicles").document(vehicleId)
                .update(
                    mapOf(
                        "paintId" to paintId,
                        "rimId" to rimId,
                        "aeroLevel" to aeroLevel.toLong(),
                        "underglowId" to underglowId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun recordRaceSession(
        userId: String,
        record: RaceRecord,
        isWin: Boolean,
        distanceKm: Double
    ): Result<Unit> {
        val docPath = "users/$userId/race_records"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }

            val userRef = db.collection("users").document(uid)
            val recordId = "rec_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val recordRef = userRef.collection("race_records").document(recordId)

            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val curCredits = userSnap.getLong("credits") ?: 0L
                val curRaces = userSnap.getLong("totalRaces") ?: 0L
                val curWins = userSnap.getLong("totalWins") ?: 0L
                val curBestLap = userSnap.getLong("bestLapMs") ?: 0L
                val curOpenKm = userSnap.getDouble("openWorldDistanceKm") ?: 0.0
                val curBestDrift = userSnap.getLong("bestDriftScore") ?: 0L

                val newBestLap = when {
                    record.bestLapMs <= 0L -> curBestLap
                    curBestLap == 0L -> record.bestLapMs
                    else -> minOf(curBestLap, record.bestLapMs)
                }

                tx.update(
                    userRef,
                    mapOf(
                        "credits" to (curCredits + record.creditsEarned.coerceAtLeast(0L)),
                        "totalRaces" to (curRaces + 1L),
                        "totalWins" to (curWins + if (isWin) 1L else 0L),
                        "bestLapMs" to newBestLap,
                        "openWorldDistanceKm" to (curOpenKm + distanceKm.coerceAtLeast(0.0)),
                        "bestDriftScore" to maxOf(curBestDrift, record.driftScore),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val recMap = mapOf(
                    "userId" to uid,
                    "mode" to record.mode,
                    "vehicleId" to record.vehicleId,
                    "position" to record.position,
                    "bestLapMs" to record.bestLapMs,
                    "totalTimeMs" to record.totalTimeMs,
                    "topSpeedKmh" to record.topSpeedKmh,
                    "driftScore" to record.driftScore,
                    "creditsEarned" to record.creditsEarned,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                tx.set(recordRef, recMap)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun defaultVehicleMap(uid: String, vehicleId: String, defaultPaintId: String): Map<String, Any> {
        return mapOf(
            "userId" to uid,
            "vehicleId" to vehicleId,
            "unlocked" to true,
            "paintId" to defaultPaintId,
            "rimId" to "track_forged",
            "aeroLevel" to 0L,
            "underglowId" to "none",
            "engineLevel" to 1L,
            "turboLevel" to 1L,
            "tiresLevel" to 1L,
            "suspensionLevel" to 1L,
            "nitroLevel" to 1L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}
