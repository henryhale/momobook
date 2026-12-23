package com.momobook

import com.momobook.data.sms.FileSource
import com.momobook.data.sms.Providers
import com.momobook.data.sms.SmsEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File

/** Countries load only when they're needed. */
class ProvidersLoadTest {
    @Before fun startEmpty() = Providers.load(FileSource(File("src/main/assets")), emptySet())

    /** The other tests share this object and expect every country. */
    @After fun restore() = Providers.loadAll()

    private fun loaded() = Providers.all.map { it.country.code }.toSet()

    @Test fun onlyEnabledCountriesLoad() {
        assertEquals(emptySet<String>(), loaded())
        Providers.enabled = setOf("KE")
        assertEquals(setOf("KE"), Providers.active.map { it.country.code }.toSet())
        assertEquals(setOf("KE"), loaded())
        Providers.enabled = setOf("GH", "KE")
        assertEquals(setOf("GH", "KE"), Providers.active.map { it.country.code }.toSet())
    }

    @Test fun savedEntriesLoadTheirOwnCountry() {
        Providers.enabled = setOf("KE")
        assertEquals("gh.mtn", Providers.byId("gh.mtn")?.id)
        assertEquals("tz.mpesa", Providers.ofWallet("tz.mpesa:2")?.id)
        assertEquals("ug.mtn", Providers.ofWallet("3")?.id)
        assertEquals("ug.centenary", Providers.ofWallet("centenary:260")?.id)
        assertEquals(setOf("GH", "TZ", "UG"), loaded())
        assertNull(Providers.byId("xx.none"))
        // Loading a country to show its history doesn't turn it on.
        assertNull(SmsEngine.read("MTNMobMoney", "You have bought UGX 1,200 airtime. New MoMo balance: UGX 60.5."))
    }

    @Test fun orderDoesNotDependOnWhatLoadedFirst() {
        Providers.byId("ug.mtn"); Providers.byId("ke.mpesa"); Providers.loadAll()
        val late = Providers.all.map { it.id }
        Providers.load(FileSource(File("src/main/assets")))
        assertEquals(Providers.all.map { it.id }, late)
    }
}
