package id.lirika.media

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

/**
 * Mengenali pemutar musik dari yang didaftarkannya ke Android, bukan dari daftar nama, jadi pemutar
 * baru atau open source langsung terbaca. Yang bisa dilihat dibatasi `<queries>` di manifest.
 */
object Players {
    private val KNOWN = setOf("com.spotify.music", "com.google.android.apps.youtube.music")

    /** Mendaftar seperti pemutar musik, padahal isinya video, obrolan, atau bacaan. */
    private val NOT_MUSIC = setOf(
        "com.google.android.youtube", "com.miui.videoplayer", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically",
        "com.tokopedia.tkpd", "org.telegram.messenger", "com.google.android.googlequicksearchbox",
        "com.google.android.apps.labs.language.tailwind", "com.mmmoussa.iqra", "com.android.bluetooth",
    )

    /** Dicari pemutar, Android Auto, dan jam tangan; hampir semua pemutar musik memasangnya. */
    private val LIBRARIES = listOf("android.media.browse.MediaBrowserService", "androidx.media3.session.MediaLibraryService")

    fun isMusic(ctx: Context, pkg: String): Boolean {
        if (pkg in KNOWN) return true
        if (pkg in NOT_MUSIC) return false
        val pm = ctx.packageManager
        return LIBRARIES.any { pm.queryIntentServices(Intent(it).setPackage(pkg), 0).isNotEmpty() } ||
            info(pm, pkg)?.category == ApplicationInfo.CATEGORY_AUDIO ||
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC).setPackage(pkg), 0).isNotEmpty()
    }

    /** Nama yang tampil di bawah ikonnya; kosong kalau Android tidak mengizinkan melihatnya. */
    fun label(ctx: Context, pkg: String): String =
        info(ctx.packageManager, pkg)?.let { ctx.packageManager.getApplicationLabel(it).toString() }.orEmpty()

    private fun info(pm: PackageManager, pkg: String): ApplicationInfo? = try {
        pm.getApplicationInfo(pkg, 0)
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
}
