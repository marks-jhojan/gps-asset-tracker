package com.example.assettracker.worker
import android.content.Context
import androidx.work.*
import com.example.assettracker.repository.LocationRepository
import com.example.assettracker.repository.SyncOutcome
import java.util.concurrent.TimeUnit
class SyncWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    override suspend fun doWork()=when(LocationRepository(applicationContext).syncUnsyncedLocations()) {
        SyncOutcome.COMPLETE->Result.success();SyncOutcome.RETRY->Result.retry();SyncOutcome.CONFIGURATION->Result.failure()
    }
    companion object {
        // CONNECTED can require validated Internet and block a reachable LAN server.
        // The repository checks the active network and preserves/retries pending data.
        fun schedulePeriodicSync(context:Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("LocationSyncWorker",ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<SyncWorker>(15,TimeUnit.MINUTES).build())
        }
        fun enqueueOneTimeSync(context:Context) {
            WorkManager.getInstance(context).enqueueUniqueWork("ImmediateSync",ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<SyncWorker>()
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build())
        }
    }
}
