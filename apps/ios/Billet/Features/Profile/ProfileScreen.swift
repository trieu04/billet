import SwiftUI

struct ProfileScreen: View {
    @Environment(\.apiClient) private var api
    @Environment(Router.self) private var router
    @Environment(Session.self) private var session
    @Environment(MoneyVisibility.self) private var money
    @Environment(AppLock.self) private var lock
    @Environment(AppearanceController.self) private var appearance
    @State private var profile = Loader<Profile>()
    @State private var budget = Loader<Budget>()
    @State private var currencies = ["VND", "USD", "EUR", "JPY"]
    @State private var error: String?
    @State private var confirmingLogout = false
    @State private var confirmingTimezone = false
    @State private var deletingAccount = false
    @State private var isSaving = false

    private var settings: Settings? { profile.value?.settings }

    var body: some View {
        CardList {
            Section { identity }
            if let error = profile.error {
                ErrorBanner(message: error) { Task { await load() } }.listRowInsets(EdgeInsets()).listRowBackground(Color.clear)
            }
            Section { budgetRow }
            Section("Hiển thị") {
                currencyPicker
                appearancePicker
                timezoneRow
                Toggle("Ẩn số tiền trên máy này", isOn: Binding(get: { money.hidden }, set: { money.hidden = $0 }))
                    .tint(Theme.coral)
            }
            Section("Ghi chép") {
                link("Nhắc và tóm tắt", "bell", reminderHint) { router.openSettings(.reminder) }
                link("Quản lý danh mục", "square.grid.2x2") { router.openSettings(.categories) }
                link("Gợi ý tự động", "sparkles", settings?.suggestionsEnabled == false ? "Đang tắt" : "Gợi ý từ ảnh và quy tắc") {
                    router.push(.suggestions)
                }
            }
            Section {
                Toggle(isOn: Binding(get: { lock.isEnabled }, set: { value in Task { await lock.setEnabled(value) } })) {
                    Label("Khóa bằng \(lock.biometryName)", systemImage: "lock")
                }
                .tint(Theme.coral)
                .disabled(!lock.isAvailable && !lock.isEnabled)
                link("Xuất dữ liệu", "square.and.arrow.up") { router.openSettings(.export) }
                page("Chính sách quyền riêng tư", "hand.raised", LegalPage.privacy)
                page("Điều khoản sử dụng", "doc.text", LegalPage.terms)
                link("Về Billet", "info.circle") { router.openSettings(.about) }
            } header: {
                Text("Riêng tư và dữ liệu")
            } footer: {
                if !lock.isAvailable, !lock.isEnabled { Text("Thiết bị chưa thiết lập sinh trắc nên khóa ứng dụng đang tắt.") }
            }
            Section {
                Button("Đăng xuất") { confirmingLogout = true }
                    .confirmationDialog("Đăng xuất khỏi Billet?", isPresented: $confirmingLogout, titleVisibility: .visible) {
                        Button("Đăng xuất", role: .destructive) { Task { await session.logout() } }
                        Button("Hủy", role: .cancel) {}
                    } message: {
                        Text("Bạn sẽ cần đăng nhập lại để xem nhật ký.")
                    }
                Button("Xóa tài khoản") { deletingAccount = true }
                    .foregroundStyle(Theme.error)
                    .accessibilityHint("Xóa vĩnh viễn tài khoản và toàn bộ dữ liệu Billet")
            }
        }
        .foregroundStyle(Theme.text)
        .navigationTitle("Hồ sơ")
        .navigationBarTitleDisplayMode(.inline)
        .refreshable { await load() }
        .task(id: router.revision) { await load() }
        .sheet(isPresented: $deletingAccount) { DeleteAccountSheet() }
        .alert("Dùng múi giờ thiết bị?", isPresented: $confirmingTimezone) {
            Button("Cập nhật") { save(SettingsPatch(timezone: TimeZone.current.identifier)) }
            Button("Hủy", role: .cancel) {}
        } message: {
            Text("\(settings?.timezone ?? "…") → \(TimeZone.current.identifier)")
        }
        .alert("Không thể cập nhật", isPresented: Binding(get: { error != nil }, set: { if !$0 { error = nil } })) {
            Button("Đóng", role: .cancel) {}
        } message: {
            Text(error ?? "")
        }
    }

    private var identity: some View {
        Button { router.openSettings(.profile) } label: {
            HStack(spacing: 14) {
                Text(profile.value?.displayName.trimmed.first.map { String($0).uppercased() } ?? "…")
                    .font(.title2.bold()).foregroundStyle(Theme.ink)
                    .frame(width: 58, height: 58).background(Color(hex: 0xF4B89C), in: .circle)
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 3) {
                    Text(profile.value?.displayName ?? (profile.error == nil ? "Đang tải…" : "Không thể tải hồ sơ")).font(.title3.bold())
                    Text("Đã lưu \(profile.value?.expenseCount ?? 0) khoảnh khắc").font(.subheadline).foregroundStyle(Theme.secondary)
                }
                Spacer()
                chevron
            }
            .padding(.vertical, 4)
        }
        .accessibilityHint("Mở để chỉnh sửa thông tin hồ sơ")
    }

    private var budgetRow: some View {
        let value = budget.value
        let currency = value?.currency ?? "VND"
        let limit = value?.limitMinor
        return Button { router.openSettings(.budget) } label: {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text("Ngân sách " + (value.map { BudgetText.cycle($0.cycle).lowercasedFirst } ?? "tháng này"))
                        .font(.subheadline).foregroundStyle(Theme.secondary)
                    Spacer()
                    chevron
                }
                Text(money.format(value?.spentMinor ?? .zero, currency)).font(.amount(.title2))
                    + Text(" / \(limit.map { money.format($0, currency) } ?? "Chưa đặt")").font(.subheadline).foregroundStyle(Theme.secondary)
                Meter(value: limit.map { $0 > 0 ? (value?.spentMinor.double ?? 0) / $0.double : 0 } ?? 0, color: Theme.coral)
                Text(budgetHint(value)).font(.footnote).foregroundStyle(Theme.secondary)
            }
            .padding(.vertical, 4)
        }
        .accessibilityElement(children: .combine)
        .accessibilityHint("Mở để đặt hạn mức tháng")
    }

    private func budgetHint(_ budget: Budget?) -> String {
        guard let budget, let remaining = budget.remainingMinor else { return "Bạn chưa đặt ngân sách tháng này" }
        return remaining < 0
            ? "Vượt hạn mức \(money.format(-remaining, budget.currency))"
            : "Còn \(money.format(remaining, budget.currency)) cho \(budget.today?.daysLeft ?? 0) ngày"
    }

    private var currencyPicker: some View {
        Picker("Tiền tệ", selection: Binding(
            get: { settings?.defaultCurrency ?? "VND" }, set: { save(SettingsPatch(defaultCurrency: $0)) })
        ) {
            ForEach(currencies, id: \.self) { Text(Self.currencyName($0)).tag($0) }
        }
        .tint(Theme.secondary).disabled(settings == nil || isSaving)
    }

    private var appearancePicker: some View {
        Picker("Giao diện", selection: Binding(get: { appearance.value }, set: { value in
            appearance.set(value)
            save(SettingsPatch(appearance: value))
        })) {
            ForEach(Appearance.allCases) { Text($0.label).tag($0) }
        }
        .tint(Theme.secondary)
    }

    private var timezoneRow: some View {
        let isCurrent = settings?.timezone == TimeZone.current.identifier
        return LabeledContent("Múi giờ") {
            VStack(alignment: .trailing, spacing: 2) {
                Text(settings?.timezone ?? "…").foregroundStyle(Theme.secondary)
                if settings != nil, !isCurrent {
                    Button("Dùng múi giờ thiết bị") { confirmingTimezone = true }
                        .font(.footnote).foregroundStyle(Theme.link).disabled(isSaving)
                }
            }
        }
    }

    private var reminderHint: String {
        guard let settings else { return "…" }
        let reminder = settings.reminderEnabled ? "Nhắc lúc \(settings.reminderTime ?? "20:00")" : "Nhắc đang tắt"
        return settings.summaryEnabled ? "\(reminder) · Tóm tắt đang bật" : reminder
    }

    private var chevron: some View {
        Image(systemName: "chevron.right").font(.footnote.weight(.semibold)).foregroundStyle(Theme.secondary).accessibilityHidden(true)
    }

    private func link(_ title: String, _ symbol: String, _ hint: String? = nil, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack {
                Label {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(title)
                        if let hint { Text(hint).font(.footnote).foregroundStyle(Theme.secondary) }
                    }
                } icon: {
                    Image(systemName: symbol).foregroundStyle(Theme.link)
                }
                Spacer()
                chevron
            }
        }
    }

    private func page(_ title: String, _ symbol: String, _ url: URL) -> some View {
        Link(destination: url) {
            HStack {
                Label {
                    Text(title).foregroundStyle(Theme.text)
                } icon: {
                    Image(systemName: symbol).foregroundStyle(Theme.link)
                }
                Spacer()
                Image(systemName: "arrow.up.right").font(.footnote.weight(.semibold)).foregroundStyle(Theme.secondary)
                    .accessibilityHidden(true)
            }
        }
        .accessibilityHint("Mở trong trình duyệt")
    }

    private static func currencyName(_ code: String) -> String {
        switch code {
        case "VND": "Việt Nam đồng (VND)"
        case "USD": "Đô la Mỹ (USD)"
        case "EUR": "Euro (EUR)"
        case "JPY": "Yên Nhật (JPY)"
        default: code
        }
    }

    private func load() async {
        async let options: SettingsOptions? = try? api.send(.get, "/profile/settings/options")
        await profile.load { try await api.send(.get, "/profile") }
        if let currency = settings?.defaultCurrency { await budget.load { try await api.budget(currency) } }
        if let values = await options?.currencies, !values.isEmpty { currencies = values }
    }

    private func save(_ patch: SettingsPatch) {
        isSaving = true
        Task {
            defer { isSaving = false }
            do {
                profile.value?.settings = try await api.updateSettings(patch)
                if let currency = patch.defaultCurrency { await budget.load { try await api.budget(currency) } }
            } catch {
                self.error = error.userMessage("Vui lòng thử lại.")
                if patch.appearance != nil, let stored = settings?.appearance { appearance.set(stored) }
            }
        }
    }
}

/// Deleting an account needs a typed word, because nothing can be recovered.
private struct DeleteAccountSheet: View {
    @Environment(Session.self) private var session
    @Environment(\.dismiss) private var dismiss
    @State private var word = ""
    @State private var action = FormAction()

    private static let required = "Delete"

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text("Toàn bộ khoản chi, ảnh, danh mục, cài đặt và phiên đăng nhập sẽ bị xóa vĩnh viễn. Hành động này không thể hoàn tác.")
                        .foregroundStyle(Theme.secondary)
                    Text("Nhập **\(Self.required)** để xác nhận")
                    TextField(Self.required, text: $word)
                        .textInputAutocapitalization(.never).autocorrectionDisabled()
                        .padding(14).background(Theme.card, in: .rect(cornerRadius: 14))
                        .accessibilityLabel("Nhập \(Self.required) để xác nhận xóa tài khoản")
                    FormError(message: action.error)
                    Button(action.isBusy ? "Đang xóa…" : "Xóa tài khoản") {
                        action.run("Vui lòng thử lại.") {
                            let code = try await session.requestAccountDeletion()
                            try await session.deleteAccount(confirmationCode: code)
                        }
                    }
                    .buttonStyle(.secondary(tint: Theme.error))
                    .disabled(word.trimmed != Self.required || action.isBusy)
                }
                .padding(20)
            }
            .foregroundStyle(Theme.text)
            .canvas()
            .navigationTitle("Xóa tài khoản?")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Hủy") { dismiss() }.disabled(action.isBusy) } }
        }
        .presentationDetents([.medium, .large])
        .interactiveDismissDisabled(action.isBusy)
    }
}
