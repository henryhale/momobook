package com.momobook.data.sms

import com.momobook.data.Direction
import com.momobook.data.Kind
import com.momobook.data.ParsedTxn
import java.util.Locale

/**
 * Lenient reader for providers that opt in with `"fallback": true`. It only accepts a message that has an
 * amount after a currency token, a transaction id of 6+ digits and a verb that gives the direction; it
 * never guesses a direction.
 */
internal object Fallback {
    private val OPTS = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    private val ID = Regex("""(?:Transaction\s+ID|TxnID|Trans\s+ID|TID|\bID)\s*:?\s*(\d{6,})""", OPTS)
    private val PARTY = Regex("""\b(?:to|from)\s+([A-Za-z][A-Za-z0-9 &.'\-]{1,48}?)(?:\s*,|\s+on\s|\s+\(|\s+\d|\.\s)""", OPTS)
    private val PHONE = Regex("""(?<![\d+])(\+?\d{10,13})(?!\d)""")

    fun read(p: ProviderSpec, t: String): ParsedTxn? {
        val patterns = Patterns(p.numberStyle, p.currencyTokens, emptyMap())
        val num = patterns.number()
        val cur = patterns.expand("{ocur}")
        val id = ID.find(t)?.groupValues?.get(1) ?: return null
        val amount = Regex(patterns.expand("{cur}") + "($num)", OPTS).find(t)?.groupValues?.get(1)
            ?.let { Values.minor(it, p.numberStyle) } ?: return null
        if (amount <= 0) return null
        val lower = t.lowercase(Locale.ROOT)
        val kind = when {
            "received" in lower || "deposited" in lower || "credited" in lower -> Kind.RECEIVED
            "withdrawn" in lower -> Kind.WITHDRAW
            "sent" in lower || "transferred" in lower -> Kind.SENT
            "paid" in lower || "deducted" in lower || "debited" in lower || "collected" in lower -> Kind.PAYMENT
            else -> return null
        }
        val fee = Regex("""fee(?:\s+of)?\s*(?:is)?:?\s*$cur($num)""", OPTS).find(t)?.groupValues?.get(1)
        val bal = Regex("""(?:balance|\bbal\b)(?:\s+is)?(?:\s+now)?:?\s*$cur($num)""", OPTS).find(t)?.groupValues?.get(1)
        val phone = PHONE.find(t)?.groupValues?.get(1)
        return ParsedTxn(
            txnId = id,
            direction = if (kind == Kind.RECEIVED) Direction.CR else Direction.DR,
            kind = kind,
            amount = amount,
            fee = fee?.let { Values.minor(it, p.numberStyle) } ?: 0,
            balance = bal?.let { Values.minor(it, p.numberStyle) },
            counterparty = SmsEngine.clean(PARTY.find(t)?.groupValues?.get(1) ?: "").ifBlank { phone ?: "Unknown" },
            phone = phone,
            reason = null,
            occurredAt = null,
            provider = p.id,
            currency = p.currency,
        )
    }
}
