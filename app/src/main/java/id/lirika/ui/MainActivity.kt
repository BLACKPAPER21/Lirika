package id.lirika.ui

import android.content.Intent
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import id.lirika.Fonts
import id.lirika.R
import id.lirika.Status
import id.lirika.Store
import id.lirika.overlay.OverlayService

/** Beranda. Selama izin wajib belum lengkap, isinya layar penyiapan. */
class MainActivity : Screen() {
    private var justInstalled = false

    override fun build(): View {
        val gear = iconButton(R.drawable.lu_settings, "Pengaturan") { go(SettingsActivity::class.java) }
        val top = row {
            pad(20, 6, 16, 9)
            side(picture(R.drawable.lirika_logo).apply { clipRound(10) }, 40, 40)
            fill(text("Lirika", 34f, face = Fonts.brand).apply { includeFontPadding = false }, start = 11)
            side(gear, 48, 48)
        }
        return page(top) {
            val setup = setup()
            val home = home()
            stack(setup)
            stack(home)
            bind {
                val ready = isReady()
                gear.visibility = if (ready) View.VISIBLE else View.INVISIBLE
                setup.shown = !ready
                home.shown = ready
            }
        }
    }

    // ---- Penyiapan ----

    private fun setup() = column {
        stack(photo(picture(R.drawable.bg_senja), 0x66101222) {
            place(text("Lirik yang ikut\nke mana pun.", 32f, skin.foto, Fonts.bold), height = WRAP_CONTENT, gravity = Gravity.BOTTOM) {
                marginStart = px(20); marginEnd = px(20); bottomMargin = px(22)
            }
        }, height = 204)
        stack(heading("Siapkan Lirika", 24f, Fonts.bold), 24)
        stack(note("Beri izin berikut agar lirik bisa melayang.", 16f), 4)
        val all = permits()
        all.forEachIndexed { i, p -> stack(permitRow(p) { all.firstOrNull { !it.granted() } === p }, if (i == 0) 28 else 24) }
        if (Build.VERSION.SDK_INT >= 33) {
            stack(note("Tombolnya abu-abu atau izin dibatasi Android? Buka info aplikasi, ketuk ⋮ di pojok, " +
                "pilih “Izinkan setelan terbatas”, lalu coba lagi."), 32)
            stack(row {
                minimumHeight = px(48)
                side(text("Buka info aplikasi", 16f, skin.aksi, Fonts.bold))
                side(icon(R.drawable.lu_external_link, skin.aksi), 16, 16, start = 12)
                onTap { openAppInfo() }
            })
        }
    }

    private fun permitRow(p: Permit, isNext: () -> Boolean) = row {
        gravity = Gravity.TOP
        side(icon(p.icon), 22, 26)
        fill(column {
            stack(text(p.title, 17f))
            stack(note(p.why), 4)
        }, start = 14)
        val ask = text("", 14f, face = Fonts.bold).apply {
            gravity = Gravity.CENTER
            minHeight = px(48)
            minWidth = px(80)
            pad(12, 0)
            onTap(p.ask)
        }
        side(ask, start = 12)
        bind {
            val done = p.granted()
            ask.text = if (done) "Diizinkan" else "Izinkan"
            ask.isEnabled = !done
            ask.contentDescription = "${ask.text}: ${p.title}"
            ask.setTextColor(if (done) skin.aktif else if (isNext()) skin.dasar else skin.teks)
            ask.background = if (done) null else ripple(rounded(if (isNext()) skin.aksi else skin.kontrol, 24))
        }
    }

    // ---- Beranda ----

    private fun home() = column {
        val preview = SongPreview(this@MainActivity)
        bind { preview.render(it) }
        stack(preview.view, height = 312)
        stack(song(), 14)
        stack(overlayPanel(), 20)
        stack(installedBar(), 14)
        stack(lockedPanel(), 18)
        stack(links(), 18)
        val note = note("", 16f)
        stack(hint(R.drawable.lu_timer, note), 20)
        bind {
            val offset = Store.state.offsetMs
            note.text = if (Store.state.estimated)
                "Lagu ini belum punya lirik sinkron, jadi waktunya perkiraan. Supaya pas dengan lagunya, buka Sinkronkan lirik."
            else if (offset == 0L) "Lirik meleset? Tekan lama baris yang sedang dinyanyikan di overlay."
            else "Lagu ini digeser ${"%+.1f".format(offset / 1000f)} detik. Tekan lama satu baris lirik untuk menyamakan."
        }
    }

    private fun song() = row {
        val title = text("", 25f, face = Fonts.bold).oneLine()
        val artist = note("", 16f).oneLine()
        fill(column { stack(title); stack(artist, 2) })
        side(iconButton(R.drawable.lu_search, "Cari lirik", size = 22) {
            @Suppress("DEPRECATION") // penggantinya ada di AndroidX, yang sengaja tidak dipakai
            startActivityForResult(Intent(context, SearchActivity::class.java), 1)
        }.apply { background = ripple(rounded(skin.panel, 24)) }, 48, 48, start = 12)
        bind {
            val t = Store.state.track
            title.text = t?.title ?: "Cari lirik"
            artist.text = t?.artist ?: "Pilihanmu dipasang ke lagu yang diputar"
        }
    }

    private fun overlayPanel() = panel {
        pad(16, 10, 16, 16)
        val power = switch("Lirik melayang") { on -> setOverlay(on) }
        stack(row {
            fill(heading("Lirik melayang", 19f), start = 2)
            side(power)
        })
        val why = note("Nyalakan untuk menampilkan lirik di atas aplikasi lain.", 16f).apply { pad(2, 0, 2, 4) }
        stack(why, 4)
        val lock = Choice(context, "Kunci", R.drawable.lu_lock, height = 48)
        val sync = Choice(context, "Sinkron ulang", R.drawable.lu_refresh_cw, height = 48)
        lock.view.onTap { Store.set { it.copy(locked = !it.locked) } }
        sync.view.onTap { OverlayService.resync(context) }
        sync.asButton()
        val actions = row { fill(lock.view); fill(sync.view, start = 8) }
        stack(actions, 6)
        bind { s ->
            power.isChecked = s.overlayOn
            why.shown = !s.overlayOn
            actions.shown = s.overlayOn || s.locked || Store.state.track != null
            lock.asButton(if (s.locked) "Buka kunci" else "Kunci", if (s.locked) R.drawable.lu_lock_open else R.drawable.lu_lock)
        }
    }

    private fun setOverlay(on: Boolean) {
        if (on && !overlayPermit().granted()) {
            toast("Izinkan dulu “Tampil di atas aplikasi”")
            overlayPermit().ask()
            return refresh()
        }
        Store.set { it.copy(overlayOn = on) }
        OverlayService.sync(this)
        if (on && !canNotify()) askNotify(ASKED_BY_APP) // tombol kunci ada di notifikasi
    }

    private fun lockedPanel() = panel(20) {
        pad(17, 18, 17, 20)
        stack(row {
            side(icon(R.drawable.lu_lock, skin.aksi), 20, 20)
            fill(heading("Overlay terkunci"), start = 13)
        })
        stack(note("Sentuhan diteruskan ke game. Buka kunci dari sini, lewat notifikasi, atau tile “Kunci lirik”.", 16f), 12)
        bind { s -> shown = s.locked && s.overlayOn }
    }

    private fun links() = panel {
        val look = note("")
        val cast = note("")
        val timing = note("")
        val sync = column {
            stack(navRow(R.drawable.lu_timer, "Sinkronkan lirik", timing) { go(SyncActivity::class.java) })
            divider()
        }
        stack(sync)
        stack(navRow(R.drawable.lu_sliders_horizontal, "Tampilan", look) { go(LookActivity::class.java) })
        divider()
        stack(navRow(R.drawable.lu_monitor_up, "Siaran PC", cast) { go(CastActivity::class.java) })
        bind { s ->
            val st = Store.state
            sync.shown = st.track != null && st.lines.isNotEmpty()
            timing.text = if (st.estimated) "Perkiraan" else if (st.status == Status.SYNCED) "Sinkron" else "Belum"
            timing.setTextColor(if (st.status == Status.SYNCED && !st.estimated) skin.aktif else skin.peringatan)
            look.text = s.backdrop.label
            cast.text = if (s.webOn) "Aktif" else "Mati"
            cast.setTextColor(if (s.webOn) skin.aktif else skin.redup)
        }
    }

    private fun installedBar() = panel(18) {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        pad(18, 16)
        side(icon(R.drawable.lu_circle_check, skin.aktif), 22, 22)
        fill(text("Lirik dipasang", 16f, skin.aktif), start = 12)
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        bind { shown = justInstalled }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        if (result != RESULT_OK) return
        justInstalled = true
        refresh()
        window.decorView.postDelayed({ justInstalled = false; refresh() }, 6000)
    }
}
