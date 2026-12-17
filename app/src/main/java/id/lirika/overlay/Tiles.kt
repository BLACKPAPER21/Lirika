package id.lirika.overlay

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import id.lirika.Store
import id.lirika.ui.MainActivity

/** Tile "Lirika": overlay nyala/mati. */
class OverlayTile : TileService() {
    override fun onStartListening() = paint(isOn())

    private fun isOn() = OverlayService.running && Store.settings.overlayOn

    override fun onClick() {
        if (!Settings.canDrawOverlays(this)) return openApp()
        val on = !isOn()
        Store.set { it.copy(overlayOn = on) }
        if (on && !OverlayService.sync(this)) openApp()
        paint(on)
    }
}

/** Tile "Kunci Lirika": jalan darurat membuka kunci walau notifikasi dimatikan. */
class LockTile : TileService() {
    override fun onStartListening() = paint(Store.settings.locked)

    override fun onClick() {
        Store.set { it.copy(locked = !it.locked) }
        paint(Store.settings.locked)
    }
}

private fun TileService.paint(on: Boolean) {
    qsTile?.apply {
        state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        updateTile()
    }
}

@SuppressLint("StartActivityAndCollapseDeprecated")
@Suppress("DEPRECATION")
private fun TileService.openApp() {
    val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (Build.VERSION.SDK_INT >= 34)
        startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
    else startActivityAndCollapse(i)
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED ->
                // Tanpa autostart, status "nyala" dari sebelum reboot tidak berlaku lagi.
                Store.set { if (it.autostart) it.copy(overlayOn = true) else it.copy(overlayOn = false, webOn = false) }
            Intent.ACTION_MY_PACKAGE_REPLACED -> Unit
            else -> return
        }
        OverlayService.sync(ctx)
    }
}
