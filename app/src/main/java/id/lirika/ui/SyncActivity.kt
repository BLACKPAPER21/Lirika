package id.lirika.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import id.lirika.Fonts
import id.lirika.Store
import id.lirika.Track
import id.lirika.lyrics.Lrc
import id.lirika.lyrics.LrcLine
import id.lirika.lyrics.Lyrics
import id.lirika.lyrics.LyricsLoader
import id.lirika.media.MediaWatch

/** Menandai waktu tiap baris sambil lagunya diputar; hasilnya jadi lirik sinkron lagu itu. */
class SyncActivity : Screen() {
    /** Lagu dan teks saat layar dibuka. */
    private val track: Track? = Store.state.track
    private val lines: List<String> = Store.state.lines.map { it.text }.filter { it.isNotEmpty() }
    private var started = false
    private var stamps: List<Long> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        stamps = savedInstanceState?.getLongArray(STAMPS)?.toList().orEmpty().take(lines.size)
        started = stamps.isNotEmpty()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (track == null || lines.isEmpty()) finish()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putLongArray(STAMPS, stamps.toLongArray())
    }

    override fun onResume() {
        super.onResume()
        Store.update { it.copy(searching = true) } // overlay minggir dulu
    }

    override fun onPause() {
        Store.update { it.copy(searching = false) }
        super.onPause()
    }

    override fun build(): View = page(header("Sinkronkan lirik")) {
        val about = note("", 16f)
        val before = line(17f, skin.redup)
        val next = line(28f, skin.lirik)
        val after = line(17f, skin.redup)
        val progress = SongProgress(this@SyncActivity).apply { accent = skin.aksi }
        val tap = tapPad()
        val start = button("Putar dari awal") { restart() }
        val undo = button("Ulangi baris sebelumnya", main = false) { undo() }
        val save = button("Simpan") { save() }
        val again = button("Mulai lagi dari awal", main = false) { restart() }
        stack(about, 8)
        stack(before, 26)
        stack(next, 10)
        stack(after, 10)
        stack(progress, 26, height = 48)
        stack(tap, 14)
        stack(start, 14)
        stack(save, 14)
        stack(undo, 12)
        stack(again, 12)
        bind {
            if (track != null && Store.state.track?.isSameRecording(track) == false && !isFinishing) {
                toast("Lagunya ganti, sinkronisasi dibatalkan")
                finish()
            }
            val n = stamps.size
            val done = n >= lines.size
            about.text = when {
                !started -> "Lagu diputar dari awal. Ketuk tombol besar tepat saat tiap baris mulai dinyanyikan."
                done -> "Semua baris sudah ditandai. Simpan supaya dipakai setiap lagu ini diputar."
                else -> "Baris ${n + 1} dari ${lines.size}"
            }
            before.text = lines.getOrNull(n - 1).orEmpty()
            next.text = lines.getOrNull(n) ?: "Selesai"
            after.text = lines.getOrNull(n + 1).orEmpty()
            tap.shown = started && !done
            start.shown = !started
            save.shown = done
            undo.shown = n > 0
            again.shown = started
            progress.invalidate()
        }
    }

    private fun line(size: Float, color: Int) =
        text("", size, color, Fonts.bold).apply { gravity = Gravity.CENTER; minLines = if (size > 20) 2 else 1 }

    /** Dihitung saat jari menyentuh, bukan saat diangkat; klik tetap ada untuk pembaca layar. */
    @SuppressLint("ClickableViewAccessibility")
    private fun tapPad() = text("Ketuk saat baris ini mulai", 20f, skin.dasar, Fonts.bold).apply {
        gravity = Gravity.CENTER
        minHeight = px(150)
        background = ripple(rounded(skin.aksi, 24))
        onTap { mark() }
        setOnTouchListener { v, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) mark()
            v.isPressed = e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE
            true
        }
    }

    private fun mark() {
        if (stamps.size >= lines.size || !Store.state.playback.playing) return
        val at = (Store.playerPosition() - REACTION_MS).coerceAtLeast((stamps.lastOrNull() ?: -1) + 1)
        stamps = stamps + at
        refresh()
    }

    private fun restart() {
        started = true
        stamps = emptyList()
        MediaWatch.playFrom(0)
        refresh()
    }

    /** Mundur sedikit sebelum baris itu, supaya sempat bersiap. */
    private fun undo() {
        val last = stamps.lastOrNull() ?: return
        stamps = stamps.dropLast(1)
        MediaWatch.playFrom((last - REWIND_MS).coerceAtLeast(0))
        refresh()
    }

    private fun save() {
        val t = track ?: return
        LyricsLoader.choose(t, Lyrics(Lrc.format(stamps.zip(lines, ::LrcLine)), lines.joinToString("\n")))
        toast("Lirik sinkron disimpan")
        finish()
    }

    private companion object {
        const val STAMPS = "stamps"
        /** Jari selalu sedikit telat dari telinga. Naikkan kalau hasilnya masih terlambat. */
        const val REACTION_MS = 150L
        const val REWIND_MS = 4_000L
    }
}
