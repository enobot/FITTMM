import FittmmCore
import SwiftUI
import UIKit

struct SettingsView: View {
    @Environment(AppModel.self) private var model
    @AppStorage("theme") private var theme = "system"
    @State private var form = ProfileForm()
    @State private var profileNote = (text: "", ok: false)
    @State private var logWeight = ""
    @State private var logDate = Date()
    @State private var weightNote = (text: "", ok: false)
    @State private var wiping = false
    @State private var erasing = false
    @State private var saving = false

    private var metric: Bool {
        model.metric
    }

    var body: some View {
        Form {
            summary
            Section("Profile") {
                ProfileFields(form: $form)
                Note(text: profileNote.text, ok: profileNote.ok)
                Button("Save changes", action: saveProfile)
                    .disabled(saving)
            }
            bodyWeight
            Section("Appearance") {
                Picker("Theme", selection: $theme) {
                    Text("System").tag("system")
                    Text("Light").tag("light")
                    Text("Dark").tag("dark")
                }
            }
            Section {
                Button("Remove all data", role: .destructive) { wiping = true }
                Button("Remove everything", role: .destructive) { erasing = true }
            } header: {
                Text("Your data")
            } footer: {
                Text("Everything you save stays on this phone. It isn't backed up or sent to a server, so deleting the app erases it. Remove all data deletes your plan, logged workouts, custom exercises and weight history, and keeps your name and units.")
            }
        }
        .navigationTitle("Settings")
        .scrollDismissesKeyboard(.interactively)
        .onAppear { form = ProfileForm(model.data.profile) }
        .alert("Remove all data?", isPresented: $wiping) {
            Button("Cancel", role: .cancel) {}
            Button("Remove all data", role: .destructive, action: wipe)
        } message: {
            Text("This can't be undone. Your plan, workout history, custom exercises and weigh-ins will be deleted.")
        }
        .alert("Remove everything?", isPresented: $erasing) {
            Button("Cancel", role: .cancel) {}
            Button("Remove everything", role: .destructive) { Task { await model.removeEverything() } }
        } message: {
            Text("This can't be undone. Your profile, plan, workout history, custom exercises and weigh-ins will be erased from this phone.")
        }
    }

    private var summary: some View {
        let profile = model.data.profile
        let age = AppData.age(birthday: profile.dateOfBirth, today: model.today)
        let bmi = model.data.bmi
        return Section {
            LabeledContent("Age", value: age.map(String.init) ?? "—")
            LabeledContent("Height", value: Units.heightText(profile.height, metric: metric))
            LabeledContent("BMI", value: bmi.map { "\(WeightUnits.format($0)), \(AppData.bmiCategory($0))" } ?? "—")
        } footer: {
            Text("BMI is weight relative to height. It doesn't account for muscle, so lifters often read high.")
        }
    }

    private var bodyWeight: some View {
        let entries = model.data.weightsNewestFirst
        return Section("Body weight") {
            LabeledContent("Current", value: Units.weightText(model.data.profile.weight, metric: metric))
            LabeledContent("Previous", value: Units.weightText(model.data.previousWeight, metric: metric))
            LabeledContent("Goal", value: Units.weightText(model.data.profile.goalWeight, metric: metric))
            TextField("Weight (\(Units.weightUnit(metric: metric)))", text: $logWeight)
                .keyboardType(.decimalPad)
                .accessibilityIdentifier("logWeight")
            DatePicker("Date", selection: $logDate, in: ...Date(), displayedComponents: .date)
            Button("Log weight", action: log)
                .disabled(saving)
            Note(text: weightNote.text, ok: weightNote.ok)
            if entries.isEmpty {
                Text("No weigh-ins yet. Log one above to start your history.")
                    .foregroundStyle(Palette.textSecondary)
            }
            ForEach(entries) { entry in
                HStack {
                    Text(entry.recordedOn)
                    Spacer()
                    Text(Units.weightText(entry.weight, metric: metric))
                    Button(role: .destructive) {
                        delete(entry)
                    } label: {
                        Image(systemName: "trash")
                            .frame(minWidth: 44, minHeight: 44)
                    }
                    .buttonStyle(.borderless)
                    .accessibilityLabel("Delete \(entry.recordedOn) weigh-in")
                }
            }
        }
    }

    private func saveProfile() {
        if form.fname.trimmingCharacters(in: .whitespaces).isEmpty {
            profileNote = ("Enter your first name.", false)
            return
        }
        // The number pad has no return key, and it covers the tab bar until it's closed
        hideKeyboard()
        saving = true
        Task {
            let today = model.today
            let entered = form
            let problem = await model.change { data in
                try data.updateProfile(entered.change(currentWeight: data.profile.weight), today: today)
            }
            if problem == nil {
                form = ProfileForm(model.data.profile)
            }
            profileNote = (problem ?? "Profile saved.", problem == nil)
            saving = false
        }
    }

    private func log() {
        guard let typed = WeightUnits.parse(logWeight),
              (20...1000).contains(Units.toPounds(typed, metric: metric)) else {
            weightNote = ("Enter your weight in \(Units.weightUnit(metric: metric)).", false)
            return
        }
        let pounds = Units.toPounds(typed, metric: metric)
        let date = Day.iso(Day.today(logDate))
        let shown = Units.weightText(pounds, metric: metric)
        hideKeyboard()
        saving = true
        Task {
            let today = model.today
            let problem = await model.change { try $0.addWeight(pounds, on: date, today: today) }
            if problem == nil {
                logWeight = ""
                form = ProfileForm(model.data.profile)
            }
            weightNote = (problem ?? "Logged \(shown) for \(date).", problem == nil)
            saving = false
        }
    }

    private func hideKeyboard() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    }

    private func delete(_ entry: WeightEntry) {
        Task {
            let problem = await model.change { try $0.deleteWeight(id: entry.id) }
            if let problem {
                weightNote = (problem, false)
            } else {
                form = ProfileForm(model.data.profile)
            }
        }
    }

    private func wipe() {
        Task {
            let problem = await model.change { $0.wipeTrainingData() }
            form = ProfileForm(model.data.profile)
            profileNote = (problem ?? "", false)
            weightNote = ("", false)
        }
    }
}
