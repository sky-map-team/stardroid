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
import androidx.compose.runtime.Composable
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
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.google.android.stardroid.R
import com.google.android.stardroid.analytics.AnalyticsEvents
import com.google.android.stardroid.announcements.AnnouncementAction
import com.google.android.stardroid.announcements.AnnouncementPolicy
import com.google.android.stardroid.announcements.EXTRA_ANNOUNCEMENT_OBJECT
import com.google.android.stardroid.announcements.EXTRA_ANNOUNCEMENT_SEARCH
import com.google.android.stardroid.announcements.Surface
import com.google.android.stardroid.announcements.appVersionCode
import com.google.android.stardroid.events.CountdownTarget
import com.google.android.stardroid.events.SkyEvent
import com.google.android.stardroid.events.TonightSky
import com.google.android.stardroid.events.tonightSky
import com.google.android.stardroid.satellites.tonightSatellitePasses
import com.google.android.stardroid.startup.Experiment
import com.google.android.stardroid.surfaces.dayOffset
import com.google.android.stardroid.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The tonight's-sky widget (D75 phase 2): sunset/darkness header plus up to three ranked
 * highlights from the events engine, each deep-linking to its object's info card. All the
 * astronomy lives in `:core:events`'s [tonightSky]; this class only formats rows.
 */
class TonightWidget : GlanceAppWidget() {
    // LocalSize reports the nearest listed size, not the real one, so list a ladder of widths
    // (down to the provider's minResizeWidth) for the header to adapt to.
    override val sizeMode =
        SizeMode.Responsive(
            (180..400 step 20).map { DpSize(it.dp, 55.dp) }.toSet(),
        )

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val entryPoint = widgetEntryPoint(context)
        val now = Clock.System.now()
        val location = entryPoint.settings().savedLocation.first()
        val showers =
            entryPoint
                .catalogAccess()
                .repository()
                .meteorShowers(entryPoint.localeSource().current)
                .first()
        val sky =
            tonightSky(
                now,
                location,
                showers,
                passes = tonightSatellitePasses(context, location),
            )
        val banner = announcementBanner(entryPoint, context)
        provideContent {
            TonightContent(sky, context, banner)
        }
    }
}

class TonightWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TonightWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetScheduler.ensureScheduled(context)
        trackWidgetEventAsync(
            context,
            AnalyticsEvents.WIDGET_ADDED_EVENT,
            AnalyticsEvents.WIDGET_TYPE_TONIGHT,
        )
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetScheduler.syncSchedule(context)
        trackWidgetEventAsync(
            context,
            AnalyticsEvents.WIDGET_REMOVED_EVENT,
            AnalyticsEvents.WIDGET_TYPE_TONIGHT,
        )
    }
}

/**
 * IFTTT: if you change the visuals here or in [HeaderRow]/[HighlightRow], update
 * `res/layout/tonight_widget_initial.xml` to match. That layout is the widget's `initialLayout`
 * and picker `previewLayout` — the launcher inflates it in its own process before ours runs, so
 * Glance cannot supply it and the two are kept in sync by hand. Padding, colors, text sizes and
 * the 8dp dot with its 9dp gap are duplicated there.
 */
@Composable
private fun TonightContent(
    sky: TonightSky,
    context: Context,
    banner: WidgetBanner?,
) {
    Column(
        modifier =
            GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.widget_background))
                .clickable(openTonightSheet())
                .padding(horizontal = 14.dp, vertical = 10.dp),
        // Centered so short content (one highlight) reads as composed, not as a
        // half-empty box; the provider info lets users resize down to one row.
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val showDarkTime =
            showDarkTime(
                widthDp = LocalSize.current.width.value,
                fontScale = context.resources.configuration.fontScale,
            )
        HeaderRow(sky, context, showDarkTime)
        banner?.let { AnnouncementRow(it) }
        if (sky.highlights.isEmpty()) {
            QuietNight(sky.countdown, context)
        } else {
            for (event in sky.highlights) {
                HighlightRow(event, context)
            }
        }
    }
}

@Composable
private fun HeaderRow(
    sky: TonightSky,
    context: Context,
    showDarkTime: Boolean,
) {
    val date = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date())
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = context.getString(R.string.tonight_widget_header, date),
            style =
                TextStyle(
                    color = ColorProvider(MUTED),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
            maxLines = 1,
            // Takes the leftover width and ellipsizes, so it can never overlap the sun times.
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(8.dp))
        sunTimes(sky, context, showDarkTime)?.let {
            Text(
                text = it,
                style = TextStyle(color = ColorProvider(MUTED), fontSize = 11.sp),
                maxLines = 1,
            )
        }
    }
}

// Width at 1.0 font scale where "Tonight · <date>" and "sun sets X · dark Y" fit on one line.
// LocalSize.width is always a ladder step (20dp apart), so this is a ladder value on purpose.
// At font scale 1.2+ the scaled threshold exceeds the widest step, so sunset only, on purpose.
private const val FULL_HEADER_WIDTH_DP = 340f

/** Whether the header has room for the darkness time; narrower widgets show sunset only. */
internal fun showDarkTime(
    widthDp: Float,
    fontScale: Float,
): Boolean = widthDp >= FULL_HEADER_WIDTH_DP * fontScale

private fun sunTimes(
    sky: TonightSky,
    context: Context,
    showDarkTime: Boolean,
): String? {
    val sunset = sky.sunset?.let { formatTime(context, it) } ?: return null
    val dark = sky.darknessStart?.takeIf { showDarkTime }?.let { formatTime(context, it) }
    return if (dark != null) {
        context.getString(R.string.tonight_widget_sun_times, sunset, dark)
    } else {
        context.getString(R.string.tonight_widget_sunset_only, sunset)
    }
}

@Composable
private fun HighlightRow(
    event: SkyEvent,
    context: Context,
) {
    val line = highlightLine(event, context)
    Row(
        modifier =
            GlanceModifier
                .fillMaxWidth()
                .padding(top = 7.dp)
                .clickable(
                    actionStartActivity<MainActivity>(
                        actionParametersOf(
                            ActionParameters.Key<String>(MoonWidget.EXTRA_SHOW_OBJECT_ID) to
                                line.targetId,
                        ),
                    ),
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(dotRes(event.quality)),
            contentDescription = null,
            modifier = GlanceModifier.size(8.dp),
        )
        Spacer(GlanceModifier.width(9.dp))
        Text(
            text = line.text,
            style = TextStyle(color = ColorProvider(STARLIGHT), fontSize = 13.sp),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = line.trailing,
            style = TextStyle(color = ColorProvider(MUTED), fontSize = 11.sp),
            maxLines = 1,
        )
    }
}

@Composable
private fun QuietNight(
    countdown: CountdownTarget?,
    context: Context,
) {
    Text(
        text = context.getString(R.string.tonight_quiet),
        style = TextStyle(color = ColorProvider(STARLIGHT), fontSize = 13.sp),
        modifier = GlanceModifier.padding(top = 8.dp),
    )
    if (countdown != null) {
        val days = dayOffset(Clock.System.now(), countdown.time, TimeZone.currentSystemDefault())
        Text(
            text =
                context.getString(
                    R.string.tonight_quiet_next,
                    countdownName(countdown, context),
                    days,
                ),
            style = TextStyle(color = ColorProvider(MUTED), fontSize = 12.sp),
            modifier = GlanceModifier.padding(top = 2.dp),
        )
    }
}

/** The widget's slice of an announcement: localized text plus an optional search. */
internal data class WidgetBanner(
    val title: String,
    val body: String,
    val searchQuery: String?,
    val objectId: String? = null,
)

/** The message the widget should carry right now, or null (flag off, opted out, none due). */
private suspend fun announcementBanner(
    entryPoint: WidgetEntryPoint,
    context: Context,
): WidgetBanner? {
    if (!entryPoint.experimentConfig().isEnabled(Experiment.ANNOUNCEMENTS) ||
        !entryPoint.settings().announcementsEnabled.first()
    ) {
        return null
    }
    val message =
        AnnouncementPolicy.next(
            Surface.WIDGET,
            Clock.System.now(),
            entryPoint.announcementSource().current(),
            entryPoint.announcementState().seen.first(),
            appVersionCode(context),
        ) ?: return null
    val text = message.localized(entryPoint.localeSource().current) ?: return null
    val search = message.action as? AnnouncementAction.Search
    return WidgetBanner(text.title, text.body, search?.query, search?.objectId)
}

@Composable
private fun AnnouncementRow(banner: WidgetBanner) {
    val open =
        if (banner.searchQuery != null) {
            val query = banner.searchQuery
            val params =
                buildList {
                    add(ActionParameters.Key<String>(EXTRA_ANNOUNCEMENT_SEARCH) to query)
                    banner.objectId?.let {
                        add(ActionParameters.Key<String>(EXTRA_ANNOUNCEMENT_OBJECT) to it)
                    }
                }
            actionStartActivity<MainActivity>(actionParametersOf(*params.toTypedArray()))
        } else {
            actionStartActivity<MainActivity>()
        }
    Column(
        modifier = GlanceModifier.fillMaxWidth().padding(top = 7.dp).clickable(open),
    ) {
        Text(
            text = banner.title,
            style =
                TextStyle(
                    color = ColorProvider(STARLIGHT),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
            maxLines = 1,
        )
        if (banner.body.isNotBlank()) {
            Text(
                text = banner.body,
                style = TextStyle(color = ColorProvider(MUTED), fontSize = 11.sp),
                maxLines = 2,
            )
        }
    }
}

/** The widget's header and background open the Tonight sheet (D149); a row opens its card. */
private fun openTonightSheet() =
    actionStartActivity<MainActivity>(
        actionParametersOf(
            ActionParameters.Key<Boolean>(MainActivity.EXTRA_SHOW_TONIGHT) to true,
            ActionParameters.Key<String>(MainActivity.EXTRA_TONIGHT_SOURCE) to
                AnalyticsEvents.TONIGHT_SOURCE_WIDGET,
        ),
    )
