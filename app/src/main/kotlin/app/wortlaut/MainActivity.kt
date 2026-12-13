package app.wortlaut

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.wortlaut.data.Gender
import app.wortlaut.data.Lang
import app.wortlaut.data.Saved
import app.wortlaut.ui.AppRoot
import app.wortlaut.ui.theme.WortlautTheme
import app.wortlaut.widget.SearchWidget


class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // No keep-on-screen condition: the splash leaves with the first frame.
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val model = (application as WortlautApp).model
        handle(intent, model, fresh = savedInstanceState == null)
        setContent {
            WortlautTheme {
                AppRoot(model = model, onFullyDrawn = ::reportFullyDrawn, onExit = ::finish)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent, (application as WortlautApp).model, fresh = false)
    }

    private fun handle(intent: Intent, model: AppModel, fresh: Boolean) {
        val open = intent.getStringArrayExtra(SearchWidget.EXTRA_OPEN)
        when {
            open != null && open.size == 5 -> {
                val saved = Saved(Lang.of(open[0]), open[1], open[2], Gender.of(open[3]), open[4])
                model.newSearch()
                model.open(saved, "w${saved.key}")
            }
            intent.getBooleanExtra(SearchWidget.EXTRA_GRAMMAR, false) -> {
                model.newSearch()
                model.push(Screen.Grammar)
            }
            // Widget tap or launcher tap on a process that is already alive: back to an empty, focused field.
            intent.getBooleanExtra(SearchWidget.EXTRA_FOCUS, false) || !fresh -> model.newSearch()
        }
    }
}
