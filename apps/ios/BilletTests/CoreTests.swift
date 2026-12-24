import Foundation
import Testing
@testable import Billet

struct MoneyTests {
    @Test func formatsMinorUnitsOfTheCurrency() {
        #expect(Money.format(58_000) == "58.000₫")
        #expect(Money.format(1234, currency: "USD").contains("12,34"))
        #expect(Money.format(500, currency: "JPY").contains("500"))
    }

    @Test(arguments: [("100000", "VND", 100_000), ("12.34", "USD", 1234), ("12,34", "EUR", 1234), ("500", "JPY", 500)])
    func convertsBetweenMajorAndMinor(text: String, currency: String, minor: Int64) {
        #expect(Money.majorToMinor(text, currency: currency)?.value == minor)
        #expect(Money.minorToMajor(MinorAmount(minor), currency: currency) == text.replacingOccurrences(of: ",", with: "."))
    }

    @Test(arguments: ["", "0", "-1", "12.345", "abc"])
    func rejectsInvalidAmounts(text: String) { #expect(Money.majorToMinor(text, currency: "VND") == nil) }

    @Test(arguments: [
        (850, "850₫"), (85_400, "85k"), (680_000, "680k"), (999_600, "1tr"), (1_250_000, "1,3tr"), (5_000_000, "5tr"),
        (2_000_000_000, "2tỷ"),
    ] as [(Int64, String)])
    func shortens(value: Int64, text: String) { #expect(Money.compact(MinorAmount(value)) == text) }

    @Test func amountsKeepEveryDigitThroughJSON() throws {
        let amounts = try JSONDecoder().decode([MinorAmount].self, from: Data(#"["9007199254740993"]"#.utf8))
        #expect(amounts == [9_007_199_254_740_993])
        #expect(String(decoding: try JSONEncoder().encode(amounts), as: UTF8.self) == #"["9007199254740993"]"#)
    }
}

struct DateTests {
    @Test func localDaysMustExist() {
        #expect(LocalDay("2026-02-28") != nil)
        #expect(LocalDay("2028-02-29") != nil)
        for text in ["2026-02-30", "2026-13-01", "13/12/2026", "2026-1-1", ""] { #expect(LocalDay(text) == nil) }
    }

    @Test func dayTitles() {
        let today = day("2026-10-20")
        #expect(DateText.dayTitle(today, today: today) == "Hôm nay")
        #expect(DateText.dayTitle(day("2026-10-19"), today: today) == "Hôm qua")
        #expect(DateText.dayTitle(day("2026-10-12"), today: today) == "Thứ Hai, 12/10")
        #expect(DateText.dayTitle(day("2025-12-15"), today: today) == "Thứ Hai, 15/12/2025")
    }

    @Test func instantsRoundTrip() {
        for text in ["2026-10-31T03:00:00.000Z", "2026-10-31T03:00:00.123Z"] { #expect(ISODate.string(instant(text)) == text) }
        #expect(ISODate.parse("tomorrow") == nil)
    }
}

struct NotificationRouteTests {
    @Test func opensKnownRoutes() {
        func route(_ value: String) -> NotificationRoute? { NotificationRoute(data: ["route": value]) }
        #expect(route("/capture") == .capture)
        #expect(route("/statistics?period=month") == .statistics(.month, day: nil))
        #expect(route("/statistics?period=week&date=2026-12-14") == .statistics(.week, day: day("2026-12-14")))
        #expect(route("/statistics?period=week&date=../x") == .statistics(.week, day: nil))
        #expect(route("/statistics?period=year") == .statistics(nil, day: nil))
        #expect(route("/expense/42") == .expense(id: "42"))
        #expect(route("/expense?id=42") == .expense(id: "42"))
    }

    @Test(arguments: [
        "capture", "//evil.example/capture", "https://evil.example/capture", "/settings", "/expense/abc", "/expense/0",
        "/expense?id=1;DROP",
    ])
    func ignoresAnythingElse(route: String) { #expect(NotificationRoute(data: ["route": route]) == nil) }

    @Test func reminderActionAlwaysOpensTheCamera() {
        #expect(NotificationRoute(data: [:]) == nil)
        #expect(NotificationRoute(data: ["route": 42]) == nil)
        #expect(NotificationRoute(data: ["route": "/settings"], action: NotificationRoute.captureAction) == .capture)
    }
}

@MainActor
struct RouterTests {
    @Test func anEditedExpenseGoesBeforeANotification() {
        let router = Router()
        router.editorHasChanges = true
        router.open(.capture)
        #expect(!router.isCapturing)
        router.editorDidClose()
        #expect(router.isCapturing && !router.editorHasChanges)
    }
}

struct EncodingTests {
    @Test func settingsPatchSendsOnlyWhatChanged() throws {
        #expect(try json(SettingsPatch(budgetAlertsEnabled: true)).keys.sorted() == ["budgetAlertsEnabled"])
        let off = try json(SettingsPatch(reminderEnabled: false, reminderTime: .some(nil)))
        #expect(off["reminderTime"] is NSNull)
        #expect(try json(SettingsPatch(reminderTime: "20:00"))["reminderTime"] as? String == "20:00")
    }

    @Test func clearedFieldsAreSentAsNull() throws {
        let update = try json(UpdateExpense(version: 2, amountMinor: 5000, categoryId: "1"))
        #expect(update["caption"] is NSNull && update["merchant"] is NSNull)
        #expect(update["location"] == nil && update["occurredAt"] == nil)
        let choice = try json(SuggestionSettingsStore.ChoiceInput(label: "A", version: 3))
        #expect(choice["description"] is NSNull && choice["imageType"] is NSNull && choice["version"] as? Int == 3)
    }
}
