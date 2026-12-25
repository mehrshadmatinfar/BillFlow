package com.billflow.app

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import java.time.ZonedDateTime
import java.util.concurrent.Executors

private const val CHECK_DUE = "com.billflow.app.CHECK_DUE"

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CHECK_DUE, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED -> Unit
            else -> return
        }
        val pending = goAsync()
        worker.execute {
            try {
                Reminders.refresh(context, Files.read(context))
            } catch (_: Exception) {
                // Storage may be unavailable just after reboot. The next foreground check retries.
            } finally { pending.finish() }
        }
    }

    companion object { private val worker = Executors.newSingleThreadExecutor() }
}

object Reminders {
    private const val CHANNEL = "billflow_due"
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun available(c: Context): Boolean {
        val manager = c.getSystemService(NotificationManager::class.java)
        return (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) && manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    @Synchronized fun refresh(c: Context, book: Book) {
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, word(R.string.due_dates), NotificationManager.IMPORTANCE_DEFAULT))
        val alarms = c.getSystemService(AlarmManager::class.java)
        val alarm = PendingIntent.getBroadcast(c, 1, Intent(c, ReminderReceiver::class.java).setAction(CHECK_DUE), FLAGS)
        if (!book.notifications || !available(c)) {
            alarms.cancel(alarm)
            manager.cancelAll()
            return
        }
        val now = ZonedDateTime.now()
        val time = now.withHour(book.hour).withMinute(0).withSecond(0).withNano(0)
        val next = if (time > now) time else time.plusDays(1)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), alarm)
        val today = Jalali.fromCivil(now.toLocalDate())
        val prefs = c.getSharedPreferences("sent", Context.MODE_PRIVATE)
        val sent = if (prefs.getString("date", "") == today.numeric)
            prefs.getStringSet("ids", null).orEmpty().toMutableSet() else mutableSetOf()
        val active = mutableSetOf<String>()
        val visible = manager.activeNotifications.associateBy { it.tag }

        fun post(key: String, title: String, text: String) {
            active.add(key)
            if (now < time) return
            if (!sent.add(key)) {
                // Refresh a visible balance silently but respect a notification the user dismissed.
                val previous = visible[key]?.notification?.extras ?: return
                if (previous.getCharSequence(Notification.EXTRA_TITLE) == title &&
                    previous.getCharSequence(Notification.EXTRA_TEXT) == text) return
            }
            val intent = Intent(c, MainActivity::class.java).putExtra("show", key)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val open = PendingIntent.getActivity(c, key.hashCode(), intent, FLAGS)
            val notification = Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_reminder)
                .setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open).setOnlyAlertOnce(true).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build()
            manager.notify(key, 1, notification)
        }
        for (account in book.accounts()) {
            val plan = account.plan
            if (!plan.remind) continue
            val due = account.dues.firstOrNull { it.date == today && !it.settled } ?: continue
            val verb = if (plan.incoming) word(R.string.collect) else word(R.string.pay)
            post(plan.id, word(R.string.due_today, plan.title), "$verb ${due.left.money()} • ${book.byId(plan.personId).display}")
        }
        if (book.needsCharge(today)) post("charges", word(R.string.end_charges), word(R.string.set_month_charge, today.heading))
        visible.values.forEach { if (it.tag !in active) manager.cancel(it.tag, it.id) }
        prefs.edit().putString("date", today.numeric).putStringSet("ids", sent.intersect(active)).apply()
    }
}
