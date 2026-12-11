import FittmmCore
import Observation
import SwiftUI

/// The plan while it moves between the plan screens.
@MainActor
@Observable
final class PlanBuilder {
    var draft: PlanDraft
    /// The weekdays being trained, 0 for Sunday.
    var days: Set<Int>

    init() {
        draft = PlanDraft()
        days = []
    }

    /// Editing shows all seven days.
    init(editing plan: Plan?) {
        draft = plan.map { PlanDraft($0) } ?? PlanDraft()
        days = Set(0..<7)
    }

    init(suggested: PlanDraft) {
        draft = suggested
        days = Set(suggested.days.indices.filter { !suggested.days[$0].isEmpty })
    }

    func contains(_ name: String, on day: Int) -> Bool {
        draft.days[day].contains { $0.lowercased() == name.lowercased() }
    }

    func toggle(_ name: String, on day: Int) {
        if contains(name, on: day) {
            remove(name, on: day)
        } else {
            draft.days[day].append(name)
        }
    }

    func remove(_ name: String, on day: Int) {
        draft.days[day].removeAll { $0.lowercased() == name.lowercased() }
    }
}

struct PlanDaysView: View {
    @Environment(Router.self) private var router
    @State private var message = ""

    var body: some View {
        @Bindable var builder = router.builder
        Form {
            Section {
                Text("Pick the days you train. Nothing is saved until you review and confirm.")
                ForEach(0..<7, id: \.self) { day in
                    Toggle(Day.names[day], isOn: Binding(
                        get: { builder.days.contains(day) },
                        set: { on in
                            if on {
                                builder.days.insert(day)
                            } else {
                                builder.days.remove(day)
                                builder.draft.days[day] = []
                            }
                        }))
                }
            }
            Section {
                TextField("Plan name", text: $builder.draft.name)
                TextField("Notes (optional)", text: $builder.draft.description, axis: .vertical)
            }
            Section {
                Note(text: message)
                PrimaryButton("Choose exercises") {
                    if builder.days.isEmpty {
                        message = "Pick at least one training day."
                    } else {
                        message = ""
                        router.path.append(.planExercises)
                    }
                }
            }
        }
        .navigationTitle("Create a plan")
    }
}

struct PlanExercisesView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router
    @State private var day = -1
    @State private var filter = ""
    @State private var search = ""
    @State private var adding = false

    private var days: [Int] {
        router.builder.days.isEmpty ? Array(0..<7) : router.builder.days.sorted()
    }

    private var current: Int {
        if days.contains(day) {
            return day
        }
        let today = Day.weekday(model.today)
        return days.contains(today) ? today : days[0]
    }

    private var visible: [Exercise] {
        let needle = search.trimmingCharacters(in: .whitespaces).lowercased()
        return Catalog.planChoices(model.data, in: model.library).filter {
            (needle.isEmpty || $0.name.lowercased().contains(needle))
                && (filter.isEmpty || $0.bodyPart == filter)
        }
    }

    var body: some View {
        let builder = router.builder
        let choices = visible
        VStack(spacing: 8) {
            strip {
                ForEach(days, id: \.self) { value in
                    Chip(title: String(Day.names[value].prefix(3)), selected: value == current) { day = value }
                }
            }
            strip {
                Chip(title: "All", selected: filter.isEmpty) { filter = "" }
                ForEach(Catalog.bodyParts, id: \.self) { part in
                    Chip(title: Catalog.label(part), selected: filter == part) { filter = part }
                }
            }
            List {
                ForEach(choices) { exercise in
                    row(exercise, builder: builder)
                }
                if choices.isEmpty {
                    Text("No exercises match.")
                }
                Button("Don't see an exercise? Add your own") { adding = true }
            }
            .listStyle(.plain)
            PrimaryButton("Review plan") {
                router.path.append(.review(replaces: false))
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 8)
        }
        .searchable(text: $search, placement: .navigationBarDrawer(displayMode: .always),
                    prompt: "Search exercises")
        .navigationTitle("Exercises")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $adding) {
            AddExerciseView { name in
                if !router.builder.contains(name, on: current) {
                    router.builder.toggle(name, on: current)
                }
            }
        }
    }

    private func strip(@ViewBuilder _ content: () -> some View) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                content()
            }
            .padding(.horizontal, 16)
        }
    }

    private func row(_ exercise: Exercise, builder: PlanBuilder) -> some View {
        let checked = builder.contains(exercise.name, on: current)
        return Button {
            builder.toggle(exercise.name, on: current)
        } label: {
            HStack(spacing: 12) {
                if let url = exercise.imageURLs.first {
                    Photo(url: url)
                        .frame(width: 56, height: 56)
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                }
                VStack(alignment: .leading) {
                    Text(exercise.name)
                    Text(Catalog.label(exercise.bodyPart))
                        .font(.caption)
                        .foregroundStyle(Palette.textSecondary)
                }
                Spacer()
                Image(systemName: checked ? "checkmark.circle.fill" : "circle")
                    .foregroundStyle(checked ? Palette.primary : Palette.textSecondary)
                    .font(.title3)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(checked ? .isSelected : [])
    }
}

private struct AddExerciseView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let added: (String) -> Void

    @State private var name = ""
    @State private var part = Catalog.bodyParts[0]
    @State private var customPart = ""
    @State private var message = ""
    @State private var saving = false

    var body: some View {
        NavigationStack {
            Form {
                TextField("Exercise name", text: $name)
                Picker("Body part", selection: $part) {
                    ForEach(Catalog.bodyParts, id: \.self) { Text(Catalog.label($0)).tag($0) }
                    Text("Add a body part…").tag("")
                }
                if part.isEmpty {
                    TextField("Body part", text: $customPart)
                }
                Note(text: message)
            }
            .navigationTitle("Add your own exercise")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save", action: save)
                        .disabled(saving)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    private func save() {
        let typed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let body = (part.isEmpty ? customPart : part).trimmingCharacters(in: .whitespaces).lowercased()
        if typed.isEmpty {
            message = "Enter an exercise name."
        } else if Catalog.planChoices(model.data, in: model.library)
            .contains(where: { $0.name.lowercased() == typed.lowercased() }) {
            message = "That exercise is already in the list."
        } else if body.isEmpty {
            message = "Enter a body part."
        } else {
            saving = true
            Task {
                let library = model.library
                let problem = await model.change {
                    try $0.createExercise(name: typed, bodyPart: body, in: library)
                }
                saving = false
                if let problem {
                    message = problem
                } else {
                    added(typed)
                    dismiss()
                }
            }
        }
    }
}

struct ReviewView: View {
    @Environment(AppModel.self) private var model
    @Environment(Router.self) private var router
    let replaces: Bool
    @State private var message = ""
    @State private var saving = false

    init(replaces: Bool) {
        self.replaces = replaces
    }

    var body: some View {
        let builder = router.builder
        let draft = builder.draft
        List {
            Section {
                Text(draft.name.isEmpty ? "My plan" : draft.name)
                    .font(.title2.bold())
                if !draft.description.isEmpty {
                    Text(draft.description).foregroundStyle(Palette.textSecondary)
                }
                if replaces {
                    Text("Saving replaces your current weekly schedule.")
                        .foregroundStyle(Palette.warning)
                }
            }
            ForEach(builder.days.sorted(), id: \.self) { day in
                Section(Day.names[day]) {
                    if draft.days[day].isEmpty {
                        Text("REST").foregroundStyle(Palette.textSecondary)
                    }
                    ForEach(draft.days[day], id: \.self) { name in
                        HStack {
                            VStack(alignment: .leading) {
                                Text(name)
                                if let summary = draft.target(day: day, exercise: name)?.summary, !summary.isEmpty {
                                    Text(summary)
                                        .font(.caption)
                                        .foregroundStyle(Palette.textSecondary)
                                }
                            }
                            Spacer()
                            Button("Remove") { builder.remove(name, on: day) }
                                .buttonStyle(.bordered)
                                .accessibilityLabel("Remove \(name) from \(Day.names[day])")
                        }
                    }
                }
            }
            Section {
                Note(text: message)
                PrimaryButton("Looks good", action: save)
                    .disabled(saving)
            }
        }
        .navigationTitle("Review")
    }

    private func save() {
        let draft = router.builder.draft
        if !draft.hasSelections {
            message = "Add at least one exercise."
            return
        }
        saving = true
        Task {
            let library = model.library
            let problem = await model.change { try $0.savePlanAddingNew(draft, in: library) }
            saving = false
            if let problem {
                message = problem
            } else {
                router.path = [.planSaved]
            }
        }
    }
}

struct PlanSavedView: View {
    @Environment(Router.self) private var router

    var body: some View {
        ContentUnavailableView {
            Label("Plan saved", systemImage: "checkmark.circle")
        } description: {
            Text("Your week is ready. You can record workouts from home.")
        } actions: {
            Button("Back to home") { router.path = [] }
                .buttonStyle(.borderedProminent)
        }
        .navigationBarBackButtonHidden()
    }
}
