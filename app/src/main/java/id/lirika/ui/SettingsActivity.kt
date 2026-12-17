package id.lirika.ui

import android.view.View
import android.widget.FrameLayout
import id.lirika.R
import id.lirika.Store
import id.lirika.media.MediaWatch

class SettingsActivity : Screen() {
    override fun build(): View = page(header("Pengaturan")) {
        stack(themeRow())
        stack(heading("Izin aplikasi", 19f), 24)
        stack(panel {
            permits().forEachIndexed { i, p ->
                if (i > 0) divider()
                stack(permitRow(p))
            }
        }, 14)
        stack(heading("Sumber lagu", 19f), 24)
        stack(panel {
            stack(toggle("Semua aplikasi media", "Pemutar musik terbaca otomatis. Nyalakan untuk ikut membaca YouTube, browser, " +
                "atau pemutar yang belum terbaca.", { it.allPlayers }) { s, v -> s.copy(allPlayers = v) })
        }, 14)
        var all = Store.settings.allPlayers
        bind { s ->
            if (s.allPlayers != all) {
                all = s.allPlayers
                MediaWatch.start(this@SettingsActivity)
            }
        }
        stack(heading("Saat HP dinyalakan", 19f), 24)
        stack(panel {
            stack(toggle("Nyala otomatis", "Beberapa HP memerlukan izin tambahan di setelan sistem.", { it.autostart }) { s, v -> s.copy(autostart = v) })
        }, 14)
        stack(button("Buka info aplikasi", main = false) { openAppInfo() }, 25)
        stack(hint(R.drawable.lu_info,
            note("Izin dibatasi? Buka info aplikasi, lalu pilih “Izinkan setelan terbatas” di menu kanan atas.")), 22)
    }

    private fun themeRow() = row {
        minimumHeight = px(68)
        pad(16, 0, 18, 0)
        side(icon(R.drawable.lu_palette), 22, 22)
        fill(text("Tema aplikasi", 17f), start = 12)
        side(FrameLayout(context).apply {
            listOf(skin.ikon, skin.aktif, skin.aksi).forEachIndexed { i, c ->
                place(View(context).apply { background = rounded(c, 13, stroke = skin.panel) }, 26, 26) { marginStart = px(19 * i) }
            }
        }, 64, 26)
        side(text(skin.label, 15f, skin.redup), start = 14)
        side(icon(R.drawable.lu_chevron_right, skin.redup), 18, 18, start = 12)
        background = ripple(rounded(skin.panel, 21))
        onTap { go(ThemeActivity::class.java) }
    }

    private fun permitRow(p: Permit) = row {
        minimumHeight = px(72)
        pad(16, 4, 22, 4)
        side(icon(p.icon), 21, 21)
        fill(text(p.title), start = 13)
        val state = text("", 15f)
        side(state, start = 12)
        onTap(p.ask)
        bind {
            state.text = if (p.granted()) "Diizinkan" else "Izinkan"
            state.setTextColor(if (p.granted()) skin.aktif else skin.aksi)
        }
    }
}
