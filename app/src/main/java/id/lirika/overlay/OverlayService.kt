package id.lirika.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.service.quicksettings.TileService
import android.util.Log
import id.lirika.R
import id.lirika.Store
import id.lirika.lyrics.LyricsLoader
import id.lirika.media.MediaWatch
import id.lirika.ui.MainActivity
import id.lirika.web.WebOverlay

/**
 * Pemilik overlay dan server web. Setelan adalah kebenarannya: service ini cuma menyamakan
 * kenyataan dengan overlayOn/webOn, dan berhenti sendiri kalau dua-duanya mati.
 */
class OverlayService : Service() {
    private var window: OverlayWindow? = null
    private val web by lazy { WebOverlay(this) }
    private val onChange: () -> Unit = { apply() }
    private var posted: Any? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val ch = NotificationChannel(CHANNEL, "Overlay aktif", NotificationManager.IMPORTANCE_LOW)
        ch.description = "Tombol kunci, sinkron ulang, dan matikan"
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        Store.observe(onChange)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Wajib dipanggil tiap start, sebelum hal lain, atau sistem mematikan aplikasi.
        try {
            goForeground()
        } catch (e: IllegalStateException) {
            // Android 12+ bisa menolak saat sistem menghidupkan ulang service dari latar belakang.
            Log.w("Lirika", "Service latar depan ditolak", e)
            stopSelf()
            return START_NOT_STICKY
        }
        // Di sini, bukan di onCreate: apply() tidak boleh stopSelf() sebelum startForeground().
        if (!running) {
            running = true
            MediaWatch.start(this)
        }
        when (intent?.action) {
            ACTION_LOCK -> Store.set { it.copy(locked = !it.locked) }
            ACTION_RESYNC -> doResync()
            ACTION_OFF -> Store.set { it.copy(overlayOn = false, webOn = false) }
        }
        apply()
        return START_STICKY
    }

    private fun goForeground() {
        val n = notification()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIF_ID, n)
    }

    private fun apply() {
        if (!running) return
        val s = Store.settings
        val canDraw = Settings.canDrawOverlays(this)
        if (!(s.overlayOn && canDraw && showWindow())) hideWindow()
        web.setRunning(s.webOn)
        if (!(s.overlayOn && canDraw) && !s.webOn) {
            running = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else refreshNotification()
        refreshTiles(this)
    }

    /** Selalu jendela baru: Dialog yang pernah ditolak sistem atau ditutup tidak aman dipakai lagi. */
    private fun showWindow(): Boolean {
        val w = window ?: OverlayWindow(this).also { window = it }
        return w.show().also { if (it) w.render() }
    }

    private fun hideWindow() {
        window?.hide()
        window = null
    }

    private fun doResync() {
        MediaWatch.start(this)
        LyricsLoader.retry()
    }

    private fun refreshNotification() {
        val key = listOf(Store.state.track, Store.state.art, Store.settings.theme, Store.settings.locked, Store.settings.overlayOn, Store.settings.webOn)
        if (key == posted) return
        posted = key
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification())
    }

    private fun notification(): Notification {
        val s = Store.settings
        val track = Store.state.track
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val hint = when {
            !s.overlayOn -> "Overlay OBS aktif"
            s.locked -> "Terkunci, sentuhan tembus"
            else -> "Ketuk lirik untuk tombol, tarik kartu untuk geser"
        }
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.lu_audio_lines)
            .setContentTitle(track?.let { "${it.title} · ${it.artist}" } ?: "Lirika aktif")
            .setContentText(hint)
            .setContentIntent(open)
            .setLargeIcon(Store.state.art)
            .setColor(s.theme.aksi)
            .setOngoing(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
        if (s.overlayOn) b.addAction(action(if (s.locked) "Buka kunci" else "Kunci", ACTION_LOCK))
        b.addAction(action("Sinkron ulang", ACTION_RESYNC))
        b.addAction(action("Matikan", ACTION_OFF))
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return b.build()
    }

    private fun action(label: String, act: String): Notification.Action {
        val pi = PendingIntent.getForegroundService(this, act.hashCode(), intent(this, act), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(Icon.createWithResource(this, R.drawable.lu_audio_lines), label, pi).build()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        apply()
    }

    override fun onDestroy() {
        running = false
        Store.unobserve(onChange)
        MediaWatch.stop(this)
        hideWindow()
        web.setRunning(false)
        refreshTiles(this)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "overlay"
        private const val NOTIF_ID = 1
        private const val ACTION_LOCK = "id.lirika.LOCK"
        private const val ACTION_RESYNC = "id.lirika.RESYNC"
        private const val ACTION_OFF = "id.lirika.OFF"

        var running = false
            private set

        private fun intent(ctx: Context, action: String?) = Intent(ctx, OverlayService::class.java).setAction(action)

        /** Samakan service dengan setelan. false kalau sistem melarang start dari latar belakang. */
        fun sync(ctx: Context): Boolean {
            val s = Store.settings
            val wanted = s.webOn || (s.overlayOn && Settings.canDrawOverlays(ctx))
            if (running || !wanted) return true
            return try {
                ctx.startForegroundService(intent(ctx, null))
                true
            } catch (e: IllegalStateException) { // ForegroundServiceStartNotAllowedException
                Log.w("Lirika", "Start dari latar belakang ditolak", e)
                false
            }
        }

        fun resync(ctx: Context) { ctx.startService(intent(ctx, ACTION_RESYNC)) }

        fun refreshTiles(ctx: Context) = listOf(OverlayTile::class.java, LockTile::class.java).forEach {
            TileService.requestListeningState(ctx, ComponentName(ctx, it))
        }
    }
}
