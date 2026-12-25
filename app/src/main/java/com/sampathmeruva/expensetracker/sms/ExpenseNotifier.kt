package com.sampathmeruva.expensetracker.sms

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.sampathmeruva.expensetracker.R
import com.sampathmeruva.expensetracker.data.Category
import com.sampathmeruva.expensetracker.data.PendingExpense
import com.sampathmeruva.expensetracker.ui.CategoriseActivity
import com.sampathmeruva.expensetracker.util.Money

object ExpenseNotifier {
    const val EXTRA_PENDING_ID = "pendingId"
    const val EXTRA_CATEGORY_ID = "categoryId"
    const val EXTRA_CATEGORY_NAME = "categoryName"

    /** Android shows at most three buttons. */
    const val MAX_BUTTONS = 3
    private const val CHANNEL = "new_expense"

    fun ask(context: Context, pending: PendingExpense, choices: List<Category>) {
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, CategoriseActivity::class.java)
                .setData(uri(pending.id))
                .putExtra(EXTRA_PENDING_ID, pending.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = base(context)
            .setContentTitle(title(pending))
            .setContentText("Pick a category, or tap for all")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        choices.take(MAX_BUTTONS).forEach { category ->
            val save = PendingIntent.getBroadcast(
                context,
                0,
                // The data makes each button's intent distinct.
                Intent(context, CategoryActionReceiver::class.java)
                    .setData(uri(pending.id, category.id))
                    .putExtra(EXTRA_PENDING_ID, pending.id)
                    .putExtra(EXTRA_CATEGORY_ID, category.id)
                    .putExtra(EXTRA_CATEGORY_NAME, category.name),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            notification.addAction(
                NotificationCompat.Action.Builder(0, "${category.icon} ${category.name}", save)
                    .setAuthenticationRequired(true)
                    .build(),
            )
        }
        show(context, pending.id, notification.build())
    }

    /** Replaces the question with a short confirmation that clears itself. */
    fun confirm(context: Context, pending: PendingExpense, categoryName: String) = show(
        context,
        pending.id,
        base(context)
            .setContentTitle("Saved in $categoryName")
            .setContentText(title(pending))
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(4_000)
            .build(),
    )

    fun cancel(context: Context, pendingId: Long) = manager(context).cancel(pendingId.toInt())

    fun title(pending: PendingExpense): String {
        val amount = Money.format(pending.amountPaise)
        return when (pending.merchant) {
            null -> "$amount spent"
            "ATM" -> "$amount withdrawn"
            else -> "$amount spent at ${pending.merchant}"
        }
    }

    private fun base(context: Context) = NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        // On a locked screen only the public version shows, without the amount.
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("New expense")
                .setContentText("Unlock to choose a category")
                .build(),
        )

    private fun show(context: Context, pendingId: Long, notification: Notification) {
        val manager = manager(context)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "New expenses", NotificationManager.IMPORTANCE_HIGH),
        )
        // Without permission Android drops it, and the expense waits in the review list.
        manager.notify(pendingId.toInt(), notification)
    }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    private fun uri(vararg ids: Long): Uri = Uri.parse("expense://pending/" + ids.joinToString("/"))
}
