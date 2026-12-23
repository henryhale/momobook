package com.momobook.data.sms

import android.content.Context
import android.telephony.TelephonyManager
import com.momobook.data.ParsedTxn
import com.momobook.data.Prefs
import java.util.Locale

/** Every provider spec, which countries are enabled, and how wallet keys map to providers. */
object Providers {
    private lateinit var source: SpecSource
    @Volatile private var specs: List<ProviderSpec> = emptyList()
    @Volatile private var byId: Map<String, ProviderSpec> = emptyMap()
    @Volatile private var loaded: Set<String> = emptySet()
    /** [active], with the [enabled] set it was made for. */
    @Volatile private var activeFor: Pair<Set<String>, List<ProviderSpec>>? = null

    /** Codes of every supported country, loaded or not. */
    @Volatile var supported: Set<String> = emptySet()
        private set

    /** Country codes whose providers read SMS. Set from the user's settings. */
    @Volatile var enabled: Set<String> = emptySet()

    /** The providers loaded so far, most specific first. Every provider after [loadAll]. */
    val all: List<ProviderSpec> get() = specs

    /** Enabled providers, most specific first. */
    val active: List<ProviderSpec>
        get() {
            val on = enabled
            activeFor?.let { (codes, list) -> if (codes == on) return list }
            need(on)
            return specs.filter { it.country.code in on }.also { activeFor = on to it }
        }

    /** Reads specs from [source]: the countries in [only] now (null: all), the others when they're first needed. */
    @Synchronized
    fun load(source: SpecSource, only: Set<String>? = null) {
        this.source = source
        supported = source.list(SpecLoader.ROOT).filter { '.' !in it }.map { it.uppercase(Locale.ROOT) }.toSet()
        specs = emptyList(); byId = emptyMap(); loaded = emptySet(); activeFor = null
        need(only?.map { it.uppercase(Locale.ROOT) }?.toSet() ?: supported)
    }

    /** Loads every country, for lists of what's supported. Slow: call it off the main thread. */
    fun loadAll() = need(supported)

    /** Loads the countries in [codes] that aren't yet. */
    private fun need(codes: Set<String>) {
        if (loaded.containsAll(codes)) return
        synchronized(this) {
            val missing = codes.filter { it in supported && it !in loaded }.toSet()
            if (missing.isEmpty()) return
            specs = (specs + SpecLoader.load(source, missing.map { it.lowercase(Locale.ROOT) }.toSet())).sortedWith(SpecLoader.ORDER)
            byId = specs.associateBy { it.id }
            loaded = loaded + missing
        }
    }

    /** The country in a provider id or wallet key ("ke.mpesa:2" → KE). Only Uganda's original wallet keys have none. */
    private fun countryOf(key: String): String =
        if (key.length > 2 && key[2] == '.') key.take(2).uppercase(Locale.ROOT) else "UG"

    @Synchronized
    fun init(context: Context) {
        if (supported.isEmpty()) load(AssetSource(context.assets), emptySet())
        enabled = Prefs(context).countries ?: defaultCountries(context)
    }

    /** Until the user picks: the SIM's country, or Uganda (where the app started). */
    fun defaultCountries(context: Context): Set<String> = setOf(simCountry(context) ?: "UG")

    /** The SIM's (or network's) country, when it's supported. */
    fun simCountry(context: Context): String? {
        val tm = context.getSystemService(TelephonyManager::class.java)
        return listOfNotNull(tm?.simCountryIso, tm?.networkCountryIso).map { it.uppercase(Locale.ROOT) }
            .firstOrNull { it in supported }
    }

    fun byId(id: String): ProviderSpec? {
        need(setOf(countryOf(id)))
        return byId[id]
    }

    // ---- Wallets ----------------------------------------------------------------------------------
    // Keys are "<walletPrefix>[:sim]" or "<walletPrefix>[:account]". Uganda keeps its original keys:
    // MTN is the bare SIM id, Airtel "airtel[:sim]", banks "<bank>[:account]".

    fun walletKey(p: ProviderSpec, simId: String?, account: String?): String = when (p.wallet) {
        WalletMode.SIM -> when {
            p.walletPrefix.isEmpty() -> simId.orEmpty()
            simId.isNullOrEmpty() -> p.walletPrefix
            else -> "${p.walletPrefix}:$simId"
        }
        WalletMode.ACCOUNT -> if (account.isNullOrEmpty()) p.walletPrefix else "${p.walletPrefix}:$account"
        WalletMode.SINGLE -> p.walletPrefix
    }

    /** The key a transaction gets when its SIM is unknown (pasted). */
    fun unknownWallet(t: ParsedTxn): String = byId(t.provider)?.let { walletKey(it, null, t.account) }.orEmpty()

    fun ofWallet(key: String): ProviderSpec? {
        need(setOf(countryOf(key)))
        return specs.firstOrNull { it.walletPrefix.isNotEmpty() && (key == it.walletPrefix || key.startsWith(it.walletPrefix + ":")) }
            ?: specs.firstOrNull { it.walletPrefix.isEmpty() }
    }

    /** SIM subscription id behind a wallet key; null for unknown SIMs and accounts. */
    fun simOfWallet(key: String): String? {
        val p = ofWallet(key) ?: return null
        if (p.wallet != WalletMode.SIM) return null
        return if (p.walletPrefix.isEmpty()) key.ifEmpty { null } else key.substringAfter(':', "").ifEmpty { null }
    }

    /** Account digits of an account wallet ("centenary:260" → "260"). */
    fun accountOfWallet(key: String): String? {
        val p = ofWallet(key) ?: return null
        return if (p.wallet == WalletMode.ACCOUNT) key.substringAfter(':', "").ifEmpty { null } else null
    }
}
