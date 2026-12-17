package id.lirika

import android.content.SharedPreferences
import java.security.SecureRandom

enum class Style(val label: String) {
    RANDOM("Acak"), FADE("Pudar"), SLIDE("Geser"), ZOOM("Zoom"), BOUNCE("Pantul"),
    KARAOKE("Karaoke"), TYPE("Ketik"), WAVE("Ombak"), GLOW("Neon"),
    HIT("Gebrak"), FLIP("Balik"), GLITCH("Glitch"), DOMINO("Domino"), SPLIT("Belah");

    /** Mode acak: deterministik per baris, dan dua baris berurutan tidak pernah sama. */
    fun forLine(index: Int, seed: Int): Style {
        if (this != RANDOM) return this
        val real = entries.drop(1) // 13 gaya; 5 relatif prima terhadap 13
        return real[(index * 5 + Math.floorMod(seed, real.size)) % real.size]
    }
}

enum class Particles(val label: String) {
    NONE("Tanpa"), FIREFLY("Kunang"), SNOW("Salju"), HEART("Hati"), NOTE("Nada")
}

/** Apa yang ada di belakang teks. */
enum class Backdrop(val label: String) {
    PANEL("Panel"), GLASS("Kaca blur"), CLEAR("Transparan"), LYRICS("Lirik doang")
}

/** Warna tulisan yang terbaca di atas [color]. */
fun contrastOn(color: Int): Int {
    val lum = 0.299 * (color shr 16 and 255) + 0.587 * (color shr 8 and 255) + 0.114 * (color and 255)
    return if (lum > 125) 0xFF0B0F1A.toInt() else 0xFFFFFFFF.toInt()
}

enum class Align(val label: String) { LEFT("Kiri"), CENTER("Tengah"), RIGHT("Kanan") }

data class Bounds(val x: Int, val y: Int, val w: Int, val h: Int) {
    /** Jaga overlay tetap utuh di layar, termasuk setelah rotasi. */
    fun clamp(screenW: Int, screenH: Int, minW: Int, minH: Int): Bounds {
        val cw = w.coerceIn(minOf(minW, screenW), screenW)
        val ch = h.coerceIn(minOf(minH, screenH), screenH)
        return Bounds(x.coerceIn(0, screenW - cw), y.coerceIn(0, screenH - ch), cw, ch)
    }
}

data class Settings(
    val overlayOn: Boolean = false,
    val locked: Boolean = false,
    val autostart: Boolean = true,
    val style: Style = Style.RANDOM,
    val particles: Particles = Particles.FIREFLY,
    val align: Align = Align.CENTER,
    val textColor: Int = 0xFFF6F1E4.toInt(),
    val accentColor: Int = 0xFFFFC53D.toInt(),
    val bgColor: Int = 0xFF101B33.toInt(),
    val bgOpacity: Int = 70,
    val opacity: Int = 100,
    val fontSp: Int = 20,
    val backdrop: Backdrop = Backdrop.PANEL,
    val showCard: Boolean = true,
    val showBrand: Boolean = true,
    val webOn: Boolean = false,
    val webToken: String = "",
    val bounds: Bounds? = null,
) {
    /** Tidak ada latar sama sekali, jadi teks butuh bayangan supaya terbaca. */
    val transparent: Boolean get() = backdrop == Backdrop.CLEAR || backdrop == Backdrop.LYRICS
    val cardVisible: Boolean get() = showCard && backdrop != Backdrop.LYRICS

    fun sane(): Settings = copy(
        bgOpacity = bgOpacity.coerceIn(0, 100),
        opacity = opacity.coerceIn(20, 100),
        fontSp = fontSp.coerceIn(12, 48),
        textColor = textColor or OPAQUE,
        accentColor = accentColor or OPAQUE,
        bgColor = bgColor or OPAQUE,
        webToken = webToken.ifEmpty { newToken() },
    )

    fun save(p: SharedPreferences) {
        p.edit().apply {
            putBoolean("overlayOn", overlayOn)
            putBoolean("locked", locked)
            putBoolean("autostart", autostart)
            putString("style", style.name)
            putString("particles", particles.name)
            putString("align", align.name)
            putInt("textColor", textColor)
            putInt("accentColor", accentColor)
            putInt("bgColor", bgColor)
            putInt("bgOpacity", bgOpacity)
            putInt("opacity", opacity)
            putInt("fontSp", fontSp)
            putString("backdrop", backdrop.name)
            remove("transparent") // setelan versi 1.0
            putBoolean("showCard", showCard)
            putBoolean("showBrand", showBrand)
            putBoolean("webOn", webOn)
            putString("webToken", webToken)
            bounds?.let { putInt("x", it.x); putInt("y", it.y); putInt("w", it.w); putInt("h", it.h) }
        }.apply()
    }

    companion object {
        private const val OPAQUE = 0xFF000000.toInt()

        /** Tanpa karakter yang gampang ketuker (0/o, 1/l/i), karena sering diketik manual di PC. */
        fun newToken(): String {
            val abc = "abcdefghjkmnpqrstuvwxyz23456789"
            val rnd = SecureRandom()
            return String(CharArray(8) { abc[rnd.nextInt(abc.length)] })
        }

        fun load(p: SharedPreferences): Settings {
            val d = Settings()
            return Settings(
                overlayOn = p.getBoolean("overlayOn", d.overlayOn),
                locked = p.getBoolean("locked", d.locked),
                autostart = p.getBoolean("autostart", d.autostart),
                style = enumOr(p.getString("style", null), d.style),
                particles = enumOr(p.getString("particles", null), d.particles),
                align = enumOr(p.getString("align", null), d.align),
                textColor = p.getInt("textColor", d.textColor),
                accentColor = p.getInt("accentColor", d.accentColor),
                bgColor = p.getInt("bgColor", d.bgColor),
                bgOpacity = p.getInt("bgOpacity", d.bgOpacity),
                opacity = p.getInt("opacity", d.opacity),
                fontSp = p.getInt("fontSp", d.fontSp),
                backdrop = backdropFrom(p.getString("backdrop", null), p.getBoolean("transparent", false)),
                showCard = p.getBoolean("showCard", d.showCard),
                showBrand = p.getBoolean("showBrand", d.showBrand),
                webOn = p.getBoolean("webOn", d.webOn),
                webToken = p.getString("webToken", "").orEmpty(),
                bounds = if (p.contains("w")) Bounds(
                    p.getInt("x", 0), p.getInt("y", 0), p.getInt("w", 0), p.getInt("h", 0)
                ) else null,
            ).sane()
        }

        /** Versi 1.0 cuma punya saklar "Transparan penuh". */
        fun backdropFrom(name: String?, oldTransparent: Boolean): Backdrop =
            enumOr(name, if (oldTransparent) Backdrop.CLEAR else Backdrop.PANEL)

        private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
            enumValues<T>().firstOrNull { it.name == name } ?: default
    }
}
