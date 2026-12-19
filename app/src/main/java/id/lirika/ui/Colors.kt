package id.lirika.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.widget.ImageView
import id.lirika.R
import id.lirika.Settings
import id.lirika.Theme
import id.lirika.contrastOn

/** Warna mana yang sedang diganti. */
enum class ColorSlot(val title: String, val get: (Settings) -> Int, val pick: (Settings, Int) -> Settings) {
    TEXT("Warna teks kartu", { it.textColor }, Settings::pickText),
    REST("Warna baris tidak aktif", { it.restColor }, Settings::pickRest),
    ACCENT("Warna baris aktif", { it.accentColor }, Settings::pickAccent),
    BG("Warna latar", { it.bgColor }, Settings::pickBg),
}

object Colors {
    private val CREAM = Theme.SENJA.foto
    private const val CORAL = 0xFFFF7A59.toInt()
    private const val PINK = 0xFFFF8FB8.toInt()
    private const val GREEN = 0xFF9BE37B.toInt()
    private const val BLUE = 0xFF7CC8FF.toInt()

    private val PALETTE = listOf(
        "Krem" to CREAM, "Emas" to Theme.SENJA.lirik, "Koral" to CORAL, "Merah muda" to PINK,
        "Mint" to Theme.SENJA.aktif, "Biru muda" to BLUE, "Lavender" to Theme.SENJA.ikon, "Hijau muda" to GREEN,
        "Putih" to 0xFFFFFFFF.toInt(), "Biru tua" to 0xFF101B33.toInt(), "Hitam" to 0xFF000000.toInt(),
    )

    /** Sebelas warna; tempat kedua belas untuk tombol Kustom. Latar diawali warna bawaan temanya. */
    fun palette(slot: ColorSlot, theme: Theme): List<Pair<String, Int>> =
        if (slot == ColorSlot.BG) listOf(theme.overlayName to theme.overlay) + PALETTE.drop(1) else PALETTE

    fun quick(theme: Theme) = listOf(CREAM, theme.lirik, CORAL, PINK, GREEN, BLUE)

    private val NAMES: Map<Int, String> = (
        listOf("Krem" to 0xFFF6F1E4.toInt(), "Marigold" to 0xFFFFC53D.toInt()) + // bawaan versi 1.x
            PALETTE + Theme.entries.drop(1).map { "Putih ${it.label.lowercase()}" to it.foto } +
            Theme.entries.map { it.lirikName to it.lirik } + Theme.entries.map { it.overlayName to it.overlay }
        ).associate { (name, color) -> color to name }

    fun name(c: Int): String = NAMES[c] ?: hex(c)

    fun hex(c: Int) = "#%06X".format(c and 0xFFFFFF)

    fun parseHex(s: String): Int? = s.trim().removePrefix("#").takeIf { Regex("[0-9a-fA-F]{6}").matches(it) }
        ?.toInt(16)?.let { it or 0xFF000000.toInt() }
}

/** Lingkaran warna; garis tipisnya supaya warna yang mirip latar layar tetap kelihatan. */
fun Context.dotShape(color: Int): Drawable = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
    setStroke(px(1), fade(skin.redup, 0x66))
}

/** Lingkaran pilihan warna; tempat sentuhnya lebih besar 4dp di tiap sisi daripada lingkarannya. */
fun Context.swatch(color: Int, onClick: () -> Unit) = ImageView(this).apply {
    background = InsetDrawable(dotShape(color), px(4))
    scaleType = ImageView.ScaleType.CENTER
    contentDescription = Colors.name(color)
    onTap(onClick)
}

fun ImageView.mark(on: Boolean, color: Int) {
    isSelected = on
    setImageResource(if (on) R.drawable.lu_check else 0)
    tint(contrastOn(color))
}
