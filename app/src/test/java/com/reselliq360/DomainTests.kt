package com.reselliq360

import com.reselliq360.core.common.*
import com.reselliq360.domain.calculators.*
import com.reselliq360.domain.usecases.ListingGenerator
import com.reselliq360.domain.usecases.ListingLanguage
import com.reselliq360.domain.usecases.ListingSource
import org.junit.Assert.*
import org.junit.Test

class MoneyTest {
    @Test fun parsesPakistaniFormats() {
        assertEquals(1299900L, Money.parseToPaisa("Rs. 12,999"))
        assertEquals(1299950L, Money.parseToPaisa("12,999.50"))
        assertEquals(120000L, Money.parseToPaisa("PKR 1,200"))
        assertEquals(150L, Money.parseToPaisa("1.5"))
        assertEquals(1234567800L, Money.parseToPaisa("12.345.678"))
        assertNull(Money.parseToPaisa("abc"))
        assertNull(Money.parseToPaisa(""))
        assertNull(Money.parseToPaisa(null))
    }

    @Test fun formatsWithGrouping() {
        assertEquals("Rs 12,999", Money.format(1299900))
        assertEquals("Rs 1,234,567.05", Money.format(123456705))
        assertEquals("-Rs 500", Money.format(-50000))
        assertEquals("—", Money.format(null))
        assertEquals("12999.50", Money.toEditText(1299950))
    }

    @Test fun percentagesUseBasisPoints() {
        assertEquals(4000L, Money.percentOf(100000, 400))   // 4% of Rs 1000 = Rs 40
        assertEquals(250L, Money.parsePercentToBp("2.5"))
        assertEquals("2.5%", Money.formatBp(250))
        assertEquals(500000L, Money.roundUp(499100, 1000))
    }
}

class UrlValidatorTest {
    @Test fun validatesUrls() {
        assertTrue(UrlValidator.validate("https://www.example.com/p/1") is UrlCheck.Valid)
        assertEquals("https://example.pk/x", (UrlValidator.validate("example.pk/x") as UrlCheck.Valid).url)
        assertTrue(UrlValidator.validate("") is UrlCheck.Invalid)
        assertTrue(UrlValidator.validate("ftp://x.com") is UrlCheck.Invalid)
        assertTrue(UrlValidator.validate("https://localhost/a") is UrlCheck.Invalid)
        assertTrue(UrlValidator.validate("not a url") is UrlCheck.Invalid)
        assertTrue(UrlValidator.validate("hello") is UrlCheck.Invalid)
    }

    @Test fun extractsUrlFromSharedText() {
        assertEquals("https://shop.pk/products/buds", UrlValidator.extractFirstUrl("Look at this! https://shop.pk/products/buds."))
        assertNull(UrlValidator.extractFirstUrl("no link here"))
    }

    @Test fun normalizesForDuplicates() {
        val a = UrlValidator.normalize("https://www.Shop.pk/products/Buds/?utm_source=fb&fbclid=123")
        val b = UrlValidator.normalize("https://shop.pk/products/buds")
        assertEquals(a, b)
        assertNotEquals(UrlValidator.normalize("https://shop.pk/p?id=1"), UrlValidator.normalize("https://shop.pk/p?id=2"))
    }
}

class NamesAndCodesTest {
    @Test fun sanitizesFolderNames() {
        assertEquals("Samsung_Electronics", Names.sanitizeFolder("Samsung Electronics!"))
        assertEquals("Other", Names.sanitizeFolder("  ***  "))
        assertEquals("Generic", Names.sanitizeFolder(null, "Generic"))
        assertFalse(Names.sanitizeFolder("../../etc").contains("/"))
    }

    @Test fun productCodes() {
        assertEquals("RSQ-2026-000001", ProductCodes.format(2026, 1))
        assertEquals(42L, ProductCodes.parseSequence("RSQ-2026-000042"))
        assertNull(ProductCodes.parseSequence("X-1"))
    }

    @Test fun titleSimilarity() {
        assertTrue(Similarity.jaccard("Anker 20W USB-C Charger", "Anker USB-C 20W Charger") > 0.85)
        assertTrue(Similarity.jaccard("Anker 20W Charger", "Samsung Galaxy A15") < 0.2)
    }
}

class ProfitCalculatorTest {
    private val base = ProfitInput(
        supplierPricePaisa = Money.rupees(2000), inboundShippingPaisa = Money.rupees(100), courierCostPaisa = Money.rupees(250),
        codFeeBp = 400, packagingPaisa = Money.rupees(50), advertisingPaisa = Money.rupees(200), sellingPricePaisa = Money.rupees(3500)
    )

    @Test fun totalCostAndProfit() {
        val r = ProfitCalculator.calculate(base)
        // COD fee 4% of 3500 = 140
        assertEquals(Money.rupees(140), r.codFeePaisa)
        assertEquals(Money.rupees(2000 + 100 + 250 + 140 + 50 + 200), r.totalCostPaisa)
        assertEquals(Money.rupees(3500 - 2740), r.netProfitPaisa)
        assertEquals(2171L, r.netMarginBp)      // 760/3500 = 21.71%
        assertEquals(2774L, r.markupBp)         // 760/2740 = 27.74%
    }

    @Test fun deliveryIsNeverDoubleCounted() {
        val included = ProfitCalculator.calculate(base.copy(deliveryMode = DeliveryMode.INCLUDED_IN_PRICE, customerDeliveryChargePaisa = Money.rupees(250)))
        val separate = ProfitCalculator.calculate(base.copy(deliveryMode = DeliveryMode.CUSTOMER_PAYS_SEPARATELY, customerDeliveryChargePaisa = Money.rupees(250)))
        // included: customer charge ignored
        assertEquals(Money.rupees(3500), included.netRevenuePaisa)
        // separate: revenue includes delivery once; courier cost stays a cost once
        assertEquals(Money.rupees(3750), separate.netRevenuePaisa)
        assertEquals(1, separate.lines.count { it.label == "Courier delivery" })
        // profit difference = delivery charge minus extra 4% COD fee on it (10)
        assertEquals(Money.rupees(240), separate.netProfitPaisa - included.netProfitPaisa)
    }

    @Test fun returnProvision() {
        val r = ProfitCalculator.calculate(base.copy(returnRateBp = 1000, returnChargePaisa = Money.rupees(200)))
        // 10% x (250 + 200 + 50) = 50
        assertEquals(Money.rupees(50), r.returnProvisionPaisa)
    }

    @Test fun breakEvenGivesZeroProfit() {
        val be = ProfitCalculator.calculate(base).breakEvenPricePaisa!!
        val r = ProfitCalculator.calculate(base.copy(sellingPricePaisa = be))
        assertTrue("profit at break-even should be ~0 but was ${r.netProfitPaisa}", r.netProfitPaisa in 0..2)
    }

    @Test fun targetMarginPrice() {
        val p = ProfitCalculator.priceForMargin(base, 2000)!!
        val r = ProfitCalculator.calculate(base.copy(sellingPricePaisa = p))
        assertTrue(r.netMarginBp!! in 1999..2001)
        val q = ProfitCalculator.priceForProfit(base, Money.rupees(500))!!
        assertTrue(ProfitCalculator.calculate(base.copy(sellingPricePaisa = q)).netProfitPaisa in Money.rupees(500)..Money.rupees(500) + 2)
    }

    @Test fun lossAndInvalidWarnings() {
        val r = ProfitCalculator.calculate(base.copy(sellingPricePaisa = Money.rupees(1000)))
        assertTrue(r.netProfitPaisa < 0)
        assertTrue(r.warnings.any { it.contains("loss") })
        val zero = ProfitCalculator.calculate(ProfitInput())
        assertNull(zero.netMarginBp)
        assertNull(ProfitCalculator.priceForMargin(base.copy(paymentFeeBp = 9000), 2000))
    }

    @Test fun recommendationsAreOrdered() {
        val s = PriceRecommender.suggest(base)
        assertEquals(listOf("Competitive", "Recommended", "Premium"), s.map { it.label })
        assertTrue(s[0].pricePaisa <= s[1].pricePaisa && s[1].pricePaisa <= s[2].pricePaisa)
        s.forEach { assertEquals(0L, it.pricePaisa % 1000) }
        val withComps = PriceRecommender.suggest(base, listOf(Money.rupees(3400), Money.rupees(3600), Money.rupees(3900)))
        assertTrue(withComps.all { it.profitPaisa > 0 })
    }

    @Test fun landedCostComparisonRespectsVariantsAndStaleness() {
        val now = 100L * 24 * 60 * 60 * 1000
        val offers = listOf(
            LandedCost.Offer("Black", 300000, true, now),
            LandedCost.Offer("White", 200000, true, now),          // different variant – not comparable
            LandedCost.Offer("Black", 250000, true, now - 30L * 24 * 60 * 60 * 1000), // stale
            LandedCost.Offer("Black", 280000, false, now),          // unavailable
            LandedCost.Offer("black ", 290000, true, now)
        )
        assertEquals(4, LandedCost.lowestVerified(offers, "Black", now))
    }
}

class CodAndOrdersTest {
    @Test fun reconcilesSettlement() {
        val pending = CodReconciler.reconcile(450000, 25000, 0, 1000, null)
        assertEquals(SettlementStatus.PENDING, pending.status)
        assertEquals(424000L, pending.expectedSettlementPaisa)
        assertEquals(424000L, pending.pendingPaisa)
        assertNull(pending.actualDifferencePaisa)

        val settled = CodReconciler.reconcile(450000, 25000, 0, 1000, 420000)
        assertEquals(SettlementStatus.SETTLED, settled.status)
        assertEquals(-4000L, settled.actualDifferencePaisa)
        assertEquals(0L, settled.pendingPaisa)

        assertEquals(SettlementStatus.DISPUTED, CodReconciler.reconcile(1, 0, 0, 0, 0, disputed = true).status)
    }

    @Test fun orderStatusTransitions() {
        assertTrue(OrderStatusMachine.canMove(OrderStatus.NEW_INQUIRY, OrderStatus.CONFIRMED))
        assertTrue(OrderStatusMachine.canMove(OrderStatus.DISPATCHED, OrderStatus.DELIVERED))
        assertTrue(OrderStatusMachine.canMove(OrderStatus.DELIVERED, OrderStatus.RETURNED))
        assertFalse(OrderStatusMachine.canMove(OrderStatus.NEW_INQUIRY, OrderStatus.DELIVERED))
        assertFalse(OrderStatusMachine.canMove(OrderStatus.CANCELLED, OrderStatus.CONFIRMED))
        assertFalse(OrderStatusMachine.canMove(OrderStatus.DELIVERED, OrderStatus.CANCELLED))
        assertTrue(OrderStatusMachine.next(OrderStatus.RETURNED).isEmpty())
        assertTrue(OrderStatusMachine.needsSettlement(OrderStatus.DELIVERED, 100))
        assertFalse(OrderStatusMachine.needsSettlement(OrderStatus.DELIVERED, 0))
        assertEquals(OrderStatus.NEW_INQUIRY, OrderStatus.from("garbage"))
    }

    @Test fun reportsSeparateExpectedAndRealized() {
        val items = listOf(ReportItem(1, "Buds", "Audionic", "Sup", 1, 450000, 300000))
        val orders = listOf(
            ReportOrder(1, "A", 1000, OrderStatus.DELIVERED, "TCS", 0, 0, 450000, items),
            ReportOrder(2, "B", 2000, OrderStatus.DISPATCHED, "TCS", 0, 0, 450000, items),
            ReportOrder(3, "C", 3000, OrderStatus.CANCELLED, "TCS", 0, 0, 450000, items),
            ReportOrder(4, "D", 4000, OrderStatus.RETURNED, "TCS", 0, 0, 450000, items)
        )
        val settlements = listOf(
            ReportSettlement(1, "TCS", 450000, 30000, 420000, 5000, SettlementStatus.SETTLED),
            ReportSettlement(4, "TCS", 0, 45000, -45000, 6000, SettlementStatus.SETTLED)
        )
        val s = ReportsCalculator.build(orders, settlements, expensesPaisa = 10000)
        assertEquals(300000L, s.expectedProfitPaisa)              // delivered + dispatched, 150000 each
        assertEquals(420000L - 300000L - 45000L, s.realizedProfitPaisa)
        assertEquals(5000L, s.returnRateBp)                       // 1 returned of 2 outcomes
        assertEquals(2500L, s.cancellationRateBp)
        assertEquals(s.realizedProfitPaisa - 10000, s.netRealizedAfterExpensesPaisa)
        assertEquals("Audionic", s.byBrand.first().name)
        assertEquals(2, s.byBrand.first().units)                  // returned & cancelled excluded
    }
}

class CsvAndTrendTest {
    @Test fun csvEscaping() {
        val csv = CsvWriter().row("a,b", "say \"hi\"", "=SUM(A1)", -5, null).toString()
        assertEquals("\"a,b\",\"say \"\"hi\"\"\",'=SUM(A1),-5,\r\n", csv)
    }

    @Test fun trendScoreRewardsStrongerSignals() {
        val now = 50L * 24 * 60 * 60 * 1000
        val weak = TrendScorer.score(TrendScorer.Signal(1, 0, 0, 0, now - 40L * 24 * 60 * 60 * 1000, now))
        val strong = TrendScorer.score(TrendScorer.Signal(10, 50, 45, 6, now, now))
        assertTrue(weak < 20)
        assertEquals(100, strong)
        assertEquals("Hot", TrendScorer.label(strong))
    }

    @Test fun imageHashDuplicates() {
        val g1 = IntArray(72) { it * 3 }
        val g2 = IntArray(72) { it * 3 + if (it == 5) 1 else 0 }
        val h1 = ImageHash.dHash(g1); val h2 = ImageHash.dHash(g2)
        assertTrue(ImageHash.isDuplicate(h1 or 1, h2 or 1))
        assertFalse(ImageHash.isDuplicate(0L, h2))
        assertEquals(64, ImageHash.hamming(0L, -1L))
    }
}

class ListingGeneratorTest {
    private val src = ListingSource(
        title = "Wireless Earbuds Pro", brand = "Audionic", model = "AB-100", description = "Great sound. Long battery.",
        specs = listOf("Bluetooth" to "5.3", "Battery" to "30h"), warranty = null, condition = "New",
        askingPricePaisa = 449900, deliveryInfo = null
    )

    @Test fun neverInventsWarrantyOrDelivery() {
        val g = ListingGenerator.generate(src)
        assertFalse(g.detailedDescription.contains("Warranty", true))
        assertFalse(g.detailedDescription.contains("Delivery:", true))
        assertFalse(g.detailedDescription.contains("original", true))
        assertTrue(g.detailedDescription.contains("Rs 4,499"))
        assertTrue(g.title.startsWith("Audionic"))
        assertEquals("Electronics > Audio", g.category)
    }

    @Test fun includesWarrantyOnlyWhenProvided() {
        val g = ListingGenerator.generate(src.copy(warranty = "6 months brand warranty"), ListingLanguage.ROMAN_URDU)
        assertTrue(g.detailedDescription.contains("6 months brand warranty"))
        assertTrue(g.detailedDescription.contains("Qeemat"))
    }

    @Test fun specsRoundTrip() {
        val specs = ListingGenerator.parseSpecs("Color: Black\n• Weight: 50g\nWaterproof")
        assertEquals(listOf("Color" to "Black", "Weight" to "50g", "Feature" to "Waterproof"), specs)
    }

    @Test fun titleIsLimited() {
        val long = ListingGenerator.title(src.copy(title = "x".repeat(150)))
        assertTrue(long.length <= 100)
    }
}
