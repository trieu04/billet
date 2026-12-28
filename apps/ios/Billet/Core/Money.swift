import Foundation

/// An amount in minor units. The API sends it as a decimal string, so it never passes through a
/// floating-point number.
struct MinorAmount: Hashable, Comparable, Codable, ExpressibleByIntegerLiteral {
    var value: Int64

    static let zero: MinorAmount = 0

    init(_ value: Int64) { self.value = value }
    init(integerLiteral value: Int64) { self.value = value }

    init?(text: String) {
        guard let value = Int64(text) else { return nil }
        self.value = value
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        if let text = try? container.decode(String.self), let value = Int64(text) {
            self.value = value
        } else {
            value = try container.decode(Int64.self)
        }
    }

    func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(text)
    }

    var text: String { String(value) }
    var double: Double { Double(value) }

    static func < (a: Self, b: Self) -> Bool { a.value < b.value }
    static func + (a: Self, b: Self) -> Self { .init(a.value + b.value) }
    static func - (a: Self, b: Self) -> Self { .init(a.value - b.value) }
    static func += (a: inout Self, b: Self) { a = a + b }
    static prefix func - (a: Self) -> Self { .init(-a.value) }
}

enum Money {
    static let vietnamese = Locale(identifier: "vi_VN")

    static func fractionDigits(_ currency: String) -> Int {
        switch currency {
        case "VND", "JPY", "KRW": 0
        default: 2
        }
    }

    /// `123456` VND → `123.456₫`; other currencies are shown in major units.
    static func format(_ amount: MinorAmount, currency: String = "VND") -> String {
        let digits = fractionDigits(currency)
        let major = Decimal(amount.value) / pow(Decimal(10), digits)
        if currency == "VND" { return grouped(amount.value) + "₫" }
        return major.formatted(
            .currency(code: currency).precision(.fractionLength(digits)).locale(vietnamese))
    }

    /// Groups thousands the Vietnamese way: `1250000` → `1.250.000`.
    static func grouped(_ value: Int64) -> String {
        value.formatted(.number.grouping(.automatic).locale(vietnamese))
    }

    /// Typed major units → minor units, or `nil` when the text is not a positive amount.
    static func majorToMinor(_ text: String, currency: String) -> MinorAmount? {
        let normalized = text.trimmed.replacingOccurrences(of: ",", with: ".")
        guard normalized.wholeMatch(of: /\d{1,15}(\.\d{1,2})?/) != nil,
              let major = Decimal(string: normalized, locale: Locale(identifier: "en_US_POSIX"))
        else { return nil }
        var scaled = major * pow(Decimal(10), fractionDigits(currency))
        var rounded = Decimal()
        NSDecimalRound(&rounded, &scaled, 0, .plain)
        let minor = NSDecimalNumber(decimal: rounded).int64Value
        return minor > 0 ? MinorAmount(minor) : nil
    }

    static func minorToMajor(_ amount: MinorAmount, currency: String) -> String {
        let major = Decimal(amount.value) / pow(Decimal(10), fractionDigits(currency))
        return NSDecimalNumber(decimal: major).stringValue
    }

    /// `1250000` → `1,3tr`, `680400` → `680k`, for places too small for the full amount.
    static func compact(_ amount: MinorAmount) -> String {
        let value = amount.double
        func short(_ number: Double) -> String {
            ((number * 10).rounded() / 10).formatted(
                .number.precision(.fractionLength(0...1)).grouping(.never).locale(vietnamese))
        }
        switch abs(value) {
        case 999_950_000...: return short(value / 1_000_000_000) + "tỷ"
        // From here thousands would round up to “1000k”.
        case 999_500...: return short(value / 1_000_000) + "tr"
        case 1_000...: return "\(Int((value / 1_000).rounded()))k"
        default: return "\(amount.value)₫"
        }
    }
}

extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
    /// The trimmed text, or `nil` when nothing is left.
    var nonBlank: String? { trimmed.isEmpty ? nil : trimmed }
    /// For using a title inside a sentence.
    var lowercasedFirst: String { prefix(1).lowercased() + dropFirst() }
}
