package com.ipoledger.app

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.time.LocalDate
import java.time.ZoneId

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("ledger-reminders", "IPO and settlement reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(intent.getIntExtra("id", 1), Notification.Builder(context, "ledger-reminders")
            .setSmallIcon(com.ipoledger.app.R.drawable.ic_ledger).setContentTitle("IPO Ledger · a date to review")
            .setContentText(intent.getStringExtra("message") ?: "Review your pending records.")
            .setStyle(Notification.BigTextStyle().bigText(intent.getStringExtra("message")))
            .setContentIntent(open).setAutoCancel(true).build())
    }
}

fun scheduleReminders(context: Context, model: LedgerModel): Int {
    val data = model.data ?: return 0
    val alarm = context.getSystemService(AlarmManager::class.java)
    val today = LocalDate.now(ZoneId.of("Asia/Kolkata"))
    var scheduled = 0
    fun schedule(id: Int, date: LocalDate, message: String) {
        val epoch = date.atTime(9, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()
        if (epoch <= System.currentTimeMillis()) return
        val intent = Intent(context, ReminderReceiver::class.java).putExtra("id", id).putExtra("message", message)
        val pending = PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, epoch, pending)
        scheduled++
    }
    data.rows("ipos").forEach { ipo ->
        listOf("open_date" to "opening", "close_date" to "closing", "allotment_date" to "allotment date", "listing_date" to "listing date").forEach { (key, label) ->
            val d = runCatching { LocalDate.parse(ipo.s(key)) }.getOrNull()
            if (d != null && !d.isBefore(today)) schedule((ipo.s("id") + key).hashCode(), d, "${ipo.s("company")} · $label today. Check the official source; this is a reminder, not confirmation.")
        }
    }
    if (data.optJSONObject("reconciliation")?.optJSONArray("issues")?.length()?.let { it > 0 } == true) {
        schedule(8671, today.plusDays(1), "Review pending allotment updates, funds reconciliation and profit settlements. No payment or allotment is implied.")
    }
    return scheduled
}
