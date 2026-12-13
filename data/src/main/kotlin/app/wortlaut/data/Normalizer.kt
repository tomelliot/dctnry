package app.wortlaut.data

import java.text.Normalizer as JNormalizer

/**
 * Search-key normalisation. Must stay byte-for-byte equivalent to
 * tools/build-dict normalize.py; both are tested against shared/normalize_vectors.json.
 * See docs/CONTRACTS.md §1.
 */
object Normalizer {
    private val ARTICLES = hashSetOf(
        "der", "die", "das", "den", "dem", "des",
        "ein", "eine", "einen", "einem", "einer", "eines",
        "the", "a", "an", "to",
    )

    fun normalize(input: String): String {
        var ascii = true
        for (c in input) if (c.code >= 0x80) { ascii = false; break }
        val s = if (ascii) input else JNormalizer.normalize(input, JNormalizer.Form.NFD)

        val out = StringBuilder(s.length)
        var tokens = 0          // completed tokens
        var tokenStart = 0      // index in `out` where the current token starts
        var firstEnd = -1       // end index of the first token
        for (c in s) {
            when {
                c in 'a'..'z' || c in '0'..'9' -> out.append(c)
                c in 'A'..'Z' -> out.append(c + 32)
                c.code < 0x80 && !isSeparator(c) -> {}
                isSeparator(c) -> if (out.length > tokenStart) {
                    if (tokens == 0) firstEnd = out.length
                    tokens++
                    tokenStart = out.length
                }
                else -> when (c) {
                    'ß', 'ẞ' -> out.append("ss")
                    'æ', 'Æ' -> out.append("ae")
                    'œ', 'Œ' -> out.append("oe")
                    'ø', 'Ø' -> out.append('o')
                    'ł', 'Ł' -> out.append('l')
                    'đ', 'Đ', 'ð', 'Ð' -> out.append('d')
                    'þ', 'Þ' -> out.append("th")
                    'ı' -> out.append('i')
                    else -> {}
                }
            }
        }
        if (out.length > tokenStart) {
            if (tokens == 0) firstEnd = out.length
            tokens++
        }
        if (tokens >= 2 && firstEnd <= 5 && ARTICLES.contains(out.substring(0, firstEnd))) {
            out.delete(0, firstEnd)
        }
        return out.toString()
    }

    /** Build-side variant (ä→ae …); here only so the shared vectors exercise both implementations. */
    fun umlautVariant(input: String): String {
        val s = JNormalizer.normalize(input, JNormalizer.Form.NFC)
        val sb = StringBuilder(s.length + 4)
        for (c in s) when (c) {
            'ä', 'Ä' -> sb.append("ae")
            'ö', 'Ö' -> sb.append("oe")
            'ü', 'Ü' -> sb.append("ue")
            else -> sb.append(c)
        }
        return normalize(sb.toString())
    }

    private fun isSeparator(c: Char): Boolean = when (c.code) {
        0x2D, 0x2F, 0x5F, 0x2B -> true                         // - / _ +
        in 0x09..0x0D, in 0x1C..0x20, 0x85, 0xA0 -> true
        0x1680, in 0x2000..0x200A, 0x2028, 0x2029, 0x202F, 0x205F, 0x3000 -> true
        in 0x2010..0x2015 -> true                              // hyphens and dashes
        else -> false
    }
}
