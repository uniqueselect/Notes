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
        require(action == "HIDE" || action == "DELETE")
        val delay = (expiresAt - System.currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<ExpiryWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putLong("item_id", id).putString("item_type", type).putString("expire_action", action).build())
            .apply { if (action == "DELETE") addTag(DELETE_TAG) }
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("expiry-$type-$id", ExistingWorkPolicy.REPLACE, request)
    }

    fun stopAllDeleteTimers(context: Context) = WorkManager.getInstance(context).cancelAllWorkByTag(DELETE_TAG)
}
