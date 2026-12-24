import SwiftUI
import UIKit

/// The account's light or dark choice, cached so launches do not flash the wrong one.
@MainActor @Observable
final class AppearanceController {
    private static let key = "billet.appearance"
    @ObservationIgnored private let defaults: UserDefaults
    private(set) var value: Appearance

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        value = defaults.string(forKey: Self.key).flatMap(Appearance.init) ?? .system
    }

    func set(_ value: Appearance) {
        self.value = value
        defaults.set(value.rawValue, forKey: Self.key)
        apply()
    }

    /// Set on the windows, so sheets and covers follow as well. `preferredColorScheme` cannot go
    /// back to the system value while a sheet is open.
    func apply() {
        let style: UIUserInterfaceStyle = switch value {
        case .system: .unspecified
        case .light: .light
        case .dark: .dark
        }
        for scene in UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }) {
            scene.windows.forEach { $0.overrideUserInterfaceStyle = style }
        }
    }
}
