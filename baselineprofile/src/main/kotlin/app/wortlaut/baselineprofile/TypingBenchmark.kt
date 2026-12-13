package app.wortlaut.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.TraceSectionMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Frame timing while typing a query and while opening an entry (transition must not drop frames). */
@OptIn(ExperimentalMetricApi::class)
@RunWith(AndroidJUnit4::class)
class TypingBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    @Test
    fun typeQuery() = rule.measureRepeated(
        packageName = PACKAGE,
        // "wortlaut.search" spans keystroke → results handed to Compose (see AppModel).
        metrics = listOf(FrameTimingMetric(), TraceSectionMetric("wortlaut.search", TraceSectionMetric.Mode.Average)),
        compilationMode = CompilationMode.Partial(BaselineProfileMode.Require),
        startupMode = StartupMode.WARM,
        iterations = 10,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            waitForSearch()
            clearSearch()
        },
    ) {
        type("verstehen")
    }

    @Test
    fun openEntry() = rule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(BaselineProfileMode.Require),
        startupMode = StartupMode.WARM,
        iterations = 10,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            waitForSearch()
            clearSearch()
            type("haus")
        },
    ) {
        openFirstResult()
        device.pressBack()
        waitForSearch()
    }
}
