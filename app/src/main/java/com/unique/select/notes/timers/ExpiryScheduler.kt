package com.unique.select.notes.timers

import android.content.Context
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
    }

    fun cancel(context: Context, type: String, id: Long) = WorkManager.getInstance(context).cancelUniqueWork("expiry-$type-$id")

    fun stopAllDeleteTimers(context: Context) = WorkManager.getInstance(context).cancelAllWorkByTag(DELETE_TAG)
}
