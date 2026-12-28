import CoreLocation
import SwiftUI

/// Switches for photo suggestions, and the choices and rules behind them.
struct SuggestionSettingsScreen: View {
    @Environment(\.apiClient) private var api
    @Environment(SuggestionEngine.self) private var engine
    @Environment(CategoryStore.self) private var categories
    @State private var store: SuggestionSettingsStore?
    @State private var choiceForm: FormTarget<DecisionChoice>?
    @State private var ruleForm: FormTarget<ExpenseRule>?
    @State private var deleting: Deletion?

    private struct FormTarget<Item: Identifiable>: Identifiable where Item.ID == String {
        var item: Item?
        var id: String { item?.id ?? "new" }
    }
    private struct Deletion { var kind: SuggestionSettingsStore.Kind; var id: String; var title: String; var message: String }

    var body: some View {
        CardList {
            if let store {
                if let error = store.loader.error {
                    ErrorBanner(message: error) { Task { await store.load() } }.listRowInsets(EdgeInsets()).listRowBackground(Color.clear)
                }
                if let message = store.message { FormError(message: message).listRowBackground(Color.clear) }
                if let data = store.loader.value {
                    switches(data.settings, store)
                    choices(store)
                    rules(store)
                } else if store.loader.isLoading {
                    ProgressView().frame(maxWidth: .infinity).listRowBackground(Color.clear)
                }
            }
        }
        .foregroundStyle(Theme.text)
        .navigationTitle("Gợi ý tự động")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            let store = store ?? SuggestionSettingsStore(api: api) { await engine.refresh() }
            self.store = store
            await store.load()
        }
        .task { await categories.refresh() }
        .sheet(item: $choiceForm) { target in if let store { ChoiceFormSheet(choice: target.item, store: store) } }
        .sheet(item: $ruleForm) { target in if let store { RuleFormSheet(rule: target.item, store: store) } }
        .alert(deleting?.title ?? "", isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }), presenting: deleting) { item in
            Button("Xóa", role: .destructive) { Task { await store?.delete(item.kind, id: item.id) } }
            Button("Hủy", role: .cancel) {}
        } message: {
            Text($0.message)
        }
    }

    private func switches(_ settings: Settings, _ store: SuggestionSettingsStore) -> some View {
        let permission = CLLocationManager().authorizationStatus
        let granted = permission == .authorizedWhenInUse || permission == .authorizedAlways
        let note = granted
            ? "Billet đã có quyền vị trí khi dùng ứng dụng."
            : "Billet không xin quyền vị trí chỉ để gợi ý. Khi chưa có quyền, gợi ý không dùng vị trí."
        return Section {
            HintToggle(
                title: "Gợi ý từ ảnh",
                hint: "Đọc hóa đơn ngay trên máy và dùng quy tắc của bạn để điền khoản chi.",
                isOn: settings.suggestionsEnabled
            ) { value in Task { await store.save(SettingsPatch(suggestionsEnabled: value), \.suggestionsEnabled, value) } }
            ForEach(engine.snapshot?.decisionProviders ?? [], id: \.id) { provider in
                HintToggle(
                    title: "Gửi ảnh cho \(provider.name)",
                    hint: "Gửi ảnh thu nhỏ, tên danh mục và lựa chọn cá nhân tới dịch vụ AI này để gợi ý danh mục. Tắt thì Billet không gửi ảnh tới đây.",
                    isOn: settings.suggestionsEnabled && engine.consents[provider.id] == true
                ) { engine.answer(PhotoQuestion(providers: [provider]), $0) }
                .disabled(!settings.suggestionsEnabled)
            }
            HintToggle(
                title: "Học từ lịch sử", hint: "Tạo lựa chọn và quy tắc từ các khoản chi bạn đã lưu.", isOn: settings.ruleLearningEnabled
            ) { value in Task { await store.save(SettingsPatch(ruleLearningEnabled: value), \.ruleLearningEnabled, value) } }
            HintToggle(
                title: "Dùng vị trí", hint: "Dùng vị trí gần đúng (khoảng 150 m) để nhận ra nơi quen. \(note)",
                isOn: settings.suggestionLocationEnabled
            ) { value in Task { await store.save(SettingsPatch(suggestionLocationEnabled: value), \.suggestionLocationEnabled, value) } }
            if permission == .denied { Button("Mở Cài đặt") { SystemSettings.open() } }
        }
        .disabled(store.isBusy)
    }

    private func choices(_ store: SuggestionSettingsStore) -> some View {
        Section {
            ForEach(store.choices) { choice in
                row(
                    choice.label, enabled: choice.status == .enabled,
                    meta: [
                        RuleText.origin(choice.origin), choice.imageType.map { RuleText.imageType($0, store.imageTypes) },
                        choice.support > 0 ? "\(choice.support) lần" : nil,
                    ],
                    toggle: { value in Task { await store.setEnabled(value, choice) } }, edit: { choiceForm = .init(item: choice) },
                    delete: Deletion(
                        kind: .choice, id: choice.id, title: "Xóa lựa chọn?",
                        message: choice.origin == "learned"
                            ? "“\(choice.label)” sẽ bị xóa và Billet không tự học lại trong 90 ngày."
                            : "“\(choice.label)” sẽ không còn được gợi ý."))
            }
            Button("Thêm lựa chọn", systemImage: "plus") { choiceForm = .init(item: nil) }.tint(Theme.link)
        } header: {
            Text("Lựa chọn cá nhân")
        } footer: {
            Text("Những thứ bạn hay chụp, ví dụ “Gửi xe – Tòa A”. Billet chọn giúp khi nhận ra ảnh.")
        }
        .disabled(store.isBusy)
    }

    private func rules(_ store: SuggestionSettingsStore) -> some View {
        Section {
            ForEach(store.rules) { rule in
                row(
                    RuleText.conditions(rule.conditions, choices: store.choices, imageTypes: store.imageTypes),
                    enabled: rule.status == .enabled,
                    meta: [
                        RuleText.actions(rule.actions, categories: categories.all), RuleText.origin(rule.origin),
                        rule.origin == "learned" ? "\(Int((rule.confidence * 100).rounded()))%" : nil,
                    ],
                    toggle: { value in Task { await store.setEnabled(value, rule) } }, edit: { ruleForm = .init(item: rule) },
                    delete: Deletion(
                        kind: .rule, id: rule.id, title: "Xóa quy tắc?",
                        message: rule.origin == "learned"
                            ? "Quy tắc sẽ bị xóa và Billet không tự học lại trong 90 ngày."
                            : "Quy tắc sẽ không còn điền giá trị khi chụp ảnh."))
            }
            Button("Thêm quy tắc", systemImage: "plus") { ruleForm = .init(item: nil) }.tint(Theme.link)
        } header: {
            Text("Quy tắc")
        } footer: {
            Text("Quy tắc điền số tiền, danh mục hoặc cửa hàng khi ảnh khớp điều kiện.")
        }
        .disabled(store.isBusy)
    }

    private func row(
        _ title: String, enabled: Bool, meta: [String?], toggle: @escaping (Bool) -> Void, edit: @escaping () -> Void, delete: Deletion
    ) -> some View {
        let details = meta.compactMap { $0 }.joined(separator: " · ")
        return HStack(spacing: 12) {
            Button(action: edit) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(title).foregroundStyle(Theme.text).lineLimit(2)
                    Text(enabled ? details : "Đang tắt · \(details)").font(.footnote).foregroundStyle(Theme.secondary).lineLimit(2)
                }
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
                .opacity(enabled ? 1 : 0.6)
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityHint("Sửa")
            Toggle("Bật \(title)", isOn: Binding(get: { enabled }, set: toggle)).labelsHidden().tint(Theme.coral)
        }
        .swipeActions { Button("Xóa", systemImage: "trash") { deleting = delete }.tint(Theme.error) }
        .contextMenu {
            Button("Sửa", systemImage: "pencil", action: edit)
            Button("Xóa", systemImage: "trash", role: .destructive) { deleting = delete }
        }
    }
}

/// The frame of the two forms.
private struct ItemForm<Content: View>: View {
    let title: String
    let action: FormAction
    let canSave: Bool
    let save: () -> Void
    @ViewBuilder let content: Content
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            CardList {
                content
                FormError(message: action.error).listRowBackground(Color.clear)
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Hủy") { dismiss() }.disabled(action.isBusy) }
                ToolbarItem(placement: .confirmationAction) {
                    if action.isBusy { ProgressView() } else { Button("Lưu", action: save).disabled(!canSave) }
                }
            }
        }
        .tint(Theme.link)
        .interactiveDismissDisabled(action.isBusy)
    }
}

private struct OptionalPicker: View {
    let title: String
    let options: [(id: String, label: String)]
    @Binding var selection: String?

    var body: some View {
        Picker(title, selection: $selection) {
            Text("Không chọn").tag(String?.none)
            ForEach(options, id: \.id) { Text($0.label).tag(String?.some($0.id)) }
        }
    }
}

private struct ChoiceFormSheet: View {
    let choice: DecisionChoice?
    let store: SuggestionSettingsStore
    @Environment(\.dismiss) private var dismiss
    @State private var label = ""
    @State private var description = ""
    @State private var imageType: String?
    @State private var action = FormAction()

    var body: some View {
        ItemForm(title: choice == nil ? "Lựa chọn mới" : "Sửa lựa chọn", action: action, canSave: label.nonBlank != nil, save: save) {
            Section("Tên") { TextField("Ví dụ: Gửi xe – Tòa A", text: $label.limited(80)).accessibilityLabel("Tên lựa chọn") }
            Section("Dấu hiệu nhận biết (không bắt buộc)") {
                TextField("Ví dụ: vé giấy màu xanh có logo tòa nhà", text: $description.limited(240), axis: .vertical).lineLimit(2...5)
                    .accessibilityLabel("Dấu hiệu nhận biết")
            }
            Section {
                OptionalPicker(
                    title: "Loại ảnh",
                    options: RuleText.imageTypeKeys(store.imageTypes).map { ($0, RuleText.imageType($0, store.imageTypes)) },
                    selection: $imageType)
            }
        }
        .onAppear {
            label = choice?.label ?? ""
            description = choice?.description ?? ""
            imageType = choice?.imageType
        }
    }

    private func save() {
        action.run("Không thể lưu lựa chọn") {
            _ = try await store.save(
                .init(label: label.trimmed, description: description.nonBlank, imageType: imageType, version: choice?.version),
                id: choice?.id)
            dismiss()
        }
    }
}

private struct RuleFormSheet: View {
    let rule: ExpenseRule?
    let store: SuggestionSettingsStore
    @Environment(\.dismiss) private var dismiss
    @Environment(CategoryStore.self) private var categories
    @State private var form: RuleForm
    @State private var action = FormAction()

    init(rule: ExpenseRule?, store: SuggestionSettingsStore) {
        self.rule = rule
        self.store = store
        _form = State(initialValue: RuleForm(rule))
    }

    var body: some View {
        ItemForm(title: rule == nil ? "Quy tắc mới" : "Sửa quy tắc", action: action, canSave: true, save: save) {
            Section {
                OptionalPicker(title: "Lựa chọn cá nhân", options: store.choices.map { ($0.id, $0.label) }, selection: $form.choiceID)
                OptionalPicker(
                    title: "Loại ảnh",
                    options: RuleText.imageTypeKeys(store.imageTypes).map { ($0, RuleText.imageType($0, store.imageTypes)) },
                    selection: $form.imageType)
                TextField("Cửa hàng trên hóa đơn", text: $form.merchantKey.limited(160))
                    .textInputAutocapitalization(.never).autocorrectionDisabled()
            } header: {
                Text("Khi ảnh khớp")
            } footer: {
                if form.placeKey != nil { Text("Quy tắc này chỉ áp dụng tại địa điểm đã học.") }
            }
            Section("Thì điền") {
                MajorAmountField(label: "Số tiền điền sẵn", title: "Số tiền", currency: form.currency, text: $form.amount)
                OptionalPicker(title: "Danh mục", options: categories.all.map { ($0.id, $0.name) }, selection: $form.categoryID)
                TextField("Tên cửa hàng", text: $form.merchant.limited(160)).accessibilityLabel("Tên cửa hàng điền sẵn")
            }
        }
    }

    private func save() {
        action.run("Không thể lưu quy tắc") {
            _ = try await store.save(form.input(), rule: rule)
            dismiss()
        }
    }
}
