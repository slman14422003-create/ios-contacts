package com.iosphone.contacts.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates the baseline + startup profile of the Contacts app.
 *
 *   CI:      GitHub Actions > "Baseline profile" > Run workflow (uses a Gradle managed device)
 *   Locally: gradle :app:generateBaselineProfile   (with baselineProfile { useConnectedDevices = true } for a real phone)
 *
 * The journey walks the screens a person actually uses in the first minute: cold start, a long fling in both
 * directions (the list rows are the hottest code), the tabs, and a push / pop. The app is built with BENCH = true
 * for this variant only, which seeds a synthetic list (bench_items) so an empty emulator still has rows to scroll.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    private val target: String =
        InstrumentationRegistry.getArguments().getString("targetAppId") ?: "com.iosphone.contacts"

    @Test
    fun generate() = rule.collect(
        packageName = target,
        includeInStartupProfile = true,
    ) {
        // Runtime permissions, so the app lands on its real screens and not on the permission gate.
        listOf("android.permission.READ_CONTACTS", "android.permission.WRITE_CONTACTS", "android.permission.READ_CALL_LOG", "android.permission.READ_PHONE_STATE", "android.permission.POST_NOTIFICATIONS", "android.permission.CALL_PHONE").forEach { device.executeShellCommand("pm grant $target $it") }

        launchApp()

        val list = device.wait(Until.findObject(By.scrollable(true)), 8_000)
        if (list != null) {
            list.setGestureMargin(device.displayWidth / 5)
            repeat(5) { list.fling(Direction.DOWN); device.waitForIdle() }
            repeat(3) { list.fling(Direction.UP); device.waitForIdle() }
        }
        // Open the first row (detail / conversation) and come back: the push, the shared-element hop and the pop.
        device.findObject(By.scrollable(true))?.findObject(By.clickable(true))?.click()
        device.waitForIdle()
        Thread.sleep(600)
        device.pressBack()
        device.waitForIdle()
    }

    /**
     * A fresh managed emulator can still be on the lock screen, and then the activity is started but never draws a
     * frame ("Unable to confirm activity launch completion"). Wake + dismiss the keyguard first, retry once, and if it
     * still fails put the crash / ActivityManager lines of logcat into the exception so the CI log shows the real cause.
     */
    private fun MacrobenchmarkScope.launchApp() {
        for (attempt in 1..2) {
            device.wakeUp()
            device.executeShellCommand("wm dismiss-keyguard")
            device.executeShellCommand("input keyevent 82")
            pressHome()
            try {
                startActivityAndWait { it.putExtra("bench_items", 600) }
                return
            } catch (e: IllegalStateException) {
                if (attempt == 2) {
                    val log = device.executeShellCommand("logcat -d -t 400 -v brief AndroidRuntime:E ActivityManager:I WindowManager:W *:F")
                    throw IllegalStateException("${e.message}\n--- logcat ---\n$log", e)
                }
                killProcess()
                Thread.sleep(2_000)
            }
        }
    }
}
