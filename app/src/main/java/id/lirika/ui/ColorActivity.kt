package id.lirika.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import id.lirika.R
import id.lirika.Store

/** Pilih satu warna; baru berlaku setelah "Pakai warna" ditekan. */
class ColorActivity : Screen() {
    private val slot by lazy { ColorSlot.entries[intent.getIntExtra(SLOT, 0).coerceIn(ColorSlot.entries.indices)] }
    private var picked = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        picked = savedInstanceState?.getInt(PICKED) ?: slot.get(Store.settings)
        super.onCreate(savedInstanceState)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt(PICKED, picked)
    }

    override fun build(): View = page(header(slot.title), overlayPreview { slot.pick(it, picked) }) {
        val name = text("", 15f, skin.aksi)
        stack(row { fill(heading("Pilihan warna", 20f)); side(name) }, 30)
        bind { name.text = Colors.name(picked) }
        val palette = Colors.palette(slot, skin)
        (palette + null).chunked(4).forEachIndexed { i, part ->
            stack(row {
                part.forEach { fill(if (it == null) custom(palette.map { p -> p.second }) else option(it.first, it.second)) }
            }, if (i == 0) 22 else 14)
        }
        stack(button("Pakai warna") { use(picked) }, 34)
    }

    private fun option(label: String, color: Int): View {
        val dot = swatch(color) { picked = color; refresh() }.apply { contentDescription = label }
        bind { dot.mark(picked == color, color) }
        return labelled(dot, label) { picked == color }
    }

    private fun custom(palette: List<Int>): View {
        val dot = swatch(skin.kontrol) { HexSheet(this, slot, picked, ::use).show() }.apply {
            contentDescription = "Warna kustom"
            setImageResource(R.drawable.lu_pipette)
            tint(skin.ikon)
        }
        return labelled(dot, "Kustom") { picked !in palette }
    }

    private fun labelled(dot: View, label: String, on: () -> Boolean) = column {
        gravity = Gravity.CENTER_HORIZONTAL
        val name = text(label, 14f).oneLine()
        name.pad(0, 5, 0, 0)
        name.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO // sudah dibacakan lingkarannya
        side(dot, 62, 62)
        side(name)
        bind { name.setTextColor(if (on()) skin.aksi else skin.redup) }
    }

    private fun use(color: Int) {
        Store.set { slot.pick(it, color) }
        finish()
    }

    companion object {
        private const val SLOT = "slot"
        private const val PICKED = "picked"
        fun intent(ctx: Context, slot: ColorSlot) = Intent(ctx, ColorActivity::class.java).putExtra(SLOT, slot.ordinal)
    }
}
