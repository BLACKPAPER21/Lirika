package id.lirika.overlay

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.Intent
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
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import java.util.function.Consumer
import id.lirika.Backdrop
import id.lirika.Bounds
import id.lirika.R
import id.lirika.Store
import id.lirika.Theme
import id.lirika.ui.SearchActivity
import id.lirika.ui.column
import id.lirika.ui.icon
import id.lirika.ui.onTap
import id.lirika.ui.pad
import id.lirika.ui.rounded
import id.lirika.ui.shown
import id.lirika.ui.stack
import id.lirika.ui.text

/** Jendela melayang. Tampilannya selalu turunan dari [Store]; panggil [render] tiap ada perubahan. */
@SuppressLint("ClickableViewAccessibility")
class OverlayWindow(private val ctx: Context) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val dp = ctx.resources.displayMetrics.density
    private val root = FrameLayout(ctx)
    private val lyrics = LyricsView(ctx)
    private val body = OverlayBody(ctx, lyrics)
    private val bar = LinearLayout(ctx)
    private val controls = ctx.column { visibility = View.GONE }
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
    private var painted: Theme? = null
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
        root.addView(body, MATCH_PARENT, MATCH_PARENT)
        controls.stack(bar, height = 50)
        controls.addView(resizeHandle(), LinearLayout.LayoutParams(px(48), px(32)).apply { topMargin = px(6); gravity = Gravity.END })
        root.addView(controls, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        body.handles.forEach { v ->
            v.setOnTouchListener(Drag { dx, dy, from -> applyBounds(from.copy(x = from.x + dx, y = from.y + dy)) })
        }
        lyrics.onTap = { showControls(!controls.shown) }
        lyrics.onLineHeld = { line ->
            // Offset baru supaya posisi sekarang tepat jatuh di baris yang ditekan.
            Store.setOffset(line.timeMs - Store.playerPosition())
            showControls(true)
        }
        dialog.setContentView(root, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
    }

    /** Dibangun ulang tiap tema ganti. */
    private fun buildControls(theme: Theme) {
        val look = theme.onOverlay
        bar.removeAllViews()
        bar.background = ctx.rounded((theme.overlay and 0xFFFFFF) or 0xF5000000.toInt(), 17)
        button(R.drawable.lu_refresh_cw, look.ikon, "Sinkron ulang") { lyrics.follow(); OverlayService.resync(ctx) }
        nudge("−½s", "Lirik lebih lambat setengah detik", -500)
        nudge("+½s", "Lirik lebih cepat setengah detik", 500)
        button(R.drawable.lu_search, theme.foto, "Cari lirik") {
            ctx.startActivity(Intent(ctx, SearchActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
        button(R.drawable.lu_lock, look.aksi, "Kunci, sentuhan tembus ke aplikasi di bawah") { Store.set { it.copy(locked = true) } }
        button(R.drawable.lu_x, look.peringatan, "Tutup overlay") { Store.set { it.copy(overlayOn = false) } }
    }

    /** Di luar panel, pojok kanan bawah. Diberi alas gelap supaya kelihatan di atas game seterang apa pun. */
    private fun resizeHandle() = ctx.icon(R.drawable.lu_move_diagonal_2, Theme.SENJA.foto).apply {
        contentDescription = "Geser untuk ubah ukuran"
        background = ctx.rounded(0x99101222.toInt(), 12)
        pad(14, 6)
        setOnTouchListener(Drag { dx, dy, from -> resize(from, dx, dy) })
    }

    private fun button(icon: Int, color: Int, desc: String, onClick: () -> Unit) =
        addControl(ctx.icon(icon, color).apply { scaleType = ImageView.ScaleType.CENTER }, desc, onClick)

    private fun nudge(label: String, desc: String, ms: Long) = addControl(
        ctx.text(label, 17f, Store.settings.theme.foto).apply { gravity = Gravity.CENTER }, desc,
    ) { Store.setOffset(Store.state.offsetMs + ms) }

    private fun addControl(v: View, desc: String, onClick: () -> Unit) {
        v.contentDescription = desc
        v.onTap { onClick(); if (attached) showControls(controls.shown) }
        bar.addView(v, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
    }

    private fun showControls(show: Boolean) {
        val on = show && !Store.settings.locked
        root.removeCallbacks(hideControls)
        if (controls.shown != on) {
            controls.shown = on
            body.render(Store.settings, busy = on)
            applyBounds(bounds) // jendelanya memanjang selama tombol tampil
        }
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
        if (painted != s.theme) {
            painted = s.theme
            buildControls(s.theme)
        }
        body.render(s, busy = controls.shown)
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
        val fit = b.clamp(sw, sh, px(280), px(150))
        bounds = fit.copy(y = fit.y.coerceAtLeast(minOf(minTop(), sh - fit.h)))
        params.x = bounds.x
        params.y = bounds.y
        params.width = bounds.w
        // Tombol muncul di bawah panel; kalau sudah mepet tepi layar, menumpang di atas liriknya.
        val extra = if (controls.shown) px(CONTROLS_DP).coerceAtMost((sh - navBar() - bounds.y - bounds.h).coerceAtLeast(0)) else 0
        params.height = bounds.h + extra
        if (body.layoutParams.height != bounds.h) {
            body.layoutParams.height = bounds.h
            body.requestLayout()
        }
        window.attributes = params
    }

    /** Tanpa kartu, satu-satunya pegangan adalah garis kecil; jangan sampai tertutup status bar yang menelan sentuhan. */
    private fun minTop(): Int = when {
        Store.settings.cardVisible -> 0
        Build.VERSION.SDK_INT < 30 -> px(32)
        else -> wm.maximumWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
    }

    /** Navigation bar menelan sentuhan di bawahnya; 0 kalau sedang disembunyikan game. */
    private fun navBar(): Int = if (Build.VERSION.SDK_INT < 30) 0
        else wm.maximumWindowMetrics.windowInsets.getInsets(WindowInsets.Type.navigationBars()).bottom

    /** Pojok kiri atas diam di tempat; ukuran berhenti di tepi layar. */
    private fun resize(from: Bounds, dx: Int, dy: Int) {
        val (sw, sh) = screen()
        applyBounds(from.copy(w = minOf(from.w + dx, sw - from.x), h = minOf(from.h + dy, sh - from.y)))
    }

    private fun px(v: Int) = (v * dp).toInt()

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
        /** Jarak 6 + tombol 50 + pegangan ukuran 6 + 32. */
        private const val CONTROLS_DP = 94
        private const val BASE_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
    }
}
