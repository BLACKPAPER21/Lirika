package id.lirika.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import id.lirika.Fonts
import id.lirika.Settings
import id.lirika.Store
import id.lirika.Theme

/** Kontrol yang terikat ke setelan: nilainya selalu turunan dari [Store]. */

private fun onOff(on: Drawable, off: Drawable) = StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_checked), on)
    addState(intArrayOf(), off)
}

@SuppressLint("UseSwitchCompatOrMaterialCode")
fun Context.switch(label: String, onFlip: (Boolean) -> Unit) = Switch(this).apply {
    contentDescription = label
    showText = false
    minHeight = px(48)
    switchMinWidth = px(48)
    val skin = context.skin
    fun knob(color: Int) = InsetDrawable(rounded(color, 11).apply { setSize(px(22), px(22)) }, px(3))
    fun track(color: Int) = rounded(color, 14).apply { setSize(px(48), px(28)) }
    thumbDrawable = onOff(knob(skin.dasar), knob(skin.redup))
    trackDrawable = onOff(track(skin.aksi), track(skin.kontrol))
    setOnClickListener { onFlip(isChecked) }
}

/** Judul dan penjelasan di kiri, sakelar di kanan; mengetuk tulisannya juga berlaku. */
fun Screen.toggle(title: String, why: String, get: (Settings) -> Boolean, set: (Settings, Boolean) -> Settings): View = row {
    pad(16, 12, 16, 12)
    val sw = switch(title) { on -> Store.set { set(it, on) } }
    fill(column {
        stack(text(title, 17f))
        stack(note(why), 6)
    })
    side(sw, start = 12)
    setOnClickListener { sw.performClick() }
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO // sakelarnya sendiri sudah dibacakan
    bind { s -> sw.isChecked = get(s) }
}

fun Screen.slider(title: String, min: Int, max: Int, unit: String, get: (Settings) -> Int, set: (Settings, Int) -> Settings): View = column {
    val value = text("", 16f, skin.aksi, Fonts.bold)
    stack(row {
        fill(heading(title))
        side(value)
    })
    val bar = SeekBar(context).apply {
        paint(skin)
        this.max = max - min
        minimumHeight = px(48)
        pad(11, 0)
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
        value.text = "${get(s)}$unit"
        bar.progress = get(s) - min
    }
}

private fun SeekBar.paint(skin: Theme) {
    val ctx = context
    val done = ClipDrawable(ctx.rounded(skin.aksi, 3), Gravity.START, ClipDrawable.HORIZONTAL)
    progressDrawable = LayerDrawable(arrayOf(ctx.rounded(skin.kontrol, 3), done)).apply {
        setId(0, android.R.id.background)
        setId(1, android.R.id.progress)
        for (i in 0..1) {
            setLayerHeight(i, ctx.px(6))
            setLayerGravity(i, Gravity.CENTER_VERTICAL or Gravity.FILL_HORIZONTAL)
        }
    }
    thumb = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(skin.aksi)
        setSize(ctx.px(22), ctx.px(22))
    }
    splitTrack = false
}

/** Kotak-kotak pilihan, [perRow] per baris. Sisa baris terakhir dibiarkan kosong. */
fun <T> Screen.choices(
    all: List<T>, perRow: Int, gap: Int, get: (Settings) -> T, set: (Settings, T) -> Settings, tile: (T) -> Choice,
): View = column {
    all.chunked(perRow).forEachIndexed { i, part ->
        stack(row {
            part.forEachIndexed { n, v ->
                val t = tile(v)
                t.view.onTap { Store.set { set(it, v) } }
                bind { s -> t.paint(get(s) == v) }
                fill(t.view, start = if (n > 0) gap else 0)
            }
            repeat(perRow - part.size) { fill(View(context), start = gap, height = 1) }
        }, if (i > 0) 8 else 0)
    }
}

/** Satu kotak pilihan: teks, dan ikon di atas atau di sampingnya kalau ada. */
class Choice(private val ctx: Context, label: String, icon: Int? = null, iconTop: Boolean = false, height: Int = 45) {
    private val skin = ctx.skin
    private val text = ctx.text(label, if (iconTop) 14f else 15f).apply { gravity = Gravity.CENTER; oneLine() }
    private val image = icon?.let { ctx.icon(it) }
    private val idleIcon = if (iconTop) skin.ikon else skin.redup
    val view = LinearLayout(ctx).apply {
        orientation = if (iconTop) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        minimumHeight = ctx.px(height)
        pad(4, 6)
        val size = if (iconTop) 22 else 18
        if (image != null) side(image, size, size)
        side(text.apply { pad(if (image != null && !iconTop) 9 else 0, if (iconTop) 6 else 0, 0, 0) })
    }

    /** Tombol biasa, bukan pilihan. */
    fun asButton(label: String = text.text.toString(), icon: Int? = null) {
        text.text = label
        text.setTextColor(skin.teks)
        if (icon != null) image?.setImageResource(icon)
        image?.tint(skin.aksi)
        view.background = ctx.ripple(ctx.rounded(skin.kontrol, 15))
    }

    fun paint(on: Boolean) {
        view.isSelected = on
        view.background = ctx.ripple(ctx.rounded(if (on) skin.pilih else skin.panel, 14))
        text.setTextColor(if (on) skin.aksi else skin.redup)
        image?.tint(if (on) skin.aksi else idleIcon)
    }
}
