/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

import XCTest

/// Through-camera mode on the simulator, over its stand-in camera and compass
/// (camera-ar-launch.md §4.6). `SKYMAP_EXPERIMENTS` only exists in simulator builds.
final class ArModeTests: XCTestCase {
    private let toggle = "Through-camera mode"

    override func setUp() {
        continueAfterFailure = false
    }

    override func tearDown() {
        XCUIDevice.shared.orientation = .portrait
    }

    func testShipsDark() {
        let app = XCUIApplication()
        app.launch()
        passStartup(app)
        capture(self, "dark-map")
        XCTAssertTrue(app.buttons["More options"].waitForExistence(timeout: 10))
        XCTAssertFalse(app.descendants(matching: .any)[toggle].exists)
    }

    func testCameraWithoutShareHasNoShutter() {
        let app = launch(flags: "camera_ar_enabled")
        turnOn(app)
        sleep(2)
        capture(self, "camera-only")
        XCTAssertFalse(app.buttons["Share this view"].exists)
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

    func testComesBackFromSettingsAndTheBackground() {
        let app = launch(flags: "camera_ar_enabled")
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
