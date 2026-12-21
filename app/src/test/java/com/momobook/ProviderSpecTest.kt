package com.momobook

import com.momobook.data.Categorizer
import com.momobook.data.ParsedTxn
import com.momobook.data.sms.FileSource
import com.momobook.data.sms.ProviderSpec
import com.momobook.data.sms.Providers
import com.momobook.data.sms.SampleSpec
import com.momobook.data.sms.SmsEngine
import com.momobook.data.sms.SmsRead
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Runs every sample in every provider spec (assets/providers/<country>/<provider>.json). Adding a provider
 * needs no new test: its samples are its tests. All failures are reported together.
 */
class ProviderSpecTest {
    companion object {
        @BeforeClass @JvmStatic fun load() = loadSpecs()
    }

    @Test fun everySampleGivesItsExpectedResult() {
        val failures = mutableListOf<String>()
        for (spec in Providers.all) {
            Providers.enabled = setOf(spec.country.code)
            spec.samples.forEachIndexed { i, s ->
                val where = "${spec.path} sample ${i + 1}"
                runCatching { check(spec, s) }.exceptionOrNull()?.let { failures += "$where: ${it.message}\n    ${s.text.take(160)}" }
            }
        }
        if (failures.isNotEmpty()) fail("${failures.size} sample(s) failed:\n" + failures.joinToString("\n"))
    }

    @Test fun everyTemplateHasASample() {
        val missing = Providers.all.flatMap { spec ->
            Providers.enabled = setOf(spec.country.code)
            val used = spec.samples.mapNotNull { s -> SmsEngine.read(s.sender, s.text)?.takeIf { it.provider == spec }?.template }.toSet()
            spec.templates.filter { it.name !in used }.map { "${spec.path}: template \"${it.name}\" has no sample" }
        }
        assertTrue(missing.joinToString("\n"), missing.isEmpty())
    }

    @Test fun everyProviderHasMoneyInAndOutOrSaysWhy() {
        // A provider must at least parse one sample; specs are only added for providers with real SMS.
        val empty = Providers.all.filter { spec -> spec.samples.none { it.expect != null } }.map { it.path }
        assertTrue("providers without a positive sample:\n" + empty.joinToString("\n"), empty.isEmpty())
    }

    private fun check(spec: ProviderSpec, s: SampleSpec) {
        val r = SmsEngine.read(s.sender, s.text)
        val e = s.expect
        for (other in s.notFrom) {
            require(SmsEngine.read(other, s.text) == null) { "should not be read when sent by \"$other\"" }
        }
        if (e == null) {
            require(r == null) { "should be ignored, but was read by ${r!!.provider}/${r.template}" }
            return
        }
        requireNotNull(r) { "not parsed (sender ${s.sender ?: "Pasted"})" }
        require(r.provider.id == (e["provider"] ?: spec.id)) { "read by ${r.provider.id}/${r.template}, expected ${e["provider"] ?: spec.id}" }
        e["template"]?.let { require(r.template == it) { "template ${r.template}, expected $it" } }
        for (other in s.same) {
            val o = SmsEngine.read(other, s.text)
            require(o != null && same(o, r)) { "sent by \"$other\" it gives a different result: ${o?.let(::describe)}" }
        }
        when (r) {
            is SmsRead.Fee -> {
                require(e["feeNotice"] == true) { "read as a fee notice: ${r.notice}" }
                val n = r.notice
                expectMoney(e, "amount", n.amount); expectMoney(e, "fee", n.fee)
                e["party"]?.let { require(n.agent == it) { "party \"${n.agent}\", expected \"$it\"" } }
                e["id"]?.let { require(n.txnId == it) { "id ${n.txnId}, expected $it" } }
            }
            is SmsRead.Txn -> {
                require(e["feeNotice"] != true) { "expected a fee notice" }
                checkTxn(r.txn, e)
            }
        }
    }

    private fun checkTxn(t: ParsedTxn, e: Map<String, Any?>) {
        fun eq(key: String, actual: Any?) {
            if (!e.containsKey(key)) return
            require(actual == e[key]) { "$key = ${actual?.let { "\"$it\"" }}, expected ${e[key]?.let { "\"$it\"" }}" }
        }
        eq("id", t.txnId)
        eq("direction", t.direction.name)
        eq("kind", t.kind.name)
        expectMoney(e, "amount", t.amount)
        expectMoney(e, "fee", t.fee)
        expectMoney(e, "balance", t.balance)
        eq("party", t.counterparty)
        eq("phone", t.phone)
        eq("reason", t.reason)
        eq("account", t.account)
        eq("alert", t.alert)
        eq("currency", t.currency)
        e["idPrefix"]?.let { require(t.txnId.startsWith(it as String)) { "id ${t.txnId} doesn't start with $it" } }
        if (e.containsKey("occurredAt")) {
            val want = (e["occurredAt"] as String?)?.let(::epoch)
            require(t.occurredAt == want) { "occurredAt ${t.occurredAt?.let(::show)}, expected ${e["occurredAt"]}" }
        }
        e["category"]?.let { require(Categorizer.categorize(t) == it) { "category ${Categorizer.categorize(t)}, expected $it" } }
        e["displayName"]?.let { require(Categorizer.displayName(t.counterparty) == it) { "displayName ${Categorizer.displayName(t.counterparty)}, expected $it" } }
    }

    private fun expectMoney(e: Map<String, Any?>, key: String, actual: Long?) {
        if (!e.containsKey(key)) return
        val want = e[key]?.let { BigDecimal(it.toString()).movePointRight(2).toLong() }
        require(actual == want) { "$key = ${actual?.let { BigDecimal(it).movePointLeft(2) }}, expected ${e[key]}" }
    }

    private fun same(a: SmsRead, b: SmsRead) = when {
        a is SmsRead.Txn && b is SmsRead.Txn -> a.txn == b.txn
        a is SmsRead.Fee && b is SmsRead.Fee -> a.notice == b.notice
        else -> false
    }

    private fun describe(r: SmsRead) = "${r.provider.id}/${r.template} " + when (r) {
        is SmsRead.Txn -> r.txn.toString()
        is SmsRead.Fee -> r.notice.toString()
    }

    private fun epoch(s: String): Long {
        val p = if (s.count { it == ':' } == 2) "yyyy-MM-dd HH:mm:ss" else "yyyy-MM-dd HH:mm"
        return SimpleDateFormat(p, Locale.US).parse(s)!!.time
    }

    private fun show(t: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(t)
}

/**
 * Loads the specs from the source tree (unit tests run in the app module's directory).
 * `-Pspecs=ke,tz` limits ProviderSpecTest to those country folders.
 */
fun loadSpecs() {
    if (Providers.all.isNotEmpty()) return
    val only = System.getProperty("specs.only").orEmpty().split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    Providers.load(FileSource(File("src/main/assets")), only.toSet().ifEmpty { null })
}
