package id.lirika.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import id.lirika.Fonts
import id.lirika.R
import id.lirika.Store
import id.lirika.Theme

/** Potongan UI kecil bersama untuk layar-layar Lirika. Ukurannya mengikuti kanvas desain selebar 390. */

/** Tema layar ini; layar pemilih tema memakai tema yang sedang dicoba, bukan yang tersimpan. */
val Context.skin: Theme get() = (this as? Screen)?.theme ?: Store.settings.theme

fun Context.px(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

var View.shown: Boolean
    get() = visibility == View.VISIBLE
    set(on) { visibility = if (on) View.VISIBLE else View.GONE }

fun fade(color: Int, alpha: Int) = (color and 0xFFFFFF) or (alpha shl 24)

fun Context.rounded(color: Int, radius: Int, stroke: Int = 0) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = px(radius).toFloat()
    if (stroke != 0) setStroke(px(2), stroke)
}

/** Riaknya dibatasi bentuk [content]. */
fun Context.ripple(content: GradientDrawable) =
    RippleDrawable(ColorStateList.valueOf(fade(skin.teks, 0x33)), content, null)

fun View.clipRound(radius: Int) {
    clipToOutline = true
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(v: View, o: Outline) =
            o.setRoundRect(0, 0, v.width, v.height, context.px(radius).toFloat())
    }
}

fun Context.text(s: CharSequence, sp: Float = 16f, color: Int = skin.teks, face: Typeface = Fonts.semi) = TextView(this).apply {
    text = s
    textSize = sp
    setTextColor(color)
    typeface = face
}

fun TextView.oneLine() = apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }

fun Context.icon(res: Int, color: Int = skin.ikon) = ImageView(this).apply {
    setImageResource(res)
    tint(color)
}

fun ImageView.tint(color: Int) { imageTintList = ColorStateList.valueOf(color) }

fun Context.column(build: LinearLayout.() -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    build()
}

fun Context.row(build: LinearLayout.() -> Unit) = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    isBaselineAligned = false
    build()
}

fun View.pad(left: Int, top: Int = left, right: Int = left, bottom: Int = top) =
    setPadding(context.px(left), context.px(top), context.px(right), context.px(bottom))

/** Tambah ke bawah, selebar induknya. */
fun LinearLayout.stack(v: View, top: Int = 0, height: Int = WRAP_CONTENT) =
    addView(v, LinearLayout.LayoutParams(MATCH_PARENT, if (height > 0) context.px(height) else height).apply { topMargin = context.px(top) })

/** Tambah ke samping dengan lebar dp tetap (atau seisinya). */
fun LinearLayout.side(v: View, width: Int = WRAP_CONTENT, height: Int = WRAP_CONTENT, start: Int = 0) =
    addView(v, LinearLayout.LayoutParams(dim(width), dim(height)).apply { marginStart = context.px(start) })

/** Tambah ke samping, mengisi sisa lebar. */
fun LinearLayout.fill(v: View, start: Int = 0, height: Int = WRAP_CONTENT) =
    addView(v, LinearLayout.LayoutParams(0, dim(height), 1f).apply { marginStart = context.px(start) })

private fun View.dim(dp: Int) = if (dp > 0) context.px(dp) else dp

fun FrameLayout.place(v: View, width: Int = MATCH_PARENT, height: Int = MATCH_PARENT, gravity: Int = Gravity.TOP or Gravity.START,
                      build: FrameLayout.LayoutParams.() -> Unit = {}) =
    addView(v, FrameLayout.LayoutParams(dim(width), dim(height), gravity).apply(build))

object AsButton : View.AccessibilityDelegate() {
    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(host, info)
        info.className = "android.widget.Button"
    }
}

fun <V : View> V.onTap(act: () -> Unit): V = apply {
    accessibilityDelegate = AsButton
    setOnClickListener { act() }
}

/** Tombol ikon 48dp; ikonnya sendiri lebih kecil. */
fun Context.iconButton(res: Int, desc: String, color: Int = skin.ikon, size: Int = 23, onClick: () -> Unit) =
    icon(res, color).apply {
        pad((48 - size) / 2)
        contentDescription = desc
        background = RippleDrawable(ColorStateList.valueOf(fade(skin.teks, 0x33)), null, rounded(-1, 24))
        onTap(onClick)
    }

/** Tombol selebar layar. [main] = aksi utama. */
fun Context.button(label: String, main: Boolean = true, onClick: () -> Unit) =
    text(label, 17f, if (main) skin.dasar else skin.teks, Fonts.bold).apply {
        gravity = Gravity.CENTER
        minHeight = px(52)
        pad(16, 8)
        background = ripple(rounded(if (main) skin.aksi else skin.kontrol, 16))
        onTap(onClick)
    }

fun Context.panel(radius: Int = 22, build: LinearLayout.() -> Unit) = column {
    background = rounded(skin.panel, radius)
    build()
}

fun LinearLayout.divider() = addView(View(context).apply { setBackgroundColor(context.skin.kontrol) },
    LinearLayout.LayoutParams(MATCH_PARENT, context.px(1)).apply { marginStart = context.px(16); marginEnd = context.px(16) })

fun Context.heading(s: String, sp: Float = 18f, face: Typeface = Fonts.semi) = text(s, sp, face = face).apply {
    if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
}

/** Baris "ikon, judul, nilai, panah". Nilainya dikembalikan lewat [value] supaya bisa diperbarui. */
fun Context.navRow(icon: Int?, title: String, value: TextView, extra: View? = null, height: Int = 61, onClick: () -> Unit) = row {
    minimumHeight = px(height)
    pad(16, 4, 18, 4)
    if (icon != null) side(icon(icon), 20, 20)
    side(text(title, 17f), start = if (icon != null) 13 else 0)
    fill(value.oneLine().apply { gravity = Gravity.END }, start = 12)
    if (extra != null) side(extra, 22, 22, start = 12)
    side(icon(R.drawable.lu_chevron_right, skin.redup), 18, 18, start = 12)
    background = RippleDrawable(ColorStateList.valueOf(fade(skin.teks, 0x22)), null, rounded(-1, 22))
    onTap(onClick)
}

fun Context.note(s: String, sp: Float = 15f) = text(s, sp, skin.redup, Fonts.medium)

/** Kotak isian tanpa garis bawah bawaan, karena bingkainya digambar induknya. */
fun EditText.plain(sp: Float, skin: Theme) {
    background = null
    setPadding(0, 0, 0, 0)
    textSize = sp
    typeface = Fonts.semi
    setTextColor(skin.teks)
    setHintTextColor(skin.redup)
    highlightColor = fade(skin.aksi, 0x55)
}

/** Panel kosong dengan ikon bulat, judul, dan saran. */
fun Context.status(icon: Int, color: Int, title: String, why: String): View = panel(24) {
    gravity = Gravity.CENTER_HORIZONTAL
    pad(30, 34, 30, 40)
    side(icon(icon, color).apply { background = rounded(skin.kontrol, 34); pad(18) }, 68, 68)
    stack(heading(title, 22f, Fonts.bold).apply { gravity = Gravity.CENTER }, 22)
    stack(note(why, 16f).apply { gravity = Gravity.CENTER }, 10)
}

/** "i  penjelasan" di bawah panel. */
fun Context.hint(icon: Int, note: TextView) = row {
    gravity = Gravity.TOP
    pad(2, 0)
    side(icon(icon), 20, 20)
    fill(note, start = 14)
}

/** Foto bersudut bulat dengan peredup, tempat pratinjau lirik. */
fun Context.photo(image: ImageView, scrim: Int, build: FrameLayout.() -> Unit) = FrameLayout(this).apply {
    clipRound(24)
    setBackgroundColor(Theme.SENJA.dasar)
    place(image.apply { scaleType = ImageView.ScaleType.CENTER_CROP })
    place(View(context).apply { setBackgroundColor(scrim) })
    build()
}

fun Context.picture(res: Int) = ImageView(this).apply { setImageResource(res) }
