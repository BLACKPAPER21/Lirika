package id.lirika.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Outline
import android.graphics.Typeface
import android.text.SpannableString
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import id.lirika.R
import id.lirika.Settings
import id.lirika.Store

@SuppressLint("ViewConstructor")
class NowPlayingCard(context: Context) : LinearLayout(context) {
    private val dp = resources.displayMetrics.density
    private val art = ImageView(context)
    private val title = label(14f, bold = true)
    private val artist = label(12f, bold = false)
    private val brand = label(13f, bold = true)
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
        val pad = (10 * dp).toInt()
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad, pad, (6 * dp).toInt())
        }
        art.scaleType = ImageView.ScaleType.CENTER_CROP
        art.clipToOutline = true
        art.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, 8 * dp)
        }
        art.setImageResource(R.drawable.ic_lirika)
        val size = (38 * dp).toInt()
        row.addView(art, LayoutParams(size, size))
        val texts = LinearLayout(context).apply { orientation = VERTICAL; addView(title); addView(artist) }
        row.addView(texts, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = pad; marginEnd = pad })
        row.addView(brand)
        addView(row)
        addView(progress, LayoutParams(LayoutParams.MATCH_PARENT, (2 * dp).toInt()))
    }

    private fun label(sp: Float, bold: Boolean) = TextView(context).apply {
        textSize = sp
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    fun render(s: Settings) {
        val st = Store.state
        title.text = st.track?.title ?: "Belum ada lagu"
        artist.text = st.track?.artist ?: "Putar musik dulu"
        title.setTextColor(s.textColor)
        artist.setTextColor(s.textColor and 0xB3FFFFFF.toInt())
        listOf(title, artist, brand).forEach {
            if (s.transparent) it.setShadowLayer(3 * dp, 0f, dp, 0xE6000000.toInt()) else it.setShadowLayer(0f, 0f, 0f, 0)
        }
        brand.visibility = if (s.showBrand) View.VISIBLE else View.GONE
        brand.text = wordmark(s.accentColor, s.textColor)
        if (st.art !== shownArt) {
            shownArt = st.art
            if (st.art != null) art.setImageBitmap(st.art) else art.setImageResource(R.drawable.ic_lirika)
        }
        progress.max = (st.track?.durationMs ?: 0).toInt().coerceAtLeast(1)
        progress.progressTintList = ColorStateList.valueOf(s.accentColor)
        progress.progressBackgroundTintList = ColorStateList.valueOf(s.textColor)
        tick.run()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        tick.run()
    }

    companion object {
        /** Wordmark Lirika: separuh sudah "dinyanyikan", sama seperti ikonnya. */
        fun wordmark(sung: Int, rest: Int) = SpannableString("lirika").apply {
            setSpan(ForegroundColorSpan(sung), 0, 4, 0)
            setSpan(ForegroundColorSpan(rest), 4, 6, 0)
        }
    }
}
