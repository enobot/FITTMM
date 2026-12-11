import Foundation

public enum WeightUnits {
    private static let poundsPerKilo = 2.2046226218

    public static func kilos(fromPounds pounds: Double) -> Double {
        pounds / poundsPerKilo
    }

    public static func pounds(fromKilos kilos: Double) -> Double {
        kilos * poundsPerKilo
    }

    /// One decimal place, or none when it is a whole number.
    public static func format(_ value: Double) -> String {
        let rounded = (value * 10).rounded() / 10
        if abs(rounded - rounded.rounded()) < 0.001, abs(rounded) < 1e15 {
            return String(Int(rounded.rounded()))
        }
        return String(rounded)
    }

    /// Reads a typed number, accepting a comma as the decimal point.
    public static func parse(_ text: String) -> Double? {
        guard let value = Double(text.trimmed.replacingOccurrences(of: ",", with: ".")), value.isFinite else {
            return nil
        }
        return value
    }
}

/// The BMI tool, which takes metric inputs.
public enum BMICalculator {
    public static func calculate(weightKg: Double, heightMeters: Double) throws -> Double {
        if !(weightKg > 0) {
            throw RuleError("Weight must be greater than 0.")
        }
        if !(heightMeters > 0) {
            throw RuleError("Height must be greater than 0.")
        }
        return (weightKg / (heightMeters * heightMeters) * 100).rounded() / 100
    }

    public static func category(_ bmi: Double) -> String {
        switch bmi {
        case ..<18.5: return "Underweight"
        case ..<25: return "Normal"
        case ..<30: return "Overweight"
        default: return "Obese"
        }
    }
}

/// Plate math from the web plate calculator. The width budget matches the drawn bar.
public enum PlateMath {
    public static let pounds: [Double] = [45, 35, 25, 10, 5, 2.5]
    public static let kilos: [Double] = [25, 20, 15, 10, 5, 2.5]
    public static let overflowMessage = "Wow our barbell cannot keep up with your plates... you're so strong!"
    private static let sideBudget = 140

    public struct Look: Equatable, Sendable {
        public let width: Int
        public let height: Int
        public let hex: UInt32
        /// Needs dark text on it.
        public let light: Bool
    }

    public static func bar(pounds: Bool) -> Double {
        pounds ? 45 : 20
    }

    public static func total(_ plates: [Double], pounds: Bool) -> Double {
        bar(pounds: pounds) + plates.reduce(0, +) * 2
    }

    public static func look(_ weight: Double, pounds: Bool) -> Look {
        if pounds {
            switch weight {
            case 45: return Look(width: 23, height: 66, hex: 0x1565C0, light: false)
            case 35: return Look(width: 20, height: 56, hex: 0xF9A825, light: true)
            case 25: return Look(width: 17, height: 48, hex: 0x2E7D32, light: false)
            case 10: return Look(width: 14, height: 40, hex: 0xFFFFFF, light: true)
            case 5: return Look(width: 11, height: 32, hex: 0x6A1B9A, light: false)
            default: return Look(width: 9, height: 26, hex: 0x888888, light: false)
            }
        }
        switch weight {
        case 25: return Look(width: 20, height: 58, hex: 0xC62828, light: false)
        case 20: return Look(width: 18, height: 50, hex: 0x1565C0, light: false)
        case 15: return Look(width: 16, height: 44, hex: 0xF9A825, light: false)
        case 10: return Look(width: 14, height: 40, hex: 0x2E7D32, light: false)
        case 5: return Look(width: 11, height: 32, hex: 0xFFFFFF, light: true)
        default: return Look(width: 9, height: 26, hex: 0xE0E0E0, light: true)
        }
    }

    /// The plates that fit on one side of the drawn bar, heaviest first.
    public static func visible(_ plates: [Double], pounds: Bool) -> [Double] {
        var shown: [Double] = []
        var used = 0
        for weight in plates.sorted(by: >) {
            let width = look(weight, pounds: pounds).width
            if used + width > sideBudget {
                break
            }
            shown.append(weight)
            used += width
        }
        return shown
    }

    public static func overflows(_ plates: [Double], pounds: Bool) -> Bool {
        visible(plates, pounds: pounds).count < plates.count
    }
}
