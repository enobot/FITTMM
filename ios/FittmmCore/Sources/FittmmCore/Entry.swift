import Foundation

/// Stored values are pounds and inches; these convert for display and input, like Android's Units.
public enum Units {
    private static let centimetersPerInch = 2.54

    public static func weightUnit(metric: Bool) -> String {
        metric ? "kg" : "lb"
    }

    public static func weightValue(_ pounds: Double?, metric: Bool) -> Double? {
        guard let pounds, pounds > 0 else {
            return nil
        }
        return round1(metric ? WeightUnits.kilos(fromPounds: pounds) : pounds)
    }

    public static func weightText(_ pounds: Double?, metric: Bool) -> String {
        guard let value = weightValue(pounds, metric: metric) else {
            return "—"
        }
        return "\(WeightUnits.format(value)) \(weightUnit(metric: metric))"
    }

    public static func toPounds(_ value: Double, metric: Bool) -> Double {
        round1(metric ? WeightUnits.pounds(fromKilos: value) : value)
    }

    public static func heightText(_ inches: Double?, metric: Bool) -> String {
        guard let inches, inches > 0, inches < 1000 else {
            return "—"
        }
        if metric {
            return "\(centimeters(fromInches: inches)) cm"
        }
        let total = Int(inches.rounded())
        return "\(total / 12) ft \(total % 12) in"
    }

    public static func centimeters(fromInches inches: Double) -> Int {
        Int((inches * centimetersPerInch).rounded())
    }

    public static func inches(fromCentimeters centimeters: Double) -> Double {
        round1(centimeters / centimetersPerInch)
    }

    public static func volumeText(_ pounds: Double, metric: Bool) -> String {
        let value = metric ? WeightUnits.kilos(fromPounds: pounds) : pounds
        return value.rounded().formatted(.number.precision(.fractionLength(0)).locale(Locale(identifier: "en_US")))
    }

    private static func round1(_ value: Double) -> Double {
        (value * 10).rounded() / 10
    }
}

/// What is typed for one exercise on the record screen.
public struct SetDraft: Equatable, Sendable {
    public var sets: String
    public var reps: String
    public var weight: String
    /// The unit the weight is typed in.
    public var metric: Bool
    /// 1 to 5, or 0 for no rating.
    public var rating: Int

    public init(sets: String = "", reps: String = "", weight: String = "", metric: Bool = false, rating: Int = 0) {
        self.sets = sets
        self.reps = reps
        self.weight = weight
        self.metric = metric
        self.rating = rating
    }

    /// Switches the unit, converting what is already typed.
    public mutating func switchUnit() {
        if let value = WeightUnits.parse(weight) {
            weight = WeightUnits.format(metric ? WeightUnits.pounds(fromKilos: value)
                : WeightUnits.kilos(fromPounds: value))
        }
        metric.toggle()
    }

    /// The filled-in exercises, in plan order. A blank one is skipped; a half-filled one is refused.
    public static func logged(planned: [String], drafts: [String: SetDraft]) throws -> [LoggedExercise] {
        if planned.isEmpty {
            throw RuleError("This day has no exercises to log.")
        }
        var out: [LoggedExercise] = []
        var seen = Set<String>()
        for name in planned where seen.insert(name).inserted {
            guard let draft = drafts[name] else {
                continue
            }
            let setsText = draft.sets.trimmed
            if setsText.isEmpty && draft.reps.trimmed.isEmpty && draft.weight.trimmed.isEmpty {
                continue
            }
            guard let sets = setsText.isEmpty ? 1 : Int(setsText), (1...100).contains(sets),
                  let reps = Int(draft.reps.trimmed), reps > 0,
                  let weight = WeightUnits.parse(draft.weight), weight >= 0
            else {
                throw RuleError("Enter sets, reps, and weight for \(name).")
            }
            let pounds = draft.metric ? WeightUnits.pounds(fromKilos: weight) : weight
            out.append(LoggedExercise(name: name, rating: draft.rating,
                                      sets: Array(repeating: LoggedSet(reps: reps, weightLbs: pounds), count: sets)))
        }
        if out.isEmpty {
            throw RuleError("Log at least one exercise.")
        }
        return out
    }
}
