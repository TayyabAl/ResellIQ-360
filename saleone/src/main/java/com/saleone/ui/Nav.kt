package com.saleone.ui

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.saleone.ui.screens.AboutScreen
import com.saleone.ui.screens.AlertsScreen
import com.saleone.ui.screens.HelpScreen
import com.saleone.ui.screens.ImageEditorScreen
import com.saleone.ui.screens.OnboardingScreen
import com.saleone.ui.screens.SplashOverlay
import com.saleone.ui.screens.BrowserScreen
import com.saleone.ui.screens.CatalogueScreen
import com.saleone.ui.screens.DealsScreen
import com.saleone.ui.screens.OrderEditScreen
import com.saleone.ui.screens.ProductEditScreen
import com.saleone.ui.screens.ProductDetailScreen
import com.saleone.ui.screens.ProductsScreen
import com.saleone.ui.screens.RadarScreen
import com.saleone.ui.screens.SettingsScreen
import com.saleone.ui.screens.SitesScreen

object Routes {
    const val HOME = "home"
    const val PRODUCTS = "products"
    const val RADAR = "radar"
    const val ORDERS = "orders"
    const val MORE = "more"
    const val ALERTS = "alerts"
    const val SETTINGS = "settings"
    const val SITES = "sites"
    const val CATALOGUE = "catalogue"
    const val HELP = "help"
    const val GALLERY = "gallery"
    const val PROFIT = "profit"
    const val VIEWER = "viewer"
    const val DISCOVER = "discover"
    const val PRODUCTS_ALL = "products_all"
    const val CATEGORIES = "categories"
    const val BACKUP = "backup"
    const val ACTIVITY = "activity"
    const val TRENDS = "trends"
    const val GOAL = "goal"
    const val WHATSAPP = "whatsapp"
    const val CUSTOMERS = "customers"
    const val REPORT = "report"
    fun reel(pid: Long) = "reel/$pid"
    const val INTEL = "intel"
    const val LIBRARY = "library"
    const val ADS = "ads"
    const val STORE = "store"
    const val POSTERS = "posters"
    fun libraryItem(key: String) = "library_item?key=${Uri.encode(key)}"
    fun adSpy(q: String) = "adspy?q=${Uri.encode(q)}"
    /** Poster Studio for product pid (0 = blank). */
    fun poster(pid: Long = 0) = "poster/$pid"

    /** New listing (pid = 0) or continue a draft. */
    fun wizard(pid: Long = 0, url: String = "") = "wizard/$pid?url=${Uri.encode(url)}"
    const val ABOUT = "about"
    const val ONBOARD = "onboard"

    /** Image studio: crop, rotate, AI background remover for one image of product [pid]. */
    fun editor(pid: Long, img: String) = "editor/$pid?img=${Uri.encode(img)}"

    fun product(id: Long) = "product/$id"
    /** id = 0 → new product; url → fetch it; draft = 1 → use app.pendingDraft */
    fun edit(id: Long = 0, url: String = "", draft: Boolean = false) = "edit/$id?url=${Uri.encode(url)}&draft=${if (draft) 1 else 0}"
    /** mode: "import" (default), "image" (pick images for product pid) */
    fun browser(url: String, mode: String = "import", pid: Long = 0) = "browser?url=${Uri.encode(url)}&mode=$mode&pid=$pid"
    fun order(id: Long = 0, pid: Long = 0) = "order/$id?pid=$pid"
    fun deals(siteId: Long, q: String = "") = "deals/$siteId?q=${Uri.encode(q)}"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", Icons.Outlined.Home),
    Tab(Routes.DISCOVER, "Discover", Icons.Outlined.Explore),
    Tab(Routes.PRODUCTS, "Products", Icons.Outlined.Storefront),
    Tab(Routes.ORDERS, "Sales", Icons.Outlined.ShoppingBag),
    Tab(Routes.MORE, "Manage", Icons.Outlined.Menu)
)

@Composable
fun AppRoot(sharedText: String?, openProduct: Long?, openSales: Boolean = false, onConsumed: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    val app = LocalApp.current
    val start = remember { if (app.settings.current.onboarded) Routes.HOME else Routes.ONBOARD }
    var splash by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(sharedText) {
        val url = com.saleone.core.UrlValidator.extractFirstUrl(sharedText)
        if (url != null) { nav.navigate(Routes.wizard(0, url)); onConsumed() }
        else if (sharedText != null) onConsumed()
    }
    LaunchedEffect(openSales) {
        if (openSales) { app.pendingSalesTab = 0; nav.switchTab(Routes.ORDERS); onConsumed() }
    }
    LaunchedEffect(app.pendingRoute) {
        app.pendingRoute?.let { r -> app.pendingRoute = null; nav.navigate(r) }
    }
    LaunchedEffect(openProduct) {
        if (openProduct != null && openProduct > 0) { nav.navigate(Routes.product(openProduct)); onConsumed() }
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (tabs.any { it.route == current }) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                        tabs.forEach { t ->
                            val sel = current == t.route
                            NavigationBarItem(
                                selected = sel,
                                onClick = { nav.switchTab(t.route) },
                                icon = {
                                    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                        Box(Modifier.width(22.dp).height(3.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
                                            .background(if (sel) com.saleone.ui.theme.LocalSaleTheme.current.line else Color.Transparent))
                                        androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
                                        Icon(t.icon, contentDescription = t.label)
                                    }
                                },
                                label = { Text(t.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = Color.Transparent,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { pad ->
        NavHost(nav, startDestination = start, modifier = Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            composable(Routes.ONBOARD) {
                OnboardingScreen {
                    nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARD) { inclusive = true } }
                }
            }
            composable(Routes.HELP) { HelpScreen(nav) }
            composable(Routes.ABOUT) { AboutScreen(nav) }
            composable(
                "editor/{pid}?img={img}",
                arguments = listOf(navArgument("pid") { type = NavType.LongType }, navArgument("img") { type = NavType.StringType; defaultValue = "" })
            ) {
                ImageEditorScreen(nav, it.arguments?.getLong("pid") ?: 0L, it.arguments?.getString("img").orEmpty())
            }
            composable(Routes.HOME) { com.saleone.ui.screens.DashboardScreen(nav) }
            composable(Routes.DISCOVER) { com.saleone.ui.screens.DiscoverScreen(nav) }
            composable(Routes.PRODUCTS) { com.saleone.ui.screens.ListingsScreen(nav) }
            composable(Routes.PRODUCTS_ALL) { ProductsScreen(nav) }
            composable(Routes.CATEGORIES) { com.saleone.ui.screens.CategoryManagerScreen(nav) }
            composable(Routes.BACKUP) { com.saleone.ui.screens.BackupScreen(nav) }
            composable(Routes.ACTIVITY) { com.saleone.ui.screens.ActivityScreen(nav) }
            composable(Routes.TRENDS) { com.saleone.ui.screens.TrendsScreen(nav) }
            composable(Routes.GOAL) { com.saleone.ui.screens.GoalScreen(nav) }
            composable(Routes.WHATSAPP) { com.saleone.ui.screens.WhatsAppKitScreen(nav) }
            composable(Routes.INTEL) { com.saleone.ui.screens.IntelScreen(nav) }
            composable(Routes.LIBRARY) { com.saleone.ui.screens.LibraryScreen(nav) }
            composable(Routes.ADS) { com.saleone.ui.screens.SavedAdsScreen(nav) }
            composable(Routes.STORE) { com.saleone.ui.screens.MiniStoreScreen(nav) }
            composable(Routes.POSTERS) { com.saleone.ui.screens.PostersScreen(nav) }
            composable("library_item?key={key}", arguments = listOf(navArgument("key") { type = NavType.StringType; defaultValue = "" })) {
                com.saleone.ui.screens.LibraryItemScreen(nav, it.arguments?.getString("key").orEmpty())
            }
            composable("adspy?q={q}", arguments = listOf(navArgument("q") { type = NavType.StringType; defaultValue = "" })) {
                com.saleone.ui.screens.AdSpyScreen(nav, it.arguments?.getString("q").orEmpty())
            }
            composable(Routes.CUSTOMERS) { com.saleone.ui.screens.CustomersScreen(nav) }
            composable(Routes.REPORT) { com.saleone.ui.screens.ReportScreen(nav) }
            composable("reel/{pid}", arguments = listOf(navArgument("pid") { type = NavType.LongType })) {
                com.saleone.ui.screens.ReelScreen(nav, it.arguments?.getLong("pid") ?: 0L)
            }
            composable("poster/{pid}", arguments = listOf(navArgument("pid") { type = NavType.LongType })) {
                com.saleone.ui.screens.PosterStudioScreen(nav, it.arguments?.getLong("pid") ?: 0L)
            }
            composable(Routes.PROFIT) { com.saleone.ui.screens.ProfitScreen(nav) }
            composable(Routes.VIEWER) { com.saleone.ui.screens.ImageViewerScreen(nav) }
            composable("wizard/{pid}?url={url}", arguments = listOf(navArgument("pid") { type = NavType.LongType }, navArgument("url") { type = NavType.StringType; defaultValue = "" })) {
                com.saleone.ui.screens.ListingWizardScreen(nav, it.arguments?.getLong("pid") ?: 0L, it.arguments?.getString("url").orEmpty())
            }
            composable(Routes.RADAR) { RadarScreen(nav) }
            composable(Routes.ORDERS) { com.saleone.ui.screens.SalesScreen(nav) }
            composable(Routes.GALLERY) { com.saleone.ui.screens.GalleryScreen(nav) }
            composable(Routes.MORE) { com.saleone.ui.screens.ManageScreen(nav) }
            composable(Routes.ALERTS) { AlertsScreen(nav) }
            composable(Routes.SETTINGS) { SettingsScreen(nav) }
            composable(Routes.SITES) { SitesScreen(nav) }
            composable(Routes.CATALOGUE) { CatalogueScreen(nav) }
            composable("product/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                ProductDetailScreen(nav, it.arguments?.getLong("id") ?: 0L)
            }
            composable(
                "edit/{id}?url={url}&draft={draft}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("url") { type = NavType.StringType; defaultValue = "" },
                    navArgument("draft") { type = NavType.IntType; defaultValue = 0 }
                )
            ) {
                ProductEditScreen(nav, it.arguments?.getLong("id") ?: 0L, it.arguments?.getString("url").orEmpty(), (it.arguments?.getInt("draft") ?: 0) == 1)
            }
            composable(
                "browser?url={url}&mode={mode}&pid={pid}",
                arguments = listOf(
                    navArgument("url") { type = NavType.StringType; defaultValue = "https://www.google.com" },
                    navArgument("mode") { type = NavType.StringType; defaultValue = "import" },
                    navArgument("pid") { type = NavType.LongType; defaultValue = 0L }
                )
            ) {
                BrowserScreen(nav, it.arguments?.getString("url").orEmpty(), it.arguments?.getString("mode") ?: "import", it.arguments?.getLong("pid") ?: 0L)
            }
            composable(
                "order/{id}?pid={pid}",
                arguments = listOf(navArgument("id") { type = NavType.LongType }, navArgument("pid") { type = NavType.LongType; defaultValue = 0L })
            ) {
                OrderEditScreen(nav, it.arguments?.getLong("id") ?: 0L, it.arguments?.getLong("pid") ?: 0L)
            }
            composable(
                "deals/{siteId}?q={q}",
                arguments = listOf(navArgument("siteId") { type = NavType.LongType }, navArgument("q") { type = NavType.StringType; defaultValue = "" })
            ) {
                DealsScreen(nav, it.arguments?.getLong("siteId") ?: 0L, it.arguments?.getString("q").orEmpty())
            }
        }
    }
    if (splash) SplashOverlay { splash = false }
    }
}

fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
