package com.momobook.data.sms

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Reads amounts into minor units (×100) and dates into epoch millis. */
internal object Values {

    /** "1,234.56" → 123456. Null when [raw] holds no digits. */
    fun minor(raw: String, style: NumberStyle): Long? {
        val s = raw.replace(Regex("""[\s\u00A0\u202F']"""), "").trimStart('+')
        val neg = s.startsWith("-")
        val body = s.trimStart('-')
        if (body.none(Char::isDigit)) return null
        val sep = when (style) {
            NumberStyle.COMMA_DOT -> '.'
            NumberStyle.DOT_COMMA, NumberStyle.SPACE_COMMA -> ','
            NumberStyle.AUTO -> autoDecimal(body)
        }
        val cut = if (sep == null) -1 else body.lastIndexOf(sep)
        val int = (if (cut < 0) body else body.substring(0, cut)).filter(Char::isDigit).ifEmpty { "0" }
        val frac = if (cut < 0) "" else body.substring(cut + 1).filter(Char::isDigit)
        val v = BigDecimal(if (frac.isEmpty()) int else "$int.$frac").movePointRight(2).setScale(0, RoundingMode.HALF_UP)
        return v.toLong().let { if (neg) -it else it }
    }

    /** The decimal mark of [s], or null when every separator groups thousands. */
    private fun autoDecimal(s: String): Char? {
        val last = s.indexOfLast { it == '.' || it == ',' }
        if (last < 0) return null
        val c = s[last]
        val other = if (c == '.') ',' else '.'
        if (other in s) return c
        if (s.count { it == c } > 1) return null
        return if (s.length - last - 1 == 3) null else c
    }

    /** Parses [date] and [time] with the first of [formats] that reads the whole text. */
    fun epoch(date: String, time: String, formats: List<String>, locale: Locale, buddhistEra: Boolean): Long? {
        if (date.isBlank()) return null
        val text = (date.trim().replace(Regex("""(?<=\d)T(?=\d)"""), " ") + " " + time.trim())
            .replace(Regex("""(?i)\b([ap])\.?m\.?"""), "$1M")
            .replace(Regex("""\s+"""), " ").trim()
        for (f in formats) {
            val fmt = SimpleDateFormat(f, locale).apply { isLenient = false }
            val pos = ParsePosition(0)
            val d = runCatching { fmt.parse(text, pos) }.getOrNull() ?: continue
            if (pos.index != text.length) continue
            if (!buddhistEra) return d.time
            val c = Calendar.getInstance().apply { this.time = d }
            val y = c.get(Calendar.YEAR)
            // "09/03/69" is 2569 BE = 2026 CE; four-digit years arrive as 2569.
            c.set(Calendar.YEAR, if (y >= 2400) y - 543 else 2500 + y % 100 - 543)
            return c.timeInMillis
        }
        return null
    }
}
