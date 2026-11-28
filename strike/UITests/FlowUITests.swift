import XCTest

final class FlowUITests: XCTestCase {
    override func setUp() {
        super.setUp()
        continueAfterFailure = false
    }

    func testHomeListsModesAndMaps() {
        let app = XCUIApplication()
        app.launch()
        XCTAssertTrue(app.buttons["home.gefecht"].waitForExistence(timeout: 20))
        XCTAssertTrue(app.buttons["home.objekt"].exists)
        XCTAssertTrue(app.buttons["home.freikampf"].exists)
        XCTAssertTrue(app.buttons["home.schwarm"].exists)
        XCTAssertTrue(app.buttons["home.scharf"].exists)
        XCTAssertTrue(app.buttons["home.tutorial"].exists)
        XCTAssertTrue(app.buttons["map.langhof"].exists)
        XCTAssertTrue(app.buttons["map.bruchhalle"].exists)
        XCTAssertTrue(app.buttons["map.firstgrat"].exists)
    }

    func testSettingsRoundTrip() {
        let app = XCUIApplication()
        app.launch()
        XCTAssertTrue(app.buttons["home.settings"].waitForExistence(timeout: 20))
        app.buttons["home.settings"].tap()
        XCTAssertTrue(app.buttons["common.back"].waitForExistence(timeout: 8))
        app.buttons["common.back"].tap()
        XCTAssertTrue(app.buttons["home.about"].waitForExistence(timeout: 8))
        app.buttons["home.about"].tap()
        XCTAssertTrue(app.buttons["common.back"].waitForExistence(timeout: 8))
    }

    func testAutostartMatchSurvives() {
        let app = XCUIApplication()
        app.launchArguments = ["lumvero-route=screen=match,mode=gefecht,map=kernhof,demo=1"]
        app.launch()
        XCTAssertTrue(app.buttons["common.back"].waitForExistence(timeout: 20))
        let shot = XCUIScreen.main.screenshot()
        let attachment = XCTAttachment(screenshot: shot)
        attachment.name = "gefecht-kernhof"
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
