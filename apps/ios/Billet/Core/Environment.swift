import SwiftUI

extension EnvironmentValues {
    /// Set at the app root. Without it the first request fails loudly.
    var apiClient: APIClient {
        get { self[APIClientKey.self] }
        set { self[APIClientKey.self] = newValue }
    }
}

private struct APIClientKey: EnvironmentKey {
    static let defaultValue = APIClient(
        baseURL: URL(string: "http://invalid.localhost")!, tokens: KeychainTokenStore(keychain: Keychain(service: "vn.devt.billet.unset")))
}
