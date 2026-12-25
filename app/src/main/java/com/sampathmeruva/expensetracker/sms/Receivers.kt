package com.sampathmeruva.expensetracker.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.sampathmeruva.expensetracker.ExpenseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Wakes up for each new SMS and asks for a category if it's a bank debit. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        // Long messages arrive in parts.
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        val sender = parts.firstOrNull()?.originatingAddress ?: return
        val body = parts.joinToString("") { it.messageBody.orEmpty() }
        val receivedAt = System.currentTimeMillis()
        inBackground(context) { app ->
            val db = app.database()
            SmsTracker.handle(db, sender, body, receivedAt)?.let { pending ->
                val choices = db.pending().suggestCategories(pending.merchant, ExpenseNotifier.MAX_BUTTONS)
                ExpenseNotifier.ask(context, pending, choices)
            }
        }
    }
}

/** Handles a tap on a category button in the notification. */
class CategoryActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ExpenseNotifier.EXTRA_PENDING_ID, 0)
        val categoryId = intent.getLongExtra(ExpenseNotifier.EXTRA_CATEGORY_ID, 0)
        val categoryName = intent.getStringExtra(ExpenseNotifier.EXTRA_CATEGORY_NAME).orEmpty()
        inBackground(context) { app ->
            val saved = app.database().pending().categorise(id, categoryId)
            if (saved == null) ExpenseNotifier.cancel(context, id) else ExpenseNotifier.confirm(context, saved, categoryName)
        }
    }
}

private fun BroadcastReceiver.inBackground(context: Context, work: suspend (ExpenseApp) -> Unit) {
    val result = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            work(context.applicationContext as ExpenseApp)
        } catch (e: Exception) {
            // Only the error type: messages could hold details. The next inbox scan retries.
            Log.w("ExpenseTracker", "SMS work failed: ${e.javaClass.simpleName}")
        } finally {
            result.finish()
        }
    }
}
