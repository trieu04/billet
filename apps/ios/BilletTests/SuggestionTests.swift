import Foundation
import Testing
@testable import Billet

struct SuggestionKeyTests {
    private struct Vectors: Decodable {
        struct Place: Decodable { var latitude: Double; var longitude: Double; var precision: Int; var expected: String }
        struct Merchant: Decodable { var input: String; var expected: String }
        var geohash: [Place]
        var merchantKey: [Merchant]
    }

    /// The server uses the same vectors.
    @Test func matchesTheSharedVectors() throws {
        let vectors: Vectors = try fixture("suggestion-keys")
        for place in vectors.geohash {
            #expect(SuggestionKeys.geohash(latitude: place.latitude, longitude: place.longitude, precision: place.precision) == place.expected)
        }
        for merchant in vectors.merchantKey { #expect((SuggestionKeys.merchant(merchant.input) ?? "") == merchant.expected) }
    }

    @Test func requestLocaleDropsExtensions() {
        #expect(SuggestionEngine.requestLocale("vi_VN") == "vi-VN")
        #expect(SuggestionEngine.requestLocale("vi-VN-u-hc-h23") == "vi-VN")
        #expect(SuggestionEngine.requestLocale("???") == "vi-VN")
    }
}

struct Receipts: Decodable {
    struct Receipt: Decodable {
        struct Line: Decodable { var text: String; var box: [Double]? }
        struct Expected: Decodable { var amount: String?; var date: String?; var merchant: String? }
        var name: String
        var lines: [Line]
        var expected: Expected
        var ocr: [OCRLine] {
            lines.map { line in
                OCRLine(text: line.text, box: line.box.map { CGRect(x: $0[0], y: $0[1], width: $0[2], height: $0[3]) })
            }
        }
    }
    var captureTime: String
    var receipts: [Receipt]
    static let all: Receipts = try! fixture("receipts")
}

struct ReceiptParserTests {
    private let capture = instant(Receipts.all.captureTime)
    private func parse(_ text: String, offset: Int = 420) -> ReceiptParser {
        ReceiptParser(text.components(separatedBy: "\n").map { OCRLine(text: $0) }, captureTime: capture, utcOffset: offset)
    }
    private func amount(_ text: String) -> Int64? { parse(text).amounts.first?.value }
    private func date(_ text: String) -> String? { parse(text).dates.first.map { ISODate.string($0.value) } }
    private func merchant(_ text: String) -> String? { parse(text).merchants.first?.value }

    @Test func readsRealReceipts() {
        for receipt in Receipts.all.receipts {
            let parsed = ReceiptParser(receipt.ocr, captureTime: capture)
            let best = parsed.amounts.first
            if let expected = receipt.expected.amount {
                #expect(best?.value == Int64(expected), "\(receipt.name)")
                #expect((best?.confidence ?? 0) >= 0.8, "\(receipt.name)")
            } else {
                #expect((best?.confidence ?? 0) < 0.8, "\(receipt.name)")
            }
            #expect(parsed.dates.first.map { ISODate.string($0.value) } == receipt.expected.date, "\(receipt.name)")
            if let merchant = receipt.expected.merchant { #expect(parsed.merchants.first?.value == merchant, "\(receipt.name)") }
        }
    }

    @Test(arguments: [
        ("TỔNG CỘNG 58.000", 58_000), ("TỔNG CỘNG: 58,000đ", 58_000), ("TONG CONG 58.000 VND", 58_000),
        ("Tổng cộng 58.000 VNĐ", 58_000), ("THANH TOAN: 1.250.000", 1_250_000), ("Tổng tiền 58000", 58_000),
        ("Tổng tiền: 58.000,00", 58_000), ("Thanh toán 2.500.000₫", 2_500_000), ("TOTAL 120,000", 120_000),
        ("Tổng cộng (3 món) 58.000", 58_000), ("Tổng cộng (đã bao gồm VAT 10%) 110.000", 110_000),
        ("Tổng tiền đã gồm VAT 110.000", 110_000), ("Tổng cộng 60.000\nTổng cộng 58.000", 58_000),
        ("Tổng cộng 60.000\nGiảm giá 2.000\nThanh toán 58.000", 58_000),
    ] as [(String, Int64)])
    func readsAmounts(text: String, expected: Int64) { #expect(amount(text) == expected) }

    @Test(arguments: [
        "Tổng cộng 12,50", "Tổng cộng 500", "Tổng cộng 12.345.678.901",
        "ĐT: 0903.123.456\nNgày 28/10/2026 08:42\nGiảm 10%\nHotline 1900 1234",
    ])
    func rejectsOtherNumbers(text: String) { #expect(parse(text).amounts.isEmpty) }

    @Test func prefersTheTotal() {
        let values = parse("Tạm tính 100.000\nVAT 10% 10.000\nTổng cộng 110.000\nTiền mặt 200.000\nTiền thừa 90.000").amounts.map(\.value)
        #expect(values.first == 110_000)
        #expect(Set(values).isDisjoint(with: [200_000, 90_000, 10_000]))
        #expect((parse("Tạm tính 58.000").amounts.first?.confidence ?? 1) < 0.8)
        let loose = parse("Trà đào 35.000\nBánh 45.000").amounts
        #expect(loose.map(\.value) == [45_000, 35_000] && loose[0].confidence < 0.6)
    }

    @Test func pairsALabelWithItsAmount() {
        let same = parse("Tổng cộng 58.000").amounts[0].confidence, paired = parse("Tổng cộng\n58.000").amounts[0].confidence
        #expect(paired < same && paired >= 0.8)
        let boxes = ReceiptParser([
            OCRLine(text: "Tổng cộng", box: CGRect(x: 0.1, y: 0.5, width: 0.3, height: 0.03)),
            OCRLine(text: "99.000", box: CGRect(x: 0.7, y: 0.2, width: 0.2, height: 0.03)),
            OCRLine(text: "58.000", box: CGRect(x: 0.7, y: 0.5, width: 0.2, height: 0.03)),
        ])
        #expect(boxes.amounts.first?.value == 58_000)
    }

    @Test(arguments: [
        ("Ngày 28/10/2026", "2026-10-28T05:00:00.000Z"), ("28-10-2026", "2026-10-28T05:00:00.000Z"),
        ("28/10/26", "2026-10-28T05:00:00.000Z"), ("28.10.2026", "2026-10-28T05:00:00.000Z"),
        ("Ngày 28/10/2026 08:42", "2026-10-28T01:42:00.000Z"), ("08:42:15 28-10-26", "2026-10-28T01:42:00.000Z"),
        ("Ngay: 28/10/2026 8h05", "2026-10-28T01:05:00.000Z"), ("28/10/2026 08:42 PM", "2026-10-28T13:42:00.000Z"),
        ("Ngay 28 thang 10 nam 2026", "2026-10-28T05:00:00.000Z"), ("2026-10-28 08:42", "2026-10-28T01:42:00.000Z"),
        ("28 / 10 / 2026", "2026-10-28T05:00:00.000Z"), ("31/10/2026", "2026-10-31T03:00:00.000Z"),
        ("01/01/2026\nNgày: 28/10/2026 08:42", "2026-10-28T01:42:00.000Z"),
    ])
    func readsDates(text: String, expected: String) { #expect(date(text) == expected) }

    @Test(arguments: ["31/02/2026", "32/10/2026", "28/13/2026", "Tổng cộng 1.250.000"])
    func rejectsImpossibleDates(text: String) { #expect(date(text) == nil) }

    @Test func honoursTheOffset() {
        #expect(parse("28/10/2026 08:42", offset: 0).dates.first?.value == instant("2026-10-28T08:42:00.000Z"))
        #expect(parse("28/10/26").dates[0].confidence < parse("28/10/2026").dates[0].confidence)
    }

    @Test func findsTheMerchant() {
        #expect(merchant("Highlands Coffee\nHÓA ĐƠN") == "Highlands Coffee")
        #expect(merchant(
            "0903 123 456\nĐT: 028 3822 1234\nMST: 0312345678\n12 Nguyễn Huệ, Quận 1\nĐịa chỉ: Hà Nội\nHÓA ĐƠN THANH TOÁN\n28/10/2026\nCơm Tấm Ba Ghiền")
            == "Cơm Tấm Ba Ghiền")
        #expect(merchant("*** 7-Eleven ***") == "7-Eleven")
        #expect(merchant("Phở 24") == "Phở 24")
        #expect(merchant("0903123456\n58.000\n---") == nil)
        #expect(merchant("12 Nguyễn Huệ Quận 1\n7 Eleven") == "7 Eleven")
        #expect(merchant("STT Tên hàng SL Thành tiền\nCơm gà") == nil)
    }

    @Test func givesOneCandidatePerField() {
        let candidates = parse("Quán Cà Phê\nNgày 28/10/2026 08:42\nTổng cộng 58.000").candidates(generation: 3)
        #expect(candidates.map(\.value) == ["58000", "2026-10-28T01:42:00.000Z", "Quán Cà Phê"])
        #expect(candidates.allSatisfy { $0.generation == 3 && $0.source == .ocr })
        #expect(ReceiptParser([]).candidates(generation: 1).isEmpty)
    }
}

struct RuleEvaluatorTests {
    private func rule(
        _ id: String, _ origin: RuleOrigin = .learned, _ conditions: RuleConditions = .init(choiceId: "a"),
        _ actions: RuleActions = .init(amountMinor: "5000", currency: "VND", categoryId: "transport"),
        confidence: Double = 0.8, updatedAt: String = "2026-10-01T00:00:00.000Z"
    ) -> SuggestionRule {
        SuggestionRule(id: id, origin: origin, conditions: conditions, actions: actions, confidence: confidence, updatedAt: updatedAt)
    }
    private func evaluate(_ rules: [SuggestionRule], _ context: RuleContext = .init(choiceId: "a"), currency: String = "VND") -> [SuggestionCandidate] {
        RuleEvaluator.evaluate(rules, context, generation: 4, currency: currency)
    }

    @Test func everyConditionMustHold() {
        let parking = rule("r", conditions: .init(imageType: "parking_ticket", placeKey: "w3gvk1c"))
        #expect(RuleEvaluator.matches(parking, .init(imageType: "parking_ticket", placeKey: "w3gvk1c")))
        #expect(!RuleEvaluator.matches(parking, .init(imageType: "parking_ticket", placeKey: "other")))
        #expect(!RuleEvaluator.matches(parking, .init(imageType: "parking_ticket")))
        #expect(!RuleEvaluator.matches(rule("r", conditions: .init()), .init(choiceId: "a")))
    }
    private func rule(_ id: String, conditions: RuleConditions) -> SuggestionRule { rule(id, .learned, conditions) }

    @Test func breaksTiesTheSameWayInAnyOrder() {
        let specific = rule("specific", conditions: .init(choiceId: "a", placeKey: "p"))
        #expect(evaluate([rule("general", .user, confidence: 1), specific], .init(choiceId: "a", placeKey: "p")).first?.ruleId == "specific")
        let pairs = [
            (rule("user", .user, confidence: 0.5), rule("learned", confidence: 0.99)),
            (rule("high", confidence: 0.9), rule("low", confidence: 0.7)),
            (rule("newer", updatedAt: "2026-10-20T00:00:00.000Z"), rule("older")),
            (rule("a"), rule("b")),
        ]
        for (winner, loser) in pairs {
            #expect(evaluate([winner, loser]).first?.ruleId == winner.id)
            #expect(evaluate([loser, winner]).first?.ruleId == winner.id)
        }
    }

    @Test func defaultRulesOnlyFillTheCategory() {
        let fallback = rule(
            "d", .default, .init(imageType: "parking_ticket"),
            .init(amountMinor: "9999", currency: "VND", categoryId: "transport", merchant: "Bãi xe"))
        let candidates = evaluate([fallback], .init(imageType: "parking_ticket"))
        #expect(candidates.map(\.field) == [.categoryId] && candidates.first?.source == .defaultRule)
    }

    @Test func usesOnlyValidAmountsInTheCurrency() {
        let coffee = rule("m", .learned, .init(merchantKey: "highlands coffee"), .init(amountMinor: "58000", currency: "VND", merchant: " Highlands "))
        let context = RuleContext(merchantKey: "highlands coffee")
        #expect(evaluate([coffee], context).map(\.value) == ["58000", "Highlands"])
        #expect(evaluate([coffee], context, currency: "USD").map(\.field) == [.merchant])
        #expect(evaluate([rule("bad", .learned, .init(choiceId: "a"), .init(amountMinor: "5.000", currency: "VND"))]).isEmpty)
        #expect(evaluate([rule("bad", .learned, .init(choiceId: "a"), .init(amountMinor: "5000"))]).isEmpty)
    }
}

struct SuggestionDraftTests {
    private static let capture = "2026-10-31T03:00:00.000Z"
    private let thresholds = SuggestionThresholds()
    private func draft(_ candidates: SuggestionCandidate...) -> SuggestionDraft {
        var draft = SuggestionDraft(generation: 1, captureTime: instant(Self.capture))
        draft.merge(candidates, thresholds: thresholds)
        return draft
    }
    private func candidate(
        _ field: SuggestionField, _ source: SuggestionSource, _ value: String, _ confidence: Double = 0.95, generation: Int = 1, rule: String? = nil
    ) -> SuggestionCandidate {
        SuggestionCandidate(id: UUID().uuidString, generation: generation, field: field, value: value, source: source, confidence: confidence, ruleId: rule)
    }

    @Test func startsWithTheCaptureTime() {
        #expect(draft().values == [.occurredAt: Self.capture])
        #expect(!draft().isLocked)
    }

    @Test func strongerSourcesWinInAnyOrder() {
        let strong = candidate(.amountMinor, .ocr, "58000"), weak = candidate(.amountMinor, .personalRule, "5000")
        #expect(draft(weak, strong).values[.amountMinor] == "58000")
        let kept = draft(strong, weak)
        #expect(kept.values[.amountMinor] == "58000" && (kept.suggestions[.amountMinor] ?? []).isEmpty)
        #expect(draft(candidate(.categoryId, .decisionModel, "x"), candidate(.categoryId, .personalRule, "y")).values[.categoryId] == "y")
        #expect(draft(candidate(.amountMinor, .decisionModel, "5000")).values[.amountMinor] == nil)
    }

    @Test(arguments: [
        (SuggestionField.amountMinor, SuggestionSource.ocr, 0.8), (.amountMinor, .personalRule, 0.7),
        (.categoryId, .personalRule, 0.7), (.categoryId, .decisionModel, 0.6),
    ])
    func fillsOnlyFromTheThreshold(field: SuggestionField, source: SuggestionSource, threshold: Double) {
        #expect(draft(candidate(field, source, "5000", threshold)).values[field] == "5000")
        let weak = draft(candidate(field, source, "5000", threshold - 0.01))
        #expect(weak.values[field] == nil && weak.suggestions[field]?.first?.value == "5000")
        #expect(weak.finalProvenance[field] == nil)
    }

    @Test func receiptDatesMustBeRecent() {
        func source(_ offset: TimeInterval) -> SuggestionSource? {
            draft(candidate(.occurredAt, .ocr, ISODate.string(instant(Self.capture).addingTimeInterval(offset)))).machineProvenance(.occurredAt)?.source
        }
        let days = 24.0 * 3600
        #expect(source(-2 * days) == .ocr && source(-30 * days) == .ocr)
        #expect(source(60) == nil && source(-31 * days) == nil)
    }

    @Test func editingLocksEveryField() {
        var edited = draft(candidate(.amountMinor, .personalRule, "5000"))
        edited.edit(.merchant, "Quán A")
        edited.merge([candidate(.amountMinor, .ocr, "58000"), candidate(.categoryId, .personalRule, "food", rule: "r1")], thresholds: thresholds)
        #expect(edited.isLocked && edited.values[.amountMinor] == "5000" && edited.values[.categoryId] == nil)
        let offer = edited.suggestions[.categoryId]!.first!
        let applied = edited.apply(.categoryId, id: offer.id), unknown = edited.apply(.categoryId, id: "missing")
        #expect(applied && !unknown)
        #expect(edited.values[.categoryId] == "food")
        #expect(edited.finalProvenance[.categoryId] == FieldProvenance(source: .personalRule, ruleId: "r1", confidence: 0.95, outcome: .accepted))
    }

    @Test func recordsWhatTheUserDid() {
        let filled = draft(candidate(.amountMinor, .ocr, "58000", 0.9))
        func outcome(_ base: SuggestionDraft, _ field: SuggestionField, _ text: String?) -> FieldOutcome? {
            var copy = base
            copy.edit(field, text)
            return copy.finalProvenance[field]?.outcome
        }
        #expect(outcome(filled, .amountMinor, "60000") == .edited)
        #expect(outcome(filled, .amountMinor, "58000") == .accepted)
        #expect(outcome(filled, .amountMinor, "  ") == .cleared)
        #expect(outcome(draft(), .amountMinor, "45000") == .entered)
        #expect(outcome(draft(), .merchant, nil) == nil)
        #expect(filled.finalProvenance[.amountMinor]?.outcome == .accepted)
        #expect(filled.finalProvenance[.occurredAt] == FieldProvenance(source: .captureTime, outcome: .accepted))
    }

    @Test func ignoresOtherPhotosRepeatsAndGarbage() {
        #expect(draft(candidate(.amountMinor, .ocr, "58000", generation: 2)).values[.amountMinor] == nil)
        let first = candidate(.amountMinor, .ocr, "58000", 0.5)
        #expect(draft(first, first).suggestions[.amountMinor]?.count == 1)
        for value in ["58.000", "-5", "", "0"] { #expect(draft(candidate(.amountMinor, .ocr, value)).suggestions.isEmpty) }
        #expect(draft(candidate(.categoryId, .personalRule, "food", .nan)).values[.categoryId] == nil)
        #expect(draft(candidate(.occurredAt, .ocr, "tomorrow")).values[.occurredAt] == Self.capture)
    }

    @Test func namesEverySource() {
        let choices = [SuggestionChoice(id: "c1", label: "Gửi xe – Tòa A")]
        #expect(SourceLabel.text(.ocr, choiceId: nil, choices: choices) == "Từ hóa đơn")
        #expect(SourceLabel.text(.personalRule, choiceId: "c1", choices: choices) == "Như lần trước: Gửi xe – Tòa A")
        #expect(SourceLabel.text(.personalRule, choiceId: nil, choices: choices) == "Như lần trước")
        #expect(SourceLabel.text(.user, choiceId: nil, choices: choices) == nil)
    }
}

/// Every branch waits until the test answers it; the clock only moves when told to.
private final class Harness: @unchecked Sendable {
    final class Reply<Value: Sendable>: @unchecked Sendable {
        private let lock = NSLock()
        private var value: Value??
        private var waiting: [CheckedContinuation<Value?, Never>] = []
        private(set) var calls = 0
        func answer(_ value: Value?) {
            let waiting = lock.withLock {
                self.value = .some(value)
                defer { self.waiting = [] }
                return self.waiting
            }
            waiting.forEach { $0.resume(returning: value) }
        }
        func wait() async -> Value? {
            await withCheckedContinuation { continuation in
                let ready: Value?? = lock.withLock {
                    calls += 1
                    if value == nil { waiting.append(continuation) }
                    return value
                }
                if let ready { continuation.resume(returning: ready) }
            }
        }
    }

    let start = instant(Receipts.all.captureTime)
    let ocr = Reply<[OCRLine]>(), image = Reply<Data>(), decision = Reply<InferenceResult>(), place = Reply<String>()
    let budget = Reply<Bool>(), placeTimeout = Reply<Bool>()
    var elapsed: TimeInterval = 0
    var sentPlace: String??
    var sentProviders: [String]?

    func services() -> SuggestionServices {
        SuggestionServices(
            recognizeText: { _ in await self.ocr.wait() }, compress: { _, _ in await self.image.wait() },
            decide: { _, providers, place, _ in
                self.sentProviders = providers
                self.sentPlace = .some(place)
                return await self.decision.wait()
            },
            placeKey: { await self.place.wait() }, now: { self.start.addingTimeInterval(self.elapsed) },
            sleep: { duration in _ = await (duration == SuggestionSession.placeKeyTimeout ? self.placeTimeout : self.budget).wait() })
    }
}

@MainActor
struct PhotoConsentTests {
    /// Nothing listens here, so the engine only has what is on the device.
    private let api = APIClient(baseURL: URL(string: "http://127.0.0.1:9/api/v1")!, tokens: KeychainTokenStore(keychain: Keychain(service: "vn.devt.billet.tests")))

    @Test func remembersTheAnswerOfEachAccount() async throws {
        let suite = "photo-consent-\(UUID().uuidString)"
        let defaults = try #require(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        func engine() -> SuggestionEngine {
            SuggestionEngine(api: api, directory: .temporaryDirectory.appending(path: suite), defaults: defaults)
        }
        let google = PhotoQuestion(providers: [.google]), openAI = PhotoQuestion(providers: [.openAI])
        let first = engine()
        first.answer(google, true)
        #expect(first.consents.isEmpty, "Nobody is signed in")
        await first.load(userID: "1")
        #expect(first.consents.isEmpty)
        first.answer(google, true)
        first.answer(openAI, false)
        #expect(first.consents == ["google": true, "openai": false])
        await first.load(userID: "2")
        #expect(first.consents.isEmpty)
        first.answer(google, false)
        first.clear()
        #expect(first.consents.isEmpty)

        let second = engine()
        await second.load(userID: "1")
        #expect(second.consents == ["google": true, "openai": false])
        await second.load(userID: "2")
        #expect(second.consents == ["google": false])
    }

    @Test func readsWhoReceivesPhotos() throws {
        func providers(_ field: String, decision: Bool = true) throws -> [DecisionProvider] {
            let json = """
                {"imageTypes":[],"choices":[],"rules":[],"defaultRules":[],\(field)
                "thresholds":{"ocrAmount":0.8,"personalRule":0.7,"decisionCategory":0.6},
                "decisionImage":{"maxEdgePx":1024,"quality":0.6,"retryQuality":0.45,"targetBytes":150000,"maxBytes":400000},
                "features":{"suggestions":true,"ruleLearning":true,"location":false,"decision":\(decision)}}
                """
            return try JSONDecoder.billet.decode(SuggestionSnapshot.self, from: Data(json.utf8)).decisionProviders
        }
        let google = #""decisionProviders":[{"id":"google","name":"Google AI Studio"},{"id":"nameless"}],"#
        #expect(try providers(google) == [.google])
        #expect(try providers(google, decision: false).isEmpty)
        #expect(try providers("").isEmpty, "An older server does not say")
        #expect([DecisionProvider.google, .openAI].names == "Google AI Studio và OpenAI")
    }
}

private extension DecisionProvider {
    static let google = DecisionProvider(id: "google", name: "Google AI Studio")
    static let openAI = DecisionProvider(id: "openai", name: "OpenAI")
}

@MainActor
struct SuggestionSessionTests {
    private let harness = Harness()
    private let parking = InferenceResult(
        id: "77", status: .succeeded, imageType: .init(id: "parking_ticket", confidence: 0.93), personalChoice: .init(id: "c", confidence: 0.85))
    private nonisolated static let parkingRule = SuggestionRule(
        id: "r", origin: .learned, conditions: .init(choiceId: "c"), actions: .init(amountMinor: "5000", currency: "VND", categoryId: "transport"),
        confidence: 0.8)

    private func session(
        rules: [SuggestionRule] = [parkingRule], features: SuggestionFeatures = .init(suggestions: true),
        providers: [DecisionProvider] = [.google], consents: [String: Bool] = ["google": true],
        waited: TimeInterval = 0
    ) -> SuggestionSession {
        let snapshot = SuggestionSnapshot(
            rules: rules, decisionImage: .init(maxEdgePx: 1024, quality: 0.6, retryQuality: 0.45, targetBytes: 150_000, maxBytes: 400_000),
            decisionProviders: providers, features: features)
        return SuggestionSession(
            generation: 1, photo: URL(filePath: "/photo.jpg"), capturedAt: harness.start.addingTimeInterval(-waited), snapshot: snapshot,
            consents: consents, services: harness.services())
    }

    private func until(_ condition: () -> Bool) async {
        for _ in 0..<500 where !condition() { try? await Task.sleep(for: .milliseconds(4)) }
        #expect(condition())
    }
    /// Lets late answers arrive before checking that nothing happened.
    private func settle() async { try? await Task.sleep(for: .milliseconds(60)) }

    @Test func mergesTheReceiptAndTheDecision() async {
        let session = session()
        session.start()
        harness.ocr.answer(Receipts.all.receipts.first { $0.name.hasPrefix("parking ticket") }!.ocr)
        await until { session.ocr == .done }
        #expect(session.draft.values[.merchant] == "BÃI GIỮ XE TÒA A")
        harness.image.answer(Data([1]))
        harness.decision.answer(parking)
        await until { session.decision == .done }
        #expect(session.draft.values[.amountMinor] == "5000" && session.draft.values[.categoryId] == "transport")
        #expect(session.location == .skipped)
        let payload = session.savePayload
        #expect(payload?.inferenceId == "77" && payload?.imageType == "parking_ticket" && payload?.personalChoiceId == "c")
        #expect(payload?.merchantKey == "bai giu xe toa a")
        #expect(payload?.fieldProvenance["amountMinor"]?.outcome == .accepted)
        session.cancel()
    }

    @Test func doesNothingWhenSuggestionsAreOff() async {
        let session = session(features: .init(suggestions: false))
        session.start()
        await settle()
        #expect(session.status == .ended && harness.ocr.calls == 0 && harness.image.calls == 0)
        session.edit(.amountMinor, "12000")
        #expect(session.draft.values[.amountMinor] == "12000")
    }

    @Test func keepsThePhotoUntilTheUserAgrees() async {
        let session = session(consents: [:])
        #expect(session.question == nil)
        session.start()
        #expect(session.question == PhotoQuestion(providers: [.google]))
        harness.ocr.answer([OCRLine(text: "Tổng cộng 58.000")])
        await until { session.ocr == .done }
        await settle()
        #expect(harness.image.calls == 0 && harness.decision.calls == 0)

        // Reading the question took longer than the whole budget.
        harness.elapsed = 60
        session.answer(PhotoQuestion(providers: [.google]), true)
        #expect(session.question == nil && session.status == .active)
        harness.image.answer(Data([1]))
        harness.decision.answer(parking)
        await until { session.decision == .done }
        #expect(session.draft.values[.categoryId] == "transport")
        session.cancel()
    }

    @Test func readsOnTheDeviceAfterARefusal() async {
        let session = session(consents: [:])
        session.start()
        session.answer(PhotoQuestion(providers: [.google]), false)
        session.answer(PhotoQuestion(providers: [.google]), true)
        harness.ocr.answer([OCRLine(text: "Tổng cộng 58.000")])
        await until { session.ocr == .done && session.decision == .skipped }
        await settle()
        #expect(session.question == nil && session.draft.values[.amountMinor] == "58000")
        #expect(harness.image.calls == 0 && harness.decision.calls == 0)
        session.cancel()
    }

    @Test(arguments: [
        (SuggestionFeatures(suggestions: true), ["google": false]),
        (SuggestionFeatures(suggestions: true, decision: false), [:]),
        (SuggestionFeatures(suggestions: false), [:]),
    ])
    func asksOnlyWhenAPhotoWouldBeSent(features: SuggestionFeatures, consents: [String: Bool]) async {
        let session = session(features: features, consents: consents)
        session.start()
        await settle()
        #expect(session.question == nil && harness.image.calls == 0 && harness.decision.calls == 0)
        session.cancel()
    }

    @Test(arguments: [(true, ["google", "openai"]), (false, ["google"])])
    func asksAgainAboutANewProvider(allowed: Bool, sent: [String]) async {
        let session = session(providers: [.google, .openAI])
        session.start()
        let question = PhotoQuestion(providers: [.openAI], allowed: [.google])
        #expect(session.question == question)
        harness.image.answer(Data([1]))
        await settle()
        #expect(harness.decision.calls == 0)
        // An answer about someone else does not release the photo.
        session.answer(PhotoQuestion(providers: [.google]), true)
        #expect(session.question == question)
        session.answer(question, allowed)
        harness.decision.answer(parking)
        await until { session.decision == .done }
        #expect(harness.sentProviders == sent)
        session.cancel()
    }

    @Test func ignoresTheConsentForAReplacedProvider() async {
        let session = session(providers: [.openAI])
        session.start()
        await settle()
        #expect(session.question == PhotoQuestion(providers: [.openAI]) && harness.image.calls == 0)
        session.cancel()
    }

    @Test func droppingThePhotoWithdrawsTheQuestion() async {
        let session = session(consents: [:])
        session.start()
        session.cancel()
        session.answer(PhotoQuestion(providers: [.google]), true)
        await settle()
        #expect(session.question == nil && harness.image.calls == 0)
    }

    @Test func readsASharedPhotoThatWaited() async {
        let session = session(waited: 3600)
        session.start()
        harness.ocr.answer([OCRLine(text: "Tổng cộng 58.000")])
        await until { session.ocr == .done }
        #expect(session.draft.values[.amountMinor] == "58000")
        session.cancel()
    }

    @Test func endsWithTheBudget() async {
        let session = session()
        session.start()
        harness.image.answer(Data([1]))
        await until { harness.decision.calls == 1 }
        harness.budget.answer(true)
        await until { session.status == .ended }
        harness.decision.answer(parking)
        harness.ocr.answer([OCRLine(text: "Tổng cộng 58.000")])
        await settle()
        #expect(session.draft.values[.amountMinor] == nil && session.savePayload?.inferenceId == nil)
    }

    @Test func keepsThePhotoWhenLittleTimeIsLeft() async {
        let session = session()
        session.start()
        harness.elapsed = SuggestionSession.budget - SuggestionSession.minimumDecisionBudget + 0.01
        harness.image.answer(Data([1]))
        await until { session.decision == .failed }
        #expect(harness.decision.calls == 0)
        session.cancel()
    }

    @Test func cancelDiscardsLateResults() async {
        let session = session()
        session.start()
        await until { harness.ocr.calls == 1 }
        session.cancel()
        harness.ocr.answer([OCRLine(text: "Tổng cộng 58.000")])
        await settle()
        #expect(session.status == .cancelled && session.draft.values[.amountMinor] == nil)
    }

    @Test func offersInsteadOfFillingAfterAnEdit() async {
        let session = session()
        session.start()
        session.edit(.amountMinor, "4000")
        harness.image.answer(Data([1]))
        harness.decision.answer(parking)
        await until { session.decision == .done }
        #expect(session.draft.values[.amountMinor] == "4000" && session.draft.values[.categoryId] == nil)
        #expect(session.draft.suggestions[.categoryId]?.first?.value == "transport")
        session.cancel()
    }

    @Test func waitsForThePlaceOnlySoLong() async {
        let place = SuggestionRule(id: "p", origin: .user, conditions: .init(placeKey: "w3gv2c1"), actions: .init(categoryId: "home"), confidence: 0.9)
        let session = session(rules: [place], features: .init(suggestions: true, location: true))
        session.start()
        harness.image.answer(Data([1]))
        await settle()
        #expect(harness.decision.calls == 0)
        harness.placeTimeout.answer(true)
        await until { harness.decision.calls == 1 }
        #expect(harness.sentPlace == .some(nil))
        harness.place.answer("w3gv2c1")
        await until { session.draft.values[.categoryId] == "home" }
        #expect(session.savePayload?.placeKey == "w3gv2c1")
        session.cancel()
    }
}
