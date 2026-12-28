import Foundation

/// One month laid out in weeks that start on Monday.
struct MonthGrid: Identifiable, Equatable {
    struct Day: Equatable, Identifiable {
        var day: LocalDay
        var count = 0
        var total: MinorAmount = .zero
        var photos: [String?] = []
        var isFuture = false
        var id: LocalDay { day }
        /// 1–5, how strongly the day is marked.
        var level: Int { min(5, max(1, count)) }
    }

    let month: String
    let currency: String
    let total: MinorAmount
    let first: LocalDay
    let days: [Day]
    var id: String { month }
    /// Empty cells before the 1st.
    var leading: Int { first.weekdayIndex }

    init?(_ source: CalendarMonth, today: LocalDay = .today) {
        guard let first = LocalDay(source.month + "-01") else { return nil }
        month = source.month
        currency = source.currency
        total = source.totalMinor
        self.first = first
        let known = Dictionary(source.days.map { ($0.date, $0) }) { first, _ in first }
        let next = first.month == 12
            ? LocalDay(year: first.year + 1, month: 1, day: 1) : LocalDay(year: first.year, month: first.month + 1, day: 1)
        days = (0..<first.days(until: next)).map { offset in
            let day = LocalDay(year: first.year, month: first.month, day: offset + 1)
            guard let entry = known[day], entry.count > 0 else { return Day(day: day, isFuture: day > today) }
            let media = entry.mediaAssetIds ?? [entry.representativeMediaId].compactMap { $0 }
            let photos = (0..<min(2, entry.count)).map { $0 < media.count ? media[$0] : nil }
            return Day(day: day, count: entry.count, total: entry.totalMinor, photos: photos, isFuture: day > today)
        }
    }

    var title: String { "Tháng \(first.month), \(first.year)" }

    /// The day to start on: today when it has moments, else the latest day that does.
    func defaultSelection(today: LocalDay = .today) -> Day? {
        let past = days.filter { !$0.isFuture && $0.day <= today }
        let current = past.last { $0.day == today }
        if let current, current.count > 0 { return current }
        return past.last { $0.count > 0 } ?? current
    }
}
