package id.lirika.overlay

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import id.lirika.Particles
import kotlin.math.PI
import kotlin.math.sin

/**
 * Partikel tanpa state: posisi tiap butir murni fungsi dari (nomor, waktu),
 * jadi tidak ada alokasi atau mutasi objek per frame. Rumusnya sama dengan overlay.js.
 */
object Effects {
    private const val COUNT = 28

    private val heart = Path().apply {
        moveTo(0f, 0.9f)
        cubicTo(-1.4f, -0.1f, -0.8f, -1.1f, 0f, -0.4f)
        cubicTo(0.8f, -1.1f, 1.4f, -0.1f, 0f, 0.9f)
        close()
    }
    private val note = Path().apply {
        addOval(-0.7f, 0.3f, 0.2f, 1f, Path.Direction.CW)
        addRect(0.02f, -1f, 0.2f, 0.65f, Path.Direction.CW)
        moveTo(0.2f, -1f); lineTo(0.8f, -0.5f); lineTo(0.8f, -0.2f); lineTo(0.2f, -0.65f); close()
    }

    fun draw(c: Canvas, kind: Particles, sec: Float, w: Float, h: Float, dp: Float, color: Int, paint: Paint) {
        if (kind == Particles.NONE) return
        paint.style = Paint.Style.FILL
        paint.color = if (kind == Particles.SNOW) 0xFFFFFFFF.toInt() else color
        for (i in 0 until COUNT) drawOne(c, kind, i, sec, w, h, dp, paint)
    }

    private fun drawOne(c: Canvas, kind: Particles, i: Int, sec: Float, w: Float, h: Float, dp: Float, paint: Paint) {
        val speed = 0.04f + 0.06f * hash(i, 3)
        val travel = frac(hash(i, 2) + sec * speed)
        val sway = sin(sec * (0.4f + hash(i, 4)) + i) * 0.04f
        val x = frac(hash(i, 1) + sway) * w
        // Salju turun, sisanya naik.
        val y = (if (kind == Particles.SNOW) travel else 1f - travel) * h
        val size = (1.5f + 2.5f * hash(i, 5)) * dp
        val edge = sin(travel * PI.toFloat()) // muncul dan hilang halus di tepi
        val blink = if (kind == Particles.FIREFLY) 0.5f + 0.5f * sin(sec * (1.5f + 2f * hash(i, 6)) + i) else 0.8f
        paint.alpha = (170 * edge * blink).toInt().coerceIn(0, 255)
        when (kind) {
            Particles.HEART -> shape(c, heart, x, y, size * 1.6f, paint)
            Particles.NOTE -> shape(c, note, x, y, size * 1.8f, paint)
            else -> c.drawCircle(x, y, size, paint)
        }
    }

    private fun shape(c: Canvas, p: Path, x: Float, y: Float, size: Float, paint: Paint) {
        c.save()
        c.translate(x, y)
        c.scale(size, size)
        c.drawPath(p, paint)
        c.restore()
    }

    fun frac(v: Float): Float = v - kotlin.math.floor(v)

    fun hash(i: Int, salt: Int): Float = frac(sin((i + 1) * 12.9898f + salt * 78.233f) * 437.5453f)
}
