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
     * Macrobenchmark confirms a launch by reading `dumpsys gfxinfo` frame stats, which can come back empty on a software-GPU
     * CI emulator even though the app is up. For a profile run the timing is irrelevant, so: wake the device, try the normal
     * launch, and if that check throws fall back to a plain `am start` and wait (via UiAutomator) for the app window itself.
     * If the window never shows up either, fail with the crash / focus / logcat details in the message.
     */
    private fun MacrobenchmarkScope.launchApp() {
        device.wakeUp()
        device.executeShellCommand("wm dismiss-keyguard")
        device.executeShellCommand("input keyevent 82")
        pressHome()
        try {
            startActivityAndWait { it.putExtra("bench_items", 600) }
            return
        } catch (e: IllegalStateException) {
            // fall through to the plain launch
        }
        killProcess()
        Thread.sleep(1_000)
        device.executeShellCommand("am start -W -n $target/com.iosphone.app.ContactsActivity --ei bench_items 600")
        val shown = device.wait(Until.hasObject(By.pkg(target).depth(0)), 20_000)
        if (!shown) throw IllegalStateException("App window never appeared.\n" + diagnostics())
        device.waitForIdle()
    }

    private fun MacrobenchmarkScope.diagnostics(): String {
        fun keep(text: String, vararg words: String, last: Int) =
            text.lineSequence().filter { l -> words.any { l.contains(it) } }.toList().takeLast(last).joinToString("\n")
        val log = keep(
            device.executeShellCommand("logcat -d -t 3000 -v brief"),
            "AndroidRuntime", "FATAL", "ANR in", "Process $target", target, "ActivityTaskManager", "Choreographer",
            last = 80,
        )
        val focus = keep(device.executeShellCommand("dumpsys window"), "mCurrentFocus", "mFocusedApp", "mKeyguardShowing", "isKeyguardShowing", last = 10)
        val resumed = keep(device.executeShellCommand("dumpsys activity activities"), "topResumedActivity", "ResumedActivity", last = 4)
        val alive = device.executeShellCommand("pidof $target").trim().ifEmpty { "not running" }
        return "pid: $alive\n--- focus ---\n$focus\n--- resumed ---\n$resumed\n--- logcat ---\n$log"
    }
}
