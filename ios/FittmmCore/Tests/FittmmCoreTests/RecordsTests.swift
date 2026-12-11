import XCTest
@testable import FittmmCore

/// Ported from LocalServerTest and PlanTargetsTest in the Android app.
final class RecordsTests: XCTestCase {
    private let today = day("2026-10-27")
    private let now = Date(timeIntervalSince1970: 1_793_124_000)   // 2026-10-27T18:00:00Z
    private let utc = TimeZone(identifier: "UTC")!
    private var library: ExerciseLibrary { Repo.library }

    private func account() -> AppData {
        var data = AppData()
        data.profile.fname = "Pat"
        data.profile.lname = "Lee"
        return data
    }

    func testProfileAgeBmiAndCompleteness() throws {
        var data = account()
        XCTAssertFalse(data.profileComplete(today: today))
        try data.updateProfile(ProfileChange(dateOfBirth: "1995-06-01", height: 65, weight: 150), today: today)
        XCTAssertEqual(AppData.age(birthday: data.profile.dateOfBirth, today: today), 31)
        XCTAssertEqual(data.bmi, 25.0)
        XCTAssertEqual(AppData.bmiCategory(25.0), "Overweight")
        XCTAssertTrue(data.profileComplete(today: today))

        try data.updateProfile(ProfileChange(height: 70, goalWeight: 140, unitSystem: .metric), today: today)
        XCTAssertEqual(data.bmi, 21.5)
        XCTAssertEqual(AppData.bmiCategory(21.5), "Healthy weight")
        XCTAssertEqual(data.profile.goalWeight, 140)
    }

    func testBirthdayDayBeforeAndOn() {
        XCTAssertEqual(AppData.age(birthday: "1995-06-01", today: day("2026-05-31")), 30)
        XCTAssertEqual(AppData.age(birthday: "1995-06-01", today: day("2026-06-01")), 31)
        XCTAssertNil(AppData.age(birthday: "1900-01-01", today: today))
        XCTAssertNil(AppData.age(birthday: "not a day", today: today))
    }

    func testBadProfileValuesChangeNothing() throws {
        var data = account()
        try data.updateProfile(ProfileChange(dateOfBirth: "2000-01-01", height: 66), today: today)
        let before = data

        assertRefused("Birthday can't be in the future") {
            try data.updateProfile(ProfileChange(dateOfBirth: "2026-10-28"), today: today)
        }
        assertRefused("You must be at least 13 to use FITTMM") {
            try data.updateProfile(ProfileChange(dateOfBirth: "2016-01-01"), today: today)
        }
        assertRefused("Height must be between 20 and 108 inches.") {
            try data.updateProfile(ProfileChange(height: 300), today: today)
        }
        assertRefused("First name must be 50 characters or fewer.") {
            try data.updateProfile(ProfileChange(fname: String(repeating: "x", count: 51)), today: today)
        }
        // A bad field in the same request stops the good ones too
        assertRefused("Weight must be between 20 and 1000 lb.") {
            try data.updateProfile(ProfileChange(fname: "Sam", weight: 5), today: today)
        }
        assertRefused("Weight must be between 20 and 1000 lb.") {
            try data.addWeight(.nan, today: today)
        }
        XCTAssertEqual(data, before)
    }

    func testWeighInHistorySameDayUpdatesAndDeletes() throws {
        var data = account()
        try data.updateProfile(ProfileChange(weight: 150), today: today)
        try data.addWeight(160, on: "2026-09-27", today: today)
        XCTAssertEqual(data.profile.weight, 150, "an older entry must not replace today's weight")
        XCTAssertEqual(data.previousWeight, 160)

        try data.updateProfile(ProfileChange(weight: 148), today: today)
        var entries = data.weightsNewestFirst
        XCTAssertEqual(entries.map(\.weight), [148, 160])
        XCTAssertEqual(entries[0].recordedOn, "2026-10-27")

        try data.deleteWeight(id: entries[0].id)
        XCTAssertEqual(data.profile.weight, 160)
        assertRefused("Weight entry not found") {
            try data.deleteWeight(id: 9999)
        }
        entries = data.weightsNewestFirst
        try data.deleteWeight(id: entries[0].id)
        XCTAssertNil(data.profile.weight)
    }

    func testWeighInTomorrowIsAllowedButNotLater() throws {
        var data = account()
        try data.addWeight(148, on: "2026-10-28", today: today)
        assertRefused("Date can't be in the future") {
            try data.addWeight(147, on: "2026-10-29", today: today)
        }
        assertRefused("Weight must be between 20 and 1000 lb.") {
            try data.addWeight(10, today: today)
        }
        assertRefused("Weight must be between 20 and 1000 lb.") {
            try data.addWeight(nil, today: today)
        }
        XCTAssertEqual(data.weights.map(\.recordedOn), ["2026-10-28"])
    }

    func testLibraryHasEveryExerciseWithPhotosStepsAndTips() throws {
        XCTAssertEqual(library.all.count, 876)
        let squat = try XCTUnwrap(library.exercise(named: "Barbell Squat"))
        XCTAssertEqual(squat.bodyPart, "legs")
        XCTAssertEqual(squat.imageURLs.count, 2)
        XCTAssertTrue(squat.imageURLs[0].absoluteString.hasPrefix(ExerciseLibrary.imageBaseURL))
        XCTAssertTrue(squat.instructions.count >= 3)
        XCTAssertTrue(squat.tips.contains { $0.contains("knees") })
        XCTAssertEqual(squat.videoSearchURL.absoluteString,
                       "https://www.youtube.com/results?search_query=how+to+do+barbell+squat+proper+form")
        XCTAssertNil(library.exercise(id: 5000))
        let names = account().exercises(in: library).map { $0.name.lowercased() }
        XCTAssertEqual(names, names.sorted())
    }

    func testCustomExerciseNamesMustBeNew() throws {
        var data = account()
        let made = try data.createExercise(name: "  My Cable Thing ", bodyPart: " Back ", in: library)
        XCTAssertEqual(made.name, "My Cable Thing")
        XCTAssertEqual(made.bodyPart, "back")
        XCTAssertTrue(made.id >= AppData.firstCustomID)
        XCTAssertTrue(made.isCustom)

        assertRefused("Exercise with name 'my cable thing' already exists") {
            try data.createExercise(name: "my cable thing", in: library)
        }
        assertRefused("Exercise with name 'barbell squat' already exists") {
            try data.createExercise(name: "barbell squat", in: library)
        }
        for bad in ["   ", String(repeating: "x", count: 101)] {
            assertRefused("Exercise name must be 1 to 100 characters") {
                try data.createExercise(name: bad, in: library)
            }
        }
        XCTAssertEqual(data.exercises(in: library).count, 877)
    }

    func testPlanSavesTargetsAndRefusesBadOnes() throws {
        var data = account()
        try data.createExercise(name: "Hip Thrusts", in: library)
        let target = Target(sets: 4, reps: 8, repsMax: 12, restSeconds: 120, progression: "Add weight at 12 reps.")
        var draft = PlanDraft()
        draft.days[1] = ["Barbell Squat", "Barbell Curl", "Hip Thrusts", "No Such Move"]
        draft.setTarget(target, day: 1, exercise: "Barbell Squat")
        try data.savePlan(draft, in: library)

        let saved = try XCTUnwrap(data.plan)
        XCTAssertEqual(saved.name, "My plan")
        XCTAssertEqual(saved.exercises(on: 1).map(\.name), ["Barbell Squat", "Barbell Curl", "Hip Thrusts"])
        XCTAssertEqual(PlanDraft(saved).target(day: 1, exercise: "barbell squat"), target)
        XCTAssertNil(PlanDraft(saved).target(day: 1, exercise: "Barbell Curl"))

        draft.setTarget(Target(sets: 21), day: 1, exercise: "Barbell Squat")
        assertRefused("sets must be a whole number from 1 to 20.") {
            try data.savePlan(draft, in: library)
        }
        XCTAssertEqual(data.plan, saved)
    }

    // Android's PlanRepository creates any quick pick the library doesn't have before saving
    func testSavingAPlanAddsQuickPicksAsYourOwnExercises() throws {
        var data = account()
        var draft = PlanDraft()
        draft.days[1] = ["Squats", "Barbell Curl"]
        draft.days[3] = ["squats"]
        try data.savePlanAddingNew(draft, in: library)

        let saved = try XCTUnwrap(data.plan)
        XCTAssertEqual(saved.exercises(on: 1).map(\.name), ["Squats", "Barbell Curl"])
        XCTAssertEqual(saved.exercises(on: 3).map(\.name), ["Squats"])
        XCTAssertEqual(data.customExercises.map(\.name), ["Squats"])

        try data.savePlanAddingNew(draft, in: library)
        XCTAssertEqual(data.customExercises.count, 1)
    }

    func testARefusedPlanAddsNoExercises() {
        var data = account()
        var draft = PlanDraft()
        draft.days[1] = ["Squats"]
        draft.setTarget(Target(sets: 21), day: 1, exercise: "Squats")
        assertRefused("sets must be a whole number from 1 to 20.") {
            try data.savePlanAddingNew(draft, in: library)
        }
        XCTAssertTrue(data.customExercises.isEmpty)
        XCTAssertNil(data.plan)
    }

    // The same quick picks and body parts as Android's Catalog
    func testCatalogQuickPicksComeFirstWithoutRepeats() throws {
        var data = account()
        try data.createExercise(name: "Squats", in: library)
        try data.createExercise(name: "Zercher Carry", in: library)
        let catalog = Catalog.planChoices(data, in: library)
        XCTAssertEqual(Array(catalog.prefix(3).map(\.name)), ["Squats", "Deadlifts", "Romanian Deadlift"])
        XCTAssertEqual(catalog[0].bodyPart, "legs")
        XCTAssertFalse(catalog[0].imagePaths.isEmpty)
        XCTAssertEqual(catalog[10].name, "Zercher Carry")
        XCTAssertEqual(Set(catalog.map { $0.name.lowercased() }).count, catalog.count)
        XCTAssertEqual(Catalog.label("bicep"), "Biceps")
        XCTAssertEqual(Catalog.label("legs"), "Legs")
        XCTAssertEqual(Catalog.label(nil), "")
    }

    func testSessionsAreDatedWhenSavedAndNewestFirst() throws {
        var data = account()
        try data.addSession(day: "Monday", exercises: [lifted("Barbell Squat", 3, 5, 200)],
                            now: now.addingTimeInterval(-86_400), zone: utc)
        try data.addSession(day: "Monday", exercises: [lifted("Barbell Squat", 3, 8, 135)], now: now, zone: utc)
        let newest = data.sessionsNewestFirst[0]
        XCTAssertEqual(newest.localDate, "2026-10-27")
        XCTAssertEqual(newest.day, "Monday")
        XCTAssertEqual(newest.groups.count, 1)
        XCTAssertEqual(newest.groups[0].sets, 3)
        // 05:30 UTC is still the previous evening in California
        try data.addSession(day: "", exercises: [lifted("Barbell Squat", 1, 5, 100)],
                            now: Date(timeIntervalSince1970: 1_793_165_400),
                            zone: TimeZone(identifier: "America/Los_Angeles")!)
        XCTAssertEqual(data.sessions.last?.localDate, "2026-10-27")
    }

    func testEmptyOrImpossibleSetsAreNotSaved() {
        var data = account()
        assertRefused("Add at least one set with reps.") {
            try data.addSession(day: "", exercises: [lifted("Barbell Squat", 2, 0, 100),
                                                     lifted("Curl", 1, 5, -1),
                                                     lifted("Row", 1, 5, .nan)], now: now)
        }
        XCTAssertTrue(data.sessions.isEmpty)
    }

    func testWipeKeepsNameAndUnitsOnly() throws {
        var data = account()
        try data.updateProfile(ProfileChange(gender: "female", dateOfBirth: "1995-06-01", height: 65,
                                             weight: 150, unitSystem: .metric), today: today)
        try data.createExercise(name: "My Move", in: library)
        try data.addSession(day: "", exercises: [lifted("My Move", 3, 5, 50)], now: now)
        data.wipeTrainingData()
        XCTAssertTrue(data.weights.isEmpty && data.sessions.isEmpty && data.customExercises.isEmpty)
        XCTAssertNil(data.plan)
        XCTAssertNil(data.profile.weight)
        XCTAssertNil(data.profile.dateOfBirth)
        XCTAssertNil(data.profile.gender)
        XCTAssertEqual(data.profile.fname, "Pat")
        XCTAssertEqual(data.profile.unitSystem, .metric)
    }

    // MARK: Storage

    private func temporaryFile() -> URL {
        FileManager.default.temporaryDirectory
            .appendingPathComponent(UUID().uuidString).appendingPathComponent("fittmm.json")
    }

    func testStoreRoundTripAndFirstLaunch() async throws {
        let store = DataStore(file: temporaryFile())
        let empty = try await store.load()
        XCTAssertEqual(empty, AppData())
        var data = account()
        try data.addSession(day: "Monday", exercises: [lifted("Barbell Squat", 3, 5, 200)], now: now)
        try await store.save(data)
        let back = try await store.load()
        XCTAssertEqual(back, data)
        try await store.erase()
        let erased = try await store.load()
        XCTAssertEqual(erased, AppData())
    }

    func testUnreadableFileIsReportedAndKept() async throws {
        let file = temporaryFile()
        try FileManager.default.createDirectory(at: file.deletingLastPathComponent(),
                                                withIntermediateDirectories: true)
        let junk = Data("{\"version\":1,".utf8)
        try junk.write(to: file)
        let store = DataStore(file: file)
        do {
            _ = try await store.load()
            XCTFail("a half-written file must not load")
        } catch {}
        XCTAssertEqual(try Data(contentsOf: file), junk)
    }

    func testFailedSaveIsReported() async throws {
        // A folder where the file should be makes the write fail
        let file = temporaryFile()
        try FileManager.default.createDirectory(at: file, withIntermediateDirectories: true)
        let store = DataStore(file: file)
        do {
            try await store.save(account())
            XCTFail("saving over a folder must throw")
        } catch {}
    }
}
