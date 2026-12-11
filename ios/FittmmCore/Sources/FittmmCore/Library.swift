import Foundation

public struct Exercise: Identifiable, Equatable, Sendable {
    public var id: Int
    public var name: String
    public var bodyPart: String?
    public var equipment: String?
    public var level: String?
    public var category: String?
    public var force: String?
    public var mechanic: String?
    public var primaryMuscles: [String]
    public var secondaryMuscles: [String]
    public var instructions: [String]
    public var imagePaths: [String]
    public var isCustom: Bool

    public init(id: Int, name: String, bodyPart: String? = nil, equipment: String? = nil, level: String? = nil,
                category: String? = nil, force: String? = nil, mechanic: String? = nil,
                primaryMuscles: [String] = [], secondaryMuscles: [String] = [], instructions: [String] = [],
                imagePaths: [String] = [], isCustom: Bool = false) {
        self.id = id
        self.name = name
        self.bodyPart = bodyPart
        self.equipment = equipment
        self.level = level
        self.category = category
        self.force = force
        self.mechanic = mechanic
        self.primaryMuscles = primaryMuscles
        self.secondaryMuscles = secondaryMuscles
        self.instructions = instructions
        self.imagePaths = imagePaths
        self.isCustom = isCustom
    }

    public var imageURLs: [URL] {
        imagePaths.compactMap { ExerciseLibrary.imageURL($0) }
    }

    public var tips: [String] {
        FormTips.forExercise(name, category: category, equipment: equipment)
    }

    /// Opens the same YouTube search the Android app does.
    public var videoSearchURL: URL {
        var allowed = CharacterSet()
        allowed.insert(charactersIn: "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_.-~ ")
        let query = "how to do \(name) proper form".lowercased()
            .split(whereSeparator: \.isWhitespace).joined(separator: " ")
        let encoded = (query.addingPercentEncoding(withAllowedCharacters: allowed) ?? "")
            .replacingOccurrences(of: " ", with: "+")
        return URL(string: "https://www.youtube.com/results?search_query=\(encoded)")!
    }
}

/// An empty search or filter means "any".
public struct LibraryFilter: Equatable, Sendable {
    public var search = ""
    public var bodyPart = ""
    public var equipment = ""
    public var level = ""

    public init(search: String = "", bodyPart: String = "", equipment: String = "", level: String = "") {
        self.search = search
        self.bodyPart = bodyPart
        self.equipment = equipment
        self.level = level
    }

    public static let levels = ["beginner", "intermediate", "expert"]

    public func matches(_ exercise: Exercise) -> Bool {
        let needle = search.trimmed.lowercased()
        return (needle.isEmpty || exercise.name.lowercased().contains(needle))
            && (bodyPart.isEmpty || bodyPart == exercise.bodyPart)
            && (equipment.isEmpty || equipment == exercise.equipment)
            && (level.isEmpty || level == exercise.level)
    }

    public func apply(to exercises: [Exercise]) -> [Exercise] {
        exercises.filter(matches)
    }

    public static func equipmentOptions(_ exercises: [Exercise]) -> [String] {
        Set(exercises.compactMap { $0.equipment?.trimmed }.filter { !$0.isEmpty }).sorted()
    }
}

/// The exercise library that ships inside the app, from free-exercise-db.
public struct ExerciseLibrary: Sendable {
    public static let imageBaseURL =
        "https://cdn.jsdelivr.net/gh/yuhonas/free-exercise-db@f00c92c7dcf1216a928a52c3706c7ce8e2f71ed5/exercises/"

    /// Everyday names the quick picks use, mapped to their library entries.
    static let everydayNames = [
        "squats": "Barbell Squat",
        "deadlifts": "Barbell Deadlift",
        "hip thrusts": "Barbell Hip Thrust",
        "front squat": "Front Barbell Squat",
        "glute bridges": "Barbell Glute Bridge",
        "split squats": "Split Squat with Dumbbells",
        "bulgarians": "Split Squat with Dumbbells"
    ]

    public let all: [Exercise]
    private let indexByName: [String: Int]

    private struct File: Decodable {
        let exercises: [Entry]
    }

    private struct Entry: Decodable {
        let name: String?
        let body_part: String?
        let equipment: String?
        let level: String?
        let category: String?
        let force: String?
        let mechanic: String?
        let primary_muscles: [String]?
        let secondary_muscles: [String]?
        let instructions: [String]?
        let images: [String]?
    }

    public init(data: Data) throws {
        let file = try JSONDecoder().decode(File.self, from: data)
        var exercises: [Exercise] = []
        var index: [String: Int] = [:]
        for entry in file.exercises {
            let name = entry.name ?? ""
            let key = name.trimmed.lowercased()
            if key.isEmpty || index[key] != nil {
                continue
            }
            index[key] = exercises.count
            // IDs are 1 to the count, in file order
            exercises.append(Exercise(
                id: exercises.count + 1, name: name, bodyPart: entry.body_part, equipment: entry.equipment,
                level: entry.level, category: entry.category, force: entry.force, mechanic: entry.mechanic,
                primaryMuscles: entry.primary_muscles ?? [], secondaryMuscles: entry.secondary_muscles ?? [],
                instructions: entry.instructions ?? [], imagePaths: (entry.images ?? []).filter { !$0.isEmpty }))
        }
        all = exercises
        indexByName = index
    }

    public func exercise(id: Int) -> Exercise? {
        all.indices.contains(id - 1) ? all[id - 1] : nil
    }

    public func exercise(named name: String) -> Exercise? {
        indexByName[name.trimmed.lowercased()].map { all[$0] }
    }

    public static func imageURL(_ path: String) -> URL? {
        if path.isEmpty {
            return nil
        }
        let full = path.hasPrefix("http://") || path.hasPrefix("https://") ? path : imageBaseURL + path
        return URL(string: full)
            ?? full.addingPercentEncoding(withAllowedCharacters: .urlFragmentAllowed).flatMap(URL.init(string:))
    }
}

extension AppData {
    private func customAsExercise(_ custom: CustomExercise) -> Exercise {
        Exercise(id: custom.id, name: custom.name, bodyPart: custom.bodyPart, isCustom: true)
    }

    /// The library and this person's own exercises, A to Z.
    public func exercises(in library: ExerciseLibrary) -> [Exercise] {
        (library.all + customExercises.map(customAsExercise))
            .stableSorted { $0.name.lowercased() < $1.name.lowercased() }
    }

    public func exercise(id: Int, in library: ExerciseLibrary) -> Exercise? {
        if id < AppData.firstCustomID {
            return library.exercise(id: id)
        }
        return customExercises.first { $0.id == id }.map(customAsExercise)
    }

    /// The library entry first, then this person's own.
    public func exercise(named name: String, in library: ExerciseLibrary) -> Exercise? {
        if let found = library.exercise(named: name) {
            return found
        }
        let key = name.trimmed.lowercased()
        return customExercises.first { $0.name.trimmed.lowercased() == key }.map(customAsExercise)
    }

    public func bodyPart(of name: String, in library: ExerciseLibrary) -> String? {
        if let part = exercise(named: name, in: library)?.bodyPart, !part.isEmpty {
            return part
        }
        guard let alias = ExerciseLibrary.everydayNames[name.trimmed.lowercased()] else {
            return nil
        }
        return exercise(named: alias, in: library)?.bodyPart
    }
}
