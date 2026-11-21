package com.reselliq360

import com.reselliq360.core.network.BrandDetector
import com.reselliq360.core.network.FieldSource
import com.reselliq360.core.network.HttpClient
import com.reselliq360.core.network.ProductExtractor
import com.reselliq360.core.network.ShopifyAdapter
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ExtractorTest {

    private val jsonLdPage = """
        <html><head><title>Ignore me | Shop</title>
        <script type="application/ld+json">
        {"@context":"https://schema.org","@graph":[{"@type":"WebPage","name":"x"},{
          "@type":"Product","name":"Galaxy Buds FE","brand":{"@type":"Brand","name":"Samsung"},
          "sku":"SM-R400","model":"R400","description":"<p>Rich <b>sound</b></p>",
          "image":["https://cdn.shop.pk/img/buds1.jpg",{"url":"/img/buds2.jpg"}],
          "offers":[{"@type":"Offer","price":"12999","priceCurrency":"PKR","availability":"https://schema.org/InStock"},
                    {"@type":"Offer","price":"11,499.00","priceCurrency":"PKR"}],
          "additionalProperty":[{"name":"Battery","value":"21h"}]
        }]}
        </script>
        <meta property="og:title" content="OG title should lose">
        </head><body><img src="/logo.png"></body></html>
    """.trimIndent()

    @Test fun jsonLdHasPriority() {
        val p = ProductExtractor.parse(jsonLdPage, "https://www.shop.pk/products/buds")
        assertEquals("Galaxy Buds FE", p.title)
        assertEquals("Samsung", p.brand)
        assertEquals("SM-R400", p.sku)
        assertEquals(1149900L, p.pricePaisa)          // lowest offer
        assertEquals("PKR", p.currency)
        assertEquals("Rich sound", p.description)
        assertEquals("InStock", p.availability)
        assertEquals(listOf("https://cdn.shop.pk/img/buds1.jpg", "https://www.shop.pk/img/buds2.jpg"), p.images)
        assertEquals("Battery" to "21h", p.specs.first())
        assertEquals(FieldSource.JSON_LD, p.sources["title"])
        assertTrue(p.methodsUsed.contains("JSON-LD"))
    }

    @Test fun fallsBackToOpenGraphAndHtml() {
        val html = """
            <html><head><title>Anker 20W Charger - Buy Online | Gadgets.pk</title>
            <meta property="og:title" content="Anker 20W USB-C Charger">
            <meta property="og:image" content="https://gadgets.pk/i/anker.jpg">
            <meta property="product:price:amount" content="2,950">
            <meta name="description" content="Fast charging adapter.">
            </head><body><h1>Anker 20W USB-C Charger</h1>
            <table><tr><th>Output</th><td>20W</td></tr><tr><th>Warranty</th><td>12 months</td></tr></table>
            </body></html>
        """.trimIndent()
        val p = ProductExtractor.parse(html, "https://gadgets.pk/anker-20w")
        assertEquals("Anker 20W USB-C Charger", p.title)
        assertEquals(295000L, p.pricePaisa)
        assertEquals("PKR", p.currency)
        assertEquals("Anker", p.brand)                 // detected from title
        assertEquals("12 months", p.warranty)
        assertTrue(p.specs.contains("Output" to "20W"))
        assertEquals(FieldSource.OPEN_GRAPH, p.sources["title"])
        assertEquals(FieldSource.HTML_META, p.sources["specs"])
    }

    @Test fun emptyPageHasNoUsefulData() {
        val p = ProductExtractor.parse("<html><head></head><body><p>hello</p></body></html>", "https://x.pk/a")
        assertFalse(p.hasUsefulData)
    }

    @Test fun malformedJsonLdIsIgnored() {
        val p = ProductExtractor.parse("<html><head><script type='application/ld+json'>{broken</script><meta property='og:title' content='Thing'></head></html>", "https://x.pk/a")
        assertEquals("Thing", p.title)
    }

    @Test fun filtersIconImages() {
        assertFalse(ProductExtractor.isLikelyProductImage("https://x.pk/static/logo.png"))
        assertFalse(ProductExtractor.isLikelyProductImage("https://x.pk/a.svg"))
        assertTrue(ProductExtractor.isLikelyProductImage("https://x.pk/p/main-photo.jpg"))
    }

    @Test fun shopifyJson() {
        val j = JSONObject("""{"title":"Smart Watch Ultra","vendor":"Zero","price":899900,"available":true,
            "images":["//cdn.shopify.com/a.jpg"],"variants":[{"title":"Black","price":899900},{"title":"Orange","price":949900}]}""")
        val p = ShopifyAdapter.parseShopifyJson(j)
        assertEquals("Zero", p.brand)
        assertEquals(899900L, p.pricePaisa)
        assertEquals("https://cdn.shopify.com/a.jpg", p.images.first())
        assertEquals(listOf("Black" to 899900L, "Orange" to 949900L), p.variants)
    }

    @Test fun detectsChallengePages() {
        assertTrue(HttpClient.looksLikeChallenge("<title>Attention Required! | Cloudflare</title>"))
        assertTrue(HttpClient.looksLikeChallenge("<div class='g-recaptcha'></div> captcha"))
        assertFalse(HttpClient.looksLikeChallenge("<html>normal product page</html>"))
    }

    @Test fun brandDetection() {
        assertEquals("Xiaomi", BrandDetector.detect("Redmi Buds 4 Active"))
        assertEquals("Audionic", BrandDetector.detect("New Audionic Airbud 550"))
        assertEquals("MyBrand", BrandDetector.detect("MyBrand Fan 12", listOf("MyBrand")))
        assertNull(BrandDetector.detect("Generic wireless mouse"))
    }
}
