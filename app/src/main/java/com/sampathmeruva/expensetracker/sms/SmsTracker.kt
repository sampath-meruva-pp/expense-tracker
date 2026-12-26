package com.sampathmeruva.expensetracker.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import com.sampathmeruva.expensetracker.data.ExpenseDatabase
import com.sampathmeruva.expensetracker.data.PendingExpense
import com.sampathmeruva.expensetracker.data.SeenSms
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SmsTracker {
    /** Older messages are never read. */
    val START_DATE: LocalDate = LocalDate.of(2026, 11, 1)

    fun hasPermission(context: Context): Boolean =
        listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
            .all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** Returns the new pending expense, or null if this isn't a debit or was handled before. */
    suspend fun handle(db: ExpenseDatabase, sender: String, body: String, receivedAt: Long): PendingExpense? {
        val debit = BankSmsParser.parse(sender, body) ?: return null
        // Imported monthly totals already include it.
        if (db.totals().isCovered(receivedAt)) return null
        val pending = PendingExpense(
            amountPaise = debit.amountPaise,
            spentAt = receivedAt,
            merchant = debit.merchant,
            bank = debit.bank,
            last4 = debit.last4,
        )
        val seen = SeenSms(
            smsHash = hash(sender.uppercase() + "|" + body.filterNot(Char::isWhitespace)),
            referenceHash = debit.reference?.let { hash("$it|${debit.amountPaise}") },
            receivedAt = receivedAt,
        )
        return db.pending().addFromSms(pending, seen)?.let { pending.copy(id = it) }
    }

    /**
     * Goes through the inbox from [START_DATE]. It runs each time the app opens, which also
     * catches messages the phone didn't deliver live, for example while saving battery.
     */
    suspend fun scanInbox(context: Context, db: ExpenseDatabase): Int = withContext(Dispatchers.IO) {
        if (!hasPermission(context)) return@withContext 0
        val from = START_DATE.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        var added = 0
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.DATE} >= ?",
            arrayOf(from.toString()),
            "${Telephony.Sms.DATE} ASC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val sender = cursor.getString(0) ?: continue
                val body = cursor.getString(1) ?: continue
                if (handle(db, sender, body, cursor.getLong(2)) != null) added++
            }
        }
        added
    }

    private fun hash(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
