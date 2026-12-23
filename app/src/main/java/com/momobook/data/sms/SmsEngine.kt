package com.momobook.data.sms

import com.momobook.data.Direction
import com.momobook.data.FeeNotice
import com.momobook.data.Kind
import com.momobook.data.ParsedTxn
import java.util.Locale
import java.util.regex.Matcher

/** What a message turned out to be. */
sealed interface SmsRead {
    val provider: ProviderSpec
    val template: String

    class Txn(val txn: ParsedTxn, override val provider: ProviderSpec, override val template: String) : SmsRead
    /** Not a transaction, but states a fee that belongs to a later one (MTN "requested a withdrawal"). */
    class Fee(val notice: FeeNotice, override val provider: ProviderSpec, override val template: String) : SmsRead
}

/**
 * The one SMS parser. Everything provider-specific lives in the specs ([Providers]); this only applies them:
 *
 *  1. normalize the text
 *  2. route: a known sender gets only its own provider; a numeric sender only providers whose signature is
 *     in the body; pasted text every enabled provider (signature matches first)
 *  3. fee notices, then the country's and provider's ignore patterns
 *  4. the provider's templates in order, then its lenient fallback
 *  5. build the transaction: minor units, dates, direction, kind, party, synthetic ids
 */
object SmsEngine {
    /** Prefix of ids given to bare bank alerts that may repeat a confirmation SMS. */
    const val ALERT_PREFIX = "ALERT-"

    /** Sender used for text the user pasted. */
    const val PASTED = "Pasted"

    fun isPasted(address: String?) = address == null || address == PASTED

    /** Whether an SMS from [address] might be journaled (cheap: no templates are run). */
    fun accepts(address: String?, body: String): Boolean {
        if (isPasted(address)) return true
        val active = Providers.active
        return active.any { p -> p.senders.any { it.containsMatchIn(address!!) } } ||
            normalize(body).let { t -> active.any { p -> p.signatures.any { it.containsMatchIn(t) } } }
    }

    /** The transaction in this SMS, or null. */
    fun parse(address: String?, body: String): ParsedTxn? = (read(address, body) as? SmsRead.Txn)?.txn

    /**
     * Reads one SMS. [providerId] forces the provider (re-parsing stored history, whatever countries are
     * enabled now).
     */
    fun read(address: String?, body: String, providerId: String? = null): SmsRead? {
        val t = normalize(body)
        val forced = providerId?.let(Providers::byId)
        val candidates = forced?.let(::listOf) ?: route(address, t)
        if (candidates.isEmpty()) return null
        val withToken = candidates.filter { !it.requireCurrencyToken || hasToken(it, t) }

        for (p in withToken) readFee(p, t)?.let { return it }
        for (p in withToken) {
            if (p.ignore.any { it.containsMatchIn(t) }) continue
            readTemplates(p, t)?.let { return it }
        }
        // Lenient fallback last, so a specific template of any candidate wins.
        val fallbacks = withToken.filter { it.fallback && it.ignore.none { rx -> rx.containsMatchIn(t) } }
        val chosen = fallbacks.firstOrNull { it.fallbackHint?.containsMatchIn(t) == true }
            ?: fallbacks.firstOrNull { it.fallbackHint == null }
            ?: fallbacks.firstOrNull().takeIf { forced != null || !isPasted(address) }
        return chosen?.let { p -> Fallback.read(p, t)?.let { SmsRead.Txn(it, p, "fallback") } }
    }

    private fun route(address: String?, t: String): List<ProviderSpec> {
        val active = Providers.active
        val bySignature = active.filter { p -> p.signatures.any { it.containsMatchIn(t) } }
        if (isPasted(address)) return (bySignature + active).distinct()
        // Every provider using this sender, in priority order: the same sender can exist in two enabled countries.
        return active.filter { p -> p.senders.any { it.containsMatchIn(address!!) } }.ifEmpty { bySignature }
    }

    private fun hasToken(p: ProviderSpec, t: String) = p.currencyTokens.any { t.contains(it, ignoreCase = true) }

    internal fun normalize(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            when {
                c == '\u00A0' || c == '\u202F' || c == '\u2007' -> sb.append(' ')
                c == '\u200B' || c == '\u200C' || c == '\u200D' || c == '\u200E' || c == '\u200F' || c == '\uFEFF' -> Unit
                c in '\u0660'..'\u0669' -> sb.append('0' + (c - '\u0660')) // Arabic-Indic digits
                c in '\u06F0'..'\u06F9' -> sb.append('0' + (c - '\u06F0')) // Persian digits
                c == '\u066B' -> sb.append('.') // Arabic decimal separator
                c == '\u066C' -> sb.append(',') // Arabic thousands separator
                else -> sb.append(c)
            }
        }
        return sb.toString().trim()
    }

    private fun readFee(p: ProviderSpec, t: String): SmsRead? {
        for (tpl in p.templates) {
            if (tpl.role != Role.FEE_NOTICE) continue
            val m = tpl.pattern.matcher(t)
            if (!m.find()) continue
            val g = groups(m, tpl)
            val amount = g["amount"]?.let { Values.minor(it, p.numberStyle) } ?: continue
            val notice = FeeNotice(
                agent = clean(g["party"].orEmpty()),
                amount = amount,
                fee = fee(g, p),
                txnId = g["id"].orEmpty(),
            )
            return SmsRead.Fee(notice, p, tpl.name)
        }
        return null
    }

    private fun readTemplates(p: ProviderSpec, t: String): SmsRead? {
        for (tpl in p.templates) {
            if (tpl.role != Role.TXN) continue
            val m = tpl.pattern.matcher(t)
            if (!m.find()) continue
            build(p, tpl, groups(m, tpl))?.let { return SmsRead.Txn(it, p, tpl.name) }
        }
        return null
    }

    /** Named groups of a match (absent ones as ""), plus derived groups. */
    private fun groups(m: Matcher, tpl: TemplateSpec): Map<String, String> {
        val names = GROUP_NAME.findAll(tpl.pattern.pattern()).map { it.groupValues[1] }.toSet()
        val g = names.associateWith { m.group(it).orEmpty() }.toMutableMap()
        for (d in tpl.derive) g[d.name] = d.pattern.find(g[d.from].orEmpty())?.groupValues?.getOrNull(1).orEmpty()
        return g
    }

    private fun fee(g: Map<String, String>, p: ProviderSpec) =
        Patterns.FEE_GROUPS.sumOf { k -> g[k]?.takeIf { it.isNotBlank() }?.let { Values.minor(it, p.numberStyle) } ?: 0L }

    private fun build(p: ProviderSpec, tpl: TemplateSpec, g: Map<String, String>): ParsedTxn? {
        val amount = g["amount"]?.let { Values.minor(it, p.numberStyle) } ?: return null
        val direction = when (val d = tpl.direction) {
            is DirectionRule.Fixed -> d.direction
            is DirectionRule.FromGroup -> d.map[g[d.group].orEmpty().trim().lowercase(Locale.ROOT)] ?: d.otherwise
            null -> null
        } ?: return null
        var kind = tpl.kind[direction] ?: return null
        var party = strip(fill(tpl.party, g), tpl.partyStrip)
        var reason = fill(tpl.reason, g)
        var phone = fill(tpl.phone, g)
        var account = fill(tpl.account, g)

        for (rule in tpl.rules) {
            val ok = rule.whenAll.all { (key, rx) ->
                val v = when (key) {
                    "direction" -> direction.name
                    "kind" -> kind.name
                    else -> g[key].orEmpty()
                }
                rx.containsMatchIn(v)
            }
            if (!ok) continue
            rule.set.forEach { (field, value) ->
                when (field) {
                    "kind" -> kind = Kind.valueOf(value)
                    "party" -> party = clean(fill(value, g))
                    "reason" -> reason = fill(value, g)
                    "phone" -> phone = fill(value, g)
                    "account" -> account = fill(value, g)
                    else -> error("${p.path}: rule sets unknown field \"$field\"")
                }
            }
        }

        if (p.accountDigits != null) account = account.filter(Char::isDigit).takeLast(p.accountDigits)
        val balance = g["balance"]?.takeIf { it.isNotBlank() }?.let { Values.minor(it, p.numberStyle) }
        val formats = tpl.dateFormats ?: p.dateFormats
        val occurredAt = Values.epoch(g["date"].orEmpty(), g["time"].orEmpty(), formats, p.dateLocale, p.buddhistEra)
        val phoneOrNull = phone.trim().ifBlank { null }
        val id = g["id"]?.trim()?.ifBlank { null } ?: syntheticId(p, tpl, g, direction, amount, balance, account)

        return ParsedTxn(
            txnId = id,
            direction = direction,
            kind = kind,
            amount = amount,
            fee = fee(g, p),
            balance = balance,
            counterparty = clean(party).ifBlank { tpl.partyDefault[direction] ?: phoneOrNull ?: "Unknown" },
            phone = phoneOrNull,
            reason = clean(reason).trimEnd('.', ',').trim().ifBlank { null },
            occurredAt = occurredAt,
            provider = p.id,
            currency = p.currency,
            account = account.trim().ifBlank { null },
            alert = tpl.alert,
        )
    }

    /** An id that's stable across re-scans of the same SMS, for messages that carry none. */
    private fun syntheticId(
        p: ProviderSpec, tpl: TemplateSpec, g: Map<String, String>, d: Direction, amount: Long, balance: Long?, account: String,
    ): String {
        val fields = tpl.idFrom.ifEmpty { listOf("account", "date", "time", "direction", "amount", "balance") }
        val parts = fields.map { f ->
            when (f) {
                "direction" -> d.name
                "amount" -> amount.toString()
                "balance" -> balance?.toString().orEmpty()
                "account" -> account.filter(Char::isLetterOrDigit)
                else -> g[f].orEmpty().filter(Char::isLetterOrDigit)
            }
        }.filter { it.isNotEmpty() }
        val prefix = if (tpl.alert) ALERT_PREFIX.dropLast(1) else tpl.idPrefix ?: p.id.substringAfter('.').uppercase(Locale.ROOT)
        return (listOf(prefix) + parts).joinToString("-")
    }

    /** Replaces {group} references in [template] with group values. */
    private fun fill(template: String, g: Map<String, String>): String =
        REF.replace(template) { g[it.groupValues[1]].orEmpty() }

    /** Removes each pattern in turn, unless that would leave nothing. */
    private fun strip(s: String, patterns: List<Regex>): String =
        patterns.fold(clean(s)) { acc, rx -> clean(rx.replace(acc, "")).ifBlank { acc } }

    internal fun clean(s: String) = s.trim().trim(',', '.', ' ').replace(WS, " ")

    private val WS = Regex("""\s+""")
    private val REF = Regex("""\{([A-Za-z][A-Za-z0-9]*)\}""")
    private val GROUP_NAME = Regex("""\(\?<([A-Za-z][A-Za-z0-9]*)>""")
}
