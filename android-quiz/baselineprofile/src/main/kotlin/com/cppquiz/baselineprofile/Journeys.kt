package com.cppquiz.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.Until

const val PACKAGE = "com.cppquiz"
private const val WAIT = 5_000L

/** Clicks the element showing [text]; finds it again if Compose redrew it in between. */
private fun MacrobenchmarkScope.tap(text: String): Boolean {
    repeat(3) {
        val o = device.wait(Until.findObject(By.text(text)), WAIT) ?: return false
        try {
            o.click()
            device.waitForIdle()
            return true
        } catch (_: StaleObjectException) {
        }
    }
    return false
}

/** Flings the screen's list down, to compose the rows below the fold. */
private fun MacrobenchmarkScope.scrollDown() {
    repeat(3) {
        val list = device.wait(Until.findObject(By.scrollable(true)), WAIT) ?: return
        try {
            list.fling(Direction.DOWN)
            device.waitForIdle()
            return
        } catch (_: StaleObjectException) {
        }
    }
}

/** Past the first-run screen, if it shows, to the Learn tab. */
fun MacrobenchmarkScope.reachHome() {
    if (device.wait(Until.hasObject(By.text("Get started")), 1_500)) {
        device.findObject(By.text("Remind me at 18:00"))?.click() // reminder off: no permission dialog
        tap("Get started")
    }
    device.wait(Until.hasObject(By.text("Courses")), WAIT)
}

/** What most visits do: the three tabs, a course, and the first steps of a lesson. */
fun MacrobenchmarkScope.mainJourney() {
    reachHome()
    tap("Practice")
    scrollDown()
    tap("Progress")
    scrollDown()
    tap("Learn")
    if (tap("C++ Fundamentals")) {
        scrollDown()
        device.pressBack()
    }
    if (tap("Start lesson")) {
        repeat(3) { if (!tap("Continue")) return@repeat }
        device.pressBack()
        tap("Leave") // the quit-confirm dialog
    }
}
