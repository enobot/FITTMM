import CryptoKit
import XCTest
@testable import FittmmCore

/// Ported from the Android LocalVolume, DaySession, ProgressSeries, BodyTrend, LibraryFilter,
/// FormTips and Recommender tests. The plate tests follow the website's rules.
final class LogicTests: XCTestCase {
    private var library: ExerciseLibrary { Repo.library }

    // MARK: Days and volume

    func testDaysAndWeeksStartingSunday() {
        XCTAssertEqual(Day.number("1970-01-01"), 0)
        XCTAssertEqual(Day.iso(day("2024-02-28") + 1), "2024-02-29")
        XCTAssertNil(Day.number("2026-02-30"))
        XCTAssertNil(Day.number("2026-13-40"))
        XCTAssertNil(Day.number("soon"))
        XCTAssertEqual(Day.weekStart(day("2026-12-06")), day("2026-12-06"))
        XCTAssertEqual(Day.weekStart(day("2026-12-12")), day("2026-12-06"))
        XCTAssertEqual(Day.weekStart(day("2026-12-13")), day("2026-12-13"))
        XCTAssertEqual(Day.weekStart(day("1969-12-31")), day("1969-12-28"))
    }

    func testEpley() {
        XCTAssertEqual(VolumeSummary.estimatedOneRepMax(weight: 100, reps: 1), 100)
        XCTAssertEqual(VolumeSummary.estimatedOneRepMax(weight: 100, reps: 0), 0)
        XCTAssertEqual(VolumeSummary.estimatedOneRepMax(weight: 0, reps: 5), 0)
        XCTAssertEqual(VolumeSummary.estimatedOneRepMax(weight: 225, reps: 3), 247.5, accuracy: 0.0001)
    }

    func testVolumeSummaryMatchesTheServer() {
        var data = AppData()
        data.sessions = [
            session("2026-10-27", [lifted("Barbell Squat", 2, 5, 200), lifted("Pushups", 1, 20, 0)]),
            session("2026-10-20", [lifted("Barbell Squat", 1, 3, 225)])
        ]
        let v = data.volume(days: 30, today: day("2026-10-27"), in: library)
        XCTAssertEqual(v.totalVolume, 2675)
        XCTAssertEqual(v.workouts, 2)
        XCTAssertEqual(v.sets, 4)
        XCTAssertEqual(v.reps, 33)
        XCTAssertEqual(v.thisWeek, 2000)
        XCTAssertEqual(v.lastWeek, 675)
        XCTAssertEqual(v.byExercise[0].name, "Barbell Squat")
        XCTAssertEqual(v.byExercise[0].bestWeight, 225)
        XCTAssertEqual(v.byExercise[0].bestSetReps, 3)
        XCTAssertEqual(v.byExercise[0].estimatedOneRepMax, 247.5)
        XCTAssertEqual(v.byExercise[0].bodyPart, "legs")
        XCTAssertEqual(v.byBodyPart[0].bodyPart, "legs")
        XCTAssertEqual(v.byBodyPart[0].volume, 2675)
        XCTAssertEqual(v.byBodyPart[0].sets, 3)
        XCTAssertEqual(v.daily.count, 30)
        XCTAssertEqual(v.daily[29].date, "2026-10-27")
        XCTAssertEqual(v.daily[29].volume, 2000)
    }

    func testEverydayNamesGetLibraryBodyParts() throws {
        var data = AppData()
        try data.createExercise(name: "Hip Thrusts", in: library)
        data.sessions = [session("2026-10-27", [lifted("Hip Thrusts", 1, 10, 225), lifted("Mystery Move", 1, 10, 10)])]
        let v = data.volume(days: 7, today: day("2026-10-27"), in: library)
        XCTAssertEqual(v.byBodyPart.map(\.bodyPart), ["glutes", "other"])
        XCTAssertEqual(v.byBodyPart.map(\.volume), [2250, 100])
    }

    func testWeekTotalsCountOutsideTheRangeAndFutureDaysAreSkipped() {
        let sessions = [
            session("2026-12-06", [lifted("Barbell Squat", 1, 10, 100)]),
            session("2026-11-30", [lifted("Barbell Squat", 1, 10, 50)]),
            session("2026-12-09", [lifted("Barbell Squat", 1, 10, 1000)]),
            session("2026-12-08", [])
        ]
        let v = VolumeSummary.compute(sessions: sessions, days: 1, today: day("2026-12-08")) { _ in "legs" }
        XCTAssertEqual(v.thisWeek, 1000)
        XCTAssertEqual(v.lastWeek, 500)
        XCTAssertEqual(v.workouts, 0)
        XCTAssertEqual(v.totalVolume, 0)
        XCTAssertEqual(v.weekly.map(\.weekStart), ["2026-12-06"])
    }

    // MARK: Home cards

    func testWeekdayToDate() {
        let monday = day("2026-12-07")
        XCTAssertEqual(Day.iso(DaySession.dayThisWeek(0, today: monday)), "2026-12-06")
        XCTAssertEqual(Day.iso(DaySession.dayThisWeek(1, today: monday)), "2026-12-07")
        XCTAssertEqual(Day.iso(DaySession.dayThisWeek(6, today: monday)), "2026-12-12")
    }

    func testDaySessionShowsPlannedFirstThenExtras() {
        let date = "2026-12-07"
        let first = session(date, [lifted("Squats", 2, 5, 185), lifted("Squats", 1, 0, 185)], at: 1000)
        let second = session(date, [lifted("squats ", 1, 3, 205), lifted("Lunges", 3, 10, 0)], at: 2000)
        let third = session(date, [lifted("Squats", 1, 3, 205)], at: 3000)
        let other = session("2026-12-06", [lifted("Squats", 5, 5, 200)], at: 500)
        let rows = DaySession.rows(planned: ["Squats", "Hip Thrusts", "squats"],
                                   sessions: [third, other, second, first], day: date)
        XCTAssertEqual(rows.map(\.name), ["Squats", "Hip Thrusts", "Lunges"])
        XCTAssertEqual(rows[0].groups.map(\.sets), [2, 2])
        XCTAssertEqual(rows[0].groups.map(\.reps), [5, 3])
        XCTAssertEqual(rows[0].volume, 2 * 5 * 185 + 2 * 3 * 205)
        XCTAssertFalse(rows[1].logged)
        XCTAssertTrue(rows[2].logged)
        XCTAssertEqual(DaySession.total(rows), 2 * 5 * 185 + 2 * 3 * 205)
        XCTAssertTrue(DaySession.rows(planned: [], sessions: [], day: date).isEmpty)
    }

    func testProgressShowsTheTopThree() {
        let today = day("2026-12-07")
        let empty = ProgressSeries.build(sessions: [], dayCount: 10, today: today)
        XCTAssertEqual(empty.days.first, "2026-11-28")
        XCTAssertEqual(empty.days.last, "2026-12-07")
        XCTAssertTrue(empty.lines.isEmpty)

        let chart = ProgressSeries.build(sessions: [
            session("2026-12-07", [lifted("Squats", 3, 5, 200), lifted("Bench", 3, 5, 100), lifted("Push-ups", 3, 20, 0)]),
            session("2026-12-06", [lifted("squats", 1, 5, 200), lifted("Curl", 3, 10, 20), lifted("Row", 3, 10, 50)]),
            session("2026-12-07", [lifted("Bench", 1, 5, 100)]),
            session("2026-11-27", [lifted("Curl", 10, 10, 100)])
        ], dayCount: 10, today: today)
        XCTAssertEqual(chart.lines.map(\.name), ["Squats", "Bench", "Row"])
        XCTAssertEqual(chart.lines[0].values, [0, 0, 0, 0, 0, 0, 0, 0, 1000, 3000])
        XCTAssertEqual(chart.lines[1].values[9], 2000)
    }

    func testGoalProgress() throws {
        let halfway = try XCTUnwrap(BodyTrend.goal(current: 155, goal: 150, start: 160))
        XCTAssertEqual(halfway.share, 0.5)
        XCTAssertEqual(halfway.leftLbs, 5)
        XCTAssertFalse(halfway.reached)
        XCTAssertEqual(BodyTrend.goal(current: 130, goal: 140, start: 120)?.share, 0.5)
        XCTAssertEqual(BodyTrend.goal(current: 162, goal: 150, start: 160)?.share, 0)
        XCTAssertEqual(BodyTrend.goal(current: 150, goal: 150, start: 160)?.reached, true)
        XCTAssertEqual(BodyTrend.goal(current: 148, goal: 150, start: 160)?.share, 1)
        XCTAssertEqual(BodyTrend.goal(current: 155, goal: 150, start: 0)?.share, 0)
        XCTAssertNil(BodyTrend.goal(current: 155, goal: nil, start: 160))
        XCTAssertNil(BodyTrend.goal(current: 0, goal: 150, start: 160))

        let entries = (1...5).map { WeightEntry(id: $0, weight: 150, recordedOn: "2026-12-0\(6 - $0)") }
        XCTAssertEqual(BodyTrend.recent(entries, count: 3).map(\.recordedOn),
                       ["2026-12-03", "2026-12-04", "2026-12-05"])
    }

    // MARK: Library

    func testLibraryFilters() {
        let bench = Exercise(id: 1, name: "Barbell Bench Press", bodyPart: "chest", equipment: "barbell", level: "beginner")
        let flye = Exercise(id: 2, name: "Dumbbell Flyes", bodyPart: "chest", equipment: "dumbbell", level: "intermediate")
        let squat = Exercise(id: 3, name: "Barbell Squat", bodyPart: "legs", equipment: "barbell", level: "beginner")
        let pistol = Exercise(id: 4, name: "Pistol Squat", bodyPart: "legs", equipment: "body only", level: "expert")
        let mine = Exercise(id: 5, name: "My Curl", bodyPart: "bicep", isCustom: true)
        let all = [bench, flye, squat, pistol, mine]
        XCTAssertEqual(LibraryFilter.equipmentOptions(all), ["barbell", "body only", "dumbbell"])
        XCTAssertEqual(LibraryFilter(equipment: "barbell").apply(to: all), [bench, squat])
        XCTAssertEqual(LibraryFilter(bodyPart: "legs", equipment: "barbell", level: "beginner").apply(to: all), [squat])
        XCTAssertEqual(LibraryFilter(search: "  SQUAT ").apply(to: all), [squat, pistol])
        XCTAssertEqual(LibraryFilter(search: "squat", bodyPart: "chest").apply(to: all), [])
        XCTAssertEqual(LibraryFilter().apply(to: all), all)
    }

    func testFormTips() {
        func tips(_ name: String, _ category: String?, _ equipment: String?) -> [String] {
            FormTips.forExercise(name, category: category, equipment: equipment)
        }
        XCTAssertTrue(tips("Romanian Deadlift", "strength", "barbell").contains { $0.contains("hamstring stretch") })
        XCTAssertTrue(tips("Barbell Deadlift", "strength", "barbell").contains { $0.contains("Lock out") })
        XCTAssertFalse(tips("Medicine Ball Throw", "plyometrics", "medicine ball").contains { $0.contains("elbows, not your hands") })
        XCTAssertTrue(FormTips.mentions("bent over barbell row", "row"))
        XCTAssertFalse(FormTips.mentions("medicine ball throw", "row"))
        XCTAssertTrue(FormTips.mentions("ab roller", "ab"))
        XCTAssertFalse(FormTips.mentions("abdominal crunch", "ab"))
        XCTAssertEqual(tips("Barbell Squat", "strength", "barbell").count, 4)
        XCTAssertEqual(tips("Something Unusual", nil, nil).count, 2)
        XCTAssertEqual(tips("Clean Deadlift", "olympic weightlifting", "barbell").count, 6)
    }

    // MARK: Tools

    func testPlates() {
        XCTAssertEqual(PlateMath.total([], pounds: true), 45)
        XCTAssertEqual(PlateMath.total([45, 25], pounds: true), 185)
        XCTAssertEqual(PlateMath.total([20], pounds: false), 60)
        // Six 45s are 138 wide and fit the 140 budget; a seventh doesn't
        XCTAssertFalse(PlateMath.overflows(Array(repeating: 45, count: 6), pounds: true))
        XCTAssertTrue(PlateMath.overflows(Array(repeating: 45, count: 7), pounds: true))
        XCTAssertEqual(PlateMath.visible([2.5, 45, 10], pounds: true), [45, 10, 2.5])
    }

    func testNumbersAndBmi() throws {
        XCTAssertEqual(WeightUnits.format(135), "135")
        XCTAssertEqual(WeightUnits.format(61.23), "61.2")
        XCTAssertEqual(WeightUnits.parse(" 62,5 "), 62.5)
        XCTAssertNil(WeightUnits.parse(""))
        XCTAssertNil(WeightUnits.parse("heavy"))
        XCTAssertNil(WeightUnits.parse("nan"))
        XCTAssertEqual(try BMICalculator.calculate(weightKg: 70, heightMeters: 1.75), 22.86)
        assertRefused("Height must be greater than 0.") {
            _ = try BMICalculator.calculate(weightKg: 70, heightMeters: 0)
        }
    }

    // MARK: Recommendations

    private func hash(_ plan: Recommender.Result) -> String {
        func text(_ value: Int?) -> String {
            value.map { String($0) } ?? "null"
        }
        var s = ""
        for day in plan.days {
            s += "\(day.day)|\(day.title)\n"
            for e in day.exercises {
                let t = e.target
                s += "\(e.muscle)|\(e.name)|\(e.compound)|\(text(t.sets))|\(text(t.reps))|\(text(t.repsMax))"
                s += "|\(text(t.restSeconds))|\(t.progression ?? "null")\n"
            }
        }
        for note in plan.notes {
            s += "note|\(note)\n"
        }
        return SHA256.hash(data: Data(s.utf8)).map { String(format: "%02x", $0) }.joined()
    }

    /// website_plans.txt was written by running the website's recommend.js.
    func testMatchesTheWebsite() throws {
        let file = Repo.root.appendingPathComponent("android/app/src/test/resources/website_plans.txt")
        let cases = try String(contentsOf: file, encoding: .utf8).split(whereSeparator: \.isNewline)
        XCTAssertGreaterThan(cases.count, 200)
        for line in cases {
            let part = line.split(separator: ";", omittingEmptySubsequences: false).map(String.init)
            let focus = part[3].split(separator: ",").map(String.init)
            let plan = try Recommender.recommend(goal: part[0], split: part[1], days: Int(part[2])!, focus: focus)
            XCTAssertEqual(hash(plan), part[4], String(line))
        }
    }

    func testEverySuggestionIsInTheLibrary() {
        for muscle in Recommender.muscles {
            for choice in Recommender.pool(muscle) {
                XCTAssertNotNil(library.exercise(named: choice.name), choice.name)
            }
        }
    }

    func testSwappingToAnIsolationMoveChangesTheTargets() throws {
        let plan = try Recommender.recommend(goal: "growth", split: "full", days: 3, focus: ["chest"])
        var item = plan.days[0].exercises[0]
        let sets = item.target.sets
        Recommender.swap(goal: "growth", item: &item, to: "Butterfly")
        XCTAssertEqual(item.name, "Butterfly")
        XCTAssertEqual(item.target.sets, sets)
        XCTAssertEqual(item.target.reps, 10)
        XCTAssertEqual(item.target.restSeconds, 90)
    }

    func testTargetSummary() {
        XCTAssertEqual(Target(sets: 4, reps: 8, repsMax: 12, restSeconds: 120).summary, "4 × 8–12 · rest 2 min")
        XCTAssertEqual(Target(sets: 3, restSeconds: 90).summary, "3 sets · rest 90 s")
        XCTAssertEqual(Target(reps: 5, repsMax: 5).summary, "5 reps")
        XCTAssertEqual(Target().summary, "")
    }

    func testOnlyKeptExercisesAreSavedWithinTheLimits() throws {
        var plan = try Recommender.recommend(goal: "growth", split: "full", days: 3, focus: ["back", "chest"])
        let kept = plan.days[0].exercises[0].name
        let dropped = plan.days[0].exercises[1].name
        plan.days[0].exercises[0].target.sets = 99
        plan.days[0].exercises[0].target.repsMax = 2
        plan.days[0].exercises[1].picked = false

        let week = Recommender.draft(plan, goal: "growth", split: "full", focus: ["back", "chest"])
        XCTAssertEqual(week.name, "Muscle growth · Full body")
        XCTAssertEqual(week.description, "Focus: Chest, Back · 3 days a week")
        let target = try XCTUnwrap(week.target(day: 1, exercise: kept))
        XCTAssertEqual(target.sets, 20)
        XCTAssertEqual(target.repsMax, target.reps)
        XCTAssertFalse(week.days[1].contains(dropped))
        XCTAssertTrue(week.days[2].isEmpty)
        assertRefused("That split doesn't work with that number of days.") {
            _ = try Recommender.recommend(goal: "growth", split: "ppl", days: 2, focus: [])
        }
    }
}
