package app.wortlaut.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import app.wortlaut.AppModel
import app.wortlaut.Screen
import app.wortlaut.ui.theme.Wort

/** Scopes needed by the shared element (result row headword → entry headword). */
@OptIn(ExperimentalSharedTransitionApi::class)
class NavScopes(val shared: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

val LocalNavScopes = compositionLocalOf<NavScopes?> { null }

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalComposeUiApi::class)
@Composable
fun AppRoot(model: AppModel, onFullyDrawn: () -> Unit, onExit: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Wort.colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .semantics { testTagsAsResourceId = true },
    ) {
        SharedTransitionLayout(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = model.current,
                transitionSpec = {
                    // Content cross-fades; only the headword travels. Never blocks input.
                    fadeIn(tween(Wort.motion.base, easing = Wort.motion.enter)) togetherWith
                        fadeOut(tween(Wort.motion.fast, easing = Wort.motion.exit))
                },
                label = "screen",
            ) { screen ->
                CompositionLocalProvider(LocalNavScopes provides NavScopes(this@SharedTransitionLayout, this)) {
                    when (screen) {
                        Screen.Search -> SearchScreen(model)
                        is Screen.Entry -> EntryScreen(model, screen)
                        is Screen.Reference -> ReferenceScreen(model, screen)
                        Screen.Grammar -> GrammarHub(model)
                        is Screen.Topic -> GrammarTopic(model, screen.id)
                        Screen.About -> AboutScreen(model)
                    }
                }
            }
        }
        Dock(model)
    }
    BackHandler(enabled = model.stack.size > 1) { model.back() }

    // Fully drawn = dictionary open and the search field on screen with focus requested.
    LaunchedEffect(Unit) {
        model.awaitReady()
        onFullyDrawn()
    }
}
