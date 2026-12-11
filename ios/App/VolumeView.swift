import Charts
import FittmmCore
import SwiftUI

/// Totals, weekly and daily volume, body-part split and per-exercise bests.
struct VolumeView: View {
    @Environment(AppModel.self) private var model
    @State private var days = 30
    @State private var showTable = false

    private var metric: Bool {
        model.metric
    }

    private var unit: String {
        Units.weightUnit(metric: metric)
    }

    private func amount(_ pounds: Double) -> String {
        Units.volumeText(pounds, metric: metric)
    }

    var body: some View {
        let summary = model.data.volume(days: days, today: model.today, in: model.library)
        Page {
            Text("Volume is reps × weight, added up across every set. Bodyweight sets count toward sets and reps but add no weight.")
                .font(.footnote)
                .foregroundStyle(Palette.textSecondary)
            Picker("Range", selection: $days) {
                Text("7 days").tag(7)
                Text("30 days").tag(30)
                Text("90 days").tag(90)
                Text("1 year").tag(365)
            }
            .pickerStyle(.segmented)
            totals(summary)
            if summary.workouts == 0 {
                Text("No sets logged in this range yet. Record a workout to see your volume.")
            } else {
                VolumeBars(title: "Volume per week (\(unit))",
                           bars: summary.weekly.map { (shortDay($0.weekStart), $0.volume) }, prefix: "Week of ")
                VolumeBars(title: "Volume per day (\(unit))",
                           bars: summary.daily.map { (shortDay($0.date), $0.volume) }, prefix: "")
                weeks(summary)
                parts(summary)
                exercises(summary)
            }
        }
        .navigationTitle("Volume")
    }

    private func totals(_ summary: VolumeSummary) -> some View {
        var change = ""
        if summary.lastWeek > 0 {
            let percent = Int(((summary.thisWeek - summary.lastWeek) / summary.lastWeek * 100).rounded())
            change = ", \(percent >= 0 ? "up" : "down") \(abs(percent))% from last week"
        } else if summary.thisWeek > 0 {
            change = ", nothing logged last week"
        }
        return Card(title: "Total volume, last \(days == 365 ? "year" : "\(days) days") (\(unit))") {
            Text(amount(summary.totalVolume))
                .font(.largeTitle.bold())
                .fontWidth(.condensed)
                .accessibilityIdentifier("totalVolume")
            Text("This week \(amount(summary.thisWeek)) \(unit)\(change)")
            Text("\(summary.workouts) workouts, \(summary.sets) sets, \(summary.reps) reps")
                .accessibilityIdentifier("counts")
        }
    }

    private func weeks(_ summary: VolumeSummary) -> some View {
        VStack(alignment: .leading) {
            Button(showTable ? "Hide weekly numbers" : "Show weekly numbers as a table") { showTable.toggle() }
                .frame(minHeight: 44)
            if showTable {
                Card {
                    Grid(alignment: .leading, verticalSpacing: 8) {
                        GridRow {
                            Text("Week of")
                            Text("Workouts").gridColumnAlignment(.trailing)
                            Text("Volume (\(unit))").gridColumnAlignment(.trailing)
                        }
                        .font(.footnote.bold())
                        .foregroundStyle(Palette.textSecondary)
                        ForEach(summary.weekly, id: \.weekStart) { week in
                            GridRow {
                                Text(shortDay(week.weekStart)).frame(maxWidth: .infinity, alignment: .leading)
                                Text("\(week.workouts)")
                                Text(amount(week.volume))
                            }
                        }
                    }
                }
            }
        }
    }

    private func parts(_ summary: VolumeSummary) -> some View {
        let top = max(summary.byBodyPart.map(\.volume).max() ?? 1, 1)
        return Card(title: "By body part") {
            ForEach(summary.byBodyPart, id: \.bodyPart) { part in
                let name = part.bodyPart == "other" ? "Other or custom" : Catalog.label(part.bodyPart)
                Text("\(name): \(amount(part.volume)) \(unit), \(part.sets) \(part.sets == 1 ? "set" : "sets")")
                ProgressView(value: part.volume, total: top)
                    .accessibilityHidden(true)
            }
        }
    }

    private func exercises(_ summary: VolumeSummary) -> some View {
        Card(title: "By exercise") {
            ForEach(summary.byExercise, id: \.name) { stats in
                let best = stats.bestWeight > 0
                    ? "\(Units.weightText(stats.bestWeight, metric: metric)) × \(stats.bestSetReps)"
                    : "\(stats.bestSetReps) reps"
                let max = stats.estimatedOneRepMax > 0
                    ? ", est. 1RM \(Units.weightText(stats.estimatedOneRepMax, metric: metric))" : ""
                VStack(alignment: .leading) {
                    Text(stats.name).bold()
                    Text("\(stats.sets) sets, \(amount(stats.volume)) \(unit), best \(best)\(max)")
                        .font(.subheadline)
                }
                .accessibilityElement(children: .combine)
            }
        }
    }
}

private struct VolumeBars: View {
    @Environment(AppModel.self) private var model
    let title: String
    /// A date label and pounds.
    let bars: [(String, Double)]
    let prefix: String
    @State private var picked: String?

    var body: some View {
        let metric = model.metric
        Card(title: title) {
            Chart(bars, id: \.0) { bar in
                BarMark(x: .value("Date", bar.0),
                        y: .value("Volume", metric ? WeightUnits.kilos(fromPounds: bar.1) : bar.1))
                    .foregroundStyle(bar.0 == picked ? Palette.primary : Palette.primary.opacity(0.6))
                    .accessibilityLabel("\(prefix)\(bar.0)")
                    .accessibilityValue("\(Units.volumeText(bar.1, metric: metric)) \(Units.weightUnit(metric: metric))")
            }
            .chartXSelection(value: $picked)
            .chartXAxis { AxisMarks(values: .automatic(desiredCount: 4)) }
            .frame(height: 160)
            Text(bars.first { $0.0 == picked }
                .map { "\(prefix)\($0.0): \(Units.volumeText($0.1, metric: metric)) \(Units.weightUnit(metric: metric))" }
                ?? "Tap a bar to see its total.")
                .font(.footnote)
                .foregroundStyle(Palette.textSecondary)
        }
    }
}
