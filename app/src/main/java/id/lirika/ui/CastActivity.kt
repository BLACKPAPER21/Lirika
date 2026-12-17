package id.lirika.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.provider.Settings
import android.view.Gravity
import android.view.View
import id.lirika.Align
import id.lirika.Fonts
import id.lirika.R
import id.lirika.Store
import id.lirika.overlay.LyricsView
import id.lirika.overlay.OverlayService
import id.lirika.web.WebOverlay
import id.lirika.Settings as Prefs

/** Siaran PC: halaman Browser Source untuk OBS / TikTok LIVE Studio. */
class CastActivity : Screen() {
    override fun build(): View = page(header("Siaran PC")) {
        val lyrics = LyricsView(context, ::previewFrame, interactive = false) { onPhoto(it).copy(fontSp = 24, align = Align.CENTER) }
        bind { lyrics.invalidate() }
        stack(sunset(0xAC101522.toInt(), lyrics), height = 192)
        val power = switch("Siarkan ke PC") { on -> Store.set { it.copy(webOn = on) } }
        stack(row { fill(heading("Siarkan ke PC", 22f, Fonts.bold)); side(power) }, 16)
        stack(note("Hubungkan HP dan PC ke Wi-Fi yang sama. Hindari jaringan publik.", 16f), 4)

        val url = text("", 16f, face = Fonts.medium).apply { setTextIsSelectable(true) }
        val address = address(url)
        val offline = offline()
        val steps = steps()
        stack(address, 28)
        stack(offline, 28)
        stack(steps, 26)
        bind { s ->
            OverlayService.sync(this@CastActivity)
            power.isChecked = s.webOn
            val error = WebOverlay.error
            val link = error ?: WebOverlay.url()
            url.text = link
            url.setTextColor(if (error != null) skin.peringatan else skin.teks)
            address.shown = s.webOn && link != null
            offline.shown = s.webOn && link == null
            steps.shown = !offline.shown
        }
    }

    private fun address(url: View) = panel(20) {
        pad(16, 16, 16, 4)
        stack(row { side(icon(R.drawable.lu_link), 18, 18); fill(heading("Alamat siaran", 16f), start = 11) })
        stack(url, 14)
        stack(row {
            gravity = Gravity.CENTER
            minimumHeight = px(48)
            background = ripple(rounded(skin.aksi, 16))
            side(icon(R.drawable.lu_copy, skin.dasar), 19, 19)
            side(text("Salin alamat", 17f, skin.dasar, Fonts.bold), start = 10)
            onTap { copy() }
        }, 18)
        stack(text("Ganti kode alamat", 15f, skin.aksi).apply {
            gravity = Gravity.CENTER
            minHeight = px(48)
            onTap {
                Store.set { it.copy(webToken = Prefs.newToken()) }
                toast("Alamat lama tidak berlaku lagi")
            }
        })
    }

    private fun copy() {
        val link = WebOverlay.url() ?: return toast("HP belum tersambung ke Wi-Fi")
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Alamat Lirika", link))
        toast("Alamat disalin")
    }

    private fun offline() = column {
        stack(status(R.drawable.lu_wifi_off, skin.peringatan, "Wi-Fi belum tersambung",
            "Alamat siaran akan muncul setelah HP terhubung ke Wi-Fi."))
        stack(button("Buka setelan Wi-Fi") { open(Intent(Settings.ACTION_WIFI_SETTINGS)) }, 40)
    }

    private fun steps() = column {
        stack(heading("OBS / TikTok LIVE Studio", 19f, Fonts.bold))
        listOf("Tambah Browser Source di PC.", "Tempel alamat siaran dari HP.",
            "Atur ukuran ke 800 × 600 piksel. Latarnya sudah transparan.").forEachIndexed { i, s ->
            stack(row {
                gravity = Gravity.TOP
                side(text("${i + 1}", 13f, skin.aksi).apply {
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    background = rounded(skin.kontrol, 12)
                }, 23, 23)
                fill(text(s, 16f, face = Fonts.medium), start = 12)
            }, if (i == 0) 16 else 12)
        }
    }
}
