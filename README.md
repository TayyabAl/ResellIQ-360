# ResellIQ 360

**Source Smart. Sell Better. Track Every Profit.**
Native Android app (Kotlin + Jetpack Compose) for product sourcing, pricing, image management, Facebook Marketplace listing preparation, orders, courier shipments and COD reconciliation — built for resellers in Pakistan (PKR), offline-first, tuned for low-end phones (Redmi 9C, Android 10, 3 GB RAM).

_Prepared by Tayyab Shoukat | Business Intelligence_

---

## Install the APK (phone only, no computer needed)

1. Open **https://github.com/TayyabAl/ResellIQ-360/releases/latest** on your phone.
2. Download **`ResellIQ360-v1.0.N.apk`** (not the `-debug` one).
3. Open the downloaded file. If Android asks, allow *Install unknown apps* for your browser/Files app
   (MIUI: Settings → Privacy protection → Special permissions → Install unknown apps).
4. Install and open **ResellIQ 360**.

Every push to `main` builds a new APK automatically (GitHub Actions) and publishes it as a new release.
Updates install over the previous version — data is kept.

> CI builds sign the release APK with the Android debug key unless signing secrets are configured
> (see *Release signing*). That is fine for personal installs; use your own key before publishing on Play Store.

## Main workflow

1. **Import Product** — paste a product URL, or *Share* a link from Chrome/Instagram/Facebook to ResellIQ.
   Extraction order: JSON-LD Product schema → Open Graph → HTML metadata → site adapters (Shopify, WooCommerce, Daraz) → manual entry.
   No login/CAPTCHA/paywall/anti-bot bypassing — restricted sites fall back to manual entry.
2. **Review** every field, pick the images you're allowed to use, save → product code `RSQ-2026-000001`.
3. **Image Studio** — crop, rotate, resize, compress, convert (JPG/PNG/WEBP), plain-background cleanup, new-background compositions, duplicate detection, 1080 px marketplace copies, save to gallery.
   Folders: `Android/data/com.reselliq360/files/ResellIQ360/Products/<Brand>/{Original,Edited,Marketplace}`. Watermarks are never removed.
4. **Profit Calculator** — full cost breakdown, COD/payment fees, return provision, delivery-included vs customer-pays (no double counting), break-even, target profit/margin prices, Competitive/Recommended/Premium suggestions.
5. **Listing Studio** — English or Roman Urdu text from verified data only, copy buttons, open Facebook Marketplace, share images, store published URL/date. Publishing is always manual.
6. **Orders** → **Courier Manager** → **COD Reconciliation** — status workflow with history, shipments, settlements; delivered COD only counts as cash after you record the remittance.
7. **Reports** — daily/monthly sales, product/brand/supplier profitability, courier costs, return & cancellation rates, expected vs realized profit, expenses, CSV export.
8. **Trend Radar** — log product ads you see on Instagram/Facebook (via Share), open Meta Ad Library / Marketplace / Daraz searches, and rank ideas by a score built from your own observations.

## Privacy

Local-first: no login, no cloud, no telemetry, no ads SDK, no analytics. Internet only for importing links and downloading chosen images. Backups go only where you choose (Settings → Backup). `allowBackup=false`.

## Project structure

```
app/src/main/java/com/reselliq360/
  core/      common (Money, URL, CSV, dates) · database · network (extractor, adapters, OkHttp) · storage (images, backup)
  data/      entities · dao · repositories · SampleData
  domain/    calculators (profit, pricing, COD, order states, reports, trend score) · usecases (listing generator)
  features/  dashboard · importer · products · brands · images · pricing · listings · orders · courier · cod · suppliers · reports · trends · settings
  navigation/ · ui/ (theme, components)
```
MVVM + repositories, Room (money stored as paisa `Long`, percentages as basis points), DataStore-free settings table, WorkManager for resumable image downloads, Coil, OkHttp, Jsoup. Business logic never lives in Composables.

## Build locally (Android Studio)

Open the folder in Android Studio (Ladybug or newer, JDK 17) → *Run*. Or:
```
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```
APKs: `app/build/outputs/apk/{debug,release}/`.

### Release signing
Set repository secrets / env vars `RIQ_KEYSTORE_PATH`, `RIQ_KEYSTORE_PASSWORD`, `RIQ_KEY_ALIAS`, `RIQ_KEY_PASSWORD`. No credentials are stored in the repo.

## Tests
JVM unit tests (`app/src/test`): money parsing, URL validation/normalisation, product extraction (JSON-LD/OG/HTML/Shopify, challenge detection), duplicate detection, profit/margin/markup/break-even/return provision, price suggestions, landed-cost comparison, COD reconciliation, order status transitions, reports, CSV export, trend score, image hashing; Robolectric DB tests for CRUD, order→settlement lifecycle, history protection, brand folders and DB reopen.

See **BUILD_STATUS.md** for current status and known limitations.
