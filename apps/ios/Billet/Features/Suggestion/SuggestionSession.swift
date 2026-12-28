import Foundation
import Observation

/// What a photo session needs from the outside. Tests pass fakes.
struct SuggestionServices {
    /// Lines on the photo, or `nil` when they could not be read.
    var recognizeText: @Sendable (URL) async -> [OCRLine]?
    /// A small copy without metadata, or `nil` when it cannot be made small enough.
    var compress: @Sendable (URL, DecisionImageConfig) async -> Data?
    /// Only the named providers may receive the image. `nil` on any failure. The session never retries.
    var decide: @Sendable (_ image: Data, _ providers: [String], _ placeKey: String?, _ deadline: Duration) async -> InferenceResult?
    /// `nil` unless the location permission was granted before.
    var placeKey: @Sendable () async -> String?
    var now: @Sendable () -> Date = { Date() }
    var sleep: @Sendable (Duration) async -> Void = { try? await Task.sleep(for: $0) }

    /// For manual entries and sample photos.
    static let none = SuggestionServices(
        recognizeText: { _ in nil }, compress: { _, _ in nil }, decide: { _, _, _, _ in nil }, placeKey: { nil })
}

/// Suggestions for one photo. Text recognition, the decision request and the place key run side by
/// side and feed one draft, within a budget counted from the moment the app has the photo: a shared
/// one may have waited for hours. The decision request is the only thing that sends the photo to an
/// AI provider, and it needs consent.
@MainActor @Observable
final class SuggestionSession {
    static let budget = 8.0
    /// The server skips the model below this, so the photo is not sent.
    static let minimumDecisionBudget = 1.0
    static let placeKeyTimeout = Duration.milliseconds(1500)
    /// A rule can fill the merchant, which can match further rules.
    private static let maximumRulePasses = 3

    enum Status { case active, ended, cancelled }
    enum Branch { case idle, pending, done, failed, skipped }

    private(set) var status: Status = .active
    private(set) var draft: SuggestionDraft
    private(set) var inference: InferenceResult?
    private(set) var placeKey: String?
    private(set) var ocr: Branch = .idle
    private(set) var decision: Branch = .idle
    private(set) var location: Branch = .idle
    /// Set while the photo waits for the user's word on sending it to an AI provider.
    private(set) var question: PhotoQuestion?

    /// True for a real photo, whose provenance is saved with the expense.
    @ObservationIgnored let hasPhoto: Bool
    @ObservationIgnored private let photo: URL?
    @ObservationIgnored private let capturedAt: Date
    @ObservationIgnored private let snapshot: SuggestionSnapshot?
    @ObservationIgnored private let services: SuggestionServices
    @ObservationIgnored private let gate = PlaceGate()
    @ObservationIgnored private var consents: [String: Bool]
    @ObservationIgnored private var budgetStart: Date
    @ObservationIgnored private var started = false
    @ObservationIgnored private var tasks: [Task<Void, Never>] = []
    @ObservationIgnored private var lastContext: RuleContext?

    /// `consents` are the answers by provider id. The session waits for the ones that are missing.
    init(
        generation: Int = 0, photo: URL?, capturedAt: Date, snapshot: SuggestionSnapshot?,
        consents: [String: Bool] = [:], services: SuggestionServices
    ) {
        self.photo = photo
        hasPhoto = photo != nil
        self.capturedAt = capturedAt
        budgetStart = services.now()
        self.snapshot = snapshot
        self.consents = consents
        self.services = services
        draft = SuggestionDraft(generation: generation, captureTime: capturedAt)
    }

    static func manual(capturedAt: Date) -> SuggestionSession {
        SuggestionSession(photo: nil, capturedAt: capturedAt, snapshot: nil, services: .none)
    }

    var isPending: Bool { status == .active && (ocr == .pending || decision == .pending) }
    var choices: [SuggestionChoice] { snapshot?.choices ?? [] }

    func sourceLabel(_ field: SuggestionField) -> String? {
        let entry = draft.machineProvenance(field)
        return SourceLabel.text(entry?.source, choiceId: entry?.choiceId, choices: choices)
    }

    func label(_ suggestion: PendingSuggestion) -> String? {
        SourceLabel.text(suggestion.source, choiceId: suggestion.choiceId, choices: choices)
    }

    // MARK: Lifecycle

    /// Starts the work once the photo is on screen. Further calls do nothing.
    func start() {
        guard !started, status == .active else { return }
        started = true
        guard let photo, let snapshot, snapshot.features.suggestions, remaining > 0 else {
            stop(.ended)
            return
        }
        applyRules()
        runLocation(snapshot)
        tasks.append(Task { [weak self] in await self?.runOCR(photo) })
        let unanswered = snapshot.decisionProviders.filter { consents[$0.id] == nil }
        if unanswered.isEmpty {
            runBudget(photo, snapshot)
        } else {
            question = PhotoQuestion(providers: unanswered, allowed: allowedProviders)
        }
    }

    /// Reading the question takes longer than the budget, which therefore starts with the answer.
    func answer(_ question: PhotoQuestion, _ allowed: Bool) {
        guard self.question == question, let photo, let snapshot else { return }
        self.question = nil
        for provider in question.providers { consents[provider.id] = allowed }
        budgetStart = services.now()
        runBudget(photo, snapshot)
    }

    private var allowedProviders: [DecisionProvider] {
        snapshot?.decisionProviders.filter { consents[$0.id] == true } ?? []
    }

    private var remaining: Double { Self.budget - services.now().timeIntervalSince(budgetStart) }

    private func runBudget(_ photo: URL, _ snapshot: SuggestionSnapshot) {
        let services = services, remaining = remaining
        tasks.append(Task { [weak self] in
            await services.sleep(.seconds(remaining))
            if !Task.isCancelled { self?.stop(.ended) }
        })
        tasks.append(Task { [weak self] in await self?.runDecision(photo, snapshot) })
    }

    /// The expense was saved: stop accepting results.
    func finish() { stop(.ended) }
    /// The photo was dropped: stop, and discard whatever still arrives.
    func cancel() { stop(.cancelled) }

    private func stop(_ next: Status) {
        guard status == .active else { return }
        status = next
        question = nil
        tasks.forEach { $0.cancel() }
        tasks = []
        func settle(_ branch: Branch) -> Branch { branch == .pending || branch == .idle ? .skipped : branch }
        ocr = settle(ocr)
        decision = settle(decision)
        location = settle(location)
    }

    // MARK: User

    func edit(_ field: SuggestionField, _ value: String?) {
        draft.edit(field, value)
        if status == .active { applyRules() }
    }

    func apply(_ field: SuggestionField, id: String) {
        if draft.apply(field, id: id), status == .active { applyRules() }
    }

    // MARK: Branches

    private func runOCR(_ photo: URL) async {
        ocr = .pending
        let lines = await services.recognizeText(photo)
        guard status == .active else { return }
        guard let lines else {
            ocr = .failed
            return
        }
        merge(ReceiptParser(lines, captureTime: capturedAt).candidates(generation: draft.generation))
        ocr = .done
    }

    private func runLocation(_ snapshot: SuggestionSnapshot) {
        let gate = gate
        guard snapshot.features.location else {
            location = .skipped
            gate.open(nil)
            return
        }
        location = .pending
        let services = services
        tasks.append(Task { [weak self] in
            let key = await services.placeKey()
            defer { gate.open(key) }
            guard let self, self.status == .active else { return }
            guard let key else {
                self.location = .failed
                return
            }
            self.placeKey = key
            self.location = .done
            self.applyRules()
        })
        tasks.append(Task {
            await services.sleep(Self.placeKeyTimeout)
            gate.open(nil)
        })
    }

    private func runDecision(_ photo: URL, _ snapshot: SuggestionSnapshot) async {
        let providers = allowedProviders.map(\.id)
        guard !providers.isEmpty else {
            decision = .skipped
            return
        }
        decision = .pending
        async let compressed = services.compress(photo, snapshot.decisionImage)
        let place = await gate.value()
        let image = await compressed
        guard status == .active else { return }
        let remaining = remaining
        guard let image, remaining >= Self.minimumDecisionBudget else {
            decision = .failed
            return
        }
        let result = await services.decide(image, providers, place, .milliseconds(Int64(remaining * 1000)))
        guard status == .active else { return }
        inference = result
        guard let result, result.status == .succeeded else {
            decision = .failed
            return
        }
        merge(result.candidates(generation: draft.generation))
        decision = .done
    }

    private func merge(_ candidates: [SuggestionCandidate]) {
        draft.merge(candidates, thresholds: snapshot?.thresholds ?? .init())
        applyRules()
    }

    /// Evaluates the rules again whenever something they depend on has changed.
    private func applyRules() {
        guard let snapshot else { return }
        let rules = snapshot.rules + snapshot.defaultRules
        for _ in 0..<Self.maximumRulePasses {
            let context = RuleContext(
                inference, placeKey: placeKey, merchantKey: SuggestionKeys.merchant(draft.values[.merchant]))
            guard context != lastContext else { return }
            lastContext = context
            draft.merge(
                RuleEvaluator.evaluate(rules, context, generation: draft.generation),
                thresholds: snapshot.thresholds)
        }
    }

    // MARK: Saving

    /// Extra fields for `POST /expenses`.
    struct SavePayload: Equatable {
        var inferenceId: String?
        var imageType: String?
        var personalChoiceId: String?
        var placeKey: String?
        var merchantKey: String?
        var fieldProvenance: [String: FieldProvenance]
    }

    var savePayload: SavePayload? {
        guard hasPhoto else { return nil }
        let known = inference?.status == .succeeded ? inference : nil
        return SavePayload(
            inferenceId: known?.id, imageType: known?.imageType?.id,
            personalChoiceId: known?.personalChoice?.id, placeKey: placeKey,
            merchantKey: SuggestionKeys.merchant(draft.values[.merchant]),
            fieldProvenance: Dictionary(uniqueKeysWithValues: draft.finalProvenance.map { ($0.key.rawValue, $0.value) }))
    }
}

/// Hands the place key to the decision request, or nothing once the wait is over.
@MainActor
private final class PlaceGate {
    private var result: String??
    private var waiting: [CheckedContinuation<String?, Never>] = []

    func open(_ key: String?) {
        guard result == nil else { return }
        result = .some(key)
        waiting.forEach { $0.resume(returning: key) }
        waiting = []
    }

    func value() async -> String? {
        if let result { return result }
        return await withCheckedContinuation { waiting.append($0) }
    }
}
