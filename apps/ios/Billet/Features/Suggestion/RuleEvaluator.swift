import Foundation

/// What is known about the current photo. Absent facts never satisfy a condition.
struct RuleContext: Equatable {
    var choiceId: String?
    var imageType: String?
    var placeKey: String?
    var merchantKey: String?

    init(choiceId: String? = nil, imageType: String? = nil, placeKey: String? = nil, merchantKey: String? = nil) {
        self.choiceId = choiceId
        self.imageType = imageType
        self.placeKey = placeKey
        self.merchantKey = merchantKey
    }

    init(_ inference: InferenceResult?, placeKey: String?, merchantKey: String?) {
        let known = inference?.status == .succeeded ? inference : nil
        self.init(choiceId: known?.personalChoice?.id, imageType: known?.imageType?.id,
                  placeKey: placeKey, merchantKey: merchantKey)
    }
}

/// Expense rules are data; this finds the winning rule per field for a context.
enum RuleEvaluator {
    static func matches(_ rule: SuggestionRule, _ context: RuleContext) -> Bool {
        guard rule.conditions.count > 0 else { return false }
        func holds(_ expected: String?, _ actual: String?) -> Bool {
            guard let expected = expected?.nonBlank else { return true }
            return expected == actual
        }
        return holds(rule.conditions.choiceId, context.choiceId)
            && holds(rule.conditions.imageType, context.imageType)
            && holds(rule.conditions.placeKey, context.placeKey)
            && holds(rule.conditions.merchantKey, context.merchantKey)
    }

    /// More conditions win, then origin, confidence and recency; the id settles what is left so the
    /// result never depends on the order of the list.
    static func wins(_ a: SuggestionRule, over b: SuggestionRule) -> Bool {
        if a.conditions.count != b.conditions.count { return a.conditions.count > b.conditions.count }
        if a.origin.rank != b.origin.rank { return a.origin.rank > b.origin.rank }
        if a.confidence != b.confidence { return a.confidence > b.confidence }
        func time(_ rule: SuggestionRule) -> Date {
            rule.updatedAt.flatMap(ISODate.parse) ?? Date(timeIntervalSince1970: 0)
        }
        if time(a) != time(b) { return time(a) > time(b) }
        return a.id < b.id
    }

    static func evaluate(
        _ rules: [SuggestionRule], _ context: RuleContext, generation: Int, currency: String = "VND"
    ) -> [SuggestionCandidate] {
        let matched = rules.filter { matches($0, context) }
        return [SuggestionField.amountMinor, .categoryId, .merchant].compactMap { field in
            var winner: (rule: SuggestionRule, value: String)?
            for rule in matched {
                guard let value = value(rule, field, currency) else { continue }
                if winner == nil || wins(rule, over: winner!.rule) { winner = (rule, value) }
            }
            return winner.map { rule, value in
                SuggestionCandidate(
                    id: "rule:\(rule.id):\(field.rawValue)", generation: generation, field: field,
                    value: value, source: rule.origin == .default ? .defaultRule : .personalRule,
                    confidence: rule.confidence, ruleId: rule.id,
                    choiceId: rule.conditions.choiceId?.nonBlank)
            }
        }
    }

    private static func value(_ rule: SuggestionRule, _ field: SuggestionField, _ currency: String) -> String? {
        switch field {
        case .amountMinor:
            guard rule.origin != .default, rule.actions.currency == currency,
                  let amount = rule.actions.amountMinor, amount.wholeMatch(of: /[1-9][0-9]*/) != nil
            else { return nil }
            return amount
        case .categoryId: return rule.actions.categoryId?.nonBlank
        case .merchant: return rule.origin == .default ? nil : rule.actions.merchant?.nonBlank
        case .occurredAt: return nil
        }
    }
}
