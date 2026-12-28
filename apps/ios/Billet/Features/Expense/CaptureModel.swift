import Foundation

enum AmountInput {
    static let maxDigits = 15

    /// Digits of whatever was typed or pasted into an amount field.
    static func digits(_ text: String) -> String {
        String(text.filter { $0.isASCII && $0.isNumber }.prefix(maxDigits))
    }

    /// `1250000` → `1.250.000`
    static func grouped(_ digits: String) -> String {
        Int64(digits).map(Money.grouped) ?? digits
    }

    static func amount(_ digits: String) -> MinorAmount? {
        guard digits.allSatisfy(\.isNumber), let value = Int64(digits), value > 0 else { return nil }
        return MinorAmount(value)
    }

    /// Amounts to offer while typing: machine values first, then short numbers read as thousands
    /// (`12` → 12.000, 120.000). Never what is already typed.
    static func suggestions(typed: String, machine: [String]) -> [String] {
        let typed = digits(typed)
        let shorthand = (1...3).contains(typed.count) && typed.first != "0" ? [typed + "000", typed + "0000"] : []
        var seen: Set<String> = [typed]
        return (machine + shorthand).filter { seen.insert($0).inserted }
    }
}

/// Sends the same body, with one idempotency key, for as long as the form's content stays the same.
/// A retry after a lost response then neither creates the expense twice nor is refused because a
/// suggestion arrived in between: the server compares the whole body behind a key.
struct SaveAttempt<Content: Hashable, Body> {
    private var last: (content: Content, body: Body)?

    mutating func body(for content: Content, _ make: (_ key: String) -> Body) -> Body {
        if let last, last.content == content { return last.body }
        let key = "mobile-\(Int64(Date().timeIntervalSince1970 * 1000))-\(UUID().uuidString.prefix(8).lowercased())"
        let body = make(key)
        last = (content, body)
        return body
    }
}

enum CaptureZoom {
    static let range: ClosedRange<CGFloat> = 1...5
    static let presets: [CGFloat] = [1, 2, 5]

    static func clamp(_ factor: CGFloat) -> CGFloat { min(range.upperBound, max(range.lowerBound, factor)) }
    static func next(after factor: CGFloat) -> CGFloat { presets.first { $0 > factor + 0.05 } ?? presets[0] }
    static func label(_ factor: CGFloat) -> String {
        Double(factor).formatted(.number.precision(.fractionLength(0...1)).locale(Money.vietnamese)) + "×"
    }
}

/// Expenses this device just saved, shown in the journal until the server's list includes them.
enum SavedCaptures {
    static func merge(_ journal: [Expense], with saved: [Expense], from start: Date) -> [Expense] {
        let known = Set(journal.map(\.id))
        return (journal + saved.filter { !known.contains($0.id) && $0.occurredAt >= start })
            .sorted { $0.occurredAt > $1.occurredAt }
    }
}
