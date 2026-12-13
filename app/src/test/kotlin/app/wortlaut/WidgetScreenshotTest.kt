package app.wortlaut

import android.os.Looper
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wortlaut.data.Saved
import app.wortlaut.widget.WidgetContent
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the Glance widget to RemoteViews and inflates them, as a launcher would. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "w412dp-h863dp-xhdpi")
class WidgetScreenshotTest {

    private fun shoot(name: String, size: DpSize, recents: List<Saved>) {
        val context = ApplicationProvider.getApplicationContext<TestApp>()
        val views = runBlocking { GlanceRemoteViews().compose(context, size) { WidgetContent(recents) } }.remoteViews
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val density = context.resources.displayMetrics.density
        val parent = FrameLayout(activity).apply { setBackgroundColor(0xFF8A919C.toInt()); setPadding(32, 32, 32, 32) }
        val view = views.apply(activity, parent)
        parent.addView(view, FrameLayout.LayoutParams((size.width.value * density).toInt(), (size.height.value * density).toInt()))
        activity.setContentView(parent, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        shadowOf(Looper.getMainLooper()).idle()
        parent.captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun small() = shoot("widget-small-light", DpSize(380.dp, 56.dp), emptyList())
    @Test fun large() = shoot("widget-large-light", DpSize(380.dp, 204.dp), Fixtures.recents.take(3))
    @Test @Config(qualifiers = "+night") fun largeNight() = shoot("widget-large-dark", DpSize(380.dp, 204.dp), Fixtures.recents.take(3))
}
