package com.sonora.music.download

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.sonora.music.TaktApp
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
    private val running = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        running[params.jobId] = scope.launch {
            val manual = params.jobId == MANUAL_ID
            var retry = false
            try {
                val downloads = (application as TaktApp).container.downloads
                if (manual) retry = downloads.runManualChecks() else downloads.checkMissingLicenses()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                retry = manual
                Log.w(TAG, "Offline license check failed", error)
            } finally {
                if (isActive) {
                    running.remove(params.jobId)
                    jobFinished(params, retry)
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        return params.jobId == MANUAL_ID
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TaktLicenses"
        private const val JOB_ID = 10101
        private const val MANUAL_ID = 10102

        internal fun scheduleManual(context: Context, replace: Boolean): Boolean {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return false
            return try {
                if (!replace && scheduler.getPendingJob(MANUAL_ID) != null) return true
                val job = JobInfo.Builder(MANUAL_ID, ComponentName(context, OfflineLicenseJobService::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build()
                scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS
            } catch (error: RuntimeException) {
                Log.w(TAG, "Could not schedule manual license check", error)
                false
            }
        }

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
