import Foundation

/// A calendar day without a time (`YYYY-MM-DD`), the form the API uses for local dates.
struct LocalDay: Hashable, Comparable, Codable, Identifiable {
    var year: Int
    var month: Int
    var day: Int

    var id: String { text }

    init(year: Int, month: Int, day: Int) {
        self.year = year
        self.month = month
        self.day = day
    }

    init?(_ text: String) {
        guard let match = text.wholeMatch(of: /(\d{4})-(\d{2})-(\d{2})/),
              let year = Int(match.1), let month = Int(match.2), let day = Int(match.3),
              (1...12).contains(month), (1...31).contains(day)
        else { return nil }
        self.init(year: year, month: month, day: day)
        // 30 February would silently become 2 March.
        guard LocalDay(date) == self else { return nil }
    }

    init(_ date: Date, calendar: Calendar = .billet) {
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        self.init(year: parts.year!, month: parts.month!, day: parts.day!)
    }

    static var today: LocalDay { LocalDay(Date()) }

    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        let text = try container.decode(String.self)
        guard let day = LocalDay(text) else {
            throw DecodingError.dataCorruptedError(in: container, debugDescription: "Invalid day")
        }
        self = day
    }

    func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(text)
    }

    var text: String { String(format: "%04d-%02d-%02d", year, month, day) }
    var monthKey: String { String(format: "%04d-%02d", year, month) }
    /// `27/11`
    var short: String { "\(day)/\(month)" }

    /// Start of the day in the device's time zone.
    var date: Date {
        Calendar.billet.date(from: DateComponents(year: year, month: month, day: day))!
    }

    func adding(days: Int) -> LocalDay {
        LocalDay(Calendar.billet.date(byAdding: .day, value: days, to: date)!)
    }

    func days(until other: LocalDay) -> Int {
        Calendar.billet.dateComponents([.day], from: date, to: other.date).day!
    }

    /// 0 = Monday … 6 = Sunday
    var weekdayIndex: Int { (Calendar.billet.component(.weekday, from: date) + 5) % 7 }

    static func < (a: LocalDay, b: LocalDay) -> Bool {
        (a.year, a.month, a.day) < (b.year, b.month, b.day)
    }
}

extension Calendar {
    /// Gregorian with Monday first, in the device's current time zone.
    static var billet: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.locale = Money.vietnamese
        calendar.firstWeekday = 2
        calendar.timeZone = .current
        return calendar
    }
}

enum DateText {
    static func time(_ date: Date) -> String {
        let parts = Calendar.billet.dateComponents([.hour, .minute], from: date)
        return String(format: "%02d:%02d", parts.hour!, parts.minute!)
    }

    static let weekdays = ["Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy", "Chủ Nhật"]
    static let shortWeekdays = ["T2", "T3", "T4", "T5", "T6", "T7", "CN"]

    /// `Hôm nay`, `Hôm qua` or `Thứ Hai, 12/10`.
    static func dayTitle(_ day: LocalDay, today: LocalDay = .today) -> String {
        if day == today { return "Hôm nay" }
        if day == today.adding(days: -1) { return "Hôm qua" }
        let base = "\(weekdays[day.weekdayIndex]), \(day.short)"
        return day.year == today.year ? base : "\(base)/\(day.year)"
    }

    static func timestamp(_ date: Date) -> String {
        let day = LocalDay(date)
        let name = day == .today ? "Hôm nay" : "\(day.short)/\(day.year)"
        return "\(name) · \(time(date))"
    }

    static func full(_ date: Date) -> String {
        let day = LocalDay(date)
        return String(format: "%02d/%02d/%04d ", day.day, day.month, day.year) + time(date)
    }
}

enum ISODate {
    private static let fractional = Date.ISO8601FormatStyle(includingFractionalSeconds: true)
    private static let plain = Date.ISO8601FormatStyle()

    static func parse(_ text: String) -> Date? {
        (try? fractional.parse(text)) ?? (try? plain.parse(text))
    }

    /// Always millisecond precision. Built from whole milliseconds, so parsing the text and
    /// formatting it again gives the same text.
    static func string(_ date: Date) -> String {
        let milliseconds = Int64((date.timeIntervalSince1970 * 1000).rounded())
        let seconds = Int64((Double(milliseconds) / 1000).rounded(.down))
        let rest = milliseconds - seconds * 1000
        let base = plain.format(Date(timeIntervalSince1970: TimeInterval(seconds)))
        return base.dropLast() + String(format: ".%03dZ", rest)
    }
}
