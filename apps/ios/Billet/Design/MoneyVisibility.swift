import SwiftUI

/// Hides amounts on this device only, for showing the phone to someone else. Never synced.
@MainActor @Observable
final class MoneyVisibility {
    static let hiddenText = "•••"
    static let hiddenLabel = "Số tiền đã ẩn"
    private static let key = "billet.money-hidden"

    var hidden: Bool { didSet { defaults.set(hidden, forKey: Self.key) } }
    @ObservationIgnored private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        hidden = defaults.bool(forKey: Self.key)
    }

    func format(_ amount: MinorAmount, _ currency: String = "VND") -> String {
        hidden ? Self.hiddenText : Money.format(amount, currency: currency)
    }

    func compact(_ amount: MinorAmount, _ currency: String = "VND") -> String {
        if hidden { return Self.hiddenText }
        return currency == "VND" ? Money.compact(amount) : Money.format(amount, currency: currency)
    }

    /// A sentence that may hold hidden amounts, as VoiceOver should read it.
    nonisolated static func spoken(_ text: String) -> String {
        if text.trimmed == "•••" { return "Số tiền đã ẩn" }
        return text.replacingOccurrences(of: "•••", with: "số tiền đã ẩn")
    }
}

/// An amount that turns into “•••” while amounts are hidden.
struct MoneyText: View {
    let amount: MinorAmount
    var currency = "VND"
    @Environment(MoneyVisibility.self) private var money

    init(_ amount: MinorAmount, currency: String = "VND") {
        self.amount = amount
        self.currency = currency
    }

    var body: some View {
        let text = money.format(amount, currency)
        Text(text)
            .contentTransition(.numericText())
            .accessibilityLabel(MoneyVisibility.spoken(text))
    }
}
