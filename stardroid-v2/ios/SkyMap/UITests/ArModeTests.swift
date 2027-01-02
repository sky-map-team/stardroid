/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

import CoreLocation
import XCTest

/// Through-camera mode on the simulator, over its stand-in camera and compass
/// (camera-ar-launch.md §4.6). `SKYMAP_EXPERIMENTS` only exists in simulator builds.
final class ArModeTests: XCTestCase {
    private let toggle = "Through-camera mode"
    private let shutter = "Share this view"

    override func setUp() {
        continueAfterFailure = false
    }

    override func tearDown() {
        XCUIDevice.shared.orientation = .portrait
    }

    func testShipsDark() {
        let app = launch(flags: "")
        capture(self, "dark-map")
        XCTAssertTrue(app.buttons["More options"].waitForExistence(timeout: 10))
        XCTAssertFalse(app.descendants(matching: .any)[toggle].exists)
    }

    func testCameraWithoutShareHasNoShutter() {
        let app = launch(flags: "camera_ar_enabled")
        turnOn(app)
        sleep(2)
        capture(self, "camera-only")
        XCTAssertFalse(app.buttons[shutter].exists)
    }

    func testCameraUnderTheMap() {
        let app = launch(flags: "camera_ar_enabled")
        capture(self, "1-before")
        turnOn(app)
        sleep(3)
        capture(self, "2-camera-under-map")

        // The first-use banner sits over the middle of the map, where the pinch lands.
        let gotIt = app.buttons["Got it"]
        if gotIt.waitForExistence(timeout: 3) {
            gotIt.tap()
        }

        let window = app.windows.firstMatch
        let unzoomed = ringWidth()
        window.pinch(withScale: 2, velocity: 2)
        sleep(2)
        capture(self, "4-zoomed")
        let zoomed = ringWidth()
        XCTAssertGreaterThan(zoomed, unzoomed * 1.3, "the camera didn't zoom")

        // The zoom holds through a turn.
        XCUIDevice.shared.orientation = .landscapeLeft
        sleep(3)
        capture(self, "5-landscape")
        XCUIDevice.shared.orientation = .portrait
        sleep(3)
        capture(self, "5a-portrait-again")
        XCTAssertEqual(ringWidth(), zoomed, accuracy: zoomed * 0.05, "a turn reset the zoom")
    }

    func testShareToTheSystemSheet() {
        let app = launch(flags: "camera_ar_enabled,share_sky_enabled")
        turnOn(app)
        openCameraControls(app)
        // Dimmed, so the saved picture can be held against the screen's.
        element(app, "Camera dimmer").coordinate(withNormalizedOffset: CGVector(dx: 0.85, dy: 0.5))
            .tap()
        sleep(1)
        capture(self, "6a-dimmed")
        offerLayouts(app)
        XCTAssertTrue(element(app, "Share this sky").exists)
        capture(self, "6-layouts")
        element(app, "Overlay").tap()
        let save = app.cells["Save Image"]
        XCTAssertTrue(save.waitForExistence(timeout: 20), "no share sheet")
        capture(self, "7-share-sheet")
        save.tap()
        answerPhotosPrompt(allow: true)
        sleep(3)
        capture(self, "9-after-save")
        XCTAssertEqual(app.state, .runningForeground)
    }

    func testWithSharingOffThePictureIsOnlySaved() {
        let app = launch(flags: "camera_ar_enabled,share_sky_enabled")
        // Not a defer, which a failure skips, leaving Sharing off for the next test.
        addTeardownBlock { @MainActor in
            self.setSharing(self.launch(flags: "camera_ar_enabled"), on: true)
        }
        setSharing(app, on: false)
        turnOn(app)
        offerLayouts(app)
        XCTAssertTrue(element(app, "Save this sky").exists)
        capture(self, "13-save-layouts")
        element(app, "Overlay").tap()
        // The message is short, and comes at once if the permission was given earlier.
        let saved = element(app, "Saved to Photos")
        if !saved.waitForExistence(timeout: 5) {
            answerPhotosPrompt(allow: true)
            XCTAssertTrue(saved.waitForExistence(timeout: 15), "not saved")
        }
        capture(self, "14-saved")
        XCTAssertFalse(app.cells["Save Image"].exists, "the share sheet opened")
    }

    func testLandscapeLayoutsCanBePicked() {
        let app = launch(flags: "camera_ar_enabled,share_sky_enabled")
        turnOn(app)
        XCUIDevice.shared.orientation = .landscapeLeft
        sleep(3)
        offerLayouts(app)
        sleep(1)
        capture(self, "10-landscape-layouts")
        let choice = element(app, "Side by side")
        XCTAssertTrue(choice.isHittable, "the layouts don't fit in landscape")
        choice.tap()
        XCTAssertTrue(app.cells["Save Image"].waitForExistence(timeout: 20), "no share sheet")
        capture(self, "11-landscape-share-sheet")
    }

    /// The layouts' pixels are freed as the sheet goes, so a mistake there is a crash here.
    func testSharingAgainAfterDismissingAndAfterSharing() {
        let app = launch(flags: "camera_ar_enabled,share_sky_enabled")
        turnOn(app)
        let aboveTheSheet = app.windows.firstMatch
            .coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.1))
        for _ in 1...3 {
            offerLayouts(app)
            sleep(1)
            aboveTheSheet.tap()
            XCTAssertTrue(element(app, "Overlay").isGone(within: 5), "still up")
        }
        for choice in ["Overlay", "Side by side", "Overlay"] {
            offerLayouts(app)
            element(app, choice).tap()
            XCTAssertTrue(app.cells["Copy"].waitForExistence(timeout: 20), "no share sheet")
            aboveTheSheet.tap()
            XCTAssertTrue(app.cells["Copy"].isGone(within: 10), "share sheet stuck")
        }
        XCTAssertEqual(app.state, .runningForeground)
    }

    func testComesBackFromSettingsAndTheBackground() {
        let app = launch(flags: "camera_ar_enabled,share_sky_enabled")
        turnOn(app)
        app.buttons["More options"].tap()
        let settings = element(app, "Settings")
        XCTAssertTrue(settings.waitForExistence(timeout: 5))
        settings.tap()
        sleep(1)
        XCUIDevice.shared.press(.home)
        sleep(2)
        app.activate()
        sleep(2)
        let back = app.buttons["Back"]
        XCTAssertTrue(back.waitForExistence(timeout: 5))
        back.tap()
        sleep(2)
        capture(self, "12-back-on-the-map")
    }

    private func launch(flags: String) -> XCUIApplication {
        // Without a fix, the location timeout's dialog covers the map after 30 s.
        if #available(iOS 16.4, *) {
            XCUIDevice.shared.location = XCUILocation(
                location: CLLocation(latitude: 51.48, longitude: 0))
        }
        let app = XCUIApplication()
        app.launchEnvironment["SKYMAP_EXPERIMENTS"] = flags
        app.launch()
        passStartup(app)
        return app
    }

    private func element(_ app: XCUIApplication, _ label: String) -> XCUIElement {
        app.descendants(matching: .any).matching(identifier: label).firstMatch
    }

    private func turnOn(_ app: XCUIApplication) {
        let camera = element(app, toggle)
        XCTAssertTrue(camera.waitForExistence(timeout: 10), "no camera toggle")
        camera.tap()
    }

    /// The panel starts collapsed (PR 1339); its header is merged with its title for accessibility.
    private func openCameraControls(_ app: XCUIApplication) {
        let header = app.descendants(matching: .any)
            .matching(NSPredicate(format: "label CONTAINS %@", "Show camera controls")).firstMatch
        if header.waitForExistence(timeout: 3) {
            header.tap()
        }
        XCTAssertTrue(element(app, "Camera dimmer").waitForExistence(timeout: 5), "no dimmer")
    }

    private func offerLayouts(_ app: XCUIApplication) {
        let button = app.buttons[shutter]
        XCTAssertTrue(button.waitForExistence(timeout: 10), "no shutter")
        button.tap()
        XCTAssertTrue(element(app, "Overlay").waitForExistence(timeout: 20), "no layouts")
    }

    /// The system asks to add to Photos the first time, and kills an app that can't say why.
    private func answerPhotosPrompt(allow: Bool) {
        let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        let prompt = springboard.alerts.firstMatch
        guard prompt.waitForExistence(timeout: 8) else { return }
        capture(self, "8-photos-prompt")
        let titles = allow ? ["Allow", "OK"] : ["Don’t Allow", "Don't Allow"]
        for title in titles where prompt.buttons[title].firstMatch.exists {
            prompt.buttons[title].firstMatch.tap()
            break
        }
    }

    private func setSharing(_ app: XCUIApplication, on: Bool) {
        app.buttons["More options"].tap()
        let settings = element(app, "Settings")
        XCTAssertTrue(settings.waitForExistence(timeout: 5))
        settings.tap()
        let sharing = app.switches.matching(
            NSPredicate(format: "label BEGINSWITH %@", "Sharing")).firstMatch
        for _ in 1...8 where !sharing.isHittable { app.swipeUp() }
        XCTAssertTrue(sharing.isHittable, "no Sharing setting")
        // A tap during the fling only stops it. Compose gives the state as selected, not a value.
        sleep(2)
        if sharing.isSelected != on { sharing.tap() }
        sleep(1)
        XCTAssertEqual(sharing.isSelected, on, "the Sharing setting didn't change")
        capture(self, "sharing-\(on ? "on" : "off")")
        app.buttons["Back"].tap()
    }

    /// How wide the stand-in scene's magenta centre ring is across the screen, in pixels.
    private func ringWidth() -> Double {
        guard let image = XCUIScreen.main.screenshot().image.cgImage else { return 0 }
        let width = image.width, height = image.height
        var pixels = [UInt8](repeating: 0, count: width * height * 4)
        let drawn = pixels.withUnsafeMutableBytes { buffer -> Bool in
            guard let context = CGContext(
                data: buffer.baseAddress, width: width, height: height, bitsPerComponent: 8,
                bytesPerRow: width * 4, space: CGColorSpaceCreateDeviceRGB(),
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            ) else { return false }
            context.draw(image, in: CGRect(x: 0, y: 0, width: width, height: height))
            return true
        }
        guard drawn else { return 0 }
        let row = height / 2 * width
        let magenta = (0..<width).filter { x in
            let at = (row + x) * 4
            return pixels[at] > 200 && pixels[at + 1] < 90 && pixels[at + 2] > 150
        }
        guard let left = magenta.first, let right = magenta.last else { return 0 }
        return Double(right - left)
    }
}
