import Foundation

enum SuggestionItemStatus: String, Codable { case enabled, disabled }

struct DecisionChoice: Decodable, Identifiable, Equatable {
    var id: String
    var kind: String
    var key: String?
    var label: String
    var description: String?
    var imageType: String?
    var origin: String
    var status: SuggestionItemStatus
    var support: Int
    var version: Int
    var isPersonal: Bool { kind == "personal" }
}

struct ExpenseRule: Decodable, Identifiable, Equatable {
    var id: String
    var origin: String
    var status: SuggestionItemStatus
    var conditions: RuleConditions
    var actions: RuleActions
    var confidence: Double
    var version: Int
}

enum RuleText {
    private static let imageTypes: KeyValuePairs = [
        "receipt": "Hóa đơn", "invoice": "Hóa đơn VAT", "parking_ticket": "Vé gửi xe", "transport_ticket": "Vé di chuyển",
        "payment_screenshot": "Ảnh chụp thanh toán", "food": "Đồ ăn", "product": "Sản phẩm", "other": "Khác",
    ]

    static func origin(_ origin: String) -> String {
        switch origin {
        case "learned": "Học từ lịch sử"
        case "user": "Bạn tạo"
        default: "Mặc định"
        }
    }

    /// The server's label when it has one.
    static func imageType(_ key: String, _ known: [DecisionChoice]) -> String {
        known.first { $0.key == key }?.label ?? imageTypes.first { $0.key == key }?.value ?? key
    }

    static func imageTypeKeys(_ known: [DecisionChoice]) -> [String] {
        known.isEmpty ? imageTypes.map(\.key) : known.compactMap(\.key)
    }

    static func conditions(_ conditions: RuleConditions, choices: [DecisionChoice], imageTypes: [DecisionChoice]) -> String {
        var parts: [String] = []
        if let id = conditions.choiceId {
            parts.append(choices.first { $0.id == id }.map { "“\($0.label)”" } ?? "Lựa chọn đã xóa")
        }
        if let type = conditions.imageType { parts.append(imageType(type, imageTypes)) }
        if let merchant = conditions.merchantKey { parts.append("cửa hàng “\(merchant)”") }
        if conditions.placeKey != nil { parts.append("tại một địa điểm") }
        return parts.isEmpty ? "Không có điều kiện" : "Khi \(parts.joined(separator: " · "))"
    }

    static func actions(_ actions: RuleActions, categories: [Category]) -> String {
        var parts: [String] = []
        if let amount = actions.amountMinor.flatMap(MinorAmount.init(text:)) {
            parts.append(Money.format(amount, currency: actions.currency ?? "VND"))
        }
        if let id = actions.categoryId { parts.append(categories.first { $0.id == id }?.name ?? "Danh mục khác") }
        if let merchant = actions.merchant { parts.append(merchant) }
        return parts.isEmpty ? "Không điền gì" : "Điền \(parts.joined(separator: " · "))"
    }
}

struct RuleForm: Equatable {
    var choiceID: String?
    var imageType: String?
    var merchantKey = ""
    /// Kept from the rule being edited; it cannot be typed.
    var placeKey: String?
    var amount = ""
    var currency = "VND"
    var categoryID: String?
    var merchant = ""

    init(_ rule: ExpenseRule? = nil) {
        guard let rule else { return }
        choiceID = rule.conditions.choiceId
        imageType = rule.conditions.imageType
        merchantKey = rule.conditions.merchantKey ?? ""
        placeKey = rule.conditions.placeKey
        currency = rule.actions.currency ?? "VND"
        amount = rule.actions.amountMinor.flatMap(MinorAmount.init(text:)).map { Money.minorToMajor($0, currency: currency) } ?? ""
        categoryID = rule.actions.categoryId
        merchant = rule.actions.merchant ?? ""
    }

    struct Input: Encodable, Equatable { var conditions: RuleConditions; var actions: RuleActions }

    func input() throws -> Input {
        let conditions = RuleConditions(
            choiceId: choiceID, imageType: imageType, placeKey: placeKey, merchantKey: merchantKey.nonBlank)
        guard conditions.count > 0 else { throw UserFacingError("Chọn ít nhất một điều kiện.") }
        var actions = RuleActions(categoryId: categoryID, merchant: merchant.nonBlank)
        if amount.nonBlank != nil {
            guard let minor = Money.majorToMinor(amount, currency: currency) else {
                throw UserFacingError("Số tiền chỉ gồm chữ số và lớn hơn 0.")
            }
            actions.amountMinor = minor.text
            actions.currency = currency
        }
        guard actions != RuleActions() else { throw UserFacingError("Chọn ít nhất một giá trị để điền.") }
        return Input(conditions: conditions, actions: actions)
    }
}

/// Lists and edits the account's suggestion choices and rules. Updates carry the version read, and
/// a stale one makes the lists load again.
@MainActor @Observable
final class SuggestionSettingsStore {
    struct Data { var settings: Settings; var choices: [DecisionChoice]; var rules: [ExpenseRule] }
    enum Kind: String { case choice = "/decision-choices", rule = "/expense-rules" }

    static let conflict = "Mục này vừa được thay đổi ở nơi khác. Billet đã tải lại danh sách."

    let loader = Loader<Data>()
    private(set) var isBusy = false
    var message: String?
    @ObservationIgnored private let api: APIClient
    @ObservationIgnored private let onChange: () async -> Void

    init(api: APIClient, onChange: @escaping () async -> Void) {
        self.api = api
        self.onChange = onChange
    }

    var imageTypes: [DecisionChoice] { loader.value?.choices.filter { $0.kind == "image_type" } ?? [] }
    var choices: [DecisionChoice] { loader.value?.choices.filter(\.isPersonal) ?? [] }
    var rules: [ExpenseRule] { loader.value?.rules.filter { $0.origin != "default" } ?? [] }

    func load() async {
        await loader.load {
            async let settings: Settings = api.send(.get, "/profile/settings")
            async let choices: [DecisionChoice] = api.send(.get, Kind.choice.rawValue)
            async let rules: [ExpenseRule] = api.send(.get, Kind.rule.rawValue)
            return try await Data(settings: settings, choices: choices, rules: rules)
        }
    }

    func save(_ patch: SettingsPatch, _ field: WritableKeyPath<Settings, Bool>, _ value: Bool) async {
        guard let previous = loader.value?.settings else { return }
        loader.value?.settings[keyPath: field] = value
        await run("Không thể lưu thay đổi") {
            do {
                self.loader.value?.settings = try await self.api.updateSettings(patch)
            } catch {
                self.loader.value?.settings = previous
                throw error
            }
        }
    }

    private struct StatusUpdate: Encodable { var status: SuggestionItemStatus; var version: Int }

    func setEnabled(_ enabled: Bool, _ choice: DecisionChoice) async {
        await run("Không thể cập nhật lựa chọn") {
            self.replace(try await self.api.send(
                .patch, "\(Kind.choice.rawValue)/\(choice.id)",
                body: .json(StatusUpdate(status: enabled ? .enabled : .disabled, version: choice.version))) as DecisionChoice)
        }
    }

    func setEnabled(_ enabled: Bool, _ rule: ExpenseRule) async {
        await run("Không thể cập nhật quy tắc") {
            self.replace(try await self.api.send(
                .patch, "\(Kind.rule.rawValue)/\(rule.id)",
                body: .json(StatusUpdate(status: enabled ? .enabled : .disabled, version: rule.version))) as ExpenseRule)
        }
    }

    func delete(_ kind: Kind, id: String) async {
        await run("Không thể xóa") {
            try await self.api.perform(.delete, "\(kind.rawValue)/\(id)")
            switch kind {
            case .choice: self.loader.value?.choices.removeAll { $0.id == id }
            case .rule: self.loader.value?.rules.removeAll { $0.id == id }
            }
        }
    }

    struct ChoiceInput: Encodable {
        var label: String
        var description: String?
        var imageType: String?
        var version: Int?

        private enum CodingKeys: CodingKey { case label, description, imageType, version }
        func encode(to encoder: Encoder) throws {
            var values = encoder.container(keyedBy: CodingKeys.self)
            try values.encode(label, forKey: .label)
            // `null` clears them.
            try values.encode(description, forKey: .description)
            try values.encode(imageType, forKey: .imageType)
            try values.encodeIfPresent(version, forKey: .version)
        }
    }

    /// Returns false when someone else changed the item first and the lists were loaded again.
    func save(_ input: ChoiceInput, id: String?) async throws -> Bool {
        do {
            let saved: DecisionChoice = try await api.send(
                id == nil ? .post : .patch, Kind.choice.rawValue + (id.map { "/\($0)" } ?? ""), body: .json(input))
            replace(saved)
            await onChange()
            return true
        } catch let error as APIError where error.status == 409 {
            guard id != nil else { throw UserFacingError("Đã đạt giới hạn lựa chọn cá nhân. Hãy xóa bớt lựa chọn cũ.") }
            await reloadAfterConflict()
            return false
        }
    }

    private struct RuleBody: Encodable { var conditions: RuleConditions; var actions: RuleActions; var version: Int? }

    func save(_ input: RuleForm.Input, rule: ExpenseRule?) async throws -> Bool {
        do {
            let saved: ExpenseRule = try await api.send(
                rule == nil ? .post : .patch, Kind.rule.rawValue + (rule.map { "/\($0.id)" } ?? ""),
                body: .json(RuleBody(conditions: input.conditions, actions: input.actions, version: rule?.version)))
            replace(saved)
            await onChange()
            return true
        } catch let error as APIError where error.status == 409 {
            // The same status also reports duplicate conditions; only the text tells them apart.
            guard rule != nil, error.message.localizedCaseInsensitiveContains("reload") else {
                throw UserFacingError("Đã có quy tắc với các điều kiện này, hoặc đã đạt giới hạn số quy tắc.")
            }
            await reloadAfterConflict()
            return false
        }
    }

    private func replace(_ choice: DecisionChoice) {
        guard let index = loader.value?.choices.firstIndex(where: { $0.id == choice.id }) else {
            loader.value?.choices.append(choice)
            return
        }
        loader.value?.choices[index] = choice
    }

    private func replace(_ rule: ExpenseRule) {
        guard let index = loader.value?.rules.firstIndex(where: { $0.id == rule.id }) else {
            loader.value?.rules.append(rule)
            return
        }
        loader.value?.rules[index] = rule
    }

    private func reloadAfterConflict() async {
        await load()
        message = Self.conflict
    }

    private func run(_ fallback: String, _ action: @escaping () async throws -> Void) async {
        guard !isBusy else { return }
        isBusy = true
        message = nil
        defer { isBusy = false }
        do {
            try await action()
            await onChange()
        } catch let error as APIError where error.status == 409 {
            await reloadAfterConflict()
        } catch {
            message = error.userMessage(fallback)
        }
    }
}
