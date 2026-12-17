package id.lirika.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import id.lirika.Backdrop
import id.lirika.Settings
import id.lirika.ui.clipRound
import id.lirika.ui.column
import id.lirika.ui.place
import id.lirika.ui.px
import id.lirika.ui.rounded
import id.lirika.ui.shown
import id.lirika.ui.stack

/** Isi overlay: kartu lagu di atas, panel lirik di bawah. Dipakai jendela melayang dan pratinjau di aplikasi. */
@SuppressLint("ViewConstructor")
class OverlayBody(context: Context, lyrics: LyricsView) : LinearLayout(context) {
    private val dp = resources.displayMetrics.density
    private val card = NowPlayingCard(context)
    private val pill = View(context).apply { background = context.rounded(0x99FFFFFF.toInt(), 2) }
    private val grip = FrameLayout(context).apply { place(pill, 38, 4, Gravity.TOP or Gravity.CENTER_HORIZONTAL) { topMargin = context.px(10) } }
    private val panel = context.column {
        clipRound(Glass.RADIUS)
        stack(grip, height = 22)
        addView(lyrics, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }
    /** Bagian yang bisa ditarik untuk memindahkan overlay. */
    val handles: List<View> = listOf(card, grip)

    init {
        orientation = VERTICAL
        stack(card)
        addView(panel, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    /** [busy] = tombol-tombolnya sedang tampil, jadi garis pegangan ikut tampil walau tanpa latar. */
    fun render(s: Settings, busy: Boolean) {
        card.shown = s.cardVisible
        card.render(s)
        // Tanpa kartu, garis ini satu-satunya pegangan, jadi dibuat lebih tinggi.
        val gripHeight = context.px(if (s.cardVisible) 22 else 32)
        if (grip.layoutParams.height != gripHeight) grip.layoutParams = grip.layoutParams.apply { height = gripHeight }
        card.background = Glass.solid(s, 16 * dp, boost = 1.12f)
        panel.background = Glass.solid(s, Glass.RADIUS * dp)
        (panel.layoutParams as LayoutParams).topMargin = if (s.cardVisible && s.backdrop == Backdrop.PANEL) context.px(6) else 0
        pill.visibility = if (!s.locked && (busy || !s.transparent)) View.VISIBLE else View.INVISIBLE
        panel.requestLayout()
    }
}
