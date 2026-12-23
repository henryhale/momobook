package com.momobook

import com.momobook.data.Direction
import com.momobook.data.Entry
import com.momobook.data.Kind
import com.momobook.ui.Wallet
import com.momobook.ui.components.walletCards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WalletCardsTest {
    private val mtn = Wallet("1", "MTN", false)
    private val bank = Wallet("centenary:260", "Centenary ••260", true)
    private val mpesa = Wallet("ke.mpesa:2", "M-PESA", false)

    private fun entry(wallet: String, currency: String, balance: Long?, at: Long, amount: Long = 100) = Entry(
        at, "t$at", Direction.CR, Kind.entries.first(), amount, 0, balance, "X", null, null, "Other", at,
        null, null, null, "", at, wallet, currency, "",
    )

    @Test fun eachCurrencyHasATotalThenItsWallets() {
        val es = listOf(entry("1", "UGX", 500, 1), entry("1", "UGX", 700, 5), entry(bank.key, "UGX", 1000, 3), entry(mpesa.key, "KES", 40, 4))
        val cards = walletCards(es, listOf(mtn, mpesa, bank), listOf("UGX", "KES"), "UGX", monthStart = 3)
        assertEquals(listOf(null, mtn, bank, null, mpesa), cards.map { it.wallet })
        assertEquals(listOf<Long?>(1700, 700, 1000, 40, 40), cards.map { it.balance })
        assertEquals(listOf(200L, 100L, 100L, 100L, 100L), cards.map { it.monthIn })
        assertEquals(listOf(2, 1), cards.filter { it.wallet == null }.map { it.walletCount })
    }

    @Test fun aLoneWalletIsNamedOnItsOnlyCard() {
        val card = walletCards(listOf(entry("1", "UGX", null, 1)), listOf(mtn), listOf("UGX"), "UGX", 0).single()
        assertEquals(mtn, card.wallet)
        assertNull(card.balance)
    }

    @Test fun anEmptyJournalStillHasACard() {
        assertNull(walletCards(emptyList(), emptyList(), emptyList(), "KES", 0).single().wallet)
    }
}
