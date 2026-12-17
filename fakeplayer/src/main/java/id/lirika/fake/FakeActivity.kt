package id.lirika.fake

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.widget.TextView

/**
 * Pemutar palsu + "game" penghitung sentuhan.
 * am start -n PKG/id.lirika.fake.FakeActivity --es title T --es artist A --el dur MS --el pos MS --ez playing true
 */
class FakeActivity : Activity() {
    private val session by lazy { MediaSession(this, "fake") }
    private lateinit var label: TextView
    private var taps = 0

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        label = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 22f
            setBackgroundColor(0xFF2E7D5B.toInt())
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                    taps++
                    Log.i("FakeGame", "tap $taps @ ${e.rawX.toInt()},${e.rawY.toInt()}")
                    text = "Sentuhan game: $taps"
                }
                true
            }
            text = "Sentuhan game: 0"
        }
        setContentView(label)
        onNewIntent(intent)
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        val title = i.getStringExtra("title") ?: return
        val art = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(title.hashCode() or 0xFF000000.toInt()) }
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, i.getStringExtra("artist").orEmpty())
                .putString(MediaMetadata.METADATA_KEY_ALBUM, i.getStringExtra("album").orEmpty())
                .putLong(MediaMetadata.METADATA_KEY_DURATION, i.getLongExtra("dur", 0))
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art).build()
        )
        val playing = i.getBooleanExtra("playing", true)
        session.setPlaybackState(
            PlaybackState.Builder().setState(
                if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                i.getLongExtra("pos", 0), if (playing) 1f else 0f, SystemClock.elapsedRealtime()
            ).build()
        )
        session.isActive = true
    }
}
