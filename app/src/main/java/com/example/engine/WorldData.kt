package com.example.engine

import androidx.compose.ui.geometry.Offset
import com.example.model.GameMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class RoadSegment(
    val p1: Offset,
    val p2: Offset,
    val halfWidth: Float,
    val isCurvedApex: Boolean = false,
    val isBridgeOrTunnel: Boolean = false
)

data class SpeedTrap(
    val id: String,
    val name: String,
    val position: Offset,
    val radius: Float,
    val targetKmh: Int
)

data class SceneryProp(
    val position: Offset,
    val radius: Float,
    val kind: PropKind
)

enum class PropKind {
    PINE_TREE,
    PALM_TREE,
    GRANDSTAND,
    BUILDING,
    ROCK_OUTCROP
}

data class WorldMapData(
    val mode: GameMode,
    val worldWidth: Float,
    val worldHeight: Float,
    val isClosedCircuit: Boolean,
    val centerline: List<Offset>,
    val roadSegments: List<RoadSegment>,
    val roadHalfWidth: Float,
    val startPosition: Offset,
    val startHeadingRad: Float,
    val speedTraps: List<SpeedTrap>,
    val driftArenaCenter: Offset?,
    val driftArenaRadius: Float,
    val props: List<SceneryProp>,
    val oceanShoreX: Float? // Anything east of oceanShoreX is coastal ocean
)

object WorldBuilder {
    private val cache = mutableMapOf<GameMode, WorldMapData>()

    fun getWorld(mode: GameMode): WorldMapData {
        return cache.getOrPut(mode) { buildWorld(mode) }
    }

    private fun buildWorld(mode: GameMode): WorldMapData {
        return when (mode) {
            GameMode.CIRCUIT_CAR, GameMode.CIRCUIT_BIKE -> buildApexGpCircuit(mode)
            GameMode.CANYON_SPRINT -> buildAlpinePassCircuit(mode)
            GameMode.OPEN_WORLD -> buildOpenWorld(mode)
        }
    }

    private fun buildApexGpCircuit(mode: GameMode): WorldMapData {
        val controlPoints = listOf(
            Offset(1200f, 2250f), // Pit straight start
            Offset(2200f, 2250f), // Turn 1 braking
            Offset(2950f, 2100f), // Fast Turn 1-2 sweeper
            Offset(3180f, 1550f), // Back chicane entry
            Offset(2650f, 1320f), // Chicane apex
            Offset(2880f, 760f),  // Northern stadium bend
            Offset(2150f, 520f),  // Sweeping crest
            Offset(1350f, 700f),  // Technical esses 1
            Offset(1100f, 1180f), // Technical esses 2
            Offset(680f, 1020f),  // West hairpin entry
            Offset(460f, 1480f),  // West hairpin apex
            Offset(720f, 2080f)   // Final corner onto pit straight
        )
        val sampled = sampleClosedSpline(controlPoints, 20)
        val halfWidth = 135f
        val segments = buildSegmentsFromLoop(sampled, halfWidth)

        val props = mutableListOf<SceneryProp>()
        // Pit complex buildings & grandstands framing the start/finish straight
        props.add(SceneryProp(Offset(1420f, 2520f), 115f, PropKind.GRANDSTAND))
        props.add(SceneryProp(Offset(1860f, 2520f), 115f, PropKind.GRANDSTAND))
        props.add(SceneryProp(Offset(2300f, 2500f), 110f, PropKind.GRANDSTAND))
        props.add(SceneryProp(Offset(1450f, 1960f), 95f, PropKind.BUILDING))
        props.add(SceneryProp(Offset(1820f, 1960f), 95f, PropKind.BUILDING))
        props.add(SceneryProp(Offset(2190f, 1960f), 95f, PropKind.BUILDING))
        props.add(SceneryProp(Offset(2500f, 470f), 100f, PropKind.GRANDSTAND))
        props.add(SceneryProp(Offset(3420f, 1500f), 105f, PropKind.GRANDSTAND))

        // Trackside boulevard storefronts & palms hugging turns safely outside the guardrails
        for (i in sampled.indices step 5) {
            val pt = sampled[i]
            val nextPt = sampled[(i + 1) % sampled.size]
            val h = kotlin.math.atan2(nextPt.y - pt.y, nextPt.x - pt.x)
            val rx = -kotlin.math.sin(h)
            val rz = kotlin.math.cos(h)
            val offsetDist = halfWidth + 135f
            val leftSpot = Offset(pt.x + rx * offsetDist, pt.y + rz * offsetDist)
            val rightSpot = Offset(pt.x - rx * offsetDist, pt.y - rz * offsetDist)
            if (distanceToSegments(leftSpot, segments) > halfWidth + 95f) {
                val kind = when {
                    i % 15 == 0 -> PropKind.BUILDING
                    i % 10 == 0 -> PropKind.PALM_TREE
                    else -> PropKind.PINE_TREE
                }
                props.add(SceneryProp(leftSpot, if (kind == PropKind.BUILDING) 96f else 54f, kind))
            }
            if (distanceToSegments(rightSpot, segments) > halfWidth + 95f) {
                val kind = when {
                    i % 20 == 5 -> PropKind.BUILDING
                    i % 10 == 5 -> PropKind.PALM_TREE
                    else -> PropKind.PINE_TREE
                }
                props.add(SceneryProp(rightSpot, if (kind == PropKind.BUILDING) 96f else 54f, kind))
            }
        }

        // Dense perimeter forest, rock outcrops, and skyline towers safely clear of track
        for (gx in 220..3560 step 320) {
            for (gy in 220..2680 step 300) {
                val p = Offset(gx.toFloat(), gy.toFloat())
                if (distanceToSegments(p, segments) > halfWidth + 110f) {
                    val kind = when {
                        (gx + gy) % 960 == 0 -> PropKind.BUILDING
                        (gx + gy) % 640 == 0 -> PropKind.ROCK_OUTCROP
                        (gx > 2500 && gy > 1700) -> PropKind.PALM_TREE
                        else -> PropKind.PINE_TREE
                    }
                    val rad = when (kind) {
                        PropKind.BUILDING -> 108f
                        PropKind.ROCK_OUTCROP -> 70f
                        else -> 58f
                    }
                    props.add(SceneryProp(p, rad, kind))
                }
            }
        }

        val start = sampled[0]
        val next = sampled[1]
        val heading = kotlin.math.atan2(next.y - start.y, next.x - start.x)

        return WorldMapData(
            mode = mode,
            worldWidth = 3800f,
            worldHeight = 2900f,
            isClosedCircuit = true,
            centerline = sampled,
            roadSegments = segments,
            roadHalfWidth = halfWidth,
            startPosition = start,
            startHeadingRad = heading,
            speedTraps = listOf(
                SpeedTrap("gp_straight", "Pit Straight Trap", Offset(1980f, 2240f), 160f, 250)
            ),
            driftArenaCenter = null,
            driftArenaRadius = 0f,
            props = props,
            oceanShoreX = null
        )
    }

    private fun buildAlpinePassCircuit(mode: GameMode): WorldMapData {
        val controlPoints = listOf(
            Offset(900f, 2400f),
            Offset(2100f, 2420f),
            Offset(2950f, 2150f),
            Offset(2500f, 1720f),
            Offset(3120f, 1350f),
            Offset(2750f, 720f),
            Offset(1850f, 560f),
            Offset(1450f, 1080f),
            Offset(960f, 680f),
            Offset(520f, 1120f),
            Offset(1050f, 1580f),
            Offset(480f, 1980f)
        )
        val sampled = sampleClosedSpline(controlPoints, 20)
        val halfWidth = 115f
        val segments = buildSegmentsFromLoop(sampled, halfWidth)

        val props = mutableListOf<SceneryProp>()
        for (gx in 300..3300 step 420) {
            for (gy in 300..2600 step 390) {
                val p = Offset(gx.toFloat(), gy.toFloat())
                if (distanceToSegments(p, segments) > halfWidth + 100f) {
                    val kind = if ((gx + gy) % 840 == 0) PropKind.ROCK_OUTCROP else PropKind.PINE_TREE
                    props.add(SceneryProp(p, if (kind == PropKind.ROCK_OUTCROP) 72f else 54f, kind))
                }
            }
        }

        val start = sampled[0]
        val next = sampled[1]
        val heading = kotlin.math.atan2(next.y - start.y, next.x - start.x)

        return WorldMapData(
            mode = mode,
            worldWidth = 3650f,
            worldHeight = 2900f,
            isClosedCircuit = true,
            centerline = sampled,
            roadSegments = segments,
            roadHalfWidth = halfWidth,
            startPosition = start,
            startHeadingRad = heading,
            speedTraps = listOf(
                SpeedTrap("alpine_dash", "Summit Straight", Offset(1650f, 2410f), 140f, 235)
            ),
            driftArenaCenter = null,
            driftArenaRadius = 0f,
            props = props,
            oceanShoreX = null
        )
    }

    private fun buildOpenWorld(mode: GameMode): WorldMapData {
        // 6400 x 6400 seamless open-world map with outer highway loop, inner city cross-roads,
        // mountain switchbacks on the west, coastal highway on the east, and drift arena south-center.
        val outerLoop = sampleClosedSpline(
            listOf(
                Offset(1200f, 5200f),
                Offset(3200f, 5400f),
                Offset(4850f, 5150f),
                Offset(5150f, 3400f),
                Offset(5050f, 1400f),
                Offset(3400f, 820f),
                Offset(1450f, 980f),
                Offset(750f, 2000f),
                Offset(1350f, 2750f),
                Offset(720f, 3750f)
            ),
            18
        )
        val segments = mutableListOf<RoadSegment>()
        segments.addAll(buildSegmentsFromLoop(outerLoop, 145f))

        // East-West Downtown Boulevard
        val ewRoad = listOf(Offset(850f, 3200f), Offset(2200f, 3200f), Offset(3600f, 3200f), Offset(5100f, 3200f))
        segments.addAll(buildOpenSegments(ewRoad, 125f))

        // North-South Central Expressway
        val nsRoad = listOf(Offset(3150f, 850f), Offset(3150f, 2100f), Offset(3150f, 3200f), Offset(3150f, 4400f), Offset(3150f, 5400f))
        segments.addAll(buildOpenSegments(nsRoad, 125f))

        // Drift Plaza Connector
        val plazaRoad = listOf(Offset(1950f, 3200f), Offset(1950f, 4250f), Offset(3150f, 4250f))
        segments.addAll(buildOpenSegments(plazaRoad, 120f))

        val props = mutableListOf<SceneryProp>()
        // City skyline buildings around central intersection (avoiding roads)
        val buildingSpots = listOf(
            Offset(2650f, 2650f), Offset(2650f, 3700f), Offset(3650f, 2650f),
            Offset(3650f, 3700f), Offset(2300f, 2300f), Offset(3980f, 2400f),
            Offset(3980f, 3850f), Offset(2650f, 1650f), Offset(3650f, 1650f)
        )
        for (b in buildingSpots) {
            if (distanceToSegments(b, segments) > 210f) {
                props.add(SceneryProp(b, 130f, PropKind.BUILDING))
            }
        }

        // Palm trees along coastal highway + pine trees on mountain west
        for (y in 800..5600 step 420) {
            val palm = Offset(5360f, y.toFloat())
            if (distanceToSegments(palm, segments) > 175f) {
                props.add(SceneryProp(palm, 52f, PropKind.PALM_TREE))
            }
        }
        for (gx in 450..4800 step 550) {
            for (gy in 500..5700 step 580) {
                val p = Offset(gx.toFloat(), gy.toFloat())
                val arenaDist = hypot(p.x - 1950f, p.y - 4250f)
                if (distanceToSegments(p, segments) > 220f && arenaDist > 520f) {
                    val kind = when {
                        gx < 1600 -> if ((gx + gy) % 2 == 0) PropKind.PINE_TREE else PropKind.ROCK_OUTCROP
                        gx > 4200 -> PropKind.PALM_TREE
                        else -> PropKind.PINE_TREE
                    }
                    props.add(SceneryProp(p, 56f, kind))
                }
            }
        }

        val speedTraps = listOf(
            SpeedTrap("coast_radar", "Pacific Coast Highway", Offset(5130f, 2600f), 175f, 260),
            SpeedTrap("downtown_radar", "Metro Central Blvd", Offset(2600f, 3200f), 155f, 210),
            SpeedTrap("north_radar", "Apex Causeway", Offset(3150f, 1450f), 155f, 240),
            SpeedTrap("canyon_radar", "Switchback Exit", Offset(1020f, 4550f), 165f, 195)
        )

        return WorldMapData(
            mode = mode,
            worldWidth = 6400f,
            worldHeight = 6400f,
            isClosedCircuit = false,
            centerline = outerLoop,
            roadSegments = segments,
            roadHalfWidth = 145f,
            startPosition = Offset(3150f, 3550f),
            startHeadingRad = (-PI / 2.0).toFloat(),
            speedTraps = speedTraps,
            driftArenaCenter = Offset(1950f, 4250f),
            driftArenaRadius = 420f,
            props = props,
            oceanShoreX = 5560f
        )
    }

    private fun buildSegmentsFromLoop(points: List<Offset>, halfWidth: Float): List<RoadSegment> {
        val list = ArrayList<RoadSegment>(points.size)
        for (i in points.indices) {
            val p0 = points[(i - 1 + points.size) % points.size]
            val p1 = points[i]
            val p2 = points[(i + 1) % points.size]
            val p3 = points[(i + 2) % points.size]
            val a1 = kotlin.math.atan2(p1.y - p0.y, p1.x - p0.x)
            val a2 = kotlin.math.atan2(p3.y - p2.y, p3.x - p2.x)
            var diff = (a2 - a1)
            while (diff > PI) diff -= (2 * PI).toFloat()
            while (diff < -PI) diff += (2 * PI).toFloat()
            list.add(RoadSegment(p1, p2, halfWidth, isCurvedApex = kotlin.math.abs(diff) > 0.12f))
        }
        return list
    }

    private fun buildOpenSegments(points: List<Offset>, halfWidth: Float): List<RoadSegment> {
        val list = ArrayList<RoadSegment>(points.size - 1)
        for (i in 0 until points.size - 1) {
            list.add(RoadSegment(points[i], points[i + 1], halfWidth, isCurvedApex = false))
        }
        return list
    }

    private fun sampleClosedSpline(controlPoints: List<Offset>, subdivisions: Int): List<Offset> {
        val result = mutableListOf<Offset>()
        val n = controlPoints.size
        for (i in 0 until n) {
            val p0 = controlPoints[(i - 1 + n) % n]
            val p1 = controlPoints[i]
            val p2 = controlPoints[(i + 1) % n]
            val p3 = controlPoints[(i + 2) % n]
            for (step in 0 until subdivisions) {
                val t = step.toFloat() / subdivisions.toFloat()
                result.add(catmullRom(p0, p1, p2, p3, t))
            }
        }
        return result
    }

    private fun catmullRom(p0: Offset, p1: Offset, p2: Offset, p3: Offset, t: Float): Offset {
        val t2 = t * t
        val t3 = t2 * t
        val x = 0.5f * (
            (2f * p1.x) +
                (-p0.x + p2.x) * t +
                (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * t2 +
                (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * t3
            )
        val y = 0.5f * (
            (2f * p1.y) +
                (-p0.y + p2.y) * t +
                (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * t2 +
                (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * t3
            )
        return Offset(x, y)
    }

    fun distanceToSegments(point: Offset, segments: List<RoadSegment>): Float {
        var minDist = Float.MAX_VALUE
        for (seg in segments) {
            val d = pointToSegmentDistance(point, seg.p1, seg.p2)
            if (d < minDist) minDist = d
        }
        return minDist
    }

    fun isPointOnRoad(point: Offset, world: WorldMapData): Boolean {
        if (world.driftArenaCenter != null) {
            val arenaD = hypot(point.x - world.driftArenaCenter.x, point.y - world.driftArenaCenter.y)
            if (arenaD <= world.driftArenaRadius) return true
        }
        for (seg in world.roadSegments) {
            if (pointToSegmentDistance(point, seg.p1, seg.p2) <= seg.halfWidth) {
                return true
            }
        }
        return false
    }

    fun pointToSegmentDistance(p: Offset, a: Offset, b: Offset): Float {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val lenSq = abx * abx + aby * aby
        if (lenSq <= 0.0001f) return hypot(p.x - a.x, p.y - a.y)
        val t = (((p.x - a.x) * abx + (p.y - a.y) * aby) / lenSq).coerceIn(0f, 1f)
        val projX = a.x + abx * t
        val projY = a.y + aby * t
        return sqrt((p.x - projX) * (p.x - projX) + (p.y - projY) * (p.y - projY))
    }
}
