package com.momobook.data.sms

import android.content.Context
import android.telephony.TelephonyManager
import com.momobook.data.ParsedTxn
import com.momobook.data.Prefs
import java.util.Locale

/** Every provider spec, which countries are enabled, and how wallet keys map to providers. */
object Providers {
    @Volatile private var specs: List<ProviderSpec> = emptyList()
    private var byId: Map<String, ProviderSpec> = emptyMap()

    /** Country codes whose providers read SMS. Set from the user's settings. */
    @Volatile var enabled: Set<String> = emptySet()

    val all: List<ProviderSpec> get() = specs

    /** Supported countries, by name. */
    val countries: List<CountrySpec> get() = specs.map { it.country }.distinctBy { it.code }.sortedBy { it.name }

    /** Enabled providers, most specific first. */
    val active: List<ProviderSpec> get() = enabled.let { on -> specs.filter { it.country.code in on } }

    fun load(source: SpecSource, only: Set<String>? = null) {
        val loaded = SpecLoader.load(source, only)
        byId = loaded.associateBy { it.id }
        specs = loaded
    }

    @Synchronized
    fun init(context: Context) {
        if (specs.isEmpty()) load(AssetSource(context.assets))
        enabled = Prefs(context).countries ?: defaultCountries(context)
    }

    /** Until the user picks: the SIM's country, or Uganda (where the app started). */
    fun defaultCountries(context: Context): Set<String> = setOf(simCountry(context) ?: "UG")

    /** The SIM's (or network's) country, when it's supported. */
    fun simCountry(context: Context): String? {
        val tm = context.getSystemService(TelephonyManager::class.java)
        return listOfNotNull(tm?.simCountryIso, tm?.networkCountryIso).map { it.uppercase(Locale.ROOT) }
            .firstOrNull { code -> specs.any { it.country.code == code } }
    }

    fun byId(id: String): ProviderSpec? = byId[id]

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

    fun ofWallet(key: String): ProviderSpec? =
        specs.firstOrNull { it.walletPrefix.isNotEmpty() && (key == it.walletPrefix || key.startsWith(it.walletPrefix + ":")) }
            ?: specs.firstOrNull { it.walletPrefix.isEmpty() }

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
