import Foundation

/// Training volume (reps x weight, in pounds) from the logged workouts, the same math as the server.
public struct VolumeSummary: Equatable, Sendable {
    public struct DayVolume: Equatable, Sendable {
        public let date: String
        public let volume: Double
    }

    public struct WeekVolume: Equatable, Sendable {
        public let weekStart: String
        public let volume: Double
        public let workouts: Int
    }

    public struct ExerciseStats: Equatable, Sendable {
        public var name: String
        public var bodyPart: String?
        public var volume = 0.0
        public var sets = 0
        public var reps = 0
        public var bestWeight = 0.0
        public var bestSetReps = 0
        public var estimatedOneRepMax = 0.0
    }

    public struct PartStats: Equatable, Sendable {
        public let bodyPart: String
        public var volume = 0.0
        public var sets = 0
    }

    public var totalVolume = 0.0
    public var workouts = 0
    public var sets = 0
    public var reps = 0
    public var thisWeek = 0.0
    public var lastWeek = 0.0
    public var daily: [DayVolume] = []
    public var weekly: [WeekVolume] = []
    public var byExercise: [ExerciseStats] = []
    public var byBodyPart: [PartStats] = []

    static func round1(_ value: Double) -> Double {
        (value * 10).rounded() / 10
    }

    /// Epley's formula.
    public static func estimatedOneRepMax(weight: Double, reps: Int) -> Double {
        if weight <= 0 || reps <= 0 {
            return 0
        }
        return reps == 1 ? weight : weight * (1 + Double(reps) / 30)
    }

    public static func compute(sessions: [Session], days: Int, today: Int,
                               bodyPart: (String) -> String?) -> VolumeSummary {
        let start = today - (days - 1)
        let thisWeekStart = Day.weekStart(today)
        var summary = VolumeSummary()
        var daily: [Int: Double] = [:]
        var weeklyVolume: [Int: Double] = [:]
        var weeklyWorkouts: [Int: Int] = [:]
        var exercises: [ExerciseStats] = []
        var exerciseIndex: [String: Int] = [:]
        var parts: [PartStats] = []
        var partIndex: [String: Int] = [:]

        for session in sessions {
            guard let day = Day.number(session.localDate), day <= today else {
                continue
            }
            var rows: [(name: String, reps: Int, weight: Double)] = []
            var sessionVolume = 0.0
            for exercise in session.exercises {
                let name = exercise.name.trimmed.isEmpty ? "Workout" : exercise.name.trimmed
                for set in exercise.sets where set.reps > 0 {
                    let weight = set.weightLbs.isFinite && set.weightLbs > 0 ? set.weightLbs : 0
                    rows.append((name, set.reps, weight))
                    sessionVolume += Double(set.reps) * weight
                }
            }
            if rows.isEmpty {
                continue
            }
            if day >= thisWeekStart {
                summary.thisWeek += sessionVolume
            } else if day >= thisWeekStart - 7 {
                summary.lastWeek += sessionVolume
            }
            if day < start {
                continue
            }
            summary.workouts += 1
            summary.totalVolume += sessionVolume
            daily[day, default: 0] += sessionVolume
            weeklyVolume[Day.weekStart(day), default: 0] += sessionVolume
            weeklyWorkouts[Day.weekStart(day), default: 0] += 1

            for row in rows {
                let volume = Double(row.reps) * row.weight
                summary.sets += 1
                summary.reps += row.reps
                let key = row.name.lowercased()
                if exerciseIndex[key] == nil {
                    exerciseIndex[key] = exercises.count
                    exercises.append(ExerciseStats(name: row.name, bodyPart: bodyPart(row.name)))
                }
                let i = exerciseIndex[key]!
                exercises[i].volume += volume
                exercises[i].sets += 1
                exercises[i].reps += row.reps
                if row.weight > exercises[i].bestWeight
                    || (row.weight == exercises[i].bestWeight && row.reps > exercises[i].bestSetReps) {
                    exercises[i].bestWeight = row.weight
                    exercises[i].bestSetReps = row.reps
                }
                exercises[i].estimatedOneRepMax = max(exercises[i].estimatedOneRepMax,
                                                      estimatedOneRepMax(weight: row.weight, reps: row.reps))
                let part = exercises[i].bodyPart ?? "other"
                if partIndex[part] == nil {
                    partIndex[part] = parts.count
                    parts.append(PartStats(bodyPart: part))
                }
                parts[partIndex[part]!].volume += volume
                parts[partIndex[part]!].sets += 1
            }
        }

        for week in stride(from: Day.weekStart(start), through: thisWeekStart, by: 7) {
            summary.weekly.append(WeekVolume(weekStart: Day.iso(week), volume: round1(weeklyVolume[week] ?? 0),
                                             workouts: weeklyWorkouts[week] ?? 0))
        }
        summary.daily = (start...today).map { DayVolume(date: Day.iso($0), volume: round1(daily[$0] ?? 0)) }
        // Biggest volume first, like the server
        summary.byExercise = exercises
            .stableSorted { round1($0.volume) > round1($1.volume) }
            .map { stats in
                var out = stats
                out.volume = round1(stats.volume)
                out.estimatedOneRepMax = round1(stats.estimatedOneRepMax)
                return out
            }
        summary.byBodyPart = parts
            .stableSorted { round1($0.volume) > round1($1.volume) }
            .map { PartStats(bodyPart: $0.bodyPart, volume: round1($0.volume), sets: $0.sets) }
        summary.totalVolume = round1(summary.totalVolume)
        summary.thisWeek = round1(summary.thisWeek)
        summary.lastWeek = round1(summary.lastWeek)
        return summary
    }
}

extension AppData {
    public func volume(days: Int, today: Int, in library: ExerciseLibrary) -> VolumeSummary {
        VolumeSummary.compute(sessions: sessions, days: min(max(days, 1), 365), today: today) {
            bodyPart(of: $0, in: library)
        }
    }
}
