package com.sampathmeruva.expensetracker.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String,
    /** Hidden categories keep their old expenses but cannot be picked for new ones. */
    val hidden: Boolean = false,
)

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("categoryId"), Index("spentAt")],
)
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountPaise: Long,
    val categoryId: Long,
    val spentAt: Long,
    val note: String = "",
    // Filled in only for expenses that came from a bank SMS.
    val merchant: String? = null,
    val bank: String? = null,
    val last4: String? = null,
)

/** A debit found in an SMS that has no category yet, so it isn't in any total. */
@Entity(tableName = "pending_expenses")
data class PendingExpense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountPaise: Long,
    val spentAt: Long,
    val merchant: String?,
    val bank: String?,
    val last4: String?,
)

/**
 * One-way fingerprints of SMS already handled, so none is counted twice, even after its
 * expense was deleted. The message text is not stored.
 */
@Entity(tableName = "seen_sms", indices = [Index("smsHash"), Index("referenceHash")])
data class SeenSms(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val smsHash: String,
    val referenceHash: String?,
    val receivedAt: Long,
)

data class ExpenseRow(
    val id: Long,
    val amountPaise: Long,
    val categoryId: Long,
    val spentAt: Long,
    val note: String,
    val merchant: String?,
    val bank: String?,
    val last4: String?,
    val categoryName: String,
    val categoryIcon: String,
)
