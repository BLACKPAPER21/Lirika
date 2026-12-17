package id.lirika.overlay

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.input.InputManager
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.Consumer
import id.lirika.Backdrop
import id.lirika.Bounds
import id.lirika.R
import id.lirika.Store
import id.lirika.ui.SearchActivity

/** Jendela melayang. Tampilannya selalu turunan dari [Store]; panggil [render] tiap ada perubahan. */
@SuppressLint("ClickableViewAccessibility")
class OverlayWindow(private val ctx: Context) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val dp = ctx.resources.displayMetrics.density
    private val root = FrameLayout(ctx)
    private val card = NowPlayingCard(ctx)
    private val grip = FrameLayout(ctx)
    private val lyrics = LyricsView(ctx)
    private val controls = LinearLayout(ctx)
    private val background = GradientDrawable()
    private val hideControls = Runnable { showControls(false) }
    /**
     * Jendelanya Dialog, bukan View polos: cuma Window yang bisa mem-blur seluas dirinya sendiri.
     * FLAG_BLUR_BEHIND pada View polos akan mem-blur seluruh layar game.
     */
    private val dialog = Dialog(ctx, R.style.OverlayWindow).apply { setCancelable(false) }
    private val window = checkNotNull(dialog.window)
    private val onBlurChanged = Consumer<Boolean> { if (attached) render() }
    private var attached = false
    private var dragging = false
    private var bounds = Bounds(0, 0, 0, 0)

    private val params = WindowManager.LayoutParams(
        0, 0, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, BASE_FLAGS, PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        title = "Lirika"
        if (Build.VERSION.SDK_INT >= 30) {
            // Koordinat dihitung dari pojok layar fisik, jadi posisi tidak melompat
            // saat game menyembunyikan status bar atau punya notch.
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }

    /** Lebar x tinggi area yang boleh ditempati. */
    private fun screen(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= 30) wm.maximumWindowMetrics.bounds.let { it.width() to it.height() }
        else ctx.resources.displayMetrics.let { it.widthPixels to it.heightPixels }

    init {
        root.clipToOutline = true
        root.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, 18 * dp)
        }
        val pill = View(ctx).apply { background = round(0x99FFFFFF.toInt(), 2f) }
        grip.addView(pill, FrameLayout.LayoutParams(px(36), px(4), Gravity.CENTER))
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(card, MATCH_PARENT, WRAP_CONTENT)
            addView(grip, MATCH_PARENT, px(26))
            addView(lyrics, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        root.addView(column, MATCH_PARENT, MATCH_PARENT)
        buildControls()
        root.addView(controls, FrameLayout.LayoutParams(MATCH_PARENT, px(44), Gravity.BOTTOM))

        listOf(card, grip).forEach { v ->
            v.setOnTouchListener(Drag { dx, dy, from -> applyBounds(from.copy(x = from.x + dx, y = from.y + dy)) })
        }
        lyrics.onTap = { showControls(controls.visibility != View.VISIBLE) }
        lyrics.onLineHeld = { line ->
            // Offset baru supaya posisi sekarang tepat jatuh di baris yang ditekan.
            Store.setOffset(line.timeMs - Store.playerPosition())
            showControls(true)
        }
        dialog.setContentView(root, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
    }

    private fun buildControls() {
        controls.background = GradientDrawable().apply { setColor(0xF0101B33.toInt()) }
        button(R.drawable.ic_sync, "Sinkron ulang") { lyrics.follow(); OverlayService.resync(ctx) }
        nudge("−½s", "Lirik lebih lambat setengah detik", -500)
        nudge("+½s", "Lirik lebih cepat setengah detik", 500)
        button(R.drawable.ic_search, "Cari lirik") {
            ctx.startActivity(Intent(ctx, SearchActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
        button(R.drawable.ic_lock, "Kunci, sentuhan tembus ke aplikasi di bawah") { Store.set { it.copy(locked = true) } }
        button(R.drawable.ic_close, "Tutup overlay") { Store.set { it.copy(overlayOn = false) } }
        button(R.drawable.ic_resize, "Geser untuk ubah ukuran") {}.setOnTouchListener(
            Drag { dx, dy, from -> resize(from, dx, dy) })
    }

    private fun button(icon: Int, desc: String, onClick: () -> Unit): View {
        val b = ImageButton(ctx).apply { setImageResource(icon) }
        return addControl(b, desc, onClick)
    }

    private fun nudge(label: String, desc: String, ms: Long) {
        val t = TextView(ctx).apply {
            text = label
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(0xFFF6F1E4.toInt())
        }
        addControl(t, desc) { Store.setOffset(Store.state.offsetMs + ms) }
    }

    private fun addControl(v: View, desc: String, onClick: () -> Unit): View {
        v.contentDescription = desc
        v.background = null
        v.setOnClickListener { onClick(); if (attached) showControls(controls.visibility == View.VISIBLE) }
        controls.addView(v, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        return v
    }

    private fun showControls(show: Boolean) {
        val on = show && !Store.settings.locked
        root.removeCallbacks(hideControls)
        controls.visibility = if (on) View.VISIBLE else View.GONE
        grip.getChildAt(0).visibility = if (on) View.VISIBLE else View.INVISIBLE
        if (on) root.postDelayed(hideControls, 5000)
    }

    /** false kalau sistem menolak (izin dicabut). */
    fun show(): Boolean {
        if (attached) return true
        render()
        return try {
            dialog.show()
            attached = true
            if (Build.VERSION.SDK_INT >= 31) wm.addCrossWindowBlurEnabledListener(ctx.mainExecutor, onBlurChanged)
            showControls(true)
            true
        } catch (e: RuntimeException) { // BadTokenException / SecurityException
            Log.w("Lirika", "Overlay ditolak sistem", e)
            false
        }
    }

    fun hide() {
        if (!attached) return
        attached = false
        dragging = false
        root.removeCallbacks(hideControls)
        if (Build.VERSION.SDK_INT >= 31) wm.removeCrossWindowBlurEnabledListener(onBlurChanged)
        dialog.dismiss()
    }

    fun render() {
        val s = Store.settings
        window.decorView.visibility = if (Store.state.searching) View.INVISIBLE else View.VISIBLE
        paintBackdrop()
        card.visibility = if (s.cardVisible) View.VISIBLE else View.GONE
        grip.visibility = if (s.cardVisible || s.locked) View.GONE else View.VISIBLE
        card.render(s)
        lyrics.invalidate()
        if (s.locked) showControls(false)

        val lockedAlpha = min(s.opacity / 100f, maxClickThroughAlpha())
        params.alpha = if (s.locked) lockedAlpha else s.opacity / 100f
        params.flags = if (s.locked) BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else BASE_FLAGS
        // Selagi ditarik, posisi ikut jari, bukan posisi tersimpan.
        applyBounds(if (dragging) bounds else s.bounds ?: defaultBounds())
    }

    private fun paintBackdrop() {
        val s = Store.settings
        val blur = s.backdrop == Backdrop.GLASS && Glass.canBlur(ctx)
        Glass.paint(background, s, blur, dp)
        window.setBackgroundDrawable(background)
        if (Build.VERSION.SDK_INT >= 31) window.setBackgroundBlurRadius(if (blur) px(Glass.BLUR_DP) else 0)
    }

    /** Android 12+ membuang sentuhan yang lewat di bawah jendela yang lebih pekat dari batas ini. */
    private fun maxClickThroughAlpha(): Float =
        if (Build.VERSION.SDK_INT < 31) 1f
        else ctx.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch

    private fun min(a: Float, b: Float) = if (a < b) a else b

    private fun defaultBounds(): Bounds {
        val (sw, sh) = screen()
        val w = minOf(sw * 9 / 10, px(420))
        return Bounds((sw - w) / 2, sh / 8, w, px(250))
    }

    private fun applyBounds(b: Bounds) {
        val (sw, sh) = screen()
        val fit = b.clamp(sw, sh, px(280), px(130))
        bounds = fit.copy(y = fit.y.coerceAtLeast(minOf(minTop(), sh - fit.h)))
        params.x = bounds.x
        params.y = bounds.y
        params.width = bounds.w
        params.height = bounds.h
        window.attributes = params
    }

    /** Tanpa kartu, satu-satunya pegangan adalah garis kecil; jangan sampai tertutup status bar yang menelan sentuhan. */
    private fun minTop(): Int = when {
        Store.settings.cardVisible -> 0
        Build.VERSION.SDK_INT < 30 -> px(32)
        else -> wm.maximumWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
    }

    /** Pojok kiri atas diam di tempat; ukuran berhenti di tepi layar. */
    private fun resize(from: Bounds, dx: Int, dy: Int) {
        val (sw, sh) = screen()
        applyBounds(from.copy(w = minOf(from.w + dx, sw - from.x), h = minOf(from.h + dy, sh - from.y)))
    }

    private fun px(v: Int) = (v * dp).toInt()

    private fun round(color: Int, r: Float) = GradientDrawable().apply { setColor(color); cornerRadius = r * dp }

    private inner class Drag(val move: (dx: Int, dy: Int, from: Bounds) -> Unit) : View.OnTouchListener {
        private var startX = 0f
        private var startY = 0f
        private var from = bounds

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = e.rawX
                    startY = e.rawY
                    from = bounds
                    dragging = true
                    showControls(true)
                }
                MotionEvent.ACTION_MOVE -> move((e.rawX - startX).toInt(), (e.rawY - startY).toInt(), from)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragging = false
                    Store.set { it.copy(bounds = bounds) }
                    showControls(true)
                }
            }
            return true
        }
    }

    companion object {
        private const val BASE_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
    }
}
