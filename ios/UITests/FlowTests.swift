import XCTest

/// Walks through every screen the way a person would, saving a picture of each.
@MainActor
final class FlowTests: XCTestCase {
    private var app: XCUIApplication!
    private var auditProblems: [String] = []

    private var today: String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "EEEE"
        return formatter.string(from: Date())
    }

    // MARK: Flows

    func testFirstLaunchProfileAndRemovingData() {
        launch()
        wait(button("Skip for now", scroll: false))
        shot("01-welcome")
        tap("Skip for now")
        expect("No plan yet. Create one to get started.")
        shot("02-home-empty")

        tab("Settings")
        tap("Save changes")
        expect("Enter your first name.")
        type("Sam", into: "First name")
        type("5", into: "Height: feet")
        type("10", into: "Height: inches")
        type("185", into: "Current weight (lb)")
        type("175", into: "Goal weight (lb, optional)")
        tap("Save changes")
        expect("Profile saved.")
        shot("03-settings")

        tab("Home")
        expect("Hi, Sam")
        reveal(element(containing: "BMI 26.5"))
        shot("04-home-body")

        tab("Settings")
        tap("Remove all data")
        app.alerts.buttons["Remove all data"].tap()
        tab("Home")
        reveal(element(containing: "Log your weight to start a trend line."))

        tab("Settings")
        tap("Remove everything")
        app.alerts.buttons["Remove everything"].tap()
        wait(button("Skip for now", scroll: false))
    }

    func testPlanRecordAndTotals() {
        launch()
        tap("Skip for now")
        tap("Create a plan")
        tap("Choose exercises")
        expect("Pick at least one training day.")
        let toggle = app.switches[today]
        reveal(toggle)
        toggle.switches.firstMatch.tap()
        shot("05-plan-days")
        tap("Choose exercises")

        exercise("Squats").tap()
        exercise("Romanian Deadlift").tap()
        shot("06-plan-exercises")
        tap("Review plan")
        shot("07-plan-review")
        tap("Looks good")
        wait(app.staticTexts["Plan saved"])
        shot("08-plan-saved")
        tap("Back to home")

        tap("Record this day")
        type("5", into: "Reps Squats")
        tap("Save workout")
        expect("Enter sets, reps, and weight for Squats.")
        type("3", into: "Sets Squats")
        type("185", into: "Weight Squats")
        tap("Rate Squats 4 of 5")
        shot("09-record")
        tap("Save workout")

        expect("Day total 2,775 lb")
        shot("10-home-after-workout")
        tap("History")
        expect("Squats · 3 x 5 · 185 lb · 4/5")
        shot("11-history")

        tab("Volume")
        expect("1 workouts, 3 sets, 15 reps")
        shot("12-volume")
        tap("Show weekly numbers as a table")
        reveal(element(containing: "est. 1RM"))
        shot("13-volume-details")

        tab("Home")
        app.navigationBars.buttons.firstMatch.tap()
        reveal(element(containing: "My progress"))
        shot("14-home-progress")
    }

    func testRecommendAWorkout() {
        launch()
        tap("Skip for now")
        tap("Recommend a workout")
        tap("Chest")
        tap("Suggest a plan")
        reveal(element(containing: "Why this plan fits muscle growth"))
        shot("15-recommend")
        tap("Review and save")
        expect("Saving replaces your current weekly schedule.")
        shot("16-recommend-review")
        tap("Looks good")
        tap("Back to home")
        expect("Hi")
    }

    func testLibraryAndTools() {
        launch()
        tap("Skip for now")
        tab("Exercises")
        expect("exercises with photos and how-to videos")
        shot("17-library")
        let search = app.searchFields.firstMatch
        search.tap()
        search.typeText("Barbell Squat")
        exercise("Barbell Squat").tap()
        expect("Form pointers")
        shot("18-exercise-detail")

        tab("Home")
        tap("BMI")
        type("80", into: "Weight (kg)")
        type("1.8", into: "Height (meters)")
        tap("Calculate")
        expect("Your BMI: 24.69")
        shot("19-bmi")
        app.navigationBars.buttons.firstMatch.tap()
        tap("Plates")
        tap("Add a 45 lb plate")
        expect("Total: 135 lb")
        shot("20-plates")
    }

    func testDarkModeAndAccessibility() throws {
        launch(["-theme", "dark"])
        tap("Skip for now")
        shot("21-home-dark")
        try audit("Home")
        tab("Exercises")
        expect("exercises with photos")
        shot("22-library-dark")
        try audit("Exercises")
        tab("Volume")
        expect("No sets logged in this range yet.")
        try audit("Volume")
        tab("Settings")
        shot("23-settings-dark")
        try audit("Settings")
        XCTAssertTrue(auditProblems.isEmpty, auditProblems.joined(separator: "\n"))
    }

    // MARK: Helpers

    private func launch(_ arguments: [String] = []) {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launchArguments = ["-reset"] + arguments
        app.launch()
    }

    private func audit(_ screen: String) throws {
        // A screen still sliding in reads as low contrast
        Thread.sleep(forTimeInterval: 2)
        let window = app.windows.firstMatch.frame
        let tabBar = app.tabBars.firstMatch.frame.minY
        try app.performAccessibilityAudit { issue in
            // Contrast can't be measured on something scrolled off a side or behind the tab bar
            if issue.auditType == .contrast, let frame = issue.element?.frame,
               frame.minX < window.minX || frame.maxX > window.maxX || frame.maxY > tabBar {
                return true
            }
            // Printed so the build log says which element it was
            let problem = "accessibility on \(screen): \(issue.compactDescription): \(issue.element?.debugDescription.prefix(300) ?? "")"
            print("error: \(problem)")
            // Kept for the end, so one run lists every screen's problems
            self.auditProblems.append(problem)
            return true
        }
    }

    private func shot(_ name: String) {
        let attachment = XCTAttachment(screenshot: app.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    private func wait(_ element: XCUIElement) {
        XCTAssertTrue(element.waitForExistence(timeout: 15), "Missing \(element)")
    }

    /// Scrolls until the element can be touched.
    private func reveal(_ element: XCUIElement) {
        _ = element.waitForExistence(timeout: 3)
        var swipes = 0
        while !(element.exists && element.isHittable) && swipes < 30 {
            if element.exists && !element.frame.isEmpty {
                // Toward it, a short way at a time so it isn't flung past
                drag(down: element.frame.midY > app.frame.height * 0.4)
            } else {
                // Not on screen yet: down the page first, then back up
                drag(down: swipes < 15)
            }
            swipes += 1
        }
        let keyboard = app.keyboards.firstMatch.exists ? "keyboard at \(app.keyboards.firstMatch.frame)" : "no keyboard"
        let place = element.exists ? "at \(element.frame) of \(app.frame), \(keyboard)" : "not found, \(keyboard)"
        XCTAssertTrue(element.exists && element.isHittable, "Can't reach \(element), \(place)")
    }

    /// Moves the page by dragging its left margin, above where the keyboard would be and clear of
    /// any control. "Down" means further down the page.
    private func drag(down: Bool) {
        let upper = app.coordinate(withNormalizedOffset: CGVector(dx: 0.02, dy: 0.3))
        let lower = app.coordinate(withNormalizedOffset: CGVector(dx: 0.02, dy: 0.52))
        (down ? lower : upper).press(forDuration: 0.05, thenDragTo: down ? upper : lower)
    }

    private func element(containing text: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", text)).firstMatch
    }

    private func expect(_ text: String) {
        let found = element(containing: text)
        if !found.waitForExistence(timeout: 5) {
            reveal(found)
        }
    }

    private func button(_ label: String, scroll: Bool = true) -> XCUIElement {
        let button = app.buttons[label].firstMatch
        if scroll {
            reveal(button)
        }
        return button
    }

    private func tap(_ label: String) {
        button(label).tap()
    }

    /// A row in an exercise list, whose label starts with the name.
    private func exercise(_ name: String) -> XCUIElement {
        let row = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", name)).firstMatch
        reveal(row)
        return row
    }

    private func tab(_ name: String) {
        let keyboard = app.keyboards.firstMatch
        XCTAssertTrue(keyboard.waitForNonExistence(timeout: 5), "The keyboard still covers the \(name) tab")
        app.tabBars.buttons[name].tap()
    }

    private func type(_ text: String, into field: String) {
        let element = app.textFields[field].firstMatch
        reveal(element)
        element.tap()
        element.typeText(text)
    }
}
