import Foundation

struct SearchFilters: Equatable {
    enum Period: Equatable {
        case thisMonth, lastMonth, last30Days
        case custom(ClosedRange<LocalDay>)
    }
    enum Photo: Hashable { case with, without }

    static let maxQuery = 100

    var text = ""
    var period: Period?
    var categoryIDs: [String] = []
    var place: Place?
    var minAmount: MinorAmount?
    var maxAmount: MinorAmount?
    var photo: Photo?

    struct Place: Equatable { var key: String; var name: String }

    /// Groups set in the filter sheet. Text and period have their own controls.
    var sheetCount: Int {
        [!categoryIDs.isEmpty, place != nil, minAmount != nil || maxAmount != nil, photo != nil].count { $0 }
    }
    var isEmpty: Bool { text.nonBlank == nil && period == nil && sheetCount == 0 }

    /// Clears what the sheet edits and keeps the text and the period.
    mutating func resetSheet() { self = SearchFilters(text: text, period: period) }

    /// First day and the first day after.
    func range(today: LocalDay = .today) -> (from: LocalDay, to: LocalDay)? {
        func month(_ offset: Int) -> LocalDay {
            let index = today.year * 12 + today.month - 1 + offset
            return LocalDay(year: index / 12, month: index % 12 + 1, day: 1)
        }
        switch period {
        case .thisMonth: return (month(0), month(1))
        case .lastMonth: return (month(-1), month(0))
        case .last30Days: return (today.adding(days: -29), today.adding(days: 1))
        case .custom(let days): return (days.lowerBound, days.upperBound.adding(days: 1))
        case nil: return nil
        }
    }

    /// Query of `GET /expenses`. A limit of 0 returns only the totals.
    func query(limit: Int, cursor: String? = nil, today: LocalDay = .today) -> [URLQueryItem] {
        var query = [URLQueryItem(name: "limit", value: String(limit))]
        func add(_ name: String, _ value: String?) { if let value { query.append(.init(name: name, value: value)) } }
        if let range = range(today: today) {
            add("from", ISODate.string(range.from.date))
            add("to", ISODate.string(range.to.date))
        }
        add("q", text.nonBlank.map { String($0.prefix(Self.maxQuery)) })
        categoryIDs.forEach { add("categoryId", $0) }
        add("merchantKey", place?.key)
        add("minAmountMinor", minAmount?.text)
        add("maxAmountMinor", maxAmount?.text)
        add("hasMedia", photo.map { $0 == .with ? "true" : "false" })
        add("cursor", cursor)
        return query
    }

    static func label(_ days: ClosedRange<LocalDay>) -> String {
        days.lowerBound == days.upperBound ? days.lowerBound.short : "\(days.lowerBound.short) – \(days.upperBound.short)"
    }
}

struct SpendingPlace: Decodable, Identifiable, Equatable {
    var merchantKey: String
    var merchant: String
    var count: Int
    var id: String { merchantKey }
}

/// Label and state of the filter sheet's main button.
struct ResultButton: Equatable {
    var label: String
    var isEnabled: Bool

    init(_ totals: [ExpenseTotal]?, failed: Bool = false, amount: (ExpenseTotal) -> String?) {
        // A failed count must not block applying the filters.
        guard !failed else {
            (label, isEnabled) = ("Xem kết quả", true)
            return
        }
        guard let totals else {
            (label, isEnabled) = ("Đang đếm…", false)
            return
        }
        let count = totals.reduce(0) { $0 + $1.count }
        guard count > 0 else {
            (label, isEnabled) = ("Không có khoản nào", false)
            return
        }
        let sum = totals.count == 1 ? totals.first.flatMap(amount) : nil
        (label, isEnabled) = ("Xem \(count) khoản" + (sum.map { " · \($0)" } ?? ""), true)
    }
}

extension APIClient {
    func search(_ filters: SearchFilters, limit: Int = 30, cursor: String? = nil) async throws -> ExpenseList {
        try await send(.get, "/expenses", query: filters.query(limit: limit, cursor: cursor))
    }

    func places(currency: String, matching text: String) async throws -> [SpendingPlace] {
        var query = [URLQueryItem(name: "currency", value: currency), .init(name: "limit", value: "30")]
        if let text = text.nonBlank { query.append(.init(name: "q", value: String(text.prefix(100)))) }
        return try await send(.get, "/expenses/places", query: query)
    }
}
