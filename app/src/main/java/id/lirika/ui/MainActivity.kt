package id.lirika.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import id.lirika.Align
import id.lirika.Backdrop
import id.lirika.Particles
import id.lirika.Status
import id.lirika.Store
import id.lirika.Style
import id.lirika.lyrics.LrcLine
import id.lirika.media.MediaListener
import id.lirika.media.MediaWatch
import id.lirika.overlay.Frame
import id.lirika.overlay.Glass
import id.lirika.overlay.LyricsView
import id.lirika.overlay.NowPlayingCard
import id.lirika.overlay.OverlayService
import id.lirika.overlay.storeFrame
import id.lirika.web.WebOverlay
import id.lirika.Settings as Prefs

class MainActivity : Activity() {
    /** Tiap kontrol mendaftarkan cara menyegarkan dirinya sendiri dari setelan terbaru. */
    private var refreshers: List<() -> Unit> = emptyList()
    private val onChange: () -> Unit = { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preview = LyricsView(this, ::previewFrame, interactive = false)
        val previewBox = column(0) {
            clipToOutline = true
            val card = NowPlayingCard(context)
            stack(card)
            addView(preview, LinearLayout.LayoutParams(-1, 0, 1f))
            bind { s ->
                val tint = Glass.tint(s.backdrop, s.bgOpacity, Glass.canBlur(this@MainActivity))
                background = rounded(LyricsView.mix(0xFF3A4A6B.toInt(), s.bgColor, tint / 255f), 18)
                card.visibility = if (s.cardVisible) View.VISIBLE else View.GONE
                card.render(s)
                preview.invalidate()
            }
        }
        val controls = column(16) {
            stack(permissions())
            stack(mainControls(), 16)
            section("Tampilan") { backdrop() }
            section("Animasi") { stack(chips(Style.entries, { it.label }, { it.style }) { s, v -> s.copy(style = v) }) }
            section("Partikel") { stack(chips(Particles.entries, { it.label }, { it.particles }) { s, v -> s.copy(particles = v) }) }
            section("Teks") {
                stack(colors("Warna teks", { it.textColor }) { s, c -> s.copy(textColor = c) })
                stack(colors("Warna baris aktif", { it.accentColor }) { s, c -> s.copy(accentColor = c) }, 12)
                stack(slider("Ukuran", 12, 48, "sp", { it.fontSp }) { s, v -> s.copy(fontSp = v) }, 12)
                stack(chips(Align.entries, { it.label }, { it.align }) { s, v -> s.copy(align = v) }, 8)
            }
            section("Latar") {
                stack(colors("Warna latar", { it.bgColor }) { s, c -> s.copy(bgColor = c) })
                stack(slider("Pekat latar", 0, 100, "%", { it.bgOpacity }) { s, v -> s.copy(bgOpacity = v) }, 12)
                stack(slider("Pekat seluruh overlay", 20, 100, "%", { it.opacity }) { s, v -> s.copy(opacity = v) }, 12)
            }
            section("Kartu lagu") {
                stack(toggle("Tampilkan kartu", "Judul, artis, dan sampul album. Selalu sembunyi di mode Lirik doang.", { it.showCard }) { s, v -> s.copy(showCard = v) })
                stack(toggle("Tampilkan tulisan lirika", null, { it.showBrand }) { s, v -> s.copy(showBrand = v) })
            }
            section("OBS / TikTok LIVE Studio") { web() }
            section("Lainnya") {
                stack(toggle("Nyala otomatis saat HP hidup", "Di sebagian HP, izinkan juga autostart di setelan aplikasi",
                    { it.autostart }) { s, v -> s.copy(autostart = v) })
                stack(button("Buka info aplikasi") { openAppInfo() }, 8)
            }
        }
        setInsetContent(column(0) {
            stack(text(NowPlayingCard.wordmark(MARIGOLD, CREAM), 30f, bold = true).apply {
                setPadding(px(16), px(10), px(16), px(8))
                contentDescription = "Lirika"
            })
            addView(previewBox, LinearLayout.LayoutParams(-1, px(190)).apply { marginStart = px(16); marginEnd = px(16) })
            addView(ScrollView(context).apply { addView(controls) }, LinearLayout.LayoutParams(-1, 0, 1f))
        })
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

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        // Ditolak dua kali: dialog sistem tidak muncul lagi, arahkan ke setelan.
        if (results.firstOrNull() == PackageManager.PERMISSION_DENIED &&
            !shouldShowRequestPermissionRationale(perms.first())) {
            open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
        refresh()
    }

    private fun bind(apply: (Prefs) -> Unit) { refreshers = refreshers + { apply(Store.settings) } }

    private fun refresh() = refreshers.forEach { it() }

    // ---- Izin ----

    private fun permissions() = column(0) {
        stack(permission("Tampil di atas aplikasi lain", "Supaya lirik bisa melayang di atas game", { Settings.canDrawOverlays(this@MainActivity) }) {
            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        stack(permission("Akses notifikasi", "Untuk tahu lagu apa yang diputar. Isi notifikasi tidak dibaca.", { MediaListener.isAllowed(this@MainActivity) }) {
            openListenerSettings()
        })
        if (Build.VERSION.SDK_INT >= 33) {
            stack(permission("Notifikasi", "Untuk tombol kunci dan sinkron di panel notifikasi", {
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            }) { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) })
        }
        if (Build.VERSION.SDK_INT >= 33) {
            val help = text("Tombolnya abu-abu atau muncul “Setelan dibatasi”? Buka info aplikasi, ketuk ⋮ di pojok, " +
                "pilih “Izinkan setelan terbatas”, lalu coba lagi.", 13f, MUTED)
            help.setPadding(0, px(8), 0, px(8))
            help.setOnClickListener { openAppInfo() }
            stack(help)
            bind { help.visibility = if (MediaListener.isAllowed(this@MainActivity) && Settings.canDrawOverlays(this@MainActivity)) View.GONE else View.VISIBLE }
        }
    }

    private fun permission(title: String, why: String, granted: () -> Boolean, ask: () -> Unit): View {
        val row = column(14) {
            stack(text(title, 15f, bold = true))
            stack(text(why, 13f, MUTED), 2)
            stack(button("Izinkan", filled = true, onClick = ask), 10)
            background = rounded(PANEL)
        }
        val wrap = column(0) { stack(row, 10) }
        bind { wrap.visibility = if (granted()) View.GONE else View.VISIBLE }
        return wrap
    }

    private fun openListenerSettings() {
        val me = ComponentName(this, MediaListener::class.java).flattenToString()
        val detail = Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS")
            .putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME", me)
        if (Build.VERSION.SDK_INT < 30 || !open(detail, quiet = true)) open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun openAppInfo() = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))

    private fun open(i: Intent, quiet: Boolean = false): Boolean = try {
        startActivity(i)
        true
    } catch (e: ActivityNotFoundException) {
        if (!quiet) toast("Halaman setelan ini tidak ada di HP kamu")
        false
    } catch (e: SecurityException) {
        false
    }

    // ---- Kontrol utama ----

    private fun mainControls() = column(0) {
        val power = button("Nyalakan overlay", filled = true) {
            if (!Settings.canDrawOverlays(context)) return@button toast("Izinkan dulu “Tampil di atas aplikasi lain”")
            Store.set { it.copy(overlayOn = !it.overlayOn) }
            OverlayService.sync(context)
        }
        stack(power)
        val row = LinearLayout(context)
        val lock = button("Kunci") { Store.set { it.copy(locked = !it.locked) } }
        val sync = button("Sinkron ulang") { OverlayService.resync(context) }
        val search = button("Cari lirik") { startActivity(Intent(context, SearchActivity::class.java)) }
        listOf(lock, sync, search).forEachIndexed { i, b ->
            b.setPadding(px(6), px(8), px(6), px(8))
            row.addView(b, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = if (i > 0) px(8) else 0 })
        }
        stack(row, 8)
        val note = text("", 13f, MUTED)
        stack(note, 8)
        bind { s ->
            power.text = if (s.overlayOn) "Matikan overlay" else "Nyalakan overlay"
            lock.text = if (s.locked) "Buka kunci" else "Kunci"
            val offset = Store.state.offsetMs
            note.text = when {
                s.locked -> "Terkunci: sentuhan tembus ke game. Buka dari sini, notifikasi, atau tile “Kunci lirik”."
                offset != 0L -> "Lagu ini digeser ${"%+.1f".format(offset / 1000f)} detik. Tekan lama satu baris lirik untuk menyamakan."
                else -> "Lirik meleset? Tekan lama baris yang sedang dinyanyikan di overlay."
            }
        }
    }

    private fun LinearLayout.backdrop() {
        stack(chips(Backdrop.entries, { it.label }, { it.backdrop }) { s, v -> s.copy(backdrop = v) })
        val note = text("", 13f, MUTED)
        stack(note, 8)
        bind { s ->
            val problem = if (s.backdrop == Backdrop.GLASS) Glass.problem(this@MainActivity) else null
            note.setTextColor(if (problem != null) MARIGOLD else MUTED)
            note.text = problem ?: when (s.backdrop) {
                Backdrop.PANEL -> "Kotak berwarna. Warna dan kepekatannya bisa diatur di bagian Latar."
                Backdrop.GLASS -> "Kaca buram: yang di belakang overlay jadi blur. Pratinjau di atas tidak ikut blur."
                Backdrop.CLEAR -> "Tanpa kotak, tapi kartu lagu tetap ada."
                Backdrop.LYRICS -> "Cuma teks lirik. Untuk memindahkannya, ketuk lirik lalu tarik garis kecil di atasnya."
            }
        }
    }

    // ---- OBS ----

    private fun LinearLayout.web() {
        stack(toggle("Siarkan ke PC", "PC dan HP harus di Wi-Fi yang sama. Hindari di Wi-Fi umum.", { it.webOn }) { s, v -> s.copy(webOn = v) })
        val box = column(14) { background = rounded(PANEL) }
        val url = text("", 16f, MARIGOLD, bold = true).apply { setTextIsSelectable(true) }
        box.stack(url)
        box.stack(text("Di OBS atau TikTok LIVE Studio: tambah Browser Source, tempel alamat ini, ukuran 800 × 600. Latarnya sudah transparan.", 13f, MUTED), 6)
        box.stack(button("Salin alamat", filled = true) {
            val link = WebOverlay.url() ?: return@button toast("HP belum tersambung ke Wi-Fi")
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Alamat Lirika", link))
            toast("Alamat disalin")
        }, 10)
        box.stack(button("Ganti kode alamat") {
            Store.set { it.copy(webToken = Prefs.newToken()) }
            toast("Alamat lama tidak berlaku lagi")
        }, 8)
        stack(box, 8)
        bind { s ->
            OverlayService.sync(this@MainActivity)
            box.visibility = if (s.webOn) View.VISIBLE else View.GONE
            url.text = WebOverlay.error ?: WebOverlay.url() ?: "Sambungkan HP ke Wi-Fi dulu"
        }
    }

    // ---- Potongan kontrol ----

    private fun LinearLayout.section(title: String, build: LinearLayout.() -> Unit) {
        stack(text(title, 18f, bold = true).apply { if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true }, 28)
        stack(column(0, build), 8)
    }

    private fun <T> chips(all: List<T>, label: (T) -> String, get: (Prefs) -> T, set: (Prefs, T) -> Prefs): View {
        val row = LinearLayout(this)
        all.forEach { v ->
            val chip = text(label(v), 14f, bold = true).apply {
                gravity = Gravity.CENTER
                minHeight = px(48)
                minWidth = px(56)
                setPadding(px(14), 0, px(14), 0)
                accessibilityDelegate = AsButton
                setOnClickListener { Store.set { set(it, v) } }
            }
            bind { s ->
                val on = get(s) == v
                chip.isSelected = on
                chip.setTextColor(if (on) INK else CREAM)
                chip.background = ripple(rounded(if (on) MARIGOLD else PANEL, 24))
            }
            row.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = px(8) })
        }
        return HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
    }

    private fun colors(title: String, get: (Prefs) -> Int, set: (Prefs, Int) -> Prefs): View = column(0) {
        stack(text(title, 14f, MUTED))
        val row = LinearLayout(context)
        SWATCHES.forEach { (name, c) ->
            val dot = View(context).apply {
                contentDescription = "$title: $name"
                accessibilityDelegate = AsButton
                setOnClickListener { Store.set { set(it, c) } }
            }
            bind { s ->
                dot.isSelected = get(s) == c
                dot.background = rounded(c, 22, if (get(s) == c) MARIGOLD else 0x40FFFFFF)
            }
            row.addView(dot, LinearLayout.LayoutParams(px(44), px(44)).apply { marginEnd = px(8) })
        }
        val custom = button("#…") { askColor(title, get(Store.settings)) { c -> Store.set { set(it, c) } } }
        bind { s -> custom.text = hex(get(s)) }
        row.addView(custom, LinearLayout.LayoutParams(-2, px(48)))
        stack(HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(row) }, 6)
    }

    private fun askColor(title: String, now: Int, done: (Int) -> Unit) {
        val input = EditText(this).apply {
            setText(hex(now))
            filters = arrayOf(InputFilter.LengthFilter(7))
            setSingleLine()
            selectAll()
        }
        AlertDialog.Builder(this).setTitle(title).setMessage("Kode warna, misalnya #FF7A59")
            .setView(column(20) { stack(input) })
            .setPositiveButton("Pakai") { _, _ ->
                val c = parseHex(input.text.toString())
                if (c == null) toast("Kode warna harus 6 angka/huruf, misalnya #FF7A59") else done(c)
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun slider(title: String, min: Int, max: Int, unit: String, get: (Prefs) -> Int, set: (Prefs, Int) -> Prefs): View = column(0) {
        val label = text("", 14f, MUTED)
        stack(label)
        val bar = SeekBar(context).apply {
            this.max = max - min
            minimumHeight = px(48)
            contentDescription = title
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(b: SeekBar, p: Int, fromUser: Boolean) {
                    if (fromUser) Store.set { set(it, min + p) }
                }
                override fun onStartTrackingTouch(b: SeekBar) = Unit
                override fun onStopTrackingTouch(b: SeekBar) = Unit
            })
        }
        stack(bar)
        bind { s ->
            label.text = "$title: ${get(s)}$unit"
            bar.progress = get(s) - min
        }
    }

    @SuppressLint("UseSwitchCompatOrMaterialCode")
    private fun toggle(title: String, why: String?, get: (Prefs) -> Boolean, set: (Prefs, Boolean) -> Prefs): View = column(0) {
        val sw = Switch(context).apply {
            text = title
            textSize = 15f
            setTextColor(CREAM)
            minHeight = px(48)
        }
        bind { s -> sw.isChecked = get(s) }
        sw.setOnClickListener { Store.set { set(it, sw.isChecked) } }
        stack(sw)
        if (why != null) stack(text(why, 13f, MUTED).apply { setPadding(0, 0, px(64), 0) })
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    // ---- Pratinjau ----

    private fun previewFrame(): Frame {
        if (Store.state.status == Status.SYNCED) return storeFrame()
        val pos = SystemClock.elapsedRealtime() % DEMO_MS
        return Frame(DEMO, Status.SYNCED, "", pos, DEMO_MS, playing = true, seed = 0)
    }

    companion object {
        private val SWATCHES = listOf(
            "Krem" to CREAM, "Marigold" to MARIGOLD, "Koral" to 0xFFFF7A59.toInt(), "Merah muda" to 0xFFFF8FB8.toInt(),
            "Hijau muda" to 0xFF9BE37B.toInt(), "Biru muda" to 0xFF7CC8FF.toInt(), "Biru tua" to INK, "Hitam" to Color.BLACK,
        )
        private const val DEMO_MS = 20_000L
        private val DEMO = listOf(
            "Ini contoh lirik di layarmu", "Ganti gaya, langsung kelihatan", "Warna dan ukuran ikut berubah",
            "Putar lagu, lirik aslinya muncul", "Lalu kunci dan lanjut main",
        ).mapIndexed { i, t -> LrcLine(i * 4000L, t) }

        fun hex(c: Int) = "#%06X".format(c and 0xFFFFFF)

        fun parseHex(s: String): Int? = s.trim().removePrefix("#").takeIf { Regex("[0-9a-fA-F]{6}").matches(it) }
            ?.toInt(16)?.let { it or 0xFF000000.toInt() }
    }
}
