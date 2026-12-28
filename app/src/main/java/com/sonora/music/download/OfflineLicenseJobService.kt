package com.sonora.music.download

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.sonora.music.SonoraApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class OfflineLicenseJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        running = scope.launch {
            try {
                (application as SonoraApp).container.downloads.checkMissingLicenses()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                Log.w(TAG, "Offline license check failed", error)
            } finally {
                if (isActive) jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return false // The next periodic run picks up pending tracks.
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "SonoraLicenses"
        private const val JOB_ID = 10101

        internal fun schedule(context: Context, needed: Boolean) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            try {
                val pending = scheduler.getPendingJob(JOB_ID)
                if (!needed) {
                    if (pending != null) scheduler.cancel(JOB_ID)
                } else if (pending == null) {
                    val job = JobInfo.Builder(JOB_ID, ComponentName(context, OfflineLicenseJobService::class.java))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPeriodic(TimeUnit.HOURS.toMillis(6))
                        .setPersisted(true)
                        .build()
                    if (scheduler.schedule(job) != JobScheduler.RESULT_SUCCESS) {
                        Log.w(TAG, "Android declined the periodic license job")
                    }
                }
            } catch (error: RuntimeException) {
                Log.w(TAG, "Could not update the periodic license job", error)
            }
        }
    }
}
