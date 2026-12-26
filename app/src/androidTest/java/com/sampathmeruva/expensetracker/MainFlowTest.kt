package com.sampathmeruva.expensetracker

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sampathmeruva.expensetracker.ui.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class MainFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = rule.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)

    private fun shows(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun addEditAndDeleteAnExpense() {
        // The test phone has no screen lock, so the app asks instead of prompting.
        // Another test may already have opened the app in this process.
        rule.waitUntil(10_000) { shows("Continue without a lock") || shows("Settings") }
        if (shows("Continue without a lock")) {
            saveScreenshot("1-lock")
            rule.onNodeWithText("Continue without a lock").performClick()
        }

        waitFor("Add expense")
        rule.onNodeWithText("Add expense", substring = true).performClick()
        waitFor("Groceries")
        rule.onNodeWithTag("amount").performTextInput("1234.50")
        rule.onNodeWithText("Groceries", substring = true).performClick()
        rule.onNodeWithText("Note (optional)").performScrollTo().performTextInput("Test note")
        saveScreenshot("2-add")
        rule.onNodeWithText("Save").performClick()

        // The note is also visible on the form, so wait for the month screen first.
        waitFor("Add home screen icon")
        waitFor("Test note")
        rule.onNodeWithText("Groceries").assertExists()
        saveScreenshot("3-month")

        rule.onNodeWithText("Test note", substring = true).performClick()
        waitFor("Edit expense")
        rule.onNodeWithTag("amount").performTextReplacement("4321")
        rule.onNodeWithText("Save").performClick()
        waitFor("₹4,321")

        rule.onNodeWithText("Test note", substring = true).performClick()
        waitFor("Edit expense")
        rule.onNodeWithText("Delete").performClick()
        waitFor("Delete this expense?")
        rule.onAllNodes(hasText("Delete"))[1].performClick()
        rule.waitUntilDoesNotExist(hasText("Test note", substring = true), 10_000)

        waitFor("Settings")
        rule.onNodeWithText("Settings").performClick()
        waitFor("Add icon")
        waitFor("Automatic Google backup")
        saveScreenshot("4-settings")
        rule.onNodeWithTag("settings").performScrollToNode(hasText("Tap to rename", substring = true))
    }
}
