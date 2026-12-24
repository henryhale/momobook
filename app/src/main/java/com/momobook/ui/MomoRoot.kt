package com.momobook.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momobook.data.Analytics
import com.momobook.data.Entry
import com.momobook.security.AppLock
import com.momobook.security.findFragmentActivity
import com.momobook.sms.SmsInbox
import com.momobook.data.sms.Providers
import com.momobook.ui.components.BalancePrivacy
import com.momobook.ui.components.LocalCurrency
import com.momobook.ui.components.LocalBalancePrivacy
import com.momobook.ui.components.LocalWalletLabels
import com.momobook.ui.components.walletCards
import com.momobook.ui.screens.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val iconSel: androidx.compose.ui.graphics.vector.ImageVector) {
    HOME("Home", Icons.Outlined.Home, Icons.Rounded.Home),
    JOURNAL("Journal", Icons.Outlined.Receipt, Icons.Rounded.Receipt),
    CALENDAR("Calendar", Icons.Outlined.CalendarMonth, Icons.Rounded.CalendarMonth),
    INSIGHTS("Insights", Icons.Outlined.Insights, Icons.Rounded.Insights),
    SETTINGS("Settings", Icons.Outlined.Settings, Icons.Rounded.Settings),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MomoRoot(vm: MainViewModel = viewModel()) {
    val ctx = LocalContext.current
    val entries by vm.entries.collectAsStateWithLifecycle()
    val allEntries by vm.allEntries.collectAsStateWithLifecycle()
    val wallets by vm.wallets.collectAsStateWithLifecycle()
    val wallet by vm.wallet.collectAsStateWithLifecycle()
    val walletLabels = remember(wallets) { wallets.associate { it.key to it.label } }
    val balancesHidden by vm.balancesHidden.collectAsStateWithLifecycle()
    val themeMode by vm.theme.collectAsStateWithLifecycle()
    val hideOnLaunch by vm.hideOnLaunch.collectAsStateWithLifecycle()
    val appLock by vm.appLock.collectAsStateWithLifecycle()
    val lockGrace by vm.lockGrace.collectAsStateWithLifecycle()
    val allowScreenshots by vm.allowScreenshots.collectAsStateWithLifecycle()
    val pickCountries by vm.pickCountries.collectAsStateWithLifecycle()
    val syncing by vm.syncing.collectAsStateWithLifecycle()
    val firstScan by vm.firstScan.collectAsStateWithLifecycle()
    val syncProgress by vm.syncProgress.collectAsStateWithLifecycle()
    val currency by vm.currency.collectAsStateWithLifecycle()
    val currencies by vm.currencies.collectAsStateWithLifecycle()
    val countries by vm.countries.collectAsStateWithLifecycle()

    var hasPerm by remember { mutableStateOf(SmsInbox.hasPermission(ctx)) }
    var smsBlocked by rememberSaveable { mutableStateOf(false) }
    var skippedOnboarding by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var selected by remember { mutableStateOf<Entry?>(null) }
    var showPaste by rememberSaveable { mutableStateOf(false) }
    var calendarMonth by rememberSaveable { mutableStateOf(0) }
    // Listing every country means loading them all, so only where they can be picked. Until then, the enabled ones.
    val listCountries = pickCountries == true || tab == Tab.SETTINGS
    val countryOptions by produceState(remember { countryOptions(Providers.active) }, listCountries) {
        if (listCountries) value = withContext(Dispatchers.IO) { Providers.loadAll(); countryOptions(Providers.all) }
    }
    var openDay by rememberSaveable { mutableStateOf<Long?>(null) }
    androidx.activity.compose.BackHandler(enabled = openDay != null && tab == Tab.CALENDAR) { openDay = null }
    val snackbar = remember { SnackbarHostState() }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        hasPerm = res[Manifest.permission.READ_SMS] == true
        // After a refusal Android stops showing the prompt once it no longer wants a rationale.
        smsBlocked = !hasPerm && ctx.findFragmentActivity()?.shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS) == false
        if (hasPerm) vm.sync()
    }
    val requestPerm = {
        if (smsBlocked) ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)))
        else permLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
    }

    // Re-scan quietly whenever the app comes to the foreground.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasPerm = SmsInbox.hasPermission(ctx)
        if (hasPerm) vm.sync(quiet = true)
    }
    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }

    // Keep the open detail sheet in sync with edits (e.g. category change).
    LaunchedEffect(allEntries) { selected = selected?.let { s -> allEntries.firstOrNull { it.id == s.id } } }

    if (pickCountries == null) return // The saved journal is still loading.
    val step = when {
        pickCountries == true -> OnboardingStep.COUNTRIES
        allEntries.isNotEmpty() -> null
        !hasPerm && !skippedOnboarding -> OnboardingStep.SMS
        hasPerm && syncing && firstScan -> OnboardingStep.SYNC
        else -> null
    }
    if (step != null) {
        OnboardingScreen(
            step, countryOptions, vm.initialCountries, smsBlocked, progress = { syncProgress },
            onCountries = vm::setCountries, onBack = vm::repickCountries, onGrant = requestPerm,
            onPaste = { skippedOnboarding = true; showPaste = true },
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { if (tab == t) openDay = null; tab = t },
                        icon = { Icon(if (tab == t) t.iconSel else t.icon, null) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).consumeWindowInsets(pad)) {
            // Home has its own wallet cards.
            if ((wallets.size > 1 || currencies.size > 1) && tab != Tab.SETTINGS && tab != Tab.HOME) {
                WalletSwitcher(wallets, wallet, currencies, currency, vm::selectWallet, vm::selectAll)
            }
            CompositionLocalProvider(
                LocalCurrency provides currency,
                LocalWalletLabels provides if (wallet == null && wallets.size > 1) walletLabels else emptyMap(),
                LocalBalancePrivacy provides BalancePrivacy(balancesHidden, vm::toggleBalances),
            ) {
            AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tab") { t ->
                when (t) {
                    Tab.HOME -> HomeScreen(
                        entries = entries, syncing = syncing, hasPermission = hasPerm,
                        cards = remember(allEntries, wallets, currencies, currency) {
                            walletCards(allEntries, wallets, currencies, currency, Analytics.monthStart())
                        },
                        selectedWallet = wallet, currency = currency,
                        onSelectCard = { c -> c.wallet?.let { vm.selectWallet(it.key) } ?: vm.selectAll(c.currency) },
                        onSync = { if (hasPerm) vm.sync() else requestPerm() },
                        onOpen = { selected = it }, onSeeAll = { tab = Tab.JOURNAL },
                        onInsights = { tab = Tab.INSIGHTS }, onPaste = { showPaste = true },
                    )
                    Tab.JOURNAL -> JournalScreen(
                        entries = entries, syncing = syncing,
                        onSync = { if (hasPerm) vm.sync() else requestPerm() },
                        onOpen = { selected = it }, onPaste = { showPaste = true },
                        onExport = { vm.exportCsv { ctx.startActivity(it) } },
                    )
                    Tab.CALENDAR -> openDay?.let { d ->
                        DayScreen(
                            day = d, entries = entries,
                            onBack = { openDay = null },
                            onDay = { openDay = it },
                            onOpen = { selected = it },
                        )
                    } ?: CalendarScreen(
                        entries = entries, monthOffset = calendarMonth,
                        onMonthOffset = { calendarMonth = it },
                        onOpenDay = { openDay = it },
                    )
                    Tab.INSIGHTS -> InsightsScreen(entries = entries, onOpen = { selected = it })
                    Tab.SETTINGS -> SettingsScreen(
                        theme = themeMode, onTheme = vm::setTheme,
                        hideOnLaunch = hideOnLaunch, onHideOnLaunch = vm::setHideOnLaunch,
                        appLock = appLock,
                        onAppLock = { on ->
                            val activity = ctx.findFragmentActivity()
                            // Only turn the lock on after a successful unlock, so nobody locks themselves out.
                            if (!on) vm.setAppLock(false)
                            else if (activity != null) AppLock.authenticate(activity, "Turn on app lock") { r ->
                                when (r) {
                                    AppLock.Result.Success -> vm.setAppLock(true)
                                    AppLock.Result.Cancelled -> Unit
                                    is AppLock.Result.Error -> vm.notify(r.message)
                                }
                            }
                        },
                        lockGrace = lockGrace, onLockGrace = vm::setLockGrace,
                        allowScreenshots = allowScreenshots, onAllowScreenshots = vm::setAllowScreenshots,
                        countries = countryOptions,
                        enabledCountries = countries, onCountries = vm::setCountries,
                        entryCount = allEntries.size, walletCount = wallets.size, syncing = syncing,
                        onSync = { if (hasPerm) vm.sync() else requestPerm() },
                        onPaste = { showPaste = true },
                        onExport = { vm.exportCsv { ctx.startActivity(it) } },
                    )
                }
            }
            }
        }
    }

    selected?.let { e ->
        EntryDetailSheet(
            entry = e,
            walletLabel = walletLabels[e.wallet],
            onDismiss = { selected = null },
            onCategory = { vm.setCategory(e, it) },
            onDelete = { vm.delete(e); selected = null },
        )
    }
    if (showPaste) PasteSmsDialog(onDismiss = { showPaste = false }, onSubmit = vm::importPasted)
}


/** "All wallets" (one chip per currency when there are several), then each wallet. */
@Composable
private fun WalletSwitcher(
    wallets: List<Wallet>, selected: String?, currencies: List<String>, currency: String,
    onSelect: (String?) -> Unit, onAll: (String) -> Unit,
) {
    val cs = currencies.ifEmpty { listOf(currency) }
    val index = if (selected == null) cs.indexOf(currency) else cs.size + wallets.indexOfFirst { it.key == selected }
    // Opens with the selected chip in view, and the one before it so earlier chips aren't missed.
    val list = rememberLazyListState((index - 1).coerceAtLeast(0))
    Box {
        LazyRow(
            Modifier.fillMaxWidth(), list,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(cs) { c ->
                FilterChip(
                    selected = selected == null && c == currency, onClick = { onAll(c) },
                    label = { Text(if (currencies.size > 1) "All $c" else "All wallets") },
                    leadingIcon = { Icon(Icons.Rounded.AccountBalanceWallet, null, Modifier.size(16.dp)) },
                    shape = RoundedCornerShape(12.dp),
                )
            }
            items(wallets) { w ->
                FilterChip(
                    selected = selected == w.key, onClick = { onSelect(w.key) },
                    label = { Text(w.label) },
                    leadingIcon = { Icon(if (w.isBank) Icons.Rounded.AccountBalance else Icons.Rounded.SimCard, null, Modifier.size(16.dp)) },
                    shape = RoundedCornerShape(12.dp),
                )
            }
        }
        if (list.canScrollBackward) MoreChips(list, forward = false)
        if (list.canScrollForward) MoreChips(list, forward = true)
    }
}

/** An arrow over a fading edge: there are more chips this way. */
@Composable
private fun BoxScope.MoreChips(list: LazyListState, forward: Boolean) {
    val scope = rememberCoroutineScope()
    val bg = MaterialTheme.colorScheme.background
    val fade = listOf(bg.copy(alpha = 0f), bg, bg)
    Box(Modifier.align(if (forward) Alignment.CenterEnd else Alignment.CenterStart).background(Brush.horizontalGradient(if (forward) fade else fade.reversed()))) {
        IconButton(onClick = {
            scope.launch { list.animateScrollBy(list.layoutInfo.viewportSize.width * if (forward) .7f else -.7f) }
        }) {
            Icon(
                if (forward) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft,
                if (forward) "More wallets" else "Previous wallets",
            )
        }
    }
}
