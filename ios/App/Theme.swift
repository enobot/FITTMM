import FittmmCore
import SwiftUI
import UIKit

extension UIColor {
    convenience init(hex: UInt32) {
        self.init(red: CGFloat((hex >> 16) & 0xFF) / 255, green: CGFloat((hex >> 8) & 0xFF) / 255,
                  blue: CGFloat(hex & 0xFF) / 255, alpha: 1)
    }
}

extension Color {
    init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { UIColor(hex: $0.userInterfaceStyle == .dark ? dark : light) })
    }

    init(hex: UInt32) {
        self.init(uiColor: UIColor(hex: hex))
    }
}

/// The same colors as Android's values and values-night.
enum Palette {
    static let primary = Color(light: 0x1F4FBF, dark: 0x6F95FF)
    static let onPrimary = Color(light: 0xFFFFFF, dark: 0x0E1620)
    static let accent = Color(hex: 0xF2B705)
    static let background = Color(light: 0xE8EBED, dark: 0x161C22)
    static let surface = Color(light: 0xF8F9FA, dark: 0x212A33)
    static let surfaceSelected = Color(light: 0xDCE4F7, dark: 0x2A3A5C)
    static let text = Color(light: 0x18212B, dark: 0xE9EDF1)
    static let textSecondary = Color(light: 0x4A5562, dark: 0xB4BEC8)
    static let error = Color(light: 0xB3261E, dark: 0xFF8A80)
    static let good = Color(light: 0x1F7A46, dark: 0x5CCB8A)
    /// Amber that stays readable as text on the light background.
    static let warning = Color(light: 0x7A5C00, dark: 0xF2B705)
    static let series = [
        Color(light: 0x2A78D6, dark: 0x3987E5),
        Color(light: 0xEB6834, dark: 0xD95926),
        Color(light: 0x1BAF7A, dark: 0x199E70)
    ]
}

/// A titled block on a scrolling screen.
struct Card<Content: View>: View {
    var title: String?
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let title {
                Heading(title)
            }
            content
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .background(Palette.surface, in: RoundedRectangle(cornerRadius: 12))
    }
}

struct Heading: View {
    let text: String

    init(_ text: String) {
        self.text = text
    }

    var body: some View {
        Text(text)
            .font(.title3.bold())
            .fontWidth(.condensed)
            .accessibilityAddTraits(.isHeader)
    }
}

/// An error or confirmation under a form.
struct Note: View {
    let text: String
    var ok = false

    var body: some View {
        if !text.isEmpty {
            Text(text)
                .font(.callout)
                .foregroundStyle(ok ? Palette.good : Palette.error)
                .accessibilityIdentifier("note")
        }
    }
}

/// A scrolling page on the app's background.
struct Page<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                content
            }
            .padding(16)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(Palette.background)
        .foregroundStyle(Palette.text)
    }
}

struct PrimaryButton: View {
    let title: String
    let action: () -> Void

    init(_ title: String, action: @escaping () -> Void) {
        self.title = title
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            Text(title)
                .fontWeight(.semibold)
                .foregroundStyle(Palette.onPrimary)
                .frame(maxWidth: .infinity, minHeight: 32)
        }
        .buttonStyle(.borderedProminent)
    }
}

/// A selectable pill, used for days and filters.
struct Chip: View {
    let title: String
    let selected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .foregroundStyle(selected ? Palette.onPrimary : Palette.text)
                .padding(.horizontal, 14)
                .frame(minHeight: 44)
                .background(selected ? Palette.primary : Palette.surface, in: Capsule())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

/// An exercise photo from the CDN, with a plain placeholder while loading or offline.
struct Photo: View {
    let url: URL?

    var body: some View {
        AsyncImage(url: url) { phase in
            if let image = phase.image {
                image.resizable().scaledToFill()
            } else {
                ZStack {
                    Palette.surfaceSelected
                    Image(systemName: "dumbbell")
                        .foregroundStyle(Palette.textSecondary)
                }
            }
        }
        .accessibilityHidden(true)
    }
}

extension Date {
    /// A day number as a date for display. Formatted in UTC, so the day never shifts.
    init(day: Int) {
        self.init(timeIntervalSince1970: Double(day) * 86_400 + 43_200)
    }
}

private func formatter(_ format: String) -> DateFormatter {
    let formatter = DateFormatter()
    formatter.locale = Locale(identifier: "en_US_POSIX")
    formatter.timeZone = TimeZone(identifier: "UTC")
    formatter.dateFormat = format
    return formatter
}

/// "Dec 10" and friends from a day number.
func dayText(_ day: Int, _ format: String = "MMM d") -> String {
    formatter(format).string(from: Date(day: day))
}

func shortDay(_ iso: String) -> String {
    Day.number(iso).map { dayText($0) } ?? iso
}
