package com.example.engine3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.opengl.GLES20
import android.opengl.GLUtils
import kotlin.math.abs
import kotlin.random.Random

data class GlTextureSet(
    val whiteTex: Int,
    val asphaltTex: Int,
    val terrainTex: Int,
    val showroomTex: Int,
    val shadowTex: Int,
    val headlightBeamTex: Int,
    val facadeTex: Int,
    val billboardTex: Int
)

object GlTextureFactory {

    fun createAll(): GlTextureSet {
        return GlTextureSet(
            whiteTex = createSolidWhite(),
            asphaltTex = createAsphaltTexture(),
            terrainTex = createTerrainTexture(),
            showroomTex = createShowroomFloorTexture(),
            shadowTex = createContactShadowTexture(),
            headlightBeamTex = createHeadlightBeamTexture(),
            facadeTex = createFacadeTexture(),
            billboardTex = createBillboardTexture()
        )
    }

    private fun createSolidWhite(): Int =
        uploadTexture(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }, repeat = true, mipmap = false)

    fun createAsphaltBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val rng = Random(42)

        for (y in 0 until size) {
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val v = y.toFloat() / size
                val grain = rng.nextInt(-10, 11)

                val dLeft = abs(u - 0.28f)
                val dRight = abs(u - 0.72f)
                val wear = when {
                    dLeft < 0.08f -> -10
                    dRight < 0.08f -> -10
                    else -> 0
                }

                val isEdgeLine = (u in 0.045f..0.072f) || (u in 0.928f..0.955f)
                val isCenterDash = (u in 0.486f..0.514f) && (v < 0.56f)

                pixels[y * size + x] = when {
                    isEdgeLine -> Color.rgb(228, 234, 244)
                    isCenterDash -> Color.rgb(245, 200, 75)
                    else -> {
                        val base = (62 + grain + wear).coerceIn(34, 92)
                        Color.rgb(base, base + 3, base + 9)
                    }
                }
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    private fun createAsphaltTexture(): Int =
        uploadTexture(createAsphaltBitmap(), repeat = true, mipmap = true)

    fun createTerrainBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val rng = Random(1337)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val wave = ((x * 7 + y * 13) and 15) - 7
                val noise = rng.nextInt(-18, 19)
                val v = (205 + noise + wave).coerceIn(155, 248)
                pixels[y * size + x] = Color.rgb((v * 0.92f).toInt(), v, (v * 0.90f).toInt())
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    private fun createTerrainTexture(): Int =
        uploadTexture(createTerrainBitmap(), repeat = true, mipmap = true)

    fun createShowroomFloorBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(74, 82, 98))

        val seamPaint = Paint().apply {
            color = Color.rgb(42, 48, 60)
            strokeWidth = 2.5f
        }
        val glossPaint = Paint().apply {
            color = Color.rgb(112, 124, 148)
            strokeWidth = 1.2f
        }
        for (i in 0..size step 64) {
            val f = i.toFloat()
            canvas.drawLine(f, 0f, f, size.toFloat(), seamPaint)
            canvas.drawLine(0f, f, size.toFloat(), f, seamPaint)
            canvas.drawLine(f + 2f, 0f, f + 2f, size.toFloat(), glossPaint)
        }
        val rng = Random(99)
        val dotPaint = Paint()
        for (i in 0 until 850) {
            val shade = rng.nextInt(65, 128)
            dotPaint.color = Color.argb(48, shade, shade + 4, shade + 10)
            canvas.drawPoint(rng.nextFloat() * size, rng.nextFloat() * size, dotPaint)
        }
        return bmp
    }

    private fun createShowroomFloorTexture(): Int =
        uploadTexture(createShowroomFloorBitmap(), repeat = true, mipmap = true)

    fun createFacadeBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(36, 44, 60))

        val rng = Random(777)
        val cols = 8
        val rows = 8
        val cellW = size.toFloat() / cols
        val cellH = size.toFloat() / rows
        val winPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val lit = rng.nextFloat()
                winPaint.color = when {
                    r >= rows - 2 -> Color.rgb(255, 224, 165)
                    lit < 0.45f -> Color.rgb(168, 224, 255)
                    lit < 0.72f -> Color.rgb(255, 214, 150)
                    else -> Color.rgb(22, 28, 40)
                }
                val padX = cellW * 0.16f
                val padY = cellH * 0.18f
                canvas.drawRect(
                    c * cellW + padX,
                    r * cellH + padY,
                    (c + 1) * cellW - padX,
                    (r + 1) * cellH - padY,
                    winPaint
                )
            }
        }
        return bmp
    }

    private fun createFacadeTexture(): Int =
        uploadTexture(createFacadeBitmap(), repeat = true, mipmap = true)

    fun createBillboardBitmap(): Bitmap {
        val w = 256
        val h = 128
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(Color.rgb(15, 23, 42), Color.rgb(22, 78, 99), Color.rgb(159, 18, 57)),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        val stripe = Paint().apply { color = Color.rgb(0, 229, 255) }
        canvas.drawRect(0f, 0f, w.toFloat(), 8f, stripe)
        stripe.color = Color.rgb(225, 29, 72)
        canvas.drawRect(0f, h - 8f, w.toFloat(), h.toFloat(), stripe)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("APEX GP", w * 0.5f, h * 0.52f, textPaint)
        textPaint.textSize = 16f
        textPaint.color = Color.rgb(165, 243, 252)
        canvas.drawText("HORIZON SERIES • NITRO FUEL", w * 0.5f, h * 0.78f, textPaint)
        return bmp
    }

    private fun createBillboardTexture(): Int =
        uploadTexture(createBillboardBitmap(), repeat = false, mipmap = true)

    private fun createContactShadowTexture(): Int {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.5f, size * 0.5f, size * 0.48f,
                intArrayOf(Color.argb(230, 0, 0, 0), Color.argb(155, 0, 0, 0), Color.argb(0, 0, 0, 0)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        return uploadTexture(bmp, repeat = false, mipmap = false)
    }

    private fun createHeadlightBeamTexture(): Int {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.5f, size * 0.92f, size * 0.88f,
                intArrayOf(Color.argb(145, 224, 244, 255), Color.argb(65, 190, 232, 255), Color.argb(0, 180, 220, 255)),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        return uploadTexture(bmp, repeat = false, mipmap = false)
    }

    private fun uploadTexture(bmp: Bitmap, repeat: Boolean, mipmap: Boolean): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)

        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D,
            GLES20.GL_TEXTURE_MIN_FILTER,
            if (mipmap) GLES20.GL_LINEAR_MIPMAP_LINEAR else GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)

        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        if (mipmap) {
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        }
        bmp.recycle()
        return texId
    }
}
