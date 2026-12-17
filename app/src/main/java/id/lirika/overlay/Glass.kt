package id.lirika.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.PowerManager
import android.view.WindowManager
import id.lirika.Backdrop
import id.lirika.Settings

/** Latar overlay, termasuk kaca buram dan penggantinya di HP yang tidak bisa blur. */
object Glass {
    const val BLUR_DP = 22
    const val RADIUS = 20

    fun canBlur(ctx: Context): Boolean =
        Build.VERSION.SDK_INT >= 31 && ctx.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled

    /** Alasan blur tidak jalan, dalam bahasa pengguna. null = jalan. */
    fun problem(ctx: Context): String? {
        val brand = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val why = when {
            canBlur(ctx) -> return null
            Build.VERSION.SDK_INT < 31 -> "HP $brand ini masih Android ${Build.VERSION.RELEASE}, sedangkan blur butuh Android 12 ke atas."
            ctx.getSystemService(PowerManager::class.java).isPowerSaveMode -> "Blur dimatikan sistem karena Penghemat baterai sedang nyala."
            else -> "HP $brand ini tidak mendukung blur di belakang jendela, atau sedang dimatikan di setelan sistem."
        }
        return "$why Sebagai gantinya dipakai kaca semi-transparan."
    }

    /** Kepekatan warna latar 0..255 untuk mode yang dipilih. */
    fun tint(backdrop: Backdrop, bgOpacity: Int, blur: Boolean): Int = when (backdrop) {
        Backdrop.PANEL -> bgOpacity
        Backdrop.GLASS -> if (blur) bgOpacity / 2 else 60 + bgOpacity * 3 / 10 // tanpa blur harus lebih pekat agar terbaca
        Backdrop.CLEAR, Backdrop.LYRICS -> 0
    } * 255 / 100

    /** Kotak polos mode Panel. [boost] membuat kartu lagu sedikit lebih pekat daripada panel liriknya. */
    fun solid(s: Settings, radius: Float, boost: Float = 1f) = GradientDrawable().apply {
        val alpha = if (s.backdrop == Backdrop.PANEL) (tint(s.backdrop, s.bgOpacity, false) * boost).toInt() else 0
        setColor(withAlpha(s.bgColor, alpha.coerceAtMost(255)))
        cornerRadius = radius
    }

    /** Selembar kaca untuk seluruh overlay; kosong di mode selain Kaca blur. */
    fun paint(into: GradientDrawable, s: Settings, blur: Boolean, dp: Float) {
        val glass = s.backdrop == Backdrop.GLASS
        val alpha = if (glass) tint(s.backdrop, s.bgOpacity, blur) else 0
        val top = if (glass) LyricsView.mix(s.bgColor, Color.WHITE, 0.28f) else s.bgColor
        into.orientation = GradientDrawable.Orientation.TL_BR
        into.colors = intArrayOf(withAlpha(top, alpha), withAlpha(s.bgColor, alpha))
        into.cornerRadius = RADIUS * dp
        into.setStroke(if (glass) dp.toInt().coerceAtLeast(1) else 0, 0x59FFFFFF)
    }

    private fun withAlpha(color: Int, alpha: Int) = (color and 0xFFFFFF) or (alpha shl 24)
}
