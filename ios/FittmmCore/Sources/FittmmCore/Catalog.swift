import Foundation

/// What the plan screen offers, the same as Android's Catalog.
public enum Catalog {
    /// Body-part groups the exercise library uses.
    public static let bodyParts = ["chest", "back", "shoulders", "bicep", "triceps", "forearms", "abs",
                                   "glutes", "legs", "neck"]

    private static let quickPicks = [
        ("Squats", "legs"), ("Deadlifts", "back"), ("Romanian Deadlift", "legs"), ("Hip Thrusts", "glutes"),
        ("Leg Extensions", "legs"), ("Goblet Squat", "legs"), ("Front Squat", "legs"), ("Split Squats", "legs"),
        ("Glute Bridges", "glutes"), ("Box Squat", "legs")
    ]

    public static func label(_ slug: String?) -> String {
        let trimmed = (slug ?? "").trimmed
        if trimmed == "bicep" {
            return "Biceps"
        }
        return trimmed.prefix(1).uppercased() + trimmed.dropFirst()
    }

    /// Quick picks first, then this person's own exercises, then the library, with no name twice.
    public static func planChoices(_ data: AppData, in library: ExerciseLibrary) -> [Exercise] {
        let picks = quickPicks.enumerated().map { index, pick in
            let key = pick.0.lowercased()
            let match = library.exercise(named: key)
                ?? ExerciseLibrary.everydayNames[key].flatMap { library.exercise(named: $0) }
            // Negative IDs, so a quick pick can't be mistaken for a library or custom entry
            return Exercise(id: -1 - index, name: pick.0, bodyPart: pick.1, imagePaths: match?.imagePaths ?? [])
        }
        var taken = Set(picks.map { $0.name.lowercased() })
        let mine = data.customExercises
            .map { Exercise(id: $0.id, name: $0.name, bodyPart: $0.bodyPart, isCustom: true) }
        return picks + (mine + library.all).filter { taken.insert($0.name.lowercased()).inserted }
    }
}

extension AppData {
    /// Saves the plan after adding any name it doesn't know, such as a quick pick, as this person's
    /// own exercise. Android does the same. A refused plan changes nothing.
    public mutating func savePlanAddingNew(_ draft: PlanDraft, in library: ExerciseLibrary) throws {
        var next = self
        for name in draft.days.joined() where next.exercise(named: name, in: library) == nil {
            try next.createExercise(name: name, in: library)
        }
        try next.savePlan(draft, in: library)
        self = next
    }
}
