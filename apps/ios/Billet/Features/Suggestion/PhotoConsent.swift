import SwiftUI

/// An account's answer, on this device, to sending photos to the AI provider. Raise the version when
/// the provider or what it receives changes, so that everyone is asked again.
struct PhotoConsent {
    /// The provider named in the privacy policy. It has to match the one the server uses.
    static let provider = "Google AI Studio"
    private static let version = 1

    var defaults: UserDefaults = .standard
    let userID: String

    private var key: String { "billet.photoConsent.v\(Self.version).\(userID)" }
    /// `nil` until the user has answered.
    var isAllowed: Bool? { defaults.object(forKey: key) as? Bool }
    func save(_ allowed: Bool) { defaults.set(allowed, forKey: key) }
}

/// Asks before the first photo leaves for the AI provider. Both answers are final until they are
/// changed in the settings, so the sheet cannot be swiped away without one.
struct PhotoConsentSheet: View {
    let answer: (Bool) -> Void

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                Image(systemName: "sparkles")
                    .font(.system(size: 34, weight: .semibold)).foregroundStyle(Theme.link)
                    .frame(width: 84, height: 84).background(Theme.peach, in: .circle)
                    .accessibilityHidden(true)
                Text("Gửi ảnh cho AI để gợi ý?").font(.title3.bold()).accessibilityAddTraits(.isHeader)
                Text("Billet có thể gửi ảnh khoản chi tới \(PhotoConsent.provider), dịch vụ AI của Google, để nhận ra loại ảnh và gợi ý danh mục.")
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
                        "Billet vẫn đọc hóa đơn ngay trên máy. Bạn đổi lại được trong Hồ sơ › Gợi ý tự động.")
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
