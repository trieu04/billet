import Foundation

/// A machine value that is offered but not written into the draft.
struct PendingSuggestion: Equatable, Identifiable {
    var id: String
    var source: SuggestionSource
    var value: String
    var confidence: Double
    var ruleId: String?
    var choiceId: String?
}

/// The expense being reviewed: its values, where each came from, and what else could be used.
///
/// Machine values arrive in any order, so each field has a fixed source priority. Once the user
/// touched anything, machine values are only offered and never written.
struct SuggestionDraft: Equatable {
    static let ocrDateWindow: TimeInterval = 30 * 24 * 60 * 60

    /// Candidates of any other generation belong to another photo and are ignored.
    let generation: Int
    /// When the photo was taken; also the default time of the expense.
    let captureTime: String
    /// Set by the first edit, clear or selection. Focus alone does not count.
    private(set) var isLocked = false
    private(set) var values: [SuggestionField: String]
    private(set) var provenance: [SuggestionField: FieldProvenance]
    /// Offers per field, best first.
    private(set) var suggestions: [SuggestionField: [PendingSuggestion]] = [:]
    private var processed: Set<String> = []

    init(generation: Int, captureTime: Date) {
        self.generation = generation
        self.captureTime = ISODate.string(captureTime)
        values = [.occurredAt: self.captureTime]
        provenance = [.occurredAt: FieldProvenance(source: .captureTime, outcome: .prefilled)]
    }

    // MARK: Priority

    private static func sources(_ field: SuggestionField) -> [SuggestionSource] {
        switch field {
        case .amountMinor: [.user, .ocr, .personalRule, .defaultRule]
        case .occurredAt: [.user, .ocr, .captureTime]
        case .merchant: [.user, .ocr, .personalRule]
        case .categoryId: [.user, .personalRule, .decisionModel, .defaultRule]
        }
    }

    /// Higher is stronger; `nil` when the source can never fill the field.
    static func priority(_ field: SuggestionField, _ source: SuggestionSource) -> Int? {
        let order = sources(field)
        return order.firstIndex(of: source).map { order.count - $0 }
    }

    static func threshold(
        _ field: SuggestionField, _ source: SuggestionSource, _ thresholds: SuggestionThresholds
    ) -> Double {
        switch source {
        case .ocr:
            switch field {
            case .amountMinor: thresholds.ocrAmount
            case .occurredAt: SuggestionThresholds.ocrDate
            default: SuggestionThresholds.ocrMerchant
            }
        case .personalRule: thresholds.personalRule
        case .decisionModel: thresholds.decisionCategory
        case .defaultRule: SuggestionThresholds.defaultRule
        case .captureTime, .user: 0
        }
    }

    // MARK: Machine values

    mutating func merge(_ candidates: [SuggestionCandidate], thresholds: SuggestionThresholds) {
        for candidate in candidates { merge(candidate, thresholds) }
    }

    private mutating func merge(_ candidate: SuggestionCandidate, _ thresholds: SuggestionThresholds) {
        let field = candidate.field
        guard candidate.generation == generation, !processed.contains(candidate.id),
              candidate.source != .user,
              let priority = Self.priority(field, candidate.source), candidate.confidence.isFinite,
              let value = Self.normalize(field, candidate.value)
        else { return }
        processed.insert(candidate.id)

        let current = values[field]
        let currentSource = current == nil ? nil : provenance[field]?.source
        if isLocked || currentSource == .user {
            offer(candidate, value, priority)
            return
        }
        let currentPriority = currentSource.flatMap { Self.priority(field, $0) } ?? -1
        guard priority >= currentPriority else { return }

        let qualifies = candidate.confidence >= Self.threshold(field, candidate.source, thresholds)
            && isDateAllowed(candidate, value)
        if qualifies, current == nil || priority > currentPriority {
            prefill(candidate, value, priority)
        } else if value != current {
            // Too weak, or equal to the source already used: leave it one tap away.
            offer(candidate, value, priority)
        }
    }

    private static func normalize(_ field: SuggestionField, _ raw: String) -> String? {
        guard let value = raw.nonBlank else { return nil }
        switch field {
        case .amountMinor: return value.wholeMatch(of: /[1-9][0-9]*/) == nil ? nil : value
        case .occurredAt: return ISODate.parse(value).map(ISODate.string)
        default: return value
        }
    }

    /// A date read from a receipt only fills the form when it is recent and not in the future.
    private func isDateAllowed(_ candidate: SuggestionCandidate, _ value: String) -> Bool {
        guard candidate.field == .occurredAt, candidate.source == .ocr else { return true }
        guard let time = ISODate.parse(value), let capture = ISODate.parse(captureTime) else { return false }
        return time <= capture && time >= capture.addingTimeInterval(-Self.ocrDateWindow)
    }

    private mutating func prefill(_ candidate: SuggestionCandidate, _ value: String, _ priority: Int) {
        let field = candidate.field
        values[field] = value
        provenance[field] = FieldProvenance(
            source: candidate.source, ruleId: candidate.ruleId, choiceId: candidate.choiceId,
            confidence: candidate.confidence, outcome: .prefilled)
        // Weaker alternatives are noise now; stronger ones stay available.
        suggestions[field]?.removeAll {
            $0.value == value || (Self.priority(field, $0.source) ?? -1) <= priority
        }
        refreshSuggested()
    }

    private mutating func offer(_ candidate: SuggestionCandidate, _ value: String, _ priority: Int) {
        let field = candidate.field
        guard values[field] != value else { return }
        func rank(_ item: PendingSuggestion) -> Int { Self.priority(field, item.source) ?? -1 }
        var list = suggestions[field] ?? []
        if let same = list.first(where: { $0.value == value }), rank(same) >= priority { return }
        list.removeAll { $0.value == value }
        list.append(PendingSuggestion(
            id: candidate.id, source: candidate.source, value: value, confidence: candidate.confidence,
            ruleId: candidate.ruleId, choiceId: candidate.choiceId))
        suggestions[field] = list.enumerated().sorted { a, b in
            if rank(a.element) != rank(b.element) { return rank(a.element) > rank(b.element) }
            if a.element.confidence != b.element.confidence {
                return a.element.confidence > b.element.confidence
            }
            return a.offset < b.offset
        }.map(\.element)
        refreshSuggested()
    }

    // MARK: User

    /// The user typed, chose or cleared a value. Blank text clears the field.
    mutating func edit(_ field: SuggestionField, _ text: String?) {
        let value = text?.nonBlank
        let current = values[field]
        let previous = provenance[field]
        let hadMachineValue = current != nil && previous != nil && previous?.source != .user
        isLocked = true
        values[field] = value
        if value == nil {
            if current != nil { provenance[field] = FieldProvenance(source: .user, outcome: .cleared) }
        } else if hadMachineValue, value == current {
            provenance[field]?.outcome = .accepted
        } else {
            let edited = hadMachineValue || (previous?.source == .user && previous?.outcome == .edited)
            provenance[field] = FieldProvenance(source: .user, outcome: edited ? .edited : .entered)
        }
        suggestions[field]?.removeAll { $0.value == value }
        refreshSuggested()
    }

    /// The user tapped an offer. Returns false when it no longer exists.
    @discardableResult
    mutating func apply(_ field: SuggestionField, id: String) -> Bool {
        guard let offer = suggestions[field]?.first(where: { $0.id == id }) else { return false }
        isLocked = true
        values[field] = offer.value
        provenance[field] = FieldProvenance(
            source: offer.source, ruleId: offer.ruleId, choiceId: offer.choiceId,
            confidence: offer.confidence, outcome: .accepted)
        suggestions[field]?.removeAll { $0.value == offer.value }
        refreshSuggested()
        return true
    }

    /// An empty field with an offer reports it as `suggested`; any other state wins.
    private mutating func refreshSuggested() {
        for field in SuggestionField.allCases where values[field] == nil {
            if let entry = provenance[field], entry.outcome != .suggested { continue }
            provenance[field] = suggestions[field]?.first.map {
                FieldProvenance(source: $0.source, ruleId: $0.ruleId, choiceId: $0.choiceId,
                                confidence: $0.confidence, outcome: .suggested)
            }
        }
    }

    // MARK: Results

    /// What to send when saving: untouched machine values count as accepted.
    var finalProvenance: [SuggestionField: FieldProvenance] {
        provenance.compactMapValues { entry in
            switch entry.outcome {
            case .suggested: return nil
            case .prefilled:
                var accepted = entry
                accepted.outcome = .accepted
                return accepted
            default: return entry
            }
        }
    }

    /// Where the current value came from, when a machine filled it.
    func machineProvenance(_ field: SuggestionField) -> FieldProvenance? {
        guard values[field] != nil, let entry = provenance[field],
              entry.source != .user, entry.source != .captureTime,
              entry.outcome == .prefilled || entry.outcome == .accepted
        else { return nil }
        return entry
    }
}

enum SourceLabel {
    /// `Từ hóa đơn`, `Như lần trước: Gửi xe`… or `nil` for the user's own values.
    static func text(_ source: SuggestionSource?, choiceId: String?, choices: [SuggestionChoice]) -> String? {
        switch source {
        case .ocr: return "Từ hóa đơn"
        case .personalRule:
            guard let label = choices.first(where: { $0.id == choiceId })?.label.nonBlank else {
                return "Như lần trước"
            }
            return "Như lần trước: \(label)"
        case .defaultRule: return "Gợi ý mặc định"
        case .decisionModel: return "Gợi ý"
        case .user, .captureTime, nil: return nil
        }
    }
}
