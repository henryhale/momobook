# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

MomoBook is an offline Android app (Kotlin, Jetpack Compose, single `:app` module, minSdk 26) that reads mobile money and bank SMS and turns them into a local debit/credit journal with insights. Nothing leaves the device: there is no network code and no backend. It reads SMS only (no app push notifications, LINE or email alerts).

## Commands

```bash
./gradlew assembleDebug                 # debug APK
./gradlew testDebugUnitTest             # all JVM unit tests
./gradlew testDebugUnitTest --tests com.momobook.ProviderSpecTest   # every sample in every provider spec
./gradlew testDebugUnitTest --tests 'com.momobook.EngineTest.ugandaKeepsItsWalletKeys'
./gradlew assembleRelease bundleRelease # minified; signed only if keystore.properties exists
```

- `gradle.properties` pins `org.gradle.java.home` to `/usr/lib/jvm/java-21-openjdk-amd64`. CI overrides it with `-Dorg.gradle.java.home="$JAVA_HOME"`. Do the same if that path doesn't exist on your machine.
- There is no lint or formatter task configured. The code style is `kotlin.code.style=official`.
- Releases come from pushing a `v*` tag. `.github/workflows/release.yml` derives `versionName` from the tag and `versionCode` from the run number (`-PversionName`/`-PversionCode`), runs the tests, and publishes the APKs and AAB to GitHub Releases.
- `docs/` is the static project website (index and privacy page), not developer documentation.

## Architecture

SMS flows into the journal one way, and the UI observes the result:

```
SmsReceiver (live broadcast) ─┐
SmsInbox.scan (full inbox)  ──┼─> List<SmsRef> ─> Ledger.ingest ─> LedgerDb.ingest ─> SmsEngine.read ─> entries table
Paste dialog ("Pasted" addr) ─┘                         │                                  ▲
                                                        │              assets/providers/<cc>/<provider>.json
                                                        └─> Ledger.entries (StateFlow) ─> MainViewModel ─> Compose screens
```

- **Providers are data, not code.** Each mobile money network or bank is one JSON spec in `app/src/main/assets/providers/<country>/` (senders, body signatures, regex templates with `{placeholders}`, and real sample SMS with expected results). `_country.json` holds shared defaults (currency, number and date formats, ignore patterns). The format is documented in `app/src/main/assets/providers/README.md`. **Adding or fixing a provider means editing JSON only**; if a real format can't be expressed, add a general feature to the engine rather than provider-specific Kotlin.
- **`data/sms/SmsEngine`** is the only parser. Routing: a known sender gets only its own provider's templates (so MTN text is never journaled as Airtel); a numeric sender only providers whose signature is in the body; pasted text (`null`/`"Pasted"`) every enabled provider, signature matches first. Then fee notices, ignore patterns, templates in order, and the lenient `Fallback` for providers that opt in. `Providers` holds the loaded specs, the enabled countries (`Prefs.countries`, default the SIM's country) and the wallet-key helpers. Specs load per country when first needed: the enabled countries, those of saved entries (from the provider id or wallet key), and all of them only for the country pickers (`Providers.loadAll`).
- **Fee notices**: an MTN "requested a withdrawal" SMS (`role: fee_notice`) is not a transaction, but it is the only place the fee appears. These are stored in `withdraw_requests` and matched to a later withdrawal with fee 0 by agent and amount within a 2-day window.
- **`data/LedgerDb`** is a raw `SQLiteOpenHelper` (no Room). It is append-only and deduplicated by unique `txn_id`. The full SMS body is copied into each row so history survives deletion of the SMS. **Bumping `LedgerDb.VERSION` re-parses every stored SMS body with the current parser** (`reparseAll`). That is how parser fixes get applied to existing history. Do it whenever a parser change should alter already-journaled entries. Synthetic (non-numeric) txn IDs are scoped by the wallet prefix. Banks can send both a confirmation and a bare alert (marked with `ALERT_PREFIX`) for the same transaction, and the confirmation wins.
- **Wallets** (`Providers.walletKey`): `<walletPrefix>[:sim]` or `<walletPrefix>[:account]`, where the prefix defaults to the provider id (`ke.mpesa:2`). Uganda keeps its original keys through `walletPrefix`: MTN is the bare SIM subscription id, Airtel `airtel[:sim]`, banks `<bank>[:account]`. Keep these stable; stored rows depend on them. Each entry also stores its `provider` id and `currency`, and re-parsing forces the stored provider.
- **Conventions**: `Direction.CR` means money in and `DR` means money out (statement convention). Amounts, fees and balances are `Long` in **minor units (×100)** of the entry's currency; `Fmt` formats them. `Categorizer` maps a parsed transaction to a category (country `categories` from the spec first) and prettifies counterparty names.
- **`data/Ledger`** is a process-wide singleton repository. It is initialised in `MomoApp`, and also in `SmsReceiver` because the receiver can run without the app. It serialises writes with a mutex and reloads the entire table into `entries` after every write, filling in each entry's `likelyCharge` (`Analytics.withLikelyCharges`: on money out, what the balance shows is gone but no SMS mentions; computed, never stored). `data/Analytics` computes all insights in memory from that list (time windows, rankings, cash flow, balance series).
- **UI**: one `MainActivity` and one `MainViewModel` (an AndroidViewModel holding wallet filter, settings from `Prefs`, sync, paste import, and CSV export via FileProvider). `ui/MomoRoot.kt` hosts the bottom-tab navigation (Home, Journal, Calendar, Insights, Settings) and the permission and onboarding flow. Screens live in `ui/screens`. Balance hiding and wallet labels are provided through CompositionLocals (`LocalBalancePrivacy`, `LocalWalletLabels`). `security/AppLock` handles the biometric/device-credential lock with a grace period.

## Testing parsers

- `ProviderSpecTest` runs every sample of every spec and requires each template to have a sample. Samples are the tests: add one for every new or changed template, using real messages with personal data replaced by same-shape placeholders. Sample expectations (`expect`, `same`, `notFrom`) are documented in the specs README. The test reads `src/main/assets` directly (declared as a test input in `app/build.gradle.kts`).
- `EngineTest` covers routing and wallet keys. `research/sms-templates.json` holds the raw SMS samples collected per country that specs are written from.
- `SampleInboxReport` runs only when the git-ignored `sms-samples/momo-inbox-*.txt` exists (an adb content-query dump of real messages). It replays the inbox and checks the balance chain: each reported balance must equal the previous balance + in − out − fees. Results go to `app/build/sample-report.txt`. Never commit real SMS data.
