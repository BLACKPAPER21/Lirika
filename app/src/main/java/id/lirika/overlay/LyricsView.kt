package id.lirika.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import id.lirika.Align
import id.lirika.Backdrop
import id.lirika.Fonts
import id.lirika.Particles
import id.lirika.Settings
import id.lirika.Status
import id.lirika.Store
import id.lirika.Style
import id.lirika.lyrics.Lrc
import id.lirika.lyrics.LrcLine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Semua yang dibutuhkan untuk menggambar satu frame. */
data class Frame(
    val lines: List<LrcLine>,
    val status: Status,
    val message: String,
    val posMs: Long,
    val durationMs: Long,
    val playing: Boolean,
    val seed: Int,
)

fun storeFrame(): Frame = Store.state.let {
    Frame(it.lines, it.status, it.message, Store.positionNow(), it.track?.durationMs ?: 0,
        it.playback.playing, it.track?.key.hashCode())
}

@SuppressLint("ViewConstructor")
class LyricsView(
    context: Context,
    private val source: () -> Frame = ::storeFrame,
    private val interactive: Boolean = true,
    /** Untuk pratinjau yang tampilannya tidak persis setelan, misalnya warna yang sedang dicoba. */
    private val tweak: (Settings) -> Settings = { it },
) : View(context) {

    var onTap: () -> Unit = {}
    /** Tekan lama satu baris: "baris ini yang sedang dinyanyikan". */
    var onLineHeld: (LrcLine) -> Unit = {}

    private val dp = resources.displayMetrics.density
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.bold
    }
    private val dots = Paint(Paint.ANTI_ALIAS_FLAG)
    private val kinetic = Kinetic(text, dp)

    private data class Key(val lines: List<LrcLine>, val width: Int, val sp: Int, val align: Align)
    private var key: Key? = null
    private var layouts: List<StaticLayout> = emptyList()
    private var tops: List<Int> = emptyList()

    private var scroll = 0f
    private var manualUntil = 0L
    private var lastDraw = 0L
    private var particleSec = 0f
    private var shownStyle: Style? = null
    private var pickedAt = 0L
    private val redraw = Runnable { invalidate() }

    override fun onDraw(c: Canvas) {
        val f = source()
        val s = tweak(Store.settings)
        val now = SystemClock.uptimeMillis()
        // Jeda panjang = habis tidur: anggap satu frame biasa, supaya scroll tidak meloncat.
        val dt = (now - lastDraw).let { if (it > 100) 16 else it } / 1000f
        lastDraw = now
        val calm = !ValueAnimator.areAnimatorsEnabled() // pengguna mematikan animasi sistem
        val particles = if (calm) Particles.NONE else s.particles

        layoutLines(f, s)
        if (f.playing) particleSec += dt
        Effects.draw(c, particles, particleSec, width.toFloat(), height.toFloat(), dp, s.accentColor, dots)

        val active = if (f.status == Status.SYNCED) Lrc.activeIndex(f.lines, f.posMs) else -1
        val goal = goal(f, active)
        val manual = now < manualUntil
        if (!manual) {
            scroll += (goal - scroll) * (1 - exp(-dt * 9))
            if (abs(goal - scroll) < 0.5f) scroll = goal
        }

        val style = if (calm) Style.FADE else s.style.forLine(max(active, 0), f.seed)
        val sinceMs = if (active >= 0) f.posMs - f.lines[active].timeMs else 0
        // Animasi baru diputar dari awal, supaya langsung kelihatan tanpa menunggu baris berikutnya.
        if (shownStyle != null && shownStyle != s.style) pickedAt = now
        shownStyle = s.style
        val shownMs = replayed(sinceMs, now - pickedAt, style)
        c.save()
        c.translate(PAD * dp, height / 2f - scroll)
        for (i in layouts.indices) if (i != active) drawLine(c, i, active, sinceMs, f, s, style)
        if (active >= 0) drawLine(c, active, active, shownMs, f, s, style) // terakhir, supaya efeknya di atas baris lain
        c.restore()

        scheduleNext(f, active, shownMs, style, particles, replaying = shownMs < sinceMs, moving = !manual && scroll != goal, manual = manual, now = now)
    }

    private fun layoutLines(f: Frame, s: Settings) {
        val lines = f.lines.ifEmpty { listOf(LrcLine(-1, f.message)) }
        val w = (width - 2 * PAD * dp).toInt().coerceAtLeast(1)
        val next = Key(lines, w, s.fontSp, s.align)
        if (next == key) return
        val newSong = key?.lines != lines
        key = next
        text.textSize = s.fontSp * resources.displayMetrics.scaledDensity
        val align = when (s.align) {
            Align.LEFT -> Layout.Alignment.ALIGN_NORMAL
            Align.CENTER -> Layout.Alignment.ALIGN_CENTER
            Align.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }
        layouts = lines.map {
            val t = it.text.ifEmpty { if (it.timeMs >= 0) "♪" else " " }
            StaticLayout.Builder.obtain(t, 0, t.length, text, w).setAlignment(align).build()
        }
        val gap = (s.fontSp * 0.2f * dp).toInt() // baris lain digambar mengecil, jadi jaraknya sudah ada
        tops = layouts.runningFold(0) { y, l -> y + l.height + gap }
        if (newSong) { scroll = 0f; manualUntil = 0 }
    }

    private fun centerOf(i: Int) = tops[i] + layouts[i].height / 2f

    private fun goal(f: Frame, active: Int): Float = when {
        f.status == Status.PLAIN && f.durationMs > 0 -> tops.last() * (f.posMs.toFloat() / f.durationMs).coerceIn(0f, 1f)
        else -> centerOf(max(active, 0))
    }

    private fun drawLine(c: Canvas, i: Int, active: Int, sinceMs: Long, f: Frame, s: Settings, style: Style) {
        val layout = layouts[i]
        val fromCenter = centerOf(i) - scroll
        if (abs(fromCenter) > height / 2f + layout.height) return
        val edge = 1f - 0.85f * (abs(fromCenter) / (height / 2f)).coerceIn(0f, 1f).let { it * it }
        c.save()
        c.translate(0f, tops[i].toFloat())
        if (i == active) {
            val grow = if (ValueAnimator.areAnimatorsEnabled()) Kinetic.easeOut((sinceMs / GROW_MS).coerceIn(0f, 1f)) else 1f
            shrink(c, layout, grow)
            shadow(s, 1f)
            drawActive(c, layout, i, sinceMs, f, s, style)
        } else {
            // Baris yang baru lewat meredup pelan-pelan, bukan mati mendadak.
            val leaving = if (active >= 0 && i == active - 1) 1f - (sinceMs / 400f).coerceIn(0f, 1f) else 0f
            val dim = if (f.status == Status.SYNCED) 0.55f + 0.45f * leaving else 0.95f
            if (f.status == Status.SYNCED) shrink(c, layout, leaving)
            shadow(s, dim * edge)
            paint(mix(s.restColor, s.accentColor, leaving), dim * edge)
            layout.draw(c)
        }
        c.restore()
    }

    private fun drawActive(c: Canvas, l: StaticLayout, i: Int, sinceMs: Long, f: Frame, s: Settings, style: Style) {
        val t = (sinceMs / ENTER_MS).coerceIn(0f, 1f)
        val out = Kinetic.easeOut(t)
        val cx = l.width / 2f
        val cy = l.height / 2f
        when (style) {
            Style.SLIDE -> {
                c.translate((1 - out) * l.width * 0.3f, 0f)
                full(c, l, s.accentColor, out)
            }
            Style.ZOOM -> {
                val k = 0.6f + 0.4f * Kinetic.overshoot(t)
                c.scale(k, k, cx, cy)
                full(c, l, s.accentColor, out)
            }
            Style.BOUNCE -> {
                c.translate(0f, -text.textSize * 0.7f * abs(cos(t * PI.toFloat() * 2.5f)) * (1 - t))
                full(c, l, s.accentColor, min(1f, t * 4))
            }
            Style.KARAOKE -> {
                full(c, l, s.restColor, 1f)
                paint(s.accentColor, 1f)
                reveal(c, l, sinceMs / singMs(i, f.lines).toFloat())
            }
            Style.TYPE -> {
                full(c, l, s.restColor, 0.2f)
                paint(s.accentColor, 1f)
                reveal(c, l, sinceMs / typeMs(l).toFloat())
            }
            Style.WAVE -> {
                paint(s.accentColor, out)
                wave(c, l, sinceMs)
            }
            Style.GLOW -> {
                val pulse = 0.65f + 0.35f * sin(sinceMs / 260f)
                text.setShadowLayer(12 * dp * pulse * out + 0.1f, 0f, 0f, s.accentColor)
                full(c, l, mix(s.accentColor, Color.WHITE, 0.55f), out)
            }
            Style.HIT -> kinetic.hit(c, l, i, sinceMs, s.accentColor, slab = s.backdrop != Backdrop.LYRICS)
            Style.FLIP -> kinetic.flip(c, l, sinceMs, s.accentColor)
            Style.GLITCH -> kinetic.glitch(c, l, i, sinceMs, s.accentColor)
            Style.DOMINO -> kinetic.domino(c, l, sinceMs, singMs(i, f.lines), s.accentColor)
            Style.SPLIT -> kinetic.split(c, l, sinceMs, s.accentColor)
            Style.FADE, Style.RANDOM -> full(c, l, s.accentColor, out)
        }
    }

    /** Baris yang tidak aktif lebih kecil, menempel ke sisi perataannya. [k] 0 = kecil, 1 = penuh. */
    private fun shrink(c: Canvas, l: StaticLayout, k: Float) {
        if (k >= 1f) return
        val rtl = l.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT
        val x = when (l.alignment) {
            Layout.Alignment.ALIGN_NORMAL -> if (rtl) l.width.toFloat() else 0f
            Layout.Alignment.ALIGN_OPPOSITE -> if (rtl) 0f else l.width.toFloat()
            else -> l.width / 2f
        }
        val size = REST_SCALE + (1 - REST_SCALE) * k
        c.scale(size, size, x, l.height / 2f)
    }

    private fun full(c: Canvas, l: StaticLayout, color: Int, alpha: Float) {
        paint(color, alpha)
        l.draw(c)
    }

    /** Buka teks dari awal sampai [p], baris visual demi baris visual (RTL ikut arahnya). */
    private fun reveal(c: Canvas, l: StaticLayout, p: Float) {
        val total = (0 until l.lineCount).sumOf { l.getLineWidth(it).toDouble() }.toFloat()
        val slack = 8 * dp // supaya shadow dan huruf miring tidak terpotong di tepi
        var left = total * p.coerceIn(0f, 1f)
        for (n in 0 until l.lineCount) {
            if (left <= 0f) return
            val w = l.getLineWidth(n)
            val show = min(left, w)
            val extra = if (show >= w) slack else 0f
            val x0 = l.getLineLeft(n)
            val x1 = l.getLineRight(n)
            c.save()
            if (l.getParagraphDirection(n) == Layout.DIR_RIGHT_TO_LEFT)
                c.clipRect(x1 - show - extra, l.getLineTop(n).toFloat(), x1 + slack, l.getLineBottom(n).toFloat())
            else c.clipRect(x0 - slack, l.getLineTop(n).toFloat(), x0 + show + extra, l.getLineBottom(n).toFloat())
            l.draw(c)
            c.restore()
            left -= w
        }
    }

    /** Tiap kata naik-turun bergiliran. Potongannya selalu di spasi, jadi tidak ada huruf yang terbelah. */
    private fun wave(c: Canvas, l: StaticLayout, sinceMs: Long) {
        val amp = text.textSize * 0.12f
        for (n in 0 until l.lineCount) {
            val cuts = Kinetic.wordCuts(l, n, dp)
            for ((from, to) in cuts.zipWithNext()) {
                val dy = amp * sin(from / (40 * dp) + n - sinceMs / 180f)
                c.save()
                c.translate(0f, dy)
                c.clipRect(from, l.getLineTop(n) - dy.coerceAtLeast(0f), to, l.getLineBottom(n) - dy.coerceAtMost(0f))
                l.draw(c)
                c.restore()
            }
        }
    }

    private fun scheduleNext(
        f: Frame, active: Int, sinceMs: Long, style: Style, particles: Particles,
        replaying: Boolean, moving: Boolean, manual: Boolean, now: Long,
    ) {
        removeCallbacks(redraw)
        val animating = active >= 0 && when (style) {
            Style.WAVE, Style.GLOW -> true
            Style.KARAOKE -> sinceMs < singMs(active, f.lines)
            Style.TYPE -> sinceMs < typeMs(layouts[active])
            Style.GLITCH -> sinceMs <= Kinetic.GLITCH_MS
            Style.DOMINO -> sinceMs <= Kinetic.DOMINO_MS
            else -> sinceMs <= ENTER_MS
        }
        if (moving || ((f.playing || replaying) && animating)) return postInvalidateOnAnimation()
        // Partikel saja cukup 30 fps, sisanya buat game di bawahnya.
        if (f.playing && particles != Particles.NONE) { postDelayed(redraw, 33); return }
        // Tidak ada yang bergerak: tidur sampai baris berikutnya, hemat baterai.
        val wake = when {
            !f.playing -> Long.MAX_VALUE
            f.status == Status.PLAIN -> 50L
            f.status == Status.SYNCED -> wakeIn(f.lines.getOrNull(active + 1)?.timeMs ?: f.durationMs, f.posMs)
            else -> Long.MAX_VALUE
        }
        val delay = if (manual) min(wake, manualUntil - now) else wake
        if (delay != Long.MAX_VALUE) postDelayed(redraw, delay.coerceIn(16, 60_000))
    }

    private fun singMs(i: Int, lines: List<LrcLine>): Long {
        val next = lines.getOrNull(i + 1)?.timeMs ?: (lines[i].timeMs + 4000)
        return ((next - lines[i].timeMs) * 9 / 10).coerceIn(200, 7000)
    }

    private fun typeMs(l: StaticLayout): Long = (l.text.length * 45L).coerceIn(200, 2500)

    /** Pudarnya bayangan dihitung sendiri: tidak semua versi Android ikut memudarkannya bersama teks. */
    private fun shadow(s: Settings, alpha: Float) {
        if (s.transparent) text.setShadowLayer(3 * dp, 0f, dp, (0xE6 * alpha).toInt() shl 24) else text.clearShadowLayer()
    }

    private fun paint(color: Int, alpha: Float) {
        text.color = color
        text.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
    }

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapUp(e: MotionEvent): Boolean { onTap(); return true }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (layouts.isEmpty()) return false
            scroll = (scroll + dy).coerceIn(0f, tops.last().toFloat())
            manualUntil = SystemClock.uptimeMillis() + MANUAL_MS
            invalidate()
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            val y = e.y - height / 2f + scroll
            val i = layouts.indices.firstOrNull { y >= tops[it] && y < tops[it + 1] } ?: return
            val line = key?.lines?.getOrNull(i) ?: return
            if (line.timeMs < 0) return
            manualUntil = 0
            onLineHeld(line)
        }
    })

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean = interactive && gestures.onTouchEvent(e)

    /** Kembali mengikuti lagu setelah di-scroll manual. */
    fun follow() { manualUntil = 0; invalidate() }

    companion object {
        private const val PAD = 14f
        private const val ENTER_MS = 600f
        private const val GROW_MS = 250f
        private const val REST_SCALE = 0.72f
        private const val MANUAL_MS = 4000L

        /**
         * Umur animasi baris aktif setelah gayanya diganti [pickedAgo] ms lalu. Karaoke menyusul
         * empat kali lebih cepat, karena sapuannya harus kembali pas dengan lagu.
         */
        fun replayed(sinceMs: Long, pickedAgo: Long, style: Style): Long =
            min(sinceMs, if (style == Style.KARAOKE) pickedAgo * 4 else pickedAgo)

        /** Baris berikutnya, atau akhir lagu: pratinjau contoh berulang dari awal di situ. */
        fun wakeIn(nextMs: Long, posMs: Long): Long = if (nextMs > posMs) nextMs - posMs else Long.MAX_VALUE

        fun mix(a: Int, b: Int, t: Float): Int {
            fun ch(x: Int, y: Int) = (x + (y - x) * t).toInt()
            return Color.rgb(
                ch(Color.red(a), Color.red(b)), ch(Color.green(a), Color.green(b)), ch(Color.blue(a), Color.blue(b)))
        }
    }
}
