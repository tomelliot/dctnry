package app.wortlaut.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import app.wortlaut.R
import app.wortlaut.data.Gender
import app.wortlaut.data.Lang
import app.wortlaut.data.Saved
import app.wortlaut.ui.theme.DarkWortColors
import app.wortlaut.ui.theme.LightWortColors
import app.wortlaut.ui.theme.WortColors

/** Day/night pair from the same tokens the app uses. Glance cannot use the bundled font: system font. */
private fun token(pick: (WortColors) -> Color) = ColorProvider(pick(LightWortColors), pick(DarkWortColors))

private fun genderToken(g: Gender?) = token {
    when (g) { Gender.M -> it.genderM; Gender.F -> it.genderF; Gender.N -> it.genderN; Gender.PL -> it.genderPl; null -> it.edge }
}

@Composable
fun WidgetContent(recents: List<Saved>) {
    val large = LocalSize.current.height >= SearchWidget.LARGE.height && recents.isNotEmpty()
    if (!large) {
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) { Bar(56, 28) }
    } else {
        Column(GlanceModifier.fillMaxSize().background(token { it.bg }).cornerRadius(22.dp).padding(8.dp), verticalAlignment = Alignment.Bottom) {
            // Same order as the app: the most recent lookup sits next to the search bar.
            for (s in recents.take(3).reversed()) RecentRow(s)
            Spacer(GlanceModifier.height(4.dp))
            Bar(48, 16)
        }
    }
}

/** Search bar: tap → focused search; the book → grammar hub. */
@Composable
private fun Bar(height: Int, radius: Int) {
    val context = LocalContext.current
    Row(
        GlanceModifier.fillMaxWidth().height(height.dp).background(token { it.surface }).cornerRadius(radius.dp)
            .clickable(actionStartActivity(SearchWidget.searchIntent(context))).padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(ImageProvider(R.drawable.ic_search), null, GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(token { it.textSecondary }))
        Spacer(GlanceModifier.defaultWeight())
        Box(GlanceModifier.size(48.dp).clickable(actionStartActivity(SearchWidget.grammarIntent(context))), contentAlignment = Alignment.Center) {
            Image(ImageProvider(R.drawable.ic_menu_book), null, GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(token { it.text }))
        }
    }
}

@Composable
private fun RecentRow(s: Saved) {
    val context = LocalContext.current
    val german = s.lang == Lang.DE
    val lemma: @Composable () -> Unit = {
        if (german && s.gender != null) {
            Text(s.gender!!.article + " ", style = TextStyle(color = genderToken(s.gender), fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        }
        Text(s.lemma, style = TextStyle(color = token { it.text }, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
    val edge: @Composable () -> Unit = {
        Box(GlanceModifier.width(3.dp).height(20.dp).background(genderToken(s.gender.takeIf { german })).cornerRadius(2.dp)) {}
    }
    Row(
        GlanceModifier.fillMaxWidth().height(44.dp).clickable(actionStartActivity(SearchWidget.openIntent(context, s))).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val summary = TextStyle(color = token { it.textSecondary }, fontSize = 14.sp, textAlign = if (german) TextAlign.End else TextAlign.Start)
        if (german) {
            edge(); Spacer(GlanceModifier.width(10.dp)); lemma(); Spacer(GlanceModifier.width(10.dp))
            Text(s.summary, GlanceModifier.defaultWeight(), summary, maxLines = 1)
            Spacer(GlanceModifier.width(13.dp))
        } else {
            Spacer(GlanceModifier.width(13.dp))
            Text(s.summary, GlanceModifier.defaultWeight(), summary, maxLines = 1)
            Spacer(GlanceModifier.width(10.dp)); lemma(); Spacer(GlanceModifier.width(10.dp)); edge()
        }
    }
}
