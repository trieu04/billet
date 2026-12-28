import Foundation
import LocalAuthentication
import Testing
@testable import Billet

struct CaptureTests {
    @Test func amountInput() {
        #expect(AmountInput.grouped("1250000") == "1.250.000" && AmountInput.grouped("") == "")
        #expect(AmountInput.digits("1.250.000₫") == "1250000")
        #expect(AmountInput.digits("1234567890123456789") == "123456789012345")
        #expect(AmountInput.amount("00058000") == 58_000)
        for text in ["", "0", "000", "-100", "1.5", "abc"] { #expect(AmountInput.amount(text) == nil) }
    }

    @Test func amountSuggestions() {
        #expect(AmountInput.suggestions(typed: "12", machine: []) == ["12000", "120000"])
        #expect(AmountInput.suggestions(typed: "", machine: ["58000"]) == ["58000"])
        #expect(AmountInput.suggestions(typed: "12", machine: ["12000", "12"]) == ["12000", "120000"])
        for text in ["1250", "012", "1.250"] { #expect(AmountInput.suggestions(typed: text, machine: []).isEmpty) }
    }

    @Test func aRetrySendsTheSameBody() {
        struct Body: Equatable { var key: String; var inference: String? }
        var attempt = SaveAttempt<String, Body>()
        let first = attempt.body(for: "a") { Body(key: $0) }
        // The decision arrived after the first try; the server would refuse another body for this key.
        #expect(attempt.body(for: "a") { Body(key: $0, inference: "77") } == first)
        let changed = attempt.body(for: "b") { Body(key: $0, inference: "77") }
        #expect(changed.key != first.key && changed.inference == "77")
    }

    @Test func savedExpensesJoinTheJournalOnce() {
        let start = day("2026-10-20").date
        let saved = [expense("1", noon("2026-10-20")), expense("2", noon("2026-10-19"))]
        #expect(SavedCaptures.merge([], with: saved, from: start).map(\.id) == ["1"])
        #expect(SavedCaptures.merge([saved[0]], with: saved, from: start).map(\.id) == ["1"])
    }

    @Test func zoom() {
        #expect(CaptureZoom.next(after: 1) == 2 && CaptureZoom.next(after: 5) == 1 && CaptureZoom.clamp(9) == 5)
        #expect(CaptureZoom.label(1.5) == "1,5×")
    }
}

struct JournalTests {
    @Test func groupsByDayWithTotalsPerCurrency() {
        let days = Timeline.group([
            expense("1", noon("2026-10-19"), 10_000), expense("2", noon("2026-10-20"), 20_000),
            expense("3", noon("2026-10-20").addingTimeInterval(60), 30_000), expense("4", noon("2026-10-20"), 500, currency: "USD"),
        ])
        #expect(days.map(\.day.text) == ["2026-10-20", "2026-10-19"])
        #expect(days[0].expenses.first?.id == "3")
        #expect(days[0].totals.first { $0.currency == "VND" } == ExpenseTotal(currency: "VND", totalMinor: 50_000, count: 2))
    }

    @Test func reachesBackToAFocusedDay() {
        #expect(Timeline.start(today: day("2026-12-13"), focus: nil).text == "2026-11-30")
        #expect(Timeline.start(today: day("2026-12-13"), focus: day("2026-12-05")).text == "2026-11-30")
        #expect(Timeline.start(today: day("2026-12-13"), focus: day("2026-09-02")).text == "2026-09-02")
        let days = Timeline.group([expense("2", noon("2026-10-20")), expense("1", noon("2026-10-18"))])
        #expect(Timeline.including(day("2026-10-19"), in: days).map(\.day.day) == [20, 19, 18])
        #expect(Timeline.including(day("2026-10-01"), in: days).last?.expenses.isEmpty == true)
        #expect(Timeline.including(day("2026-10-20"), in: days) == days)
    }

    @Test func followsCursorsAndStopsOnALoop() async throws {
        let all = try await Timeline.loadAll { cursor in
            ExpenseList(data: [expense(cursor ?? "0", noon("2026-10-20"))], nextCursor: cursor == nil ? "1" : nil, totals: [])
        }
        #expect(all.map(\.id) == ["0", "1"])
        await #expect(throws: UserFacingError.self) {
            _ = try await Timeline.loadAll { _ in ExpenseList(data: [], nextCursor: "same", totals: []) }
        }
    }

    @Test func monthGrid() throws {
        let source = CalendarMonth(month: "2026-10", currency: "VND", totalMinor: 24_000, count: 5, days: [
            .init(date: day("2026-10-02"), totalMinor: 24_000, count: 5, representativeMediaId: "13", mediaAssetIds: ["13", "12", "11"]),
        ])
        let grid = try #require(MonthGrid(source, today: day("2026-10-17")))
        #expect(grid.leading == 3 && grid.days.count == 31)
        #expect(grid.days[1].photos == ["13", "12"] && grid.days[1].level == 5)
        #expect(!grid.days[16].isFuture && grid.days[17].isFuture)
        #expect(grid.defaultSelection(today: day("2026-10-17"))?.day.day == 2)
        let empty = CalendarMonth(month: "2026-10", currency: "VND", totalMinor: 0, count: 0, days: [])
        #expect(MonthGrid(empty, today: day("2026-10-17"))?.defaultSelection(today: day("2026-10-17"))?.day.day == 17)
    }
}

struct SearchTests {
    private let today = day("2026-12-15")

    @Test func periodsCoverWholeDays() {
        func range(_ period: SearchFilters.Period) -> [String] {
            let range = SearchFilters(period: period).range(today: today)!
            return [range.from.text, range.to.text]
        }
        #expect(range(.thisMonth) == ["2026-12-01", "2027-01-01"])
        #expect(range(.lastMonth) == ["2026-11-01", "2026-12-01"])
        #expect(range(.last30Days) == ["2026-11-16", "2026-12-16"])
        #expect(range(.custom(day("2026-12-01")...day("2026-12-10"))) == ["2026-12-01", "2026-12-11"])
        #expect(SearchFilters().range(today: today) == nil)
    }

    @Test func queryHasOnlyTheFiltersInUse() {
        let filters = SearchFilters(
            text: "  phở  ", categoryIDs: ["1", "4"], place: .init(key: "pho thin", name: "Phở Thìn"), minAmount: 10_000, photo: .without)
        #expect(filters.query(limit: 0).map { "\($0.name)=\($0.value ?? "")" } == [
            "limit=0", "q=phở", "categoryId=1", "categoryId=4", "merchantKey=pho thin", "minAmountMinor=10000", "hasMedia=false",
        ])
        #expect(SearchFilters().query(limit: 30, cursor: "abc").map(\.name) == ["limit", "cursor"])
    }

    @Test func countsAndResetsTheSheet() {
        var filters = SearchFilters(text: "pho", period: .thisMonth, categoryIDs: ["1", "2"], minAmount: 1, maxAmount: 2, photo: .with)
        #expect(filters.sheetCount == 3 && !filters.isEmpty)
        filters.resetSheet()
        #expect(filters == SearchFilters(text: "pho", period: .thisMonth) && filters.sheetCount == 0)
    }

    @Test func resultButton() {
        let totals = [ExpenseTotal(currency: "VND", totalMinor: 1_200_000, count: 12)]
        let compact = { (total: ExpenseTotal) -> String? in Money.compact(total.totalMinor) }
        #expect(ResultButton(totals, amount: compact).label == "Xem 12 khoản · 1,2tr")
        #expect(ResultButton(totals, amount: { _ in nil }).label == "Xem 12 khoản")
        #expect(ResultButton(totals + [ExpenseTotal(currency: "USD", totalMinor: 5, count: 1)], amount: compact).label == "Xem 13 khoản")
        #expect(!ResultButton([], amount: compact).isEnabled && !ResultButton(nil, amount: compact).isEnabled)
        #expect(ResultButton(nil, failed: true, amount: compact).isEnabled)
    }
}

struct StatisticsTests {
    private let today = day("2026-11-27") // Friday
    private func window(_ period: StatisticsPeriod, _ offset: Int = 0, today: String = "2026-11-27", cycle: Int = 1) -> ReportWindow {
        ReportWindow(period, offset: offset, today: day(today), cycleStartDay: cycle)
    }
    private func bounds(_ window: ReportWindow) -> [String] {
        [window.start, window.end, window.to, window.compareFrom, window.compareTo].map(\.text)
    }

    @Test func windows() {
        #expect(bounds(window(.week)) == ["2026-11-23", "2026-11-30", "2026-11-28", "2026-11-16", "2026-11-21"])
        #expect(window(.week, today: "2026-11-29").start.text == "2026-11-23")
        #expect(bounds(window(.month, -1)) == ["2026-10-01", "2026-11-01", "2026-11-01", "2026-09-01", "2026-10-01"])
        #expect(window(.month, -11).start.text == "2025-12-01" && window(.week, 3).offset == 0)
        #expect(bounds(window(.year)) == ["2026-01-01", "2027-01-01", "2026-11-28", "2025-01-01", "2025-11-28"])
        // February is shorter, so the comparison stops at its end.
        #expect(window(.month, today: "2026-03-31").compareTo.text == "2026-03-01")
    }

    @Test func monthsFollowTheBudgetCycle() {
        let current = window(.month, cycle: 27)
        #expect(bounds(current) == ["2026-11-27", "2026-12-27", "2026-11-28", "2026-10-27", "2026-10-28"])
        #expect(current.cycleKey == "2026-12" && current.title(today: today) == "Tháng 12, 2026")
        #expect(current.caption == "Tháng này · 27/11 – 26/12")
        #expect(window(.month, today: "2026-11-26", cycle: 27).cycleKey == "2026-11")
        #expect(window(.month, -1, cycle: 10).cycleKey == "2026-10")
        #expect(window(.month, cycle: 31).start.text == "2026-11-01")
    }

    @Test func titles() {
        func title(_ offset: Int) -> String { window(.week, offset).title(today: today) }
        #expect(title(0) == "23 – 29 thg 11" && title(-4) == "26 thg 10 – 1 thg 11")
        #expect(title(-47) == "29 thg 12, 2025 – 4 thg 1" && title(-48) == "22 – 28 thg 12, 2025")
        #expect(window(.week, -4).caption == "4 tuần trước" && window(.year, -1).caption == "Năm ngoái")
        #expect(window(.year, -1).title(today: today) == "Năm 2025")
    }

    @Test func offsetOfADay() {
        func offset(_ text: String, _ period: StatisticsPeriod, today: String = "2026-12-21", cycle: Int = 1) -> Int {
            ReportWindow.offset(of: day(text), period, today: day(today), cycleStartDay: cycle)
        }
        #expect(offset("2026-12-14", .week) == -1 && offset("2026-12-20", .week) == -1 && offset("2026-12-21", .week) == 0)
        #expect(offset("2026-12-14", .week, today: "2026-12-29") == -2 && offset("2027-01-04", .week) == 0)
        #expect(offset("2026-11-25", .month, today: "2026-12-25", cycle: 25) == -1)
        #expect(offset("2026-12-01", .month, today: "2027-01-01") == -1 && offset("2025-06-01", .year) == -1)
    }

    @Test func buckets() {
        let week = ChartBucket.all(window(.week), [.init(bucket: "2026-11-25", totalMinor: 45_000, count: 2)], today: today)
        #expect(week.map(\.axisLabel) == ["T2", "T3", "T4", "T5", "T6", "T7", "CN"])
        #expect(week[2].amount == 45_000 && week[2].label == "Thứ Tư, 25/11" && week[4].isCurrent && week.reached.count == 5)
        #expect(week.initialSelection?.id == "2026-11-27")
        let month = ChartBucket.all(window(.month, -9), [], today: today)
        #expect(month.count == 28 && month.map(\.axisLabel).filter { !$0.isEmpty } == ["1", "8", "15", "22"])
        let year = ChartBucket.all(window(.year), [.init(bucket: "2026-03", totalMinor: 900_000, count: 5)], today: today)
        #expect(year.count == 12 && year[2].amount == 900_000 && year[10].isCurrent && year[11].isFuture)
        let past = ChartBucket.all(window(.week, -1), [
            .init(bucket: "2026-11-17", totalMinor: 10_000, count: 1), .init(bucket: "2026-11-19", totalMinor: 90_000, count: 1),
        ], today: today)
        #expect(past.initialSelection?.id == "2026-11-19")
    }

    @Test func comparison() {
        func summary(_ change: Double?, total: MinorAmount = 112_400) -> ComparisonSummary {
            ComparisonSummary(SpendingReport(
                currency: "VND", totalMinor: total, count: 4,
                comparison: .init(from: day("2026-11-17").date, to: day("2026-11-24").date, totalMinor: 100_000, count: 3, changePercent: change),
                series: [], categories: [], insights: []))
        }
        #expect(summary(12.4).text == "↑ 12%" && summary(12.4).detail == "so với 17/11 – 23/11" && summary(12.4).tone == .up)
        #expect(summary(-0.3).tone == .flat && summary(-8).tone == .down)
        #expect(summary(nil).text == "Kỳ trước chưa có chi tiêu")
    }
}

struct BudgetTests {
    private func budget(
        spent: MinorAmount = 85_000, before: MinorAmount = 2_400_000, allowance: MinorAmount? = 120_000, over: MinorAmount = 0,
        state: BudgetToday.State? = .within, limit: MinorAmount? = 3_600_000, categories: [BudgetCategoryLimit] = []
    ) -> Budget {
        Budget(
            month: "2026-12", currency: "VND", isSet: limit != nil, limitMinor: limit, spentMinor: 0,
            cycle: .init(key: "2026-12", startDay: 1, startDate: day("2026-12-01"), endDate: day("2026-12-31")),
            today: .init(date: day("2026-12-22"), daysLeft: 10, spentMinor: spent, spentBeforeTodayMinor: before,
                         allowanceMinor: allowance, overMinor: over, state: state),
            categories: categories)
    }

    @Test func cycleNames() {
        #expect(BudgetText.cycle(.init(key: "2026-12", startDay: 1, startDate: day("2026-12-01"), endDate: day("2026-12-31"))) == "Tháng 12")
        #expect(BudgetText.cycle(.init(key: "2026-12", startDay: 27, startDate: day("2026-11-27"), endDate: day("2026-12-26")))
            == "Tháng 12 · 27/11 – 26/12")
        let previews = [27, 1, 10, 18].map { BudgetText.preview(startDay: $0, today: day("2026-12-18")) }
        #expect(previews == ["Tháng 12: 27/11 – 26/12", "Tháng 12: 1/12 – 31/12", "Tháng 12: 10/12 – 9/1", "Tháng 1: 18/12 – 17/1"])
    }

    @Test func todayPace() throws {
        #expect(TodayPace(nil) == nil && TodayPace(budget(limit: nil)) == nil && TodayPace(budget(allowance: nil)) == nil)
        let within = try #require(TodayPace(budget()))
        #expect(within.tone == .within && abs(within.progress - 85.0 / 120) < 0.001)
        #expect(within.words(dong).detail == "Mức 120.000₫/ngày · còn 10 ngày")
        let over = try #require(TodayPace(budget(spent: 135_000, over: 15_000, state: .over)))
        #expect(over.progress == 1 && over.words(dong).detail == "Vượt 15.000₫ · mức 120.000₫/ngày")
        let all = try #require(TodayPace(budget(before: 3_700_000, allowance: 0, state: .over)))
        #expect(all.tone == .overBudget && all.words(dong).title == "Đã vượt ngân sách tháng 12")
    }

    @Test func categoryLimits() {
        func status(_ spent: MinorAmount, _ limit: MinorAmount = 1_000_000) -> CategoryLimitStatus {
            CategoryLimitStatus(.init(categoryId: "1", limitMinor: limit, spentMinor: spent, remainingMinor: limit - spent))
        }
        #expect(status(300_000).tone == .within && status(300_000).text(dong) == "Còn 700.000₫")
        #expect(status(800_000).tone == .near)
        #expect(status(1_150_000).tone == .over && status(1_150_000).progress == 1 && status(1_150_000).text(dong) == "Vượt 150.000₫")
        func sum(_ limits: MinorAmount..., total: MinorAmount?) -> MinorAmount? {
            budget(limit: total, categories: limits.map { .init(categoryId: $0.text, limitMinor: $0, spentMinor: 0, remainingMinor: $0) })
                .categoryLimitsOverTotal
        }
        #expect(sum(2_000_000, 1_500_000, total: 3_000_000) == 3_500_000)
        #expect(sum(3_000_000, total: 3_000_000) == nil && sum(1, total: nil) == nil)
    }

    @Test func paceFollowsTheServerCycle() {
        var value = budget()
        #expect(BudgetPace(value).daysLeft == 10 && abs(BudgetPace(value).elapsed! - 22.0 / 31) < 0.001)
        #expect(BudgetPace(value).tone(ratio: 0.9) == .ahead && BudgetPace(value).tone(ratio: 0.7) == .on && BudgetPace(value).tone(ratio: 1.2) == .over)
        func limit(_ today: String, _ period: StatisticsPeriod = .week) -> MinorAmount? {
            value.dailyLimit(in: ReportWindow(period, today: day(today)))
        }
        #expect(limit("2026-12-22") == 120_000 && limit("2026-12-02") == 120_000 && limit("2026-11-25") == nil)
        #expect(limit("2026-12-22", .month) == nil)
        value.today = nil
        #expect(BudgetPace(value).elapsed == nil && limit("2026-12-22") == nil)
    }
}

struct OnboardingTests {
    @Test func introShowsOnce() {
        #expect(IntroGate.shouldShow(completedAt: nil, expenseCount: 0, doneOnDevice: false, sharePending: false))
        #expect(!IntroGate.shouldShow(completedAt: Date(), expenseCount: 0, doneOnDevice: false, sharePending: false))
        #expect(!IntroGate.shouldShow(completedAt: nil, expenseCount: 1, doneOnDevice: false, sharePending: false))
        #expect(!IntroGate.shouldShow(completedAt: nil, expenseCount: 0, doneOnDevice: true, sharePending: false))
        #expect(!IntroGate.shouldShow(completedAt: nil, expenseCount: 0, doneOnDevice: false, sharePending: true))
    }

    @Test func checklist() {
        let now = instant("2026-12-18T05:00:00Z")
        func show(_ list: Checklist, dismissed: Bool = false, celebrated: Bool = false, closed: String? = nil) -> Checklist.Presentation {
            list.presentation(dismissedAt: dismissed ? now : nil, celebrated: celebrated, inviteClosedAt: closed.map(instant), now: now)
        }
        let one = Checklist(expenseCount: 1, budgetSet: false, reminderEnabled: false)
        let all = Checklist(expenseCount: 1, budgetSet: true, reminderEnabled: true)
        #expect(Checklist(expenseCount: 2, budgetSet: false, reminderEnabled: true).summary == "Bắt đầu với Billet · 2/3 · Còn: Đặt ngân sách")
        #expect(show(Checklist(expenseCount: 0, budgetSet: false, reminderEnabled: false)) == .full && show(one) == .collapsed)
        #expect(show(all) == .celebrate && show(all, celebrated: true) == .hidden)
        #expect(show(one, dismissed: true) == .budgetInvite && show(all, dismissed: true) == .hidden)
        #expect(show(one, dismissed: true, closed: "2026-12-10T00:00:00Z") == .hidden)
        #expect(show(one, dismissed: true, closed: "2026-11-17T00:00:00Z") == .budgetInvite)
    }
}

struct SuggestionSettingsTests {
    private let choice = DecisionChoice(
        id: "4", kind: "personal", label: "Gửi xe – Tòa A", origin: "learned", status: .enabled, support: 4, version: 1)
    private let rule = ExpenseRule(
        id: "9", origin: "learned", status: .enabled, conditions: .init(choiceId: "4", placeKey: "w3gv2c1"),
        actions: .init(amountMinor: "5000", currency: "VND", categoryId: "2"), confidence: 0.8, version: 3)

    @Test func describesRules() {
        let category = Category(id: "2", name: "Di chuyển", color: "#fff", icon: "car", usageCount: 0, isCustom: false)
        #expect(RuleText.conditions(rule.conditions, choices: [choice], imageTypes: []) == "Khi “Gửi xe – Tòa A” · tại một địa điểm")
        #expect(RuleText.actions(rule.actions, categories: [category]) == "Điền 5.000₫ · Di chuyển")
    }

    @Test func formKeepsThePlaceAndValidates() throws {
        var form = RuleForm(rule)
        form.amount = "6000"
        #expect(try form.input() == RuleForm.Input(conditions: rule.conditions, actions: .init(amountMinor: "6000", currency: "VND", categoryId: "2")))
        var empty = RuleForm()
        #expect(throws: UserFacingError.self) { try empty.input() }
        empty.imageType = "food"
        #expect(throws: UserFacingError.self) { try empty.input() }
        empty.amount = "0"
        #expect(throws: UserFacingError.self) { try empty.input() }
    }
}

struct ShareInboxTests {
    private let inbox = ShareInbox(directory: URL.temporaryDirectory.appending(path: "inbox-\(UUID().uuidString)"))

    @Test func holdsOnePhotoForADay() throws {
        defer { inbox.clear() }
        let now = Date()
        let first = try inbox.store(Data([1]), now: now)
        #expect(inbox.waiting(now: now)?.id == first.id)
        #expect(inbox.waiting(now: now.addingTimeInterval(ShareInbox.lifetime)) == nil)
        let second = try inbox.store(Data([2]), now: now)
        #expect(inbox.waiting(now: now)?.id == second.id)
        inbox.clean(keep: [second])
        #expect(!FileManager.default.fileExists(atPath: inbox.file(first).path))
        inbox.remove(second)
        #expect(inbox.waiting() == nil)
    }

    @Test func ignoresAManifestThatLeavesTheFolder() throws {
        defer { inbox.clear() }
        try inbox.store(Data([1]))
        try inbox.point(to: .init(id: "../escape", receivedAt: Date()))
        #expect(inbox.waiting() == nil)
    }
}

@MainActor
struct AppLockTests {
    /// Biometrics can be blocked while the passcode still works.
    private final class FakeContext: LAContext {
        nonisolated(unsafe) static var biometrics = true
        nonisolated(unsafe) static var succeeds = false
        nonisolated(unsafe) static var prompts = 0
        override func canEvaluatePolicy(_ policy: LAPolicy, error: NSErrorPointer) -> Bool {
            policy == .deviceOwnerAuthentication || Self.biometrics
        }
        override func evaluatePolicy(_ policy: LAPolicy, localizedReason: String, reply: @escaping (Bool, Error?) -> Void) {
            Self.prompts += 1
            reply(Self.succeeds, Self.succeeds ? nil : LAError(.userCancel))
        }
    }

    @Test func staysLockedAndAsksOnlyOncePerReturn() async {
        let keychain = Keychain(service: "test-\(UUID().uuidString)")
        defer { keychain.set(nil, for: "billet.biometric-lock") }
        FakeContext.succeeds = true
        let first = AppLock(keychain: keychain) { FakeContext() }
        #expect(!first.isLocked)
        await first.setEnabled(true)
        #expect(first.isEnabled && !first.isLocked)

        // Too many failed attempts block biometrics; that must not open the app.
        FakeContext.biometrics = false
        FakeContext.succeeds = false
        FakeContext.prompts = 0
        let lock = AppLock(keychain: keychain) { FakeContext() }
        #expect(lock.isEnabled && lock.isLocked && !lock.keepsContent)
        await lock.unlockOnReturn()
        await lock.unlockOnReturn()
        #expect(lock.isLocked && FakeContext.prompts == 1)

        FakeContext.succeeds = true
        #expect(await lock.unlock())
        lock.didEnterBackground(hasContent: true)
        #expect(lock.isLocked && lock.keepsContent)
        await lock.unlockOnReturn()
        #expect(!lock.isLocked && !lock.keepsContent)
    }
}
