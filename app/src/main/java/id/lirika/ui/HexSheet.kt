package id.lirika.ui

import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import id.lirika.Fonts
import id.lirika.R
import id.lirika.Store

/** Lembar bawah untuk mengetik kode warna sendiri. */
class HexSheet(private val screen: Screen, private val slot: ColorSlot, start: Int, private val done: (Int) -> Unit) {
    private val skin = screen.skin
    private val sheet = Dialog(screen)
    private val dot = View(screen)
    private val valid = screen.icon(R.drawable.lu_check, skin.aktif)
    private val sample = screen.text("Kita mengejar senja", 24f, face = Fonts.bold).apply {
        gravity = Gravity.CENTER
        minHeight = screen.px(92)
    }
    private val input = EditText(screen).apply {
        setText(Colors.hex(start))
        filters = arrayOf(InputFilter.LengthFilter(7))
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        setSingleLine()
        setSelectAllOnFocus(true)
        imeOptions = EditorInfo.IME_ACTION_DONE
        setOnEditorActionListener { _, _, _ -> use.isEnabled && use.performClick() }
        plain(19f, skin)
        contentDescription = "Kode warna HEX"
        addTextChangedListener(afterChange { check() })
    }
    private val use: View = screen.button("Pakai warna") {
        Colors.parseHex(input.text.toString())?.let { sheet.dismiss(); done(it) }
    }

    fun show() {
        check()
        sheet.setContentView(ScrollView(screen).apply { addView(content()) }) // layar rebah tidak muat
        sheet.window?.apply {
            setBackgroundDrawable(ColorDrawable(0))
            setGravity(Gravity.BOTTOM)
            setLayout(MATCH_PARENT, WRAP_CONTENT)
            setDimAmount(0.65f)
            @Suppress("DEPRECATION")
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        sheet.show()
    }

    /** Contohnya ikut tiap ketikan; kode yang belum lengkap tidak bisa dipakai. */
    private fun check() {
        val c = Colors.parseHex(input.text.toString())
        valid.visibility = if (c != null) View.VISIBLE else View.INVISIBLE
        use.isEnabled = c != null
        use.alpha = if (c != null) 1f else 0.5f
        if (c == null) return
        val s = slot.pick(Store.settings, c)
        dot.background = screen.dotShape(c)
        sample.background = screen.rounded(s.bgColor, 18)
        sample.setTextColor(if (slot == ColorSlot.TEXT) s.textColor else s.accentColor)
    }

    private fun content() = with(screen) {
        column {
            background = rounded(skin.panel, 30)
            pad(20, 14, 20, 24)
            addView(View(context).apply { background = rounded(skin.redup, 2) },
                LinearLayout.LayoutParams(px(48), px(4)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            stack(row {
                fill(heading("Warna kustom", 24f, Fonts.bold))
                side(iconButton(R.drawable.lu_x, "Tutup", skin.redup, 21) { sheet.dismiss() }, 48, 48)
            }, 16)
            stack(sample, 10)
            stack(heading("Kode warna HEX", 16f), 24)
            stack(row {
                background = rounded(skin.kontrol, 16)
                pad(16, 0)
                side(dot, 30, 30)
                fill(input, start = 15, height = 58)
                side(valid, 19, 19)
            }, 10)
            stack(row {
                addView(button("Batal", main = false) { sheet.dismiss() }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(use, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.9f).apply { marginStart = px(12) })
            }, 28)
        }
    }
}

fun afterChange(act: (String) -> Unit) = object : TextWatcher {
    override fun afterTextChanged(s: Editable?) = act(s?.toString().orEmpty())
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
}
