/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.google.android.stardroid.R
import com.google.android.stardroid.astronomy.LunarPhase
import com.google.android.stardroid.astronomy.MoonWidgetModel
import com.google.android.stardroid.astronomy.SunWidgetModel
import com.google.android.stardroid.astronomy.dayOfCycle
import com.google.android.stardroid.astronomy.illuminationPercent
import com.google.android.stardroid.astronomy.moonWidgetModel
import com.google.android.stardroid.astronomy.sunWidgetModel
import com.google.android.stardroid.surfaces.RiseSetCrossing
import com.google.android.stardroid.surfaces.changeMinutes
import com.google.android.stardroid.surfaces.crossingsInOrder
import com.google.android.stardroid.surfaces.dayOffset
import com.google.android.stardroid.surfaces.hoursAndMinutes
import com.google.android.stardroid.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration
import com.google.android.stardroid.surfaces.MOON_OBJECT_ID as SHARED_MOON_OBJECT_ID

/**
 * The moon-phase home-screen widget (D75): drawn phase disc, phase name, illumination, and
 * today's moonrise/set. Widened to about four cells it adds a sun column: sunrise/set and the
 * day's length. All astronomy lives in `:core:astronomy`'s [moonWidgetModel]; this class only
 * formats and draws. Rendered fresh on every [provideContent] call, so a refresh is just
 * [androidx.glance.appwidget.updateAll] from [MoonWidgetRefreshWorker].
 */
class MoonWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(COMPACT_SIZE) + FULL_SIZES + WIDE_SIZES)

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val entryPoint = widgetEntryPoint(context)
        val now = Clock.System.now()
        val location = entryPoint.settings().savedLocation.first()
        val model = moonWidgetModel(now, location)
        val sun = sunWidgetModel(now, location)
        // Rendered once, outside composition: Responsive composes once per size, and drawing
        // the discs there would make a fresh bitmap per size instead of sharing these two.
        val discs = MoonDiscs(moonDisc(model, DISC_SIZE_PX), moonDisc(model, COMPACT_DISC_SIZE_PX))
        provideContent {
            MoonWidgetContent(model, sun, discs, now, context)
        }
    }

    companion object {
        /** Intent extra: the catalog id whose info card the app opens on widget tap. */
        const val EXTRA_SHOW_OBJECT_ID = "extra_show_object_id"
        const val MOON_OBJECT_ID = SHARED_MOON_OBJECT_ID

        // Responsive picks the largest listed size that fits the placed widget, and LocalSize
        // reports that listed size, not the real one. The extra heights are how the full
        // layout learns how much room it has (see [fullLayoutPlan]). The tall end only matters at
        // larger font scales, so don't trim it. Responsive sizes in total are capped at 16.
        internal val COMPACT_SIZE = DpSize(40.dp, 40.dp)
        internal val FULL_SIZE = DpSize(110.dp, 110.dp)
        internal val FULL_SIZES = (110..190 step 10).map { DpSize(FULL_SIZE.width, it.dp) }

        // About four cells: room for two ~110dp columns side by side. Android 12+ rejects more
        // than 16 responsive sizes ("Too many RemoteViews"), so the wide heights step by 20dp.
        internal val WIDE_WIDTH = 250.dp
        internal val WIDE_SIZES = (110..190 step 20).map { DpSize(WIDE_WIDTH, it.dp) }
    }
}

/**
 * IFTTT: if you change the visuals here, update `res/layout/moon_widget_initial.xml` to match.
 * That layout is the widget's `initialLayout` and picker `previewLayout` — the launcher inflates
 * it in its own process before ours runs, so Glance cannot supply it and the two are kept in
 * sync by hand. Padding, colors, text sizes and the 56dp disc are duplicated there; the
 * layout shrinks its disc to fit when the initial frame lands in a 1x1 cell.
 */
@Composable
private fun MoonWidgetContent(
    model: MoonWidgetModel,
    sun: SunWidgetModel,
    discs: MoonDiscs,
    now: Instant,
    context: Context,
) {
    val heightDp = LocalSize.current.height.value
    val fontScale = context.resources.configuration.fontScale
    // Without a location the sun column stays, asking for one: a widget added from the Sun's
    // card would otherwise show no Sun and no reason why.
    when (moonWidgetLayoutFor(LocalSize.current)) {
        MoonWidgetLayout.COMPACT -> CompactMoonWidget(model, discs.compact, context)
        MoonWidgetLayout.FULL ->
            Column(
                modifier = moonWidgetModifier().padding(FULL_PADDING_DP.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MoonColumn(
                    model,
                    discs.full,
                    now,
                    context,
                    fullLayoutPlan(heightDp, fontScale, model.crossingsInOrder.size),
                    detail = context.getString(R.string.moon_widget_age, model.dayOfCycle),
                )
            }
        MoonWidgetLayout.WIDE -> {
            // Both columns share one plan so their discs and rows line up.
            val plan =
                fullLayoutPlan(
                    heightDp,
                    fontScale,
                    maxOf(model.crossingsInOrder.size, sun.crossingsInOrder.size),
                )
            Row(
                modifier = moonWidgetModifier().padding(FULL_PADDING_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MoonColumn(
                        model,
                        discs.full,
                        now,
                        context,
                        plan,
                        detail = nextPhaseLine(model, context),
                    )
                }
                Spacer(GlanceModifier.width(FULL_PADDING_DP.dp))
                Column(
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SunColumn(sun, now, context, plan)
                }
            }
        }
    }
}

@Composable
private fun CompactMoonWidget(
    model: MoonWidgetModel,
    disc: Bitmap,
    context: Context,
) {
    Column(
        modifier = moonWidgetModifier().padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(disc),
            contentDescription = context.getString(phaseNameRes(model.phase)),
            modifier = GlanceModifier.size(COMPACT_DISC_DP),
        )
        Text(
            text =
                context.getString(
                    R.string.moon_widget_illumination_short,
                    model.illuminationPercent,
                ),
            style =
                TextStyle(
                    color = ColorProvider(STAR_GOLD),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
            maxLines = 1,
            modifier = GlanceModifier.padding(top = 2.dp),
        )
    }
}

private fun moonWidgetModifier(): GlanceModifier =
    GlanceModifier
        .fillMaxSize()
        .background(ImageProvider(R.drawable.widget_background))
        .clickable(
            actionStartActivity<MainActivity>(
                actionParametersOf(
                    ActionParameters.Key<String>(MoonWidget.EXTRA_SHOW_OBJECT_ID) to
                        MoonWidget.MOON_OBJECT_ID,
                ),
            ),
        )

private class MoonDiscs(val full: Bitmap, val compact: Bitmap)

private fun moonDisc(
    model: MoonWidgetModel,
    sizePx: Int,
) = MoonDiscRenderer.render(
    sizePx = sizePx,
    illuminatedFraction = model.illuminatedFraction,
    waxing = model.waxing,
    mirrored = model.mirrored,
)

/** The disc, phase, illumination, a [detail] line when it fits, and the rise and set rows. */
@Composable
private fun MoonColumn(
    model: MoonWidgetModel,
    disc: Bitmap,
    now: Instant,
    context: Context,
    plan: FullLayoutPlan,
    detail: String,
) {
    Image(
        provider = ImageProvider(disc),
        contentDescription = context.getString(phaseNameRes(model.phase)),
        modifier = GlanceModifier.size(plan.discDp.dp),
    )
    Text(
        text = context.getString(phaseNameRes(model.phase)),
        style =
            TextStyle(
                color = ColorProvider(STARLIGHT),
                fontSize = PHASE_SP.sp,
                fontWeight = FontWeight.Medium,
            ),
        maxLines = 1,
        modifier = GlanceModifier.padding(top = PHASE_TOP_GAP_DP.dp),
    )
    Text(
        text =
            context.getString(
                R.string.moon_widget_illumination,
                model.illuminationPercent,
            ),
        style =
            TextStyle(
                color = ColorProvider(STAR_GOLD),
                fontSize = ILLUMINATION_SP.sp,
                fontWeight = FontWeight.Bold,
            ),
        maxLines = 1,
    )
    if (plan.showDetail) DetailLine(detail)
    // One row per crossing: they don't fit side by side in 2 cells.
    TimeRows(
        model.crossingsInOrder,
        plan.timeRows,
        R.string.moon_widget_rise_time,
        R.string.moon_widget_set_time,
        now,
        context,
    )
}

/** The wide layout's right half, row for row level with [MoonColumn]. */
@Composable
private fun SunColumn(
    sun: SunWidgetModel,
    now: Instant,
    context: Context,
    plan: FullLayoutPlan,
) {
    Image(
        provider = ImageProvider(R.drawable.widget_sun),
        contentDescription = context.getString(R.string.sun_widget_icon_description),
        modifier = GlanceModifier.size(plan.discDp.dp),
    )
    Text(
        text = context.getString(R.string.sun_widget_daylight),
        style =
            TextStyle(
                color = ColorProvider(STARLIGHT),
                fontSize = PHASE_SP.sp,
                fontWeight = FontWeight.Medium,
            ),
        maxLines = 1,
        modifier = GlanceModifier.padding(top = PHASE_TOP_GAP_DP.dp),
    )
    Text(
        text = dayLengthLine(sun, context),
        style =
            TextStyle(
                color = ColorProvider(STAR_GOLD),
                fontSize = ILLUMINATION_SP.sp,
                fontWeight = FontWeight.Bold,
            ),
        maxLines = 1,
    )
    val change = sun.dayLengthChange
    // A blank line rather than none keeps the rise and set rows level with the moon's.
    if (plan.showDetail) DetailLine(if (change != null) changeLine(change, context) else " ")
    TimeRows(
        sun.crossingsInOrder,
        plan.timeRows,
        R.string.sun_widget_rise_time,
        R.string.sun_widget_set_time,
        now,
        context,
    )
}

@Composable
private fun DetailLine(text: String) {
    Text(
        text = text,
        style = TextStyle(color = ColorProvider(MUTED), fontSize = DETAIL_SP.sp),
        maxLines = 1,
    )
}

@Composable
private fun TimeRows(
    crossings: List<RiseSetCrossing>,
    rows: Int,
    riseRes: Int,
    setRes: Int,
    now: Instant,
    context: Context,
) {
    crossings.forEachIndexed { index, crossing ->
        TimeRow(
            if (crossing.rise) riseRes else setRes,
            crossing.time,
            now,
            context,
            topPadding = if (index == 0) FIRST_TIME_ROW_GAP_DP.dp else 0.dp,
        )
    }
    // Blank rows keep this column's rows level with the other column's when it has fewer.
    repeat((rows - crossings.size).coerceAtLeast(0)) { blank ->
        val first = crossings.isEmpty() && blank == 0
        Text(
            text = " ",
            style = TextStyle(fontSize = DETAIL_SP.sp),
            maxLines = 1,
            modifier = GlanceModifier.padding(top = if (first) FIRST_TIME_ROW_GAP_DP.dp else 0.dp),
        )
    }
}

private fun dayLengthLine(
    sun: SunWidgetModel,
    context: Context,
): String {
    val length = sun.dayLength
    return when {
        // No location at all: every field is null, which must not read as a polar night.
        sun.sunUp == null -> context.getString(R.string.sun_widget_no_location)
        length != null -> {
            val (hours, minutes) = hoursAndMinutes(length)
            context.getString(R.string.sun_widget_day_length, hours, minutes)
        }
        // Only no crossing at all means polar day or night; otherwise the span just wasn't found.
        sun.riseTime != null || sun.setTime != null -> " "
        sun.sunUp == true -> context.getString(R.string.sun_widget_up_all_day)
        else -> context.getString(R.string.sun_widget_down_all_day)
    }
}

private fun changeLine(
    change: Duration,
    context: Context,
): String {
    val minutes = changeMinutes(change)
    return when {
        minutes > 0 -> context.getString(R.string.sun_widget_day_longer, minutes)
        minutes < 0 -> context.getString(R.string.sun_widget_day_shorter, -minutes)
        else -> context.getString(R.string.sun_widget_day_unchanged)
    }
}

/** "Full moon Dec 4" in the device locale's short month-day order. */
private fun nextPhaseLine(
    model: MoonWidgetModel,
    context: Context,
): String {
    val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMd")
    val date =
        SimpleDateFormat(
            pattern,
            locale,
        ).format(Date(model.nextMajorPhaseTime.toEpochMilliseconds()))
    val res =
        when (model.nextMajorPhase) {
            LunarPhase.FULL -> R.string.moon_widget_next_full
            else -> R.string.moon_widget_next_new
        }
    return context.getString(res, date)
}

/**
 * A "rises 17:42" / "sets 03:12" line in the device's 12/24-hour format. When [time] falls on a
 * different local day than [now] — the widget only refreshes every 12h and at local midnight
 * (see [WidgetScheduler]), so a shown crossing is often tomorrow's — a compact "+1"-style suffix
 * is appended rather than a full date, which wouldn't fit this widget's minimum 2x2 size.
 */
@Composable
private fun TimeRow(
    labelRes: Int,
    time: Instant,
    now: Instant,
    context: Context,
    topPadding: Dp = 0.dp,
) {
    val formatted =
        android.text.format.DateFormat
            .getTimeFormat(context)
            .format(Date(time.toEpochMilliseconds()))
    val offset = dayOffset(now, time, TimeZone.currentSystemDefault())
    val suffix =
        if (offset > 0) context.getString(R.string.moon_widget_time_day_offset, offset) else ""
    Text(
        text = context.getString(labelRes, formatted) + suffix,
        style = TextStyle(color = ColorProvider(MUTED), fontSize = DETAIL_SP.sp),
        maxLines = 1,
        modifier = GlanceModifier.padding(top = topPadding),
    )
}

/** [timeRows] is how many rise/set lines each column makes room for, padding with blanks. */
internal data class FullLayoutPlan(val showDetail: Boolean, val discDp: Int, val timeRows: Int)

private const val FULL_PADDING_DP = 8
private const val DISC_MAX_DP = 56
private const val DISC_MIN_DP = 32

// A text line is about 1.25x its sp size; sp scales with the user's font size, dp doesn't.
// Linear in fontScale, so deliberately conservative under Android 14+ nonlinear scaling.
private const val LINE_HEIGHT_FACTOR = 1.25f
private const val PHASE_SP = 15
private const val ILLUMINATION_SP = 13
private const val DETAIL_SP = 12
private const val PHASE_TOP_GAP_DP = 4
private const val FIRST_TIME_ROW_GAP_DP = 2

/**
 * Decides what fits in [heightDp] at [fontScale] with [timeRows] rise/set lines. The disc is the
 * flexible part (shrinks to [DISC_MIN_DP]); the detail line (the age, or in the wide layout the
 * next phase and the day-length change) is the first thing dropped when even a reduced disc
 * doesn't leave room. Rise/set stay, since they are what the widget is for.
 */
internal fun fullLayoutPlan(
    heightDp: Float,
    fontScale: Float,
    timeRows: Int,
): FullLayoutPlan {
    fun line(sp: Int) = sp * LINE_HEIGHT_FACTOR * fontScale
    val textWithoutAge =
        2 * FULL_PADDING_DP + PHASE_TOP_GAP_DP + line(PHASE_SP) + line(ILLUMINATION_SP) +
            timeRows * line(DETAIL_SP) + if (timeRows > 0) FIRST_TIME_ROW_GAP_DP else 0
    val withAge = heightDp - (textWithoutAge + line(DETAIL_SP))
    val showDetail = withAge >= DISC_MIN_DP
    val room = if (showDetail) withAge else heightDp - textWithoutAge
    return FullLayoutPlan(showDetail, room.toInt().coerceIn(DISC_MIN_DP, DISC_MAX_DP), timeRows)
}

internal enum class MoonWidgetLayout { COMPACT, FULL, WIDE }

/**
 * The full layout needs a 2x2 footprint; anything narrower or shorter gets the compact one.
 * At [MoonWidget.WIDE_WIDTH] the sun column joins it.
 */
internal fun moonWidgetLayoutFor(size: DpSize): MoonWidgetLayout =
    when {
        size.width < MoonWidget.FULL_SIZE.width || size.height < MoonWidget.FULL_SIZE.height ->
            MoonWidgetLayout.COMPACT
        size.width >= MoonWidget.WIDE_WIDTH -> MoonWidgetLayout.WIDE
        else -> MoonWidgetLayout.FULL
    }

private fun phaseNameRes(phase: LunarPhase): Int =
    when (phase) {
        LunarPhase.NEW -> R.string.moon_phase_new
        LunarPhase.WAXING_CRESCENT -> R.string.moon_phase_waxing_crescent
        LunarPhase.FIRST_QUARTER -> R.string.moon_phase_first_quarter
        LunarPhase.WAXING_GIBBOUS -> R.string.moon_phase_waxing_gibbous
        LunarPhase.FULL -> R.string.moon_phase_full
        LunarPhase.WANING_GIBBOUS -> R.string.moon_phase_waning_gibbous
        LunarPhase.LAST_QUARTER -> R.string.moon_phase_last_quarter
        LunarPhase.WANING_CRESCENT -> R.string.moon_phase_waning_crescent
    }

// Rendered at xxhdpi (3 px/dp); Glance scales the bitmap to the Image's dp size.
private const val DISC_SIZE_PX = DISC_MAX_DP * 3
private val COMPACT_DISC_DP = 34.dp
private const val COMPACT_DISC_SIZE_PX = 102
