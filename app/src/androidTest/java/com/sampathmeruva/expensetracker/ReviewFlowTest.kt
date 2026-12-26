package com.sampathmeruva.expensetracker

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.sampathmeruva.expensetracker.sms.SmsTracker
import com.sampathmeruva.expensetracker.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ReviewFlowTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule =
        GrantPermissionRule.grant(android.Manifest.permission.READ_SMS, android.Manifest.permission.RECEIVE_SMS)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = rule.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)

    @Test
    fun oneChoiceSortsEveryExpenseFromAMerchant() {
        val app = rule.activity.application as ExpenseApp
        val now = System.currentTimeMillis()
        runBlocking {
            listOf(100, 200, 300).forEach {
                SmsTracker.handle(app.database(), "AX-AXISBK-S", "INR $it.00 debited from A/c no. XX1234 at TESTMART on 25-12-26", now)
            }
        }
        rule.waitUntil(10_000) {
            rule.onAllNodesWithText("Continue without a lock").fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodesWithText("Settings").fetchSemanticsNodes().isNotEmpty()
        }
        if (rule.onAllNodesWithText("Continue without a lock").fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithText("Continue without a lock").performClick()
        }

        waitFor("a category")
        saveScreenshot("6-banner")
        rule.onNodeWithText("Tap to sort", substring = true).performClick()
        waitFor("Testmart")
        rule.onNodeWithText("Testmart").performClick()
        waitFor("Testmart: 3 expenses, ₹600")
        saveScreenshot("7-choose")
        rule.onNodeWithText("Travel", substring = true).performScrollTo().performClick()
        rule.waitUntilDoesNotExist(hasText("Testmart", substring = true).and(hasText("3 expenses", substring = true)), 10_000)

        val saved = runBlocking { app.database().expenses().observeBetween(0, Long.MAX_VALUE).first() }
            .filter { it.merchant == "Testmart" }
        assertEquals(3, saved.size)
        assertEquals(setOf("Travel"), saved.map { it.categoryName }.toSet())

        // Other made-up messages may still be waiting, which keeps the review list open.
        rule.waitForIdle()
        if (rule.onAllNodesWithText("Back").fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText("Back").performClick()

        waitFor("Charts")
        rule.onNodeWithText("Charts").performClick()
        waitFor("By category")
        waitFor("Travel")
        saveScreenshot("8-charts")
        rule.onNodeWithText("Travel", substring = true).performScrollTo().performClick()
        waitFor("Only these")
        rule.onNodeWithText("All except these").performClick()
        waitFor("All except Travel")
        saveScreenshot("8b-filter")
        rule.onNodeWithText("Clear").performScrollTo().performClick()
        rule.waitUntilDoesNotExist(hasText("Only these"), 10_000)

        rule.onNodeWithContentDescription("See Travel expenses").performScrollTo().performClick()
        waitFor("3 expenses, ₹600")
        saveScreenshot("8c-category")
        rule.onAllNodesWithText("Testmart", substring = true)[0].performClick()
        waitFor("Edit expense")
        rule.onNodeWithText("Cancel").performClick()
        waitFor("3 expenses, ₹600")
        rule.onNodeWithText("Back").performClick()
        waitFor("By category")
        rule.onNodeWithText("Back").performClick()

        waitFor("Search")
        rule.onNodeWithText("Search").performClick()
        rule.onNodeWithTag("search").performTextInput("testm")
        waitFor("3 expenses, ₹600")
        saveScreenshot("9-search")
        rule.onNodeWithTag("search").performTextReplacement("%")
        waitFor("Nothing found")
    }
}
