package id.lirika.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Typeface
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import id.lirika.Fonts
import id.lirika.R
import id.lirika.Settings
import id.lirika.Store
import id.lirika.ui.clipRound
import id.lirika.ui.column
import id.lirika.ui.fill
import id.lirika.ui.oneLine
import id.lirika.ui.pad
import id.lirika.ui.row
import id.lirika.ui.shown
import id.lirika.ui.side
import id.lirika.ui.stack
import id.lirika.ui.text

@SuppressLint("ViewConstructor")
class NowPlayingCard(context: Context) : LinearLayout(context) {
    private val dp = resources.displayMetrics.density
    private val art = ImageView(context)
    private val title = label(16f, Fonts.bold)
    private val artist = label(14f, Fonts.semi)
    private val brand = label(17f, Fonts.brand).apply { text = "Lirika"; pad(0, 0, 3, 0) } // huruf miring butuh ruang di kanan
    private val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal)
    private var shownArt: Bitmap? = null
    private val tick = object : Runnable {
        override fun run() {
            progress.progress = Store.positionNow().toInt()
            removeCallbacks(this)
            if (Store.state.playback.playing && isAttachedToWindow) postDelayed(this, 1000)
        }
    }

    init {
        orientation = VERTICAL
        clipRound(16)
        art.scaleType = ImageView.ScaleType.CENTER_CROP
        art.clipRound(9)
        art.setImageResource(R.drawable.lirika_logo)
        stack(context.row {
            pad(9, 8, 14, 6)
            side(art, 40, 40)
            fill(context.column { stack(title); stack(artist) }, start = 11)
            side(brand, start = 10)
        })
        addView(progress, LayoutParams(LayoutParams.MATCH_PARENT, (2 * dp).toInt()))
    }

    private fun label(sp: Float, face: Typeface) =
        context.text("", sp, face = face).oneLine().apply { includeFontPadding = false }

    fun render(s: Settings) {
        val st = Store.state
        title.text = st.track?.title ?: "Belum ada lagu"
        artist.text = st.track?.artist ?: "Putar musik dulu"
        title.setTextColor(s.textColor)
        artist.setTextColor(s.textColor and 0xB3FFFFFF.toInt())
        brand.setTextColor(s.textColor)
        listOf(title, artist, brand).forEach {
            if (s.transparent) it.setShadowLayer(3 * dp, 0f, dp, 0xE6000000.toInt()) else it.setShadowLayer(0f, 0f, 0f, 0)
        }
        brand.shown = s.showBrand
        if (st.art !== shownArt) {
            shownArt = st.art
            if (st.art != null) art.setImageBitmap(st.art) else art.setImageResource(R.drawable.lirika_logo)
        }
        progress.max = (st.track?.durationMs ?: 0).toInt().coerceAtLeast(1)
        progress.progressTintList = ColorStateList.valueOf(s.accentColor)
        progress.progressBackgroundTintList = ColorStateList.valueOf(s.textColor)
        progress.visibility = if (st.track != null) View.VISIBLE else View.INVISIBLE
        tick.run()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        tick.run()
    }
}
