package id.lirika.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import id.lirika.Fonts
import id.lirika.R
import id.lirika.Store
import id.lirika.Theme
import id.lirika.media.MediaWatch
import id.lirika.overlay.OverlayService
import id.lirika.Settings as Prefs

/** Dasar semua layar: isi mengikuti setelan terbaru, dan dibangun ulang kalau temanya ganti. */
abstract class Screen : Activity() {
    open val theme: Theme get() = Store.settings.theme
    private var painted: Theme? = null
    /** Tiap kontrol mendaftarkan cara menyegarkan dirinya sendiri dari setelan terbaru. */
    private var refreshers: List<() -> Unit> = emptyList()
    private val onChange: () -> Unit = { refresh() }
    private var scroller: ScrollView? = null

    protected abstract fun build(): View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refresh()
    }

    override fun onResume() {
        super.onResume()
        Store.observe(onChange)
        MediaWatch.start(this)
        OverlayService.sync(this) // pulih setelah force-stop
        refresh()
    }

    override fun onPause() {
        Store.unobserve(onChange)
        MediaWatch.stop(this)
        super.onPause()
    }

    fun bind(apply: (Prefs) -> Unit) { refreshers = refreshers + { apply(Store.settings) } }

    protected fun refresh() {
        if (painted != theme) {
            painted = theme
            refreshers = emptyList()
            paintWindow()
            val y = scroller?.scrollY ?: 0
            setInsetContent(build())
            scroller?.let { s -> s.post { s.scrollTo(0, y) } }
        }
        refreshers.forEach { it() }
    }

    @Suppress("DEPRECATION")
    private fun paintWindow() {
        window.setBackgroundDrawable(ColorDrawable(theme.dasar))
        window.statusBarColor = theme.dasar
        window.navigationBarColor = theme.dasar
        if (Build.VERSION.SDK_INT >= 30) {
            val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.decorView.windowInsetsController?.setSystemBarsAppearance(if (theme.light) bars else 0, bars)
        } else {
            window.decorView.systemUiVisibility =
                if (theme.light) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
        }
    }

    /** Edge-to-edge wajib di Android 15+: geser isi menjauhi status bar, notch, dan keyboard. */
    @Suppress("DEPRECATION")
    private fun setInsetContent(v: View) {
        v.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(i.left, i.top, i.right, i.bottom)
            } else {
                view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        setContentView(v)
        v.requestApplyInsets()
    }

    // ---- Kerangka ----

    protected fun header(title: String): View = row {
        pad(9, 6, 20, 9)
        side(iconButton(R.drawable.lu_arrow_left, "Kembali", skin.teks, 25) { finish() }, 48, 48)
        fill(heading(title, 27f, Fonts.bold).oneLine(), start = 5)
    }

    /** Judul diam di atas, isinya bisa digulir. [fixed] ikut diam, kecuali layarnya terlalu pendek (HP miring). */
    protected fun page(top: View, fixed: View? = null, body: LinearLayout.() -> Unit): View = column {
        stack(top)
        val roomy = resources.configuration.screenHeightDp >= 600
        if (fixed != null && roomy) stack(fixed)
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            addView(column {
                if (fixed != null && !roomy) stack(fixed)
                stack(column { pad(20, 0, 20, 24); body() })
            })
        }
        scroller = scroll
        addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    // ---- Pindah layar ----

    fun go(to: Class<out Activity>) = startActivity(Intent(this, to))

    fun open(i: Intent, quiet: Boolean = false): Boolean = try {
        startActivity(i)
        true
    } catch (e: ActivityNotFoundException) {
        if (!quiet) toast("Halaman setelan ini tidak ada di HP kamu")
        false
    } catch (e: SecurityException) {
        false
    }

    fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        // Ditolak dua kali: dialog sistem tidak muncul lagi, arahkan ke setelan.
        if (code == ASKED_BY_USER && results.firstOrNull() == PackageManager.PERMISSION_DENIED &&
            !shouldShowRequestPermissionRationale(perms.first())) openNotificationSettings()
        refresh()
    }

    fun openNotificationSettings() =
        open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))

    companion object {
        const val ASKED_BY_USER = 1
        /** Ditawarkan aplikasi, jadi penolakannya tidak dikejar ke setelan. */
        const val ASKED_BY_APP = 2
    }
}
