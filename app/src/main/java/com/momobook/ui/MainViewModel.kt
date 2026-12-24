package com.momobook.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.momobook.data.Entry
import com.momobook.data.Ledger
import com.momobook.data.LockGrace
import com.momobook.data.Prefs
import com.momobook.data.sms.Providers
import com.momobook.data.sms.SmsEngine
import com.momobook.data.sms.WalletMode
import com.momobook.ui.components.Fmt
import com.momobook.data.ThemeMode
import com.momobook.data.SmsRef
import com.momobook.security.AppLock
import com.momobook.sms.SmsInbox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Wallet(val key: String, val label: String, val isBank: Boolean)

class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    val allEntries: StateFlow<List<Entry>> = Ledger.entries

    /** Selected wallet (SIM or account) or null for all wallets of [currency]. */
    private val _wallet = MutableStateFlow<String?>(null)
    val wallet: StateFlow<String?> = _wallet.asStateFlow()
    fun selectWallet(w: String?) { _wallet.value = w }

    /** Currencies in the journal, most used first. Totals never mix currencies. */
    val currencies: StateFlow<List<String>> = Ledger.entries.map { es ->
        es.groupingBy { it.currency }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.filter { it.isNotEmpty() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _allCurrency = MutableStateFlow<String?>(null)

    /** Shows all wallets in [currency]. */
    fun selectAll(currency: String) { _allCurrency.value = currency; _wallet.value = null }

    /** Currency on screen: the selected wallet's, else the chosen "All" currency, else the most used one. */
    val currency: StateFlow<String> = combine(Ledger.entries, _wallet, _allCurrency, currencies) { es, w, chosen, cs ->
        w?.let { k -> es.firstOrNull { it.wallet == k }?.currency }
            ?: chosen?.takeIf { it in cs }
            ?: cs.firstOrNull()
            ?: Providers.active.firstOrNull()?.currency
            ?: "UGX"
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "UGX")

    /** Entries for the selected wallet, or every wallet in the screen's currency. */
    val entries: StateFlow<List<Entry>> = combine(Ledger.entries, _wallet, currency) { es, w, cur ->
        if (w == null) es.filter { it.currency == cur || it.currency.isEmpty() } else es.filter { it.wallet == w }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Known wallets in a stable order: mobile money first, then bank accounts, each in spec order. Labelled
     * "MTN", or "MTN SIM 1", "MTN SIM 2" with two SIMs; bank accounts by their last digits ("Centenary ••260").
     * With wallets from several countries, each label ends with the country code.
     */
    val wallets: StateFlow<List<Wallet>> = Ledger.entries.map { es ->
        val keys = es.map { it.wallet }.filter { it.isNotEmpty() }.distinct()
        val bySpec = keys.mapNotNull { k -> Providers.ofWallet(k)?.let { it to k } }.groupBy({ it.first }, { it.second })
        // After ofWallet, which loads the countries these wallets are from.
        val order = Providers.all.withIndex().associate { it.value.id to it.index }
        val multiCountry = bySpec.keys.map { it.country.code }.distinct().size > 1
        bySpec.entries.sortedWith(compareBy({ it.key.isBank }, { order[it.key.id] ?: Int.MAX_VALUE })).flatMap { (spec, ks) ->
            val suffix = if (multiCountry) " (${spec.country.code})" else ""
            if (spec.wallet == WalletMode.ACCOUNT) {
                ks.sorted().map { k -> Wallet(k, (Providers.accountOfWallet(k)?.let { a -> "${spec.name} ••$a" } ?: spec.name) + suffix, spec.isBank) }
            } else {
                val sorted = ks.sortedBy { Providers.simOfWallet(it)?.toLongOrNull() ?: Long.MAX_VALUE }
                sorted.mapIndexed { i, k -> Wallet(k, spec.name + (if (sorted.size > 1) " SIM ${i + 1}" else "") + suffix, spec.isBank) }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val prefs = Prefs(app)

    /** Countries whose SMS are read. */
    private val _countries = MutableStateFlow(Providers.enabled)
    val countries: StateFlow<Set<String>> = _countries.asStateFlow()
    fun setCountries(codes: Set<String>) {
        if (codes.isEmpty()) return
        prefs.countries = codes
        Providers.enabled = codes
        _countries.value = codes
        _pickCountries.value = false
        sync(quiet = true)
    }

    /** New users choose their countries before anything is read. Null until the saved journal is loaded. */
    private val _pickCountries = MutableStateFlow<Boolean?>(null)
    val pickCountries: StateFlow<Boolean?> = _pickCountries.asStateFlow()

    fun repickCountries() { _pickCountries.value = true }

    /** Ticked when onboarding opens: the user's choice, else the SIM's country, or nothing when it isn't supported. */
    val initialCountries: Set<String> = prefs.countries ?: setOfNotNull(Providers.simCountry(app))

    private val _theme = MutableStateFlow(prefs.theme)
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()
    fun setTheme(m: ThemeMode) { prefs.theme = m; _theme.value = m }

    private val _hideOnLaunch = MutableStateFlow(prefs.hideBalancesOnLaunch)
    val hideOnLaunch: StateFlow<Boolean> = _hideOnLaunch.asStateFlow()
    fun setHideOnLaunch(v: Boolean) { prefs.hideBalancesOnLaunch = v; _hideOnLaunch.value = v }

    private val _appLock = MutableStateFlow(prefs.appLock)
    val appLock: StateFlow<Boolean> = _appLock.asStateFlow()
    fun setAppLock(v: Boolean) { prefs.appLock = v; _appLock.value = v; if (!v) AppLock.unlock() }

    private val _lockGrace = MutableStateFlow(prefs.lockGrace)
    val lockGrace: StateFlow<LockGrace> = _lockGrace.asStateFlow()
    fun setLockGrace(g: LockGrace) { prefs.lockGrace = g; _lockGrace.value = g }

    private val _allowScreenshots = MutableStateFlow(prefs.allowScreenshots)
    val allowScreenshots: StateFlow<Boolean> = _allowScreenshots.asStateFlow()
    fun setAllowScreenshots(v: Boolean) { prefs.allowScreenshots = v; _allowScreenshots.value = v }

    private val _balancesHidden = MutableStateFlow(prefs.hideBalancesOnLaunch)
    val balancesHidden: StateFlow<Boolean> = _balancesHidden.asStateFlow()
    fun toggleBalances() { _balancesHidden.value = !_balancesHidden.value }

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    /** Messages journaled so far and their total. Null while the inbox is being read, or when no sync is running. */
    private val _syncProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val syncProgress: StateFlow<Pair<Int, Int>?> = _syncProgress.asStateFlow()

    /** The saved journal was empty at launch and no inbox scan has finished since. With saved entries, syncs stay in the background. */
    private val _firstScan = MutableStateFlow(false)
    val firstScan: StateFlow<Boolean> = _firstScan.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events

    fun notify(message: String) { _events.tryEmit(message) }

    init {
        viewModelScope.launch {
            Ledger.reload()
            _firstScan.value = Ledger.entries.value.isEmpty()
            _pickCountries.value = prefs.countries == null && Ledger.entries.value.isEmpty()
        }
    }

    fun sync(quiet: Boolean = false) {
        viewModelScope.launch {
            // Nothing is read until the countries are chosen; choosing them syncs.
            if (_pickCountries.first { it != null } == true || _syncing.value) return@launch
            _syncing.value = true
            try {
                val msgs = withContext(Dispatchers.IO) { SmsInbox.scan(app) }
                val added = Ledger.ingest(msgs) { _syncProgress.value = it to msgs.size }
                if (!quiet || added > 0) {
                    _events.emit(if (added > 0) "$added new transaction${if (added == 1) "" else "s"} journaled" else "Journal is up to date")
                }
            } finally {
                if (SmsInbox.hasPermission(app)) _firstScan.value = false
                _syncing.value = false
                _syncProgress.value = null
            }
        }
    }

    /** Adds a message pasted by the user. Returns false when it isn't a recognised mobile money or bank SMS. */
    fun importPasted(text: String): Boolean {
        if (SmsEngine.parse(SmsEngine.PASTED, text) == null) return false
        viewModelScope.launch {
            val added = Ledger.ingest(listOf(SmsRef(null, null, "Pasted", text.trim(), System.currentTimeMillis())))
            _events.emit(if (added > 0) "Transaction added to journal" else "That transaction is already in your journal")
        }
        return true
    }

    fun setCategory(e: Entry, category: String) = viewModelScope.launch { Ledger.setCategory(e, category) }

    fun delete(e: Entry) = viewModelScope.launch {
        Ledger.delete(e)
        _events.emit("Entry removed")
    }

    fun exportCsv(onReady: (Intent) -> Unit) = viewModelScope.launch {
        val uri: Uri = withContext(Dispatchers.IO) {
            val dir = File(app.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "momo-journal.csv")
            val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            fun q(s: String?) = "\"" + (s ?: "").replace("\"", "\"\"") + "\""
            file.bufferedWriter().use { w ->
                val labels = wallets.value.associate { it.key to it.label }
                w.appendLine("Date,Wallet,Currency,Transaction ID,Type,Particulars,Category,Debit (out),Credit (in),Fee,Likely charge,Balance,Phone,Reason,SMS")
                entries.value.sortedBy { it.occurredAt }.forEach { e ->
                    w.appendLine(
                        listOf(
                            df.format(Date(e.occurredAt)), labels[e.wallet] ?: "", e.currency, e.txnId, e.direction.name, q(e.displayName), q(e.category),
                            if (e.isIn) "" else Fmt.plain(e.amount), if (e.isIn) Fmt.plain(e.amount) else "",
                            Fmt.plain(e.fee), Fmt.plain(e.likelyCharge), e.balance?.let(Fmt::plain) ?: "", e.phone ?: "", q(e.reason), q(e.smsBody),
                        ).joinToString(",")
                    )
                }
            }
            FileProvider.getUriForFile(app, "${app.packageName}.files", file)
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "MoMo journal")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        onReady(Intent.createChooser(send, "Export journal"))
    }
}
