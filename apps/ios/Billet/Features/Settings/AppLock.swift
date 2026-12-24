import LocalAuthentication
import SwiftUI

/// Locks the app behind Face ID, Touch ID or the device passcode. The choice stays on this device.
@MainActor @Observable
final class AppLock {
    private static let key = "billet.biometric-lock"

    private(set) var isAvailable = false
    private(set) var isEnabled = false
    private(set) var isLocked = false
    private(set) var biometryName = "Face ID"
    @ObservationIgnored private let keychain: Keychain
    @ObservationIgnored private var isAuthenticating = false

    init(keychain: Keychain = Keychain()) {
        self.keychain = keychain
        refreshAvailability()
        isEnabled = isAvailable && keychain.string(Self.key) == "enabled"
        isLocked = isEnabled
    }

    func refreshAvailability() {
        let context = LAContext()
        isAvailable = context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: nil)
        biometryName = switch context.biometryType {
        case .touchID: "Touch ID"
        case .opticID: "Optic ID"
        default: "Face ID"
        }
    }

    /// Going to the background locks at once, so the app switcher never shows the journal.
    func didEnterBackground() { if isEnabled { isLocked = true } }

    @discardableResult
    func unlock() async -> Bool {
        guard !isAuthenticating else { return false }
        isAuthenticating = true
        defer { isAuthenticating = false }
        let context = LAContext()
        context.localizedCancelTitle = "Hủy"
        context.localizedFallbackTitle = "Dùng mật mã thiết bị"
        let success = (try? await context.evaluatePolicy(
            .deviceOwnerAuthentication, localizedReason: "Mở khóa Billet")) ?? false
        if success { isLocked = false }
        return success
    }

    func setEnabled(_ enabled: Bool) async {
        if enabled {
            guard isAvailable, await unlock() else { return }
        }
        keychain.set(enabled ? "enabled" : nil, for: Self.key)
        isEnabled = enabled
        isLocked = false
    }
}

struct LockScreen: View {
    @Environment(AppLock.self) private var lock
    @Environment(Session.self) private var session

    var body: some View {
        VStack(spacing: 14) {
            Spacer()
            Image(systemName: "lock.fill").font(.system(size: 34, weight: .semibold)).foregroundStyle(Theme.link)
                .frame(width: 88, height: 88).background(Theme.peach, in: .circle)
            Text("Billet đang được khóa").font(.title2.bold()).accessibilityAddTraits(.isHeader)
            Text("Xác thực bằng sinh trắc hoặc mật mã thiết bị để tiếp tục.")
                .font(.subheadline).foregroundStyle(Theme.secondary)
            Spacer()
            Button("Mở khóa") { Task { await lock.unlock() } }.buttonStyle(.primary)
            Button("Đăng xuất") { Task { await session.logout() } }.buttonStyle(.secondary)
        }
        .multilineTextAlignment(.center)
        .foregroundStyle(Theme.text)
        .padding(24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .canvas()
        .accessibilityAddTraits(.isModal)
    }
}
