import SwiftUI

enum BudgetText {
    /// `Tháng 12`, or `Tháng 12 · 27/11 – 26/12` when cycles do not start on the 1st.
    static func cycle(_ cycle: BudgetCycle) -> String {
        let title = "Tháng \(monthNumber(cycle.key))"
        return cycle.startDay == 1 ? title : "\(title) · \(span(cycle))"
    }

    static func span(_ cycle: BudgetCycle) -> String { "\(cycle.startDate.short) – \(cycle.endDate.short)" }

    static func monthNumber(_ key: String) -> Int { Int(key.dropFirst(5).prefix(2)) ?? 0 }

    /// The cycle a start day gives for `today`, to preview a change: `Tháng 12: 27/11 – 26/12`.
    static func preview(startDay: Int, today: LocalDay = .today) -> String {
        let day = min(28, max(1, startDay))
        func first(_ offset: Int) -> LocalDay {
            let index = today.year * 12 + today.month - 1 + offset
            return LocalDay(year: index / 12, month: index % 12 + 1, day: day)
        }
        let offset = today.day >= day ? 0 : -1
        let start = first(offset)
        let next = first(offset + 1)
        // A cycle is named after the month that holds most of it.
        let named = day <= 15 ? start : next
        return "Tháng \(named.month): \(start.short) – \(next.adding(days: -1).short)"
    }
}

/// Today's spending against the daily allowance. Missing without a limit or outside the current cycle.
struct TodayPace: Equatable {
    enum Tone { case within, near, over, overBudget }

    let tone: Tone
    let spent: MinorAmount
    let allowance: MinorAmount
    let over: MinorAmount
    let daysLeft: Int
    /// 0–1, for the ring.
    let progress: Double
    let monthLabel: String

    init?(_ budget: Budget?) {
        guard let budget, budget.isSet, let limit = budget.limitMinor, limit > 0, let today = budget.today,
              let allowance = today.allowanceMinor
        else { return nil }
        let left = limit - today.spentBeforeTodayMinor
        tone = if left <= 0 {
            .overBudget
        } else {
            switch today.state {
            case .within: .within
            case .near: .near
            case .over: .over
            case nil: today.spentMinor > allowance ? .over : .within
            }
        }
        spent = today.spentMinor
        self.allowance = allowance
        over = today.overMinor ?? .zero
        daysLeft = today.daysLeft
        progress = tone == .overBudget || allowance <= 0 ? 1 : min(1, spent.double / allowance.double)
        monthLabel = "tháng \(BudgetText.monthNumber(budget.month))"
    }

    struct Words: Equatable { var title: String; var detail: String; var spoken: String }

    func words(_ format: (MinorAmount) -> String) -> Words {
        let spent = format(spent), rate = format(allowance), days = "còn \(daysLeft) ngày"
        switch tone {
        case .overBudget:
            return Words(
                title: "Đã vượt ngân sách \(monthLabel)", detail: "Hôm nay \(spent) · \(days)",
                spoken: "Đã vượt ngân sách \(monthLabel). Hôm nay đã chi \(spent), \(days).")
        case .over:
            return Words(
                title: "Hôm nay \(spent)", detail: "Vượt \(format(over)) · mức \(rate)/ngày",
                spoken: "Hôm nay đã chi \(spent), vượt \(format(over)) so với mức \(rate) mỗi ngày, \(days).")
        case .within, .near:
            return Words(
                title: "Hôm nay \(spent)", detail: "Mức \(rate)/ngày · \(days)",
                spoken: "Hôm nay đã chi \(spent), \(tone == .near ? "gần chạm" : "trong") mức \(rate) mỗi ngày, \(days).")
        }
    }

    var color: Color {
        switch tone {
        case .within: Theme.within
        case .near: Theme.near
        case .over, .overBudget: Theme.over
        }
    }
}

/// One category against its limit.
struct CategoryLimitStatus {
    enum Tone { case within, near, over }
    let tone: Tone
    let progress: Double
    private let remaining: MinorAmount

    init(_ limit: BudgetCategoryLimit) {
        remaining = limit.remainingMinor
        // The server alerts at the same 80%, so the bar and the push agree.
        tone = limit.remainingMinor < 0 ? .over
            : limit.limitMinor > 0 && limit.spentMinor.double * 100 >= limit.limitMinor.double * 80 ? .near : .within
        progress = limit.limitMinor > 0 ? min(1, limit.spentMinor.double / limit.limitMinor.double) : 1
    }

    func text(_ format: (MinorAmount) -> String) -> String {
        remaining < 0 ? "Vượt \(format(-remaining))" : "Còn \(format(remaining))"
    }

    var color: Color {
        switch tone {
        case .within: Theme.within
        case .near: Theme.near
        case .over: Theme.over
        }
    }
}

extension Budget {
    /// Sum of the category limits when it is larger than the total limit. Both stay valid.
    var categoryLimitsOverTotal: MinorAmount? {
        guard let limitMinor, let categories, !categories.isEmpty else { return nil }
        let sum = categories.reduce(MinorAmount.zero) { $0 + $1.limitMinor }
        return sum > limitMinor ? sum : nil
    }
}

struct BudgetOverview { var budget: Budget; var settings: Settings }

extension APIClient {
    /// The cycle `month` (the current one when missing) in the account's default currency.
    func budgetOverview(month: String? = nil) async throws -> BudgetOverview {
        let settings: Settings = try await send(.get, "/profile/settings")
        return BudgetOverview(budget: try await budget(settings.defaultCurrency, month: month), settings: settings)
    }

    func budget(_ currency: String, month: String? = nil) async throws -> Budget {
        var query = [URLQueryItem(name: "currency", value: currency)]
        if let month { query.append(.init(name: "month", value: month)) }
        return try await send(.get, "/budgets", query: query)
    }

    private struct LimitBody: Encodable { var currency: String; var limitMinor: MinorAmount; var month: String }

    /// Applies from cycle `month` onwards. Without a category it is the total limit; `nil` removes
    /// the limit and leaves earlier cycles as they were.
    func setLimit(_ limit: MinorAmount?, category: String? = nil, month: String, currency: String) async throws -> Budget {
        let path = category.map { "/budgets/categories/\($0)" } ?? "/budgets"
        guard let limit else {
            return try await send(.delete, path, query: [
                .init(name: "currency", value: currency), .init(name: "month", value: month),
            ])
        }
        return try await send(.put, path, body: .json(LimitBody(currency: currency, limitMinor: limit, month: month)))
    }
}
