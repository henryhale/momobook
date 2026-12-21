# Provider specs

Every mobile money network and bank MomoBook reads is described by one JSON file here. The app has a
single parser (`data/sms/SmsEngine.kt`) that applies these files. **To add a provider, add a file**:
no Kotlin changes, no new test class. `ProviderSpecTest` runs every sample in every file.

```
providers/
├── ug/
│   ├── _country.json     defaults shared by every Ugandan provider
│   ├── mtn.json
│   └── …
└── ke/ …                 one folder per country (lowercase ISO code)
```

Only providers whose messages arrive by **SMS** belong here (not app push, LINE or email).

## `_country.json`

| Key | Meaning |
|---|---|
| `country`, `name` | ISO code and display name |
| `currency` | ISO 4217 code |
| `currencyTokens` | how the currency is written in SMS (`["KES", "Ksh"]`); used by `{cur}` |
| `numberFormat` | `"1,234.56"`, `"1.234,56"`, `"1 234,56"` or `"auto"` |
| `dateLocale` | language for month names (`"en"`, `"fr"`, `"pt"`…) |
| `dateFormats` | default `SimpleDateFormat` patterns (see Dates) |
| `buddhistEra` | years are Buddhist era (Thailand) |
| `groups` | default regex for named groups, e.g. `{"date": "\\d{2}/\\d{2}/\\d{4}"}` |
| `ignore` | regexes; a matching message is never journaled (OTP, failed, promo…) |
| `categories` | `[{"match": "KPLC", "category": "Electricity"}]`, checked before built-in rules |

## Provider file

| Key | Meaning |
|---|---|
| `id` | `"<country>.<name>"`, stored with every entry. Never change it once released. |
| `name` | shown on wallet chips |
| `type` | `mobile_money`, `bank` or `wallet` |
| `wallet` | `sim` (one wallet per SIM), `account` (per account in the SMS) or `single` |
| `senders` | regexes for the SMS sender. A known sender only gets this provider's templates. |
| `signatures` | regexes for the body that identify the provider when the sender is numeric or the text is pasted |
| `priority` | lower is tried first (default 100) |
| `requireCurrencyToken` | skip messages without one of the currency tokens |
| `accountDigits` | keep only the last N digits of the account (masked and full numbers share a wallet) |
| `fallback`, `fallbackHint` | lenient catch-all reader when no template matches (see `Fallback.kt`) |
| `experimental` | built from few or reconstructed samples |
| `currency`, `currencyTokens`, `numberFormat`, `dateFormats`, `dateLocale`, `groups`, `ignore` | override the country's |
| `partyStrip` | regexes removed from every template's party |
| `walletPrefix` | only for Uganda's original keys; defaults to `id` |
| `templates` | tried in order; the first match wins |
| `samples` | real SMS with expected results (required) |

## Templates

```json
{
  "name": "received",
  "kind": "RECEIVED",
  "direction": "CR",
  "pattern": "{id:[A-Z0-9]{10}} Confirmed\\. You have received {cur}{amount} from {party} on {date} at {time}"
}
```

`pattern` is a regex (case-insensitive, `.` matches newlines), or a list of strings joined together.
Placeholders:

| Placeholder | Becomes |
|---|---|
| `{cur}` / `{ocur}` | one or more / zero or more currency tokens |
| `{name}` | named group with the default regex for that name |
| `{name:regex}` | named group with a custom regex |

Groups with a meaning: `amount`, `fee`, `fee2`, `tax`, `levy`, `vat`, `charge` (all fee-like groups are
added together), `balance`, `party`, `phone`, `reason`, `id`, `account`, `date`, `time`, `sign`. Any other
name can be used in `party`, `reason`, rules and ids.

| Key | Meaning |
|---|---|
| `direction` | `"CR"` (money in) / `"DR"` (money out), or `{"from": "sign", "map": {"-": "DR"}, "else": "CR"}` |
| `kind` | `RECEIVED`, `DEPOSIT`, `PAYMENT`, `SENT`, `WITHDRAW`, `OTHER`, or `{"CR": …, "DR": …}` |
| `party`, `reason`, `phone`, `account` | text with `{group}` references (defaults `{party}`, `{reason}`…) |
| `partyDefault` | used when the party is empty; text or `{"CR": …, "DR": …}` |
| `partyStrip` | regexes removed from the party |
| `idPrefix`, `idFrom` | build an id when the SMS has none, from group names (and `direction`) |
| `alert` | a bare bank alert that a matching confirmation replaces |
| `role` | `"fee_notice"`: not a transaction, but states the fee of a later withdrawal |
| `dateFormats` | override the provider's |
| `derive` | `[{"from": "reason", "pattern": "\\(([^)]*)\\)", "as": "bracket"}]`: a new group from part of another |
| `rules` | `[{"when": {"reason": "ATM", "direction": "DR"}, "set": {"kind": "WITHDRAW"}}]`, applied in order |

## Dates

`date` and `time` are joined with a space and parsed with the first pattern that reads all of it, so list
the variant with time first: `["dd/MM/yy HH:mm", "dd/MM/yy"]`. Use `yy`, not `yyyy`: `yy` also reads
four-digit years. Without a date, the SMS's own time is used.

## Samples

```json
{
  "sender": "MPESA",
  "text": "…",
  "source": "https://…",
  "same": ["Pasted"],
  "notFrom": ["MTN"],
  "expect": {"template": "received", "direction": "CR", "amount": "1500.00", "balance": "2345.50",
             "party": "JOHN DOE", "occurredAt": "2026-02-03 09:15"}
}
```

- `expect: null` means the message must not be journaled.
- Amounts are decimal strings in major units. Fields left out aren't checked.
- Other keys: `id`, `idPrefix`, `kind`, `fee`, `phone`, `reason`, `account`, `alert`, `currency`,
  `provider`, `category`, `displayName`, `feeNotice`.
- `same`: senders that must give exactly the same result. `notFrom`: senders that must give nothing.
- Use real messages with personal data replaced by same-shape placeholders (`JOHN DOE`, zeros).
