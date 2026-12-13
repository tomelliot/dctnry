package app.wortlaut.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until

const val PACKAGE = "app.wortlaut"
private const val TIMEOUT = 5_000L

/** The app tags its key nodes with testTagsAsResourceId, so these work on the minified release build. */
fun MacrobenchmarkScope.waitForSearch() {
    device.wait(Until.hasObject(By.res("search_field")), TIMEOUT)
}

/** The query outlives Back and a warm start, so start each journey from an empty field. */
fun MacrobenchmarkScope.clearSearch() {
    device.findObject(By.res("search_field")).clear()
    device.wait(Until.gone(By.res("result_row")), TIMEOUT)
}

fun MacrobenchmarkScope.type(text: String) {
    val field = device.findObject(By.res("search_field"))
    field.click()
    for (ch in text) {
        device.executeShellCommand("input text $ch")
        device.waitForIdle(50)
    }
    device.wait(Until.hasObject(By.res("result_row")), TIMEOUT)
}

fun MacrobenchmarkScope.openFirstResult() {
    device.findObject(By.res("result_row")).click()
    device.wait(Until.hasObject(By.res("entry")), TIMEOUT)
}

fun MacrobenchmarkScope.openGrammarHub() {
    device.findObject(By.res("dock_grammar")).click()
    device.wait(Until.hasObject(By.res("grammar_tile")), TIMEOUT)
    device.findObject(By.res("grammar_tile")).click()
    device.wait(Until.hasObject(By.res("grammar_topic")), TIMEOUT)
    device.pressBack()
    device.pressBack()
}
