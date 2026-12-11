import FittmmCore
import SwiftUI

/// The website's "Recommend a workout" page: choose, read why, adjust, then review and save.
struct RecommendView: View {
    @Environment(Router.self) private var router
    @State private var goal = Recommender.growth
    @State private var split = "full"
    @State private var days = 3
    @State private var focus: [String] = []
    @State private var plan: Recommender.Result?
    // What the shown plan was made for; the form may have changed since
    @State private var planGoal = Recommender.growth
    @State private var planSplit = "full"
    @State private var planFocus: [String] = []
    @State private var message = ""

    var body: some View {
        Page {
            Card(title: "Goal") {
                Picker("Goal", selection: $goal) {
                    ForEach(Recommender.goals, id: \.id) { Text($0.label).tag($0.id) }
                }
                .pickerStyle(.segmented)
            }
            Card(title: "Focus muscles (up to 3, optional)") {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 140))], alignment: .leading) {
                    ForEach(Recommender.muscles, id: \.self) { muscle in
                        let on = focus.contains(muscle)
                        Chip(title: Recommender.label(muscle: muscle), selected: on) {
                            if on {
                                focus.removeAll { $0 == muscle }
                            } else if focus.count < Recommender.maxFocus {
                                focus.append(muscle)
                            }
                        }
                        .disabled(!on && focus.count >= Recommender.maxFocus)
                    }
                }
            }
            Card {
                Picker("Workout split", selection: $split) {
                    ForEach(Recommender.splits, id: \.id) { Text($0.label).tag($0.id) }
                }
                .onChange(of: split) {
                    // Keep the day count if the new split allows it, else take the closest
                    let allowed = Recommender.days(for: split)
                    days = allowed.min { abs($0 - days) < abs($1 - days) } ?? days
                }
                Picker("Days per week", selection: $days) {
                    ForEach(Recommender.days(for: split), id: \.self) { Text("\($0)").tag($0) }
                }
            }
            PrimaryButton(plan == nil ? "Suggest a plan" : "Suggest again", action: suggest)
            Note(text: message)
            if let plan {
                result(plan)
            }
        }
        .navigationTitle("Recommend a workout")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func suggest() {
        do {
            plan = try Recommender.recommend(goal: goal, split: split, days: days, focus: focus)
            planGoal = goal
            planSplit = split
            planFocus = focus
            message = ""
        } catch {
            message = error.localizedDescription
        }
    }

    @ViewBuilder
    private func result(_ shown: Recommender.Result) -> some View {
        let label = Recommender.goals.first { $0.id == planGoal }?.label.lowercased() ?? ""
        Card(title: "Why this plan fits \(label)") {
            ForEach(Recommender.reasons(goal: planGoal), id: \.text) { reason in
                Text("• \(reason.text)")
                Link(reason.sourceLabel, destination: reason.sourceURL)
                    .font(.footnote)
                    .frame(minHeight: 44)
            }
            Text("Rest times and exercise choices are practical starting points. This is general guidance for healthy adults, not medical advice.")
                .font(.footnote)
                .foregroundStyle(Palette.textSecondary)
            ForEach(shown.notes, id: \.self) { note in
                Text(note).foregroundStyle(Palette.warning)
            }
            Text("Weekly sets: " + Recommender.weeklySets(shown)
                .map { "\(Recommender.label(muscle: $0.muscle)) \($0.sets)" }
                .joined(separator: " · "))
        }
        ForEach(shown.days.indices, id: \.self) { index in
            session(index, shown.days[index])
        }
        Text("Next you can review the week, then save. Saving replaces your current weekly schedule.")
            .font(.footnote)
            .foregroundStyle(Palette.textSecondary)
        PrimaryButton("Review and save", action: review)
    }

    private func session(_ index: Int, _ session: Recommender.SessionPlan) -> some View {
        Card(title: session.title) {
            Picker("Weekday for \(session.title)", selection: Binding(
                get: { session.day },
                set: { move(index, to: $0) })) {
                ForEach(Day.names, id: \.self) { Text($0).tag($0) }
            }
            ForEach(session.exercises.indices, id: \.self) { number in
                exercise(index, number, session)
            }
        }
    }

    /// A day that's already taken trades places with this one.
    private func move(_ index: Int, to day: String) {
        guard var next = plan else {
            return
        }
        if let other = next.days.firstIndex(where: { $0.day == day }) {
            next.days[other].day = next.days[index].day
        }
        next.days[index].day = day
        plan = next
    }

    @ViewBuilder
    private func exercise(_ index: Int, _ number: Int, _ session: Recommender.SessionPlan) -> some View {
        let item = session.exercises[number]
        // Other moves for the same muscle that aren't already on this day
        let options = Recommender.pool(item.muscle).map(\.name)
            .filter { name in name == item.name || !session.exercises.contains { $0.name == name } }
        Divider()
        Toggle(isOn: Binding(
            get: { item.picked },
            set: { plan?.days[index].exercises[number].picked = $0 })) {
            Text(item.name).bold()
        }
        .accessibilityLabel("Keep \(item.name) on \(session.day)")
        Picker("Swap \(item.name) on \(session.day)", selection: Binding(
            get: { item.name },
            set: { name in
                if var changed = plan?.days[index].exercises[number] {
                    Recommender.swap(goal: planGoal, item: &changed, to: name)
                    plan?.days[index].exercises[number] = changed
                }
            })) {
            ForEach(options, id: \.self) { Text($0).tag($0) }
        }
        HStack {
            field("Sets", index, number, \.sets)
            field("Reps from", index, number, \.reps)
            field("Reps to", index, number, \.repsMax)
            field("Rest (s)", index, number, \.restSeconds)
        }
        Text(item.target.progression ?? "")
            .font(.footnote)
            .foregroundStyle(Palette.textSecondary)
    }

    private func field(_ label: String, _ index: Int, _ number: Int,
                       _ key: WritableKeyPath<Target, Int?>) -> some View {
        VStack(alignment: .leading) {
            Text(label)
                .font(.caption)
                .foregroundStyle(Palette.textSecondary)
            TextField(label, text: Binding(
                get: { plan?.days[index].exercises[number].target[keyPath: key].map(String.init) ?? "" },
                set: { plan?.days[index].exercises[number].target[keyPath: key] = Int($0) }))
                .keyboardType(.numberPad)
                .textFieldStyle(.roundedBorder)
        }
    }

    private func review() {
        guard let plan else {
            return
        }
        let draft = Recommender.draft(plan, goal: planGoal, split: planSplit, focus: planFocus)
        if !draft.hasSelections {
            message = "Keep at least one exercise."
            return
        }
        message = ""
        router.builder = PlanBuilder(suggested: draft)
        router.path.append(.review(replaces: true))
    }
}
