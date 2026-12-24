package com.nbansal.grid.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader

/** Small painted scenes standing in for photos: nine that look clearly different, then they repeat. */
object SamplePhotos {
    private const val W = 480
    private const val H = 640

    fun scene(n: Int): Bitmap {
        val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        fun sky(vararg argb: Long) {
            p.shader = LinearGradient(0f, 0f, 0f, H.toFloat(), argb.map { it.toInt() }.toIntArray(), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
            p.shader = null
        }
        fun fill(argb: Long) = p.apply { color = argb.toInt() }
        fun circle(x: Int, y: Int, r: Int, argb: Long) = c.drawCircle(x.toFloat(), y.toFloat(), r.toFloat(), fill(argb))
        fun box(l: Int, t: Int, r: Int, bt: Int, argb: Long, round: Int = 0) =
            c.drawRoundRect(RectF(l.toFloat(), t.toFloat(), r.toFloat(), bt.toFloat()), round.toFloat(), round.toFloat(), fill(argb))
        fun shape(argb: Long, vararg xy: Int) {
            val path = Path().apply {
                moveTo(xy[0].toFloat(), xy[1].toFloat())
                for (i in 2 until xy.size step 2) lineTo(xy[i].toFloat(), xy[i + 1].toFloat())
                close()
            }
            c.drawPath(path, fill(argb))
        }

        when (n % 9) {
            0 -> { // sunset pier
                sky(0xFF5B6EA8, 0xFFE89A78, 0xFF3A4A70)
                circle(340, 290, 56, 0xFFFFE9B0)
                shape(0xFF45303C, 170, 340, 215, 340, 300, 640, 60, 640)
                for (y in 380..600 step 55) box(150 - (y - 380) / 2, y, 240 + (y - 380) / 3, y + 9, 0xFF7A5560)
            }
            1 -> { // coffee
                sky(0xFFC29870, 0xFFA5785A)
                for (y in 90..600 step 130) box(0, y, W, y + 6, 0xFF9A7050)
                circle(230, 320, 165, 0xFFF4EEE4)
                circle(230, 320, 118, 0xFFE4DACB)
                circle(230, 320, 96, 0xFF7C5236)
                circle(205, 300, 32, 0xFFF1DFC6); circle(255, 300, 32, 0xFFF1DFC6)
                shape(0xFFF1DFC6, 176, 313, 284, 313, 230, 375)
            }
            2 -> { // mountains
                sky(0xFF9CBCD0, 0xFFDDE4DC)
                circle(110, 130, 44, 0xFFFAF6D0)
                shape(0xFF97A2A8, 0, 440, 140, 220, 300, 440)
                shape(0xFF7F8B94, 130, 460, 330, 150, 480, 400, 480, 460)
                shape(0xFFF7F7F2, 330, 150, 288, 215, 322, 200, 340, 225, 368, 213)
                box(0, 440, W, H, 0xFF6F8A68)
                shape(0xFFEAD9A8, 200, 640, 300, 640, 235, 520, 262, 450, 215, 520)
                for (x in listOf(60, 120, 400)) shape(0xFF3E5A42, x, 420, x - 34, 540, x + 34, 540)
            }
            3 -> { // cat at a window
                sky(0xFFE9A868, 0xFFE9A868)
                box(70, 40, 330, 360, 0xFFF7F4EA)
                box(90, 60, 310, 340, 0xFFBFDCEA)
                box(195, 40, 205, 360, 0xFFF7F4EA); box(70, 195, 330, 205, 0xFFF7F4EA)
                box(0, 470, W, H, 0xFFB5603F)
                c.drawOval(RectF(130f, 370f, 350f, 660f), fill(0xFF4A4348))
                circle(240, 330, 82, 0xFF4A4348)
                shape(0xFF4A4348, 162, 310, 170, 215, 232, 252)
                shape(0xFF4A4348, 318, 310, 310, 215, 248, 252)
                circle(208, 325, 15, 0xFFF2C24B); circle(272, 325, 15, 0xFFF2C24B)
            }
            4 -> { // beach umbrella
                sky(0xFF42B4C0, 0xFF42B4C0)
                shape(0xFFFFFFFF, 0, 210, 160, 180, 320, 225, 480, 190, 480, 250, 0, 260)
                shape(0xFFF8EDB4, 0, 232, 160, 204, 320, 246, 480, 214, 480, 640, 0, 640)
                val r = RectF(150f, 250f, 390f, 490f)
                for (i in 0 until 8) c.drawArc(r, i * 45f, 45f, true, fill(if (i % 2 == 0) 0xFFF8603A else 0xFFFFF8E8))
                for (i in 0 until 5) box(50, 440 + i * 30, 150, 456 + i * 30, 0xFF4E8FBE)
            }
            5 -> { // city night
                sky(0xFF241F4A, 0xFF8A4F6A)
                circle(380, 110, 36, 0xFFF4EFD8)
                box(0, 280, 110, H, 0xFF3D3560); box(200, 220, 280, H, 0xFF3D3560); box(380, 260, W, H, 0xFF3D3560)
                box(70, 360, 190, H, 0xFF1D1838); box(260, 320, 380, H, 0xFF1D1838)
                for (x in listOf(90, 125, 160, 282, 317, 352)) for (y in 380..540 step 40) if ((x + y) % 7 != 0) box(x, y, x + 14, y + 20, 0xFFF3D676)
                box(0, 570, W, H, 0xFF141024)
                for (x in 50..430 step 95) circle(x, 590, 8, 0xFFF0A24A)
            }
            6 -> { // flowers
                sky(0xFFFFE6D4, 0xFFFFE6D4)
                box(0, 470, W, H, 0xFFD9AE9C)
                p.strokeWidth = 10f
                for ((x, y) in listOf(130 to 220, 240 to 140, 350 to 240)) c.drawLine(x.toFloat(), y.toFloat(), 240f, 430f, fill(0xFF5A8050))
                shape(0xFF5F92AA, 180, 380, 300, 380, 280, 560, 200, 560)
                for ((at, col) in listOf((130 to 220) to 0xFFE46E84, (240 to 140) to 0xFFFFFFFF, (350 to 240) to 0xFFF7986C)) {
                    val (x, y) = at
                    for ((dx, dy) in listOf(0 to -42, 40 to -12, 25 to 34, -25 to 34, -40 to -12)) circle(x + dx, y + dy, 33, col)
                    circle(x, y, 26, 0xFFFFD266)
                }
            }
            7 -> { // desert road
                sky(0xFFFFC478, 0xFFFFE6B8)
                shape(0xFFB96A48, 0, 360, 90, 260, 180, 270, 260, 360)
                shape(0xFFA45B44, 220, 360, 330, 230, 400, 235, 480, 340, 480, 360)
                box(0, 350, W, H, 0xFFD9955C)
                shape(0xFF4B4650, 215, 350, 265, 350, 440, 640, 40, 640)
                for (i in 0 until 5) box(236, 370 + i * 55, 244, 400 + i * 55, 0xFFF4D267)
            }
            else -> { // birthday cake
                sky(0xFF7A4F66, 0xFF6A4258)
                for (x in 20..460 step 55) circle(x, 90 + (x % 110) / 3, 10, 0xFFF7D77A)
                box(0, 500, W, H, 0xFFEADBD2)
                box(110, 320, 370, 520, 0xFFF5B8BE, 24)
                box(110, 320, 370, 372, 0xFFFFF6EE, 20)
                for ((i, x) in listOf(170, 240, 310).withIndex()) {
                    box(x - 7, 230, x + 7, 322, listOf(0xFF6FA8DC, 0xFFF2C24B, 0xFFE46E84)[i])
                    circle(x, 210, 14, 0xFFFFB23F)
                }
            }
        }
        return b
    }
}
