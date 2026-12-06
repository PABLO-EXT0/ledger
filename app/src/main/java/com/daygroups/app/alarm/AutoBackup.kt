package com.daygroups.app.alarm

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.domain.Backups
import com.daygroups.app.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** The daily copy of the export file in a folder the user picked. */
object AutoBackup {
    const val EXTRA_OPEN_SETTINGS = "open_settings"
    private const val CHANNEL = "backup"
    private const val TAG = "backup-failed"
    private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    private val lock = Mutex()

    fun ensureChannel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Automatic backup", NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun lastSuccess(): LocalDateTime? = Repo.backupSuccess.takeIf { it > 0 }
        ?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()) }

    /** Writes a backup if one is owed, or now when [force]d. Never throws for a folder that cannot be written. */
    suspend fun run(ctx: Context, force: Boolean = false) = withContext(Dispatchers.IO) {
        lock.withLock {
            val folder = Repo.backupFolder ?: return@withLock
            if (!force && !Backups.due(lastSuccess(), LocalDateTime.now())) return@withLock
            val today = LocalDate.now()
            try {
                write(ctx, Uri.parse(folder), Backups.name(today))
                Repo.backupSuccess = System.currentTimeMillis()
                clearFailure(ctx)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (Repo.backupFailingSince == 0L) Repo.backupFailingSince = today.toEpochDay()
                Repo.backupError = e.message ?: e.javaClass.simpleName
                warn(ctx, today)
            }
        }
    }

    /** Keeps access to [tree] across restarts and writes the first backup at once. */
    suspend fun choose(ctx: Context, tree: Uri) {
        ctx.contentResolver.takePersistableUriPermission(tree, ACCESS)
        lock.withLock {
            Repo.backupFolder?.takeIf { it != tree.toString() }?.let { release(ctx, it) }
            Repo.backupFolder = tree.toString()
            Repo.backupSuccess = 0
            clearFailure(ctx)
        }
        run(ctx, force = true)
    }

    suspend fun turnOff(ctx: Context) = lock.withLock {
        Repo.backupFolder?.let { release(ctx, it) }
        Repo.backupFolder = null
        Repo.backupSuccess = 0
        clearFailure(ctx)
    }

    private fun release(ctx: Context, folder: String) {
        runCatching { ctx.contentResolver.releasePersistableUriPermission(Uri.parse(folder), ACCESS) }
    }

    private fun clearFailure(ctx: Context) {
        Repo.backupFailingSince = 0
        Repo.backupError = ""
        Repo.backupWarned = false
        NotificationManagerCompat.from(ctx).cancel(TAG, 0)
    }

    private suspend fun write(ctx: Context, tree: Uri, name: String) {
        val resolver = ctx.contentResolver
        val root = DocumentsContract.getTreeDocumentId(tree)
        val json = Repo.exportJson().toByteArray()
        val existing = files(ctx, tree, root).firstOrNull { it.first == name }?.second
        val target = existing
            ?: DocumentsContract.createDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, root), "application/json", name)
            ?: throw IOException("Cannot create a file in the folder")
        try {
            // shortcut: a second write on one day replaces that day's file in place; older days are untouched.
            (resolver.openOutputStream(target, "wt") ?: throw IOException("Cannot write to the folder")).use { it.write(json) }
        } catch (e: Exception) {
            if (existing == null) runCatching { DocumentsContract.deleteDocument(resolver, target) }
            throw e
        }
        // Old copies go only after the new one is safely written; failing to tidy up is not a failed backup.
        runCatching {
            val now = files(ctx, tree, root)
            val old = Backups.toDelete(now.map { it.first }).toSet()
            now.filter { it.first in old }.forEach { DocumentsContract.deleteDocument(resolver, it.second) }
        }
    }

    /** Name and Uri of everything directly in the folder. */
    private fun files(ctx: Context, tree: Uri, root: String): List<Pair<String, Uri>> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, root)
        val cursor = ctx.contentResolver.query(children, arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?: throw IOException("Cannot read the folder")
        return cursor.use { c ->
            buildList { while (c.moveToNext()) add(c.getString(1).orEmpty() to DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))) }
        }
    }

    /** Once per failing spell, and only marked as sent if it can be shown. */
    @SuppressLint("MissingPermission")
    private fun warn(ctx: Context, today: LocalDate) {
        val since = Repo.backupFailingSince.takeIf { it > 0 }?.let(LocalDate::ofEpochDay)
        if (Repo.backupWarned || !Backups.warn(since, today)) return
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled() || nm.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return
        val open = Intent(ctx, MainActivity::class.java)
            .setData(Uri.parse("daygroups://settings"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN_SETTINGS, true)
        val text = "No backup has been saved for 3 days. Open Settings and check the folder."
        nm.notify(
            TAG, 0,
            NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_settings)
                .setContentTitle("Automatic backup is failing")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build()
        )
        Repo.backupWarned = true
    }
}
