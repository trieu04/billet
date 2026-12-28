import Foundation

// Contract and domain types for photo expense suggestions. The contract is described in
// docs/technical-design/03-photo-expense-suggestion.md.

enum SuggestionField: String, CaseIterable, Codable, Hashable {
    case amountMinor, occurredAt, merchant, categoryId
}

enum SuggestionSource: String, Codable {
    case user, ocr
    case personalRule = "personal_rule"
    case defaultRule = "default_rule"
    case decisionModel = "decision_model"
    case captureTime = "capture_time"
}

/// What happened to a field's value. `prefilled` and `suggested` exist only in the draft; saving
/// turns the first into `accepted` and drops the second.
enum FieldOutcome: String, Codable {
    case prefilled, accepted, edited, entered, cleared, suggested
}

struct FieldProvenance: Codable, Equatable {
    var source: SuggestionSource
    var ruleId: String?
    var choiceId: String?
    var confidence: Double?
    var outcome: FieldOutcome
}

/// A value proposed for one field. Amounts are positive integers in minor units and times are
/// ISO 8601 instants, both as text.
struct SuggestionCandidate: Equatable {
    var id: String
    var generation: Int
    var field: SuggestionField
    var value: String
    var source: SuggestionSource
    var confidence: Double
    var ruleId: String?
    var choiceId: String?
}

struct SuggestionThresholds: Codable, Equatable {
    var ocrAmount = 0.8
    var personalRule = 0.7
    var decisionCategory = 0.6

    // Not part of the server contract.
    static let ocrDate = 0.6
    static let ocrMerchant = 0.6
    static let defaultRule = 0.0
}

struct DecisionImageConfig: Codable, Equatable {
    var maxEdgePx: Double
    var quality: Double
    var retryQuality: Double
    var targetBytes: Double
    var maxBytes: Double
}

struct SuggestionFeatures: Codable, Equatable {
    var suggestions: Bool
    var ruleLearning: Bool
    var location: Bool
    /// False when the server has no decision provider; OCR and rules still apply.
    var decision: Bool

    init(suggestions: Bool, ruleLearning: Bool = false, location: Bool = false, decision: Bool = true) {
        self.suggestions = suggestions
        self.ruleLearning = ruleLearning
        self.location = location
        self.decision = decision
    }

    init(from decoder: Decoder) throws {
        let values = try decoder.container(keyedBy: CodingKeys.self)
        suggestions = try values.decode(Bool.self, forKey: .suggestions)
        ruleLearning = (try? values.decode(Bool.self, forKey: .ruleLearning)) ?? false
        location = (try? values.decode(Bool.self, forKey: .location)) ?? false
        decision = (try? values.decode(Bool.self, forKey: .decision)) ?? true
    }
}

enum RuleOrigin: String, Codable {
    case `default`, learned, user
    var rank: Int {
        switch self {
        case .user: 3
        case .learned: 2
        case .default: 1
        }
    }
}

/// Every condition that is present must hold; a rule without conditions never matches.
struct RuleConditions: Codable, Hashable {
    var choiceId: String?
    var imageType: String?
    var placeKey: String?
    var merchantKey: String?

    var count: Int { [choiceId, imageType, placeKey, merchantKey].compactMap { $0?.nonBlank }.count }
}

struct RuleActions: Codable, Hashable {
    var amountMinor: String?
    var currency: String?
    var categoryId: String?
    var merchant: String?
}

struct SuggestionRule: Codable, Equatable {
    var id: String
    var origin: RuleOrigin
    var conditions: RuleConditions
    var actions: RuleActions
    var confidence: Double
    var updatedAt: String?
}

struct SuggestionImageType: Codable, Hashable {
    var key: String
    var label: String
    var description: String?

    /// Kinds this app knows; anything else from a newer server is left out.
    static let known: Set = [
        "receipt", "invoice", "parking_ticket", "transport_ticket", "payment_screenshot", "food",
        "product", "other",
    ]
}

struct SuggestionChoice: Codable, Equatable {
    var id: String
    var label: String
    var imageType: String?
    var placeKey: String?
    var merchantKey: String?
}

/// A third party the server may send photos to. The id changes when that is someone else.
struct DecisionProvider: Codable, Hashable {
    var id: String
    var name: String
}

/// `GET /suggestion-config`. One malformed list entry is skipped instead of failing the whole.
struct SuggestionSnapshot: Decodable, Equatable {
    var etag: String?
    var imageTypes: [SuggestionImageType]
    var choices: [SuggestionChoice]
    var rules: [SuggestionRule]
    var defaultRules: [SuggestionRule]
    var thresholds: SuggestionThresholds
    var decisionImage: DecisionImageConfig
    /// Who may receive a photo; empty when nobody does.
    var decisionProviders: [DecisionProvider]
    var features: SuggestionFeatures

    private enum CodingKeys: CodingKey {
        case etag, imageTypes, choices, rules, defaultRules, thresholds, decisionImage, decisionProviders, features
    }

    init(
        etag: String? = nil, imageTypes: [SuggestionImageType] = [], choices: [SuggestionChoice] = [],
        rules: [SuggestionRule] = [], defaultRules: [SuggestionRule] = [],
        thresholds: SuggestionThresholds = .init(), decisionImage: DecisionImageConfig,
        decisionProviders: [DecisionProvider] = [], features: SuggestionFeatures
    ) {
        self.etag = etag
        self.imageTypes = imageTypes
        self.choices = choices
        self.rules = rules
        self.defaultRules = defaultRules
        self.thresholds = thresholds
        self.decisionImage = decisionImage
        self.decisionProviders = features.decision ? decisionProviders : []
        self.features = features
    }

    init(from decoder: Decoder) throws {
        let values = try decoder.container(keyedBy: CodingKeys.self)
        etag = (try? values.decode(String.self, forKey: .etag))?.nonBlank
        imageTypes = try values.decode(Lossy<SuggestionImageType>.self, forKey: .imageTypes).items
            .filter { SuggestionImageType.known.contains($0.key) }
        choices = try values.decode(Lossy<SuggestionChoice>.self, forKey: .choices).items
        rules = try values.decode(Lossy<SuggestionRule>.self, forKey: .rules).items
        defaultRules = try values.decode(Lossy<SuggestionRule>.self, forKey: .defaultRules).items
        thresholds = try values.decode(SuggestionThresholds.self, forKey: .thresholds)
        decisionImage = try values.decode(DecisionImageConfig.self, forKey: .decisionImage)
        let features = try values.decode(SuggestionFeatures.self, forKey: .features)
        self.features = features
        // A server that does not say who receives the photo gets none.
        let providers = try values.decodeIfPresent(Lossy<DecisionProvider>.self, forKey: .decisionProviders)?.items ?? []
        decisionProviders = features.decision ? providers : []
    }

    private struct Lossy<Item: Decodable>: Decodable {
        struct Entry: Decodable {
            let item: Item?
            init(from decoder: Decoder) throws { item = try? Item(from: decoder) }
        }
        let items: [Item]
        init(from decoder: Decoder) throws {
            items = try [Entry](from: decoder).compactMap(\.item)
        }
    }
}

struct InferenceChoice: Decodable, Equatable {
    var id: String
    var confidence: Double
}

/// `POST /expense-inferences`. Image types are named by key, categories and choices by id.
struct InferenceResult: Decodable, Equatable {
    enum Status: String, Decodable { case succeeded, unavailable, disabled }
    var id: String
    var status: Status
    var reason: String?
    var imageType: InferenceChoice?
    var category: InferenceChoice?
    var personalChoice: InferenceChoice?

    init(
        id: String, status: Status, reason: String? = nil, imageType: InferenceChoice? = nil, category: InferenceChoice? = nil,
        personalChoice: InferenceChoice? = nil
    ) {
        self.id = id
        self.status = status
        self.reason = reason
        self.imageType = imageType
        self.category = category
        self.personalChoice = personalChoice
    }

    private enum CodingKeys: CodingKey { case id, status, reason, imageType, category, personalChoice }

    init(from decoder: Decoder) throws {
        let values = try decoder.container(keyedBy: CodingKeys.self)
        id = try values.decode(String.self, forKey: .id)
        status = try values.decode(Status.self, forKey: .status)
        reason = try? values.decode(String.self, forKey: .reason)
        // A malformed guess is the same as no guess.
        imageType = try? values.decode(InferenceChoice.self, forKey: .imageType)
        category = try? values.decode(InferenceChoice.self, forKey: .category)
        personalChoice = try? values.decode(InferenceChoice.self, forKey: .personalChoice)
    }

    /// The photo went nowhere: the server has moved to a provider the user has not agreed to.
    var needsConsent: Bool { reason == "consent_required" }

    /// The model's category as a merge candidate, when it has one.
    func candidates(generation: Int) -> [SuggestionCandidate] {
        guard status == .succeeded, let category else { return [] }
        return [SuggestionCandidate(
            id: "decision:\(id):categoryId", generation: generation, field: .categoryId,
            value: category.id, source: .decisionModel, confidence: category.confidence)]
    }
}
