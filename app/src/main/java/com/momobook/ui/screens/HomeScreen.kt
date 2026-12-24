package com.momobook.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.momobook.data.Analytics
import com.momobook.data.Entry
import com.momobook.ui.components.*
import com.momobook.ui.theme.LocalMoneyColors
import com.momobook.ui.theme.Tabular

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    entries: List<Entry>,
    syncing: Boolean,
    hasPermission: Boolean,
    cards: List<WalletCard>,
    selectedWallet: String?,
    currency: String,
    onSelectCard: (WalletCard) -> Unit,
    onSync: () -> Unit,
    onOpen: (Entry) -> Unit,
    onSeeAll: () -> Unit,
    onInsights: () -> Unit,
    onPaste: () -> Unit,
) {
    val mc = LocalMoneyColors.current
    val monthStart = remember(entries) { Analytics.monthStart() }
    val month = remember(entries) { entries.filter { it.occurredAt >= monthStart } }
    val monthFees = month.sumOf { it.allFees }
    val topCats = remember(month) {
        Analytics.rank(month.filter { !it.isIn }, { it.category }, { it.outTotal }).take(4)
    }

    val latestCards by rememberUpdatedState(cards)
    fun isSelected(c: WalletCard) = c.wallet?.key == selectedWallet && (selectedWallet != null || c.currency == currency)
    // Not saveable: the view model owns the selection, a restored page could contradict it.
    val pager = remember { PagerState(cards.indexOfFirst(::isSelected).coerceAtLeast(0)) { latestCards.size } }
    // Swiping to a card filters the app to it.
    LaunchedEffect(pager.settledPage) {
        val c = cards.getOrNull(pager.settledPage)
        if (c != null && cards.size > 1 && !isSelected(c)) onSelectCard(c)
    }
    // A sync can add or remove cards: stay on the selected one, or the first when it's gone.
    LaunchedEffect(cards.map { it.wallet?.key to it.currency }) {
        val i = cards.indexOfFirst(::isSelected)
        if (i < 0 && cards.size > 1) onSelectCard(cards.first())
        if (pager.currentPage != i.coerceAtLeast(0)) pager.scrollToPage(i.coerceAtLeast(0))
    }

    PullToRefreshBox(isRefreshing = syncing, onRefresh = onSync, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    MomoLogo(size = 36.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("MomoBook", style = MaterialTheme.typography.titleLarge)
                        Text(
                            Fmt.month(System.currentTimeMillis()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalIconButton(onClick = onPaste) { Icon(Icons.Rounded.ContentPaste, "Add from SMS text") }
                    FilledTonalIconButton(onClick = onSync) { Icon(Icons.Rounded.Sync, "Sync SMS") }
                }
            }
            item { Box(Modifier.bleed(16.dp)) { WalletPager(cards, pager) } }
            if (!hasPermission) item {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer, onClick = onSync) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Sms, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Allow SMS access to import mobile money and bank SMS automatically",
                            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile(
                        "Fees this month", money(monthFees), Icons.Rounded.Percent, mc.fee, Modifier.weight(1f),
                        caption = "${month.count { it.allFees > 0 }} charged",
                    )
                    StatTile(
                        "Transactions", month.size.toString(), Icons.Rounded.Receipt, MaterialTheme.colorScheme.secondary,
                        Modifier.weight(1f), caption = "${month.count { it.isIn }} in · ${month.count { !it.isIn }} out",
                    )
                }
            }
            if (topCats.isNotEmpty()) item {
                SectionCard(
                    title = "Where your money went",
                    subtitle = "This month by category",
                    action = { TextButton(onClick = onInsights) { Text("Insights") } },
                ) {
                    RankedBarsByCategory(topCats)
                }
            }
            item {
                SectionCard(
                    title = "Recent activity",
                    action = { if (entries.isNotEmpty()) TextButton(onClick = onSeeAll) { Text("See all") } },
                ) {
                    if (entries.isEmpty()) {
                        EmptyState(
                            Icons.Rounded.Inbox, "No transactions yet",
                            "Pull down to scan your SMS inbox, or paste a mobile money or bank SMS.",
                        )
                    } else {
                        entries.take(8).forEach { EntryRow(it, onClick = { onOpen(it) }, showDate = true) }
                    }
                }
            }
        }
    }
}

/** Widens the content past the list's side padding, to the screen edges. */
private fun Modifier.bleed(side: Dp) = layout { m, c ->
    val extra = side.roundToPx() * 2
    val p = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
    layout(c.maxWidth, p.height) { p.place(-extra / 2, 0) }
}

@Composable
private fun RankedBarsByCategory(items: List<com.momobook.data.Ranked>) {
    // One bar list per category colour would be noisy; colour each row by its category instead.
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val max = items.maxOf { it.amount }.coerceAtLeast(1)
        items.forEach { r ->
            val style = CategoryStyles.of(r.name)
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryIcon(r.name, 36)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(r.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(money(r.amount), style = MaterialTheme.typography.bodyMedium.merge(Tabular), fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                        Box(Modifier.fillMaxWidth(r.amount.toFloat() / max).fillMaxHeight().clip(CircleShape).background(style.color))
                    }
                }
            }
        }
    }
}
