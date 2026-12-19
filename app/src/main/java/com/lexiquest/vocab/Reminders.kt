package com.lexiquest.vocab

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/* ───────────────── Daily study reminder ─────────────────
   Inexact repeating alarm (no exact-alarm permission needed):
   fires around the user's chosen time each day, posts a
   notification, and is rescheduled after reboot. Settings are
   read straight from the persisted Store JSON so receivers work
   without the UI process. */

object Reminders {
    private const val CHANNEL_ID = "study-reminders"
    private const val NOTIFICATION_ID = 1001
    private const val REQUEST_CODE = 42

    data class Settings(val enabled: Boolean, val hour: Int, val minute: Int)

    fun readSettings(context: Context): Settings {
        val json = context.getSharedPreferences(Store.PREFS, Context.MODE_PRIVATE)
            .getString(Store.KEY, null) ?: return Settings(false, 19, 0)
        return runCatching {
            val o = JSONObject(json)
            Settings(
                enabled = o.optBoolean("reminderEnabled", false),
                hour = o.optInt("reminderHour", 19).coerceIn(0, 23),
                minute = o.optInt("reminderMinute", 0).coerceIn(0, 59)
            )
        }.getOrDefault(Settings(false, 19, 0))
    }

    /** Words currently due, counted from persisted progress. */
    fun dueCount(context: Context): Int {
        val json = context.getSharedPreferences(Store.PREFS, Context.MODE_PRIVATE)
            .getString(Store.KEY, null) ?: return 0
        return runCatching {
            val progress = JSONObject(json).optJSONObject("progress") ?: return 0
            val now = System.currentTimeMillis()
            var due = 0
            for (k in progress.keys()) {
                val dueAt = progress.optJSONObject(k)?.optLong("due", 0L) ?: 0L
                if (dueAt in 1..now) due++
            }
            due
        }.getOrDefault(0)
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Next occurrence of hour:minute (today if still ahead, else tomorrow). */
    fun nextTrigger(hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun schedule(context: Context, enabled: Boolean, hour: Int, minute: Int) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context)
        if (!enabled) {
            alarms.cancel(pi)
            return
        }
        alarms.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            nextTrigger(hour, minute),
            AlarmManager.INTERVAL_DAY,
            pi
        )
    }

    /** Re-apply whatever is persisted (app start, boot, after firing). */
    fun rescheduleFromPrefs(context: Context) {
        val s = readSettings(context)
        schedule(context, s.enabled, s.hour, s.minute)
    }

    fun notifyDue(context: Context) {
        val due = dueCount(context)
        val channel = NotificationChannel(
            CHANNEL_ID, "Study reminders", NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = "Daily reminder to review your words" }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        manager.createNotificationChannel(channel)

        val openApp = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val body = if (due > 0)
            "$due word${if (due > 1) "s are" else " is"} due for review. " +
                "A few minutes keeps your streak alive."
        else
            "A few minutes of words keeps your streak alive. Fluency out."
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Time to study")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        // Permission is requested in onboarding/settings; if it was denied
        // this simply does not post (and must not crash the receiver).
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (!Reminders.readSettings(context).enabled) return
        Reminders.notifyDue(context)
        // Inexact repeating continues on its own; re-applying keeps the
        // next trigger anchored to the chosen time.
        Reminders.rescheduleFromPrefs(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            Reminders.rescheduleFromPrefs(context)
        }
    }
}

/** "7:00 PM" style label for a reminder time. */
fun formatReminderTime(hour: Int, minute: Int): String {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }
    return java.text.SimpleDateFormat("h:mm a", Locale.US).format(cal.time)
}

val REMINDER_PERMISSION_NEEDED: Boolean
    get() = Build.VERSION.SDK_INT >= 33
