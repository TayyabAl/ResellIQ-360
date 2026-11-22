package com.saleone.domain

import com.saleone.data.CategoryEntity
import java.util.Locale

/** Default business categories from the Sale One specification, with match keywords. */
object DefaultCategories {
    /** parent -> list of (subcategory, keywords) */
    val tree: List<Pair<Pair<String, String>, List<Pair<String, String>>>> = listOf(
        ("Electronics" to "electronic,gadget") to listOf(
            "Smartphones" to "mobile,smartphone,phone,iphone,galaxy,redmi,infinix,tecno,oppo,vivo,realme",
            "Audio" to "audio,soundbar,home theater,woofer",
            "Earbuds" to "earbuds,earbud,airpods,tws,buds,wireless earphone",
            "Headphones" to "headphone,headphones,headset,earphone",
            "Speakers" to "speaker,bluetooth speaker,party box",
            "Accessories" to "charger,cable,power bank,cover,case,adapter,usb,smart watch,smartwatch",
            "Appliances" to "oven,toaster,microwave,fridge,refrigerator,freezer,washing,air conditioner,inverter ac,geyser,heater,dispenser,iron,vacuum,blender,juicer,kettle,fryer,cooker,chopper,grinder,mixer,fan,cooler,dryer,steamer,led tv,television"
        ),
        ("Fashion" to "fashion,clothing,wear") to listOf(
            "Ladies Dresses" to "dress,ladies,women,kurti,lawn,suit for women,abaya,frock",
            "Men's Clothing" to "men,shirt,kurta,shalwar,jeans,trouser,t-shirt,polo",
            "Winter Wear" to "jacket,hoodie,sweater,shawl,coat,winter",
            "Casual Wear" to "casual,tee,tshirt",
            "Formal Wear" to "formal,blazer,waistcoat"
        ),
        ("Footwear" to "footwear") to listOf(
            "Shoes" to "shoe,shoes,sneaker,joggers,boots",
            "Sandals" to "sandal,sandals",
            "Slippers" to "slipper,slippers,chappal,flip flop"
        ),
        ("Beauty" to "beauty") to listOf(
            "Skincare" to "skincare,serum,face wash,cream,moisturizer,sunblock",
            "Cosmetics" to "makeup,lipstick,foundation,mascara,cosmetic",
            "Personal Care" to "trimmer,shaver,straightener,hair dryer,epilator,perfume,body spray"
        ),
        ("Home" to "home") to listOf(
            "Kitchen" to "kitchen,cookware,pan,pot,knife,dinner set,utensil",
            "Furniture" to "sofa,table,chair,bed,wardrobe,furniture",
            "Storage" to "storage,organizer,rack,shelf,basket",
            "Decoration" to "decor,decoration,lamp,wall art,vase,curtain,rug"
        ),
        ("Kids" to "kids,children") to listOf(
            "Toys" to "toy,toys,lego,doll,puzzle,rc car",
            "Baby Products" to "baby,diaper,feeder,stroller,pram",
            "Clothing" to "kids dress,kids clothing,baby suit"
        ),
        ("Accessories" to "accessories") to listOf(
            "Watches" to "watch,wristwatch",
            "Bags" to "bag,backpack,handbag,wallet,purse",
            "Jewellery" to "jewellery,jewelry,ring,necklace,earring,bracelet"
        )
    )
}

data class CategoryMatch(val parent: String, val sub: String)

object CategoryIntelligence {
    private fun words(s: String) = " " + s.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ") + " "

    /** Finds the best parent/subcategory for a search phrase or product title. */
    fun detect(text: String, all: List<CategoryEntity>): CategoryMatch? {
        if (text.isBlank() || all.isEmpty()) return null
        val t = words(text)
        val parents = all.filter { it.parentId == null }.associateBy { it.id }
        var best: Pair<CategoryEntity, Int>? = null
        for (c in all.filter { it.parentId != null }) {
            val score = c.keywords.split(',').map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }
                .filter { k -> t.contains(" $k ") || t.contains(" ${k}s ") }.sumOf { it.length }
            if (score > 0 && (best == null || score > best.second)) best = c to score
        }
        best?.let { (c, _) -> return CategoryMatch(parents[c.parentId]?.name ?: "", c.name) }
        // parent-level keywords
        for (p in parents.values) {
            val hit = (p.keywords.split(',') + p.name).map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.any { t.contains(" $it ") }
            if (hit) return CategoryMatch(p.name, "")
        }
        return null
    }
}
