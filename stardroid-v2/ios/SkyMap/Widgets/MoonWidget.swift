/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

import SkyMapWidgetKit
import SwiftUI
import WidgetKit

/// The Moon widget (Android's MoonWidget, D75): the phase disc, phase name, illumination, day of
/// the cycle and the next rise and set, on the Home Screen and the Lock Screen. The medium size
/// adds a sun column: daylight, its change from yesterday, and sunrise and sunset.
struct MoonWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "MoonWidget", provider: MoonProvider()) { entry in
            MoonWidgetView(entry: entry)
        }
        .configurationDisplayName(widgetText("moon_widget_label"))
        .description(widgetText("moon_widget_description"))
        .supportedFamilies(Self.families)
    }

    private static var families: [WidgetFamily] {
        if #available(iOSApplicationExtension 16.0, *) {
            return [.systemSmall, .systemMedium, .accessoryCircular, .accessoryInline]
        }
        return [.systemSmall, .systemMedium]
    }
}

struct MoonEntry: TimelineEntry {
    let date: Date
    let snapshot: MoonWidgetSnapshot
}

private extension MoonEntry {
    init(_ snapshot: MoonWidgetSnapshot) {
        self.init(date: Date(timeIntervalSince1970: snapshot.epochSeconds), snapshot: snapshot)
    }
}

/// A day of hourly entries computed here, in the extension, so they never go stale while the app
/// goes unopened (§6.2). The app reloads the timeline when it goes to the background, which picks
/// up a changed location.
struct MoonProvider: TimelineProvider {
    func placeholder(in context: Context) -> MoonEntry { Self.entries(hours: 0)[0] }

    func getSnapshot(in context: Context, completion: @escaping (MoonEntry) -> Void) {
        completion(Self.entries(hours: 0)[0])
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<MoonEntry>) -> Void) {
        completion(Timeline(entries: Self.entries(hours: 24), policy: .atEnd))
    }

    private static func entries(hours: Int32) -> [MoonEntry] {
        MoonWidgets.shared
            .snapshots(startEpochSeconds: Date().timeIntervalSince1970, hours: hours)
            .map(MoonEntry.init)
    }
}

struct MoonWidgetView: View {
    let entry: MoonEntry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        content
            .widgetURL(URL(string: MoonWidgets.shared.link))
    }

    @ViewBuilder
    private var content: some View {
        let snapshot = entry.snapshot
        let phase = widgetText(snapshot.phaseNameKey)
        switch family {
        case .accessoryInline:
            Text(verbatim: "\(phase) \(percentShort)").widgetSurface(.clear)
        case .accessoryCircular:
            circular.widgetSurface(.clear)
        case .systemMedium:
            medium(phase: phase).widgetSurface(WidgetInk.surface)
        default:
            full(phase: phase).widgetSurface(WidgetInk.surface)
        }
    }

    private var percentShort: String {
        widgetText("moon_widget_illumination_short", entry.snapshot.illuminationPercent)
    }

    private var circular: some View {
        ZStack {
            if #available(iOSApplicationExtension 16.0, *) {
                AccessoryWidgetBackground()
            }
            VStack(spacing: 1) {
                MoonDiscView(snapshot: entry.snapshot).frame(width: 26, height: 26)
                Text(percentShort).font(.system(size: 11, weight: .bold))
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel(widgetText(entry.snapshot.phaseNameKey))
    }

    private func full(phase: String) -> some View {
        moonColumn(
            phase: phase,
            detail: widgetText("moon_widget_age", entry.snapshot.dayOfCycle),
            rows: entry.snapshot.crossings.count)
            .lineLimit(1)
            .minimumScaleFactor(0.8)
    }

    /// The medium widget: the moon column beside the sun column, rows level.
    private func medium(phase: String) -> some View {
        let rows = max(entry.snapshot.crossings.count, entry.snapshot.sunCrossings.count)
        return HStack(alignment: .top, spacing: 8) {
            moonColumn(phase: phase, detail: nextPhaseLine, rows: rows).frame(maxWidth: .infinity)
            sunColumn(rows: rows).frame(maxWidth: .infinity)
        }
        .lineLimit(1)
        .minimumScaleFactor(0.8)
    }

    private func moonColumn(phase: String, detail: String, rows: Int) -> some View {
        let snapshot = entry.snapshot
        return VStack(spacing: 0) {
            MoonDiscView(snapshot: snapshot)
                .frame(width: 64, height: 64)
                .accessibilityLabel(phase)
            Text(phase)
                .font(.system(size: 15, weight: .medium))
                .foregroundColor(WidgetInk.starlight)
                .padding(.top, 6)
            Text(widgetText("moon_widget_illumination", snapshot.illuminationPercent))
                .font(.system(size: 13, weight: .bold))
                .foregroundColor(WidgetInk.starGold)
            Text(detail)
                .font(.system(size: 12))
                .foregroundColor(WidgetInk.muted)
            crossingRows(
                snapshot.crossings, rows: rows,
                rise: "moon_widget_rise_time", set: "moon_widget_set_time")
        }
    }

    private func sunColumn(rows: Int) -> some View {
        let snapshot = entry.snapshot
        return VStack(spacing: 0) {
            Image(systemName: "sun.max.fill")
                .resizable()
                .scaledToFit()
                .foregroundColor(WidgetInk.starGold)
                .frame(width: 52, height: 52)
                .frame(width: 64, height: 64)
                .accessibilityLabel(widgetText("sun_widget_icon_description"))
            Text(widgetText("sun_widget_daylight"))
                .font(.system(size: 15, weight: .medium))
                .foregroundColor(WidgetInk.starlight)
                .padding(.top, 6)
            Text(dayLengthLine)
                .font(.system(size: 13, weight: .bold))
                .foregroundColor(WidgetInk.starGold)
            // A blank line when there's no change keeps the rise and set rows level with the moon's.
            Text(changeLine ?? " ")
                .font(.system(size: 12))
                .foregroundColor(WidgetInk.muted)
            crossingRows(
                snapshot.sunCrossings, rows: rows,
                rise: "sun_widget_rise_time", set: "sun_widget_set_time")
        }
    }

    /// The rise and set lines, padded with blanks to [rows] so both medium columns stay level.
    private func crossingRows(
        _ crossings: [MoonWidgetCrossing], rows: Int, rise: String, set: String
    ) -> some View {
        let lines = crossings.map { crossingLine($0, rise: rise, set: set) }
            + Array(repeating: " ", count: max(0, rows - crossings.count))
        return ForEach(Array(lines.enumerated()), id: \.offset) { index, line in
            Text(line)
                .font(.system(size: 12))
                .foregroundColor(WidgetInk.muted)
                .padding(.top, index == 0 ? 2 : 0)
        }
    }

    /// "Full moon Dec 4", in the locale's month-day order.
    private var nextPhaseLine: String {
        let date = Date(timeIntervalSince1970: entry.snapshot.nextMajorPhaseEpochSeconds)
            .formatted(.dateTime.month(.abbreviated).day())
        return widgetText(entry.snapshot.nextMajorPhaseKey, date)
    }

    private var dayLengthLine: String {
        let snapshot = entry.snapshot
        // Without a location every sun field is empty, which must not read as polar night.
        guard snapshot.hasSun else { return widgetText("sun_widget_no_location") }
        guard snapshot.dayLengthMinutes >= 0 else {
            // Only no crossing at all means polar day or night; otherwise the span wasn't found.
            guard snapshot.sunCrossings.isEmpty else { return " " }
            return widgetText(snapshot.sunUp ? "sun_widget_up_all_day" : "sun_widget_down_all_day")
        }
        return widgetText(
            "sun_widget_day_length", snapshot.dayLengthMinutes / 60, snapshot.dayLengthMinutes % 60)
    }

    private var changeLine: String? {
        let snapshot = entry.snapshot
        guard snapshot.hasDayLengthChange else { return nil }
        let minutes = snapshot.dayLengthChangeMinutes
        if minutes > 0 { return widgetText("sun_widget_day_longer", minutes) }
        if minutes < 0 { return widgetText("sun_widget_day_shorter", -minutes) }
        return widgetText("sun_widget_day_unchanged")
    }

    /// "rises 17:42", with " +1" when it falls on a later local day than the entry.
    private func crossingLine(_ crossing: MoonWidgetCrossing, rise: String, set: String) -> String {
        let time = Date(timeIntervalSince1970: crossing.epochSeconds)
            .formatted(date: .omitted, time: .shortened)
        let line = widgetText(crossing.rise ? rise : set, time)
        guard crossing.dayOffset > 0 else { return line }
        return line + widgetText("moon_widget_time_day_offset", crossing.dayOffset)
    }
}
