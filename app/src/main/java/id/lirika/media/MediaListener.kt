package id.lirika.media

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService

/**
 * Sengaja kosong: cuma pemegang izin "akses notifikasi", syarat membaca MediaSession aplikasi lain.
 * Isi notifikasi tidak pernah dibaca, dan pekerjaannya ada di [MediaWatch] karena sebagian HP
 * (misalnya HyperOS tanpa autostart) menolak menjalankan service ini walau izinnya ada.
 */
class MediaListener : NotificationListenerService() {
    companion object {
        fun isAllowed(ctx: Context): Boolean {
            val me = ComponentName(ctx, MediaListener::class.java)
            return Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
                .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
