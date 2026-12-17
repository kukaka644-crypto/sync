package com.example.model

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VehicleCategory {
    CAR,
    BIKE
}

enum class GameMode(
    val title: String,
    val subtitle: String,
    val requiredCategory: VehicleCategory?,
    val laps: Int,
    val rewardBase: Long
) {
    CIRCUIT_CAR(
        title = "Apex GP Car Championship",
        subtitle = "3-Lap GT & Hypercar Circuit • 5 AI Rivals",
        requiredCategory = VehicleCategory.CAR,
        laps = 3,
        rewardBase = 3500L
    ),
    CIRCUIT_BIKE(
        title = "Superbike World GP",
        subtitle = "3-Lap MotoGP Lean Circuit • 5 AI Riders",
        requiredCategory = VehicleCategory.BIKE,
        laps = 3,
        rewardBase = 3800L
    ),
    CANYON_SPRINT(
        title = "Alpine Pass Sprint",
        subtitle = "2-Lap Mountain Switchbacks • Mixed Class",
        requiredCategory = null,
        laps = 2,
        rewardBase = 3000L
    ),
    OPEN_WORLD(
        title = "Pacific Coast Open World",
        subtitle = "Free Roam • Speed Traps • Drift Zones • Traffic",
        requiredCategory = null,
        laps = 0,
        rewardBase = 1200L
    );

    companion object {
        fun fromRaw(raw: String): GameMode =
            entries.firstOrNull { it.name == raw } ?: CIRCUIT_CAR
    }
}

enum class LightingMode(val label: String) {
    DAY("Daylight"),
    DUSK("Golden Dusk"),
    NIGHT("Night Floodlit")
}

enum class SteeringMode(val label: String) {
    TAP_BUTTONS("Touch Buttons")
}

enum class CameraViewMode(val label: String) {
    CHASE_FAR("Chase"),
    CHASE_CLOSE("Close"),
    HOOD("Hood")
}

enum class UpgradeType(
    val label: String,
    val description: String,
    val firestoreField: String,
    val baseCost: Long
) {
    ENGINE("Engine & ECU", "+Top Speed & Peak Power", "engineLevel", 1400L),
    TURBO("Turbo / Charger", "+Acceleration & Torque", "turboLevel", 1500L),
    TIRES("Racing Compound", "+Cornering Grip & Traction", "tiresLevel", 1200L),
    SUSPENSION("Suspension & Brakes", "+Braking & Stability", "suspensionLevel", 1100L),
    NITRO("Nitrous (NOS)", "+Boost Power & Recharge", "nitroLevel", 1300L);

    fun levelCost(currentLevel: Int): Long = baseCost * currentLevel
}

data class VehicleSpec(
    val id: String,
    val name: String,
    val manufacturer: String,
    val category: VehicleCategory,
    val price: Long,
    val baseTopSpeedKmh: Float,
    val baseAcceleration: Float,
    val baseHandling: Float,
    val baseNitroCapacity: Float,
    val maxLeanDeg: Float,
    val driftGripFactor: Float,
    val defaultPaintId: String,
    val tagline: String
)

data class PaintFinish(
    val id: String,
    val name: String,
    val primaryColor: Color,
    val accentColor: Color,
    val metallicHighlight: Color,
    val isMatte: Boolean = false
)

data class RimStyle(
    val id: String,
    val name: String,
    val spokeCount: Int,
    val rimColor: Color
)

data class UnderglowOption(
    val id: String,
    val name: String,
    val color: Color?
)

data class EffectiveStats(
    val topSpeedKmh: Float,
    val acceleration: Float,
    val handling: Float,
    val braking: Float,
    val nitroPower: Float,
    val speedRating: Float,
    val accelRating: Float,
    val handlingRating: Float,
    val nitroRating: Float
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val driverName: String = "Apex Driver",
    val credits: Long = 25000L,
    val totalRaces: Long = 0L,
    val totalWins: Long = 0L,
    val bestLapMs: Long = 0L,
    val openWorldDistanceKm: Double = 0.0,
    val bestDriftScore: Long = 0L,
    val selectedVehicleId: String = "vortex_gtr",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GarageVehicle(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val unlocked: Boolean = false,
    val paintId: String = "rosso_corsa",
    val rimId: String = "track_forged",
    val aeroLevel: Long = 0L,
    val underglowId: String = "none",
    val engineLevel: Long = 1L,
    val turboLevel: Long = 1L,
    val tiresLevel: Long = 1L,
    val suspensionLevel: Long = 1L,
    val nitroLevel: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun levelFor(type: UpgradeType): Int = when (type) {
        UpgradeType.ENGINE -> engineLevel.toInt().coerceIn(1, 5)
        UpgradeType.TURBO -> turboLevel.toInt().coerceIn(1, 5)
        UpgradeType.TIRES -> tiresLevel.toInt().coerceIn(1, 5)
        UpgradeType.SUSPENSION -> suspensionLevel.toInt().coerceIn(1, 5)
        UpgradeType.NITRO -> nitroLevel.toInt().coerceIn(1, 5)
    }
}

@Keep
@IgnoreExtraProperties
data class RaceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mode: String = GameMode.CIRCUIT_CAR.name,
    val vehicleId: String = "vortex_gtr",
    val position: Long = 1L,
    val bestLapMs: Long = 0L,
    val totalTimeMs: Long = 0L,
    val topSpeedKmh: Long = 0L,
    val driftScore: Long = 0L,
    val creditsEarned: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

object VehicleCatalog {
    val vehicles: List<VehicleSpec> = listOf(
        // CARS
        VehicleSpec(
            id = "vortex_gtr",
            name = "Vortex GT-R",
            manufacturer = "Kuroda Motorsport",
            category = VehicleCategory.CAR,
            price = 0L,
            baseTopSpeedKmh = 295f,
            baseAcceleration = 0.78f,
            baseHandling = 0.82f,
            baseNitroCapacity = 100f,
            maxLeanDeg = 6f,
            driftGripFactor = 0.88f,
            defaultPaintId = "cobalt_pearl",
            tagline = "Twin-turbo AWD track weapon with balanced grip."
        ),
        VehicleSpec(
            id = "drift_king_s15",
            name = "Ronin S15 Spec-D",
            manufacturer = "Yokohama Works",
            category = VehicleCategory.CAR,
            price = 12000L,
            baseTopSpeedKmh = 284f,
            baseAcceleration = 0.80f,
            baseHandling = 0.86f,
            baseNitroCapacity = 115f,
            maxLeanDeg = 8f,
            driftGripFactor = 0.74f,
            defaultPaintId = "solar_gold",
            tagline = "Widebody drift chassis engineered for huge slip angles."
        ),
        VehicleSpec(
            id = "stradale_v8",
            name = "Stradale 488 GT",
            manufacturer = "Scuderia Modena",
            category = VehicleCategory.CAR,
            price = 22000L,
            baseTopSpeedKmh = 328f,
            baseAcceleration = 0.87f,
            baseHandling = 0.90f,
            baseNitroCapacity = 110f,
            maxLeanDeg = 5f,
            driftGripFactor = 0.91f,
            defaultPaintId = "rosso_corsa",
            tagline = "Mid-engine Italian exotic with razor-sharp turn-in."
        ),
        VehicleSpec(
            id = "apex_venom",
            name = "Apex Venom RS",
            manufacturer = "Valkyrie Aero",
            category = VehicleCategory.CAR,
            price = 38000L,
            baseTopSpeedKmh = 365f,
            baseAcceleration = 0.94f,
            baseHandling = 0.93f,
            baseNitroCapacity = 125f,
            maxLeanDeg = 4f,
            driftGripFactor = 0.94f,
            defaultPaintId = "obsidian_matte",
            tagline = "Active-aero carbon hypercar built for 360+ km/h."
        ),
        // SUPERBIKES
        VehicleSpec(
            id = "kuroi_r1000",
            name = "Kuroi R-1000RR",
            manufacturer = "Akashi Superbike",
            category = VehicleCategory.BIKE,
            price = 0L,
            baseTopSpeedKmh = 304f,
            baseAcceleration = 0.86f,
            baseHandling = 0.88f,
            baseNitroCapacity = 100f,
            maxLeanDeg = 46f,
            driftGripFactor = 0.95f,
            defaultPaintId = "emerald_carbon",
            tagline = "Inline-4 liter superbike with lightning apex transitions."
        ),
        VehicleSpec(
            id = "corsa_v4",
            name = "Corsa Panigale V4",
            manufacturer = "Bologna Corse",
            category = VehicleCategory.BIKE,
            price = 18500L,
            baseTopSpeedKmh = 332f,
            baseAcceleration = 0.92f,
            baseHandling = 0.95f,
            baseNitroCapacity = 110f,
            maxLeanDeg = 52f,
            driftGripFactor = 0.96f,
            defaultPaintId = "rosso_corsa",
            tagline = "MotoGP-derived V4 chassis with knee-down 52° lean."
        ),
        VehicleSpec(
            id = "phantom_h2r",
            name = "Phantom H2R",
            manufacturer = "Kuroda Heavy",
            category = VehicleCategory.BIKE,
            price = 34000L,
            baseTopSpeedKmh = 378f,
            baseAcceleration = 0.98f,
            baseHandling = 0.89f,
            baseNitroCapacity = 125f,
            maxLeanDeg = 48f,
            driftGripFactor = 0.93f,
            defaultPaintId = "titanium_silver",
            tagline = "Supercharged track hyperbike with unmatched straight-line fury."
        )
    )

    val paints: List<PaintFinish> = listOf(
        PaintFinish("rosso_corsa", "Rosso Corsa", Color(0xFFD91E36), Color(0xFF1E2430), Color(0xFFFF6B81)),
        PaintFinish("obsidian_matte", "Obsidian Matte", Color(0xFF1A1E28), Color(0xFFE11D48), Color(0xFF475569), isMatte = true),
        PaintFinish("cobalt_pearl", "Cobalt Pearl", Color(0xFF1D4ED8), Color(0xFF00E5FF), Color(0xFF60A5FA)),
        PaintFinish("emerald_carbon", "Emerald GP", Color(0xFF059669), Color(0xFF111827), Color(0xFF34D399)),
        PaintFinish("solar_gold", "Solar Gold", Color(0xFFD97706), Color(0xFF18181B), Color(0xFFFCD34D)),
        PaintFinish("titanium_silver", "Titanium", Color(0xFF94A3B8), Color(0xFF0F172A), Color(0xFFE2E8F0)),
        PaintFinish("midnight_violet", "Midnight Violet", Color(0xFF6D28D9), Color(0xFFF43F5E), Color(0xFFA78BFA)),
        PaintFinish("arctic_white", "Arctic Pearl", Color(0xFFE2E8F0), Color(0xFFE11D48), Color(0xFFFFFFFF))
    )

    val rims: List<RimStyle> = listOf(
        RimStyle("track_forged", "Track Forged", 5, Color(0xFFCBD5E1)),
        RimStyle("carbon_aero", "Carbon Aero", 6, Color(0xFF334155)),
        RimStyle("gold_mesh", "Gold BBS Mesh", 8, Color(0xFFF59E0B)),
        RimStyle("crimson_lip", "Crimson Lip", 7, Color(0xFFE11D48))
    )

    val underglows: List<UnderglowOption> = listOf(
        UnderglowOption("none", "Off", null),
        UnderglowOption("crimson", "Crimson", Color(0xFFFF1E56)),
        UnderglowOption("cyan", "Nitro Cyan", Color(0xFF00E5FF)),
        UnderglowOption("amber", "Solar Amber", Color(0xFFF59E0B)),
        UnderglowOption("ice", "Xenon Ice", Color(0xFFE0F2FE))
    )

    fun specById(id: String): VehicleSpec =
        vehicles.firstOrNull { it.id == id } ?: vehicles.first()

    fun paintById(id: String): PaintFinish =
        paints.firstOrNull { it.id == id } ?: paints.first()

    fun rimById(id: String): RimStyle =
        rims.firstOrNull { it.id == id } ?: rims.first()

    fun underglowById(id: String): UnderglowOption =
        underglows.firstOrNull { it.id == id } ?: underglows.first()

    fun computeEffectiveStats(spec: VehicleSpec, garage: GarageVehicle?): EffectiveStats {
        val eng = (garage?.engineLevel ?: 1L).toInt().coerceIn(1, 5) - 1
        val trb = (garage?.turboLevel ?: 1L).toInt().coerceIn(1, 5) - 1
        val tir = (garage?.tiresLevel ?: 1L).toInt().coerceIn(1, 5) - 1
        val sus = (garage?.suspensionLevel ?: 1L).toInt().coerceIn(1, 5) - 1
        val nos = (garage?.nitroLevel ?: 1L).toInt().coerceIn(1, 5) - 1
        val aero = (garage?.aeroLevel ?: 0L).toInt().coerceIn(0, 2)

        val topSpeed = spec.baseTopSpeedKmh + eng * 11f + trb * 5f + aero * 2f
        val accel = (spec.baseAcceleration + eng * 0.025f + trb * 0.045f).coerceAtMost(1.22f)
        val handling = (spec.baseHandling + tir * 0.03f + sus * 0.025f + aero * 0.015f).coerceAtMost(1.22f)
        val braking = (0.78f + sus * 0.055f + tir * 0.025f).coerceAtMost(1.18f)
        val nitro = (1.0f + nos * 0.12f)

        return EffectiveStats(
            topSpeedKmh = topSpeed,
            acceleration = accel,
            handling = handling,
            braking = braking,
            nitroPower = nitro,
            speedRating = ((topSpeed - 220f) / 210f).coerceIn(0.25f, 1f),
            accelRating = (accel / 1.18f).coerceIn(0.25f, 1f),
            handlingRating = (handling / 1.18f).coerceIn(0.25f, 1f),
            nitroRating = ((0.55f + nos * 0.11f)).coerceIn(0.25f, 1f)
        )
    }
}
