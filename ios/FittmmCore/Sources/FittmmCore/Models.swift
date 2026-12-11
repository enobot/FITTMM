import Foundation

public enum UnitSystem: String, Codable, Sendable {
    case imperial, metric
}

/// Weight is in pounds and height in inches, the same as the website and Android app.
public struct Profile: Codable, Equatable, Sendable {
    public var fname = ""
    public var lname = ""
    public var dateOfBirth: String?
    public var gender: String?
    public var height: Double?
    public var weight: Double?
    public var goalWeight: Double?
    public var unitSystem = UnitSystem.imperial

    public init() {}
}

public struct WeightEntry: Codable, Equatable, Identifiable, Sendable {
    public var id: Int
    public var weight: Double
    public var recordedOn: String

    public init(id: Int, weight: Double, recordedOn: String) {
        self.id = id
        self.weight = weight
        self.recordedOn = recordedOn
    }
}

public struct CustomExercise: Codable, Equatable, Identifiable, Sendable {
    public var id: Int
    public var name: String
    public var bodyPart: String?
}

/// What to aim for on one planned exercise. Any part can be left empty.
public struct Target: Codable, Equatable, Sendable {
    public var sets: Int?
    public var reps: Int?
    /// Top of the rep range; empty means a single number of reps.
    public var repsMax: Int?
    public var restSeconds: Int?
    public var progression: String?

    public init(sets: Int? = nil, reps: Int? = nil, repsMax: Int? = nil,
                restSeconds: Int? = nil, progression: String? = nil) {
        self.sets = sets
        self.reps = reps
        self.repsMax = repsMax
        self.restSeconds = restSeconds
        self.progression = progression
    }

    public var isEmpty: Bool {
        sets == nil && reps == nil && repsMax == nil && restSeconds == nil && (progression ?? "").isEmpty
    }

    /// "4 × 8–12 · rest 2 min", the same as the website.
    public var summary: String {
        var range = reps.map { String($0) } ?? ""
        if let reps, let repsMax, repsMax != reps {
            range = "\(reps)–\(repsMax)"
        }
        var work = ""
        if let sets, !range.isEmpty {
            work = "\(sets) × \(range)"
        } else if let sets {
            work = "\(sets) sets"
        } else if !range.isEmpty {
            work = "\(range) reps"
        }
        guard let restSeconds else {
            return work
        }
        let rest = restSeconds >= 120 && restSeconds % 60 == 0
            ? "rest \(restSeconds / 60) min" : "rest \(restSeconds) s"
        return work.isEmpty ? rest : "\(work) · \(rest)"
    }
}

public struct PlanRow: Codable, Equatable, Sendable {
    public var exerciseID: Int
    public var name: String
    /// 0 is Sunday.
    public var day: Int
    public var target: Target?
}

public struct Plan: Codable, Equatable, Sendable {
    public var name: String
    public var description: String
    public var rows: [PlanRow]

    public func exercises(on day: Int) -> [PlanRow] {
        rows.filter { $0.day == day }
    }
}

/// A plan while it is being built: names by weekday, before they are matched to exercises.
public struct PlanDraft: Equatable, Sendable {
    public var name: String
    public var description: String
    /// Seven lists, Sunday first.
    public var days: [[String]]
    public private(set) var targets: [String: Target]

    public init(name: String = "", description: String = "") {
        self.name = name
        self.description = description
        self.days = Array(repeating: [], count: 7)
        self.targets = [:]
    }

    /// Starts from the saved plan, for editing.
    public init(_ plan: Plan) {
        self.init(name: plan.name, description: plan.description)
        for row in plan.rows where days.indices.contains(row.day) {
            days[row.day].append(row.name)
            setTarget(row.target, day: row.day, exercise: row.name)
        }
    }

    private func key(_ day: Int, _ exercise: String) -> String {
        "\(day)|\(exercise.trimmed.lowercased())"
    }

    public func target(day: Int, exercise: String) -> Target? {
        targets[key(day, exercise)]
    }

    public mutating func setTarget(_ target: Target?, day: Int, exercise: String) {
        if let target, !target.isEmpty {
            targets[key(day, exercise)] = target
        } else {
            targets[key(day, exercise)] = nil
        }
    }

    public var hasSelections: Bool {
        days.contains { !$0.isEmpty }
    }
}

public struct LoggedSet: Codable, Equatable, Sendable {
    public var reps: Int
    public var weightLbs: Double

    public init(reps: Int, weightLbs: Double) {
        self.reps = reps
        self.weightLbs = weightLbs
    }
}

public struct LoggedExercise: Codable, Equatable, Sendable {
    public var name: String
    /// 1 to 5, or 0 when it wasn't rated.
    public var rating: Int
    public var sets: [LoggedSet]

    public init(name: String, rating: Int = 0, sets: [LoggedSet]) {
        self.name = name
        self.rating = rating
        self.sets = sets
    }
}

/// A run of identical sets, such as 3 x 5 at 185 lb.
public struct SetGroup: Equatable, Sendable {
    public var name: String
    public var sets: Int
    public var reps: Int
    public var weightLbs: Double
    public var rating: Int
}

public struct Session: Codable, Equatable, Identifiable, Sendable {
    public var id: Int
    public var loggedAt: Date
    /// The calendar day (yyyy-MM-dd) it was logged on, where the person was.
    public var localDate: String
    /// The weekday of the plan it was recorded from. Only a label.
    public var day: String
    public var exercises: [LoggedExercise]

    public init(id: Int, loggedAt: Date, localDate: String, day: String, exercises: [LoggedExercise]) {
        self.id = id
        self.loggedAt = loggedAt
        self.localDate = localDate
        self.day = day
        self.exercises = exercises
    }

    /// Consecutive identical sets grouped back into one entry.
    public var groups: [SetGroup] {
        var out: [SetGroup] = []
        for exercise in exercises {
            var current: Int?
            for set in exercise.sets {
                if let index = current, out[index].reps == set.reps, out[index].weightLbs == set.weightLbs {
                    out[index].sets += 1
                    continue
                }
                out.append(SetGroup(name: exercise.name, sets: 1, reps: set.reps,
                                    weightLbs: set.weightLbs, rating: exercise.rating))
                current = out.count - 1
            }
        }
        return out
    }
}

/// Everything one phone holds.
public struct AppData: Codable, Equatable, Sendable {
    /// Custom exercises get IDs from here up, far past the library's 1 to 876.
    public static let firstCustomID = 1_000_000

    public var version = 1
    public var profile = Profile()
    public var weights: [WeightEntry] = []
    public var customExercises: [CustomExercise] = []
    public var plan: Plan?
    public var sessions: [Session] = []
    public var nextWeightID = 1
    public var nextSessionID = 1
    public var nextExerciseID = AppData.firstCustomID

    public init() {}
}

extension String {
    var trimmed: String {
        trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

extension Array {
    /// Swift's sort doesn't promise to keep ties in order, and the Android rules rely on that.
    func stableSorted(by before: (Element, Element) -> Bool) -> [Element] {
        enumerated()
            .sorted { a, b in
                if before(a.element, b.element) {
                    return true
                }
                if before(b.element, a.element) {
                    return false
                }
                return a.offset < b.offset
            }
            .map(\.element)
    }
}
