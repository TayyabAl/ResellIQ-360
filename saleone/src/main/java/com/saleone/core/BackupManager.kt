package com.saleone.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.saleone.SaleOneApp
import com.saleone.data.SaleDb
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.system.exitProcess

/**
 * Full local backup: database + settings + all app images in one .zip the user saves wherever they
 * like (Drive, WhatsApp to self, USB). Nothing is uploaded automatically.
 */
object BackupManager {
    private const val DB_NAME = "saleone.db"
    private const val PREFS = "saleone_settings.xml"

    fun export(context: Context, db: SaleDb, target: Uri): Int {
        // Flush WAL so the .db file is complete
        runCatching { db.query("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() } }
        var count = 0
        context.contentResolver.openOutputStream(target)?.use { os ->
            ZipOutputStream(os).use { zip ->
                fun add(f: File, name: String) {
                    if (!f.exists() || !f.isFile) return
                    zip.putNextEntry(ZipEntry(name)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry(); count++
                }
                val dbFile = context.getDatabasePath(DB_NAME)
                add(dbFile, "db/$DB_NAME")
                add(File(dbFile.path + "-wal"), "db/$DB_NAME-wal")
                add(File(context.applicationInfo.dataDir, "shared_prefs/$PREFS"), "prefs/$PREFS")
                listOf("out", "picked").forEach { dir ->
                    File(context.filesDir, dir).listFiles()?.forEach { add(it, "files/$dir/${it.name}") }
                }
                zip.putNextEntry(ZipEntry("SALEONE_BACKUP.txt"))
                zip.write("Sale One backup ${Dates.formatDateTime(System.currentTimeMillis())}\nPrepared by Tayyab Shoukat | Business Intelligence\n".toByteArray())
                zip.closeEntry()
            }
        } ?: throw IllegalStateException("Cannot write backup file")
        return count
    }

    /** Validates the zip, replaces database/settings/images, then restarts the app. */
    fun restore(context: Context, source: Uri) {
        val tmp = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var hasDb = false
        context.contentResolver.openInputStream(source)?.use { input ->
            ZipInputStream(input).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    val name = e.name
                    if (name.contains("..")) continue // zip-slip guard
                    val out = File(tmp, name)
                    if (e.isDirectory) { out.mkdirs(); continue }
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { zip.copyTo(it) }
                    if (name == "db/$DB_NAME") hasDb = true
                }
            }
        } ?: throw IllegalStateException("Cannot read backup file")
        require(hasDb) { "This is not a Sale One backup" }

        (context.applicationContext as SaleOneApp).db.close()
        val dbFile = context.getDatabasePath(DB_NAME)
        listOf("", "-wal", "-shm").forEach { File(dbFile.path + it).delete() }
        File(tmp, "db/$DB_NAME").copyTo(dbFile, overwrite = true)
        File(tmp, "db/$DB_NAME-wal").takeIf { it.exists() }?.copyTo(File(dbFile.path + "-wal"), overwrite = true)
        File(tmp, "prefs/$PREFS").takeIf { it.exists() }?.copyTo(File(context.applicationInfo.dataDir, "shared_prefs/$PREFS"), overwrite = true)
        listOf("out", "picked").forEach { dir ->
            File(tmp, "files/$dir").listFiles()?.forEach { it.copyTo(File(File(context.filesDir, dir).apply { mkdirs() }, it.name), overwrite = true) }
        }
        tmp.deleteRecursively()
        // Restart so every component reopens the restored data
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(it)
        }
        exitProcess(0)
    }

    private fun csv(v: Any?): String {
        val s = v?.toString() ?: ""
        return if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    /** Products + orders as CSV (Excel / Google Sheets). */
    suspend fun exportCsv(context: Context, db: SaleDb, target: Uri, what: String): Int {
        val lines = mutableListOf<String>()
        if (what == "products") {
            lines += "SKU,UUID,Title,Brand,Model,Category,Subcategory,FB category,Condition,Status,My price,Market price,Best cost,Created"
            val sources = db.sources().all().groupBy { it.productId }
            db.products().all().forEach { p ->
                val best = sources[p.id]?.filter { it.available && it.price != null }?.minOfOrNull { it.price!! }
                lines += listOf(p.sku, p.uuid, p.title, p.brand, p.model, p.bizCategory, p.subcategory, p.category, p.condition, p.status,
                    Money.toEditText(p.myPrice), Money.toEditText(p.marketPrice), Money.toEditText(best), Dates.formatDateTime(p.createdAt)).joinToString(",") { csv(it) }
            }
        } else {
            lines += "Order,Date,Product,SKU,Qty,Sale price,Cost,Delivery,COD fee,Packing,Other,Customer,Phone,City,Courier,Tracking,Status,COD status,COD received,Return loss"
            db.orders().all().forEach { o ->
                lines += listOf(o.code, Dates.formatDateTime(o.createdAt), o.title, o.sku, o.qty, Money.toEditText(o.salePrice), Money.toEditText(o.costPrice),
                    Money.toEditText(o.deliveryCost), Money.toEditText(o.codFee), Money.toEditText(o.packaging), Money.toEditText(o.otherCost),
                    o.customerName, o.phone, o.city, o.courier, o.tracking, o.status, o.codStatus, Money.toEditText(o.codReceived), Money.toEditText(o.returnLoss)).joinToString(",") { csv(it) }
            }
        }
        context.contentResolver.openOutputStream(target)?.use { it.write(("﻿" + lines.joinToString("\n")).toByteArray()) }
        return lines.size - 1
    }
}
