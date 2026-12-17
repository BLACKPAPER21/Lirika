package id.lirika.ui

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import id.lirika.Store
import id.lirika.Track
import id.lirika.lyrics.Hit
import id.lirika.lyrics.LyricsLoader
import id.lirika.lyrics.LyricsRepo

/** Cari manual di LRCLIB; pilihan disimpan sebagai lirik untuk lagu yang sedang diputar. */
class SearchActivity : Activity() {
    private var hits: List<Hit> = emptyList()
    private var searchId = 0
    /** Lagu saat layar dibuka; tetap ini yang dipasangi lirik walau lagunya keburu ganti. */
    private var track: Track? = null
    private lateinit var query: EditText
    private lateinit var note: TextView

    private val rows = object : BaseAdapter() {
        override fun getCount() = hits.size
        override fun getItem(i: Int) = hits[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup?): View {
            val h = hits[i]
            val kind = when {
                h.lyrics.synced.isNotBlank() -> "Sinkron"
                h.lyrics.instrumental -> "Instrumental"
                else -> "Teks saja"
            }
            val time = h.durationSec.toInt().let { "%d:%02d".format(it / 60, it % 60) }
            return column(14) {
                stack(text(h.title, 16f, bold = true))
                stack(text(listOf(h.artist, h.album).filter { it.isNotBlank() }.joinToString(" · "), 13f, MUTED))
                stack(text("$kind · $time", 13f, if (h.lyrics.synced.isNotBlank()) MARIGOLD else MUTED), 2)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val track = Store.state.track
        this.track = track
        query =EditText(this).apply {
            hint = "Judul dan artis"
            setHintTextColor(MUTED)
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setText(track?.let { "${LyricsRepo.cleanTitle(it.title)} ${LyricsRepo.firstArtist(it.artist)}".trim() }.orEmpty())
            setSelection(text.length)
            setOnEditorActionListener { _, _, _ -> search(); true }
        }
        note = text(
            if (track == null) "Putar lagunya dulu, baru lirik pilihanmu bisa dipasang."
            else "Lirik yang dipilih dipasang ke “${track.title}”.", 13f, MUTED)
        val list = ListView(this).apply {
            adapter = rows
            setOnItemClickListener { _, _, i, _ -> choose(hits[i]) }
        }
        setInsetContent(column(0) {
            val head = column(16) {
                stack(text("Cari lirik", 22f, bold = true))
                stack(query, 8)
                stack(button("Cari", filled = true) { search() }, 8)
                stack(note, 10)
            }
            stack(head)
            addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        })
        if (query.text.isNotBlank()) search()
    }

    override fun onResume() {
        super.onResume()
        Store.update { it.copy(searching = true) }
    }

    override fun onPause() {
        Store.update { it.copy(searching = false) }
        super.onPause()
    }

    private fun search() {
        val q = query.text.toString()
        if (q.isBlank()) return
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(query.windowToken, 0)
        note.text = "Mencari…"
        val id = ++searchId
        LyricsLoader.search(q) { result ->
            runOnUiThread { if (id == searchId && !isDestroyed) show(result) }
        }
    }

    private fun show(result: Result<List<Hit>>) {
        hits = result.getOrDefault(emptyList())
        rows.notifyDataSetChanged()
        note.text = when {
            result.isFailure -> "Gagal mencari. Cek internet, lalu coba lagi."
            hits.isEmpty() -> "Tidak ketemu. Coba judulnya saja, atau ejaan lain."
            else -> "${hits.size} hasil. Ketuk untuk memasang."
        }
    }

    private fun choose(h: Hit) {
        val track = track
        if (track == null) {
            Toast.makeText(this, "Belum ada lagu yang diputar", Toast.LENGTH_SHORT).show()
            return
        }
        LyricsLoader.choose(track, h.lyrics)
        Toast.makeText(this, "Lirik dipasang", Toast.LENGTH_SHORT).show()
        finish()
    }
}
