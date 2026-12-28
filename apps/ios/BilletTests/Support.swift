import Foundation
@testable import Billet

func day(_ text: String) -> LocalDay { LocalDay(text)! }
func instant(_ text: String) -> Date { ISODate.parse(text)! }

private final class BundleToken {}
func fixture<T: Decodable>(_ name: String) throws -> T {
    let url = Bundle(for: BundleToken.self).url(forResource: name, withExtension: "json")!
    return try JSONDecoder().decode(T.self, from: Data(contentsOf: url))
}

func dong(_ amount: MinorAmount) -> String { Money.format(amount) }

func expense(_ id: String, _ occurredAt: Date, _ amount: MinorAmount = 58_000, currency: String = "VND") -> Expense {
    Expense(id: id, amountMinor: amount, currency: currency, occurredAt: occurredAt, categoryId: "1", version: 1)
}

/// Noon on a day in the device's time zone.
func noon(_ text: String) -> Date { day(text).date.addingTimeInterval(12 * 3600) }

func json(_ value: some Encodable) throws -> [String: Any] {
    try JSONSerialization.jsonObject(with: JSONEncoder.billet.encode(value)) as! [String: Any]
}
