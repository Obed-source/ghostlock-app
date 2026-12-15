package com.ghostlock.app.boot

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.ghostlock.app.GhostlockApplication
import com.ghostlock.app.R
import com.ghostlock.app.domain.model.ShizukuStatus
import com.ghostlock.app.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Runs only the same passive startup checks used to enable the Run button.
 * It never invokes an exploit or any privileged execution path.
 */
class StartupValidationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_USER_PRESENT) return

        val appContext = context.applicationContext
        val preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val bootSession = (System.currentTimeMillis() - SystemClock.elapsedRealtime()) / 60_000L

        // ACTION_USER_PRESENT fires on every unlock. Process only the first one
        // in this boot session, avoiding duplicate validation jobs.
        if (preferences.getLong(KEY_HANDLED_BOOT, Long.MIN_VALUE) == bootSession) return
        preferences.edit().putLong(KEY_HANDLED_BOOT, bootSession).apply()

        // Bring the normal, visible app UI to the foreground after the first
        // unlock of this boot session. Android may still deny the launch on
        // devices that impose additional background-start restrictions.
        if (Settings.canDrawOverlays(appContext)) {
            runCatching {
                appContext.startActivity(
                    Intent(appContext, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    ),
                )
            }
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // Wait for MainActivity's ViewModel to finish its initial
                // snapshot/profile load before running the passive checks.
                val initialized = waitForActivityInitialization(preferences, bootSession)
                if (initialized) {
                    validateWithRetries(appContext)
                } else {
                    postNotification(
                        appContext,
                        appContext.getString(R.string.startup_validation_retry),
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun waitForActivityInitialization(
        preferences: android.content.SharedPreferences,
        bootSession: Long,
    ): Boolean {
        repeat(INITIALIZATION_WAIT_ATTEMPTS) {
            if (preferences.getLong(KEY_INITIALIZED_BOOT, Long.MIN_VALUE) == bootSession) {
                return true
            }
            delay(INITIALIZATION_POLL_MS)
        }
        return preferences.getLong(KEY_INITIALIZED_BOOT, Long.MIN_VALUE) == bootSession
    }

    private suspend fun validateWithRetries(context: Context) {
        val repository = (context.applicationContext as GhostlockApplication).createRepository()
        try {
            repeat(MAX_ATTEMPTS) { index ->
                val result = runCatching {
                    val snapshot = repository.snapshot()
                    val pair = snapshot.cpuPairs.getOrNull(snapshot.selectedCpuPair)
                        ?: return@runCatching false
                    val profile = repository.profileController().load(snapshot.kernelRelease, pair)

                    snapshot.kernelSupported &&
                        profile.hasProfile &&
                        profile.invalidPaths.isEmpty() &&
                        (!snapshot.shizukuEnabled || snapshot.shizukuStatus == ShizukuStatus.READY)
                }.getOrElse { error ->
                    if (error is CancellationException) throw error
                    false
                }

                if (result) {
                    postNotification(context, context.getString(R.string.startup_validation_ready))
                    return
                }

                if (index < MAX_ATTEMPTS - 1) {
                    postNotification(context, context.getString(R.string.startup_validation_retry))
                    delay(RETRY_DELAYS_MS[index])
                }
            }

            postNotification(context, context.getString(R.string.startup_validation_failed))
        } finally {
            repository.close()
        }
    }

    private fun postNotification(context: Context, message: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.startup_validation_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }

        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(context)
        }.setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(message)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
    }

    private companion object {
        const val PREFS = "ghostlock_startup_validation"
        const val KEY_HANDLED_BOOT = "handled_boot_session"
        const val KEY_INITIALIZED_BOOT = "activity_initialized_boot_session"
        const val INITIALIZATION_WAIT_ATTEMPTS = 16
        const val INITIALIZATION_POLL_MS = 500L
        const val CHANNEL_ID = "startup_validation"
        const val NOTIFICATION_ID = 43499
        const val MAX_ATTEMPTS = 3
        val RETRY_DELAYS_MS = longArrayOf(1_000L, 2_000L)
    }
}
