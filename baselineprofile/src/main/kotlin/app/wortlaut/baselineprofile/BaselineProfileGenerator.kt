package app.wortlaut.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates the Baseline Profile and the Startup Profile.
 * Run: ./gradlew :app:generateReleaseBaselineProfile  (device connected)
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule val rule = BaselineProfileRule()

    /** Launch only: also becomes the Startup Profile that drives DEX layout. */
    @Test
    fun startup() = rule.collect(packageName = PACKAGE, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        waitForSearch()
    }

    /** The whole lookup: launch, type, open an entry, open the reference tables, visit grammar. */
    @Test
    fun lookup() = rule.collect(packageName = PACKAGE) {
        pressHome()
        startActivityAndWait()
        waitForSearch()
        clearSearch()
        type("haus")
        openFirstResult()
        device.pressBack()
        waitForSearch()
        clearSearch()
        type("ging")
        openFirstResult()
        device.pressBack()
        device.pressBack()
        waitForSearch()
        openGrammarHub()
    }
}
