package com.saleone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.saleone.ui.AppRoot
import com.saleone.ui.LocalApp
import com.saleone.ui.theme.SaleOneTheme
import com.saleone.work.Notifier

class MainActivity : ComponentActivity() {

    private var sharedText by mutableStateOf<String?>(null)
    private var openProduct by mutableStateOf<Long?>(null)
    private var openSales by mutableStateOf(false)

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) readIntent(intent)
        val app = application as SaleOneApp
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)

        setContent {
            val settings by app.settings.state.collectAsState()
            CompositionLocalProvider(LocalApp provides app, com.saleone.ui.LocalLang provides settings.uiLanguage) {
                SaleOneTheme(settings.theme) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        AppRoot(sharedText = sharedText, openProduct = openProduct, openSales = openSales,
                            onConsumed = { sharedText = null; openProduct = null; openSales = false })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent?) {
        if (intent == null) return
        val pid = intent.getLongExtra(Notifier.EXTRA_PRODUCT, 0L)
        if (pid > 0) openProduct = pid
        if (intent.getBooleanExtra("openSales", false)) openSales = true
        if (intent.getBooleanExtra("openGoal", false)) (application as SaleOneApp).pendingRoute = com.saleone.ui.Routes.GOAL
        intent.getStringExtra("openRoute")?.let { (application as SaleOneApp).pendingRoute = it }
        if (intent.action == Intent.ACTION_SEND) {
            sharedText = listOfNotNull(intent.getStringExtra(Intent.EXTRA_SUBJECT), intent.getStringExtra(Intent.EXTRA_TEXT)).joinToString("\n").ifBlank { null }
        }
    }
}
