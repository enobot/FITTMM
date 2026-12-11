import FittmmCore
import SwiftUI

struct LibraryView: View {
    @Environment(AppModel.self) private var model
    @State private var filter = LibraryFilter()

    var body: some View {
        let all = model.data.exercises(in: model.library)
        let visible = filter.apply(to: all)
        Page {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    Chip(title: "All", selected: filter.bodyPart.isEmpty) { filter.bodyPart = "" }
                    ForEach(Catalog.bodyParts, id: \.self) { part in
                        Chip(title: Catalog.label(part), selected: filter.bodyPart == part) { filter.bodyPart = part }
                    }
                }
            }
            HStack {
                Picker("Equipment", selection: $filter.equipment) {
                    Text("Any equipment").tag("")
                    ForEach(LibraryFilter.equipmentOptions(all), id: \.self) { Text(Catalog.label($0)).tag($0) }
                }
                Picker("Level", selection: $filter.level) {
                    Text("Any level").tag("")
                    ForEach(LibraryFilter.levels, id: \.self) { Text(Catalog.label($0)).tag($0) }
                }
            }
            if filter != LibraryFilter() {
                Button("Clear filters") { filter = LibraryFilter() }
            }
            Text(count(visible.count))
                .foregroundStyle(Palette.textSecondary)
                .accessibilityIdentifier("count")
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 150), spacing: 12, alignment: .top)], spacing: 12) {
                ForEach(visible) { exercise in
                    NavigationLink(value: exercise.id) {
                        cell(exercise)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .searchable(text: $filter.search, placement: .navigationBarDrawer(displayMode: .always),
                    prompt: "Search exercises")
        .navigationTitle("Exercises")
        .navigationDestination(for: Int.self) { id in
            ExerciseDetailView(id: id)
        }
    }

    private func count(_ number: Int) -> String {
        if number == 0 {
            return "Nothing matches. Try a shorter search or fewer filters."
        }
        return number == 1 ? "1 exercise" : "\(number) exercises with photos and how-to videos"
    }

    private func cell(_ exercise: Exercise) -> some View {
        let tags = [Catalog.label(exercise.bodyPart), Catalog.label(exercise.equipment)]
            .filter { !$0.isEmpty } + (exercise.isCustom ? ["Yours"] : [])
        return VStack(alignment: .leading, spacing: 4) {
            Color.clear
                .aspectRatio(4 / 3, contentMode: .fit)
                .overlay { Photo(url: exercise.imageURLs.first) }
                .clipShape(RoundedRectangle(cornerRadius: 10))
            Text(exercise.name)
                .font(.subheadline.bold())
                .multilineTextAlignment(.leading)
                // Wraps to more lines instead of being cut off at large text sizes
                .fixedSize(horizontal: false, vertical: true)
            Text(tags.joined(separator: ", "))
                .font(.caption)
                .foregroundStyle(Palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }
}

struct ExerciseDetailView: View {
    @Environment(AppModel.self) private var model
    let id: Int

    var body: some View {
        Page {
            if let exercise = model.data.exercise(id: id, in: model.library) {
                content(exercise)
            } else {
                Text("That exercise doesn't exist.")
            }
        }
        .navigationTitle("Exercise")
        .navigationBarTitleDisplayMode(.inline)
    }

    @ViewBuilder
    private func content(_ exercise: Exercise) -> some View {
        Text(exercise.name)
            .font(.title.bold())
            .fontWidth(.condensed)
            .accessibilityAddTraits(.isHeader)
        Text([exercise.bodyPart, exercise.equipment, exercise.level, exercise.category]
            .compactMap { $0 }
            .filter { !$0.isEmpty }
            .map { Catalog.label($0) }
            .joined(separator: ", "))
            .foregroundStyle(Palette.textSecondary)
        HStack(spacing: 8) {
            ForEach(Array(exercise.imageURLs.prefix(2).enumerated()), id: \.offset) { index, url in
                Color.clear
                    .aspectRatio(4 / 3, contentMode: .fit)
                    .overlay { Photo(url: url) }
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                    .accessibilityElement()
                    .accessibilityLabel(index == 0 ? "Starting position" : "Finishing position")
            }
        }
        Card(title: "Watch how it's done") {
            Text("How-to videos for this exercise open in YouTube.")
            Link("Search YouTube for this exercise", destination: exercise.videoSearchURL)
                .frame(minHeight: 44)
        }
        if !exercise.instructions.isEmpty {
            // The steps really are a sequence, so they're numbered; pointers aren't
            Card(title: "Step by step") {
                ForEach(Array(exercise.instructions.enumerated()), id: \.offset) { index, step in
                    Text("\(index + 1). \(step)")
                }
            }
        }
        if !exercise.tips.isEmpty {
            Card(title: "Form pointers") {
                ForEach(exercise.tips, id: \.self) { Text("• \($0)") }
            }
        }
        if !exercise.primaryMuscles.isEmpty || !exercise.secondaryMuscles.isEmpty {
            Card(title: "Muscles worked") {
                if !exercise.primaryMuscles.isEmpty {
                    Text("Main: \(exercise.primaryMuscles.map { Catalog.label($0) }.joined(separator: ", "))")
                }
                if !exercise.secondaryMuscles.isEmpty {
                    Text("Also: \(exercise.secondaryMuscles.map { Catalog.label($0) }.joined(separator: ", "))")
                }
            }
        }
        if !exercise.isCustom {
            Text("Photos and instructions from free-exercise-db, released into the public domain.")
                .font(.footnote)
                .foregroundStyle(Palette.textSecondary)
        }
    }
}
