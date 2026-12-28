import SwiftUI

struct ProfileSettings: View {
    @Environment(\.apiClient) private var api
    @Environment(\.dismiss) private var dismiss
    @Environment(Session.self) private var session
    @State private var profile = Loader<Profile>()
    @State private var name = ""
    @State private var action = FormAction()

    var body: some View {
        CardList {
            if let profile = profile.value {
                Section("Tên hiển thị") {
                    TextField("Tên hiển thị", text: $name.limited(100)).textContentType(.name).textInputAutocapitalization(.words)
                }
                Section {
                    LabeledContent("Tên đăng nhập", value: "@\(profile.username)").textSelection(.enabled)
                    LabeledContent("Email", value: profile.email ?? "…").textSelection(.enabled)
                }
                Section {
                    Button("Lưu hồ sơ", action: save).buttonStyle(.primary(busy: action.isBusy))
                        .disabled(action.isBusy || name.nonBlank == nil || name.trimmed == profile.displayName)
                        .listRowInsets(EdgeInsets()).listRowBackground(Color.clear)
                } footer: {
                    FormError(message: action.error)
                }
            } else if let error = profile.error {
                ErrorBanner(message: error) { Task { await load() } }.listRowInsets(EdgeInsets()).listRowBackground(Color.clear)
            } else {
                ProgressView().frame(maxWidth: .infinity).listRowBackground(Color.clear)
            }
        }
        .task { await load() }
    }

    private func load() async {
        await profile.load { try await api.send(.get, "/profile") }
        if let profile = profile.value { name = profile.displayName }
    }

    private func save() {
        action.run("Không thể cập nhật hồ sơ") {
            try await api.perform(.patch, "/profile", body: .json(["displayName": name.trimmed]))
            await session.refreshUser()
            Haptics.success()
            dismiss()
        }
    }
}

struct AboutSettings: View {
    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                Wordmark(height: 48).padding(.top, 24)
                Text("Nhật ký chi tiêu bằng hình ảnh — lưu lại khoảnh khắc trước, hiểu tiền bạc sau.")
                    .foregroundStyle(Theme.secondary).multilineTextAlignment(.center)
                Text("Phiên bản \(AppConfiguration.current.version)").font(.footnote).foregroundStyle(Theme.secondary)
                    .textSelection(.enabled)
            }
            .frame(maxWidth: .infinity)
            .padding(24)
        }
    }
}
