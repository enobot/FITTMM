import Foundation

/// Everything logged on one day: the planned exercises first (logged or not), then anything else.
public enum DaySession {
    public struct Row: Equatable, Sendable {
        public let name: String
        public var groups: [SetGroup] = []

        public var logged: Bool {
            !groups.isEmpty
        }

        public var volume: Double {
            groups.reduce(0) { $0 + Double($1.sets * $1.reps) * $1.weightLbs }
        }

        /// Adds a set group, joining it to the last one when the reps and weight match.
        mutating func add(_ group: SetGroup) {
            if let last = groups.indices.last, groups[last].reps == group.reps,
               groups[last].weightLbs == group.weightLbs {
                groups[last].sets += group.sets
            } else {
                groups.append(group)
            }
        }
    }

    /// The date of a weekday (0 is Sunday) in the week that holds today.
    public static func dayThisWeek(_ weekday: Int, today: Int) -> Int {
        Day.weekStart(today) + weekday
    }

    public static func rows(planned: [String], sessions: [Session], day: String) -> [Row] {
        // Oldest first, so sets stay in the order they were done
        let thatDay = sessions.filter { $0.localDate == day }.stableSorted { $0.loggedAt < $1.loggedAt }
        var logged: [Row] = []
        var index: [String: Int] = [:]
        for session in thatDay {
            for group in session.groups {
                let name = group.name.trimmed
                if name.isEmpty || group.reps <= 0 || group.sets <= 0 {
                    continue
                }
                let key = name.lowercased()
                if index[key] == nil {
                    index[key] = logged.count
                    logged.append(Row(name: name))
                }
                logged[index[key]!].add(group)
            }
        }
        var rows: [Row] = []
        var seen = Set<String>()
        for name in planned {
            let key = name.trimmed.lowercased()
            if seen.insert(key).inserted {
                rows.append(Row(name: name, groups: index[key].map { logged[$0].groups } ?? []))
            }
        }
        rows += logged.filter { !seen.contains($0.name.lowercased()) }
        return rows
    }

    public static func total(_ rows: [Row]) -> Double {
        rows.reduce(0) { $0 + $1.volume }
    }
}

/// "My progress": volume per day for the three exercises with the most volume in the range.
public enum ProgressSeries {
    public static let maxLines = 3

    public struct Line: Equatable, Sendable {
        public let name: String
        /// Pounds for each day of the range, oldest first.
        public var values: [Double]
        public var total: Double {
            values.reduce(0, +)
        }
    }

    public struct Chart: Equatable, Sendable {
        /// Every day in the range, oldest first, so empty days show as zero.
        public let days: [String]
        public let lines: [Line]
    }

    public static func build(sessions: [Session], dayCount: Int, today: Int) -> Chart {
        let start = today - (dayCount - 1)
        let days = (start...today).map { Day.iso($0) }
        var lines: [Line] = []
        var index: [String: Int] = [:]
        for session in sessions {
            guard let day = Day.number(session.localDate), day >= start, day <= today else {
                continue
            }
            for group in session.groups {
                let volume = Double(group.sets * group.reps) * group.weightLbs
                let name = group.name.trimmed
                if volume <= 0 || name.isEmpty {
                    continue
                }
                let key = name.lowercased()
                if index[key] == nil {
                    index[key] = lines.count
                    lines.append(Line(name: name, values: Array(repeating: 0, count: dayCount)))
                }
                lines[index[key]!].values[day - start] += volume
            }
        }
        // Biggest first; ties stay in the order they were first logged
        return Chart(days: days, lines: Array(lines.stableSorted { $0.total > $1.total }.prefix(maxLines)))
    }
}

/// The Body card: how far along the goal weight is.
public enum BodyTrend {
    public struct Goal: Equatable, Sendable {
        /// 0 to 1: how much of the way from the starting weight to the goal is done.
        public let share: Double
        /// Pounds still to go, either direction.
        public let leftLbs: Double

        public var reached: Bool {
            leftLbs < 0.05
        }
    }

    /// Measured from the oldest weigh-in on the card. Moving the wrong way counts as no progress.
    public static func goal(current: Double, goal: Double?, start: Double) -> Goal? {
        guard let goal, goal > 0, current > 0 else {
            return nil
        }
        let from = start > 0 ? start : current
        let total = abs(from - goal)
        let done = abs(from - current)
        let toward = (goal - from).sign == (current - from).sign || done == 0
        let share = total == 0 ? 1 : toward ? min(1, done / total) : 0
        return Goal(share: share, leftLbs: abs(current - goal))
    }

    /// The newest few weigh-ins, oldest first for drawing.
    public static func recent(_ newestFirst: [WeightEntry], count: Int) -> [WeightEntry] {
        Array(newestFirst.prefix(count).reversed())
    }
}
