import SwiftUI

/// Edits a saved expense in the same form as a new one.
struct ExpenseEditScreen: View {
    let expense: Expense
    var initialField: ExpenseField?
    let onSaved: (Expense) -> Void

    @Environment(\.apiClient) private var api
    @Environment(\.dismiss) private var dismiss
    @Environment(Router.self) private var router
    @State private var amount: String
    @State private var caption: String
    @State private var merchant: String
    @State private var time: Date
    @State private var categoryID: String
    @State private var location: LocationField
    @State private var stage: String?
    @State private var error: String?
    @State private var confirmingDiscard = false

    init(expense: Expense, initialField: ExpenseField?, onSaved: @escaping (Expense) -> Void) {
        self.expense = expense
        self.initialField = initialField
        self.onSaved = onSaved
        _amount = State(initialValue: Self.amountText(expense))
        _caption = State(initialValue: expense.caption ?? "")
        _merchant = State(initialValue: expense.merchant ?? "")
        _time = State(initialValue: expense.occurredAt)
        _categoryID = State(initialValue: expense.categoryId)
        _location = State(initialValue: LocationField(expense.location ?? ""))
    }

    private static func amountText(_ expense: Expense) -> String {
        // The form reads both separators; Vietnamese writes decimals with a comma.
        Money.minorToMajor(expense.amountMinor, currency: expense.currency).replacingOccurrences(of: ".", with: ",")
    }

    private var locationChanged: Bool { location.text != expense.location ?? "" }
    private var isDirty: Bool {
        amount != Self.amountText(expense) || caption != expense.caption ?? "" || merchant != expense.merchant ?? ""
            || time != expense.occurredAt || categoryID != expense.categoryId || locationChanged
    }

    var body: some View {
        NavigationStack {
            ExpenseForm(
                amount: $amount, currency: expense.currency, caption: $caption, merchant: $merchant, time: $time, location: location,
                categoryID: categoryID, onCategory: { categoryID = $0 }, hints: hints, error: error,
                saving: stage, saveLabel: "Lưu thay đổi", initialField: initialField, onSave: save
            ) {
                RemotePhoto(id: expense.mediaAssetId, maxPixel: 1600, tint: Theme.sage, symbol: "receipt")
                    .accessibilityElement()
                    .accessibilityLabel("Ảnh khoản chi")
            }
            .navigationTitle("Sửa khoản chi")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Hủy") { if isDirty { confirmingDiscard = true } else { dismiss() } }
                        .accessibilityLabel("Hủy chỉnh sửa")
                        .disabled(stage != nil)
                        .confirmationDialog("Bỏ thay đổi?", isPresented: $confirmingDiscard, titleVisibility: .visible) {
                            Button("Bỏ thay đổi", role: .destructive) { dismiss() }
                            Button("Tiếp tục sửa", role: .cancel) {}
                        } message: {
                            Text("Những gì bạn vừa sửa sẽ không được lưu.")
                        }
                }
            }
        }
        .onChange(of: amount) { error = nil }
        .onChange(of: isDirty) { _, isDirty in if isDirty { router.editorHasChanges = true } }
    }

    private var hints: FormHints {
        var hints = FormHints()
        // Short numbers mean thousands only where nobody types decimals.
        if Money.fractionDigits(expense.currency) == 0 {
            hints.amount = AmountInput.suggestions(typed: amount, machine: []).compactMap { value in
                MinorAmount(text: value).map { minor in
                    FormOffer(id: value, value: Money.format(minor, currency: expense.currency)) { amount = value }
                }
            }
        }
        if time != expense.occurredAt {
            hints.time.append(FormOffer(
                id: "original", value: DateText.full(expense.occurredAt), source: "Giờ ban đầu", symbol: "clock"
            ) { time = expense.occurredAt })
        }
        hints.time.append(FormOffer(id: "now", value: "Bây giờ", symbol: "clock") { time = Date() })
        return hints
    }

    private func save() {
        guard stage == nil else { return }
        guard let minor = Money.majorToMinor(amount, currency: expense.currency) else {
            error = "Nhập số tiền hợp lệ lớn hơn 0."
            return
        }
        var body = UpdateExpense(
            version: expense.version, amountMinor: minor, categoryId: categoryID, caption: caption.nonBlank,
            merchant: merchant.nonBlank)
        if time != expense.occurredAt { body.occurredAt = time }
        if locationChanged {
            body.location = .init(
                text: location.text.nonBlank, latitude: location.place?.latitude, longitude: location.place?.longitude)
        }
        stage = "Đang lưu…"
        error = nil
        Task {
            do {
                onSaved(try await api.updateExpense(expense.id, body))
                Haptics.success()
                dismiss()
            } catch {
                self.error = error.userMessage("Không thể lưu. Hãy thử lại.")
                stage = nil
            }
        }
    }
}
