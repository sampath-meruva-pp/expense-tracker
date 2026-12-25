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
)

data class ExpenseRow(
    val id: Long,
    val amountPaise: Long,
    val categoryId: Long,
    val spentAt: Long,
    val note: String,
    val categoryName: String,
    val categoryIcon: String,
)
