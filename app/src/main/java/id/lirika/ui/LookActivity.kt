package id.lirika.ui

import android.animation.ValueAnimator
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import id.lirika.Align
import id.lirika.Backdrop
import id.lirika.Fonts
import id.lirika.Particles
import id.lirika.R
import id.lirika.Store
import id.lirika.Style
import id.lirika.overlay.Glass

/** Tampilan overlay: teks, latar, efek, dan kartu lagu, dengan pratinjau yang selalu terlihat. */
class LookActivity : Screen() {
    private var tab = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        tab = savedInstanceState?.getInt("tab") ?: 0
        super.onCreate(savedInstanceState)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("tab", tab)
    }

    override fun build(): View = page(header("Tampilan"), column { stack(overlayPreview()); stack(tabs(), 15) }) {
        listOf(words(), backdrop(), effects(), card()).forEachIndexed { i, v ->
            stack(v)
            bind { v.shown = tab == i }
        }
    }

    private fun tabs() = row {
        pad(20, 0, 20, 12)
        listOf("Teks", "Latar", "Efek", "Kartu").forEachIndexed { i, name ->
            val t = text(name, 17f, face = Fonts.bold).apply {
                gravity = Gravity.CENTER
                minHeight = px(48)
                onTap { tab = i; refresh() }
            }
            bind {
                t.isSelected = tab == i
                t.setTextColor(if (tab == i) skin.dasar else skin.redup)
                t.background = ripple(rounded(if (tab == i) skin.aksi else skin.dasar, 24))
            }
            fill(t, start = if (i > 0) 2 else 0)
        }
    }

    // ---- Teks ----

    private fun words() = column {
        stack(quickColors(ColorSlot.ACCENT), 8)
        stack(quickColors(ColorSlot.REST), 20)
        stack(slider("Ukuran teks", 12, 48, " sp", { it.fontSp }) { s, v -> s.copy(fontSp = v) }, 24)
        stack(heading("Perataan"), 12)
        val icons = mapOf(Align.LEFT to R.drawable.lu_align_left, Align.CENTER to R.drawable.lu_align_center,
            Align.RIGHT to R.drawable.lu_align_right)
        stack(choices(Align.entries, 3, 7, { it.align }, { s, v -> s.copy(align = v) }) {
            Choice(context, it.label, icons[it], height = 48)
        }, 14)
    }

    private fun quickColors(slot: ColorSlot) = column {
        val name = text("", 15f, skin.aksi)
        stack(row { fill(heading(slot.title)); side(name) })
        bind { name.text = Colors.name(slot.get(it)) }
        stack(swatches(slot), 12)
    }

    private fun swatches(slot: ColorSlot) = HorizontalScrollView(this).apply {
        isFillViewport = true
        isHorizontalScrollBarEnabled = false
        addView(swatchRow(slot))
    }

    private fun swatchRow(slot: ColorSlot) = row {
        Colors.quick(skin).forEach { c ->
            val dot = swatch(c) { Store.set { slot.pick(it, c) } }
            side(dot, 44, 44)
            fill(View(context), height = 1)
            bind { dot.mark(slot.get(it) == c, c) }
        }
        side(swatch(skin.kontrol) { pickColor(slot) }.apply {
            contentDescription = "${slot.title}: warna lain"
            setImageResource(R.drawable.lu_pipette)
            tint(skin.teks)
        }, 44, 44)
    }

    private fun pickColor(slot: ColorSlot) = startActivity(ColorActivity.intent(this, slot))

    // ---- Latar ----

    private fun backdrop() = column {
        stack(heading("Gaya latar"), 8)
        stack(choices(Backdrop.entries, 2, 8, { it.backdrop }, { s, v -> s.copy(backdrop = v) }) {
            Choice(context, it.label, height = 48)
        }, 14)
        val about = note("")
        stack(about, 12)
        bind { s ->
            val problem = if (s.backdrop == Backdrop.GLASS) Glass.problem(context) else null
            about.setTextColor(if (problem != null) skin.peringatan else skin.redup)
            about.text = problem ?: when (s.backdrop) {
                Backdrop.PANEL -> "Kotak berwarna. Warna dan kepekatannya bisa diatur di bawah."
                Backdrop.GLASS -> "Kaca buram: yang di belakang overlay jadi blur. Pratinjau di atas tidak ikut blur."
                Backdrop.CLEAR -> "Tanpa kotak, tapi kartu lagu tetap ada."
                Backdrop.LYRICS -> "Cuma teks lirik. Untuk memindahkannya, ketuk lirik lalu tarik garis kecil di atasnya."
            }
        }
        val name = note("")
        val dot = View(context)
        stack(panel(16) { stack(navRow(null, "Warna latar", name, dot, height = 54) { pickColor(ColorSlot.BG) }) }, 18)
        bind { s ->
            name.text = Colors.name(s.bgColor)
            dot.background = dotShape(s.bgColor)
        }
        stack(slider("Pekat latar", 0, 100, "%", { it.bgOpacity }) { s, v -> s.copy(bgOpacity = v) }, 24)
        stack(slider("Pekat seluruh overlay", 20, 100, "%", { it.opacity }) { s, v -> s.copy(opacity = v) }, 10)
    }

    // ---- Efek ----

    private fun effects() = column {
        stack(row {
            fill(heading("Animasi"))
            side(row {
                minimumHeight = px(48)
                pad(12, 0, 4, 0)
                side(icon(R.drawable.lu_shuffle), 18, 18)
                side(text("Acak", 16f, skin.ikon), start = 10)
                contentDescription = "Acak: ganti animasi tiap baris"
                onTap { Store.set { it.copy(style = Style.RANDOM) } }
            })
        })
        val off = note("Animasi sistem sedang mati (setelan aksesibilitas atau penghemat baterai), jadi semua efek tampil sebagai Pudar.")
        off.setTextColor(skin.peringatan)
        stack(off)
        bind { off.shown = !ValueAnimator.areAnimatorsEnabled() }
        stack(choices(Style.entries, 4, 6, { it.style }, { s, v -> s.copy(style = v) }) { Choice(context, it.label, height = 48) })
        stack(heading("Partikel"), 22)
        val icons = mapOf(Particles.NONE to R.drawable.lu_ban, Particles.FIREFLY to R.drawable.lu_sparkles,
            Particles.SNOW to R.drawable.lu_snowflake, Particles.HEART to R.drawable.lu_heart, Particles.NOTE to R.drawable.lu_music)
        stack(choices(Particles.entries, 5, 5, { it.particles }, { s, v -> s.copy(particles = v) }) {
            Choice(context, it.label, icons[it], iconTop = true, height = 74)
        }, 14)
    }

    // ---- Kartu ----

    private fun card() = column {
        stack(heading("Kartu lagu"), 8)
        stack(panel {
            stack(toggle("Tampilkan kartu", "Tampilkan sampul, judul lagu, dan nama artis di atas lirik.", { it.showCard }) { s, v -> s.copy(showCard = v) }, 4)
            divider()
            stack(toggle("Tampilkan tulisan Lirika", "Sertakan nama aplikasi di sisi kanan kartu lagu.", { it.showBrand }) { s, v -> s.copy(showBrand = v) })
        }, 14)
        val color = note("")
        stack(panel(17) { stack(navRow(R.drawable.lu_palette, ColorSlot.TEXT.title, color, height = 60) { pickColor(ColorSlot.TEXT) }) }, 14)
        bind { color.text = Colors.name(it.textColor) }
        stack(hint(R.drawable.lu_info, note("Kartu otomatis disembunyikan saat kamu memilih latar Lirik doang.", 16f)), 28)
    }
}
