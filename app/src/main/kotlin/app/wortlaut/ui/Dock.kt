package app.wortlaut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.wortlaut.AppModel
import app.wortlaut.R
import app.wortlaut.Screen
import app.wortlaut.saved
import app.wortlaut.seed
import app.wortlaut.ui.theme.Wort

/**
 * The one persistent element, in the thumb zone. On Search it is the live field; everywhere else it is
 * back · search pill · screen actions, so a new lookup is always one tap away.
 */
@Composable
fun Dock(model: AppModel) {
    val screen = model.current
    Row(
        Modifier.fillMaxWidth().background(Wort.colors.bg).padding(Wort.space.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (screen == Screen.Search) {
            SearchField(model, Modifier.weight(1f).padding(horizontal = Wort.space.s1))
            Spacer(Modifier.width(Wort.space.s1))
            IconBtn(R.drawable.ic_menu_book, { model.push(Screen.Grammar) }, tag = "dock_grammar")
        } else {
            IconBtn(R.drawable.ic_arrow_back, { model.back() }, tag = "dock_back")
            Spacer(Modifier.width(Wort.space.s1))
            Row(
                Modifier
                    .weight(1f)
                    .padding(horizontal = Wort.space.s1)
                    .height(Wort.size.field)
                    .clip(RoundedCornerShape(Wort.radius.md))
                    .background(Wort.colors.sunken)
                    .clickable(remember { MutableInteractionSource() }, ripple()) { model.newSearch() }
                    .testTag("dock_search")
                    .padding(horizontal = Wort.space.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) { Sym(R.drawable.ic_search, tint = Wort.colors.textSecondary) }
            Spacer(Modifier.width(Wort.space.s1))
            when (screen) {
                is Screen.Entry -> {
                    val entry = model.entries[screen.id]
                    if (entry != null && entry.hasReference) {
                        IconBtn(R.drawable.ic_table_rows, { model.push(Screen.Reference(screen.id, entry.seed())) }, tag = "dock_reference")
                        Spacer(Modifier.width(Wort.space.s1))
                    }
                    Star(model, screen.id)
                }
                is Screen.Reference -> Star(model, screen.id)
                else -> {}
            }
        }
    }
}

@Composable
private fun Star(model: AppModel, id: Long) {
    val entry = model.entries[id]
    val on = entry != null && entry.saved().key in model.favouriteKeys
    IconBtn(
        if (on) R.drawable.ic_star_fill else R.drawable.ic_star,
        { if (entry != null) model.toggleFavourite(entry.saved()) },
        tint = if (on) Wort.colors.accent else Wort.colors.text,
        tag = "dock_star",
    )
}

@Composable
private fun SearchField(model: AppModel, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val hasText by remember { derivedStateOf { model.query.text.isNotEmpty() } }

    LaunchedEffect(model.focusRequests) {
        focus.requestFocus()
        keyboard?.show()
    }

    Row(
        modifier
            .height(Wort.size.field)
            .background(Wort.colors.surface, RoundedCornerShape(Wort.radius.md))
            .border(2.dp, Wort.colors.accent, RoundedCornerShape(Wort.radius.md))
            .padding(start = Wort.space.s4, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Sym(R.drawable.ic_search, tint = Wort.colors.textSecondary)
        Spacer(Modifier.width(Wort.space.s3))
        BasicTextField(
            state = model.query,
            modifier = Modifier.weight(1f).focusRequester(focus).testTag("search_field"),
            textStyle = Wort.type.title.copy(color = Wort.colors.text, lineHeightStyle = CenteredLines),
            lineLimits = TextFieldLineLimits.SingleLine,
            cursorBrush = SolidColor(Wort.colors.accent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Search,
            ),
            onKeyboardAction = { model.results?.hits?.firstOrNull()?.let(model::open) },
        )
        if (hasText) {
            IconBtn(R.drawable.ic_close, { model.query.clearText() }, tag = "search_clear")
        } else {
            Spacer(Modifier.width(Wort.space.s3))
        }
    }
}
