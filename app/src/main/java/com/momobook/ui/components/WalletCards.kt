package com.momobook.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.momobook.data.Analytics
import com.momobook.data.Entry
import com.momobook.ui.Wallet
import com.momobook.ui.charts.TrendLine
import com.momobook.ui.theme.Brand
import com.momobook.ui.theme.Tabular

/** One balance card: a wallet, or every wallet in [currency] when [wallet] is null. */
data class WalletCard(
    val wallet: Wallet?,
    val currency: String,
    val walletCount: Int,
    /** Null when no SMS has reported a balance. */
    val balance: Long?,
    val asOf: Long?,
    val spark: List<Pair<Long, Long>>,
    val monthIn: Long,
    val monthOut: Long,
)

/** For each currency, an "All wallets" card then its wallets. A lone wallet gets a single card of its own. */
fun walletCards(entries: List<Entry>, wallets: List<Wallet>, currencies: List<String>, fallbackCurrency: String, monthStart: Long): List<WalletCard> {
    val byWallet = entries.groupBy { it.wallet }
    fun card(w: Wallet?, currency: String, count: Int, es: List<Entry>): WalletCard {
        val latest = Analytics.latestBalances(es).values
        val month = es.filter { it.occurredAt >= monthStart }
        return WalletCard(
            w, currency, count,
            balance = if (latest.isEmpty()) null else latest.sumOf { it.balance!! },
            asOf = latest.maxOfOrNull { it.occurredAt },
            spark = Analytics.combinedBalance(es).takeLast(30),
            monthIn = month.sumOf { it.inTotal }, monthOut = month.sumOf { it.outTotal },
        )
    }
    val cs = currencies.ifEmpty { listOf(fallbackCurrency) }
    val byCurrency = wallets.groupBy { w -> byWallet[w.key]?.firstOrNull()?.currency?.ifEmpty { null } ?: cs.first() }
    return cs.flatMap { c ->
        val own = byCurrency[c].orEmpty().map { card(it, c, 1, byWallet[it.key].orEmpty()) }
        if (wallets.size == 1 && cs.size == 1) own
        else listOf(card(null, c, own.size, entries.filter { it.currency == c || it.currency.isEmpty() })) + own
    }
}

/** Swipeable balance cards. The neighbours peek in at the edges and the dots show how many there are. */
@Composable
fun WalletPager(cards: List<WalletCard>, state: PagerState) {
    val many = cards.size > 1
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state,
            contentPadding = PaddingValues(horizontal = if (many) 28.dp else 16.dp),
            pageSpacing = 12.dp,
        ) { i -> cards.getOrNull(i)?.let { BalanceCard(it, reserveSpark = many) } }
        if (many) {
            Spacer(Modifier.height(12.dp))
            val position = "${state.currentPage + 1} of ${cards.size}"
            // Too many dots would overflow a narrow screen.
            if (cards.size > 12) Text(position, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Row(
                Modifier.clearAndSetSemantics { contentDescription = "Wallet card $position" },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                cards.indices.forEach { i ->
                    val on = i == state.currentPage
                    Box(
                        Modifier.size(width = if (on) 20.dp else 8.dp, height = 8.dp).clip(CircleShape)
                            .background(if (on) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline)
                    )
                }
            }
        }
    }
}

@Composable
private fun BalanceCard(card: WalletCard, reserveSpark: Boolean) {
    val privacy = LocalBalancePrivacy.current
    val divider = Color.White.copy(alpha = .12f)
    CompositionLocalProvider(LocalCurrency provides card.currency) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(Brand.Navy, Brand.Ink))),
        ) {
            Text(
                when {
                    card.wallet == null -> "All wallets"
                    card.wallet.isBank -> "Bank account"
                    else -> "Mobile money"
                },
                Modifier.clip(RoundedCornerShape(bottomEnd = 20.dp))
                    .background(if (card.wallet == null) Color(0xFFCBD5E6) else Brand.Yellow)
                    .padding(start = 22.dp, end = 18.dp, top = 6.dp, bottom = 6.dp),
                style = MaterialTheme.typography.labelLarge, color = Brand.Ink,
            )
            Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    card.wallet?.label ?: if (card.walletCount > 0) "${card.currency} · ${card.walletCount} wallet${if (card.walletCount == 1) "" else "s"}" else card.currency,
                    Modifier.padding(horizontal = 22.dp),
                    style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = .85f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(48.dp)) // Balances the eye button, so the amount stays centred.
                    FitText(
                        when {
                            card.balance == null -> "${card.currency} —"
                            privacy.hidden -> maskedMoney()
                            else -> money(card.balance)
                        },
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.displaySmall.merge(Tabular), color = Color.White, textAlign = TextAlign.Center,
                    )
                    IconButton(onClick = privacy.toggle) {
                        Icon(
                            if (privacy.hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            if (privacy.hidden) "Show balances" else "Hide balances",
                            tint = Brand.Yellow,
                        )
                    }
                }
                Text(
                    card.asOf?.let { "Balance as of ${Fmt.relative(it)}" } ?: "No balance in your SMS yet",
                    style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = .65f),
                )
                // Cards in the pager keep the space even without a line, so they are all the same height.
                if (reserveSpark || card.spark.size >= 2) {
                    Spacer(Modifier.height(10.dp))
                    TrendLine(card.spark, Brand.Yellow, Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 22.dp), showAxis = false, fillAlpha = .22f)
                }
            }
            HorizontalDivider(color = divider)
            Row(Modifier.height(IntrinsicSize.Min)) {
                MonthTotal(Icons.Rounded.SouthWest, "In this month", card.monthIn, Color(0xFF47CD89), Modifier.weight(1f))
                VerticalDivider(Modifier.padding(vertical = 10.dp), color = divider)
                MonthTotal(Icons.Rounded.NorthEast, "Out this month", card.monthOut, Color(0xFFF97066), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MonthTotal(icon: ImageVector, label: String, value: Long, tint: Color, modifier: Modifier) {
    Row(modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = .65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            FitText(Fmt.num(value), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium.merge(Tabular), color = Color.White)
        }
    }
}
