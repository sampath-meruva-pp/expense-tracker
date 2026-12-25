package com.sampathmeruva.expensetracker

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sampathmeruva.expensetracker.ui.QuickAddActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class QuickAddTest {
    @get:Rule
    val rule = createAndroidComposeRule<QuickAddActivity>()

    @Test
    fun amountPlusCategoryPlusSaveStoresTheExpense() {
        // Held here because the rule can't reach the activity once it has closed.
        val activity = rule.activity
        val app = activity.application as ExpenseApp
        rule.waitUntilAtLeastOneExists(hasText("Fuel", substring = true), 10_000)
        rule.onNodeWithText("Save").assertIsNotEnabled()
        rule.onNodeWithTag("amount").performTextInput("250.50")
        rule.onNodeWithText("Save").assertIsNotEnabled()
        rule.onNodeWithText("Fuel", substring = true).performClick()
        saveScreenshot("5-quick-add")
        rule.onNodeWithText("Save").performClick()
        rule.waitUntil(10_000) { activity.isFinishing }

        val saved = runBlocking { app.database().expenses().observeBetween(0, Long.MAX_VALUE).first() }
        assertEquals(25_050L, saved.first().amountPaise)
        assertEquals("Fuel", saved.first().categoryName)
    }
}
