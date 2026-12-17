package com.example.engine

import androidx.compose.ui.geometry.Offset
import com.example.model.EffectiveStats
import com.example.model.GameMode
import com.example.model.PaintFinish
import com.example.model.RimStyle
import com.example.model.UnderglowOption
import com.example.model.VehicleCatalog
import com.example.model.VehicleCategory
import com.example.model.VehicleSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

enum class ParticleKind {
    SMOKE,
    SPARK,
    DUST,
    FLAME
}

data class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var radius: Float,
    var life: Float,
    var maxLife: Float,
    var kind: ParticleKind
)

data class SkidMark(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    var alpha: Float
)

data class AiRivalState(
    val id: Int,
    val spec: VehicleSpec,
    val paint: PaintFinish,
    val rim: RimStyle,
    var x: Float,
    var y: Float,
    var headingRad: Float,
    var speedUnits: Float,
    var waypointIndex: Int,
    var laneOffset: Float,
    var lap: Int,
    var totalProgress: Float,
    var leanDeg: Float,
    val baseSkill: Float
)

data class PlayerInputs(
    val steer: Float = 0f,     // -1f..1f
    val throttle: Float = 0f,  // 0f..1f
    val brake: Float = 0f,     // 0f..1f
    val nitro: Boolean = false
)

data class HudTelemetry(
    val speedKmh: Int = 0,
    val rpmRatio: Float = 0.15f,
    val gear: Int = 1,
    val nitroRatio: Float = 1f,
    val leanOrGForce: Float = 0f,
    val isDrifting: Boolean = false,
    val driftComboScore: Int = 0,
    val totalDriftScore: Long = 0L,
    val position: Int = 1,
    val totalRacers: Int = 6,
    val lap: Int = 1,
    val totalLaps: Int = 3,
    val currentLapMs: Long = 0L,
    val bestLapMs: Long = 0L,
    val totalTimeMs: Long = 0L,
    val topSpeedKmh: Int = 0,
    val distanceKm: Double = 0.0,
    val bannerMessage: String? = null,
    val speedTrapsCleared: Int = 0,
    val bonusCredits: Long = 0L,
    val isRaceFinished: Boolean = false
)

class RaceSimulationEngine(
    val world: WorldMapData,
    val playerSpec: VehicleSpec,
    val playerStats: EffectiveStats,
    val playerPaint: PaintFinish,
    val playerRim: RimStyle,
    val playerAeroLevel: Int,
    val playerUnderglow: UnderglowOption
) {
    // World Units per km/h
    private val unitsPerKmh = 2.15f

    var playerX: Float = world.startPosition.x
    var playerY: Float = world.startPosition.y
    var headingRad: Float = world.startHeadingRad
    var vx: Float = 0f
    var vy: Float = 0f
    var speedUnits: Float = 0f
    var steerVisualRad: Float = 0f
    var leanAngleDeg: Float = 0f
    var wheelSpinRad: Float = 0f
    var isBraking: Boolean = false
    var isNitroActive: Boolean = false
    var nitroAmount: Float = 100f
    var nitroCapacity: Float = 100f * playerStats.nitroPower

    var camX: Float = playerX
    var camY: Float = playerY
    var camZoom: Float = 1f
    var flamePulse: Float = 0.5f

    // Race progression
    var countdownSec: Float = if (world.isClosedCircuit) 3.4f else 0f
    private var elapsedRaceMs: Float = 0f
    private var currentLapMs: Float = 0f
    private var bestLapMs: Long = 0L
    private var currentLap: Int = 1
    private var highestWaypointReached: Int = 0
    private var playerTotalProgress: Float = 0f
    private var topSpeedKmh: Int = 0
    private var distanceWorldUnits: Double = 0.0

    // Drift & Speed Traps
    private var activeDriftPoints: Float = 0f
    private var driftDropTimer: Float = 0f
    private var totalDriftScore: Long = 0L
    private val triggeredTraps = mutableSetOf<String>()
    private var trapBonusCredits: Long = 0L
    private var bannerText: String? = null
    private var bannerTimer: Float = 0f

    var isFinished: Boolean = false
        private set

    private var prevRearLeft: Offset? = null
    private var prevRearRight: Offset? = null
    private var tickAccumulator: Float = 0f

    val particles = ArrayList<Particle>(140)
    val skidMarks = ArrayList<SkidMark>(260)
    val rivals = mutableListOf<AiRivalState>()

    var telemetry = HudTelemetry(
        totalRacers = if (world.isClosedCircuit) 6 else 1,
        totalLaps = world.mode.laps
    )
        private set

    init {
        nitroAmount = nitroCapacity
        spawnAiRacers()
        if (world.isClosedCircuit) {
            // Place player at pole/grid slot slightly behind start line
            val backX = -cos(headingRad) * 90f
            val backY = -sin(headingRad) * 90f
            val sideX = -sin(headingRad) * 32f
            val sideY = cos(headingRad) * 32f
            playerX = world.startPosition.x + backX + sideX
            playerY = world.startPosition.y + backY + sideY
        }
        camX = playerX
        camY = playerY
    }

    private fun spawnAiRacers() {
        val pool = when (world.mode) {
            GameMode.CIRCUIT_CAR -> VehicleCatalog.vehicles.filter { it.category == VehicleCategory.CAR }
            GameMode.CIRCUIT_BIKE -> VehicleCatalog.vehicles.filter { it.category == VehicleCategory.BIKE }
            else -> VehicleCatalog.vehicles
        }
        val count = if (world.isClosedCircuit) 5 else 8
        val totalPts = world.centerline.size

        for (i in 0 until count) {
            val spec = pool[i % pool.size]
            val paint = VehicleCatalog.paints[(i * 2 + 1) % VehicleCatalog.paints.size]
            val rim = VehicleCatalog.rims[i % VehicleCatalog.rims.size]

            if (world.isClosedCircuit) {
                // Staggered rolling grid visibly AHEAD of the player down the starting straight
                val fwdDist = 65f + i * 70f
                val h = world.startHeadingRad
                val lane = if (i % 2 == 0) -34f else 34f
                val sx = world.startPosition.x + cos(h) * fwdDist - sin(h) * lane
                val sy = world.startPosition.y + sin(h) * fwdDist + cos(h) * lane
                val targetWp = ((2 + i * 2) % totalPts)

                rivals.add(
                    AiRivalState(
                        id = i,
                        spec = spec,
                        paint = paint,
                        rim = rim,
                        x = sx,
                        y = sy,
                        headingRad = h,
                        speedUnits = 0f,
                        waypointIndex = targetWp,
                        laneOffset = lane * 0.78f,
                        lap = 1,
                        totalProgress = 0.006f * (i + 1),
                        leanDeg = 0f,
                        baseSkill = 0.85f + (i % 4) * 0.045f
                    )
                )
            } else {
                // In Open World, keep two traffic/rival racers close to player's starting boulevard
                val wpIdx = if (i < 2) (i * 4 + 2) % totalPts else (i * (totalPts / count)) % totalPts
                val nextIdx = (wpIdx + 1) % totalPts
                val p1 = world.centerline[wpIdx]
                val p2 = world.centerline[nextIdx]
                val h = atan2(p2.y - p1.y, p2.x - p1.x)
                val lane = if (i % 2 == 0) -36f else 36f
                val sx = p1.x - sin(h) * lane
                val sy = p1.y + cos(h) * lane

                rivals.add(
                    AiRivalState(
                        id = i,
                        spec = spec,
                        paint = paint,
                        rim = rim,
                        x = sx,
                        y = sy,
                        headingRad = h,
                        speedUnits = 185f + i * 18f,
                        waypointIndex = nextIdx,
                        laneOffset = lane * 0.8f,
                        lap = 1,
                        totalProgress = 0f,
                        leanDeg = 0f,
                        baseSkill = 0.86f + (i % 4) * 0.045f
                    )
                )
            }
        }
    }

    fun step(dtRaw: Float, inputs: PlayerInputs, userSensitivity: Float, tractionAssist: Boolean, userZoom: Float) {
        val dt = dtRaw.coerceIn(0.001f, 0.045f)
        tickAccumulator += dt
        flamePulse = 0.5f + 0.5f * sin(tickAccumulator * 36f)

        if (bannerTimer > 0f) {
            bannerTimer -= dt
            if (bannerTimer <= 0f) bannerText = null
        }

        if (countdownSec > 0f) {
            countdownSec = (countdownSec - dt).coerceAtLeast(0f)
            updateCamera(dt, userZoom)
            return
        }

        if (!isFinished) {
            elapsedRaceMs += dt * 1000f
            currentLapMs += dt * 1000f
        }

        stepPlayerPhysics(dt, inputs, userSensitivity, tractionAssist)
        stepAiRivals(dt)
        resolveCollisions()
        updateProgressAndTraps(dt)
        updateParticlesAndSkids(dt)
        updateCamera(dt, userZoom)
        publishTelemetry()
    }

    private fun stepPlayerPhysics(
        dt: Float,
        inputs: PlayerInputs,
        sensitivity: Float,
        tractionAssist: Boolean
    ) {
        val onRoad = WorldBuilder.isPointOnRoad(Offset(playerX, playerY), world)
        val surfaceGrip = if (onRoad) 1.0f else 0.70f
        val surfaceDrag = if (onRoad) 1.0f else 1.55f

        val forwardX = cos(headingRad)
        val forwardY = sin(headingRad)
        val rightX = -forwardY
        val rightY = forwardX

        var forwardVel = vx * forwardX + vy * forwardY
        var lateralVel = vx * rightX + vy * rightY

        // Nitrous logic
        val wantsNitro = inputs.nitro && nitroAmount > 2f && inputs.throttle > 0.1f && !isFinished
        isNitroActive = wantsNitro
        if (isNitroActive) {
            nitroAmount = (nitroAmount - 26f * dt).coerceAtLeast(0f)
        } else {
            val rechargeRate = 6.5f * playerStats.nitroPower + (if (abs(lateralVel) > 65f) 7f else 0f)
            nitroAmount = (nitroAmount + rechargeRate * dt).coerceAtMost(nitroCapacity)
        }

        val maxSpeedUnits = playerStats.topSpeedKmh * unitsPerKmh * (if (isNitroActive) 1.22f else 1.0f) *
            (if (onRoad) 1.0f else 0.72f)
        val accelThrust = (if (playerSpec.category == VehicleCategory.BIKE) 540f else 470f) *
            playerStats.acceleration * (if (isNitroActive) 1.48f else 1.0f)

        val effThrottle = if (isFinished) 0.15f else inputs.throttle.coerceIn(0f, 1f)
        val effBrake = if (isFinished) 0.6f else inputs.brake.coerceIn(0f, 1f)
        isBraking = effBrake > 0.1f && forwardVel > 25f

        if (effThrottle > 0.02f) {
            val speedRatio = (forwardVel / maxSpeedUnits).coerceIn(0f, 1.2f)
            val torqueCurve = (1.15f - speedRatio * 0.85f).coerceAtLeast(0.15f)
            forwardVel += effThrottle * accelThrust * torqueCurve * dt
        }

        if (effBrake > 0.02f) {
            if (forwardVel > 20f) {
                forwardVel -= effBrake * 620f * playerStats.braking * dt
            } else {
                // Reverse gear
                forwardVel = (forwardVel - effBrake * 210f * dt).coerceAtLeast(-160f)
            }
        }

        // Aerodynamic + rolling drag
        val dragFactor = (0.36f * surfaceDrag + 0.00072f * abs(forwardVel)) * dt
        forwardVel -= forwardVel * dragFactor.coerceAtMost(0.95f)

        // Steering & Cornering
        val absSpeed = abs(forwardVel)
        val steerInput = inputs.steer.coerceIn(-1f, 1f)
        val targetSteerVisual = steerInput * 0.48f
        steerVisualRad += (targetSteerVisual - steerVisualRad) * (12f * dt).coerceAtMost(1f)

        val minTurnFactor = (absSpeed / 70f).coerceIn(0f, 1f)
        val highSpeedStabilizer = 1f - (absSpeed / 920f).coerceIn(0f, 0.42f)
        val baseTurnRate = if (playerSpec.category == VehicleCategory.BIKE) 3.15f else 2.65f
        val turnDirection = if (forwardVel >= -5f) 1f else -1f
        val angularDelta = steerInput * sensitivity * baseTurnRate * playerStats.handling *
            minTurnFactor * highSpeedStabilizer * turnDirection * dt

        headingRad += angularDelta
        // Keep heading normalized
        if (headingRad > PI) headingRad -= (2 * PI).toFloat()
        if (headingRad < -PI) headingRad += (2 * PI).toFloat()

        // Lateral Grip vs Drift Physics
        val newForwardX = cos(headingRad)
        val newForwardY = sin(headingRad)
        val newRightX = -newForwardY
        val newRightY = newForwardX

        val rawGrip = if (playerSpec.category == VehicleCategory.BIKE) {
            8.5f * playerStats.handling * surfaceGrip
        } else {
            val driftPenalty = if (effBrake > 0.15f && absSpeed > 150f) 0.42f else 1f
            val assistBoost = if (tractionAssist) 1.25f else 0.85f
            6.8f * playerStats.handling * playerSpec.driftGripFactor * surfaceGrip * driftPenalty * assistBoost
        }

        // Apply centrifugal lateral slip when turning fast
        lateralVel += angularDelta * forwardVel * 0.34f
        lateralVel -= lateralVel * (rawGrip * dt).coerceAtMost(0.92f)

        vx = newForwardX * forwardVel + newRightX * lateralVel
        vy = newForwardY * forwardVel + newRightY * lateralVel
        speedUnits = hypot(vx, vy)

        val prevX = playerX
        val prevY = playerY
        playerX += vx * dt
        playerY += vy * dt

        // World boundary & Ocean shoreline soft clamp
        val maxX = (world.oceanShoreX ?: (world.worldWidth - 90f)) - 45f
        if (playerX < 80f) {
            playerX = 80f
            vx = abs(vx) * 0.4f
        } else if (playerX > maxX) {
            playerX = maxX
            vx = -abs(vx) * 0.4f
        }
        if (playerY < 80f) {
            playerY = 80f
            vy = abs(vy) * 0.4f
        } else if (playerY > world.worldHeight - 80f) {
            playerY = world.worldHeight - 80f
            vy = -abs(vy) * 0.4f
        }

        distanceWorldUnits += hypot(playerX - prevX, playerY - prevY).toDouble()
        wheelSpinRad += speedUnits * dt * 0.12f

        // Bike Lean Angle / Car Body Roll
        val targetLean = if (playerSpec.category == VehicleCategory.BIKE) {
            (steerInput * minTurnFactor * playerSpec.maxLeanDeg).coerceIn(-playerSpec.maxLeanDeg, playerSpec.maxLeanDeg)
        } else {
            (steerInput * minTurnFactor * 6f).coerceIn(-6f, 6f)
        }
        leanAngleDeg += (targetLean - leanAngleDeg) * (10f * dt).coerceAtMost(1f)

        val kmh = (speedUnits / unitsPerKmh).toInt()
        if (kmh > topSpeedKmh) topSpeedKmh = kmh

        // Drift Scoring & Particles
        val isDriftingNow = playerSpec.category == VehicleCategory.CAR && abs(lateralVel) > 62f && kmh > 65
        if (isDriftingNow) {
            val pts = (abs(lateralVel) * 0.55f * dt * (1f + kmh / 180f))
            activeDriftPoints += pts
            driftDropTimer = 1.1f
            emitTireEffects(newForwardX, newForwardY, newRightX, newRightY, onRoad)
        } else {
            prevRearLeft = null
            prevRearRight = null
            if (driftDropTimer > 0f) {
                driftDropTimer -= dt
                if (driftDropTimer <= 0f && activeDriftPoints > 0f) {
                    totalDriftScore += activeDriftPoints.toLong()
                    activeDriftPoints = 0f
                }
            }
        }

        // Bike deep-lean knee sparks
        if (playerSpec.category == VehicleCategory.BIKE && abs(leanAngleDeg) > 36f && kmh > 125) {
            if (Random.nextFloat() < 0.65f) {
                val side = if (leanAngleDeg > 0f) 1f else -1f
                particles.add(
                    Particle(
                        x = playerX + newRightX * side * 14f,
                        y = playerY + newRightY * side * 14f,
                        vx = -vx * 0.25f + (Random.nextFloat() - 0.5f) * 60f,
                        vy = -vy * 0.25f + (Random.nextFloat() - 0.5f) * 60f,
                        radius = 2.6f,
                        life = 0.24f,
                        maxLife = 0.24f,
                        kind = ParticleKind.SPARK
                    )
                )
            }
        }

        // Nitro exhaust plasma trail particles
        if (isNitroActive && particles.size < 135) {
            val side = if (Random.nextBoolean()) 1f else -1f
            particles.add(
                Particle(
                    x = playerX - newForwardX * 32f + newRightX * side * 6f,
                    y = playerY - newForwardY * 32f + newRightY * side * 6f,
                    vx = -newForwardX * 95f + (Random.nextFloat() - 0.5f) * 28f,
                    vy = -newForwardY * 95f + (Random.nextFloat() - 0.5f) * 28f,
                    radius = 5.2f + Random.nextFloat() * 3.5f,
                    life = 0.22f,
                    maxLife = 0.22f,
                    kind = ParticleKind.FLAME
                )
            )
        }

        // Off-road dust
        if (!onRoad && kmh > 35 && Random.nextFloat() < 0.5f) {
            particles.add(
                Particle(
                    x = playerX - newForwardX * 26f,
                    y = playerY - newForwardY * 26f,
                    vx = (Random.nextFloat() - 0.5f) * 40f,
                    vy = (Random.nextFloat() - 0.5f) * 40f,
                    radius = 9f,
                    life = 0.45f,
                    maxLife = 0.45f,
                    kind = ParticleKind.DUST
                )
            )
        }
    }

    private fun emitTireEffects(fx: Float, fy: Float, rx: Float, ry: Float, onRoad: Boolean) {
        val rearX = playerX - fx * 22f
        val rearY = playerY - fy * 22f
        val leftWheel = Offset(rearX - rx * 14f, rearY - ry * 14f)
        val rightWheel = Offset(rearX + rx * 14f, rearY + ry * 14f)

        if (onRoad) {
            prevRearLeft?.let { prev ->
                if (skidMarks.size > 240) skidMarks.removeAt(0)
                skidMarks.add(SkidMark(prev.x, prev.y, leftWheel.x, leftWheel.y, 0.58f))
            }
            prevRearRight?.let { prev ->
                if (skidMarks.size > 240) skidMarks.removeAt(0)
                skidMarks.add(SkidMark(prev.x, prev.y, rightWheel.x, rightWheel.y, 0.58f))
            }
            prevRearLeft = leftWheel
            prevRearRight = rightWheel

            if (particles.size < 130 && Random.nextFloat() < 0.72f) {
                particles.add(
                    Particle(
                        x = if (Random.nextBoolean()) leftWheel.x else rightWheel.x,
                        y = if (Random.nextBoolean()) leftWheel.y else rightWheel.y,
                        vx = (Random.nextFloat() - 0.5f) * 35f,
                        vy = (Random.nextFloat() - 0.5f) * 35f,
                        radius = 8f + Random.nextFloat() * 6f,
                        life = 0.55f,
                        maxLife = 0.55f,
                        kind = ParticleKind.SMOKE
                    )
                )
            }
        }
    }

    private fun stepAiRivals(dt: Float) {
        val pts = world.centerline
        if (pts.isEmpty()) return

        for (ai in rivals) {
            val targetBase = pts[ai.waypointIndex]
            val nextPt = pts[(ai.waypointIndex + 1) % pts.size]
            val segHeading = atan2(nextPt.y - targetBase.y, nextPt.x - targetBase.x)
            val tx = targetBase.x - sin(segHeading) * ai.laneOffset
            val ty = targetBase.y + cos(segHeading) * ai.laneOffset

            val dx = tx - ai.x
            val dy = ty - ai.y
            val dist = hypot(dx, dy)
            if (dist < 140f) {
                val prevWp = ai.waypointIndex
                ai.waypointIndex = (ai.waypointIndex + 1) % pts.size
                if (prevWp > ai.waypointIndex && world.isClosedCircuit) {
                    ai.lap += 1
                }
            }

            val desiredHeading = atan2(dy, dx)
            var angleDiff = desiredHeading - ai.headingRad
            while (angleDiff > PI) angleDiff -= (2 * PI).toFloat()
            while (angleDiff < -PI) angleDiff += (2 * PI).toFloat()

            val maxSteer = if (ai.spec.category == VehicleCategory.BIKE) 3.4f else 2.9f
            ai.headingRad += angleDiff.coerceIn(-maxSteer * dt, maxSteer * dt)

            val cornerSeverity = (abs(angleDiff) / 1.2f).coerceIn(0f, 1f)
            val maxAiSpeed = if (world.isClosedCircuit) {
                ai.spec.baseTopSpeedKmh * unitsPerKmh * ai.baseSkill * (1f - cornerSeverity * 0.42f)
            } else {
                235f * (1f - cornerSeverity * 0.35f)
            }

            val accel = if (ai.speedUnits < maxAiSpeed) 340f else -420f
            ai.speedUnits = (ai.speedUnits + accel * dt).coerceIn(85f, maxAiSpeed.coerceAtLeast(110f))

            ai.x += cos(ai.headingRad) * ai.speedUnits * dt
            ai.y += sin(ai.headingRad) * ai.speedUnits * dt

            if (ai.spec.category == VehicleCategory.BIKE) {
                val targetLean = (angleDiff * 48f).coerceIn(-46f, 46f)
                ai.leanDeg += (targetLean - ai.leanDeg) * (8f * dt).coerceAtMost(1f)
            }

            if (world.isClosedCircuit) {
                ai.totalProgress = (ai.lap - 1).toFloat() + (ai.waypointIndex.toFloat() / pts.size.toFloat())
            }
        }
    }

    private fun resolveCollisions() {
        val playerRadius = if (playerSpec.category == VehicleCategory.BIKE) 22f else 28f
        for (ai in rivals) {
            val aiRadius = if (ai.spec.category == VehicleCategory.BIKE) 22f else 28f
            val dx = playerX - ai.x
            val dy = playerY - ai.y
            val dist = hypot(dx, dy)
            val minDist = playerRadius + aiRadius
            if (dist in 0.01f..minDist) {
                val nx = dx / dist
                val ny = dy / dist
                val overlap = minDist - dist
                playerX += nx * overlap * 0.6f
                playerY += ny * overlap * 0.6f
                ai.x -= nx * overlap * 0.4f
                ai.y -= ny * overlap * 0.4f
                vx = vx * 0.85f + nx * 85f
                vy = vy * 0.85f + ny * 85f
                if (particles.size < 130) {
                    particles.add(
                        Particle(
                            x = (playerX + ai.x) * 0.5f,
                            y = (playerY + ai.y) * 0.5f,
                            vx = (Random.nextFloat() - 0.5f) * 140f,
                            vy = (Random.nextFloat() - 0.5f) * 140f,
                            radius = 3.2f,
                            life = 0.25f,
                            maxLife = 0.25f,
                            kind = ParticleKind.SPARK
                        )
                    )
                }
            }
        }
    }

    private fun updateProgressAndTraps(dt: Float) {
        val kmh = (speedUnits / unitsPerKmh).toInt()
        for (trap in world.speedTraps) {
            val d = hypot(playerX - trap.position.x, playerY - trap.position.y)
            if (d <= trap.radius && kmh >= trap.targetKmh && triggeredTraps.add(trap.id)) {
                val reward = 350L + (kmh - trap.targetKmh) * 3L
                trapBonusCredits += reward
                bannerText = "SPEED TRAP: ${trap.name} • $kmh KM/H (+$reward CR)"
                bannerTimer = 3.2f
            }
        }

        if (world.isClosedCircuit && !isFinished) {
            val pts = world.centerline
            var nearestIdx = 0
            var bestDist = Float.MAX_VALUE
            for (i in pts.indices) {
                val d = hypot(playerX - pts[i].x, playerY - pts[i].y)
                if (d < bestDist) {
                    bestDist = d
                    nearestIdx = i
                }
            }

            // Advance checkpoint sequentially around the loop
            val quarter = pts.size / 4
            if (nearestIdx > highestWaypointReached && nearestIdx - highestWaypointReached < quarter) {
                highestWaypointReached = nearestIdx
            } else if (highestWaypointReached > pts.size * 3 / 4 && nearestIdx < quarter / 2) {
                // Crossed start/finish line!
                val lapTime = currentLapMs.toLong()
                if (lapTime > 4000L) {
                    if (bestLapMs == 0L || lapTime < bestLapMs) {
                        bestLapMs = lapTime
                    }
                    if (currentLap >= world.mode.laps) {
                        isFinished = true
                        if (activeDriftPoints > 0f) {
                            totalDriftScore += activeDriftPoints.toLong()
                            activeDriftPoints = 0f
                        }
                    } else {
                        currentLap += 1
                        currentLapMs = 0f
                        highestWaypointReached = nearestIdx
                        bannerText = "LAP $currentLap / ${world.mode.laps}"
                        bannerTimer = 2.2f
                    }
                }
            }
            playerTotalProgress = (currentLap - 1).toFloat() + (highestWaypointReached.toFloat() / pts.size.toFloat())
        }
    }

    private fun updateParticlesAndSkids(dt: Float) {
        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.life -= dt
            if (p.life <= 0f) {
                pIter.remove()
            } else {
                p.x += p.vx * dt
                p.y += p.vy * dt
                if (p.kind == ParticleKind.SMOKE || p.kind == ParticleKind.DUST) {
                    p.radius += 14f * dt
                }
            }
        }
        val sIter = skidMarks.iterator()
        while (sIter.hasNext()) {
            val s = sIter.next()
            s.alpha -= 0.045f * dt
            if (s.alpha <= 0.02f) {
                sIter.remove()
            }
        }
    }

    private fun updateCamera(dt: Float, userZoom: Float) {
        val lookAheadX = playerX + vx * 0.22f
        val lookAheadY = playerY + vy * 0.22f
        camX += (lookAheadX - camX) * (7.5f * dt).coerceAtMost(1f)
        camY += (lookAheadY - camY) * (7.5f * dt).coerceAtMost(1f)

        val kmh = speedUnits / unitsPerKmh
        val dynamicZoomOut = (1f - (kmh / 520f).coerceIn(0f, 0.24f)) * userZoom
        camZoom += (dynamicZoomOut - camZoom) * (4.5f * dt).coerceAtMost(1f)
    }

    private fun publishTelemetry() {
        val kmh = (speedUnits / unitsPerKmh).toInt()
        val topKmh = playerStats.topSpeedKmh.coerceAtLeast(240f)
        val speedNorm = (kmh / topKmh).coerceIn(0f, 1.15f)
        val gear = when {
            kmh < 45 -> 1
            kmh < 95 -> 2
            kmh < 150 -> 3
            kmh < 210 -> 4
            kmh < 275 -> 5
            else -> 6
        }
        val gearFloor = listOf(0f, 0.14f, 0.30f, 0.48f, 0.66f, 0.84f)[gear - 1]
        val gearCeil = listOf(0.18f, 0.35f, 0.53f, 0.72f, 0.90f, 1.12f)[gear - 1]
        val rpm = (0.18f + ((speedNorm - gearFloor) / (gearCeil - gearFloor).coerceAtLeast(0.1f)) * 0.82f)
            .coerceIn(0.15f, 1.0f)

        val pos = if (world.isClosedCircuit) {
            1 + rivals.count { it.totalProgress > playerTotalProgress }
        } else 1

        telemetry = HudTelemetry(
            speedKmh = kmh,
            rpmRatio = rpm,
            gear = gear,
            nitroRatio = (nitroAmount / nitroCapacity).coerceIn(0f, 1f),
            leanOrGForce = leanAngleDeg,
            isDrifting = activeDriftPoints > 0f,
            driftComboScore = activeDriftPoints.toInt(),
            totalDriftScore = totalDriftScore + activeDriftPoints.toLong(),
            position = pos,
            totalRacers = if (world.isClosedCircuit) 6 else 1,
            lap = currentLap,
            totalLaps = world.mode.laps,
            currentLapMs = currentLapMs.toLong(),
            bestLapMs = bestLapMs,
            totalTimeMs = elapsedRaceMs.toLong(),
            topSpeedKmh = topSpeedKmh,
            distanceKm = distanceWorldUnits / 4000.0,
            bannerMessage = bannerText,
            speedTrapsCleared = triggeredTraps.size,
            bonusCredits = trapBonusCredits,
            isRaceFinished = isFinished
        )
    }

    fun calculateFinalCredits(): Long {
        val t = telemetry
        return if (world.isClosedCircuit) {
            val posBonus = when (t.position) {
                1 -> world.mode.rewardBase
                2 -> (world.mode.rewardBase * 0.72f).toLong()
                3 -> (world.mode.rewardBase * 0.52f).toLong()
                else -> (world.mode.rewardBase * 0.35f).toLong()
            }
            posBonus + (t.totalDriftScore / 20L).coerceAtMost(1500L) + t.bonusCredits
        } else {
            // Open world rewards distance + drift + speed traps
            val distBonus = (t.distanceKm * 650.0).toLong().coerceAtLeast(350L)
            distBonus + (t.totalDriftScore / 15L).coerceAtMost(2500L) + t.bonusCredits
        }
    }
}
