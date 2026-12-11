import Foundation

/// Calendar days as whole numbers since 1970-01-01, so week math never trips on time zones.
public enum Day {
    public static let names = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"]

    private static var utc: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        return calendar
    }

    /// "2026-10-27" to a day number, or nil if it isn't a real date.
    public static func number(_ iso: String?) -> Int? {
        guard let iso else {
            return nil
        }
        let parts = iso.prefix(10).split(separator: "-", omittingEmptySubsequences: false)
        guard iso.count >= 10, parts.count == 3, parts[0].count == 4, parts[1].count == 2, parts[2].count == 2,
              parts.allSatisfy({ $0.allSatisfy { $0.isASCII && $0.isNumber } }),
              let year = Int(parts[0]), let month = Int(parts[1]), let day = Int(parts[2]),
              let date = utc.date(from: DateComponents(year: year, month: month, day: day))
        else {
            return nil
        }
        let number = Int((date.timeIntervalSince1970 / 86_400).rounded(.down))
        // The calendar rolls Feb 30 over into March, so check it comes back the same
        return Day.iso(number) == String(iso.prefix(10)) ? number : nil
    }

    public static func iso(_ number: Int) -> String {
        let parts = utc.dateComponents([.year, .month, .day],
                                       from: Date(timeIntervalSince1970: Double(number) * 86_400))
        return String(format: "%04d-%02d-%02d", parts.year!, parts.month!, parts.day!)
    }

    /// 0 is Sunday. 1970-01-01 was a Thursday.
    public static func weekday(_ number: Int) -> Int {
        ((number + 4) % 7 + 7) % 7
    }

    /// Weeks start on Sunday, matching the weekly plan.
    public static func weekStart(_ number: Int) -> Int {
        number - weekday(number)
    }

    /// Today on the person's own calendar.
    public static func today(_ date: Date = Date(), in zone: TimeZone = .current) -> Int {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        let midnight = utc.date(from: parts)!
        return Int((midnight.timeIntervalSince1970 / 86_400).rounded(.down))
    }
}
