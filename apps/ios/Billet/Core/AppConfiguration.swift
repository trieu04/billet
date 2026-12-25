import Foundation

/// Public client configuration, read from Info.plist (filled in from `Config/*.xcconfig`).
struct AppConfiguration {
    let apiBaseURL: URL
    let googleClientID: String?
    let appleSignInEnabled: Bool
    let version: String

    static let current = AppConfiguration(bundle: .main)

    init(bundle: Bundle) {
        func value(_ key: String) -> String? {
            let raw = (bundle.object(forInfoDictionaryKey: key) as? String)?
                .trimmingCharacters(in: .whitespacesAndNewlines)
            return raw.flatMap { $0.isEmpty ? nil : $0 }
        }
        guard let raw = value("BilletAPIBaseURL"), let url = URL(string: raw), url.host != nil else {
            fatalError("API_BASE_URL is missing or invalid in Config/*.xcconfig")
        }
        apiBaseURL = url
        googleClientID = value("BilletGoogleClientID")
        appleSignInEnabled = value("BilletAppleSignInEnabled") == "YES"
        version = value("CFBundleShortVersionString") ?? "–"
    }
}
