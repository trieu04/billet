import SwiftUI

/// Cycle start day, total limit, limits per category and alerts.
struct BudgetSettings: View {
    @Environment(\.apiClient) private var api
    @Environment(CategoryStore.self) private var categories
    @Environment(PushNotifications.self) private var push
    @Environment(MoneyVisibility.self) private var money
    @State private var overview = Loader<BudgetOverview>()
    /// Edits stay apart from the stored values until they are saved.
    @State private var dayDraft: Int?
    @State private var amountDraft: String?
    @State private var busy = false
    @State private var error: String?
    @State private var editing: LimitEditor.Target?
    @State private var notificationRequest: (() -> Void)?

    var body: some View {
        CardList {
            if let value = overview.value {
                cycle(value)
                total(value)
                limits(value.budget)
                alerts(value.settings)
            } else if let error = overview.error {
                ErrorBanner(message: error) { Task { await load() } }.listRowInsets(EdgeInsets()).listRowBackground(Color.clear)
            } else {
                ProgressView().frame(maxWidth: .infinity).listRowBackground(Color.clear)
            }
        }
        .scrollDismissesKeyboard(.interactively)
        .task { await load() }
        .task { await categories.refresh() }
        .sheet(item: $editing) { target in
            if let budget = overview.value?.budget {
                LimitEditor(target: target, budget: budget) { overview.value?.budget = $0 }
            }
        }
        .modifier(NotificationGate(request: $notificationRequest))
        .alert("Không thể lưu", isPresented: Binding(get: { error != nil }, set: { if !$0 { error = nil } })) {
            Button("Đóng", role: .cancel) {}
        } message: {
            Text(error ?? "")
        }
    }

    private func cycle(_ value: BudgetOverview) -> some View {
        let stored = value.settings.budgetCycleStartDay
        let day = dayDraft ?? stored
        return Section {
            Stepper(value: Binding(get: { day }, set: { dayDraft = $0 }), in: 1...28) {
                VStack(alignment: .leading, spacing: 3) {
                    Text("Tháng của tôi bắt đầu từ ngày \(day)")
                    Text(BudgetText.preview(startDay: day)).font(.footnote.weight(.semibold)).foregroundStyle(Theme.link)
                        .contentTransition(.numericText())
                }
            }
            .accessibilityLabel("Ngày bắt đầu kỳ ngân sách")
            .accessibilityValue("ngày \(day)")
            if day != stored {
                Button("Lưu ngày bắt đầu") {
                    run {
                        let _: Settings = try await api.send(
                            .patch, "/profile/settings", body: .json(SettingsPatch(budgetCycleStartDay: day)))
                        // New bounds change the cycle in progress and what it has spent.
                        await load()
                        dayDraft = nil
                    }
                }
                .buttonStyle(.primary(busy: busy)).listRowSeparator(.hidden, edges: .top)
            }
        } footer: {
            Text("Có hiệu lực từ kỳ đang diễn ra. Khoản chi và hạn mức đã lưu giữ nguyên; tổng đã chi của kỳ này tính lại theo biên mới.")
        }
    }

    private func total(_ value: BudgetOverview) -> some View {
        let budget = value.budget
        let stored = budget.limitMinor.map { Money.minorToMajor($0, currency: budget.currency) } ?? ""
        let text = amountDraft ?? stored
        let limit = Money.majorToMinor(text, currency: budget.currency)
        return Section {
            MajorAmountField(label: "Hạn mức tổng \(budget.currency)", currency: budget.currency, text: Binding(
                get: { text }, set: { amountDraft = $0 }))
            if limit != budget.limitMinor {
                Button(budget.isSet ? "Cập nhật hạn mức" : "Đặt hạn mức") { save(limit, budget) }
                    .buttonStyle(.primary(busy: busy)).disabled(limit == nil)
                    .listRowInsets(EdgeInsets()).listRowBackground(Color.clear)
            }
            if budget.isSet {
                Button("Bỏ hạn mức", role: .destructive) { save(nil, budget) }
                    .foregroundStyle(Theme.error).disabled(busy)
                    .accessibilityHint("Từ kỳ này không còn hạn mức; các kỳ trước giữ nguyên")
            }
        } header: {
            Text("Hạn mức tổng (\(budget.currency))")
        } footer: {
            Text("Áp dụng từ \(BudgetText.cycle(budget.cycle).lowercasedFirst) trở đi, cho tới khi bạn đổi. Không chặn ghi khoản chi mới; số dư không chuyển sang kỳ sau.")
        }
    }

    private func limits(_ budget: Budget) -> some View {
        let format = { (amount: MinorAmount) in money.format(amount, budget.currency) }
        return Section {
            ForEach(budget.categories ?? []) { limit in
                let category = categories[limit.categoryId]
                let status = CategoryLimitStatus(limit)
                Button { editing = .existing(limit) } label: {
                    HStack(spacing: 12) {
                        CategoryBadge(category, size: 36)
                        VStack(alignment: .leading, spacing: 5) {
                            HStack {
                                Text(category?.name ?? "Danh mục").foregroundStyle(Theme.text)
                                Spacer()
                                Text(format(limit.limitMinor)).font(.amount(.subheadline)).foregroundStyle(Theme.text)
                            }
                            Meter(value: status.progress, color: status.color)
                            Text(status.text(format)).font(.footnote)
                                .foregroundStyle(status.tone == .over ? Theme.link : Theme.secondary)
                        }
                    }
                }
                .accessibilityElement(children: .ignore)
                .accessibilityAddTraits(.isButton)
                .accessibilityLabel(MoneyVisibility.spoken(
                    "\(category?.name ?? "Danh mục"): \(status.text(format)) trên hạn mức \(format(limit.limitMinor))"))
                .accessibilityHint("Sửa hoặc bỏ hạn mức này")
            }
            Button("Thêm hạn mức danh mục", systemImage: "plus") { editing = .new }
            if let sum = budget.categoryLimitsOverTotal {
                Label(
                    (money.hidden
                        ? "Tổng hạn mức danh mục lớn hơn hạn mức tổng."
                        : "Tổng hạn mức danh mục \(format(sum)) lớn hơn hạn mức tổng \(format(budget.limitMinor ?? .zero)).")
                        + " Billet vẫn giữ cả hai, chỉ nhắc để bạn cân lại.", systemImage: "info.circle")
                    .font(.footnote).foregroundStyle(Theme.link)
            }
        } header: {
            Text("Theo danh mục")
        } footer: {
            Text("Độc lập với hạn mức tổng, áp dụng từ \(BudgetText.cycle(budget.cycle).lowercasedFirst) trở đi. Có thể đặt cho vài danh mục bạn muốn để ý.")
        }
    }

    private func alerts(_ settings: Settings) -> some View {
        Section {
            HintToggle(
                title: "Cảnh báo ngân sách",
                hint: "Báo khi chi tới 80% và 100% hạn mức tổng hoặc hạn mức danh mục, mỗi mốc một lần trong kỳ.",
                isOn: settings.budgetAlertsEnabled
            ) { enabled in
                if !enabled || push.canSaveDirectly { setAlerts(enabled) } else { notificationRequest = { setAlerts(true) } }
            }
            .disabled(busy)
        }
    }

    private func setAlerts(_ enabled: Bool) {
        run { overview.value?.settings = try await api.updateSettings(SettingsPatch(budgetAlertsEnabled: enabled)) }
    }

    private func save(_ limit: MinorAmount?, _ budget: Budget) {
        run {
            overview.value?.budget = try await api.setLimit(limit, month: budget.month, currency: budget.currency)
            amountDraft = nil
        }
    }

    private func load() async { await overview.load { try await api.budgetOverview() } }

    private func run(_ action: @escaping () async throws -> Void) {
        guard !busy else { return }
        busy = true
        Task {
            defer { busy = false }
            do {
                try await action()
                Haptics.success()
            } catch {
                self.error = error.userMessage("Không thể lưu thay đổi")
            }
        }
    }
}

/// Types an amount in major units. Currencies without decimals are grouped while typing.
struct MajorAmountField: View {
    let label: String
    /// Shown before the amount where no section header names it.
    var title: String?
    let currency: String
    @Binding var text: String

    private var isWhole: Bool { Money.fractionDigits(currency) == 0 }

    var body: some View {
        HStack {
            if let title { Text(title).accessibilityHidden(true) }
            TextField("0", text: Binding(
                get: { isWhole ? AmountInput.grouped(text) : text },
                set: { text = isWhole ? AmountInput.digits($0) : $0 }))
                .keyboardType(isWhole ? .numberPad : .decimalPad)
                .font(.amount(title == nil ? .title3 : .body))
                .multilineTextAlignment(title == nil ? .leading : .trailing)
                .accessibilityLabel(label)
            Text(currency == "VND" ? "₫" : currency).foregroundStyle(Theme.secondary).accessibilityHidden(true)
        }
        // Text fields give the row no leading text to align its separator to.
        .alignmentGuide(.listRowSeparatorLeading) { $0[.leading] }
    }
}

/// Sets, changes or removes one category limit.
private struct LimitEditor: View {
    enum Target: Identifiable {
        case new, existing(BudgetCategoryLimit)
        var id: String { if case .existing(let limit) = self { limit.categoryId } else { "new" } }
    }

    let target: Target
    let budget: Budget
    let onSaved: (Budget) -> Void

    @Environment(\.apiClient) private var api
    @Environment(\.dismiss) private var dismiss
    @Environment(CategoryStore.self) private var categories
    @State private var categoryID: String?
    @State private var amount = ""
    @State private var action = FormAction()

    private var current: BudgetCategoryLimit? { if case .existing(let limit) = target { limit } else { nil } }
    private var choices: [Category] {
        let limited = Set((budget.categories ?? []).map(\.categoryId))
        return categories.all.filter { !limited.contains($0.id) }
    }
    private var limit: MinorAmount? { Money.majorToMinor(amount, currency: budget.currency) }

    var body: some View {
        NavigationStack {
            CardList {
                if current == nil {
                    Section("Chọn danh mục") {
                        if choices.isEmpty {
                            Text(categories.all.isEmpty ? "Đang tải danh mục…" : "Mọi danh mục đều đã có hạn mức.")
                                .foregroundStyle(Theme.secondary)
                        } else {
                            FlowLayout {
                                ForEach(choices) { category in
                                    Chip(label: category.name, systemImage: CategoryStyle.symbol(category.icon),
                                         isSelected: categoryID == category.id) { categoryID = category.id }
                                }
                            }
                        }
                    }
                }
                Section("Hạn mức mỗi kỳ (\(budget.currency))") {
                    MajorAmountField(label: "Hạn mức danh mục \(budget.currency)", currency: budget.currency, text: $amount)
                }
                FormError(message: action.error).listRowBackground(Color.clear)
                if current != nil {
                    Button("Bỏ hạn mức", role: .destructive) { save(nil) }
                        .foregroundStyle(Theme.error).disabled(action.isBusy)
                        .accessibilityHint("Từ kỳ này danh mục không còn hạn mức; các kỳ trước giữ nguyên")
                }
            }
            .navigationTitle(current.flatMap { categories[$0.categoryId]?.name } ?? "Hạn mức danh mục")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Hủy") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Lưu") { save(limit) }
                        .disabled(action.isBusy || categoryID == nil || limit == nil || limit == current?.limitMinor)
                }
            }
        }
        .tint(Theme.link)
        .presentationDetents([.medium, .large])
        .onAppear {
            guard let current else { return }
            categoryID = current.categoryId
            amount = Money.minorToMajor(current.limitMinor, currency: budget.currency)
        }
    }

    private func save(_ limit: MinorAmount?) {
        guard let categoryID else { return }
        action.run("Không thể lưu hạn mức danh mục") {
            onSaved(try await api.setLimit(limit, category: categoryID, month: budget.month, currency: budget.currency))
            Haptics.success()
            dismiss()
        }
    }
}
