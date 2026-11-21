package com.reselliq360.navigation

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.reselliq360.features.brands.BrandsScreen
import com.reselliq360.features.cod.CodScreen
import com.reselliq360.features.courier.CourierScreen
import com.reselliq360.features.dashboard.DashboardScreen
import com.reselliq360.features.images.ImageStudioScreen
import com.reselliq360.features.importer.ImportScreen
import com.reselliq360.features.importer.ShareTargetScreen
import com.reselliq360.features.listings.ListingStudioScreen
import com.reselliq360.features.orders.OrderEditScreen
import com.reselliq360.features.orders.OrdersScreen
import com.reselliq360.features.pricing.ProfitScreen
import com.reselliq360.features.products.ProductDetailScreen
import com.reselliq360.features.products.ProductLibraryScreen
import com.reselliq360.features.reports.ReportsScreen
import com.reselliq360.features.settings.SettingsScreen
import com.reselliq360.features.suppliers.SuppliersScreen
import com.reselliq360.features.trends.TrendRadarScreen
import kotlinx.coroutines.launch

object Routes {
    const val DASHBOARD = "dashboard"
    const val IMPORT = "import?url={url}"
    const val SHARE = "share?text={text}"
    const val PRODUCTS = "products?q={q}"
    const val PRODUCT = "product/{id}"
    const val BRANDS = "brands"
    const val IMAGES = "images?productId={productId}"
    const val PROFIT = "profit?productId={productId}"
    const val LISTING = "listing?productId={productId}"
    const val ORDERS = "orders"
    const val ORDER = "order/{id}?productId={productId}"
    const val COURIER = "courier"
    const val COD = "cod"
    const val SUPPLIERS = "suppliers"
    const val REPORTS = "reports"
    const val TRENDS = "trends?keyword={keyword}&url={url}"
    const val SETTINGS = "settings"

    fun import(url: String = "") = "import?url=" + Uri.encode(url)
    fun share(text: String) = "share?text=" + Uri.encode(text)
    fun products(q: String = "") = "products?q=" + Uri.encode(q)
    fun product(id: Long) = "product/$id"
    fun images(productId: Long = 0) = "images?productId=$productId"
    fun profit(productId: Long = 0) = "profit?productId=$productId"
    fun listing(productId: Long = 0) = "listing?productId=$productId"
    fun order(id: Long, productId: Long = 0) = "order/$id?productId=$productId"
    fun trends(keyword: String = "", url: String = "") = "trends?keyword=" + Uri.encode(keyword) + "&url=" + Uri.encode(url)
}

private data class DrawerItem(val label: String, val icon: ImageVector, val route: String, val base: String)

private val drawerItems = listOf(
    DrawerItem("Dashboard", Icons.Default.Home, Routes.DASHBOARD, "dashboard"),
    DrawerItem("Import Product", Icons.Default.Add, Routes.import(), "import"),
    DrawerItem("Product Library", Icons.AutoMirrored.Filled.List, Routes.products(), "products"),
    DrawerItem("Brands", Icons.Default.Star, Routes.BRANDS, "brands"),
    DrawerItem("Image Studio", Icons.Default.Face, Routes.images(), "images"),
    DrawerItem("Profit Calculator", Icons.Default.Build, Routes.profit(), "profit"),
    DrawerItem("Listing Studio", Icons.Default.Share, Routes.listing(), "listing"),
    DrawerItem("Trend Radar", Icons.Default.ThumbUp, Routes.trends(), "trends"),
    DrawerItem("Orders", Icons.Default.ShoppingCart, Routes.ORDERS, "orders"),
    DrawerItem("Courier Manager", Icons.AutoMirrored.Filled.Send, Routes.COURIER, "courier"),
    DrawerItem("COD Reconciliation", Icons.Default.CheckCircle, Routes.COD, "cod"),
    DrawerItem("Suppliers", Icons.Default.Person, Routes.SUPPLIERS, "suppliers"),
    DrawerItem("Reports", Icons.Default.DateRange, Routes.REPORTS, "reports"),
    DrawerItem("Settings", Icons.Default.Settings, Routes.SETTINGS, "settings")
)

private val topLevelBases = drawerItems.map { it.base }.toSet()

private fun titleFor(route: String?): String = when (route?.substringBefore('?')?.substringBefore('/')) {
    "dashboard" -> "ResellIQ 360"
    "import" -> "Import Product"
    "share" -> "Shared link"
    "products" -> "Product Library"
    "product" -> "Product"
    "brands" -> "Brands"
    "images" -> "Image Studio"
    "profit" -> "Profit Calculator"
    "listing" -> "Listing Studio"
    "orders" -> "Orders"
    "order" -> "Order"
    "courier" -> "Courier Manager"
    "cod" -> "COD Reconciliation"
    "suppliers" -> "Suppliers"
    "reports" -> "Reports"
    "trends" -> "Trend Radar"
    "settings" -> "Settings"
    else -> "ResellIQ 360"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(sharedText: String?, onSharedConsumed: () -> Unit) {
    val nav = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val base = route?.substringBefore('?')?.substringBefore('/')
    val isTop = base in topLevelBases

    LaunchedEffect(sharedText) {
        if (!sharedText.isNullOrBlank()) {
            nav.navigate(Routes.share(sharedText))
            onSharedConsumed()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(290.dp)) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("ResellIQ 360", Modifier.padding(start = 20.dp, top = 20.dp), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                    Text("Source Smart. Sell Better. Track Every Profit.", Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    drawerItems.forEach { item ->
                        NavigationDrawerItem(
                            label = { Text(item.label) },
                            icon = { Icon(item.icon, contentDescription = null) },
                            selected = base == item.base,
                            onClick = {
                                scope.launch { drawerState.close() }
                                nav.navigate(item.route) {
                                    popUpTo(Routes.DASHBOARD) { saveState = false }
                                    launchSingleTop = true
                                }
                            },
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )
                    }
                    Text("Prepared by Tayyab Shoukat | Business Intelligence", Modifier.padding(20.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(titleFor(route), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        if (isTop || nav.previousBackStackEntry == null) {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) { Icon(Icons.Default.Menu, "Menu") }
                        } else {
                            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            }
        ) { padding ->
            Box(Modifier.padding(padding)) { AppNavHost(nav) }
        }
    }
}

@Composable
fun AppNavHost(nav: NavHostController) {
    val longArg = { name: String -> navArgument(name) { type = NavType.LongType; defaultValue = 0L } }
    val strArg = { name: String -> navArgument(name) { type = NavType.StringType; defaultValue = "" } }
    NavHost(nav, startDestination = Routes.DASHBOARD) {
        composable(Routes.DASHBOARD) { DashboardScreen(nav) }
        composable(Routes.IMPORT, arguments = listOf(strArg("url"))) { ImportScreen(nav, it.arguments?.getString("url").orEmpty()) }
        composable(Routes.SHARE, arguments = listOf(strArg("text"))) { ShareTargetScreen(nav, it.arguments?.getString("text").orEmpty()) }
        composable(Routes.PRODUCTS, arguments = listOf(strArg("q"))) { ProductLibraryScreen(nav, it.arguments?.getString("q").orEmpty()) }
        composable(Routes.PRODUCT, arguments = listOf(longArg("id"))) { ProductDetailScreen(nav, it.arguments?.getLong("id") ?: 0L) }
        composable(Routes.BRANDS) { BrandsScreen(nav) }
        composable(Routes.IMAGES, arguments = listOf(longArg("productId"))) { ImageStudioScreen(nav, it.arguments?.getLong("productId") ?: 0L) }
        composable(Routes.PROFIT, arguments = listOf(longArg("productId"))) { ProfitScreen(nav, it.arguments?.getLong("productId") ?: 0L) }
        composable(Routes.LISTING, arguments = listOf(longArg("productId"))) { ListingStudioScreen(nav, it.arguments?.getLong("productId") ?: 0L) }
        composable(Routes.ORDERS) { OrdersScreen(nav) }
        composable(Routes.ORDER, arguments = listOf(longArg("id"), longArg("productId"))) {
            OrderEditScreen(nav, it.arguments?.getLong("id") ?: 0L, it.arguments?.getLong("productId") ?: 0L)
        }
        composable(Routes.COURIER) { CourierScreen(nav) }
        composable(Routes.COD) { CodScreen(nav) }
        composable(Routes.SUPPLIERS) { SuppliersScreen(nav) }
        composable(Routes.REPORTS) { ReportsScreen(nav) }
        composable(Routes.TRENDS, arguments = listOf(strArg("keyword"), strArg("url"))) {
            TrendRadarScreen(nav, it.arguments?.getString("keyword").orEmpty(), it.arguments?.getString("url").orEmpty())
        }
        composable(Routes.SETTINGS) { SettingsScreen(nav) }
    }
}
