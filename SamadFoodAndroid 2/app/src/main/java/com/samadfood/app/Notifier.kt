package com.samadfood.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** اعلان نتیجه‌ی رزرو (حتی وقتی صفحه خاموش است یا برنامه در پس‌زمینه است). */
object Notifier {
    private const val CHANNEL = "result_v2"

    private fun show(ctx: Context, id: Int, title: String, text: String) {
        runCatching {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "نتیجه‌ی رزرو", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "اعلان بالای صفحه هنگام رزرو موفق"
                enableVibration(true); vibrationPattern = longArrayOf(0, 300, 150, 300)
                enableLights(true); lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
            })
            val open = PendingIntent.getActivity(
                ctx, id, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = android.app.Notification.Builder(ctx, CHANNEL)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(android.app.Notification.BigTextStyle().bigText(text))
                .setSmallIcon(android.R.drawable.checkbox_on_background)
                .setCategory(android.app.Notification.CATEGORY_MESSAGE)
                .setVisibility(android.app.Notification.VISIBILITY_PUBLIC)
                .setShowWhen(true)
                .setColor(0xFF2E7D32.toInt())
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            nm.notify(id, n)
        }
    }

    fun reserved(ctx: Context, food: String, where: String) = show(ctx, 2, "رزروت انجام شد!", "«$food» · $where")
    fun lowCredit(ctx: Context) = show(ctx, 3, "اعتبار کافی نیست", "اعتبارت برای رزرو این غذا کافی نبود؛ کیف پول را شارژ کن.")
}
