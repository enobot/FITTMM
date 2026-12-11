import XCTest
@testable import FittmmCore

/// The same display and typed-input rules as Android's Units and RecordActivity.
final class EntryTests: XCTestCase {
    func testWeightsAndHeightsReadInThePickedUnits() {
        XCTAssertEqual(Units.weightText(185, metric: false), "185 lb")
        XCTAssertEqual(Units.weightText(185, metric: true), "83.9 kg")
        XCTAssertEqual(Units.weightText(nil, metric: false), "—")
        XCTAssertEqual(Units.weightText(0, metric: false), "—")
        XCTAssertEqual(Units.toPounds(100, metric: true), 220.5)
        XCTAssertEqual(Units.heightText(70, metric: false), "5 ft 10 in")
        XCTAssertEqual(Units.heightText(70, metric: true), "178 cm")
        XCTAssertEqual(Units.heightText(nil, metric: true), "—")
        XCTAssertEqual(Units.inches(fromCentimeters: 178), 70.1)
        XCTAssertEqual(Units.centimeters(fromInches: 70), 178)
        XCTAssertEqual(Units.volumeText(12345.6, metric: false), "12,346")
        XCTAssertEqual(Units.volumeText(1000, metric: true), "454")
    }

    func testTypedSetsBecomeLoggedSets() throws {
        let drafts = [
            "Squats": SetDraft(sets: "3", reps: "5", weight: "185", rating: 4),
            "Plank": SetDraft(reps: "10", weight: "0"),
            "Curl": SetDraft(sets: "2", reps: "8", weight: "12,5", metric: true)
        ]
        let logged = try SetDraft.logged(planned: ["Squats", "Plank", "Curl", "Skipped"], drafts: drafts)
        XCTAssertEqual(logged.map(\.name), ["Squats", "Plank", "Curl"])
        XCTAssertEqual(logged[0].sets, Array(repeating: LoggedSet(reps: 5, weightLbs: 185), count: 3))
        XCTAssertEqual(logged[0].rating, 4)
        // Blank sets means one
        XCTAssertEqual(logged[1].sets, [LoggedSet(reps: 10, weightLbs: 0)])
        XCTAssertEqual(logged[2].sets[0].weightLbs, 27.5578, accuracy: 0.001)
    }

    func testBadTypedSetsAreRefusedByName() {
        assertRefused("This day has no exercises to log.") {
            _ = try SetDraft.logged(planned: [], drafts: [:])
        }
        assertRefused("Log at least one exercise.") {
            _ = try SetDraft.logged(planned: ["Squats"], drafts: ["Squats": SetDraft()])
        }
        let bad = [
            SetDraft(reps: "", weight: "100"),
            SetDraft(reps: "five", weight: "100"),
            SetDraft(reps: "5", weight: ""),
            SetDraft(reps: "5", weight: "-1"),
            SetDraft(reps: "5", weight: "nan"),
            SetDraft(sets: "0", reps: "5", weight: "100"),
            // More than anyone lifts, and enough to run the phone out of memory
            SetDraft(sets: "101", reps: "5", weight: "100")
        ]
        for draft in bad {
            assertRefused("Enter sets, reps, and weight for Squats.") {
                _ = try SetDraft.logged(planned: ["Squats"], drafts: ["Squats": draft])
            }
        }
    }
}
