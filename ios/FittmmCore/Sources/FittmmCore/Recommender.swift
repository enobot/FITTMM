import Foundation

/// Builds a weekly plan from fixed rules. This follows the website's recommend.js and the Android
/// Recommender; a change to one belongs in the others, and the tests check they still agree.
public enum Recommender {
    public static let growth = "growth"
    public static let strength = "strength"
    public static let maxFocus = 3

    public static let goals: [(id: String, label: String)] = [(growth, "Muscle growth"), (strength, "Strength")]
    public static let muscles = ["chest", "back", "shoulders", "biceps", "triceps",
                                 "quads", "hamstrings", "glutes", "calves", "abs"]
    public static let splits: [(id: String, label: String, days: [Int])] = [
        ("full", "Full body", [2, 3, 4, 5]),
        ("upperLower", "Upper / lower", [2, 3, 4, 5, 6]),
        ("ppl", "Push / pull / legs", [3, 4, 5, 6])
    ]

    public static func label(muscle: String) -> String {
        muscle.prefix(1).uppercased() + muscle.dropFirst()
    }

    public struct Choice: Equatable, Sendable {
        public let name: String
        public let compound: Bool
    }

    public struct Item: Equatable, Sendable {
        public let muscle: String
        public var name: String
        public var compound: Bool
        public var target: Target
        public var picked = true
    }

    public struct SessionPlan: Equatable, Sendable {
        /// A weekday name.
        public var day: String
        public let title: String
        public var exercises: [Item] = []
        let muscles: [String]
    }

    public struct Result: Equatable, Sendable {
        public var days: [SessionPlan]
        public var notes: [String] = []
    }

    public struct Reason: Equatable, Sendable {
        public let text: String
        public let sourceLabel: String
        public let sourceURL: URL
    }

    private static let upper = ["chest", "back", "shoulders", "biceps", "triceps", "abs"]
    private static let lower = ["quads", "hamstrings", "glutes", "calves"]
    private static let push = ["chest", "shoulders", "triceps"]
    private static let pull = ["back", "biceps", "abs"]
    private static let small = ["biceps", "triceps", "calves", "abs"]

    private static func c(_ name: String) -> Choice {
        Choice(name: name, compound: true)
    }

    private static func i(_ name: String) -> Choice {
        Choice(name: name, compound: false)
    }

    // Names match the exercise library. The first one is the default pick.
    private static let pools: [String: [Choice]] = [
        "chest": [c("Barbell Bench Press - Medium Grip"), c("Incline Dumbbell Press"), c("Dumbbell Bench Press"),
                  c("Machine Bench Press"), i("Incline Cable Flye"), i("Butterfly")],
        "back": [c("Bent Over Barbell Row"), c("Wide-Grip Lat Pulldown"), c("Seated Cable Rows"),
                 c("One-Arm Dumbbell Row"), c("Pullups"), i("Straight-Arm Pulldown")],
        "shoulders": [c("Standing Military Press"), i("Side Lateral Raise"), c("Dumbbell Shoulder Press"),
                      i("Face Pull"), c("Machine Shoulder (Military) Press"), i("Cable Seated Lateral Raise")],
        "biceps": [i("Barbell Curl"), i("Incline Dumbbell Curl"), i("Hammer Curls"), i("Preacher Curl")],
        "triceps": [i("Triceps Pushdown"), i("Cable Rope Overhead Triceps Extension"), i("Lying Triceps Press"),
                    c("Dips - Triceps Version")],
        "quads": [c("Barbell Squat"), c("Leg Press"), c("Split Squat with Dumbbells"), i("Leg Extensions"),
                  c("Front Squat (Clean Grip)"), c("Hack Squat")],
        "hamstrings": [c("Romanian Deadlift"), i("Lying Leg Curls"), i("Seated Leg Curl"),
                       c("Stiff-Legged Dumbbell Deadlift"), c("Good Morning")],
        "glutes": [c("Barbell Hip Thrust"), c("Barbell Glute Bridge"), c("Barbell Step Ups"),
                   i("One-Legged Cable Kickback"), i("Pull Through"), c("Dumbbell Step Ups")],
        "calves": [i("Standing Calf Raises"), i("Seated Calf Raise"), i("Calf Press On The Leg Press Machine"),
                   i("Smith Machine Calf Raise")],
        "abs": [i("Cable Crunch"), i("Reverse Crunch"), i("Ab Crunch Machine"), i("Crunches")]
    ]

    public static func pool(_ muscle: String) -> [Choice] {
        pools[muscle] ?? []
    }

    public static func days(for split: String) -> [Int] {
        splits.first { $0.id == split }?.days ?? []
    }

    private static func weekdays(_ count: Int) -> [String] {
        switch count {
        case 2: return ["Monday", "Thursday"]
        case 3: return ["Monday", "Wednesday", "Friday"]
        case 4: return ["Monday", "Tuesday", "Thursday", "Friday"]
        case 5: return ["Monday", "Tuesday", "Wednesday", "Friday", "Saturday"]
        default: return ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"]
        }
    }

    private static func overlap(_ group: [String], _ focus: [String]) -> Int {
        focus.filter { group.contains($0) }.count
    }

    /// Which session type goes on each training day.
    private static func schedule(_ split: String, _ count: Int, _ focus: [String]) -> [SessionPlan] {
        var kinds: [(title: String, muscles: [String])]
        if split == "full" {
            kinds = [("Full body", upper + lower)]
        } else if split == "upperLower" {
            let lowerFirst = overlap(lower, focus) > overlap(upper, focus)
            kinds = [("Upper", upper), ("Lower", lower)]
            if lowerFirst {
                kinds.reverse()
            }
        } else {
            let groups = [("Push", push), ("Pull", pull), ("Legs", lower)]
            // Start with the day that covers most of the focus, so it repeats first
            var start = 0
            for n in 1..<3 where overlap(groups[n].1, focus) > overlap(groups[start].1, focus) {
                start = n
            }
            kinds = (0..<3).map { (title: groups[(start + $0) % 3].0, muscles: groups[(start + $0) % 3].1) }
        }
        let names = weekdays(count)
        return (0..<count).map { n in
            SessionPlan(day: names[n], title: kinds[n % kinds.count].title, muscles: kinds[n % kinds.count].muscles)
        }
    }

    /// Splits a day's sets for one muscle into exercises of 2 to 4 sets.
    private static func chunk(_ total: Int) -> [Int] {
        let parts = (total + 3) / 4
        return (0..<parts).map { total / parts + ($0 < total % parts ? 1 : 0) }
    }

    private static func prescription(_ goal: String, _ compound: Bool, _ sets: Int) -> Target {
        if goal == strength {
            if compound {
                return Target(sets: sets, reps: 4, repsMax: 6, restSeconds: 180, progression:
                    "Use at least 80% of your 1-rep max. When all \(sets) sets reach 6 clean reps, add 5 lb (2.5 kg) and go back to 4.")
            }
            return Target(sets: sets, reps: 8, repsMax: 12, restSeconds: 90, progression:
                "When all \(sets) sets reach 12 reps, add the smallest weight step and go back to 8.")
        }
        let reps = compound ? 6 : 10
        let top = compound ? 10 : 15
        return Target(sets: sets, reps: reps, repsMax: top, restSeconds: compound ? 120 : 90, progression:
            "Stop with 1–3 reps left in the tank. When all \(sets) sets reach \(top) reps, add the smallest weight step and go back to \(reps).")
    }

    public static func recommend(goal: String, split: String, days: Int, focus: [String]) throws -> Result {
        if !self.days(for: split).contains(days) {
            throw RuleError("That split doesn't work with that number of days.")
        }
        var plan = Result(days: schedule(split, days, focus))
        var used: [String: Int] = [:]   // muscle to picks so far, to rotate the pool

        let ordered = focus + muscles.filter { !focus.contains($0) }
        for muscle in ordered {
            let isFocus = focus.contains(muscle)
            let open = plan.days.indices.filter { plan.days[$0].muscles.contains(muscle) }
            if open.isEmpty {
                continue
            }
            let wanted = isFocus ? 3 : small.contains(muscle) ? 1 : 2
            // Emptiest days first keeps the sessions about the same length
            let chosen = Array(open
                .stableSorted { plan.days[$0].exercises.count < plan.days[$1].exercises.count }
                .prefix(wanted))

            let perDay: Int
            if goal == growth {
                perDay = isFocus ? min(10, (12 + chosen.count - 1) / chosen.count) : 3
            } else if isFocus {
                perDay = chosen.count == 1 ? 6 : 3
            } else {
                perDay = small.contains(muscle) ? 2 : 3
            }

            for index in plan.days.indices where chosen.contains(index) {
                for sets in chunk(perDay) {
                    let n = used[muscle] ?? 0
                    used[muscle] = n + 1
                    let pool = self.pool(muscle)
                    // Next in the rotation that isn't already in this session
                    for k in 0..<pool.count {
                        let choice = pool[(n + k) % pool.count]
                        if !plan.days[index].exercises.contains(where: { $0.name == choice.name }) {
                            plan.days[index].exercises.append(Item(
                                muscle: muscle, name: choice.name, compound: choice.compound,
                                target: prescription(goal, choice.compound, sets)))
                            break
                        }
                    }
                }
            }

            if isFocus && chosen.count == 1 {
                plan.notes.append("\(label(muscle: muscle)) is only trained once a week with this split. More days or "
                    + "another split would let you train it twice, which helps strength in particular.")
            }
        }

        // Focus work first, then compound lifts, then the rest, with abs last
        func rank(_ item: Item) -> Int {
            focus.contains(item.muscle) ? 0 : item.muscle == "abs" ? 3 : item.compound ? 1 : 2
        }
        for index in plan.days.indices {
            plan.days[index].exercises = plan.days[index].exercises.stableSorted {
                rank($0) != rank($1) ? rank($0) < rank($1) : $0.compound && !$1.compound
            }
            let total = plan.days[index].exercises.reduce(0) { $0 + ($1.target.sets ?? 0) }
            if total > 25 {
                plan.notes.append("\(plan.days[index].day) is a long session. Drop an exercise or add a training day if it's too much.")
            }
        }
        return plan
    }

    /// Another exercise for the same muscle. A compound and an isolation move need different reps and rest.
    public static func swap(goal: String, item: inout Item, to name: String) {
        guard let next = pool(item.muscle).first(where: { $0.name == name }) else {
            return
        }
        if next.compound != item.compound {
            item.target = prescription(goal, next.compound, item.target.sets ?? 3)
        }
        item.name = next.name
        item.compound = next.compound
    }

    /// Sets aimed directly at each muscle across the week, counting the kept exercises.
    public static func weeklySets(_ plan: Result) -> [(muscle: String, sets: Int)] {
        muscles.compactMap { muscle in
            let sets = plan.days.flatMap(\.exercises)
                .filter { $0.picked && $0.muscle == muscle }
                .compactMap(\.target.sets)
            return sets.isEmpty ? nil : (muscle, sets.reduce(0, +))
        }
    }

    /// The kept exercises as a saveable week, with typed numbers held to the limits.
    public static func draft(_ plan: Result, goal: String, split: String, focus: [String]) -> PlanDraft {
        func within(_ value: Int?, _ low: Int, _ high: Int) -> Int? {
            value.map { max(low, min(high, $0)) }
        }
        let goalLabel = goals.first { $0.id == goal }?.label ?? ""
        let splitLabel = splits.first { $0.id == split }?.label ?? ""
        let focused = muscles.filter { focus.contains($0) }.map { label(muscle: $0) }
        let about = focused.isEmpty ? "" : "Focus: " + focused.joined(separator: ", ") + " · "
        var week = PlanDraft(name: "\(goalLabel) · \(splitLabel)",
                             description: "\(about)\(plan.days.count) days a week")
        for session in plan.days {
            guard let day = Day.names.firstIndex(of: session.day) else {
                continue
            }
            for item in session.exercises where item.picked {
                week.days[day].append(item.name)
                var target = item.target
                target.sets = within(target.sets, 1, 20)
                target.reps = within(target.reps, 1, 100)
                target.repsMax = within(target.repsMax, 1, 100)
                target.restSeconds = within(target.restSeconds, 0, 600)
                if let reps = target.reps, let top = target.repsMax, top < reps {
                    target.repsMax = reps
                }
                week.setTarget(target, day: day, exercise: item.name)
            }
        }
        return week
    }

    private static func reason(_ text: String, _ source: String, _ url: String) -> Reason {
        Reason(text: text, sourceLabel: source, sourceURL: URL(string: url)!)
    }

    public static func reasons(goal: String) -> [Reason] {
        let acsm = "American College of Sports Medicine position stand, 2026"
        let acsmURL = "https://pmc.ncbi.nlm.nih.gov/articles/PMC12965823/"
        let pelland = "Pelland et al., 2026: weekly sets and frequency"
        let pellandURL = "https://link.springer.com/article/10.1007/s40279-025-02344-w"
        let loads = "Schoenfeld et al., 2017: light vs. heavy loads"
        let loadsURL = "https://pubmed.ncbi.nlm.nih.gov/28834797/"
        let overload = reason("Once you hit the top of the rep range, add weight. Adding reps and adding weight both work.",
                              "Plotkin et al., 2022: adding weight vs. adding reps", "https://peerj.com/articles/14142")
        let split = reason("Your split is your choice: when weekly sets are the same, split and full-body routines build similar strength and size.",
                           "Ramos-Campo et al., 2024: split vs. full-body", "https://pubmed.ncbi.nlm.nih.gov/38595233/")
        if goal == strength {
            return [
                reason("Strength improves most with heavy loads (80% of your 1-rep max or more) for 2–3 sets, at least twice a week, with the key lifts early in the session.", acsm, acsmURL),
                reason("Heavier loads build more 1-rep-max strength than light ones.", loads, loadsURL),
                reason("Training a lift more often tends to add strength, with smaller returns each time.", pelland, pellandURL),
                overload,
                split
            ]
        }
        return [
            reason("Muscle growth is greater with 10 or more weekly sets per muscle, so each focus muscle gets at least that.", acsm, acsmURL),
            reason("More weekly sets keep adding size, with smaller returns each time, so the other muscles get a moderate amount.", pelland, pellandURL),
            reason("Light and heavy weights both build muscle when you work hard, so these rep ranges are moderate and comfortable to recover from.", loads, loadsURL),
            reason("Resting more than a minute between sets may help growth slightly.", "Singer et al., 2024: rest between sets",
                   "https://www.frontiersin.org/journals/sports-and-active-living/articles/10.3389/fspor.2024.1429789/full"),
            overload,
            split
        ]
    }
}
