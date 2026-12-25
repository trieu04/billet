import Foundation

enum StatisticsPeriod: String, CaseIterable, Identifiable {
    case week, month, year
    var id: String { rawValue }
    var label: String {
        switch self {
        case .week: "Tuần"
        case .month: "Tháng"
        case .year: "Năm"
        }
    }
}

/// A calendar period to report on. Weeks start on Monday and months follow the budget cycle, so
/// with start day 27 the cycle 2026-12 runs from 27/11 to 26/12, as on the server.
struct ReportWindow: Equatable {
    let period: StatisticsPeriod
    /// 0 is the period that contains today, -1 the one before.
    let offset: Int
    let start: LocalDay
    /// First day after the period.
    let end: LocalDay
    /// First day after the queried range: tomorrow while the period is running.
    let to: LocalDay
    let compareFrom: LocalDay
    /// As many days into the previous period as `to` is into this one.
    let compareTo: LocalDay
    /// `YYYY-MM` of the budget cycle, for months only.
    let cycleKey: String?
    let cycleStartDay: Int

    var isCurrent: Bool { offset == 0 }
    var granularity: String { period == .year ? "month" : "day" }
    var elapsedDays: Int { max(1, start.days(until: to)) }

    init(_ period: StatisticsPeriod, offset: Int = 0, today: LocalDay = .today, cycleStartDay: Int = 1) {
        let offset = min(0, offset)
        let startDay = Self.normalized(cycleStartDay)
        var key: String?
        switch period {
        case .week:
            start = today.adding(days: offset * 7 - today.weekdayIndex)
            end = start.adding(days: 7)
            compareFrom = start.adding(days: -7)
        case .month:
            let index = Self.cycleIndex(today, startDay) + offset
            func first(_ index: Int) -> LocalDay { LocalDay(year: index / 12, month: index % 12 + 1, day: startDay) }
            start = first(index)
            end = first(index + 1)
            compareFrom = first(index - 1)
            key = (startDay <= 15 ? start : end).monthKey
        case .year:
            start = LocalDay(year: today.year + offset, month: 1, day: 1)
            end = LocalDay(year: start.year + 1, month: 1, day: 1)
            compareFrom = LocalDay(year: start.year - 1, month: 1, day: 1)
        }
        to = offset == 0 ? today.adding(days: 1) : end
        if offset < 0 {
            compareTo = start
        } else if period == .year {
            // Through a date, so 29 February of a leap year lands on 1 March.
            compareTo = min(LocalDay(LocalDay(year: to.year - 1, month: to.month, day: to.day).date), start)
        } else {
            compareTo = min(compareFrom.adding(days: start.days(until: to)), start)
        }
        self.period = period
        self.offset = offset
        cycleKey = key
        self.cycleStartDay = startDay
    }

    /// Offset of the period that holds `day`. A future day gives the current period.
    static func offset(of day: LocalDay, _ period: StatisticsPeriod, today: LocalDay = .today, cycleStartDay: Int = 1) -> Int {
        let offset = switch period {
        case .week:
            today.adding(days: -today.weekdayIndex).days(until: day.adding(days: -day.weekdayIndex)) / 7
        case .month:
            cycleIndex(day, normalized(cycleStartDay)) - cycleIndex(today, normalized(cycleStartDay))
        case .year: day.year - today.year
        }
        return min(0, offset)
    }

    private static func normalized(_ day: Int) -> Int { (1...28).contains(day) ? day : 1 }
    private static func cycleIndex(_ day: LocalDay, _ startDay: Int) -> Int {
        day.year * 12 + day.month - 1 - (day.day >= startDay ? 0 : 1)
    }

    func query(currency: String, timezone: String = TimeZone.current.identifier) -> [URLQueryItem] {
        [
            .init(name: "from", value: ISODate.string(start.date)), .init(name: "to", value: ISODate.string(to.date)),
            .init(name: "compareFrom", value: ISODate.string(compareFrom.date)),
            .init(name: "compareTo", value: ISODate.string(compareTo.date)),
            .init(name: "currency", value: currency), .init(name: "timezone", value: timezone),
            .init(name: "granularity", value: granularity),
        ]
    }

    /// `24 – 30 thg 11`, `Tháng 12, 2026` or `Năm 2026`.
    func title(today: LocalDay = .today) -> String {
        func name(_ day: LocalDay, year: Bool) -> String { "\(day.day) thg \(day.month)" + (year ? ", \(day.year)" : "") }
        switch period {
        case .week:
            let last = end.adding(days: -1)
            let tail = name(last, year: last.year != today.year)
            return start.month == last.month
                ? "\(start.day) – \(tail)" : "\(name(start, year: start.year != last.year)) – \(tail)"
        case .month:
            let key = cycleKey ?? start.monthKey
            return "Tháng \(BudgetText.monthNumber(key)), \(key.prefix(4))"
        case .year: return "Năm \(start.year)"
        }
    }

    var caption: String {
        let steps = -offset
        switch period {
        case .week: return steps == 0 ? "Tuần này" : steps == 1 ? "Tuần trước" : "\(steps) tuần trước"
        case .month:
            let relative = steps == 0 ? "Tháng này" : steps == 1 ? "Tháng trước" : "\(steps) tháng trước"
            return cycleStartDay == 1 ? relative : "\(relative) · \(start.short) – \(end.adding(days: -1).short)"
        case .year: return steps == 0 ? "Năm nay" : steps == 1 ? "Năm ngoái" : "\(steps) năm trước"
        }
    }
}

struct ChartBucket: Identifiable, Equatable {
    let id: String
    /// Empty where labels would crowd the axis.
    let axisLabel: String
    let label: String
    let amount: MinorAmount
    let count: Int
    let isCurrent: Bool
    let isFuture: Bool

    /// One per day, or per month for a year, including those still ahead.
    static func all(_ window: ReportWindow, _ series: [SpendingReport.Bucket], today: LocalDay = .today) -> [ChartBucket] {
        let known = Dictionary(series.map { ($0.bucket, $0) }) { first, _ in first }
        if window.period == .year {
            return (1...12).map { month in
                let first = LocalDay(year: window.start.year, month: month, day: 1)
                let point = known[first.monthKey]
                return ChartBucket(
                    id: first.monthKey, axisLabel: "T\(month)", label: "Tháng \(month), \(first.year)",
                    amount: point?.totalMinor ?? .zero, count: point?.count ?? 0,
                    isCurrent: first.monthKey == today.monthKey, isFuture: first > today)
            }
        }
        return (0..<window.start.days(until: window.end)).map { index in
            let day = window.start.adding(days: index)
            let point = known[day.text]
            return ChartBucket(
                id: day.text,
                axisLabel: window.period == .week
                    ? DateText.shortWeekdays[day.weekdayIndex] : index % 7 == 0 ? "\(day.day)" : "",
                label: "\(DateText.weekdays[day.weekdayIndex]), \(day.short)",
                amount: point?.totalMinor ?? .zero, count: point?.count ?? 0,
                isCurrent: day == today, isFuture: day > today)
        }
    }
}

extension [ChartBucket] {
    var reached: [ChartBucket] { filter { !$0.isFuture } }
    var peak: ChartBucket? { filter { $0.amount > 0 }.reduce(nil) { $1.amount > ($0?.amount ?? 0) ? $1 : $0 } }
    /// Shown until the user picks one: today, else the busiest, else the last.
    var initialSelection: ChartBucket? { first(where: \.isCurrent) ?? peak ?? last }
}

struct ComparisonSummary: Equatable {
    enum Tone { case up, down, flat, none }
    let text: String
    let detail: String
    let tone: Tone

    /// Names what the change is measured against. There is no percentage when that was nothing.
    init(_ report: SpendingReport) {
        let first = LocalDay(report.comparison.from)
        let last = LocalDay(report.comparison.to.addingTimeInterval(-0.001))
        let withYear = first.year != last.year
        func name(_ day: LocalDay) -> String { day.short + (withYear ? "/\(day.year)" : "") }
        detail = "so với \(name(first)) – \(name(last))"
        guard let change = report.comparison.changePercent else {
            text = report.totalMinor > 0 ? "Kỳ trước chưa có chi tiêu" : "Chưa có dữ liệu so sánh"
            tone = .none
            return
        }
        let rounded = Int(change.rounded())
        text = rounded == 0 ? "Tương đương" : "\(rounded > 0 ? "↑" : "↓") \(abs(rounded))%"
        tone = rounded == 0 ? .flat : rounded > 0 ? .up : .down
    }
}

/// How far a cycle has come, from the server's own bounds so it matches the spent amount.
struct BudgetPace: Equatable {
    let daysLeft: Int
    /// 0–1; missing for a closed cycle.
    let elapsed: Double?

    init(_ budget: Budget) {
        guard let today = budget.today else {
            daysLeft = 0
            elapsed = nil
            return
        }
        let length = budget.cycle.startDate.days(until: budget.cycle.endDate) + 1
        daysLeft = max(1, min(length, today.daysLeft))
        elapsed = length > 0 ? Double(length - daysLeft + 1) / Double(length) : nil
    }

    enum Tone { case on, ahead, over }

    /// “Ahead” is spending faster than the share of the cycle that is gone.
    func tone(ratio: Double) -> Tone {
        if ratio > 1 { return .over }
        return elapsed.map { ratio > $0 + 0.05 } ?? false ? .ahead : .on
    }
}

extension Budget {
    /// Today's allowance, for a week that overlaps the cycle in progress.
    func dailyLimit(in window: ReportWindow) -> MinorAmount? {
        guard window.period == .week, let allowance = today?.allowanceMinor, allowance > 0,
              window.end > cycle.startDate, window.start <= cycle.endDate
        else { return nil }
        return allowance
    }
}

struct Highlight: Identifiable, Equatable {
    let symbol: String
    let label: String
    let value: String
    var detail: String?
    var id: String { label }

    static func all(
        _ report: SpendingReport, _ window: ReportWindow, _ buckets: [ChartBucket], format: (MinorAmount) -> String
    ) -> [Highlight] {
        func average(_ divisor: Int) -> String {
            format(MinorAmount(divisor > 0 ? Int64((report.totalMinor.double / Double(divisor)).rounded()) : 0))
        }
        let reached = buckets.reached
        let perItem = Highlight(
            symbol: "divide", label: "Trung bình mỗi khoản", value: average(report.count), detail: "\(report.count) khoản")
        let top = report.insights.first { $0.type == "highest_spend_day" }
        let busiest = top.flatMap { insight -> Highlight? in
            guard let amount = insight.amountMinor, let day = insight.date.flatMap({ LocalDay($0) }) else { return nil }
            return Highlight(
                symbol: "trophy", label: "Ngày chi nhiều nhất", value: format(amount),
                detail: "\(DateText.weekdays[day.weekdayIndex]), \(day.short)")
        }
        if window.period == .year {
            let peak = reached.peak.map {
                Highlight(symbol: "chart.line.uptrend.xyaxis", label: "Tháng chi nhiều nhất", value: format($0.amount), detail: $0.label)
            }
            return [
                Highlight(symbol: "calendar", label: "Trung bình mỗi tháng", value: average(reached.count), detail: "\(reached.count) tháng"),
                peak, busiest, perItem,
            ].compactMap { $0 }
        }
        let elapsed = window.elapsedDays
        let active = reached.count { $0.count > 0 }
        return [
            Highlight(symbol: "calendar", label: "Trung bình mỗi ngày", value: average(elapsed), detail: "\(elapsed) ngày"),
            busiest, perItem,
            Highlight(
                symbol: "checkmark.circle", label: "Ngày có ghi chép", value: "\(active)/\(elapsed) ngày",
                detail: "\(Int((Double(active) / Double(elapsed) * 100).rounded()))% số ngày"),
        ].compactMap { $0 }
    }
}
