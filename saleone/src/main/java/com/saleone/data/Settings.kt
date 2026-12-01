package com.saleone.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val theme: String = "royal_blue",
    val onboarded: Boolean = false,
    val businessName: String = "Sale One",
    val phone: String = "",
    val city: String = "Islamabad",
    val deliveryText: String = "Poore Pakistan mein delivery",
    // Pricing defaults (paisa / basis points)
    val deliveryCost: Long = 35_000,      // Rs 350
    val packaging: Long = 5_000,          // Rs 50
    val codFeeBp: Long = 400,             // 4% courier COD charges
    val targetMarginBp: Long = 1_200,     // 12% profit on sale price
    val minProfit: Long = 50_000,         // Rs 500
    val returnRiskBp: Long = 1_000,       // 10% chance of return
    val roundStep: Long = 10_000,         // round to Rs 100
    val end99: Boolean = true,            // 24,999 style endings
    // Price watch
    val watchHours: Int = 12,
    val alertThresholdBp: Long = 100,     // notify on >= 1% change
    val staleDays: Int = 14,
    // Catalogue
    val catalogueTitle: String = "Product Catalogue",
    val catalogueFooter: String = "Cash on Delivery • Order ke liye WhatsApp karein",
    val watermark: String = "",
    val listingLanguage: String = "UR",
    /** App text language: EN or UR (Roman Urdu) */
    val uiLanguage: String = "EN",
    /** Monthly profit goal (paisa) */
    val monthlyTarget: Long = 10_000_000,
    val posterBadge: String = "Mega Sale",
    /** Monthly profit goal in US dollars (whole dollars). */
    val usdGoal: Int = 700,
    /** Rupees per 1 USD, stored as paisa (Rs 280 = 28_000). Update in settings. */
    val usdRate: Long = 28_000,
    /** Days per month you plan to work. */
    val workDays: Int = 26,
    /** Hour for the morning plan notification (0-23), or -1 = off. */
    val dailyHour: Int = 9,
    /** Sync tracked competitor catalogues in the background. */
    val intelAuto: Boolean = true
) {
    /** The USD goal converted to paisa. */
    val goalPaisa: Long get() = usdGoal.toLong() * usdRate
}

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("saleone_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state.asStateFlow()
    val current: AppSettings get() = _state.value

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            theme = prefs.getString("theme", d.theme) ?: d.theme,
            onboarded = prefs.getBoolean("onboarded", d.onboarded),
            businessName = prefs.getString("businessName", d.businessName) ?: d.businessName,
            phone = prefs.getString("phone", d.phone) ?: d.phone,
            city = prefs.getString("city", d.city) ?: d.city,
            deliveryText = prefs.getString("deliveryText", d.deliveryText) ?: d.deliveryText,
            deliveryCost = prefs.getLong("deliveryCost", d.deliveryCost),
            packaging = prefs.getLong("packaging", d.packaging),
            codFeeBp = prefs.getLong("codFeeBp", d.codFeeBp),
            targetMarginBp = prefs.getLong("targetMarginBp", d.targetMarginBp),
            minProfit = prefs.getLong("minProfit", d.minProfit),
            returnRiskBp = prefs.getLong("returnRiskBp", d.returnRiskBp),
            roundStep = prefs.getLong("roundStep", d.roundStep),
            end99 = prefs.getBoolean("end99", d.end99),
            watchHours = prefs.getInt("watchHours", d.watchHours),
            alertThresholdBp = prefs.getLong("alertThresholdBp", d.alertThresholdBp),
            staleDays = prefs.getInt("staleDays", d.staleDays),
            catalogueTitle = prefs.getString("catalogueTitle", d.catalogueTitle) ?: d.catalogueTitle,
            catalogueFooter = prefs.getString("catalogueFooter", d.catalogueFooter) ?: d.catalogueFooter,
            watermark = prefs.getString("watermark", d.watermark) ?: d.watermark,
            listingLanguage = prefs.getString("listingLanguage", d.listingLanguage) ?: d.listingLanguage,
            uiLanguage = prefs.getString("uiLanguage", d.uiLanguage) ?: d.uiLanguage,
            monthlyTarget = prefs.getLong("monthlyTarget", d.monthlyTarget),
            posterBadge = prefs.getString("posterBadge", d.posterBadge) ?: d.posterBadge,
            usdGoal = prefs.getInt("usdGoal", d.usdGoal),
            usdRate = prefs.getLong("usdRate", d.usdRate),
            workDays = prefs.getInt("workDays", d.workDays),
            dailyHour = prefs.getInt("dailyHour", d.dailyHour),
            intelAuto = prefs.getBoolean("intelAuto", d.intelAuto)
        )
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val s = transform(_state.value)
        prefs.edit()
            .putString("theme", s.theme)
            .putBoolean("onboarded", s.onboarded)
            .putString("businessName", s.businessName)
            .putString("phone", s.phone)
            .putString("city", s.city)
            .putString("deliveryText", s.deliveryText)
            .putLong("deliveryCost", s.deliveryCost)
            .putLong("packaging", s.packaging)
            .putLong("codFeeBp", s.codFeeBp)
            .putLong("targetMarginBp", s.targetMarginBp)
            .putLong("minProfit", s.minProfit)
            .putLong("returnRiskBp", s.returnRiskBp)
            .putLong("roundStep", s.roundStep)
            .putBoolean("end99", s.end99)
            .putInt("watchHours", s.watchHours)
            .putLong("alertThresholdBp", s.alertThresholdBp)
            .putInt("staleDays", s.staleDays)
            .putString("catalogueTitle", s.catalogueTitle)
            .putString("catalogueFooter", s.catalogueFooter)
            .putString("watermark", s.watermark)
            .putString("listingLanguage", s.listingLanguage)
            .putString("uiLanguage", s.uiLanguage)
            .putLong("monthlyTarget", s.monthlyTarget)
            .putString("posterBadge", s.posterBadge)
            .putInt("usdGoal", s.usdGoal)
            .putLong("usdRate", s.usdRate)
            .putInt("workDays", s.workDays)
            .putInt("dailyHour", s.dailyHour)
            .putBoolean("intelAuto", s.intelAuto)
            .apply()
        _state.value = s
    }

    /** Monotonic counters for SKU / order codes (never reused even after delete). */
    @Synchronized
    fun nextSeq(key: String): Long {
        val n = prefs.getLong(key, 0L) + 1
        prefs.edit().putLong(key, n).commit()
        return n
    }

    @Synchronized
    fun ensureSeqAtLeast(key: String, value: Long) {
        if (prefs.getLong(key, 0L) < value) prefs.edit().putLong(key, value).commit()
    }
}
