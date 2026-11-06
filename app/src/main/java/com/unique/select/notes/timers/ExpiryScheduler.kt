package com.unique.select.notes.timers

import android.content.Context
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object ExpiryScheduler {
    const val DELETE_TAG = "unique-select-expiry-delete"

    fun schedule(context: Context, id: Long, type: String, action: String, expiresAt: Long) {
        require(type == "NOTE" || type == "FOLDER")
        require(action in setOf("SAVE", "HIDE", "ARCHIVE", "TRASH", "DELETE"))
        val delay = (expiresAt - System.currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<ExpiryWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putLong("item_id", id).putString("item_type", type).putString("expire_action", action).build())
            .apply { if (action == "TRASH" || action == "DELETE") addTag(DELETE_TAG) }
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("expiry-$type-$id", ExistingWorkPolicy.REPLACE, request)
        refreshCountdownNotification(context, id, type, action, expiresAt)
    }

    fun refreshCountdownNotification(context: Context, id: Long, type: String, action: String, expiresAt: Long) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channelId = "unique_select_expiry_countdowns"
            if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(channelId, "Timer countdowns", NotificationManager.IMPORTANCE_LOW).apply { description = "Live countdowns for notes and folders with expiry actions."; setShowBadge(false) })
            val itemLabel = if (type == "NOTE") "Note" else "Folder"
            val actionLabel = action.lowercase().replaceFirstChar { it.uppercase() }
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("$itemLabel timer · $actionLabel")
                .setContentText("Time remaining")
                .setWhen(expiresAt).setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true)
                .setOngoing(true).setOnlyAlertOnce(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
            manager.notify("unique-select-expiry-$type-$id", 0, notification)
        }.onFailure { android.util.Log.w("UniqueSelectNotes", "Could not post timer countdown notification for $type:$id", it) }
    }

    fun cancelTimerNotification(context: Context, type: String, id: Long) { runCatching { context.getSystemService(NotificationManager::class.java).cancel("unique-select-expiry-$type-$id", 0) } }

    fun cancel(context: Context, type: String, id: Long) {
        WorkManager.getInstance(context).cancelUniqueWork("expiry-$type-$id")
        cancelTimerNotification(context, type, id)
    }

    fun stopAllDeleteTimers(context: Context) = WorkManager.getInstance(context).cancelAllWorkByTag(DELETE_TAG)
}
