/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

import XCTest

/// Time travel through the shared screens: the clock opening the player at now, the jump sheet
/// from the readout, a popular event, the trip (flash, notice and player), and the way home,
/// captured as test attachments.
final class TimeTravelTests: XCTestCase {
    func testTravelToSunsetAndBack() {
        let app = XCUIApplication()
        app.launch()
        passStartup(app)

        let open = app.buttons["Time travel"]
        XCTAssertTrue(open.waitForExistence(timeout: 10))
        open.tap()
        let readout = timeTravelReadout(app)
        XCTAssertTrue(readout.waitForExistence(timeout: 5), "the clock opens the player")
        sleep(1)
        capture(self, "1-player")

        readout.tap()
        let sunset = app.descendants(matching: .any)["Next evening sunset"].firstMatch
        XCTAssertTrue(sunset.waitForExistence(timeout: 5))
        sleep(1)
        capture(self, "2-sheet")
        sunset.tap()
        sleep(1)
        capture(self, "3-travelling")
        sleep(3)
        capture(self, "4-arrived")

        let home = app.buttons["Exit time travel (back to now)"]
        XCTAssertTrue(home.waitForExistence(timeout: 5))
        home.tap()
        sleep(3)
        capture(self, "5-home")
        XCTAssertFalse(home.exists, "the player hides once home")
    }
}

/// The player's date readout, which opens the jump sheet: the button whose label holds a year.
func timeTravelReadout(_ app: XCUIApplication) -> XCUIElement {
    app.buttons.matching(NSPredicate(format: "label MATCHES %@", ".*[0-9]{4}.*")).firstMatch
}

/// A date or time button in the jump sheet, labelled "Set date, Dec 19, 2026" and the like.
func sheetButton(_ app: XCUIApplication, _ label: String) -> XCUIElement {
    app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", label)).firstMatch
}
