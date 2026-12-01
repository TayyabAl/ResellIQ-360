package com.saleone.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.saleone.MainActivity
import com.saleone.R
import com.saleone.SaleOneApp
import com.saleone.core.Money
import com.saleone.data.LeadStatus
import com.saleone.data.ProductStatus
import com.saleone.ui.screens.Insights
import com.saleone.ui.screens.Stage
import com.saleone.ui.screens.goalPlanFor
import com.saleone.ui.screens.stageOf
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** Morning "today's plan" notification built from the business data. */
class DailyPlanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SaleOneApp
        val s = app.settings.current
        if (s.dailyHour < 0) return Result.success()
        return try {
            val rows = app.repo.productRows().first()
            val orders = app.repo.orders().first()
            val leads = app.repo.leads().first()
            val plan = goalPlanFor(s, rows, orders, leads)
            val ur = s.uiLanguage == "UR"
            fun t(en: String, u: String) = if (ur) u else en
            val now = System.currentTimeMillis()
            val active = rows.filter { it.status != ProductStatus.ARCHIVED }
            val fresh = leads.count { it.status == LeadStatus.NEW }
            val due = leads.count { it.status in LeadStatus.open && (it.followUpAt ?: Long.MAX_VALUE) <= now }
            val stale = active.count { Insights.isStale(it, s) }
            val drafts = active.count { stageOf(it) == Stage.DRAFT }
            val lines = buildList {
                if (fresh > 0) add(t("Reply to $fresh new message(s)", "$fresh naye messages ka jawab"))
                if (due > 0) add(t("Follow up $due buyer(s)", "$due buyers ko follow-up"))
                if (plan.remaining > 0) add(t("List ${plan.listingsPerDay} new product(s)", "${plan.listingsPerDay} naye products list karein"))
                if (stale > 0) add(t("Repost $stale old listing(s)", "$stale purani listings repost"))
                if (drafts > 0) add(t("Finish $drafts draft(s)", "$drafts drafts mukammal"))
                add(t("Share today's deals on WhatsApp status", "Aaj ki deals WhatsApp status par"))
            }
            val usd = if (s.usdRate > 0) plan.earned / s.usdRate else 0
            val title = t("Today's plan — $$usd of $${s.usdGoal} (${(plan.progress * 100).toInt()}%)", "Aaj ka plan — $$usd / $${s.usdGoal} (${(plan.progress * 100).toInt()}%)")
            val body = lines.joinToString("\n") { "• $it" } +
                if (plan.remaining > 0) "\n" + t("Need ${"%.1f".format(plan.ordersPerDay)} order(s) a day • ${Money.format(plan.remaining)} to go", "Rozana ${"%.1f".format(plan.ordersPerDay)} order chahiye • ${Money.format(plan.remaining)} baqi") else ""
            show(applicationContext, title, body)
            Result.success()
        } catch (e: Exception) {
            Result.success()
        }
    }

    companion object {
        private const val WORK = "saleone_daily_plan"
        private const val CHANNEL = "daily_plan"
        private const val ID = 777001

        /** Schedules the notification every day at [hour]; -1 cancels it. */
        fun schedule(context: Context, hour: Int, replace: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (hour < 0) { wm.cancelUniqueWork(WORK); return }
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23)); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis
            val req = PeriodicWorkRequestBuilder<DailyPlanWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(next - System.currentTimeMillis(), TimeUnit.MILLISECONDS)
                .build()
            wm.enqueueUniquePeriodicWork(WORK, if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun show(context: Context, title: String, body: String) {
            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Daily plan", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Morning plan to reach your monthly goal"
                })
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("openGoal", true)
            }
            val pi = PendingIntent.getActivity(context, ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_tag)
                .setContentTitle(title)
                .setContentText(body.lineSequence().firstOrNull().orEmpty())
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            try { NotificationManagerCompat.from(context).notify(ID, n) } catch (e: SecurityException) { }
        }
    }
}
