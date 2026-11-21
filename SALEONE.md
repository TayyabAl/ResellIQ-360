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

Prepared by Tayyab Shoukat
