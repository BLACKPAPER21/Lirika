package id.lirika

import android.content.Context
import android.graphics.Typeface

/** Source Sans 3 untuk semua teks, Lora Italic cuma untuk nama Lirika. Dua-duanya font variabel, lisensi OFL. */
object Fonts {
    var medium: Typeface = Typeface.DEFAULT
        private set
    var semi: Typeface = Typeface.DEFAULT_BOLD
        private set
    var bold: Typeface = Typeface.DEFAULT_BOLD
        private set
    var brand: Typeface = Typeface.DEFAULT_BOLD
        private set

    fun init(ctx: Context) {
        fun load(file: String, weight: Int, italic: Boolean = false): Typeface =
            Typeface.Builder(ctx.assets, "fonts/$file.ttf").setFontVariationSettings("'wght' $weight")
                .setWeight(weight).setItalic(italic).build() ?: Typeface.DEFAULT_BOLD
        medium = load("source_sans_3", 500)
        semi = load("source_sans_3", 600)
        bold = load("source_sans_3", 700)
        brand = load("lora_italic", 600, italic = true)
    }
}
