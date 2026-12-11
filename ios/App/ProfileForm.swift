import FittmmCore
import SwiftUI

private let genders = [("", "Not set"), ("female", "Female"), ("male", "Male"), ("non-binary", "Non-binary"),
                       ("prefer not to say", "Prefer not to say")]

/// What is typed into the profile fields, shared by Welcome and Settings.
struct ProfileForm {
    var fname = ""
    var lname = ""
    var hasBirthday = false
    var birthday = Calendar.current.date(byAdding: .year, value: -20, to: Date())!
    var gender = ""
    var metric = false
    var heightMain = ""
    var heightInches = ""
    var weight = ""
    var goal = ""
    /// The weight as first shown, so saving only logs a weigh-in when it was edited.
    private var shownWeight = ""

    init() {}

    init(_ profile: Profile) {
        fname = profile.fname
        lname = profile.lname
        gender = profile.gender?.lowercased() ?? ""
        if let day = Day.number(profile.dateOfBirth) {
            hasBirthday = true
            birthday = ProfileForm.local(day)
        }
        metric = profile.unitSystem == .metric
        fill(height: profile.height, weight: profile.weight, goal: profile.goalWeight)
    }

    private static func local(_ day: Int) -> Date {
        let parts = Day.iso(day).split(separator: "-").compactMap { Int($0) }
        return Calendar(identifier: .gregorian)
            .date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2], hour: 12))!
    }

    private mutating func fill(height: Double?, weight lb: Double?, goal goalLb: Double?) {
        heightMain = ""
        heightInches = ""
        if let height, height > 0, height < 1000 {
            if metric {
                heightMain = String(Units.centimeters(fromInches: height))
            } else {
                let total = Int(height.rounded())
                heightMain = String(total / 12)
                heightInches = String(total % 12)
            }
        }
        weight = Units.weightValue(lb, metric: metric).map { WeightUnits.format($0) } ?? ""
        goal = Units.weightValue(goalLb, metric: metric).map { WeightUnits.format($0) } ?? ""
        shownWeight = weight
    }

    private var typedHeight: Double? {
        if metric {
            return WeightUnits.parse(heightMain).map { Units.inches(fromCentimeters: $0) }
        }
        let feet = WeightUnits.parse(heightMain)
        let inches = WeightUnits.parse(heightInches)
        if feet == nil && inches == nil {
            return nil
        }
        return (feet ?? 0) * 12 + (inches ?? 0)
    }

    private func pounds(_ text: String) -> Double? {
        WeightUnits.parse(text).map { Units.toPounds($0, metric: metric) }
    }

    /// Converts what's typed so far into the other unit system.
    mutating func switchUnits(toMetric: Bool) {
        if toMetric == metric {
            return
        }
        let edited = weight != shownWeight
        let (height, weightNow, goalNow) = (typedHeight, pounds(weight), pounds(goal))
        metric = toMetric
        fill(height: height, weight: weightNow, goal: goalNow)
        if edited {
            shownWeight = ""
        }
    }

    /// The change to save, or a message with the same wording as Android.
    func change(currentWeight: Double?) throws -> ProfileChange {
        // Text that isn't a number would otherwise be dropped without a word
        for text in [heightMain, heightInches, weight, goal]
        where !text.trimmingCharacters(in: .whitespaces).isEmpty && WeightUnits.parse(text) == nil {
            throw RuleError("Enter numbers only for height and weight.")
        }
        let height = typedHeight
        if let height, !(20...108).contains(height) {
            throw RuleError("Height looks off. Check the numbers and units.")
        }
        let weightNow = pounds(weight)
        let goalNow = pounds(goal)
        if [weightNow, goalNow].compactMap({ $0 }).contains(where: { !(20...1000).contains($0) }) {
            throw RuleError("Weight looks off. Check the numbers and units.")
        }
        var out = ProfileChange(fname: fname, lname: lname, gender: .some(gender.isEmpty ? nil : gender),
                                goalWeight: .some(goalNow), unitSystem: metric ? .metric : .imperial)
        if hasBirthday {
            let parts = Calendar(identifier: .gregorian).dateComponents([.year, .month, .day], from: birthday)
            out.dateOfBirth = .some(String(format: "%04d-%02d-%02d", parts.year!, parts.month!, parts.day!))
        }
        if let height {
            out.height = .some(height)
        }
        if let weightNow, weight != shownWeight || (currentWeight ?? 0) <= 0 {
            out.weight = weightNow
        }
        return out
    }
}

struct ProfileFields: View {
    @Binding var form: ProfileForm

    var body: some View {
        TextField("First name", text: $form.fname)
            .textContentType(.givenName)
        TextField("Last name", text: $form.lname)
            .textContentType(.familyName)
        Toggle("Add my birthday", isOn: $form.hasBirthday)
        if form.hasBirthday {
            DatePicker("Birthday", selection: $form.birthday, in: ...Date(), displayedComponents: .date)
        }
        Picker("Gender", selection: $form.gender) {
            ForEach(genders, id: \.0) { Text($0.1).tag($0.0) }
        }
        Picker("Units", selection: Binding(get: { form.metric }, set: { form.switchUnits(toMetric: $0) })) {
            Text("lb, ft/in").tag(false)
            Text("kg, cm").tag(true)
        }
        .pickerStyle(.segmented)
        if form.metric {
            number("Height (cm)", $form.heightMain)
        } else {
            number("Height: feet", $form.heightMain)
            number("Height: inches", $form.heightInches)
        }
        number("Current weight (\(Units.weightUnit(metric: form.metric)))", $form.weight)
        number("Goal weight (\(Units.weightUnit(metric: form.metric)), optional)", $form.goal)
    }

    private func number(_ label: String, _ text: Binding<String>) -> some View {
        TextField(label, text: text)
            .keyboardType(.decimalPad)
            .accessibilityIdentifier(label)
    }
}

struct WelcomeView: View {
    @Environment(AppModel.self) private var model
    @AppStorage("welcomed") private var welcomed = false
    @State private var form = ProfileForm()
    @State private var message = ""
    @State private var saving = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Text("Plan your week, log every set, and watch your volume climb.")
                    Text("A few numbers let FITTMM show your BMI and track your weight. You can skip this and come back anytime. Everything stays on this phone.")
                        .foregroundStyle(Palette.textSecondary)
                }
                Section("Profile") {
                    ProfileFields(form: $form)
                }
                Section {
                    Note(text: message)
                    PrimaryButton("Save and continue", action: save)
                        .disabled(saving)
                }
            }
            .navigationTitle("FITTMM")
            // In the bar, so it can be seen without scrolling past the form
            .toolbar {
                Button("Skip for now") { welcomed = true }
            }
        }
    }

    private func save() {
        saving = true
        Task {
            let today = model.today
            let entered = form
            message = await model.change { data in
                try data.updateProfile(entered.change(currentWeight: data.profile.weight), today: today)
            } ?? ""
            saving = false
            if message.isEmpty {
                welcomed = true
            }
        }
    }
}
