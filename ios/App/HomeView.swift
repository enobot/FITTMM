import Charts
import FittmmCore
import Observation
import SwiftUI

enum Route: Hashable {
    case planDays
    case planExercises
    case review(replaces: Bool)
    case planSaved
    case recommend
    case record(day: String)
    case history
    case bmi
    case plates
}

/// The screens pushed over Home, and the plan being built across them.
@MainActor
@Observable
final class Router {
    var path: [Route] = []
    var builder = PlanBuilder()
}

struct HomeView: View {
    @Environment(AppModel.self) private var model
    @State private var router = Router()
    @State private var selectedDay = Day.weekday(Day.today())

    var body: some View {
        NavigationStack(path: $router.path) {
            Page {
                header
                PrimaryButton("Create a plan") {
                    router.builder = PlanBuilder()
                    router.path.append(.planDays)
                }
                Button {
                    router.path.append(.recommend)
                } label: {
                    Text("Recommend a workout")
                        .frame(maxWidth: .infinity, minHeight: 32)
                }
                .buttonStyle(.bordered)
                volumeCard
                todayCard
                week
                shortcuts
                ProgressCard()
                BodyCard()
            }
            .navigationTitle("FITTMM")
            .navigationDestination(for: Route.self) { route in
                destination(route)
            }
        }
        .environment(router)
    }

    @ViewBuilder
    private func destination(_ route: Route) -> some View {
        switch route {
        case .planDays: PlanDaysView()
        case .planExercises: PlanExercisesView()
        case .review(let replaces): ReviewView(replaces: replaces)
        case .planSaved: PlanSavedView()
        case .recommend: RecommendView()
        case .record(let day): RecordView(day: day)
        case .history: HistoryView()
        case .bmi: BMIView()
        case .plates: PlateView()
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(model.data.profile.fname.isEmpty ? "Hi" : "Hi, \(model.data.profile.fname)")
                .font(.largeTitle.bold())
                .fontWidth(.condensed)
            Text(dayText(model.today, "EEEE, MMMM d, yyyy"))
                .foregroundStyle(Palette.textSecondary)
        }
    }

    private var volumeCard: some View {
        let volume = model.data.volume(days: 14, today: model.today, in: model.library)
        let unit = Units.weightUnit(metric: model.metric)
        let change: String
        if volume.lastWeek > 0 {
            let percent = Int(((volume.thisWeek - volume.lastWeek) / volume.lastWeek * 100).rounded())
            change = "\(percent >= 0 ? "+" : "-")\(abs(percent))% vs last week (\(Units.volumeText(volume.lastWeek, metric: model.metric)) \(unit))"
        } else if volume.thisWeek > 0 {
            change = "First logged week. This is your baseline."
        } else {
            change = "Log a workout to start loading the bar."
        }
        return Card(title: "This week's volume") {
            Text("\(Units.volumeText(volume.thisWeek, metric: model.metric)) \(unit)")
                .font(.largeTitle.bold())
                .fontWidth(.condensed)
                .accessibilityIdentifier("weekVolume")
            Text(change)
                .foregroundStyle(Palette.textSecondary)
        }
        .accessibilityElement(children: .combine)
    }

    private var todayCard: some View {
        let dayName = Day.names[selectedDay]
        let date = DaySession.dayThisWeek(selectedDay, today: model.today)
        let plan = model.data.plan
        let planned = plan?.exercises(on: selectedDay).map(\.name) ?? []
        let rows = DaySession.rows(planned: planned, sessions: model.data.sessions, day: Day.iso(date))
        let anyLogged = rows.contains { $0.logged }
        let title = selectedDay == Day.weekday(model.today) ? "Today's session" : "\(dayName)'s session"
        return Card(title: title) {
            Text(dayText(date, "EEE, MMM d"))
                .font(.subheadline)
                .foregroundStyle(Palette.textSecondary)
            if rows.isEmpty {
                Text(plan?.rows.isEmpty == false ? "Rest day. Take a break!" : "No plan yet. Create one to get started.")
            }
            ForEach(rows, id: \.name) { row in
                sessionRow(row)
            }
            if anyLogged {
                Text("Day total \(Units.volumeText(DaySession.total(rows), metric: model.metric)) \(Units.weightUnit(metric: model.metric))")
                    .font(.headline)
                    .accessibilityIdentifier("dayTotal")
            }
            PrimaryButton(anyLogged ? "Add sets" : "Record this day") {
                router.path.append(.record(day: dayName))
            }
        }
    }

    private func sessionRow(_ row: DaySession.Row) -> some View {
        // "2 × 5 at 185 lb", or "3 × 10 reps" for bodyweight sets
        let lines = row.groups.map { group in
            group.weightLbs > 0
                ? "\(group.sets) × \(group.reps) at \(Units.weightText(group.weightLbs, metric: model.metric))"
                : "\(group.sets) × \(group.reps) reps"
        }
        return HStack(alignment: .top) {
            VStack(alignment: .leading) {
                Text(row.name).bold()
                ForEach(lines.isEmpty ? ["Not logged yet"] : lines, id: \.self) { line in
                    Text(line)
                        .font(.subheadline)
                        .foregroundStyle(Palette.textSecondary)
                }
            }
            Spacer()
            if row.logged {
                Text("\(Units.volumeText(row.volume, metric: model.metric)) \(Units.weightUnit(metric: model.metric))")
                    .bold()
            }
        }
        .accessibilityElement(children: .combine)
    }

    private var week: some View {
        let plan = model.data.plan
        let hasAny = plan?.rows.isEmpty == false
        return LazyVGrid(columns: [GridItem(.adaptive(minimum: 100), spacing: 8, alignment: .top)], spacing: 8) {
            ForEach(0..<7, id: \.self) { day in
                let names = plan?.exercises(on: day).map(\.name) ?? []
                let more = names.count > 4 ? ["+\(names.count - 4)"] : []
                let body = !hasAny ? "" : names.isEmpty ? "REST" : (names.prefix(4) + more).joined(separator: "\n")
                let title = String(Day.names[day].prefix(3)) + (day == Day.weekday(model.today) ? " •" : "")
                dayCard(title, body, selected: day == selectedDay) { selectedDay = day }
                    .accessibilityLabel("\(Day.names[day]). \(body)")
            }
            dayCard("Edit", "Workouts", selected: false) {
                router.builder = PlanBuilder(editing: model.data.plan)
                router.path.append(.planExercises)
            }
            .accessibilityLabel("Edit workouts")
        }
    }

    private func dayCard(_ title: String, _ text: String, selected: Bool,
                         action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 4) {
                Text(title).bold()
                Text(text)
                    .font(.caption)
                    .foregroundStyle(Palette.textSecondary)
                    .multilineTextAlignment(.leading)
            }
            .frame(maxWidth: .infinity, minHeight: 64, alignment: .topLeading)
            .padding(10)
            .background(selected ? Palette.surfaceSelected : Palette.surface,
                        in: RoundedRectangle(cornerRadius: 10))
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    private var shortcuts: some View {
        HStack {
            ForEach([("History", Route.history), ("BMI", .bmi), ("Plates", .plates)], id: \.0) { item in
                Button {
                    router.path.append(item.1)
                } label: {
                    Text(item.0)
                        .frame(maxWidth: .infinity, minHeight: 32)
                }
                .buttonStyle(.bordered)
            }
        }
    }
}

/// "My progress": a line per exercise for the three with the most volume in the range.
private struct ProgressCard: View {
    @Environment(AppModel.self) private var model
    @State private var days = 10
    @State private var picked: String?

    private struct Point: Identifiable {
        let name: String
        let day: String
        let volume: Double
        var id: String { "\(name)|\(day)" }
    }

    var body: some View {
        let chart = ProgressSeries.build(sessions: model.data.sessions, dayCount: days, today: model.today)
        let metric = model.metric
        let labels = chart.days.map { day in Day.number(day).map { dayText($0, "M/d") } ?? day }
        let points = chart.lines.flatMap { line in
            line.values.enumerated().map { index, pounds in
                Point(name: line.name, day: labels[index],
                      volume: metric ? WeightUnits.kilos(fromPounds: pounds) : pounds)
            }
        }
        let unit = Units.weightUnit(metric: metric)
        return Card(title: "My progress") {
            Picker("Range", selection: $days) {
                ForEach([10, 30, 90], id: \.self) { Text("\($0) days").tag($0) }
            }
            .pickerStyle(.segmented)
            if chart.lines.isEmpty {
                Text("No weighted sets in the last \(days) days yet.")
                    .foregroundStyle(Palette.textSecondary)
            } else {
                Chart(points) { point in
                    LineMark(x: .value("Day", point.day), y: .value("Volume", point.volume))
                        .foregroundStyle(by: .value("Exercise", point.name))
                    if point.day == picked {
                        PointMark(x: .value("Day", point.day), y: .value("Volume", point.volume))
                            .foregroundStyle(by: .value("Exercise", point.name))
                    }
                }
                .chartForegroundStyleScale(domain: chart.lines.map(\.name),
                                           range: Array(Palette.series.prefix(chart.lines.count)))
                .chartLegend(.hidden)
                .chartXSelection(value: $picked)
                .chartXAxis { AxisMarks(values: .automatic(desiredCount: 4)) }
                .frame(height: 180)
                ForEach(Array(chart.lines.enumerated()), id: \.element.name) { index, line in
                    HStack {
                        Circle()
                            .fill(Palette.series[index % Palette.series.count])
                            .frame(width: 10, height: 10)
                        Text("\(line.name), \(Units.volumeText(line.total, metric: metric)) \(unit)")
                            .font(.subheadline)
                    }
                }
                Text(detail(chart, labels) ?? "Tap or slide along the chart to see a day.")
                    .font(.footnote)
                    .foregroundStyle(Palette.textSecondary)
            }
        }
    }

    private func detail(_ chart: ProgressSeries.Chart, _ labels: [String]) -> String? {
        guard let picked, let index = labels.firstIndex(of: picked) else {
            return nil
        }
        let parts = chart.lines.map { "\($0.name) \(Units.volumeText($0.values[index], metric: model.metric))" }
        return "\(picked): \(parts.joined(separator: ", ")) \(Units.weightUnit(metric: model.metric))"
    }
}

/// The latest weight and its change, a trend line, a quick weigh-in, the goal and BMI.
private struct BodyCard: View {
    @Environment(AppModel.self) private var model
    @State private var typed = ""
    @State private var note = (text: "", ok: false)
    @State private var saving = false
    @FocusState private var typing: Bool

    var body: some View {
        let metric = model.metric
        let unit = Units.weightUnit(metric: metric)
        let current = model.data.profile.weight ?? 0
        let entries = model.data.weightsNewestFirst
        let recent = BodyTrend.recent(entries, count: 12)
        let goal = BodyTrend.goal(current: current, goal: model.data.profile.goalWeight,
                                  start: recent.first?.weight ?? current)
        return Card(title: "Body") {
            if current > 0 {
                Text(Units.weightText(current, metric: metric))
                    .font(.title.bold())
                    .accessibilityIdentifier("bodyWeight")
                if let change = change(current, entries) {
                    Text(change).foregroundStyle(Palette.textSecondary)
                }
            } else {
                Text("Log your weight to start a trend line.")
                    .foregroundStyle(Palette.textSecondary)
            }
            if recent.count >= 2 {
                trend(recent)
            }
            HStack {
                TextField("Today's weight (\(unit))", text: $typed)
                    .keyboardType(.decimalPad)
                    .textFieldStyle(.roundedBorder)
                    .focused($typing)
                    .accessibilityIdentifier("todayWeight")
                Button("Log", action: log)
                    .buttonStyle(.bordered)
                    .disabled(saving)
            }
            Note(text: note.text, ok: note.ok)
            if let goal {
                HStack {
                    Text("Goal \(Units.weightText(model.data.profile.goalWeight, metric: metric))")
                    Spacer()
                    Text(goal.reached ? "Reached" : "\(Units.weightText(goal.leftLbs, metric: metric)) to go")
                }
                ProgressView(value: goal.share)
                    .accessibilityLabel("Progress toward goal weight")
            } else if current > 0 {
                Text("Set a goal weight in Settings to track progress toward it.")
                    .font(.footnote)
                    .foregroundStyle(Palette.textSecondary)
            }
            if let bmi = model.data.bmi {
                Text("BMI \(WeightUnits.format(bmi)), \(AppData.bmiCategory(bmi).lowercased())")
            } else if model.data.profile.height == nil {
                Text("Add your height in Settings to see your BMI.")
                    .font(.footnote)
                    .foregroundStyle(Palette.textSecondary)
            }
        }
    }

    private func change(_ current: Double, _ entries: [WeightEntry]) -> String? {
        let metric = model.metric
        guard let previous = model.data.previousWeight,
              let now = Units.weightValue(current, metric: metric),
              let before = Units.weightValue(previous, metric: metric) else {
            return nil
        }
        let difference = now - before
        let amount = (abs(difference) * 10).rounded() / 10
        let since = entries.count > 1 ? " since \(shortDay(entries[1].recordedOn))" : ""
        if amount == 0 {
            return "No change\(since)"
        }
        return "\(difference > 0 ? "Up" : "Down") \(WeightUnits.format(amount)) \(Units.weightUnit(metric: metric))\(since)"
    }

    private func trend(_ recent: [WeightEntry]) -> some View {
        let values = recent.map { Units.weightValue($0.weight, metric: model.metric) ?? 0 }
        let summary = "Weight from \(shortDay(recent[0].recordedOn)) to \(shortDay(recent[recent.count - 1].recordedOn)): \(WeightUnits.format(values[0])) to \(WeightUnits.format(values[values.count - 1])) \(Units.weightUnit(metric: model.metric))"
        return Chart(Array(values.enumerated()), id: \.offset) { item in
            LineMark(x: .value("Weigh-in", item.offset), y: .value("Weight", item.element))
                .foregroundStyle(Palette.primary)
        }
        .chartYScale(domain: .automatic(includesZero: false))
        .chartXAxis(.hidden)
        .frame(height: 60)
        .accessibilityElement()
        .accessibilityLabel(summary)
    }

    private func log() {
        let metric = model.metric
        let pounds = WeightUnits.parse(typed).map { Units.toPounds($0, metric: metric) }
        guard let pounds, (20...1000).contains(pounds) else {
            note = ("Enter your weight in \(Units.weightUnit(metric: metric)).", false)
            return
        }
        // The button stays off until the save finishes, so a double tap can't log twice
        saving = true
        Task {
            let today = model.today
            let problem = await model.change { try $0.addWeight(pounds, today: today) }
            if problem == nil {
                typed = ""
                typing = false
            }
            note = (problem ?? "Logged \(Units.weightText(pounds, metric: metric)) for today.", problem == nil)
            saving = false
        }
    }
}
