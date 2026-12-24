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

MomoBook reads mobile money and bank SMS on your phone and turns them into a debit/credit journal with insights. Nothing is uploaded.

**[Website](https://henryhale.github.io/momobook/)** · **[Google Play](https://play.google.com/store/apps/details?id=com.momobook.app)** · **[APK](https://github.com/henryhale/momobook/releases/latest)** · **[Privacy](https://henryhale.github.io/momobook/privacy.html)**

## Supported messages

<details>
<summary>155 networks and banks in 35 countries</summary>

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

>\* Experimental: built from few or reconstructed sample messages, so some formats may be missed.

</details>

> [!IMPORTANT]
> 
> Something missing? [Open an issue](https://github.com/henryhale/momobook/issues) with a few sample messages, personal details removed, or [add a provider](app/src/main/assets/providers/README.md) as a JSON file.

## Build

Needs JDK 21 and the Android SDK.

```bash
./gradlew assembleDebug       # debug APK
./gradlew testDebugUnitTest   # unit tests
```

If your JDK 21 isn't at the path in `gradle.properties`, add `-Dorg.gradle.java.home="$JAVA_HOME"`.

## License

[Apache 2.0](LICENSE). Not affiliated with any mobile network or bank.
