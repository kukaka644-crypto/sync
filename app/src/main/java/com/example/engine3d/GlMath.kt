package com.example.engine3d

import androidx.compose.ui.graphics.Color
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class BodyStation(
    val z: Float,
    val yBot: Float,
    val yMid: Float,
    val yTop: Float,
    val hwBot: Float,
    val hwMid: Float,
    val hwTop: Float,
    val lowerColor: Color,
    val upperColor: Color,
    val topColor: Color
)

/**
 * Interleaved vertex format: [x, y, z, nx, ny, nz, u, v, r, g, b] = 11 floats (44 bytes per vertex).
 */
class MeshBuilder(initialVertices: Int = 256) {
    private var data = FloatArray(initialVertices * 11)
    private var floatCount = 0

    val vertexCount: Int
        get() = floatCount / 11

    private fun ensureCapacity(extraFloats: Int) {
        if (floatCount + extraFloats > data.size) {
            val newSize = maxOf(data.size * 2, floatCount + extraFloats + 1100)
            data = data.copyOf(newSize)
        }
    }

    fun addVertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        r: Float, g: Float, b: Float
    ) {
        ensureCapacity(11)
        data[floatCount++] = x
        data[floatCount++] = y
        data[floatCount++] = z
        data[floatCount++] = nx
        data[floatCount++] = ny
        data[floatCount++] = nz
        data[floatCount++] = u
        data[floatCount++] = v
        data[floatCount++] = r
        data[floatCount++] = g
        data[floatCount++] = b
    }

    fun addTriangle(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        color: Color,
        u1: Float = 0f, v1: Float = 0f,
        u2: Float = 1f, v2: Float = 0f,
        u3: Float = 1f, v3: Float = 1f
    ) {
        val ux = x2 - x1
        val uy = y2 - y1
        val uz = z2 - z1
        val vx = x3 - x1
        val vy = y3 - y1
        val vz = z3 - z1
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len > 0.00001f) {
            nx /= len
            ny /= len
            nz /= len
        } else {
            nx = 0f; ny = 1f; nz = 0f
        }
        val r = color.red
        val g = color.green
        val b = color.blue
        addVertex(x1, y1, z1, nx, ny, nz, u1, v1, r, g, b)
        addVertex(x2, y2, z2, nx, ny, nz, u2, v2, r, g, b)
        addVertex(x3, y3, z3, nx, ny, nz, u3, v3, r, g, b)
    }

    fun addQuad(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        x4: Float, y4: Float, z4: Float,
        color: Color
    ) {
        addTriangle(x1, y1, z1, x2, y2, z2, x3, y3, z3, color, 0f, 0f, 1f, 0f, 1f, 1f)
        addTriangle(x1, y1, z1, x3, y3, z3, x4, y4, z4, color, 0f, 0f, 1f, 1f, 0f, 1f)
    }

    fun addQuadUV(
        x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
        x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
        x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
        x4: Float, y4: Float, z4: Float, u4: Float, v4: Float,
        color: Color
    ) {
        addTriangle(x1, y1, z1, x2, y2, z2, x3, y3, z3, color, u1, v1, u2, v2, u3, v3)
        addTriangle(x1, y1, z1, x3, y3, z3, x4, y4, z4, color, u1, v1, u3, v3, u4, v4)
    }

    fun addBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        color: Color,
        topColor: Color = color,
        sideColor: Color = color
    ) {
        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz

        // Top (+Y)
        addQuad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, topColor)
        // Bottom (-Y)
        addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, sideColor)
        // Front (+Z)
        addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, sideColor)
        // Back (-Z)
        addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, sideColor)
        // Right (+X)
        addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, color)
        // Left (-X)
        addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, color)
    }

    fun addTaperedBox(
        x0: Float, x1: Float, z0: Float, z1: Float, y0: Float,
        tx0: Float, tx1: Float, tz0: Float, tz1: Float, y1: Float,
        bodyColor: Color,
        topColor: Color = bodyColor
    ) {
        addQuad(tx0, y1, tz1, tx1, y1, tz1, tx1, y1, tz0, tx0, y1, tz0, topColor)
        addQuad(x0, y0, z1, x1, y0, z1, tx1, y1, tz1, tx0, y1, tz1, bodyColor)
        addQuad(x1, y0, z0, x0, y0, z0, tx0, y1, tz0, tx1, y1, tz0, bodyColor)
        addQuad(x1, y0, z1, x1, y0, z0, tx1, y1, tz0, tx1, y1, tz1, bodyColor)
        addQuad(x0, y0, z0, x0, y0, z1, tx0, y1, tz1, tx0, y1, tz0, bodyColor)
        addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, bodyColor)
    }

    fun addSmoothTriangle(
        x1: Float, y1: Float, z1: Float, nx1: Float, ny1: Float, nz1: Float,
        x2: Float, y2: Float, z2: Float, nx2: Float, ny2: Float, nz2: Float,
        x3: Float, y3: Float, z3: Float, nx3: Float, ny3: Float, nz3: Float,
        color: Color
    ) {
        val r = color.red
        val g = color.green
        val b = color.blue
        addVertex(x1, y1, z1, nx1, ny1, nz1, 0f, 0f, r, g, b)
        addVertex(x2, y2, z2, nx2, ny2, nz2, 1f, 0f, r, g, b)
        addVertex(x3, y3, z3, nx3, ny3, nz3, 1f, 1f, r, g, b)
    }

    fun addSmoothQuad(
        x1: Float, y1: Float, z1: Float, nx1: Float, ny1: Float, nz1: Float,
        x2: Float, y2: Float, z2: Float, nx2: Float, ny2: Float, nz2: Float,
        x3: Float, y3: Float, z3: Float, nx3: Float, ny3: Float, nz3: Float,
        x4: Float, y4: Float, z4: Float, nx4: Float, ny4: Float, nz4: Float,
        color: Color
    ) {
        addSmoothTriangle(
            x1, y1, z1, nx1, ny1, nz1,
            x2, y2, z2, nx2, ny2, nz2,
            x3, y3, z3, nx3, ny3, nz3,
            color
        )
        addSmoothTriangle(
            x1, y1, z1, nx1, ny1, nz1,
            x3, y3, z3, nx3, ny3, nz3,
            x4, y4, z4, nx4, ny4, nz4,
            color
        )
    }

    private fun normalize3(x: Float, y: Float, z: Float): Triple<Float, Float, Float> {
        val len = sqrt(x * x + y * y + z * z)
        return if (len > 0.00001f) Triple(x / len, y / len, z / len) else Triple(0f, 1f, 0f)
    }

    private fun crossNorm(
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float
    ): Triple<Float, Float, Float> {
        return normalize3(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx)
    }

    /**
     * Smoothly lofts a sculpted multi-station aerodynamic hull with smooth vertex normals
     * so specular clearcoat highlights & environment reflections glide across curves.
     * Stations must be ordered monotonically along Z (from rear -Z to front +Z).
     */
    fun addLoftedBody(stations: List<BodyStation>, smoothNormals: Boolean = true) {
        if (stations.size < 2) return

        // Front cap (+Z) and Rear cap (-Z)
        val first = stations.first()
        addQuad(
            first.hwBot, first.yBot, first.z,
            -first.hwBot, first.yBot, first.z,
            -first.hwMid, first.yMid, first.z,
            first.hwMid, first.yMid, first.z,
            first.lowerColor
        )
        addQuad(
            first.hwMid, first.yMid, first.z,
            -first.hwMid, first.yMid, first.z,
            -first.hwTop, first.yTop, first.z,
            first.hwTop, first.yTop, first.z,
            first.upperColor
        )

        val last = stations.last()
        addQuad(
            -last.hwBot, last.yBot, last.z,
            last.hwBot, last.yBot, last.z,
            last.hwMid, last.yMid, last.z,
            -last.hwMid, last.yMid, last.z,
            last.lowerColor
        )
        addQuad(
            -last.hwMid, last.yMid, last.z,
            last.hwMid, last.yMid, last.z,
            last.hwTop, last.yTop, last.z,
            -last.hwTop, last.yTop, last.z,
            last.upperColor
        )

        if (!smoothNormals) {
            for (i in 0 until stations.size - 1) {
                val a = stations[i]
                val b = stations[i + 1]
                addQuad(-b.hwTop, b.yTop, b.z, b.hwTop, b.yTop, b.z, a.hwTop, a.yTop, a.z, -a.hwTop, a.yTop, a.z, b.topColor)
                addQuad(-a.hwBot, a.yBot, a.z, a.hwBot, a.yBot, a.z, b.hwBot, b.yBot, b.z, -b.hwBot, b.yBot, b.z, Color(0xFF0A0D12))
                addQuad(b.hwMid, b.yMid, b.z, a.hwMid, a.yMid, a.z, a.hwTop, a.yTop, a.z, b.hwTop, b.yTop, b.z, b.upperColor)
                addQuad(b.hwBot, b.yBot, b.z, a.hwBot, a.yBot, a.z, a.hwMid, a.yMid, a.z, b.hwMid, b.yMid, b.z, b.lowerColor)
                addQuad(-a.hwMid, a.yMid, a.z, -b.hwMid, b.yMid, b.z, -b.hwTop, b.yTop, b.z, -a.hwTop, a.yTop, a.z, b.upperColor)
                addQuad(-a.hwBot, a.yBot, a.z, -b.hwBot, b.yBot, b.z, -b.hwMid, b.yMid, b.z, -a.hwMid, a.yMid, a.z, b.lowerColor)
            }
            return
        }

        val nTopR = ArrayList<Triple<Float, Float, Float>>(stations.size)
        val nTopL = ArrayList<Triple<Float, Float, Float>>(stations.size)
        val nMidR = ArrayList<Triple<Float, Float, Float>>(stations.size)
        val nMidL = ArrayList<Triple<Float, Float, Float>>(stations.size)
        val nBotR = ArrayList<Triple<Float, Float, Float>>(stations.size)
        val nBotL = ArrayList<Triple<Float, Float, Float>>(stations.size)

        for (i in stations.indices) {
            val prev = stations[(i - 1).coerceAtLeast(0)]
            val curr = stations[i]
            val next = stations[(i + 1).coerceAtMost(stations.lastIndex)]
            val dz = (next.z - prev.z).coerceAtLeast(0.05f)

            // Longitudinal tangents at Top, Mid, Bot
            val tzTopX = next.hwTop - prev.hwTop
            val tzTopY = next.yTop - prev.yTop
            val tzMidX = next.hwMid - prev.hwMid
            val tzMidY = next.yMid - prev.yMid
            val tzBotX = next.hwBot - prev.hwBot
            val tzBotY = next.yBot - prev.yBot

            // Cross-section tangents (CW viewed from +Z so Tz x Tx points outward)
            // Right Top: blend from roof (flat horizontal) and upper fender slope
            val rTop = crossNorm(tzTopX, tzTopY, dz, 0.55f, -(curr.yTop - curr.yMid) * 0.45f, 0f)
            val lTop = Triple(-rTop.first, rTop.second, rTop.third)

            // Right Mid: beltline shoulder (average of upper & lower side slope)
            val rMid = crossNorm(tzMidX, tzMidY, dz, curr.hwBot - curr.hwTop, curr.yBot - curr.yTop, 0f)
            val lMid = Triple(-rMid.first, rMid.second, rMid.third)

            // Right Bot: lower rocker panel
            val rBot = crossNorm(tzBotX, tzBotY, dz, curr.hwBot - curr.hwMid, curr.yBot - curr.yMid, 0f)
            val lBot = Triple(-rBot.first, rBot.second, rBot.third)

            nTopR.add(rTop); nTopL.add(lTop)
            nMidR.add(rMid); nMidL.add(lMid)
            nBotR.add(rBot); nBotL.add(lBot)
        }

        for (i in 0 until stations.size - 1) {
            val a = stations[i]
            val b = stations[i + 1]
            val aTR = nTopR[i]; val bTR = nTopR[i + 1]
            val aTL = nTopL[i]; val bTL = nTopL[i + 1]
            val aMR = nMidR[i]; val bMR = nMidR[i + 1]
            val aML = nMidL[i]; val bML = nMidL[i + 1]
            val aBR = nBotR[i]; val bBR = nBotR[i + 1]
            val aBL = nBotL[i]; val bBL = nBotL[i + 1]

            // Top surface (+Y)
            addSmoothQuad(
                -b.hwTop, b.yTop, b.z, bTL.first, bTL.second, bTL.third,
                b.hwTop, b.yTop, b.z, bTR.first, bTR.second, bTR.third,
                a.hwTop, a.yTop, a.z, aTR.first, aTR.second, aTR.third,
                -a.hwTop, a.yTop, a.z, aTL.first, aTL.second, aTL.third,
                b.topColor
            )
            // Bottom underbody (-Y)
            addQuad(
                -a.hwBot, a.yBot, a.z,
                a.hwBot, a.yBot, a.z,
                b.hwBot, b.yBot, b.z,
                -b.hwBot, b.yBot, b.z,
                Color(0xFF0A0D12)
            )
            // Right Upper Bevel (+X)
            addSmoothQuad(
                b.hwMid, b.yMid, b.z, bMR.first, bMR.second, bMR.third,
                a.hwMid, a.yMid, a.z, aMR.first, aMR.second, aMR.third,
                a.hwTop, a.yTop, a.z, aTR.first, aTR.second, aTR.third,
                b.hwTop, b.yTop, b.z, bTR.first, bTR.second, bTR.third,
                b.upperColor
            )
            // Right Lower Skirt (+X)
            addSmoothQuad(
                b.hwBot, b.yBot, b.z, bBR.first, bBR.second, bBR.third,
                a.hwBot, a.yBot, a.z, aBR.first, aBR.second, aBR.third,
                a.hwMid, a.yMid, a.z, aMR.first, aMR.second, aMR.third,
                b.hwMid, b.yMid, b.z, bMR.first, bMR.second, bMR.third,
                b.lowerColor
            )
            // Left Upper Bevel (-X)
            addSmoothQuad(
                -a.hwMid, a.yMid, a.z, aML.first, aML.second, aML.third,
                -b.hwMid, b.yMid, b.z, bML.first, bML.second, bML.third,
                -b.hwTop, b.yTop, b.z, bTL.first, bTL.second, bTL.third,
                -a.hwTop, a.yTop, a.z, aTL.first, aTL.second, aTL.third,
                b.upperColor
            )
            // Left Lower Skirt (-X)
            addSmoothQuad(
                -a.hwBot, a.yBot, a.z, aBL.first, aBL.second, aBL.third,
                -b.hwBot, b.yBot, b.z, bBL.first, bBL.second, bBL.third,
                -b.hwMid, b.yMid, b.z, bML.first, bML.second, bML.third,
                -a.hwMid, a.yMid, a.z, aML.first, aML.second, aML.third,
                b.lowerColor
            )
        }
    }

    fun addCylinderX(
        cx: Float, cy: Float, cz: Float,
        radius: Float,
        width: Float,
        segments: Int,
        treadColor: Color,
        faceColor: Color
    ) {
        val hx = width * 0.5f
        val step = (2.0 * PI / segments).toFloat()
        for (i in 0 until segments) {
            val a0 = i * step
            val a1 = (i + 1) * step
            val y0 = cy + cos(a0) * radius
            val z0 = cz + sin(a0) * radius
            val y1 = cy + cos(a1) * radius
            val z1 = cz + sin(a1) * radius

            addQuad(
                cx + hx, y0, z0,
                cx - hx, y0, z0,
                cx - hx, y1, z1,
                cx + hx, y1, z1,
                treadColor
            )
            addTriangle(cx + hx, cy, cz, cx + hx, y0, z0, cx + hx, y1, z1, faceColor)
            addTriangle(cx - hx, cy, cz, cx - hx, y1, z1, cx - hx, y0, z0, faceColor)
        }
    }

    fun addCylinderY(
        cx: Float, y0: Float, cz: Float,
        radiusBottom: Float,
        radiusTop: Float,
        height: Float,
        segments: Int,
        sideColor: Color,
        capColor: Color = sideColor
    ) {
        val y1 = y0 + height
        val step = (2.0 * PI / segments).toFloat()
        for (i in 0 until segments) {
            val a0 = i * step
            val a1 = (i + 1) * step
            val bx0 = cx + cos(a0) * radiusBottom
            val bz0 = cz + sin(a0) * radiusBottom
            val bx1 = cx + cos(a1) * radiusBottom
            val bz1 = cz + sin(a1) * radiusBottom

            val tx0 = cx + cos(a0) * radiusTop
            val tz0 = cz + sin(a0) * radiusTop
            val tx1 = cx + cos(a1) * radiusTop
            val tz1 = cz + sin(a1) * radiusTop

            addQuad(bx1, y0, bz1, bx0, y0, bz0, tx0, y1, tz0, tx1, y1, tz1, sideColor)
            if (radiusTop > 0.01f) {
                addTriangle(cx, y1, cz, tx1, y1, tz1, tx0, y1, tz0, capColor)
            }
        }
    }

    /**
     * Inverted sky dome hemisphere centered at origin with gradient colors from horizon to zenith.
     */
    fun addSkyDome(
        radius: Float,
        horizonColor: Color,
        midSkyColor: Color,
        zenithColor: Color
    ) {
        val rings = 8
        val slices = 24
        for (r in 0 until rings) {
            val t0 = r.toFloat() / rings
            val t1 = (r + 1).toFloat() / rings
            val phi0 = (-0.08f + t0 * (PI.toFloat() * 0.56f))
            val phi1 = (-0.08f + t1 * (PI.toFloat() * 0.56f))
            val y0 = sin(phi0) * radius
            val rad0 = cos(phi0) * radius
            val y1 = sin(phi1) * radius
            val rad1 = cos(phi1) * radius

            val c = when {
                t0 < 0.35f -> lerpColor(horizonColor, midSkyColor, t0 / 0.35f)
                else -> lerpColor(midSkyColor, zenithColor, (t0 - 0.35f) / 0.65f)
            }

            for (s in 0 until slices) {
                val a0 = (s * 2.0 * PI / slices).toFloat()
                val a1 = ((s + 1) * 2.0 * PI / slices).toFloat()
                val x00 = cos(a0) * rad0; val z00 = sin(a0) * rad0
                val x10 = cos(a1) * rad0; val z10 = sin(a1) * rad0
                val x11 = cos(a1) * rad1; val z11 = sin(a1) * rad1
                val x01 = cos(a0) * rad1; val z01 = sin(a0) * rad1

                // Wound inward so visible from inside the dome
                addQuad(x00, y0, z00, x01, y1, z01, x11, y1, z11, x10, y0, z10, c)
            }
        }
    }

    fun buildBuffer(): GlMesh {
        val count = vertexCount
        val bb = ByteBuffer.allocateDirect(floatCount * 4).order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        fb.put(data, 0, floatCount)
        fb.position(0)
        return GlMesh(fb, count)
    }

    private fun lerpColor(a: Color, b: Color, t: Float): Color {
        val k = t.coerceIn(0f, 1f)
        return Color(
            red = a.red + (b.red - a.red) * k,
            green = a.green + (b.green - a.green) * k,
            blue = a.blue + (b.blue - a.blue) * k,
            alpha = 1f
        )
    }
}

data class GlMesh(
    val buffer: FloatBuffer,
    val vertexCount: Int
)
