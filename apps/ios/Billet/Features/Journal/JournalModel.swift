import Foundation

struct JournalDay: Identifiable, Equatable {
    var day: LocalDay
    var expenses: [Expense]
    var id: LocalDay { day }

    /// One total per currency, so different currencies are never added together.
    var totals: [ExpenseTotal] {
        var order: [String] = []
        var totals: [String: ExpenseTotal] = [:]
        for expense in expenses {
            if totals[expense.currency] == nil { order.append(expense.currency) }
            totals[expense.currency, default: .init(currency: expense.currency, totalMinor: 0, count: 0)].totalMinor += expense.amountMinor
            totals[expense.currency]?.count += 1
        }
        return order.compactMap { totals[$0] }
    }
}

enum Timeline {
    /// Days the journal always covers, counting today.
    static let recentDays = 14

    static func group(_ expenses: [Expense]) -> [JournalDay] {
        Dictionary(grouping: expenses) { LocalDay($0.occurredAt) }
            .map { JournalDay(day: $0.key, expenses: $0.value.sorted { $0.occurredAt > $1.occurredAt }) }
            .sorted { $0.day > $1.day }
    }

    /// First day to load: the recent window, stretched back to reach a focused day.
    static func start(today: LocalDay, focus: LocalDay?) -> LocalDay {
        let recent = today.adding(days: 1 - recentDays)
        return min(recent, focus ?? recent)
    }

    /// Keeps a focused day on the timeline even when nothing was spent on it.
    static func including(_ focus: LocalDay?, in days: [JournalDay]) -> [JournalDay] {
        guard let focus, !days.contains(where: { $0.day == focus }) else { return days }
        let index = days.firstIndex { $0.day < focus } ?? days.endIndex
        var result = days
        result.insert(JournalDay(day: focus, expenses: []), at: index)
        return result
    }

    /// Follows the cursors to the end. A repeated cursor would loop forever, so it is an error.
    static func loadAll(_ page: (String?) async throws -> ExpenseList) async throws -> [Expense] {
        var result: [Expense] = []
        var seen: Set<String> = []
        var cursor: String?
        repeat {
            let next = try await page(cursor)
            result += next.data
            cursor = next.nextCursor
            if let cursor, !seen.insert(cursor).inserted {
                throw UserFacingError("Máy chủ trả về trang nhật ký bị lặp.")
            }
        } while cursor != nil
        return result
    }
}

extension APIClient {
    func expenses(from start: LocalDay) async throws -> [Expense] {
        try await Timeline.loadAll { cursor in
            var query = [
                URLQueryItem(name: "from", value: ISODate.string(start.date)), URLQueryItem(name: "limit", value: "100"),
            ]
            if let cursor { query.append(.init(name: "cursor", value: cursor)) }
            return try await send(.get, "/expenses", query: query)
        }
    }
}
