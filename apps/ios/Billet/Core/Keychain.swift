import Foundation
import Security

/// Small string values in the device-only Keychain.
struct Keychain: Sendable {
    var service = "vn.devt.billet"

    private func query(_ key: String) -> [CFString: Any] {
        [kSecClass: kSecClassGenericPassword, kSecAttrService: service, kSecAttrAccount: key]
    }

    func string(_ key: String) -> String? {
        var request = query(key)
        request[kSecReturnData] = true
        request[kSecMatchLimit] = kSecMatchLimitOne
        var result: CFTypeRef?
        guard SecItemCopyMatching(request as CFDictionary, &result) == errSecSuccess,
              let data = result as? Data
        else { return nil }
        return String(data: data, encoding: .utf8)
    }

    func set(_ value: String?, for key: String) {
        guard let value else {
            SecItemDelete(query(key) as CFDictionary)
            return
        }
        let attributes: [CFString: Any] = [
            kSecValueData: Data(value.utf8),
            kSecAttrAccessible: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
        ]
        if SecItemUpdate(query(key) as CFDictionary, attributes as CFDictionary) == errSecItemNotFound {
            SecItemAdd(query(key).merging(attributes) { $1 } as CFDictionary, nil)
        }
    }
}

struct KeychainTokenStore: TokenStore {
    var keychain = Keychain()
    private let accessKey = "billet.access-token"
    private let refreshKey = "billet.refresh-token"

    func load() -> AuthTokens? {
        guard let access = keychain.string(accessKey) else { return nil }
        return AuthTokens(access: access, refresh: keychain.string(refreshKey))
    }

    func save(_ tokens: AuthTokens?) {
        keychain.set(tokens?.access, for: accessKey)
        keychain.set(tokens?.refresh, for: refreshKey)
    }
}
