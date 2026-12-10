/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

import XCTest

/// Captures the App Store screenshots; it asserts next to nothing about the app. Run it through
/// `tools/ios_store_screenshots.sh` (see docs/play-store-screenshots.md).
final class StoreScreenshotTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUpWithError() throws {
        try XCTSkipUnless(
            ProcessInfo.processInfo.environment["STORE_SCREENSHOTS"] == "1",
            "only runs when capturing store screenshots")
    }

    func testShots() {
        continueAfterFailure = true
        app.launch()
        passStartup(app)
        let keep = app.buttons["Keep Waiting"]
        if keep.waitForExistence(timeout: 35) { keep.tap() }

        let manual = app.buttons["Switch to manual mode"]
        if manual.exists { manual.tap() }
        go("Orion")
        hideControls()
        sleep(3)
        capture(self, "01-orion")

        showControls()
        app.buttons["Night mode"].tap()
        sleep(2)
        hideControls()
        sleep(3)
        capture(self, "09-night")
        showControls()
        // The same button, whatever its label is while night mode is on.
        if app.buttons["Night mode"].exists {
            app.buttons["Night mode"].tap()
        } else {
            app.buttons["Day mode"].tap()
        }
        sleep(2)

        go("Saturn")
        centre()
        sleep(3)
        capture(self, "02-saturn-card")
        if app.buttons["Close"].exists { app.buttons["Close"].tap() }
        sleep(1)
        hideControls()
        app.windows.firstMatch.pinch(withScale: 3, velocity: 2)
        sleep(2)
        if app.buttons["Close"].exists { app.buttons["Close"].tap() }
        // Lets the "Label size" snackbar time out.
        sleep(15)
        hideControls()
        sleep(3)
        capture(self, "03-saturn-zoom")
    }

    /// Twilight over the south-western horizon, grid off.
    func testSunset() {
        continueAfterFailure = true
        app.launch()
        passStartup(app)
        let keep = app.buttons["Keep Waiting"]
        if keep.waitForExistence(timeout: 35) { keep.tap() }
        let manual = app.buttons["Switch to manual mode"]
        if manual.exists { manual.tap() }
        showControls()

        app.buttons["More layers and options"].tap()
        sleep(2)
        for name in ["Celestial grid", "Ecliptic"] {
            let row = app.descendants(matching: .any)[name].firstMatch
            for _ in 0..<5 {
                if row.exists && row.frame.maxY < app.frame.height - 60 { break }
                app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.85)).press(
                    forDuration: 0.05,
                    thenDragTo: app.coordinate(
                        withNormalizedOffset: CGVector(dx: 0.5, dy: 0.55)))
                sleep(1)
            }
            row.tap()
            sleep(1)
        }
        // Layer choices persist, and relaunching is the surest way out of the scrolled sheet.
        app.terminate()
        app.launch()
        passStartup(app)
        if keep.waitForExistence(timeout: 35) { keep.tap() }
        if manual.exists { manual.tap() }
        showControls()
        app.buttons["Deep-sky objects"].tap()

        // No time travel (its banner would be in shot): the runner picks a longitude where it
        // is twilight right now.
        go("Sun")
        showControls()

        for _ in 0..<8 {
            guard let fov = readout("FOV") else { break }
            if fov > 27 && fov < 34 { break }
            app.windows.firstMatch.pinch(
                withScale: fov < 30 ? max(fov / 30, 0.5) : min(fov / 30, 1.6),
                velocity: fov < 30 ? -1 : 1)
            sleep(2)
            showControls()
        }
        for _ in 0..<12 {
            guard let alt = readout("Alt"), let az = readout("Az"),
                abs(alt - 10) > 2 || abs(az - 230) > 3
            else { break }
            // Dragging down looks higher and dragging right looks left.
            let dx = max(-0.25, min(0.25, (az - 230) / 40))
            let dy = max(-0.2, min(0.2, (10 - alt) / 50))
            let from = app.coordinate(withNormalizedOffset: CGVector(dx: 0.55, dy: 0.45))
            from.press(
                forDuration: 0.1,
                thenDragTo: app.coordinate(
                    withNormalizedOffset: CGVector(dx: 0.55 + dx, dy: 0.45 + dy)),
                withVelocity: .slow, thenHoldForDuration: 0.3)
            sleep(2)
            showControls()
        }
        hideControls()
        sleep(12)
        capture(self, "10-sunset")
    }

    func testNight() {
        continueAfterFailure = true
        app.launch()
        passStartup(app)
        let keep = app.buttons["Keep Waiting"]
        if keep.waitForExistence(timeout: 35) { keep.tap() }
        go("Orion")
        showControls()
        app.buttons["Night mode"].tap()
        sleep(3)
        hideControls()
        sleep(4)
        capture(self, "09-night")
        // Leave the app in day mode: the same button, under whichever label it now has.
        showControls()
        let day = app.buttons.matching(
            NSPredicate(format: "label IN {'Night mode', 'Day mode'}")).firstMatch
        if day.exists { day.tap() }
    }

    private func readout(_ name: String) -> Double? {
        let labels = app.staticTexts.allElementsBoundByIndex.map { $0.label }
        guard let i = labels.firstIndex(of: name), i + 1 < labels.count else { return nil }
        return Double(labels[i + 1].filter { "+-.0123456789".contains($0) })
    }

    private func go(_ name: String) {
        showControls()
        app.buttons["Search"].tap()
        let field = app.textViews.firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 5))
        field.tap()
        sleep(1)
        typeSlowly(field, name)
        sleep(1)
        app.buttons["Go"].tap()
        sleep(5)
        let info = app.buttons["Info"]
        let cancel = app.buttons["Cancel"]
        if cancel.waitForExistence(timeout: 5) {
            cancel.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
                .press(forDuration: 0.15)
        }
        sleep(2)
        if info.exists {
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.0, dy: 0.5)).press(
                forDuration: 0.05,
                thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5)))
            sleep(2)
        }
        XCTAssertFalse(info.exists, "search overlay closed")
    }

    private func centre() {
        app.windows.firstMatch.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
    }

    private func tapSky() {
        app.windows.firstMatch.coordinate(withNormalizedOffset: CGVector(dx: 0.85, dy: 0.2)).tap()
        sleep(1)
        if app.buttons["Close"].exists { app.buttons["Close"].tap() }
        sleep(2)
    }

    private func hideControls() { if app.buttons["Search"].exists { tapSky() } }

    private func showControls() { if !app.buttons["Search"].exists { tapSky() } }
}
