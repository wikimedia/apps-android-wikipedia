package org.wikipedia.widgets.dailystreak

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import kotlinx.coroutines.flow.first
import org.wikipedia.Constants
import org.wikipedia.Constants.InvokeSource
import org.wikipedia.R
import org.wikipedia.main.MainActivity
import org.wikipedia.readingstreak.DailyStreakRepository
import org.wikipedia.widgets.WidgetTypes
import org.wikipedia.widgets.components.BaseWidgetContent
import org.wikipedia.widgets.readingchallenge.WidgetColors
import java.time.ZonedDateTime

class DailyStreakWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialStreak = DailyStreakRepository.streak.first()
        provideContent {
            val streak by DailyStreakRepository.streak.collectAsState(initial = initialStreak)
            GlanceTheme {
                DailyStreakWidgetContent(DailyStreakWidgetState.from(streak, ZonedDateTime.now()))
            }
        }
    }
}

private val largeWidgetMinWidth = 250.dp

@Composable
fun DailyStreakWidgetContent(state: DailyStreakWidgetState) {
    val context = LocalContext.current
    val openApp = actionStartActivity(
        MainActivity.newIntent(context)
            .putExtra(Constants.INTENT_EXTRA_INVOKE_SOURCE, InvokeSource.WIDGET)
            .putExtra(Constants.INTENT_WIDGET_TYPE, WidgetTypes.DAILY_STREAK.value)
    )
    // @TODO: rotate the background, copy and baby globe each day once design shares the combinations
    BaseWidgetContent(color = WidgetColors.phoneReadingBackground) {
        val modifier = GlanceModifier.fillMaxSize().clickable(openApp)
        if (LocalSize.current.width >= largeWidgetMinWidth) {
            LargeContent(state, modifier)
        } else {
            SmallContent(state, modifier)
        }
    }
}

@Composable
private fun SmallContent(state: DailyStreakWidgetState, modifier: GlanceModifier) {
    Column(
        modifier = modifier.padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            provider = ImageProvider(R.drawable.wp25_babyglobe_phone),
            contentDescription = null,
            modifier = GlanceModifier.defaultWeight().fillMaxWidth()
        )
        Spacer(modifier = GlanceModifier.height(8.dp))
        StreakTitle(state, iconSize = 16.dp, textSize = 16.sp)
    }
}

@Composable
private fun LargeContent(state: DailyStreakWidgetState, modifier: GlanceModifier) {
    val description = when (state) {
        DailyStreakWidgetState.NoStreak -> R.string.daily_streak_widget_no_streak_description
        is DailyStreakWidgetState.ReadToday -> R.string.daily_streak_widget_read_today_description
        is DailyStreakWidgetState.NotReadYet -> R.string.daily_streak_widget_not_read_yet_description
    }
    val globeSize = (LocalSize.current.height - 32.dp).coerceIn(48.dp, 96.dp)
    Row(
        modifier = modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            StreakTitle(
                state = state,
                iconSize = 20.dp,
                textSize = if (state == DailyStreakWidgetState.NoStreak) 18.sp else 24.sp
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
            Text(
                text = LocalContext.current.getString(description),
                style = TextStyle(
                    fontSize = 13.sp,
                    color = ColorProvider(day = WidgetColors.primary, night = WidgetColors.primary)
                ),
                maxLines = 2
            )
        }
        Spacer(modifier = GlanceModifier.width(8.dp))
        Image(
            provider = ImageProvider(R.drawable.wp25_babyglobe_phone),
            contentDescription = null,
            modifier = GlanceModifier.size(globeSize)
        )
    }
}

@Composable
private fun StreakTitle(state: DailyStreakWidgetState, iconSize: Dp, textSize: TextUnit) {
    val resources = LocalContext.current.resources
    val text = when (state) {
        DailyStreakWidgetState.NoStreak -> resources.getString(R.string.daily_streak_widget_no_streak)
        is DailyStreakWidgetState.ReadToday -> resources.getQuantityString(R.plurals.reading_challenge_small_widget_streak, state.days, state.days)
        is DailyStreakWidgetState.NotReadYet -> resources.getQuantityString(R.plurals.reading_challenge_small_widget_streak, state.days, state.days)
    }
    val streakColor = ColorProvider(day = WidgetColors.phoneReadingContent, night = WidgetColors.phoneReadingContent)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (state is DailyStreakWidgetState.NotReadYet) {
            Image(
                provider = ImageProvider(R.drawable.ic_daily_streak_not_read_yet),
                contentDescription = null,
                modifier = GlanceModifier.size(iconSize)
            )
        } else {
            Image(
                provider = ImageProvider(R.drawable.ic_flame_24dp),
                contentDescription = null,
                modifier = GlanceModifier.size(iconSize),
                colorFilter = ColorFilter.tint(streakColor)
            )
        }
        Spacer(modifier = GlanceModifier.width(4.dp))
        Text(
            text = text,
            style = TextStyle(fontSize = textSize, fontWeight = FontWeight.Medium, color = streakColor),
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 150, heightDp = 150)
@Preview(widthDp = 320, heightDp = 150)
@Composable
private fun DailyStreakWidgetNoStreakPreview() {
    DailyStreakWidgetContent(DailyStreakWidgetState.NoStreak)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 150, heightDp = 150)
@Preview(widthDp = 320, heightDp = 150)
@Composable
private fun DailyStreakWidgetReadTodayPreview() {
    DailyStreakWidgetContent(DailyStreakWidgetState.ReadToday(days = 8))
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 150, heightDp = 150)
@Preview(widthDp = 320, heightDp = 150)
@Composable
private fun DailyStreakWidgetNotReadYetPreview() {
    DailyStreakWidgetContent(DailyStreakWidgetState.NotReadYet(days = 8))
}
