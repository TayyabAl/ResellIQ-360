# Sale One

Separate Android app in this repo (`saleone/` module, package `com.tayyab.saleone`). ResellIQ 360 (`app/`) is untouched and installs side by side.

**Download:** GitHub → Releases → latest `Sale One v1.0.N` → `SaleOne-v1.0.N.apk`. Every new build installs as an update (fixed signing key in `saleone/keystore`).

## What it does
- **Sourcing** — paste/share a product link, or open any site in the in-app browser and tap *Product import* (works on JavaScript sites like Daraz because it reads the rendered page). Every product gets a SKU (`SO-0001`).
- **Compare** — several sources per product, cheapest highlighted, price-history chart, one-tap search on all saved sites + FB Marketplace.
- **Pricing engine** — cost + delivery + packing + COD % + return risk → break-even, minimum price, Competitive / Recommended / Premium (…999 endings), market-price undercut with warning.
- **Price watch** — background check every 3/6/12/24 h. Shopify stores (Japan Electronics, Bismillah…) are read from their public product JSON (exact price + compare-at); others from page metadata. Notifications for price up/down, out of stock, loss risk ("price update karein") and old listings.
- **FB Kit** — title, price, category & condition dropdowns, Roman Urdu / English description, tags, location, copy buttons, 1080×1080 images saved to `Pictures/SaleOne/<SKU>`, "Listed" tracking + renew.
- **Trend Radar** — Deal Scanner (biggest discounts across a Shopify store; Daraz keyword deals with "sold" counts), sale pages, FB Marketplace / Ad Library search, Idea board with a trend score.
- **Images** — clean-image finder (long-press an image in the browser to add it), gallery import, price card, plain-background cleanup, collage, your own watermark.
- **Catalogue** — A4 PDF (Classic / Dark premium / Compact) and image cards, showing only your price.
- **Orders & COD** — order entry, courier + tracking, status flow, COD pending/received, real profit, WhatsApp the customer.
- **8 themes** — Midnight Gold, Ocean Neon, Emerald Pro, Royal Purple, Sunset Coral, AMOLED Black, Clean Light, Rose Light.

Not included by design: removing other stores' logos/watermarks from their images, and any captcha/bot-protection bypass.

CI: `.github/workflows/saleone.yml` (logs on branch `ci-logs-saleone`).

Prepared by Tayyab Shoukat | Business Intelligence


## Specification map (v1.1 — Round 1)

| Spec module | Where in Sale One |
|---|---|
| Home dashboard | Home tab: KPI grid, attention list, best deals, recent discoveries, 6-month revenue, category & supplier performance, recent activity — all from the local database |
| Discover | Discover tab: keyword → category intelligence → matching supplier websites (Shopify / Daraz adapters) → deal score; link → listing wizard; database search; recent searches |
| Deal score | `domain/DealScore.kt` — discount 30, margin 25, demand 20, supplier 15, competition 10. Demand counts only when the website shows sold numbers |
| Duplicate detection | `Repository.findDuplicates` — exact / probable / variant; wizard asks: open existing, add as supplier price, or create new |
| Products studio | Products tab board (Draft → Ready → Live → Sold), listing wizard, product detail tabs |
| FB listing builder | Wizard step 4 + FB Kit tab; description styles Professional / Sales-focused / Short |
| Sales | Sales tab: leads, orders, COD, quick replies |
| Manage | Catalogue Studio, Suppliers & websites, Category manager, Pricing / Business settings, Backup & restore, CSV export, Activity log, Help, About |
| Offline-first | Room database (v3 migration adds categories, activity log, product category + permanent UUID) |

Design notes: IDs stay `Long` with a permanent `uuid` column on products (safe for backups/sync); manual dependency container instead of Hilt to keep the APK small and fast on Redmi 9C.

Next rounds: image versions & quality analysis, extended order/listing statuses and customers, COD reconciliation, deal-score settings, more tests.
