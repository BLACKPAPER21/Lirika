package id.lirika.lyrics

/** [timeMs] = -1 berarti lirik polos tanpa waktu. */
data class LrcLine(val timeMs: Long, val text: String)

object Lrc {
    // LRCLIB diisi publik: lirik jebakan raksasa tidak boleh membuat aplikasi macet.
    const val MAX_LINES = 2000
    const val MAX_TEXT = 500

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
