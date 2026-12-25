import SwiftUI

/// One section of the settings in a sheet.
struct SettingsSheet: View {
    let section: SettingsSection
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Group {
                switch section {
                case .budget: BudgetSettings()
                case .reminder: ReminderSettings()
                case .categories: CategorySettings()
                case .export: ExportSettings()
                case .profile: ProfileSettings()
                case .about: AboutSettings()
                }
            }
            .canvas()
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Đóng", systemImage: "xmark") { dismiss() }
                }
            }
        }
        .tint(Theme.link)
        .presentationDetents(section == .about ? [.medium] : [.fraction(0.6), .large])
        .presentationDragIndicator(.visible)
    }

    private var title: String {
        switch section {
        case .budget: "Ngân sách"
        case .reminder: "Nhắc và tóm tắt"
        case .categories: "Quản lý danh mục"
        case .export: "Xuất dữ liệu"
        case .profile: "Thông tin hồ sơ"
        case .about: "Về Billet"
        }
    }
}

/// A switch with a line of explanation.
struct HintToggle: View {
    let title: String
    let hint: String
    let isOn: Bool
    let onChange: (Bool) -> Void

    var body: some View {
        Toggle(isOn: Binding(get: { isOn }, set: onChange)) {
            VStack(alignment: .leading, spacing: 3) {
                Text(title)
                Text(hint).font(.footnote).foregroundStyle(Theme.secondary)
            }
        }
        .tint(Theme.coral)
    }
}

/// The account's settings with one save at a time.
@MainActor @Observable
final class SettingsStore {
    let loader = Loader<Settings>()
    private(set) var isSaving = false
    /// The time on screen until it is saved.
    private(set) var reminderTimeDraft: String?
    var message: String?
    @ObservationIgnored private let api: APIClient

    init(api: APIClient) { self.api = api }
    var value: Settings? { loader.value }

    func load() async { await loader.load { try await api.send(.get, "/profile/settings") } }

    /// Shown at once. The wheel sends several values, and only the last one is saved, after a save
    /// that is still running.
    func setReminderTime(_ time: String, pause: Duration = .milliseconds(600)) {
        reminderTimeDraft = time
        Task {
            try? await Task.sleep(for: pause)
            while isSaving { try? await Task.sleep(for: .milliseconds(100)) }
            guard reminderTimeDraft == time else { return }
            await save(SettingsPatch(reminderEnabled: true, reminderTime: time))
            if reminderTimeDraft == time { reminderTimeDraft = nil }
        }
    }

    @discardableResult
    func save(_ patch: SettingsPatch) async -> Bool {
        guard !isSaving else { return false }
        isSaving = true
        message = nil
        defer { isSaving = false }
        do {
            loader.value = try await api.updateSettings(patch)
            Haptics.select()
            return true
        } catch {
            message = error.userMessage("Không thể lưu thay đổi")
            return false
        }
    }
}

/// Turns on something that arrives as a notification: explains the permission first when it is
/// missing, and saves only once it was given.
struct NotificationGate: ViewModifier {
    @Binding var request: (() -> Void)?
    @Environment(PushNotifications.self) private var push
    @State private var busy = false
    @State private var denied = false

    func body(content: Content) -> some View {
        content.sheet(isPresented: Binding(get: { request != nil }, set: { if !$0 { request = nil } })) {
            PermissionPrimer(
                permission: .notifications, denied: denied || push.permission == .denied, busy: busy,
                allow: allow, later: { request = nil })
                .presentationDetents([.medium, .large])
                .presentationBackground(Theme.canvas)
        }
        .onChange(of: push.permission) { _, permission in
            // Allowed in the system settings meanwhile.
            if permission == .granted, let action = request, !busy {
                request = nil
                action()
            }
        }
    }

    private func allow() {
        busy = true
        Task {
            let permission = await push.request()
            busy = false
            guard permission != .denied else {
                denied = true
                return
            }
            let action = request
            request = nil
            action?()
        }
    }
}

extension PushNotifications {
    /// Without push support the setting is still saved; other devices of the account may use it.
    var canSaveDirectly: Bool { permission == .granted || permission == .unavailable }
}
