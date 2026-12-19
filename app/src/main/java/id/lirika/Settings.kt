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
fun contrastOn(color: Int): Int = if (brightness(color) > 125) 0xFF0B0F1A.toInt() else 0xFFFFFFFF.toInt()

private fun brightness(color: Int) =
    0.299 * (color shr 16 and 255) + 0.587 * (color shr 8 and 255) + 0.114 * (color and 255)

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
    /** Ikuti juga aplikasi yang bukan pemutar musik, misalnya YouTube dan browser. */
    val allPlayers: Boolean = false,
    val style: Style = Style.RANDOM,
    val particles: Particles = Particles.FIREFLY,
    val align: Align = Align.CENTER,
    val theme: Theme = Theme.SENJA,
    /** Warna lirik ikut [theme]; kalau mati, yang dipakai [pickedText], [pickedRest], dan [pickedAccent]. */
    val followTheme: Boolean = true,
    /** Tulisan di kartu lagu. */
    val pickedText: Int = Theme.SENJA.foto,
    /** Baris lirik yang tidak aktif. */
    val pickedRest: Int = Theme.SENJA.foto,
    val pickedAccent: Int = Theme.SENJA.lirik,
    /** [THEME_BG] = ikut tema. */
    val pickedBg: Int = THEME_BG,
    val bgOpacity: Int = 86,
    val opacity: Int = 100,
    val fontSp: Int = 20,
    val backdrop: Backdrop = Backdrop.PANEL,
    val showCard: Boolean = true,
    val showBrand: Boolean = true,
    val webOn: Boolean = false,
    val webToken: String = "",
    val bounds: Bounds? = null,
) {
    val textColor: Int get() = if (followTheme) theme.foto else pickedText
    val restColor: Int get() = if (followTheme) theme.foto else pickedRest
    val accentColor: Int get() = if (followTheme) theme.lirik else pickedAccent
    val bgColor: Int get() = if (pickedBg == THEME_BG) theme.overlay else pickedBg

    /** Memilih satu warna lirik sendiri tidak boleh mengubah warna lirik yang lain. */
    fun pickText(c: Int) = ownColors().copy(pickedText = c)
    fun pickRest(c: Int) = ownColors().copy(pickedRest = c)
    fun pickAccent(c: Int) = ownColors().copy(pickedAccent = c)
    private fun ownColors() =
        copy(pickedText = textColor, pickedRest = restColor, pickedAccent = accentColor, followTheme = false)
    /** Untuk latar yang pasti gelap: warna pilihan yang tidak bakal terbaca diganti warna tema. */
    fun onDark() = copy(
        followTheme = false,
        pickedText = textColor.takeIf { brightness(it) > 75 } ?: theme.foto,
        pickedRest = restColor.takeIf { brightness(it) > 75 } ?: theme.foto,
        pickedAccent = accentColor.takeIf { brightness(it) > 75 } ?: theme.lirik,
    )
    fun pickBg(c: Int) = copy(pickedBg = if (c == theme.overlay) THEME_BG else c)

    /** Tidak ada latar sama sekali, jadi teks butuh bayangan supaya terbaca. */
    val transparent: Boolean get() = backdrop == Backdrop.CLEAR || backdrop == Backdrop.LYRICS
    val cardVisible: Boolean get() = showCard && backdrop != Backdrop.LYRICS

    fun sane(): Settings = copy(
        bgOpacity = bgOpacity.coerceIn(0, 100),
        opacity = opacity.coerceIn(20, 100),
        fontSp = fontSp.coerceIn(12, 48),
        pickedText = pickedText or OPAQUE,
        pickedRest = pickedRest or OPAQUE,
        pickedAccent = pickedAccent or OPAQUE,
        pickedBg = if (pickedBg == THEME_BG) THEME_BG else pickedBg or OPAQUE,
        webToken = webToken.ifEmpty { newToken() },
    )

    /** Dari versi 1.x: warna bawaan ikut tema, warna pilihan sendiri dipertahankan. */
    fun fromBeforeThemes() = copy(
        followTheme = pickedText == OLD_TEXT && pickedAccent == OLD_ACCENT,
        pickedBg = if (pickedBg == OLD_BG) THEME_BG else pickedBg,
    )

    fun save(p: SharedPreferences) {
        p.edit().apply {
            putBoolean("overlayOn", overlayOn)
            putBoolean("locked", locked)
            putBoolean("autostart", autostart)
            putBoolean("allPlayers", allPlayers)
            putString("style", style.name)
            putString("particles", particles.name)
            putString("align", align.name)
            putString("theme", theme.name)
            putBoolean("followTheme", followTheme)
            putInt("textColor", pickedText)
            putInt("restColor", pickedRest)
            putInt("accentColor", pickedAccent)
            putInt("bgColor", pickedBg)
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
        const val THEME_BG = 0

        /** Warna bawaan versi 1.x, sebelum ada tema. */
        private const val OLD_TEXT = 0xFFF6F1E4.toInt()
        private const val OLD_ACCENT = 0xFFFFC53D.toInt()
        private const val OLD_BG = 0xFF101B33.toInt()

        /** Tanpa karakter yang gampang ketuker (0/o, 1/l/i), karena sering diketik manual di PC. */
        fun newToken(): String {
            val abc = "abcdefghjkmnpqrstuvwxyz23456789"
            val rnd = SecureRandom()
            return String(CharArray(8) { abc[rnd.nextInt(abc.length)] })
        }

        fun load(p: SharedPreferences): Settings {
            val d = Settings()
            val s = Settings(
                overlayOn = p.getBoolean("overlayOn", d.overlayOn),
                locked = p.getBoolean("locked", d.locked),
                autostart = p.getBoolean("autostart", d.autostart),
                allPlayers = p.getBoolean("allPlayers", d.allPlayers),
                style = enumOr(p.getString("style", null), d.style),
                particles = enumOr(p.getString("particles", null), d.particles),
                align = enumOr(p.getString("align", null), d.align),
                theme = enumOr(p.getString("theme", null), d.theme),
                followTheme = p.getBoolean("followTheme", d.followTheme),
                pickedText = p.getInt("textColor", d.pickedText),
                // Sampai versi 1.3 satu warna dipakai untuk kartu dan baris tidak aktif.
                pickedRest = p.getInt("restColor", p.getInt("textColor", d.pickedRest)),
                pickedAccent = p.getInt("accentColor", d.pickedAccent),
                pickedBg = p.getInt("bgColor", d.pickedBg),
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
            return if (p.contains("accentColor") && !p.contains("theme")) s.fromBeforeThemes() else s
        }

        /** Versi 1.0 cuma punya saklar "Transparan penuh". */
        fun backdropFrom(name: String?, oldTransparent: Boolean): Backdrop =
            enumOr(name, if (oldTransparent) Backdrop.CLEAR else Backdrop.PANEL)

        private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
            enumValues<T>().firstOrNull { it.name == name } ?: default
    }
}
