# BUILD_STATUS — ResellIQ 360

_Last updated: 21 Nov 2026 · CI run 3 · commit 3cc4bf4_
CI logs for every run are pushed to the `ci-logs` branch (`STATUS.txt`, `tests.txt`, `test.log`, `lint.log`, `build.log`, lint report).

## Build result
| Check | Result |
|---|---|
| Clean CI build (GitHub Actions, JDK 17, AGP 8.7.3, Kotlin 2.0.21) | ✅ success |
| Unit tests (`testDebugUnitTest`, incl. Robolectric DB tests) | ✅ 42 passed, 0 failed |
| Android lint (`lintDebug`) | ✅ 0 errors, 18 warnings |
| Debug APK | ✅ 32 MB (unminified) |
| Release APK (R8 minified + resource shrinking) | ✅ 3.8 MB — published as GitHub Release `v1.0.3` |
| minSdk 29 (Android 10) / targetSdk 35 | ✅ configured |
| Run on a real Redmi 9C / emulator | ⏳ **not yet verified** — no device/emulator in the build environment |

## Completed modules (code + wiring)
- Dashboard — live counts from Room, zero states, 6-month expected vs realized chart, recent products/orders, search, quick actions
- Universal URL importer — validation, OkHttp fetch, JSON-LD → Open Graph → HTML → Shopify/WooCommerce/Daraz adapters, CAPTCHA/403 detection (no bypass), manual fallback, share-intent import, duplicate detection (URL / brand+model / title similarity)
- Product review & library — editable form with field sources, image selection, RSQ-YYYY-NNNNNN codes, paging, filters, archive instead of delete when orders exist
- Brand manager — auto-detection, add/edit/safe delete, authorised logo, product count, avg supplier cost, avg selling price & profit from orders
- Image Studio — downloads via WorkManager (resumable .part files, retry), brand-wise folders, rotate, aspect & inset crop, resize, compress, JPG/PNG/WEBP convert, plain-background cleanup, new-background composition, thumbnails, dHash duplicate finder, marketplace 1080px copies, save to gallery, share, storage report & cleanup (originals never auto-deleted), watermark policy (no removal)
- Profit engine — all cost inputs, COD/payment % fees, return provision, delivery included vs customer-pays (no double counting), margin, markup, break-even, price for target profit / margin, Competitive/Recommended/Premium suggestions, manual competitor prices, cost profiles, saved calculations
- Price intelligence — multiple sources per product, landed cost, lowest verified per variant, outdated/unavailable labels, price history
- Listing Studio — English & Roman Urdu templates (editable), never invents warranty/stock/authenticity, copy title/desc/price, preview, open Facebook Marketplace (manual), share text, published URL/date
- Orders — multi-item orders, validated status machine, status history, WhatsApp/call shortcuts
- Courier Manager — courier profiles (no passwords), tracking URL templates, shipments auto-created on dispatch, manual status; `CourierApiClient` interface for future official APIs
- COD Reconciliation — settlement auto-created on Delivered/Returned, deductions, actual remittance, difference, disputed, filters (status/courier/date/search); delivered COD never counted as cash before remittance
- Suppliers — full profiles, user rating, linked to products & price history
- Reports — daily/monthly sales, product/brand/supplier profitability, courier costs, COD pending, return & cancellation rates, expected vs realized, expenses, CSV export (SAF + copy in ResellIQ360/Reports)
- Trend Radar (extra) — log ads seen on Instagram/Facebook via Share, Meta Ad Library / Marketplace / Daraz / TikTok Creative Center shortcuts, user-data trend score
- Settings — dark/light/system theme, pricing margins, listing templates & delivery text, backup/restore (zip via SAF), sample data load/remove, privacy info

## Known limitations
- **Not yet run on a physical device.** All logic is unit-tested and the APK builds, but UI flows must be checked on the Redmi 9C.
- Many Pakistani stores (e.g. Daraz) render products with JavaScript or block bots → those links fall back to manual entry by design.
- Background removal only works on plain/near-uniform backgrounds; otherwise the app says it is not supported for that image.
- Crop is preset ratios + inset sliders (no free-hand drag handles).
- Courier integration is manual; no official courier API is connected yet.
- Trend Radar does not scrape Facebook/Instagram; it opens the official Ad Library and scores what the user records.
- Database is protected by app-private storage + `allowBackup=false`; it is not encrypted (SQLCipher would add ~5 MB).
- App settings are stored in the Room `app_settings` table; DataStore is included but not used.
- Migration tests: schema v1 only — current test verifies the file DB reopens with the explicit migrations list (no destructive fallback). Add `MigrationTestHelper` tests with the first v2 migration.
- Release APK is signed with the debug key unless `RIQ_KEYSTORE_*` secrets are set.

## Build errors
None in the latest run. (Runs 1–2 failed on two compile errors — `Result` return type and JVM signature clashes — both fixed.)

## Next development task
1. Install `v1.0.3` on the Redmi 9C and walk through: import → review → images → profit → listing → order → dispatch → deliver → COD settlement → report.
2. Fix any device-specific UI issues found.
3. Add first-run onboarding and an optional app lock (PIN/biometric).
