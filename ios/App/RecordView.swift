import FittmmCore
import SwiftUI

struct RecordView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router
    @State var day: String
    @State private var drafts: [String: SetDraft] = [:]
    @State private var message = ""
    @State private var saving = false

    init(day: String) {
        _day = State(initialValue: day)
    }

    private var rows: [PlanRow] {
        guard let index = Day.names.firstIndex(of: day) else {
            return []
        }
        return model.data.plan?.exercises(on: index) ?? []
    }

    var body: some View {
        let planned = rows
        Page {
            Picker("Day", selection: $day) {
                ForEach(Day.names, id: \.self) { Text($0).tag($0) }
            }
            if planned.isEmpty {
                Text("Rest day. Pick another day, or add exercises to this plan.")
                    .foregroundStyle(Palette.textSecondary)
            }
            ForEach(Array(planned.enumerated()), id: \.offset) { _, row in
                card(row)
            }
            Note(text: message)
            PrimaryButton("Save workout", action: save)
                .disabled(saving)
        }
        .navigationTitle("Record workout")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func card(_ row: PlanRow) -> some View {
        let draft = Binding(get: { drafts[row.name] ?? SetDraft() }, set: { drafts[row.name] = $0 })
        let summary = row.target?.summary ?? ""
        return Card(title: row.name) {
            if !summary.isEmpty {
                Text("Target: \(summary)").font(.subheadline)
            }
            if let note = row.target?.progression, !note.isEmpty {
                Text(note)
                    .font(.footnote)
                    .foregroundStyle(Palette.textSecondary)
            }
            HStack {
                field("Sets", draft.sets, .numberPad, row.name)
                field("Reps", draft.reps, .numberPad, row.name)
                field("Weight", draft.weight, .decimalPad, row.name)
                Button(draft.wrappedValue.metric ? "kg" : "lbs") { draft.wrappedValue.switchUnit() }
                    .buttonStyle(.bordered)
                    .accessibilityLabel("Unit for \(row.name): \(draft.wrappedValue.metric ? "kilograms" : "pounds")")
            }
            HStack(spacing: 0) {
                ForEach(1...5, id: \.self) { value in
                    let filled = value <= draft.wrappedValue.rating
                    Button {
                        draft.wrappedValue.rating = draft.wrappedValue.rating == value ? 0 : value
                    } label: {
                        Image(systemName: filled ? "star.fill" : "star")
                            .foregroundStyle(filled ? Palette.accent : Palette.textSecondary)
                            .frame(width: 44, height: 44)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Rate \(row.name) \(value) of 5")
                    .accessibilityAddTraits(filled ? .isSelected : [])
                }
            }
        }
    }

    private func field(_ label: String, _ text: Binding<String>, _ keyboard: UIKeyboardType,
                       _ name: String) -> some View {
        TextField(label, text: text)
            .keyboardType(keyboard)
            .textFieldStyle(.roundedBorder)
            .accessibilityLabel("\(label) for \(name)")
            .accessibilityIdentifier("\(label) \(name)")
    }

    private func save() {
        let names = rows.map(\.name)
        let entered = drafts
        let day = day
        saving = true
        Task {
            let problem = await model.change { data in
                try data.addSession(day: day, exercises: SetDraft.logged(planned: names, drafts: entered),
                                    now: Date())
            }
            if let problem {
                message = problem
                saving = false
            } else {
                // The button stays off while the screen closes, so one workout can't save twice
                router.path.removeLast()
            }
        }
    }
}

struct HistoryView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        let sessions = model.data.sessionsNewestFirst
        List(sessions) { session in
            VStack(alignment: .leading, spacing: 4) {
                Text(title(session)).bold()
                ForEach(Array(session.groups.enumerated()), id: \.offset) { _, group in
                    Text(line(group))
                        .font(.subheadline)
                        .foregroundStyle(Palette.textSecondary)
                }
            }
            .accessibilityElement(children: .combine)
        }
        .overlay {
            if sessions.isEmpty {
                ContentUnavailableView("No workouts logged yet.", systemImage: "clock")
            }
        }
        .navigationTitle("Progress")
    }

    private func title(_ session: Session) -> String {
        let when = session.loggedAt.formatted(
            .dateTime.month(.abbreviated).day().hour().minute().locale(Locale(identifier: "en_US")))
        return session.day.isEmpty ? when : "\(session.day) · \(when)"
    }

    private func line(_ group: SetGroup) -> String {
        let rating = group.rating > 0 ? " · \(group.rating)/5" : ""
        return "\(group.name) · \(group.sets) x \(group.reps) · \(WeightUnits.format(group.weightLbs)) lb\(rating)"
    }
}
