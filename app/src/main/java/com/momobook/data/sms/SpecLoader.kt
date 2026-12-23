package com.momobook.data.sms

import android.content.res.AssetManager
import com.momobook.data.Direction
import com.momobook.data.Kind
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.regex.Pattern

/** Where spec files are read from: the app's assets, or the source tree in unit tests. */
interface SpecSource {
    fun list(dir: String): List<String>
    fun read(path: String): String
}

class AssetSource(private val assets: AssetManager) : SpecSource {
    override fun list(dir: String) = assets.list(dir)?.toList().orEmpty()
    override fun read(path: String) = assets.open(path).bufferedReader().use { it.readText() }
}

class FileSource(private val root: File) : SpecSource {
    override fun list(dir: String) = File(root, dir).list()?.toList().orEmpty()
    override fun read(path: String) = File(root, path).readText()
}

/** Reads and checks every `providers/<country>/<provider>.json`. Any mistake in a file fails loudly with its path. */
object SpecLoader {
    const val ROOT = "providers"
    private const val COUNTRY_FILE = "_country.json"

    /** Most specific first. */
    val ORDER = compareBy<ProviderSpec>({ it.priority }, { it.country.code }, { it.id })

    /** Loads the country folders in [dirs]. */
    fun load(src: SpecSource, dirs: Set<String>): List<ProviderSpec> =
        dirs.flatMap { dir ->
            val countryPath = "$ROOT/$dir/$COUNTRY_FILE"
            val country = wrap(countryPath) { country(JSONObject(src.read(countryPath))) }
            require(country.code.equals(dir, ignoreCase = true)) { "$countryPath: country must match its folder" }
            src.list("$ROOT/$dir").filter { it.endsWith(".json") && it != COUNTRY_FILE }.sorted().map { f ->
                val path = "$ROOT/$dir/$f"
                wrap(path) { provider(JSONObject(src.read(path)), country, path) }
            }
        }.also { specs ->
            specs.groupBy { it.id }.filterValues { it.size > 1 }.keys.firstOrNull()?.let { error("duplicate provider id $it") }
        }

    private fun <T> wrap(path: String, block: () -> T): T =
        try { block() } catch (e: Exception) { throw IllegalArgumentException("$path: ${e.message}", e) }

    private fun country(o: JSONObject) = CountrySpec(
        code = o.getString("country").uppercase(Locale.ROOT),
        name = o.getString("name"),
        currency = o.getString("currency"),
        currencyTokens = o.strings("currencyTokens").ifEmpty { listOf(o.getString("currency")) },
        numberStyle = NumberStyle.of(o.optString("numberFormat", "1,234.56")),
        dateLocale = Locale.forLanguageTag(o.optString("dateLocale", "en")),
        dateFormats = o.strings("dateFormats"),
        buddhistEra = o.optBoolean("buddhistEra", false),
        groupPatterns = o.stringMap("groups"),
        ignore = o.strings("ignore").map(::rx),
        // A list, not an object: the first match wins, so order matters.
        categories = o.optJSONArray("categories")?.objects().orEmpty().map { rx(it.getString("match")) to it.getString("category") },
    )

    private fun provider(o: JSONObject, c: CountrySpec, path: String): ProviderSpec {
        val id = o.getString("id")
        require(id.startsWith(c.code.lowercase(Locale.ROOT) + ".")) { "id \"$id\" must start with \"${c.code.lowercase(Locale.ROOT)}.\"" }
        val tokens = o.strings("currencyTokens").ifEmpty { c.currencyTokens }
        val style = o.optString("numberFormat", "").ifEmpty { null }?.let(NumberStyle::of) ?: c.numberStyle
        val patterns = Patterns(style, tokens, c.groupPatterns + o.stringMap("groups"))
        val strip = o.strings("partyStrip").map(::rx)
        val templates = o.getJSONArray("templates").objects().map { t ->
            wrap("template \"${t.optString("name")}\"") { template(t, patterns, strip) }
        }
        require(templates.isNotEmpty()) { "no templates" }
        templates.groupBy { it.name }.filterValues { it.size > 1 }.keys.firstOrNull()?.let { error("duplicate template $it") }
        return ProviderSpec(
            id = id,
            name = o.getString("name"),
            country = c,
            type = enumOf(o.getString("type")),
            wallet = enumOf(o.getString("wallet")),
            walletPrefix = if (o.has("walletPrefix")) o.getString("walletPrefix") else id,
            priority = o.optInt("priority", 100),
            currency = o.optString("currency", "").ifEmpty { c.currency },
            currencyTokens = tokens,
            senders = o.strings("senders").map(::rx),
            signatures = o.strings("signatures").map(::rx),
            ignore = c.ignore + o.strings("ignore").map(::rx),
            numberStyle = style,
            dateFormats = o.strings("dateFormats").ifEmpty { c.dateFormats },
            dateLocale = o.optString("dateLocale", "").ifEmpty { null }?.let(Locale::forLanguageTag) ?: c.dateLocale,
            buddhistEra = o.optBoolean("buddhistEra", c.buddhistEra),
            requireCurrencyToken = o.optBoolean("requireCurrencyToken", false),
            accountDigits = if (o.has("accountDigits")) o.getInt("accountDigits") else null,
            fallback = o.optBoolean("fallback", false),
            fallbackHint = o.optString("fallbackHint", "").ifEmpty { null }?.let(::rx),
            experimental = o.optBoolean("experimental", false),
            templates = templates,
            samples = o.optJSONArray("samples")?.objects().orEmpty().mapIndexed { i, s -> wrap("sample ${i + 1}") { sample(s) } },
            path = path,
        )
    }

    private fun template(o: JSONObject, patterns: Patterns, providerStrip: List<Regex>): TemplateSpec {
        val role = enumOf<Role>(o.optString("role", "txn"))
        val source = when (val p = o.get("pattern")) {
            is JSONArray -> (0 until p.length()).joinToString("") { p.getString(it) }
            else -> p.toString()
        }
        val pattern = Pattern.compile(patterns.expand(source), Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE or Pattern.DOTALL)
        val direction = when (val d = o.opt("direction")) {
            null -> null
            is String -> DirectionRule.Fixed(Direction.valueOf(d))
            is JSONObject -> DirectionRule.FromGroup(
                d.getString("from"),
                d.optJSONObject("map")?.let { m -> m.keys().asSequence().associate { it.lowercase(Locale.ROOT) to Direction.valueOf(m.getString(it)) } }.orEmpty(),
                d.optString("else", "").ifEmpty { null }?.let(Direction::valueOf),
            )
            else -> error("direction must be \"CR\", \"DR\" or {from, map, else}")
        }
        if (role == Role.TXN) {
            require(direction != null) { "direction is required" }
            require(o.has("kind")) { "kind is required" }
        }
        return TemplateSpec(
            name = o.getString("name"),
            role = role,
            pattern = pattern,
            source = source,
            direction = direction,
            kind = byDirection(o.opt("kind")) { Kind.valueOf(it) },
            party = o.optString("party", "{party}"),
            partyDefault = byDirection(o.opt("partyDefault")) { it },
            partyStrip = providerStrip + o.strings("partyStrip").map(::rx),
            reason = o.optString("reason", "{reason}"),
            phone = o.optString("phone", "{phone}"),
            account = o.optString("account", "{account}"),
            idPrefix = o.optString("idPrefix", "").ifEmpty { null },
            idFrom = o.strings("idFrom"),
            alert = o.optBoolean("alert", false),
            dateFormats = o.strings("dateFormats").ifEmpty { null },
            derive = o.optJSONArray("derive")?.objects().orEmpty().map { Derive(it.getString("from"), rx(it.getString("pattern")), it.getString("as")) },
            rules = o.optJSONArray("rules")?.objects().orEmpty().map { r ->
                Rule(r.getJSONObject("when").stringMap().mapValues { rx(it.value) }, r.getJSONObject("set").stringMap())
                    .also { rule -> rule.set["kind"]?.let(Kind::valueOf) }
            },
        )
    }

    private fun sample(o: JSONObject): SampleSpec {
        require(o.has("expect")) { "\"expect\" is required (null = must not be journaled)" }
        return SampleSpec(
            text = o.getString("text"),
            sender = o.optString("sender", "").ifEmpty { null },
            source = o.optString("source", "").ifEmpty { null },
            expect = o.optJSONObject("expect")?.let { e -> e.keys().asSequence().associateWith { k -> e.get(k).takeIf { it != JSONObject.NULL } } },
            same = o.strings("same"),
            notFrom = o.strings("notFrom"),
        )
    }

    private fun <T> byDirection(v: Any?, conv: (String) -> T): ByDirection<T> = when (v) {
        null -> ByDirection(null, null)
        is String -> conv(v).let { ByDirection(it, it) }
        is JSONObject -> ByDirection(v.optString("CR", "").ifEmpty { null }?.let(conv), v.optString("DR", "").ifEmpty { null }?.let(conv))
        else -> error("expected a string or {\"CR\": …, \"DR\": …}")
    }

    private inline fun <reified E : Enum<E>> enumOf(s: String): E =
        enumValues<E>().firstOrNull { it.name.equals(s, ignoreCase = true) } ?: error("unknown ${E::class.simpleName} \"$s\"")

    private fun rx(s: String) = Regex(s, RegexOption.IGNORE_CASE)

    private fun JSONObject.strings(key: String): List<String> = when (val v = opt(key)) {
        null -> emptyList()
        is JSONArray -> (0 until v.length()).map { v.getString(it) }
        is String -> listOf(v)
        else -> error("\"$key\" must be a string or a list of strings")
    }

    private fun JSONObject.stringMap(key: String): Map<String, String> = optJSONObject(key)?.stringMap().orEmpty()
    private fun JSONObject.stringMap(): Map<String, String> = keys().asSequence().associateWith { getString(it) }
    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
}
