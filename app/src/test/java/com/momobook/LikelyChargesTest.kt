package com.momobook

import com.momobook.data.Analytics
import com.momobook.data.Direction
import com.momobook.data.Entry
import com.momobook.data.Kind
import org.junit.Assert.assertEquals
import org.junit.Test

/** Charges a bank takes without mentioning them, worked out from the balances. */
class LikelyChargesTest {
    private val day = Analytics.startOfDay(1_798_000_000_000)
    private var id = 0L

    /** [amount] is negative for money out. */
    private fun entry(amount: Long, balance: Long?, fee: Long = 0, at: Long = day, wallet: String = "centenary:260", currency: String = "UGX") = Entry(
        id = ++id, txnId = "$id", direction = if (amount < 0) Direction.DR else Direction.CR, kind = Kind.OTHER,
        amount = kotlin.math.abs(amount), fee = fee, balance = balance, counterparty = "JOHN DOE", phone = null, reason = null,
        category = "Other", occurredAt = at, smsId = null, threadId = null, smsAddress = null, smsBody = "", importedAt = 0,
        wallet = wallet, currency = currency, provider = "",
    )

    /** Newest first, as the journal lists them; the charges come back oldest first. */
    private fun charges(vararg es: Entry) =
        Analytics.withLikelyCharges(es.sortedByDescending { it.occurredAt }).sortedBy { it.id }.map { it.likelyCharge }

    @Test fun missingMoneyIsAChargeOnMoneyOutOnly() = assertEquals(
        // Money in never gets one, and what's missing there isn't moved to the next money out.
        listOf(0L, 2_300L, 0L, 0L, 150L),
        charges(
            entry(-90_000, 1_000_000), entry(-100_000, 897_700), entry(2_000_000, 2_893_100), entry(1_000_000, 3_888_500),
            entry(-50_000, 3_838_350),
        ),
    )

    @Test fun statedFeesAreNotCountedTwice() =
        assertEquals(listOf(0L, 0L, 300L), charges(entry(1, 30_093), entry(-20_000, 9_593, fee = 500), entry(-5_000, 3_793, fee = 500)))

    @Test fun higherBalanceIsNoCharge() = assertEquals(listOf(0L, 0L, 0L), charges(entry(1, 1_000), entry(-100, 5_000), entry(-100, 4_900)))

    @Test fun entriesWithoutABalanceStillCount() = assertEquals(listOf(0L, 0L, 50L), charges(entry(1, 1_000), entry(-200, null), entry(-100, 650)))

    @Test fun walletsAndCurrenciesAreSeparate() = assertEquals(
        listOf(0L, 0L, 0L, 10L, 0L),
        charges(entry(1, 1_000), entry(1, 90_000, wallet = "centenary:715"), entry(1, 20, currency = "USD"), entry(-100, 890), entry(-100, 89_900, wallet = "centenary:715")),
    )

    @Test fun sameDayFollowsTheJournalOrderWhateverTheTime() = assertEquals(
        // The second SMS states only a date, so it's stored at midnight.
        listOf(0L, 10L, 0L),
        charges(entry(1, 1_000, at = day + 9 * 3_600_000), entry(-100, 890), entry(-90, 800, at = day + 10 * 3_600_000)),
    )

    @Test fun feesPaidIncludesThem() {
        val es = Analytics.withLikelyCharges(listOf(entry(1, 1_000), entry(-100, 880, fee = 5)))
        assertEquals(20L, Analytics.compute(es, Analytics.dayWindow(day), day).fees)
    }
}
