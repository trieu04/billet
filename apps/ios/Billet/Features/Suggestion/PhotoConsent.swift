import SwiftUI

/// An account's answers, on this device, to sending photos to each AI provider the server names.
/// Raise the version when what a provider receives changes, so that everyone is asked again.
struct PhotoConsent {
    private static let version = 2

    var defaults: UserDefaults = .standard
    let userID: String

    private var key: String { "billet.photoConsent.v\(Self.version).\(userID)" }
    /// By provider id. A provider the user has not been asked about is missing.
    var answers: [String: Bool] { defaults.dictionary(forKey: key) as? [String: Bool] ?? [:] }
    func save(_ answers: [String: Bool]) { defaults.set(answers, forKey: key) }
}

/// What the user is asked while a photo waits.
struct PhotoQuestion: Identifiable, Equatable {
    /// Providers without an answer; the answer covers all of them.
    var providers: [DecisionProvider]
    /// Providers the user allowed before, which keep receiving photos either way.
    var allowed: [DecisionProvider] = []

    var id: [String] { providers.map(\.id) }
}

extension [DecisionProvider] {
    /// "Google AI Studio và OpenAI"
    var names: String { map(\.name).formatted(.list(type: .and).locale(Locale(identifier: "vi_VN"))) }
}

/// Asks before the first photo leaves for an AI provider. Both answers are final until they are
/// changed in the settings, so the sheet cannot be swiped away without one.
struct PhotoConsentSheet: View {
    let question: PhotoQuestion
    let answer: (Bool) -> Void

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                Image(systemName: "sparkles")
                    .font(.system(size: 34, weight: .semibold)).foregroundStyle(Theme.link)
                    .frame(width: 84, height: 84).background(Theme.peach, in: .circle)
                    .accessibilityHidden(true)
                Text("Gửi ảnh cho AI để gợi ý?").font(.title3.bold()).accessibilityAddTraits(.isHeader)
                Text("Billet có thể gửi ảnh khoản chi tới \(question.providers.names), dịch vụ AI của bên thứ ba, để nhận ra loại ảnh và gợi ý danh mục.")
                    .font(.subheadline).foregroundStyle(Theme.secondary)
                VStack(alignment: .leading, spacing: 14) {
                    point(
                        "paperplane", "Được gửi",
                        "Bản thu nhỏ của ảnh, tên các danh mục và lựa chọn cá nhân của bạn.")
                    point(
                        "lock", "Không gửi kèm",
                        "Vị trí, giờ chụp, số tiền bạn nhập và thông tin tài khoản.")
                    point(
                        "iphone", "Nếu không đồng ý",
                        "\(refusal) Bạn đổi lại được trong Hồ sơ › Gợi ý tự động.")
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .multilineTextAlignment(.leading)
                .card(padding: 16, radius: 18)
                Link("Chính sách quyền riêng tư", destination: LegalPage.privacy)
                    .font(.subheadline.weight(.semibold)).foregroundStyle(Theme.link).frame(minHeight: 44)
            }
            .foregroundStyle(Theme.text)
            .multilineTextAlignment(.center)
            .padding(.horizontal, 24)
            .padding(.top, 32)
        }
        .scrollBounceBehavior(.basedOnSize)
        .safeAreaInset(edge: .bottom) {
            VStack(spacing: 10) {
                Button("Cho phép gửi ảnh") { answer(true) }.buttonStyle(.primary)
                Button("Không gửi ảnh") { answer(false) }.buttonStyle(.secondary)
            }
            .padding(.horizontal, 24)
            .padding(.vertical, 12)
            .background(Theme.canvas)
        }
        .presentationDetents([.large])
        .presentationBackground(Theme.canvas)
        .interactiveDismissDisabled()
    }

    private var refusal: String {
        question.allowed.isEmpty
            ? "Billet vẫn đọc hóa đơn ngay trên máy."
            : "Billet chỉ gửi ảnh tới \(question.allowed.names) như bạn đã cho phép."
    }

    private func point(_ symbol: String, _ title: String, _ text: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 12) {
            Image(systemName: symbol).foregroundStyle(Theme.link).frame(width: 24).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.subheadline.weight(.semibold))
                Text(text).font(.subheadline).foregroundStyle(Theme.secondary)
            }
        }
        .accessibilityElement(children: .combine)
    }
}
