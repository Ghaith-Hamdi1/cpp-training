package com.cppquiz

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onFirst
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The real app, end to end, on whatever progress the device has: tabs, a quiz to its results, leaving a lesson. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun exists(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String, ms: Long = 10_000) =
        rule.waitUntil(ms) { rule.onAllNodesWithText(text, substring = text.endsWith(" of")).fetchSemanticsNodes().isNotEmpty() }

    @Before
    fun home() {
        rule.waitUntil(15_000) { exists("Get started") || exists("Courses") }
        if (exists("Get started")) {
            rule.onNodeWithText("Remind me at 18:00").performClick() // no permission dialog
            rule.onNodeWithText("Get started").performClick()
        }
        waitFor("Courses")
    }

    @Test
    fun tabsSwitchAndKeepTheirPlace() {
        rule.onNodeWithText("Practice").performClick()
        waitFor("Quick quiz")
        rule.onNodeWithText("Progress").performClick()
        waitFor("Overall understanding")
        rule.onNodeWithText("Learn").performClick()
        waitFor("Courses")
        rule.onAllNodes(hasText("Learn") and isSelected()).onFirst().assertIsSelected()
    }

    @Test
    fun quizRunsToItsResults() {
        rule.onNodeWithText("Practice").performClick()
        waitFor("Quick quiz")
        rule.onNodeWithText("5").performClick()
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Start 5 questions"))
        rule.onNodeWithText("Start 5 questions").performClick()
        waitFor("1 of 5")
        repeat(5) { i ->
            waitFor("${i + 1} of 5")
            rule.onNodeWithText("Don't know").performClick()
            waitFor("Continue")
            rule.onNodeWithText("Continue").performClick()
        }
        waitFor("Quiz complete")
        rule.onNodeWithText("0 of 5 right", substring = true).assertExists()
    }

    @Test
    fun leavingALessonAsksFirst() {
        rule.onNodeWithText("C++ Fundamentals").performClick()
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Initialization"))
        rule.onNodeWithText("Initialization").performClick()
        waitFor("1 of", ms = 10_000)
        waitFor("Continue") // this lesson starts with an explanation
        rule.onNodeWithText("Continue").performClick() // now in progress
        Espresso.pressBack()
        waitFor("Leave")
        rule.onNodeWithText("Keep going").performClick()
        rule.onNodeWithContentDescription("Close").performClick()
        waitFor("Leave")
        rule.onNodeWithText("Leave").performClick()
        // back on the course screen the lesson was opened from
        rule.waitUntil(10_000) { !exists("Leave the lesson?") && exists("Initialization") && !exists("1 of 9") }
    }
}
