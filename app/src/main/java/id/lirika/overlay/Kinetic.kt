package id.lirika.overlay

import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import id.lirika.contrastOn
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Gaya baris aktif yang lebih "berisi". Semua fungsi murni dari waktu sejak baris mulai ([ms]). */
class Kinetic(private val text: TextPaint, private val dp: Float) {
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val camera = Camera().apply { setLocation(0f, 0f, -8f * dp) } // perspektif sama di semua kepadatan layar
    private val matrix = Matrix()

    /**
     * Gebrak: papan tajam menyapu masuk, lalu teks tebal miring menghantam dan bergetar.
     * [slab] = false (mode "lirik doang"): tanpa papan, cuma bayangan keras di hurufnya.
     */
    fun hit(c: Canvas, l: StaticLayout, index: Int, ms: Long, accent: Int, slab: Boolean) {
        val cx = l.width / 2f
        val cy = l.height / 2f
        val side = if (index % 2 == 0) 1f else -1f
        val t = (ms / HIT_MS).coerceIn(0f, 1f)
        val landed = ((t - LAND) / (1 - LAND)).coerceIn(0f, 1f)
        val shake = if (t > LAND) sin(ms * 0.09f) * (1 - landed) * 5 * dp else 0f
        val ink = contrastOn(accent)

        c.save()
        c.translate(shake, -shake / 2)
        c.rotate(-2.5f * side, cx, cy)
        if (slab) for (n in 0 until l.lineCount) board(c, l, n, index, ms, accent, ink)
        val k = if (t < LAND) 2.1f - 1.16f * (t / LAND) * (t / LAND) else 0.94f + 0.06f * landed
        c.scale(k, k, cx, cy)
        c.translate(cy * SLANT, 0f)
        c.skew(-SLANT, 0f)
        text.style = Paint.Style.FILL_AND_STROKE // lebih tebal tanpa font tambahan
        text.strokeWidth = text.textSize * 0.035f
        if (slab) text.clearShadowLayer() else text.setShadowLayer(0.01f, 3 * dp, 3 * dp, ink)
        tint(if (slab) ink else accent, min(1f, t * 5))
        l.draw(c)
        text.style = Paint.Style.FILL
        c.restore()
    }

    private fun board(c: Canvas, l: StaticLayout, n: Int, index: Int, ms: Long, accent: Int, ink: Int) {
        val wipe = easeOut(((ms - 40f * n) / 170f).coerceIn(0f, 1f))
        if (wipe <= 0f || l.getLineWidth(n) <= 0f) return
        fun jag(salt: Int) = (Effects.hash(index * 7 + n, salt) - 0.5f) * 8 * dp
        val x0 = l.getLineLeft(n) - 14 * dp
        val x1 = x0 + (l.getLineWidth(n) + 28 * dp) * wipe
        val top = l.getLineTop(n).toFloat()
        val bottom = l.getLineBottom(n).toFloat()
        for ((offset, color) in listOf(4 * dp to ink, 0f to accent)) {
            path.rewind()
            path.moveTo(x0 + 8 * dp + jag(1) + offset, top + offset)
            path.lineTo(x1 + 4 * dp + offset, top - 3 * dp + jag(2) / 2 + offset)
            path.lineTo(x1 - 8 * dp + jag(3) + offset, bottom + offset)
            path.lineTo(x0 - 4 * dp + offset, bottom + 3 * dp + jag(4) / 2 + offset)
            path.close()
            shape.color = color
            c.drawPath(path, shape)
        }
        // Serpihan tajam di ujung papan
        path.rewind()
        path.moveTo(x1 + 7 * dp, top + 2 * dp)
        path.lineTo(x1 + 7 * dp + 12 * dp * wipe, top - 5 * dp)
        path.lineTo(x1 + 2 * dp, bottom - 6 * dp)
        path.close()
        c.drawPath(path, shape)
    }

    /** Balik: baris berputar dari rebah ke tegak, dengan perspektif. */
    fun flip(c: Canvas, l: StaticLayout, ms: Long, accent: Int) {
        val t = (ms / 600f).coerceIn(0f, 1f)
        camera.save()
        camera.rotateX(-90f * (1 - overshoot(t)))
        camera.getMatrix(matrix)
        camera.restore()
        matrix.preTranslate(-l.width / 2f, -l.height / 2f)
        matrix.postTranslate(l.width / 2f, l.height / 2f)
        c.save()
        c.concat(matrix)
        tint(accent, min(1f, t * 3))
        l.draw(c)
        c.restore()
    }

    /** Glitch: warna pecah dan irisan meleset, lalu mengunci ke tempatnya. */
    fun glitch(c: Canvas, l: StaticLayout, index: Int, ms: Long, accent: Int) {
        val left = 1 - (ms / GLITCH_MS).coerceIn(0f, 1f)
        if (left > 0f) {
            val step = (ms / 55).toInt() + index * 31
            fun jump(salt: Int) = (Effects.hash(step, salt) - 0.5f) * 22 * dp * left
            for ((color, salt) in GHOSTS) {
                c.save()
                c.translate(jump(salt), jump(salt + 1) / 4)
                tint(color, 0.75f)
                l.draw(c)
                c.restore()
            }
            tint(accent, 1f)
            val h = l.height / SLICES.toFloat()
            for (i in 0 until SLICES) {
                c.save()
                if (Effects.hash(step, 20 + i) > 0.55f) c.translate(jump(30 + i), 0f)
                c.clipRect(-l.width.toFloat(), i * h, l.width * 2f, (i + 1) * h)
                l.draw(c)
                c.restore()
            }
        } else {
            tint(accent, 1f)
            l.draw(c)
        }
    }

    /** Domino: kata jatuh satu per satu. */
    fun domino(c: Canvas, l: StaticLayout, ms: Long, singMs: Long, accent: Int) {
        if (ms > DOMINO_MS) { // semua kata sudah mendarat
            tint(accent, 1f)
            l.draw(c)
            return
        }
        val rows = (0 until l.lineCount).map { wordCuts(l, it, dp).zipWithNext() }
        val gap = dominoGap(rows.sumOf { it.size }, singMs)
        var order = 0
        rows.forEachIndexed { n, words ->
            for ((from, to) in words) {
                val t = ((ms - gap * order++) / DROP_MS).coerceIn(0f, 1f)
                if (t <= 0f) continue
                c.save()
                c.translate(0f, -text.textSize * 1.1f * (1 - overshoot(t)))
                c.clipRect(from, l.getLineTop(n).toFloat(), to, l.getLineBottom(n).toFloat())
                tint(accent, min(1f, t * 2.5f))
                l.draw(c)
                c.restore()
            }
        }
    }

    /** Belah: separuh atas dan bawah datang dari arah berlawanan, lalu menyatu. */
    fun split(c: Canvas, l: StaticLayout, ms: Long, accent: Int) {
        val t = (ms / 450f).coerceIn(0f, 1f)
        val far = l.width * 0.45f * (1 - easeOut(t))
        val mid = l.height / 2f
        tint(accent, min(1f, t * 2))
        for (dir in intArrayOf(-1, 1)) {
            c.save()
            c.translate(far * dir, 0f)
            if (dir < 0) c.clipRect(-l.width.toFloat(), -mid, l.width * 2f, mid)
            else c.clipRect(-l.width.toFloat(), mid, l.width * 2f, l.height + mid)
            l.draw(c)
            c.restore()
        }
        // Garis potong menyala sekejap
        shape.color = accent
        shape.alpha = (255 * (1 - t)).toInt()
        c.drawRect(0f, mid - dp, l.width.toFloat(), mid + dp, shape)
    }

    private fun tint(color: Int, alpha: Float) {
        text.color = color
        text.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
    }

    companion object {
        const val HIT_MS = 420f
        const val GLITCH_MS = 800f
        private const val DROP_MS = 420f
        /** Kata terakhir paling lambat mulai di 1200 ms. */
        const val DOMINO_MS = 1200f + DROP_MS
        private const val LAND = 0.4f
        private const val SLANT = 0.2f
        private const val SLICES = 5
        private val GHOSTS = listOf(0xFF24E5FF.toInt() to 1, 0xFFFF2E88.toInt() to 5)

        /** Jeda antar kata. Di baris cepat dirapatkan supaya kata terakhir sempat muncul. */
        fun dominoGap(words: Int, singMs: Long): Float = min(80f, min(1200f, singMs * 0.6f) / max(1, words))

        fun easeOut(t: Float): Float = 1 - (1 - t) * (1 - t) * (1 - t)

        fun overshoot(t: Float): Float = (t - 1).let { 1 + it * it * (2.7f * it + 1.7f) }

        /** Batas x antar kata di satu baris visual; baris RTL bergerak utuh. */
        fun wordCuts(l: StaticLayout, n: Int, dp: Float): List<Float> {
            val slack = 8 * dp
            val ends = listOf(l.getLineLeft(n) - slack, l.getLineRight(n) + slack)
            if (l.getParagraphDirection(n) == Layout.DIR_RIGHT_TO_LEFT) return ends
            val spaces = (l.getLineStart(n) + 1 until l.getLineVisibleEnd(n)).filter { l.text[it] == ' ' }
                .map { (l.getPrimaryHorizontal(it) + l.getPrimaryHorizontal(it + 1)) / 2 }
            return (ends + spaces).sorted()
        }
    }
}
