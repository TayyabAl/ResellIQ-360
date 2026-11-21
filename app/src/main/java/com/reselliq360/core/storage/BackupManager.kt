package com.reselliq360.core.storage

import android.content.Context
import android.net.Uri
import com.reselliq360.core.database.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * User-controlled backup/restore to a file the user chooses (Storage Access Framework).
 * Nothing is uploaded anywhere.
 */
class BackupManager(private val context: Context, private val db: AppDatabase, private val storage: ImageStorage) {

    suspend fun backup(target: Uri, includeImages: Boolean): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            val dbFile = context.getDatabasePath(AppDatabase.NAME)
            var count = 0
            context.contentResolver.openOutputStream(target)?.use { os ->
                ZipOutputStream(os.buffered()).use { zip ->
                    zip.putNextEntry(ZipEntry("database/${AppDatabase.NAME}"))
                    dbFile.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry(); count++
                    zip.putNextEntry(ZipEntry("manifest.txt"))
                    zip.write("ResellIQ360 backup\nschema=${AppDatabase.VERSION}\ncreated=${System.currentTimeMillis()}\nimages=$includeImages\n".toByteArray())
                    zip.closeEntry()
                    if (includeImages) {
                        val base = storage.root
                        base.walkTopDown().filter { it.isFile && !it.name.endsWith(".part") && it.parentFile?.name != "Backups" }.forEach { f ->
                            zip.putNextEntry(ZipEntry("files/" + f.relativeTo(base).path))
                            f.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry(); count++
                        }
                    }
                }
            } ?: error("Could not open the backup file")
            count
        }
    }

    /**
     * Restores a backup. The current database is copied aside first so it can be recovered.
     * Image paths are stored as absolute paths in the same app folder, so they remain valid on the same device.
     * The app must be restarted afterwards.
     */
    suspend fun restore(source: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val tmpDir = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
            var foundDb = false
            var schemaOk = true
            context.contentResolver.openInputStream(source)?.use { input ->
                ZipInputStream(input.buffered()).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (name.contains("..")) error("Invalid backup file")
                        val out = File(tmpDir, name)
                        if (!entry.isDirectory) {
                            out.parentFile?.mkdirs()
                            out.outputStream().use { zip.copyTo(it) }
                            if (name == "database/${AppDatabase.NAME}") foundDb = true
                            if (name == "manifest.txt") {
                                val v = out.readText().lines().firstOrNull { it.startsWith("schema=") }?.substringAfter('=')?.toIntOrNull()
                                if (v != null && v > AppDatabase.VERSION) schemaOk = false
                            }
                        }
                        entry = zip.nextEntry
                    }
                }
            } ?: error("Could not open the backup file")
            if (!foundDb) error("This file is not a ResellIQ 360 backup")
            if (!schemaOk) error("This backup was made by a newer app version. Please update the app first.")
            val dbFile = context.getDatabasePath(AppDatabase.NAME)
            db.close()
            // keep a safety copy
            if (dbFile.exists()) dbFile.copyTo(File(storage.backupsDir(), "before-restore-${System.currentTimeMillis()}.db"), overwrite = true)
            File(dbFile.path + "-wal").delete(); File(dbFile.path + "-shm").delete()
            File(tmpDir, "database/${AppDatabase.NAME}").copyTo(dbFile, overwrite = true)
            val files = File(tmpDir, "files")
            if (files.exists()) files.copyRecursively(storage.root, overwrite = true)
            tmpDir.deleteRecursively()
            Unit
        }
    }
}
