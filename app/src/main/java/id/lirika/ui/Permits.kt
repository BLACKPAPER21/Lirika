package id.lirika.ui

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import id.lirika.R
import id.lirika.media.MediaListener

class Permit(val icon: Int, val title: String, val why: String, val granted: () -> Boolean, val ask: () -> Unit)

fun Screen.overlayPermit() = Permit(R.drawable.lu_layers, "Tampil di atas aplikasi", "Agar lirik muncul di atas game.",
    { Settings.canDrawOverlays(this) }) {
    open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
}

private fun Screen.listenerPermit() = Permit(R.drawable.lu_audio_lines, "Akses notifikasi",
    "Untuk mengenali lagu yang diputar. Isi notifikasi tidak dibaca.", { MediaListener.isAllowed(this) }) {
    val me = ComponentName(this, MediaListener::class.java).flattenToString()
    val detail = Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS")
        .putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME", me)
    if (Build.VERSION.SDK_INT < 30 || !open(detail, quiet = true)) open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
}

fun Screen.canNotify() = Build.VERSION.SDK_INT < 33 ||
    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

fun Screen.askNotify(code: Int) {
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), code)
}

private fun Screen.notifyPermit() = Permit(R.drawable.lu_bell, "Notifikasi", "Untuk mengunci dan menyinkronkan lirik.",
    { canNotify() }) { if (canNotify()) openNotificationSettings() else askNotify(Screen.ASKED_BY_USER) }

fun Screen.permits(): List<Permit> =
    listOf(overlayPermit(), listenerPermit()) + if (Build.VERSION.SDK_INT >= 33) listOf(notifyPermit()) else emptyList()

/** Izin tampil di atas aplikasi tidak wajib: yang cuma memakai Siaran PC tetap harus bisa masuk. */
fun Screen.isReady() = listenerPermit().granted()

fun Screen.openAppInfo() =
    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
