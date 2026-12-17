package com.purge.mobile

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.os.StatFs
import android.app.Notification

object Reminder {
    private const val JOB_ID = 1
    private const val CHANNEL = "reminder"
    private const val HOUR = 60L * 60 * 1000
    private const val DAY = 24 * HOUR
    private const val STALE_DAYS = 7

    /** Message of the notification to post now, or null for none: at most one per day, low space first. */
    fun decide(free: Long, total: Long, lastCleaned: Long, lastNotified: Long, now: Long, fmt: (Long) -> String): Msg? = when {
        lastNotified > 0 && now - lastNotified < 20 * HOUR -> null // periodic jobs drift by hours; a full day would skip days
        total > 0 && free * 10 < total -> Msg("reminder_low_space", fmt(free))
        lastCleaned > 0 && now - lastCleaned >= STALE_DAYS * DAY -> Msg("reminder_stale", STALE_DAYS)
        else -> null
    }

    fun schedule(ctx: Context) {
        val job = JobInfo.Builder(JOB_ID, ComponentName(ctx, ReminderJob::class.java))
            .setPeriodic(DAY).setPersisted(true).build()
        ctx.getSystemService(JobScheduler::class.java).schedule(job)
    }

    fun cancel(ctx: Context) = ctx.getSystemService(JobScheduler::class.java).cancel(JOB_ID)

    /** Called on launch: restores the job if the system dropped it (e.g. after a force-stop). */
    fun sync(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java)
        if (Prefs.reminder(ctx) && js.getPendingJob(JOB_ID) == null) schedule(ctx)
    }

    fun notify(ctx: Context, text: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(JOB_ID, Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome).setContentTitle(ctx.getString(R.string.app_name)).setContentText(text)
            .setContentIntent(open).setAutoCancel(true).build())
        Prefs.markNotified(ctx)
    }
}

class ReminderJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        if (Prefs.reminder(this)) {
            val st = StatFs(Environment.getExternalStorageDirectory().path)
            Reminder.decide(st.availableBytes, st.totalBytes, Prefs.lastCleaned(this), Prefs.lastNotified(this), System.currentTimeMillis()) { fmt(it) }
                ?.let { Reminder.notify(this, it.text(this)) }
        }
        return false // done; nothing runs in the background
    }

    override fun onStopJob(params: JobParameters?) = false
}
