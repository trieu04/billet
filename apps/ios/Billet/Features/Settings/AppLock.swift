import LocalAuthentication
import SwiftUI

/// Locks the app behind Face ID, Touch ID or the device passcode. The choice stays on this device.
@MainActor @Observable
final class AppLock {
    private static let key = "billet.biometric-lock"

    private(set) var isAvailable = false
    private(set) var isEnabled = false
    private(set) var isLocked = false
    /// Locked while the app was open, so its screens stay alive under the lock.
    private(set) var keepsContent = false
    private(set) var biometryName = "Face ID"
    @ObservationIgnored private let keychain: Keychain
    @ObservationIgnored private let context: () -> LAContext
    @ObservationIgnored private var isAuthenticating = false
    /// The system prompt itself deactivates the app, so becoming active alone must not ask again.
    @ObservationIgnored private var asksOnReturn = true

    init(keychain: Keychain = Keychain(), context: @escaping () -> LAContext = { LAContext() }) {
        self.keychain = keychain
        self.context = context
        refreshAvailability()
        // Biometrics that failed too often are unavailable for a while; the passcode still unlocks.
        isEnabled = keychain.string(Self.key) == "enabled"
            && context().canEvaluatePolicy(.deviceOwnerAuthentication, error: nil)
        isLocked = isEnabled
    }

    func refreshAvailability() {
        let context = context()
        isAvailable = context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: nil)
        biometryName = switch context.biometryType {
        case .touchID: "Touch ID"
        case .opticID: "Optic ID"
        default: "Face ID"
        }
    }

    /// Going to the background locks at once, so the app switcher never shows the journal.
    func didEnterBackground(hasContent: Bool) {
        guard isEnabled else { return }
        asksOnReturn = true
        guard !isLocked else { return }
        isLocked = true
        keepsContent = hasContent
    }

    /// Asks without a tap, once per launch or return. After a cancel the button asks again.
    func unlockOnReturn() async {
        guard isLocked, asksOnReturn else { return }
        asksOnReturn = false
        await unlock()
    }

    @discardableResult
    func unlock() async -> Bool {
        guard !isAuthenticating else { return false }
        isAuthenticating = true
        defer { isAuthenticating = false }
        let context = context()
        context.localizedCancelTitle = "Hủy"
        context.localizedFallbackTitle = "Dùng mật mã thiết bị"
        let success = (try? await context.evaluatePolicy(
            .deviceOwnerAuthentication, localizedReason: "Mở khóa Billet")) ?? false
        if success { open() }
        return success
    }

    func setEnabled(_ enabled: Bool) async {
        if enabled {
            guard isAvailable, await unlock() else { return }
        }
        keychain.set(enabled ? "enabled" : nil, for: Self.key)
        isEnabled = enabled
        open()
    }

    private func open() {
        isLocked = false
        keepsContent = false
    }
}

/// Shows the lock in a window above sheets and covers. What was typed under it survives.
@MainActor
final class LockCover {
    private var window: UIWindow?

    func show(_ content: some View) {
        guard window == nil,
              let scene = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }).first
        else { return }
        scene.windows.forEach { $0.endEditing(true) }
        let window = UIWindow(windowScene: scene)
        window.windowLevel = .alert + 1
        window.rootViewController = UIHostingController(rootView: content)
        window.overrideUserInterfaceStyle = scene.windows.first?.overrideUserInterfaceStyle ?? .unspecified
        window.makeKeyAndVisible()
        // The system takes its app switcher picture right after this.
        window.layoutIfNeeded()
        self.window = window
    }

    func hide() {
        guard let window else { return }
        self.window = nil
        window.isHidden = true
        window.windowScene?.windows.first { $0 !== window }?.makeKey()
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
