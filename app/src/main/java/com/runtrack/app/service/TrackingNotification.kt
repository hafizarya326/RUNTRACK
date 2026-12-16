package com.runtrack.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.runtrack.app.MainActivity
import com.runtrack.app.R
import com.runtrack.app.core.location.LocationUtils
import com.runtrack.app.core.util.PaceFormatter

object TrackingNotification {
    const val CHANNEL_ID = "runtrack_tracking_channel"
    const val NOTIFICATION_ID = 1001

    private const val REQUEST_CODE_OPEN_APP = 100
    private const val REQUEST_CODE_PAUSE = 101
    private const val REQUEST_CODE_RESUME = 102
    private const val REQUEST_CODE_FINISH = 103

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun build(context: Context, state: TrackingState): Notification {
        ensureChannel(context)

        val isPaused = state.status == TrackingSessionStatus.PAUSED
        val title = when {
            isPaused && state.isAutoPaused -> context.getString(R.string.notification_title_auto_paused)
            isPaused -> context.getString(R.string.notification_title_paused)
            else -> context.getString(R.string.notification_title_running)
        }

        val durationFormatted = PaceFormatter.formatDuration(state.durationSeconds)
        val distanceFormatted = PaceFormatter.formatDistanceKm(state.distanceMeters)
        val avgPaceFormatted = PaceFormatter.formatPace(state.averagePaceSecondsPerKm)
        val contentText = context.getString(
            R.string.notification_content_format,
            distanceFormatted,
            durationFormatted,
            avgPaceFormatted
        )

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_run)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(openAppPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (isPaused) {
            builder.addAction(
                0,
                context.getString(R.string.tracking_action_resume),
                serviceActionPendingIntent(context, TrackingService.ACTION_RESUME, REQUEST_CODE_RESUME)
            )
        } else {
            builder.addAction(
                0,
                context.getString(R.string.tracking_action_pause),
                serviceActionPendingIntent(context, TrackingService.ACTION_PAUSE, REQUEST_CODE_PAUSE)
            )
        }

        builder.addAction(
            0,
            context.getString(R.string.tracking_action_finish),
            serviceActionPendingIntent(context, TrackingService.ACTION_FINISH, REQUEST_CODE_FINISH)
        )

        return builder.build()
    }

    fun notifySafely(context: Context, state: TrackingState) {
        if (!LocationUtils.hasNotificationPermission(context)) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        try {
            manager.notify(NOTIFICATION_ID, build(context, state))
        } catch (_: SecurityException) {
            // Izin notifikasi dicabut saat sesi berjalan; tracking tetap dilanjutkan sesuai ATURAN.md 8.1
        }
    }

    private fun serviceActionPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, TrackingService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
