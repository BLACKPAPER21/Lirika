package id.lirika.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.TextView
import id.lirika.Align
import id.lirika.Backdrop
import id.lirika.Fonts
import id.lirika.R
import id.lirika.Settings
import id.lirika.Status
import id.lirika.Store
import id.lirika.lyrics.Lrc
import id.lirika.lyrics.LrcLine
import id.lirika.overlay.Frame
import id.lirika.overlay.Glass
import id.lirika.overlay.LyricsView
import id.lirika.overlay.OverlayBody
import id.lirika.overlay.storeFrame

private const val DEMO_MS = 20_000L
private val DEMO = listOf("Jauh di balik bukit", "Kita mengejar senja", "Sebelum malam tiba", "Langit pelan berganti", "Lalu kita pun pulang")
    .mapIndexed { i, t -> LrcLine(i * 4000L, t) }

/** Lirik lagu sekarang; contoh kalau belum ada atau masih intro, supaya efeknya selalu kelihatan. */
fun previewFrame(): Frame {
    val song = storeFrame()
    if (song.status == Status.SYNCED && Lrc.activeIndex(song.lines, song.posMs) >= 0) return song
    val pos = SystemClock.elapsedRealtime() % DEMO_MS
    return Frame(DEMO, Status.SYNCED, "", pos, DEMO_MS, playing = true, seed = 0)
}

fun clock(ms: Long): String = (ms / 1000).let { "%d:%02d".format(it / 60, it % 60) }

/** Di atas foto yang sudah digelapkan: tanpa kotak dan tanpa bayangan. */
fun onPhoto(s: Settings) = s.onDark().copy(backdrop = Backdrop.PANEL, fontSp = 26, align = Align.LEFT)

/** Pratinjau beranda, tapi liriknya seperti overlay apa adanya. [tweak] untuk mencoba warna sebelum dipakai. */
fun Screen.overlayPreview(tweak: (Settings) -> Settings = { it }): View {
    val preview = SongPreview(this, tweak)
    bind { preview.render(it) }
    return row { pad(20, 0); fill(preview.view, height = 312) }
}

/** Keterangan "Spotify" dengan ikon gelombang di pojok foto. */
fun Context.sourceChip(label: TextView, wave: View) = row {
    background = rounded(0xCC0A1121.toInt(), 20)
    pad(12, 0, 14, 0)
    side(wave, 24, 24)
    side(label, start = 8)
}

/** Foto senja dengan lirik di atasnya, untuk layar Tema dan Siaran PC. */
fun Context.sunset(scrim: Int, lyrics: LyricsView, build: FrameLayout.() -> Unit = {}) =
    photo(picture(R.drawable.bg_senja), scrim) {
        place(lyrics)
        build()
    }

/**
 * Sampul album, lirik, dan posisi lagu. Dengan [overlay] (layar setelan), liriknya digambar seperti
 * overlay: ukuran, perataan, latar, dan kartunya ikut setelan, dan ada contoh kalau belum ada lagu.
 */
class SongPreview(private val screen: Screen, private val overlay: ((Settings) -> Settings)? = null) {
    private val skin = screen.skin
    private val image = screen.picture(R.drawable.bg_senja)
    private val scrim = View(screen)
    private val source = screen.text("", 14f, skin.foto)
    private val wave = screen.icon(R.drawable.lu_audio_lines)
    private val chip = screen.sourceChip(source, wave)
    private val lyrics = LyricsView(screen, if (overlay != null) ::previewFrame else ::storeFrame,
        interactive = false, tweak = overlay ?: { onPhoto(it).copy(align = it.align) })
    private val glass = GradientDrawable()
    private val body = if (overlay != null) OverlayBody(screen, lyrics).apply { background = glass } else null
    private val progress = SongProgress(screen)
    private var shownArt: Bitmap? = null

    private val song = FrameLayout(screen).apply {
        place(chip, WRAP_CONTENT, 34) { marginStart = context.px(16); topMargin = context.px(16) }
        // 14dp tepi LyricsView + 6 = 20, sejajar dengan bilah posisi.
        if (body != null) place(body, height = 190) { marginStart = context.px(20); marginEnd = context.px(20); topMargin = context.px(57) }
        else place(lyrics, height = 180) { marginStart = context.px(6); marginEnd = context.px(6); topMargin = context.px(60) }
        place(progress, height = 48, gravity = Gravity.BOTTOM) {
            marginStart = context.px(20); marginEnd = context.px(20); bottomMargin = context.px(14)
        }
    }
    private val empty = screen.column {
        gravity = Gravity.CENTER_HORIZONTAL
        side(context.icon(R.drawable.lu_music, skin.lirik), 48, 48)
        stack(context.text("Belum ada lagu", 26f, skin.foto, Fonts.bold).apply { gravity = Gravity.CENTER }, 22)
        stack(context.text("Putar lagu di aplikasi musikmu untuk melihat liriknya.", 16f, skin.foto, Fonts.medium)
            .apply { gravity = Gravity.CENTER }, 8)
    }

    val view: View = screen.photo(image, 0) {
        place(scrim)
        place(song)
        place(empty, height = WRAP_CONTENT, gravity = Gravity.CENTER_VERTICAL) { marginStart = context.px(38); marginEnd = context.px(38) }
    }

    fun render(s: Settings) {
        val st = Store.state
        val has = st.track != null
        song.shown = has || body != null
        empty.shown = !song.shown
        if (st.art !== shownArt) {
            shownArt = st.art
            if (st.art != null) image.setImageBitmap(st.art) else image.setImageResource(R.drawable.bg_senja)
        }
        // Sampul album bisa terang, jadi peredupnya lebih pekat daripada untuk gambar bawaan.
        scrim.setBackgroundColor(if (st.art != null) 0xB0070C19.toInt() else if (song.shown) 0x6B070C19 else 0x96101222.toInt())
        chip.shown = st.source.isNotEmpty()
        source.text = st.source
        val look = overlay?.invoke(s) ?: s
        val accent = look.onDark().accentColor
        wave.tint(accent)
        progress.accent = accent
        progress.shown = (st.track?.durationMs ?: 0) > 0
        progress.invalidate()
        if (body != null) {
            Glass.paint(glass, look, Glass.canBlur(screen), screen.resources.displayMetrics.density)
            body.alpha = look.opacity / 100f
            body.render(look.copy(locked = false), busy = true)
        }
        lyrics.invalidate()
    }
}

/** Bilah posisi lagu dengan waktu di kedua ujungnya. Hanya tampilan, tidak bisa digeser. */
@SuppressLint("ViewConstructor")
class SongProgress(screen: Screen) : View(screen) {
    var accent = 0
    private val words = screen.skin.foto
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.semi
        textSize = 14 * resources.displayMetrics.scaledDensity
    }

    override fun onDraw(c: Canvas) {
        val total = Store.state.track?.durationMs ?: return
        if (total <= 0) return
        val pos = Store.playerPosition()
        val y = 7 * dp
        val x = width * (pos.toFloat() / total).coerceIn(0f, 1f)
        bar(c, 0x50FFFFFF, width.toFloat(), y)
        bar(c, accent, x, y)
        c.drawCircle(x.coerceIn(5 * dp, width - 5 * dp), y, 5 * dp, paint)
        paint.color = words
        val base = y + 10 * dp - paint.fontMetrics.ascent
        c.drawText(clock(pos), 0f, base, paint)
        val end = clock(total)
        c.drawText(end, width - paint.measureText(end), base, paint)
        if (Store.state.playback.playing) postInvalidateDelayed(500)
    }

    private fun bar(c: Canvas, color: Int, to: Float, y: Float) {
        paint.color = color
        c.drawRoundRect(0f, y - 2 * dp, to, y + 2 * dp, 2 * dp, 2 * dp, paint)
    }
}
