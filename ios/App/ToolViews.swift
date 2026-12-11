import FittmmCore
import SwiftUI

struct BMIView: View {
    @State private var weight = ""
    @State private var height = ""
    @State private var result = ""

    var body: some View {
        Form {
            Section {
                Text("Weight in kilograms and height in meters.")
                TextField("Weight (kg)", text: $weight)
                    .keyboardType(.decimalPad)
                TextField("Height (meters)", text: $height)
                    .keyboardType(.decimalPad)
            }
            Section {
                PrimaryButton("Calculate", action: calculate)
                if !result.isEmpty {
                    Text(result).accessibilityIdentifier("bmiResult")
                }
            }
        }
        .navigationTitle("BMI")
    }

    private func calculate() {
        guard let kilos = WeightUnits.parse(weight), let meters = WeightUnits.parse(height) else {
            result = "Enter weight in kilograms and height in meters."
            return
        }
        do {
            let bmi = try BMICalculator.calculate(weightKg: kilos, heightMeters: meters)
            result = "Your BMI: \(bmi)\n\(BMICalculator.category(bmi))"
        } catch {
            result = error.localizedDescription
        }
    }
}

struct PlateView: View {
    @State private var pounds = true
    @State private var plates: [Double] = []

    private var unit: String {
        pounds ? "lb" : "kg"
    }

    var body: some View {
        Page {
            Picker("Unit", selection: $pounds) {
                Text("lb").tag(true)
                Text("kg").tag(false)
            }
            .pickerStyle(.segmented)
            .onChange(of: pounds) { plates = [] }
            bar
            Card {
                Text("Per side: \(WeightUnits.format(plates.reduce(0, +))) \(unit)")
                Text("Total: \(WeightUnits.format(PlateMath.total(plates, pounds: pounds))) \(unit)")
                    .font(.title2.bold())
                    .accessibilityIdentifier("plateTotal")
                if PlateMath.overflows(plates, pounds: pounds) {
                    Text(PlateMath.overflowMessage).foregroundStyle(Palette.warning)
                }
            }
            ForEach(pounds ? PlateMath.pounds : PlateMath.kilos, id: \.self) { weight in
                row(weight)
            }
            Button("Remove all") { plates = [] }
                .frame(minHeight: 44)
        }
        .navigationTitle("Plate calculator")
        .navigationBarTitleDisplayMode(.inline)
    }

    private var bar: some View {
        let shown = PlateMath.visible(plates, pounds: pounds)
        return HStack(spacing: 2) {
            ForEach(Array(shown.reversed().enumerated()), id: \.offset) { _, weight in
                plate(weight)
            }
            Rectangle()
                .fill(Palette.textSecondary)
                .frame(width: 56, height: 12)
            ForEach(Array(shown.enumerated()), id: \.offset) { _, weight in
                plate(weight)
            }
        }
        // The drawn bar is wider than a small phone when it's full, so it shrinks to fit
        .minimumScaleFactor(0.5)
        .frame(maxWidth: .infinity, minHeight: 80)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Barbell with \(shown.count) plates on each side")
    }

    private func plate(_ weight: Double) -> some View {
        let look = PlateMath.look(weight, pounds: pounds)
        return Text(WeightUnits.format(weight))
            .font(.system(size: 9))
            .lineLimit(1)
            .foregroundStyle(look.light ? Color.black : .white)
            .frame(maxWidth: CGFloat(max(look.width, 16)), minHeight: CGFloat(look.height),
                   maxHeight: CGFloat(look.height))
            .background(Color(hex: look.hex), in: RoundedRectangle(cornerRadius: 4))
            .overlay {
                if look.light {
                    RoundedRectangle(cornerRadius: 4).stroke(.gray)
                }
            }
    }

    private func row(_ weight: Double) -> some View {
        let name = "\(WeightUnits.format(weight)) \(unit)"
        return HStack {
            Text(name)
                .frame(width: 84, alignment: .leading)
            Spacer()
            Button {
                if let index = plates.firstIndex(of: weight) {
                    plates.remove(at: index)
                }
            } label: {
                Image(systemName: "minus").frame(width: 32, height: 32)
            }
            .buttonStyle(.bordered)
            .accessibilityLabel("Remove a \(name) plate")
            Text("\(plates.filter { $0 == weight }.count)")
                .frame(width: 32)
                .monospacedDigit()
            Button {
                plates.append(weight)
                plates.sort(by: >)
            } label: {
                Image(systemName: "plus").frame(width: 32, height: 32)
            }
            .buttonStyle(.bordered)
            .accessibilityLabel("Add a \(name) plate")
        }
    }
}
