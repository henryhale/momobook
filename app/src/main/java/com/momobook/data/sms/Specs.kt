package com.momobook.data.sms

import com.momobook.data.Direction
import com.momobook.data.Kind
import java.util.Locale
import java.util.regex.Pattern

/*
 * The data model behind assets/providers/<country>/<provider>.json. Each provider is described entirely by data:
 * who sends its SMS, the templates that read them and real samples that double as tests. See
 * assets/providers/README.md for the file format.
 */

enum class ProviderType { MOBILE_MONEY, BANK, WALLET }

/** How a provider's transactions are split into wallets. */
enum class WalletMode {
    /** One wallet per SIM (mobile money). */
    SIM,
    /** One wallet per bank account named in the SMS, whichever SIM it arrives on. */
    ACCOUNT,
    /** A single wallet. */
    SINGLE,
}

/** How amounts are written: which character groups thousands and which marks decimals. */
enum class NumberStyle(val key: String) {
    COMMA_DOT("1,234.56"),
    DOT_COMMA("1.234,56"),
    SPACE_COMMA("1 234,56"),
    /** Decides per amount: the last separator is the decimal mark unless three digits follow it once. */
    AUTO("auto");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: error("unknown numberFormat \"$key\"")
    }
}

/** Defaults shared by every provider of one country (`_country.json`). */
class CountrySpec(
    val code: String,
    val name: String,
    val currency: String,
    val currencyTokens: List<String>,
    val numberStyle: NumberStyle,
    val dateLocale: Locale,
    val dateFormats: List<String>,
    val buddhistEra: Boolean,
    val groupPatterns: Map<String, String>,
    val ignore: List<Regex>,
    /** Extra category keywords for this country, checked before the built-in rules. */
    val categories: List<Pair<Regex, String>>,
)

class ProviderSpec(
    /** "<country>.<name>", e.g. "ke.mpesa". Stored with every journal entry. */
    val id: String,
    val name: String,
    val country: CountrySpec,
    val type: ProviderType,
    val wallet: WalletMode,
    /** Start of this provider's wallet keys. Defaults to [id]; Uganda keeps the keys it had before. */
    val walletPrefix: String,
    /** Lower is tried first when several providers could read a message. */
    val priority: Int,
    val currency: String,
    val currencyTokens: List<String>,
    /** SMS sender addresses this provider uses. A known sender only gets this provider's templates. */
    val senders: List<Regex>,
    /** Text that identifies this provider in the body, for numeric senders and pasted messages. */
    val signatures: List<Regex>,
    val ignore: List<Regex>,
    val numberStyle: NumberStyle,
    val dateFormats: List<String>,
    val dateLocale: Locale,
    val buddhistEra: Boolean,
    /** Skip messages that don't mention one of [currencyTokens]. */
    val requireCurrencyToken: Boolean,
    /** Keep only the last N digits of account numbers, so masked and full numbers give one wallet. */
    val accountDigits: Int?,
    /** Try the lenient catch-all reader (id + amount + verb) when no template matches. */
    val fallback: Boolean,
    /** For pasted text, this provider's fallback is chosen only if the body matches this. */
    val fallbackHint: Regex?,
    /** Built from few or reconstructed samples: may miss real messages. */
    val experimental: Boolean,
    val templates: List<TemplateSpec>,
    val samples: List<SampleSpec>,
    /** Where the spec was loaded from, for error messages. */
    val path: String,
) {
    val isBank: Boolean get() = type == ProviderType.BANK
    override fun toString() = id
}

enum class Role { TXN, FEE_NOTICE }

/** A value that is either fixed or depends on the transaction's direction. */
class ByDirection<T>(private val cr: T?, private val dr: T?) {
    operator fun get(d: Direction): T? = if (d == Direction.CR) cr else dr
}

/** Where a template's direction comes from. */
sealed interface DirectionRule {
    class Fixed(val direction: Direction) : DirectionRule
    /** Looked up from a group's value ("-" → DR); [otherwise] when nothing matches. */
    class FromGroup(val group: String, val map: Map<String, Direction>, val otherwise: Direction?) : DirectionRule
}

/** Copies part of one group into a new group: [pattern]'s first capture of [from] becomes [name]. */
class Derive(val from: String, val pattern: Regex, val name: String)

/**
 * When every condition in [whenAll] matches (group value, or "direction"/"kind"), each field in [set] is
 * overwritten. Rules run in order, so later rules win. Values may use {group} references.
 */
class Rule(val whenAll: Map<String, Regex>, val set: Map<String, String>)

class TemplateSpec(
    val name: String,
    val role: Role,
    val pattern: Pattern,
    val source: String,
    val direction: DirectionRule?,
    val kind: ByDirection<Kind>,
    val party: String,
    val partyDefault: ByDirection<String>,
    val partyStrip: List<Regex>,
    val reason: String,
    val phone: String,
    val account: String,
    val idPrefix: String?,
    /** Fields that build an id when the SMS has none (group names, or "direction"). */
    val idFrom: List<String>,
    val alert: Boolean,
    val dateFormats: List<String>?,
    val derive: List<Derive>,
    val rules: List<Rule>,
)

/** A real SMS with the result it must give. Every sample is run by ProviderSpecTest. */
class SampleSpec(
    val text: String,
    val sender: String?,
    val source: String?,
    /** Expected fields; null means the message must NOT be journaled. Kept raw for the test. */
    val expect: Map<String, Any?>?,
    /** Other senders that must give exactly the same result (e.g. "Pasted", a numeric short code). */
    val same: List<String>,
    /** Senders that must not get a result for this text. */
    val notFrom: List<String>,
)
