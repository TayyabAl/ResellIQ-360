package com.saleone

import com.saleone.core.Money
import com.saleone.core.net.DealScanner
import com.saleone.core.net.PriceChecker
import com.saleone.data.AppSettings
import com.saleone.data.OrderEntity
import com.saleone.data.OrderStatus
import com.saleone.data.ProductEntity
import com.saleone.domain.ListingKitBuilder
import com.saleone.domain.OrderMath
import com.saleone.domain.PricingEngine
import com.saleone.domain.PricingInput
import com.saleone.domain.TrendScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PricingEngineTest {
    private val base = PricingInput(
        cost = Money.rupees(20_000), delivery = Money.rupees(350), packaging = Money.rupees(50),
        codFeeBp = 400, returnRiskBp = 1_000, targetMarginBp = 1_200, minProfit = Money.rupees(500),
        roundStep = Money.rupees(100), end99 = true
    )

    @Test fun returnProvisionIsRiskTimesTwoWayDelivery() {
        // 10% of (2 × 350) = 70
        assertEquals(Money.rupees(70), PricingEngine.returnProvision(base))
        assertEquals(Money.rupees(20_000 + 350 + 50 + 70), PricingEngine.fixedCost(base))
    }

    @Test fun breakEvenGivesZeroProfit() {
        val be = PricingEngine.priceForProfit(0, base)
        val p = PricingEngine.profitAt(be, base)
        assertTrue("profit at break-even should be ~0 but was $p", p in 0L..100L)
    }

    @Test fun recommendedMeetsMarginAndMinProfit() {
        val r = PricingEngine.calculate(base)
        assertTrue(r.recommended.profit >= base.minProfit)
        assertTrue(r.recommended.marginBp >= base.targetMarginBp - 20)
        assertEquals(3, r.options.size)
        assertTrue(r.options.all { it.price >= r.minimumPrice - 100 })
        assertNull(r.warning)
    }

    @Test fun prettyPriceEndsWith999() {
        assertEquals(Money.rupees(24_999), PricingEngine.prettyPrice(Money.rupees(24_930), Money.rupees(100), true, 0))
        assertEquals(Money.rupees(25_000), PricingEngine.prettyPrice(Money.rupees(24_930), Money.rupees(100), false, 0))
        // never goes below the floor
        assertEquals(Money.rupees(25_000), PricingEngine.prettyPrice(Money.rupees(25_000), Money.rupees(100), true, Money.rupees(25_000)))
    }

    @Test fun lowMarketPriceGivesWarning() {
        val r = PricingEngine.calculate(base.copy(marketPrice = Money.rupees(20_100)))
        assertNotNull(r.warning)
        assertTrue(r.options.first { it.key == "COMP" }.profit >= base.minProfit)
    }

    @Test fun competitiveUndercutsMarket() {
        val r = PricingEngine.calculate(base.copy(marketPrice = Money.rupees(30_000)))
        val comp = r.options.first { it.key == "COMP" }
        assertTrue(comp.price < Money.rupees(30_000))
    }
}

class OrderMathTest {
    @Test fun deliveredProfit() {
        val o = OrderEntity(code = "ORD-0001", qty = 2, salePrice = Money.rupees(1_000), costPrice = Money.rupees(700),
            deliveryCost = Money.rupees(200), codFee = Money.rupees(80), packaging = Money.rupees(20), status = OrderStatus.DELIVERED)
        assertEquals(Money.rupees(300), OrderMath.actualProfit(o))
        assertEquals(Money.rupees(2_000), OrderMath.codDue(o))
    }

    @Test fun returnedIsLoss() {
        val o = OrderEntity(code = "X", status = OrderStatus.RETURNED, returnLoss = Money.rupees(450))
        assertEquals(-Money.rupees(450), OrderMath.actualProfit(o))
    }
}

class TrendTest {
    @Test fun parseSold() {
        assertEquals(1200, TrendScore.parseSold("1.2K sold"))
        assertEquals(35, TrendScore.parseSold("35 sold"))
        assertEquals(0, TrendScore.parseSold(""))
    }

    @Test fun scoreRewardsDiscountAndSales() {
        val plain = TrendScore.score(1000, null, "", 0, false)
        val hot = TrendScore.score(600, 1000, "2K sold", 1, true)
        assertTrue(hot > plain)
        assertTrue(hot <= 100)
    }
}

class ParserTest {
    @Test fun shopifyJsPicksVariantAndCompare() {
        val json = """{"title":"Air Fryer","price":2499000,"available":true,
            "variants":[{"id":11,"price":2499000,"compare_at_price":3190000,"available":true},{"id":22,"price":2699000,"compare_at_price":null,"available":true}]}"""
        val r = PriceChecker.parseShopifyJs(json, null)
        assertEquals(2499000L, r.price)
        assertEquals(3190000L, r.oldPrice)
        val v = PriceChecker.parseShopifyJs(json, "22")
        assertEquals(2699000L, v.price)
        assertNull(v.oldPrice)
    }

    @Test fun shopifyJsUrl() {
        assertEquals("https://x.pk/products/abc.js", PriceChecker.shopifyJsUrl("https://x.pk/products/abc?variant=1#top"))
        assertEquals("1", PriceChecker.variantId("https://x.pk/products/abc?variant=1"))
    }

    @Test fun shopifyProductsJson() {
        val json = """{"products":[{"title":"Toaster","handle":"toaster","vendor":"Anex",
            "images":[{"src":"//cdn.shopify.com/t.jpg"}],
            "variants":[{"price":"9000.00","compare_at_price":"11500.00","available":true}]}]}"""
        val list = DealScanner.parseShopifyProducts(json, "https://japanelectronics.com.pk", "JE")
        assertEquals(1, list.size)
        val d = list[0]
        assertEquals(Money.rupees(9000), d.price)
        assertEquals(Money.rupees(11500), d.oldPrice)
        assertEquals(21, d.discountPct)
        assertEquals("https://japanelectronics.com.pk/products/toaster", d.url)
        assertEquals("https://cdn.shopify.com/t.jpg", d.imageUrl)
    }

    @Test fun darazJson() {
        val json = """{"mods":{"listItems":[{"name":"Kettle","price":"1499","originalPrice":"2999",
            "itemUrl":"//www.daraz.pk/products/kettle-i1.html","image":"https://img/k.jpg","itemSoldCntShow":"1.5K sold","brandName":"No Brand"}]}}"""
        val list = DealScanner.parseDaraz(json)
        assertEquals(1, list.size)
        assertEquals("https://www.daraz.pk/products/kettle-i1.html", list[0].url)
        assertEquals(50, list[0].discountPct)
        assertEquals("1.5K sold", list[0].soldInfo)
    }
}

class ListingKitTest {
    @Test fun noInventedWarranty() {
        val p = ProductEntity(sku = "SO-0001", title = "Air Fryer 5L", brand = "Philips", myPrice = Money.rupees(24_999), specs = "Capacity: 5L")
        val kit = ListingKitBuilder.build(p, AppSettings(phone = "0300"), "UR")
        assertTrue(kit.title.startsWith("Philips"))
        assertTrue(kit.title.length <= ListingKitBuilder.TITLE_MAX)
        assertFalse(kit.description.contains("Warranty", ignoreCase = true))
        assertTrue(kit.description.contains("Rs 24,999"))
        assertEquals("24999", kit.price)
    }

    @Test fun warrantyOnlyWhenInSpecs() {
        val p = ProductEntity(sku = "SO-0002", title = "Kettle", specs = "Warranty: 1 year brand")
        assertTrue(ListingKitBuilder.build(p, AppSettings(), "EN").description.contains("1 year brand"))
    }
}

class FbOptionsTest {
    @Test fun suggestsCategory() {
        assertEquals("Appliances", com.saleone.domain.FbOptions.suggestCategory("Enviro Oven Toaster ETO-3500"))
        assertEquals("Mobile phones", com.saleone.domain.FbOptions.suggestCategory("Redmi 13C Smartphone 8GB"))
        assertEquals("Health & beauty", com.saleone.domain.FbOptions.suggestCategory("Philips Hair Straightener"))
    }

    @Test fun normalizesCondition() {
        assertEquals("Used - Like New", com.saleone.domain.FbOptions.normalizeCondition("Used – like new"))
        assertEquals("New", com.saleone.domain.FbOptions.normalizeCondition("New"))
    }

    @Test fun categoriesMatchFacebook() {
        val c = com.saleone.domain.FbOptions.categories
        assertTrue("Appliances" in c && "Electronics & computers" in c && "Jewelry & Accessories" in c && "Books, Movies & Music" in c)
    }
}

class DealScoreTest {
    @Test fun noDemandDataIsNotInvented() {
        val r = com.saleone.domain.DealScore.score(9_000_00, 12_000_00, 2000, "", 0, 0)
        assertTrue(!r.demandKnown)
        assertEquals(0, r.parts.first { it.first == "Demand" }.second)
    }

    @Test fun betterDealScoresHigher() {
        val good = com.saleone.domain.DealScore.score(7_000_00, 12_000_00, 2500, "2K sold", 5, 0).score
        val weak = com.saleone.domain.DealScore.score(12_000_00, null, 300, "", 2, 4).score
        assertTrue(good > weak)
        assertTrue(good in 0..100 && weak in 0..100)
    }
}

class CategoryIntelligenceTest {
    @Test fun detectsSubcategory() {
        var id = 1L
        val all = mutableListOf<com.saleone.data.CategoryEntity>()
        com.saleone.domain.DefaultCategories.tree.forEach { (parent, subs) ->
            val pid = id++
            all += com.saleone.data.CategoryEntity(id = pid, name = parent.first, keywords = parent.second)
            subs.forEach { sub -> all += com.saleone.data.CategoryEntity(id = id++, name = sub.first, parentId = pid, keywords = sub.second) }
        }
        val m = com.saleone.domain.CategoryIntelligence.detect("Anex air fryer 5L", all)
        assertTrue(m != null && m.parent == "Electronics")
    }
}

class GoalCoachTest {
    private val day = 24L * 60 * 60 * 1000

    @Test fun noHistoryUsesFallbackAndFlagsEstimate() {
        val p = com.saleone.domain.GoalCoach.plan(700L * 28_000, 26, emptyList(), emptyList(), fallbackProfit = 2_500_00)
        assertTrue(p.profitIsEstimate && p.conversionIsEstimate)
        assertEquals(0L, p.earned)
        // Rs 196,000 goal / Rs 2,500 per order = 79 orders
        assertEquals(79, p.ordersNeeded)
        assertTrue(p.ordersPerDay > 0)
    }

    @Test fun usesRealHistoryWhenAvailable() {
        val now = System.currentTimeMillis()
        val orders = (1..4).map {
            com.saleone.data.OrderEntity(id = it.toLong(), code = "ORD-$it", qty = 1, salePrice = 10_000_00, costPrice = 6_000_00,
                status = com.saleone.data.OrderStatus.DELIVERED, createdAt = now - day, updatedAt = now - day)
        }
        val p = com.saleone.domain.GoalCoach.plan(1_000_000_00, 26, orders, emptyList(), fallbackProfit = 1, now = now)
        assertTrue(!p.profitIsEstimate)
        assertEquals(4_000_00L, p.avgProfitPerOrder)
    }

    @Test fun verdicts() {
        val now = System.currentTimeMillis()
        val leads = (1..3).map { com.saleone.data.LeadEntity(id = it.toLong(), name = "B$it", productId = 7) }
        val hot = com.saleone.domain.GoalCoach.performance(7, now - 2 * day, emptyList(), leads, now)
        assertEquals(com.saleone.domain.Verdict.HOT_NO_SALE, hot.verdict)
        val cold = com.saleone.domain.GoalCoach.performance(8, now - 9 * day, emptyList(), leads, now)
        assertEquals(com.saleone.domain.Verdict.NO_INTEREST, cold.verdict)
    }
}

class TrendsParserTest {
    @Test fun parsesGoogleTrendsRss() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
            <rss xmlns:ht="https://trends.google.com/trending/rss" version="2.0"><channel>
            <item><title>air fryer</title><ht:approx_traffic>2000+</ht:approx_traffic><pubDate>Mon, 30 Nov 2026 10:00:00 +0500</pubDate>
            <ht:picture>https://example.com/a.jpg</ht:picture>
            <ht:news_item><ht:news_item_title>Best air fryers</ht:news_item_title><ht:news_item_url>https://example.com/n</ht:news_item_url><ht:news_item_source>Dawn</ht:news_item_source></ht:news_item></item>
            <item><title>cricket</title><ht:approx_traffic>20K+</ht:approx_traffic></item>
            </channel></rss>"""
        val items = com.saleone.core.net.Trends.parse(xml)
        assertEquals(2, items.size)
        assertEquals("air fryer", items[0].title)
        assertEquals(2000, items[0].trafficValue)
        assertEquals("Dawn", items[0].newsSource)
        assertEquals(20000, items[1].trafficValue)
    }

    @Test fun buildsResearchUrls() {
        assertTrue(com.saleone.core.net.Trends.adLibraryUrl("air fryer").contains("country=PK") )
        assertTrue(com.saleone.core.net.Trends.exploreUrl("air fryer").contains("geo=PK"))
    }
}

class ReportsTest {
    private fun order(id: Long, phone: String, name: String, status: String, sale: Long = 10_000_00) =
        com.saleone.data.OrderEntity(id = id, code = "ORD-$id", phone = phone, customerName = name, qty = 1, salePrice = sale, costPrice = 7_000_00, status = status)

    @Test fun groupsCustomersByPhone() {
        val orders = listOf(
            order(1, "0300-1234567", "Ali", com.saleone.data.OrderStatus.DELIVERED),
            order(2, "+92 300 1234567", "Ali Khan", com.saleone.data.OrderStatus.DELIVERED),
            order(3, "0333-0000000", "Sara", com.saleone.data.OrderStatus.PENDING)
        )
        val c = com.saleone.domain.Reports.customers(orders)
        assertEquals(2, c.size)
        val ali = c.first()
        assertTrue(ali.repeat)
        assertEquals(20_000_00L, ali.spent)
    }

    @Test fun weekStats() {
        val orders = listOf(order(1, "1", "A", com.saleone.data.OrderStatus.DELIVERED), order(2, "2", "B", com.saleone.data.OrderStatus.RETURNED))
        val r = com.saleone.domain.Reports.week(orders, emptyList(), emptyList())
        assertEquals(1, r.now.delivered)
        assertEquals(50, r.now.returnRatePct)
        assertEquals("new", com.saleone.domain.Reports.change(5, 0))
        assertEquals("+50%", com.saleone.domain.Reports.change(150, 100))
    }
}

class IntelEngineTest {
    @Test fun modelCodesMatchAcrossStores() {
        val a = com.saleone.domain.ModelCodes.extract("Westpoint Toaster WF - 2542")
        val b = com.saleone.domain.ModelCodes.extract("Westpoint Toaster WF-2542 4 Slice")
        assertTrue("WF2542" in a && "WF2542" in b)
        assertTrue(com.saleone.domain.ModelCodes.extract("Air Fryer 5.5L 1700W").isEmpty())
    }

    @Test fun parsesShopifyCatalogue() {
        val json = """{"products":[{"handle":"anex-ag-2017","title":"Anex Air Fryer AG-2017","vendor":"Anex","product_type":"Air Fryer",
            "images":[{"src":"//cdn.shopify.com/a.jpg"}],
            "variants":[{"price":"18999.00","compare_at_price":"22999.00","available":true,"sku":"AG2017"}]}]}"""
        val items = com.saleone.core.net.CatalogReader.parseShopify(json, "https://shop.pk")
        assertEquals(1, items.size)
        assertEquals(1_899_900L, items[0].price)
        assertEquals(2_299_900L, items[0].oldPrice)
        assertEquals("https://cdn.shopify.com/a.jpg", items[0].imageUrl)
    }

    @Test fun libraryGroupsByModel() {
        fun item(id: Long, site: Long, title: String, price: Long) = com.saleone.data.IntelItem(
            id = id, siteId = site, extKey = "k$id", title = title, brand = "Anex", category = "Air Fryer", url = "u$id", imageUrl = "", sku = "",
            modelKey = com.saleone.domain.ModelCodes.key(title), price = price, oldPrice = null, prevPrice = null, available = true,
            firstSeen = 0, lastSeen = 0, lastChangedAt = null, watch = false, productId = null, removed = false)
        val groups = com.saleone.domain.Library.build(listOf(item(1, 1, "Anex Air Fryer AG-2017", 19_000_00), item(2, 2, "Anex AG2017 Air Fryer 5L", 18_500_00)), emptyList())
        assertEquals(1, groups.size)
        assertEquals(2, groups[0].stores)
        assertEquals(18_500_00L, groups[0].low?.price)
    }
}
