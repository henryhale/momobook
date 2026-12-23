package com.momobook

import com.momobook.data.sms.Providers
import com.momobook.data.sms.SmsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Routing and wallet keys: behaviour that isn't tied to one sample. */
class EngineTest {
    @Before fun setUp() {
        loadSpecs()
        Providers.enabled = setOf("UG")
    }

    @Test fun onlyKnownSendersAreAccepted() {
        assertTrue(SmsEngine.accepts("MTNMobMoney", "anything"))
        assertTrue(SmsEngine.accepts("AirtelMoney", "anything"))
        assertTrue(SmsEngine.accepts(SmsEngine.PASTED, "anything"))
        assertFalse(SmsEngine.accepts("SafeBoda", "Your ride cost UGX 5,000"))
    }

    @Test fun disabledCountriesAreIgnored() {
        Providers.enabled = emptySet()
        assertFalse(SmsEngine.accepts("MTNMobMoney", "anything"))
        assertNull(SmsEngine.parse("MTNMobMoney", "You have bought UGX 1,200 airtime. New MoMo balance: UGX 60.5."))
    }

    @Test fun sameSenderInTwoEnabledCountries() {
        Providers.enabled = setOf("GH", "CM")
        val gh = Providers.byId("gh.mtn")!!.samples.first { it.expect != null && it.sender != null }
        val cm = Providers.byId("cm.mtn")!!.samples.first { it.expect != null && it.sender != null }
        assertEquals("gh.mtn", SmsEngine.read(gh.sender, gh.text)?.provider?.id)
        assertEquals("cm.mtn", SmsEngine.read(cm.sender, cm.text)?.provider?.id)
    }

    @Test fun forcedProviderIgnoresEnabledCountries() {
        Providers.enabled = emptySet()
        val r = SmsEngine.read(null, "You have bought UGX 1,200 airtime. New MoMo balance: UGX 60.5.", providerId = "ug.mtn")
        assertEquals("ug.mtn", r?.provider?.id)
    }

    @Test fun ugandaKeepsItsWalletKeys() {
        val mtn = Providers.byId("ug.mtn")!!
        val airtel = Providers.byId("ug.airtel")!!
        val dtb = Providers.byId("ug.dtb")!!
        assertEquals("2", Providers.walletKey(mtn, "2", null))
        assertEquals("", Providers.walletKey(mtn, null, null))
        assertEquals("airtel:2", Providers.walletKey(airtel, "2", null))
        assertEquals("airtel", Providers.walletKey(airtel, null, null))
        assertEquals("dtb:456", Providers.walletKey(dtb, "3", "456"))
        assertEquals("centenary:260", Providers.walletKey(Providers.byId("ug.centenary")!!, "1", "260"))

        assertEquals("ug.mtn", Providers.ofWallet("3")?.id)
        assertEquals("ug.mtn", Providers.ofWallet("")?.id)
        assertEquals("ug.airtel", Providers.ofWallet("airtel:2")?.id)
        assertEquals("ug.dtb", Providers.ofWallet("dtb")?.id)
        assertEquals("ug.centenary", Providers.ofWallet("centenary:260")?.id)
        assertEquals("ug.stanbic", Providers.ofWallet("stanbic:1234")?.id)

        assertEquals("3", Providers.simOfWallet("3"))
        assertEquals("2", Providers.simOfWallet("airtel:2"))
        assertNull(Providers.simOfWallet("airtel"))
        assertNull(Providers.simOfWallet("centenary:260"))
        assertEquals("260", Providers.accountOfWallet("centenary:260"))
        assertNull(Providers.accountOfWallet("airtel:2"))
    }

    @Test fun maskedAndFullAccountsShareAWallet() {
        val dtb = Providers.byId("ug.dtb")!!
        val transfer = SmsEngine.parse("DTB", "Confirmed. You have transferred UGX 150,000 from A/C 012456 to A/C 098321 (Ref: DTB12345678) on 26/11/2026 at 20:55.")!!
        val alert = SmsEngine.parse("DTB", "Alert: Debit of UGX 50,000 on A/C 012***456 on 26/11/2026. If unauthorized, call DTB immediately.")!!
        assertEquals(Providers.walletKey(dtb, "1", transfer.account), Providers.walletKey(dtb, "2", alert.account))
    }

    @Test fun syntheticIdsAreStableAndDistinct() {
        val a = "CENTENARY: Dear JOHN, a trxn of -50,000 on your A/C **260 on 27-09-2026 at 12:15. Bal:962,633 (ATM WITHDRAWAL VISA /Ebanking). Call 0800200555."
        val b = "CENTENARY: Dear JOHN, a trxn of -45,000 on your A/C **260 on 02-10-2026 at 09:00. Bal:1,909,316 (ATM WITHDRAWAL VISA /Ebanking). Call 0800200555."
        assertEquals(SmsEngine.parse("CENTENARY", a)!!.txnId, SmsEngine.parse("CENTENARY", a)!!.txnId)
        assertTrue(SmsEngine.parse("CENTENARY", a)!!.txnId != SmsEngine.parse("CENTENARY", b)!!.txnId)
    }

    @Test fun airtelBalanceChainHolds() {
        // Oldest first; each balance = previous balance + in − out − fees.
        val chain = listOf(
            "RECEIVED UGX 105,000 from 256700000003,JANE DOE,thank you. Balance UGX 105,001. TID:161829478904.",
            "Quick Loans has collected UGX 9,510 from your account. TxnID: 161829480812. Bal UGX 95,491 Date: 20-November-2026 13:31",
            "Cash deposit of UGX 255,000 from JOHN DOE FAMILY BUSINESS. Balance UGX 350,491. Trans ID:161835339488. Date 20-November-2026 14:47.",
            "PAID.TID 161874076787. UGX 5,000 to BUSINESS Charge UGX 0. Bal UGX 345,491. 20-November-2026 21:32",
        ).map { SmsEngine.parse("AirtelMoney", it)!! }
        chain.zipWithNext().forEach { (a, b) ->
            val delta = if (b.direction == com.momobook.data.Direction.CR) b.amount else -(b.amount + b.fee)
            assertEquals(b.counterparty, a.balance!! + delta, b.balance)
        }
    }
}
