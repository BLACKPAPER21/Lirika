package id.lirika.ui

import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import id.lirika.Fonts
import id.lirika.R
import id.lirika.Settings
import id.lirika.Store
import id.lirika.Theme
import id.lirika.overlay.LyricsView

/** Layarnya sendiri langsung memakai tema yang dicoba; baru tersimpan setelah "Terapkan". */
class ThemeActivity : Screen() {
    private var picked = Store.settings.theme
    private var follow = Store.settings.followTheme
    override val theme: Theme get() = picked

    override fun onCreate(savedInstanceState: Bundle?) {
        if (savedInstanceState != null) {
            picked = Theme.entries[savedInstanceState.getInt("theme")]
            follow = savedInstanceState.getBoolean("follow")
        }
        super.onCreate(savedInstanceState)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("theme", picked.ordinal)
        out.putBoolean("follow", follow)
    }

    private fun tried(s: Settings) = s.copy(theme = picked, followTheme = follow)

    override fun build(): View = page(header("Tema aplikasi")) {
        stack(preview(), height = 195)
        stack(heading("Pilih tema", 20f, Fonts.bold), 24)
        Theme.entries.chunked(2).forEachIndexed { i, pair ->
            stack(row { pair.forEachIndexed { n, t -> fill(option(t), start = if (n > 0) 8 else 0) } }, if (i == 0) 14 else 10)
        }
        stack(followPanel(), 27)
        stack(button("Terapkan ${picked.label}") {
            Store.set { tried(it) }
            finish()
        }, 29)
    }

    private fun preview(): View {
        val lyrics = LyricsView(this, ::previewFrame, interactive = false) { onPhoto(tried(it)) }
        val source = text("", 14f, skin.foto)
        val chip = sourceChip(source, icon(R.drawable.lu_audio_lines, skin.lirik))
        bind {
            lyrics.invalidate()
            source.text = Store.state.source
            chip.shown = Store.state.source.isNotEmpty()
        }
        return sunset(0x86080D1C.toInt(), lyrics) {
            (lyrics.layoutParams as FrameLayout.LayoutParams).apply { topMargin = px(46); marginStart = px(6); marginEnd = px(6) }
            place(chip, WRAP_CONTENT, 34) { marginStart = px(16); topMargin = px(16) }
        }
    }

    private fun option(t: Theme): View = column {
        val on = t == picked
        background = ripple(rounded(skin.panel, 18, if (on) skin.aksi else 0))
        pad(9, 9, 9, 8)
        stack(row {
            background = rounded(t.dasar, 11)
            pad(14, 10)
            listOf(t.kontrol, t.ikon, t.aksi, t.teks).forEachIndexed { i, c ->
                side(View(context).apply { background = rounded(c, 13) }, 25, 25, start = if (i > 0) 7 else 0)
            }
        })
        stack(row {
            pad(5, 8, 5, 4)
            fill(text(t.label, 17f, if (on) skin.aksi else skin.teks, Fonts.bold))
            val mark = if (on) icon(R.drawable.lu_check, skin.dasar).apply { background = rounded(skin.aksi, 11); pad(3) }
            else View(context).apply { background = rounded(skin.panel, 11, skin.redup) }
            side(mark, 21, 21)
        })
        isSelected = on
        contentDescription = "Tema ${t.label}"
        onTap { picked = t; refresh() }
    }

    private fun followPanel() = row {
        background = rounded(skin.panel, 20)
        pad(16, 14, 16, 14)
        val why = note("")
        val power = switch("Warna lirik ikut tema") { follow = it; refresh() }
        fill(column { stack(text("Warna lirik ikut tema", 17f, face = Fonts.bold)); stack(why, 6) })
        side(power, start = 12)
        bind { s ->
            power.isChecked = follow
            why.text = if (follow) "Matikan untuk memakai warna lirik pilihanmu di Tampilan."
            else "Lirik tetap memakai warna ${Colors.name(s.pickedAccent).replaceFirstChar { it.lowercase() }} dari menu Tampilan."
        }
    }
}
