<p align="center">
  <img src="logo.svg" width="96" alt="MomoBook logo">
</p>

<h1 align="center">MomoBook</h1>

<p align="center">
  <a href="https://github.com/henryhale/momobook/actions/workflows/release.yml"><img src="https://github.com/henryhale/momobook/actions/workflows/release.yml/badge.svg" alt="Release build"></a>
  <a href="https://github.com/henryhale/momobook/releases/latest"><img src="https://img.shields.io/github/v/release/henryhale/momobook?label=download" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/platform-Android%208%2B-3DDC84?logo=android&logoColor=white" alt="Android 8+">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin + Jetpack Compose">
  <a href="LICENSE"><img src="https://img.shields.io/github/license/henryhale/momobook" alt="License: Apache 2.0"></a>
</p>

<p align="center">Offline journal and money tracker for Android, built from your messages.</p>

## Overview

For millions of people, mobile money and bank alerts are the main record of where their money goes, but that record is just a stream of SMS messages. They are hard to read back, easy to delete, and say nothing about your spending as a whole.

MomoBook reads those messages on your phone and turns them into a proper money journal:

- **Automatic journal:** deposits, payments, transfers, withdrawals, airtime, bundles and fees are recorded as debit/credit entries the moment an SMS arrives.
- **History that lasts:** every message is copied into the journal, so your records stay even if the SMS is deleted.
- **Insights:** spending by category, top payees, top sources and agents, cash flow, fees and balance trends, by range or by month.
- **Calendar:** income and expenses for each day, with a tap-through summary of that day.
- **Every wallet, dual SIM:** each wallet (per network and SIM, or per bank account) is tracked separately, with a combined view per currency.
- **Private by design:** everything is stored on your phone. Nothing is uploaded, and balances are hidden until you choose to show them.

## Supported messages

MomoBook reads mobile money and bank SMS from 155 networks and banks in 35 countries. It reads SMS only, not app notifications or email.

| Country | Currency | Networks and banks |
| --- | --- | --- |
| Bangladesh | BDT | Nagad, Rocket, bKash, BRAC Bank, City Bank, Standard Chartered |
| Brazil | BRL | Banco do Brasil, Bradesco, Caixa, Itaú, Santander |
| Cameroon | XAF | MTN MoMo, Orange Money |
| Colombia | COP | Nequi, Banco de Occidente, Bancolombia |
| DR Congo | USD | M-Pesa USD\* |
| Egypt | EGP | Vodafone Cash, CIB, NBE (Al Ahly) |
| Ethiopia | ETB | telebirr, M-PESA\*, CBE, Awash Bank\*, Bank of Abyssinia\*, Coopbank\*, Dashen Bank\*, CBE Birr\* |
| France | EUR | Caisse d'Epargne |
| Germany | EUR | Sparkasse, comdirect |
| Ghana | GHS | MTN MoMo, Telecel Cash |
| India | INR | Axis Bank, HDFC Bank, ICICI Bank, Kotak, SBI, PhonePe Wallet |
| Indonesia | IDR | BRI\*, OCBC\*, PermataBank |
| Italy | EUR | Fineco, Intesa Sanpaolo |
| Kenya | KES | M-PESA, Airtel Money\*, Co-op Bank\*, Equity Bank\*, I&M Bank\*, KCB\*, NCBA\*, StanChart\* |
| Malawi | MWK | Airtel Money, TNM Mpamba |
| Malaysia | MYR | CIMB, Maybank, Public Bank |
| Mozambique | MZN | M-Pesa, BCI\*, Millennium BIM |
| Nepal | NPR | Everest Bank, Laxmi Sunrise, Machhapuchchhre Bank, NMB Bank, Nabil Bank, Nepal Bank, Nepal SBI, Prime Commercial Bank, Siddhartha Bank |
| Nigeria | NGN | OPay, Access Bank, Ecobank\*, First Bank, GTBank, Jaiz Bank, Keystone Bank, Moniepoint, Stanbic IBTC\*, Standard Chartered, UBA\*, VFD (V Bank), Zenith Bank |
| Pakistan | PKR | Faysal Bank, Meezan Bank\* |
| Philippines | PHP | GCash, Maya, Smart Padala\* |
| Poland | PLN | Bank Millennium, Citi Handlowy, PKO BP, Santander Bank Polska, mBank |
| Rwanda | RWF | MTN MoMo |
| Saudi Arabia | SAR | Al Rajhi, Alinma, SAB, SNB\*, STC Bank |
| South Africa | ZAR | Absa\*, Capitec, FNB\* |
| Spain | EUR | Santander |
| Sri Lanka | LKR | BOC, ComBank, HNB, NDB, NSB\*, Sampath Bank |
| Tanzania | TZS | M-Pesa, Airtel Money, HaloPesa, Mixx by Yas, EzyPesa, Selcom Pesa, T-Pesa\*, CRDB, NMB |
| Thailand | THB | Bangkok Bank, KBank, Krungsri, Krungthai, SCB, TrueMoney |
| Turkey | TRY | DenizBank, Enpara.com, VakıfBank, Yapı Kredi, Ziraat Bankası, İş Bankası |
| Uganda | UGX | MTN, Airtel, Centenary, DTB, Stanbic |
| United Arab Emirates | AED | ADCB, Emirates Islamic, Emirates NBD, FAB, Liv., Mashreq |
| United States | USD | Bank of America, Capital One, Chase, Citi, Discover, Wells Fargo, Venmo |
| Vietnam | VND | BIDV, MB Bank, TPBank, Techcombank\*, VIB, Vietcombank, VietinBank\* |
| Zimbabwe | USD | EcoCash\* |

\* Experimental: built from few or reconstructed sample messages, so some formats may be missed.

The countries of your SIM are turned on by default; change them in **Settings › Countries**. Each wallet keeps its own currency, and totals are never mixed across currencies.

Missing your network or bank, or a message that isn't picked up? [Open an issue](https://github.com/henryhale/momobook/issues) with a few sample messages (remove any personal details first). Providers are plain JSON files, so adding one needs no code: see [`app/src/main/assets/providers/README.md`](app/src/main/assets/providers/README.md).

## Download

Get MomoBook on [Google Play](https://play.google.com/store/apps/details?id=com.momobook.app), or download the latest APK from [Releases](https://github.com/henryhale/momobook/releases/latest).

## License

[Apache 2.0](LICENSE). MomoBook is an independent project and is not affiliated with any mobile network or bank.
