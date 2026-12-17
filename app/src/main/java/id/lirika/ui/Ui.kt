package id.lirika.ui

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.TextView

/** Potongan UI kecil bersama untuk layar-layar Lirika. */
const val INK = 0xFF101B33.toInt()
const val PANEL = 0xFF1A2847.toInt()
const val CREAM = 0xFFF6F1E4.toInt()
const val MUTED = 0xFFB4BCD0.toInt()
const val MARIGOLD = 0xFFFFC53D.toInt()

fun Context.px(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

fun Context.rounded(color: Int, radius: Int = 14, stroke: Int = 0) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = px(radius).toFloat()
    if (stroke != 0) setStroke(px(2), stroke)
}

fun Context.text(s: CharSequence, sp: Float = 15f, color: Int = CREAM, bold: Boolean = false) = TextView(this).apply {
    text = s
    textSize = sp
    setTextColor(color)
    if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
}

/** Tombol isi (aksi utama) atau garis tepi; keduanya minimal 48dp. */
fun Context.button(label: String, filled: Boolean = false, onClick: () -> Unit) =
    text(label, 15f, if (filled) INK else CREAM, bold = true).apply {
        gravity = Gravity.CENTER
        minHeight = px(48)
        setPadding(px(16), px(8), px(16), px(8))
        background = ripple(rounded(if (filled) MARIGOLD else PANEL))
        setOnClickListener { onClick() }
        accessibilityDelegate = AsButton
    }

fun Context.ripple(content: GradientDrawable) = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), content, null)

object AsButton : View.AccessibilityDelegate() {
    override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(host, info)
        info.className = "android.widget.Button"
    }
}

fun Context.column(pad: Int = 0, build: LinearLayout.() -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(px(pad), px(pad), px(pad), px(pad))
    build()
}

fun LinearLayout.stack(v: View, top: Int = 0, height: Int = WRAP_CONTENT) =
    addView(v, LinearLayout.LayoutParams(MATCH_PARENT, height).apply { topMargin = context.px(top) })

/** Edge-to-edge wajib di Android 15+: geser isi menjauhi status bar, notch, dan keyboard. */
@Suppress("DEPRECATION")
fun Activity.setInsetContent(v: View) {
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
}
