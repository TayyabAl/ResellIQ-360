package com.saleone.work

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.saleone.R
import kotlin.math.abs

/**
 * "Publish Assistant": a small floating bubble shown over the Facebook app. Tap it to open a panel
 * with one-tap copy buttons for each Marketplace field, so you never leave FB while listing.
 */
class PublishBubbleService : Service() {

    private var wm: WindowManager? = null
    private var bubble: View? = null
    private var panel: View? = null
    private var fields: List<Pair<String, String>> = emptyList()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        val keys = intent?.getStringArrayExtra(EXTRA_KEYS) ?: emptyArray()
        val values = intent?.getStringArrayExtra(EXTRA_VALUES) ?: emptyArray()
        fields = keys.zip(values).filter { it.second.isNotBlank() }
        startAsForeground()
        if (bubble == null) showBubble() else { removePanel() }
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Publish Assistant", NotificationManager.IMPORTANCE_LOW))
        }
        val stop = PendingIntent.getService(this, 1, Intent(this, PublishBubbleService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_tag)
            .setContentTitle("Publish Assistant is on")
            .setContentText("Tap the floating button in Facebook to copy fields. Tap here to stop.")
            .setContentIntent(stop)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIF_ID, n)
    }

    private fun overlayType() = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        val w = getSystemService(WINDOW_SERVICE) as WindowManager
        wm = w
        val size = dp(58)
        val iv = ImageView(this).apply {
            setImageResource(R.drawable.logo_mark)
            elevation = dp(8).toFloat()
        }
        val lp = WindowManager.LayoutParams(size, size, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - size - dp(8)
            y = resources.displayMetrics.heightPixels / 3
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        iv.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    lp.x = startX + dx.toInt(); lp.y = startY + dy.toInt()
                    runCatching { w.updateViewLayout(iv, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> { if (!moved) togglePanel(lp.y); true }
                else -> false
            }
        }
        w.addView(iv, lp)
        bubble = iv
    }

    private fun togglePanel(y: Int) {
        if (panel != null) { removePanel(); return }
        val w = wm ?: return
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(18).toFloat() }
            elevation = dp(10).toFloat()
        }
        card.addView(TextView(this).apply {
            text = "Sale One • tap to copy"
            setTextColor(Color.rgb(17, 70, 224)); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(6))
        })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fields.forEach { (label, value) ->
            list.addView(TextView(this).apply {
                text = "$label\n${value.lineSequence().first().take(46)}"
                setTextColor(Color.rgb(15, 23, 42)); textSize = 13f
                setPadding(dp(12), dp(9), dp(12), dp(9))
                background = GradientDrawable().apply { setColor(Color.rgb(241, 245, 255)); cornerRadius = dp(12).toFloat() }
                setOnClickListener {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText(label, value))
                    Toast.makeText(this@PublishBubbleService, "$label copied — paste in Facebook", Toast.LENGTH_SHORT).show()
                }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
            })
        }
        card.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        card.addView(TextView(this).apply {
            text = "Close assistant"
            setTextColor(Color.rgb(225, 29, 72)); textSize = 13f; gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
            setOnClickListener { stopSelf() }
        })
        val lp = WindowManager.LayoutParams(dp(260), dp(380), overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(72)
            this.y = (y - dp(40)).coerceAtLeast(dp(40))
        }
        w.addView(card, lp)
        panel = card
    }

    private fun removePanel() {
        panel?.let { runCatching { wm?.removeView(it) } }
        panel = null
    }

    override fun onDestroy() {
        removePanel()
        bubble?.let { runCatching { wm?.removeView(it) } }
        bubble = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "publish_assistant"
        private const val NOTIF_ID = 4242
        private const val ACTION_STOP = "com.saleone.STOP_BUBBLE"
        private const val EXTRA_KEYS = "keys"
        private const val EXTRA_VALUES = "values"

        fun canDraw(context: Context) = Settings.canDrawOverlays(context)

        fun permissionIntent(context: Context) =
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun start(context: Context, fields: List<Pair<String, String>>) {
            val i = Intent(context, PublishBubbleService::class.java)
                .putExtra(EXTRA_KEYS, fields.map { it.first }.toTypedArray())
                .putExtra(EXTRA_VALUES, fields.map { it.second }.toTypedArray())
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
        }
    }
}
