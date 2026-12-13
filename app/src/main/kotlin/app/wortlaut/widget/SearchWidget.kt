package app.wortlaut.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import app.wortlaut.MainActivity
import app.wortlaut.WortlautApp
import app.wortlaut.data.Saved
import kotlinx.coroutines.withContext

/** Search-bar widget; at the taller size it also lists the last three recents. */
class SearchWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as WortlautApp
        val recents = withContext(app.dictDispatcher) { app.userStore.recents(3) }
        provideContent { WidgetContent(recents) }
    }

    companion object {
        val SMALL = DpSize(180.dp, 48.dp)
        val LARGE = DpSize(180.dp, 180.dp)

        const val EXTRA_FOCUS = "app.wortlaut.FOCUS"
        const val EXTRA_OPEN = "app.wortlaut.OPEN"
        const val EXTRA_GRAMMAR = "app.wortlaut.GRAMMAR"

        fun searchIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).putExtra(EXTRA_FOCUS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)

        fun grammarIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).setAction("app.wortlaut.GRAMMAR").putExtra(EXTRA_GRAMMAR, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun openIntent(context: Context, s: Saved): Intent =
            Intent(context, MainActivity::class.java).setAction("app.wortlaut.OPEN.${s.key}")
                .putExtra(EXTRA_OPEN, arrayOf(s.lang.code, s.lemma, s.pos, s.gender?.code.orEmpty(), s.summary))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

class SearchWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SearchWidget()
}
