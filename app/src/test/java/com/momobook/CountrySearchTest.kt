package com.momobook

import com.momobook.ui.screens.CountryOption
import com.momobook.ui.screens.search
import org.junit.Assert.assertEquals
import org.junit.Test

class CountrySearchTest {
    private val all = listOf(
        CountryOption("CI", "Côte d'Ivoire", "MTN · Orange Money"),
        CountryOption("KE", "Kenya", "M-PESA · Airtel Money · Equity"),
        CountryOption("UG", "Uganda", "MTN · Airtel · Centenary"),
    )

    private fun codes(q: String) = all.search(q).map { it.code }

    @Test fun matchesCountryCodeOrProviderLoosely() {
        assertEquals(listOf("KE"), codes("keny"))
        assertEquals(listOf("UG"), codes("ug"))
        assertEquals(listOf("CI"), codes("cote d ivoire"))
        assertEquals(listOf("KE"), codes(" mpesa "))
        assertEquals(listOf("CI", "UG"), codes("mtn"))
        assertEquals(emptyList<String>(), codes("zzz"))
        assertEquals(all, all.search(" "))
    }

    @Test fun aProviderMatchListsOnlyThatProvider() {
        assertEquals("Equity", all.search("equity").single().providers)
        assertEquals("MTN · Airtel · Centenary", all.search("uganda").single().providers)
    }
}
