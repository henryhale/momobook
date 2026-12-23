package com.momobook.data.sms

/**
 * Expands the placeholders used in template patterns into plain regex.
 *
 *  - `{cur}` one or more currency tokens, `{ocur}` zero or more.
 *  - `{name}` a named group with the default regex for that name (see [defaultFor]).
 *  - `{name:regex}` a named group with a custom regex (it may contain placeholders and `{n,m}` quantifiers).
 *
 * A `{` that isn't followed by a letter (e.g. `\d{3}`) is left alone, as is `\{`.
 */
internal class Patterns(
    private val numberStyle: NumberStyle,
    currencyTokens: List<String>,
    private val groupPatterns: Map<String, String>,
) {
    private val token = currencyTokens.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }

    fun expand(src: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < src.length) {
            val c = src[i]
            if (c == '\\' && i + 1 < src.length) {
                out.append(c).append(src[i + 1]); i += 2; continue
            }
            if (c == '{' && i + 1 < src.length && src[i + 1].isLetter()) {
                var j = i + 1
                while (j < src.length && src[j].isLetterOrDigit()) j++
                if (j < src.length && (src[j] == '}' || src[j] == ':')) {
                    val name = src.substring(i + 1, j)
                    if (src[j] == '}') {
                        out.append(builtin(name)); i = j + 1; continue
                    }
                    val end = closingBrace(src, j + 1)
                    out.append("(?<").append(name).append('>').append(expand(src.substring(j + 1, end))).append(')')
                    i = end + 1; continue
                }
            }
            out.append(c); i++
        }
        return out.toString()
    }

    private fun closingBrace(s: String, from: Int): Int {
        var depth = 0
        var k = from
        while (k < s.length) {
            when (s[k]) {
                '\\' -> k++
                '{' -> depth++
                '}' -> if (depth == 0) return k else depth--
            }
            k++
        }
        error("unclosed placeholder in: $s")
    }

    private fun builtin(name: String): String = when (name) {
        "cur" -> "(?:(?:$token)\\s*)+"
        "ocur" -> "(?:(?:$token)\\s*)*"
        else -> "(?<$name>${groupPatterns[name] ?: defaultFor(name)})"
    }

    private fun defaultFor(name: String): String = when (name) {
        in MONEY_GROUPS -> number()
        "balance" -> "-?" + number()
        "party" -> ".+?"
        "reason" -> ".*?"
        "phone" -> """\+?\d{9,13}"""
        "id" -> "[A-Za-z0-9]+"
        "account" -> """[\dXx*#.-]*\d"""
        "date" -> """\d{4}-\d{2}-\d{2}|\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}"""
        "time" -> """\d{1,2}:\d{2}(?::\d{2})?(?:\s*[AaPp]\.?[Mm]\.?)?"""
        "sign" -> "[-+]?"
        else -> ".+?"
    }

    fun number(): String = when (numberStyle) {
        NumberStyle.COMMA_DOT -> """\d[\d,]*(?:\.\d+)?"""
        NumberStyle.DOT_COMMA -> """\d[\d.]*(?:,\d+)?"""
        NumberStyle.SPACE_COMMA -> """\d{1,3}(?:[ \u00A0\u202F]\d{3})*(?:,\d+)?"""
        NumberStyle.AUTO -> """\d[\d.,]*\d|\d"""
    }

    companion object {
        /** Groups read as money. Every fee-like group is added to the fee. */
        val FEE_GROUPS = listOf("fee", "fee2", "tax", "levy", "vat", "charge")
        val MONEY_GROUPS = setOf("amount") + FEE_GROUPS
    }
}
