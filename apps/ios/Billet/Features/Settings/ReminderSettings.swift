import SwiftUI

/// Daily reminder, weekly and monthly summaries, and how much notifications reveal.
struct ReminderSettings: View {
    @Environment(\.apiClient) private var api
    @Environment(PushNotifications.self) private var push
    @State private var store: SettingsStore?
    @State private var notificationRequest: (() -> Void)?

    private static let quickTimes = ["08:00", "12:00", "20:00", "21:30"]

    var body: some View {
        CardList {
            if let store, let settings = store.value {
                reminder(settings, store)
                summary(settings, store)
                if let message = store.message { FormError(message: message).listRowBackground(Color.clear) }
            } else if let error = store?.loader.error {
                ErrorBanner(message: error) { Task { await store?.load() } }.listRowInsets(EdgeInsets()).listRowBackground(Color.clear)
            } else {
                ProgressView().frame(maxWidth: .infinity).listRowBackground(Color.clear)
            }
        }
        .modifier(NotificationGate(request: $notificationRequest))
        .task {
            let store = store ?? SettingsStore(api: api)
            self.store = store
            await store.load()
        }
    }

    private func reminder(_ settings: Settings, _ store: SettingsStore) -> some View {
        let time = settings.reminderTime ?? "20:00"
        return Section {
            HintToggle(
                title: "Nhắc mỗi ngày", hint: "Billet tạo một lời nhắc theo múi giờ tài khoản.", isOn: settings.reminderEnabled
            ) { enabled in
                gate(enabled) {
                    save(store, SettingsPatch(reminderEnabled: enabled, reminderTime: .some(enabled ? time : nil)))
                }
            }
            .disabled(store.isSaving)
            if settings.reminderEnabled {
                DatePicker("Giờ nhắc", selection: Binding(
                    get: { Self.date(time) }, set: { setTime(DateText.time($0), store) }), displayedComponents: .hourAndMinute)
                    .environment(\.locale, Money.vietnamese)
                FlowLayout {
                    ForEach(Self.quickTimes, id: \.self) { value in
                        Chip(label: value, isSelected: time == value) { setTime(value, store) }
                    }
                }
            }
            if push.permission == .denied {
                Button { SystemSettings.open() } label: {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("Thông báo đang tắt · Mở Cài đặt").foregroundStyle(Theme.link)
                        Text("Bật thông báo cho Billet để nhận lời nhắc. Bạn vẫn ghi khoản chi như thường.")
                            .font(.footnote).foregroundStyle(Theme.secondary)
                    }
                }
            }
        }
    }

    private func summary(_ settings: Settings, _ store: SettingsStore) -> some View {
        Section {
            HintToggle(
                title: "Tóm tắt tuần và tháng",
                hint: "9:00 thứ Hai cho tuần trước, 9:00 ngày đầu kỳ ngân sách cho kỳ vừa đóng. Tuần hay kỳ không có khoản chi thì không gửi.",
                isOn: settings.summaryEnabled
            ) { enabled in gate(enabled) { save(store, SettingsPatch(summaryEnabled: enabled)) } }
            HintToggle(
                title: "Ẩn số tiền trong thông báo",
                hint: "Tóm tắt và cảnh báo ngân sách chỉ ghi phần trăm và số khoảnh khắc.",
                isOn: settings.notificationAmountsHidden
            ) { save(store, SettingsPatch(notificationAmountsHidden: $0)) }
        }
        .disabled(store.isSaving)
    }

    private func gate(_ enabled: Bool, _ action: @escaping () -> Void) {
        if !enabled || push.canSaveDirectly { action() } else { notificationRequest = action }
    }

    private func setTime(_ time: String, _ store: SettingsStore) {
        // Shown at once; the wheel sends several values, and only the last one is saved.
        store.loader.value?.reminderTime = time
        Task {
            try? await Task.sleep(for: .milliseconds(600))
            guard store.value?.reminderTime == time else { return }
            await store.save(SettingsPatch(reminderEnabled: true, reminderTime: time))
        }
    }

    private func save(_ store: SettingsStore, _ patch: SettingsPatch) { Task { await store.save(patch) } }

    private static func date(_ time: String) -> Date {
        let parts = time.split(separator: ":").compactMap { Int($0) }
        return Calendar.billet.date(bySettingHour: parts.first ?? 20, minute: parts.dropFirst().first ?? 0, second: 0, of: Date()) ?? Date()
    }
}
