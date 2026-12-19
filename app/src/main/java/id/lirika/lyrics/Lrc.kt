package id.lirika.lyrics

import java.util.Locale

/** [timeMs] = -1 berarti lirik polos tanpa waktu. */
data class LrcLine(val timeMs: Long, val text: String)

object Lrc {
    // LRCLIB diisi publik: lirik jebakan raksasa tidak boleh membuat aplikasi macet.
    const val MAX_LINES = 2000
    const val MAX_TEXT = 500

    private const val INTRO = 0.08
    private const val OUTRO = 0.94
    private const val LINE_BREATH = 8
    private const val STANZA_GAP = 12

    private val STAMP = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val WORD_STAMP = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")
    private val OFFSET = Regex("""\[offset:\s*([+-]?\d{1,7})\s*]""", RegexOption.IGNORE_CASE)
    private val SPACES = Regex("\\s+")

    fun parse(src: String): List<LrcLine> {
        // Konvensi LRC: offset positif = lirik muncul lebih cepat.
        val offset = OFFSET.find(src)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        return src.lineSequence().flatMap { parseLine(it.trim(), offset) }.take(MAX_LINES).sortedBy { it.timeMs }.toList()
    }

    private fun parseLine(line: String, offset: Long): List<LrcLine> {
        val stamps = generateSequence(STAMP.matchAt(line, 0)) { STAMP.matchAt(line, it.range.last + 1) }.toList()
        if (stamps.isEmpty()) return emptyList()
        val text = line.substring(stamps.last().range.last + 1)
            .replace(WORD_STAMP, "").replace(SPACES, " ").trim().take(MAX_TEXT)
        return stamps.map { LrcLine((toMs(it) - offset).coerceAtLeast(0), text) }
    }

    fun plain(src: String): List<LrcLine> =
        if (src.isBlank()) emptyList() else src.trim().lineSequence().take(MAX_LINES)
            .map { LrcLine(-1, it.trim().take(MAX_TEXT)) }.toList()

    /**
     * Waktu kira-kira untuk lirik polos, dibagi menurut panjang teks, supaya baris aktif dan efeknya tetap ada.
     * ponytail: intro dan outro dianggap rata; waktu yang pas dibuat pengguna di SyncActivity.
     */
    fun estimate(plain: List<LrcLine>, durationMs: Long): List<LrcLine> {
        // Baris kosong = jeda antarbait: memakan waktu, tapi tidak ditampilkan.
        val weights = plain.map { if (it.text.isEmpty()) STANZA_GAP else it.text.length + LINE_BREATH }
        val total = weights.sum()
        if (durationMs <= 0 || total == 0) return emptyList()
        val start = durationMs * INTRO
        val perUnit = durationMs * (OUTRO - INTRO) / total
        return plain.zip(weights.runningFold(0, Int::plus))
            .filter { (line, _) -> line.text.isNotEmpty() }
            .map { (line, before) -> line.copy(timeMs = (start + before * perUnit).toLong()) }
    }

    /** Kebalikan [parse]. */
    fun format(lines: List<LrcLine>): String = lines.joinToString("\n") {
        "[%02d:%02d.%03d]%s".format(Locale.ROOT, it.timeMs / 60_000, it.timeMs / 1000 % 60, it.timeMs % 1000, it.text)
    }

    /** Indeks baris yang sedang dinyanyikan, -1 kalau belum masuk baris pertama. */
    fun activeIndex(lines: List<LrcLine>, posMs: Long): Int {
        var lo = 0
        var hi = lines.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].timeMs <= posMs) lo = mid + 1 else hi = mid
        }
        return lo - 1
    }

    private fun toMs(m: MatchResult): Long {
        val (min, sec, frac) = m.destructured
        val ms = if (frac.isEmpty()) 0 else frac.padEnd(3, '0').toLong()
        return min.toLong() * 60_000 + sec.toLong() * 1000 + ms
    }
}
