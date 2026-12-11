import Foundation

/// A request the rules turn down, with the same message the website and Android app show.
public struct RuleError: Error, Equatable, LocalizedError {
    public let message: String

    public init(_ message: String) {
        self.message = message
    }

    public var errorDescription: String? {
        message
    }
}

/// The fields a profile form can change. A nil field is left as it is.
public struct ProfileChange: Sendable {
    public var fname: String?
    public var lname: String?
    public var gender: String??
    public var dateOfBirth: String??
    public var height: Double??
    public var weight: Double?
    public var goalWeight: Double??
    public var unitSystem: UnitSystem?

    public init(fname: String? = nil, lname: String? = nil, gender: String?? = nil, dateOfBirth: String?? = nil,
                height: Double?? = nil, weight: Double? = nil, goalWeight: Double?? = nil,
                unitSystem: UnitSystem? = nil) {
        self.fname = fname
        self.lname = lname
        self.gender = gender
        self.dateOfBirth = dateOfBirth
        self.height = height
        self.weight = weight
        self.goalWeight = goalWeight
        self.unitSystem = unitSystem
    }
}

extension AppData {
    public static let minimumAge = 13

    // MARK: Profile

    public static func age(birthday: String?, today: Int) -> Int? {
        guard let day = Day.number(birthday) else {
            return nil
        }
        let born = Day.iso(day).split(separator: "-").compactMap { Int($0) }
        let now = Day.iso(today).split(separator: "-").compactMap { Int($0) }
        if born[0] <= 1900 {
            return nil
        }
        let beforeBirthday = now[1] < born[1] || (now[1] == born[1] && now[2] < born[2])
        return now[0] - born[0] - (beforeBirthday ? 1 : 0)
    }

    public var bmi: Double? {
        guard let weight = profile.weight, let height = profile.height, weight != 0, height != 0 else {
            return nil
        }
        return (703 * weight / (height * height) * 10).rounded() / 10
    }

    public static func bmiCategory(_ bmi: Double) -> String {
        switch bmi {
        case ..<18.5: return "Underweight"
        case ..<25: return "Healthy weight"
        case ..<30: return "Overweight"
        default: return "Obesity"
        }
    }

    public func profileComplete(today: Int) -> Bool {
        !profile.fname.isEmpty && AppData.age(birthday: profile.dateOfBirth, today: today) != nil
            && (profile.height ?? 0) != 0 && (profile.weight ?? 0) != 0
    }

    /// Everything is checked first, so one bad field changes nothing.
    public mutating func updateProfile(_ change: ProfileChange, today: Int) throws {
        var next = profile
        if let fname = change.fname {
            next.fname = try AppData.text(fname, "First name")
        }
        if let lname = change.lname {
            next.lname = try AppData.text(lname, "Last name")
        }
        if let gender = change.gender {
            next.gender = try gender.map { try AppData.text($0, "Gender") }
        }
        if let birthday = change.dateOfBirth {
            next.dateOfBirth = try birthday.map { try AppData.checkBirthday($0, today: today) }
        }
        if let height = change.height {
            next.height = try height.map {
                try AppData.check($0, 20...108, "Height must be between 20 and 108 inches.")
            }
        }
        let newWeight = try change.weight.map {
            try AppData.check($0, 20...1000, "Weight must be between 20 and 1000 lb.")
        }
        if let goal = change.goalWeight {
            next.goalWeight = try goal.map {
                try AppData.check($0, 20...1000, "Goal weight must be between 20 and 1000 lb.")
            }
        }
        if let units = change.unitSystem {
            next.unitSystem = units
        }
        profile = next
        // A new weight from the profile form is that day's weigh-in
        if let newWeight, newWeight != profile.weight {
            let day = Day.iso(today)
            if let index = weights.firstIndex(where: { $0.recordedOn == day }) {
                weights[index].weight = newWeight
            } else {
                appendWeight(newWeight, day)
            }
            syncCurrentWeight()
        }
    }

    // MARK: Weigh-ins

    public var weightsNewestFirst: [WeightEntry] {
        weights.sorted { ($0.recordedOn, $0.id) > ($1.recordedOn, $1.id) }
    }

    public var previousWeight: Double? {
        let entries = weightsNewestFirst
        return entries.count > 1 ? entries[1].weight : nil
    }

    public mutating func addWeight(_ weight: Double?, on recordedOn: String? = nil, today: Int) throws {
        guard let weight else {
            throw RuleError("Weight must be between 20 and 1000 lb.")
        }
        let value = try AppData.check(weight, 20...1000, "Weight must be between 20 and 1000 lb.")
        var day = Day.iso(today)
        if let recordedOn {
            guard recordedOn.count == 10, let number = Day.number(recordedOn) else {
                throw RuleError("Enter a real date.")
            }
            // One day ahead is allowed, like the server
            if number > today + 1 {
                throw RuleError("Date can't be in the future")
            }
            day = recordedOn
        }
        appendWeight(value, day)
        syncCurrentWeight()
    }

    public mutating func deleteWeight(id: Int) throws {
        guard let index = weights.firstIndex(where: { $0.id == id }) else {
            throw RuleError("Weight entry not found")
        }
        weights.remove(at: index)
        profile.weight = weightsNewestFirst.first?.weight
    }

    private mutating func appendWeight(_ weight: Double, _ day: String) {
        weights.append(WeightEntry(id: nextWeightID, weight: weight, recordedOn: day))
        nextWeightID += 1
    }

    /// The profile's weight always mirrors the newest weigh-in.
    private mutating func syncCurrentWeight() {
        if let newest = weightsNewestFirst.first {
            profile.weight = newest.weight
        }
    }

    // MARK: Exercises and plan

    @discardableResult
    public mutating func createExercise(name asTyped: String, bodyPart: String? = nil,
                                        in library: ExerciseLibrary) throws -> Exercise {
        let name = asTyped.trimmed
        if name.isEmpty || name.count > 100 {
            throw RuleError("Exercise name must be 1 to 100 characters")
        }
        if exercise(named: name, in: library) != nil {
            throw RuleError("Exercise with name '\(asTyped)' already exists")
        }
        var part = bodyPart?.trimmed.lowercased()
        if (part?.count ?? 0) > 50 {
            throw RuleError("Body part must be 50 characters or fewer.")
        }
        if part?.isEmpty == true {
            part = nil
        }
        let custom = CustomExercise(id: nextExerciseID, name: name, bodyPart: part)
        nextExerciseID += 1
        customExercises.append(custom)
        return Exercise(id: custom.id, name: custom.name, bodyPart: part, isCustom: true)
    }

    /// Saves the draft over the old plan. Names that match no exercise are skipped, and every
    /// target is checked first, so a bad one leaves the old plan untouched.
    public mutating func savePlan(_ draft: PlanDraft, in library: ExerciseLibrary) throws {
        var rows: [PlanRow] = []
        for (day, names) in draft.days.enumerated() {
            for name in names {
                guard let found = exercise(named: name, in: library) else {
                    continue
                }
                let target = draft.target(day: day, exercise: name)
                if let target {
                    try AppData.check(target)
                }
                rows.append(PlanRow(exerciseID: found.id, name: found.name, day: day, target: target))
            }
        }
        let title = draft.name.trimmed
        plan = Plan(name: title.isEmpty ? "My plan" : title, description: draft.description.trimmed, rows: rows)
    }

    // MARK: Workouts

    /// Dated when it is saved, on the person's own calendar day.
    public mutating func addSession(day: String, exercises: [LoggedExercise], now: Date,
                                    zone: TimeZone = .current) throws {
        let kept = exercises
            .map { exercise in
                LoggedExercise(name: exercise.name.trimmed, rating: min(max(exercise.rating, 0), 5),
                               sets: exercise.sets.filter { $0.reps > 0 && $0.weightLbs.isFinite && $0.weightLbs >= 0 })
            }
            .filter { !$0.name.isEmpty && !$0.sets.isEmpty }
        if kept.isEmpty {
            throw RuleError("Add at least one set with reps.")
        }
        sessions.append(Session(id: nextSessionID, loggedAt: now,
                                localDate: Day.iso(Day.today(now, in: zone)), day: day, exercises: kept))
        nextSessionID += 1
    }

    public var sessionsNewestFirst: [Session] {
        sessions.sorted { ($0.loggedAt, $0.id) > ($1.loggedAt, $1.id) }
    }

    // MARK: Wiping

    /// Plan, workouts, custom exercises and weigh-ins go; the name and units stay.
    public mutating func wipeTrainingData() {
        plan = nil
        sessions = []
        customExercises = []
        weights = []
        profile.gender = nil
        profile.weight = nil
        profile.height = nil
        profile.goalWeight = nil
        profile.dateOfBirth = nil
    }

    // MARK: Checking input

    private static func text(_ value: String, _ label: String) throws -> String {
        let trimmed = value.trimmed
        if trimmed.count > 50 {
            throw RuleError("\(label) must be 50 characters or fewer.")
        }
        return trimmed
    }

    private static func check(_ value: Double, _ range: ClosedRange<Double>, _ message: String) throws -> Double {
        // contains() is false for NaN, so this refuses it too
        if !range.contains(value) {
            throw RuleError(message)
        }
        return value
    }

    private static func checkBirthday(_ value: String, today: Int) throws -> String {
        guard value.count == 10, let day = Day.number(value) else {
            throw RuleError("Enter a real birthday.")
        }
        if day > today {
            throw RuleError("Birthday can't be in the future")
        }
        if (Int(value.prefix(4)) ?? 0) < 1900 {
            throw RuleError("Birthday must be after 1900")
        }
        if let age = age(birthday: value, today: today), age < minimumAge {
            throw RuleError("You must be at least 13 to use FITTMM")
        }
        return value
    }

    private static func check(_ target: Target) throws {
        func whole(_ value: Int?, _ label: String, _ range: ClosedRange<Int>) throws {
            if let value, !range.contains(value) {
                throw RuleError("\(label) must be a whole number from \(range.lowerBound) to \(range.upperBound).")
            }
        }
        try whole(target.sets, "sets", 1...20)
        try whole(target.reps, "reps", 1...100)
        try whole(target.repsMax, "reps max", 1...100)
        try whole(target.restSeconds, "rest seconds", 0...600)
        if (target.progression?.count ?? 0) > 250 {
            throw RuleError("The progression note can be up to 250 characters.")
        }
    }
}
