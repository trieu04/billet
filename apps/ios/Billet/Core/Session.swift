import Foundation
import Observation

/// The signed-in account. Tokens stay in the Keychain; views only see whether there is a session.
@MainActor @Observable
final class Session {
    enum State: Equatable { case restoring, signedOut, signedIn }

    private(set) var state: State = .restoring
    /// Missing while signed in only when the server could not be reached at launch.
    private(set) var user: User?
    @ObservationIgnored let api: APIClient
    @ObservationIgnored private let tokens: TokenStore
    @ObservationIgnored private var beforeLogout: [() async -> Void] = []
    @ObservationIgnored private var afterLogout: [() async -> Void] = []

    init(api: APIClient, tokens: TokenStore) {
        self.api = api
        self.tokens = tokens
    }

    var isSignedIn: Bool { state == .signedIn }

    /// Cleanup that still needs the token, such as unregistering the push device.
    func onBeforeLogout(_ task: @escaping () async -> Void) { beforeLogout.append(task) }
    /// Removes private data of the account that just left this device.
    func onAfterLogout(_ task: @escaping () async -> Void) { afterLogout.append(task) }

    func restore() async {
        await api.setSignedOutHandler { [weak self] in
            Task { @MainActor in await self?.finishLogout() }
        }
        guard tokens.load() != nil else {
            state = .signedOut
            return
        }
        do {
            user = try await api.send(.get, "/auth/me")
            state = .signedIn
        } catch let error as APIError where error.status == 401 {
            tokens.save(nil)
            await finishLogout()
        } catch {
            // An unreachable server says nothing about whether the session is still valid.
            if tokens.load() == nil { await finishLogout() } else { state = .signedIn }
        }
    }

    func loadUserIfMissing() async {
        guard state == .signedIn, user == nil else { return }
        user = try? await api.send(.get, "/auth/me")
    }

    /// After the profile changed.
    func refreshUser() async {
        guard let next: User = try? await api.send(.get, "/auth/me"), user?.id == next.id else { return }
        user = next
    }

    func login(identifier: String, password: String) async throws {
        try await authenticate("/auth/login", ["identifier": identifier.trimmed, "password": password])
    }

    func requestRegistration(email: String) async throws {
        try await api.perform(
            .post, "/auth/register/verification/request",
            body: .json(["method": "email", "email": email]), authenticated: false)
    }

    func register(email: String, password: String, code: String) async throws {
        struct Verification: Decodable { let verificationToken: String }
        struct Registration: Encodable {
            let email, password, code: String
            let verificationTokens: [String]
        }
        let verification: Verification = try await api.send(
            .post, "/auth/register/verification/confirm",
            body: .json(["method": "email", "email": email, "code": code]), authenticated: false)
        try await authenticate("/auth/register", Registration(
            email: email, password: password, code: code,
            verificationTokens: [verification.verificationToken]))
    }

    func requestPasswordReset(email: String) async throws {
        try await api.perform(
            .post, "/auth/password-reset/request", body: .json(["email": email]), authenticated: false)
    }

    func resetPassword(email: String, code: String, newPassword: String) async throws {
        try await api.perform(
            .post, "/auth/password-reset",
            body: .json(["email": email, "code": code, "newPassword": newPassword]), authenticated: false)
    }

    enum Provider: String { case google, apple }

    func socialLogin(_ provider: Provider, identityToken: String, displayName: String? = nil) async throws {
        var body = ["provider": provider.rawValue, "identityToken": identityToken]
        body["displayName"] = displayName?.nonBlank
        try await authenticate("/auth/social", body)
    }

    private func authenticate(_ path: String, _ body: any Encodable) async throws {
        let response: AuthResponse = try await api.send(.post, path, body: .json(body), authenticated: false)
        if response.requiresMfa == true {
            throw UserFacingError("Tài khoản cần xác thực hai bước, chưa được hỗ trợ.")
        }
        guard let refresh = response.refreshToken else {
            throw UserFacingError("Máy chủ không trả về refresh token.")
        }
        tokens.save(AuthTokens(access: response.accessToken, refresh: refresh))
        user = response.user
        state = .signedIn
    }

    /// Cleanup gets three seconds, then the session ends whatever happened.
    func logout() async {
        let tasks = beforeLogout
        await withTaskGroup(of: Void.self) { group in
            group.addTask { for task in tasks { await task() } }
            group.addTask { try? await Task.sleep(for: .seconds(3)) }
            await group.next()
            group.cancelAll()
        }
        if let refresh = tokens.load()?.refresh {
            let api = api
            Task { try? await api.perform(
                .post, "/auth/logout", body: .json(["refreshToken": refresh]), authenticated: false) }
        }
        tokens.save(nil)
        await finishLogout()
    }

    func requestAccountDeletion() async throws -> String {
        struct Response: Decodable { let confirmationCode: String }
        let response: Response = try await api.send(.post, "/profile/deletion-request")
        return response.confirmationCode
    }

    func deleteAccount(confirmationCode: String) async throws {
        try await api.perform(.delete, "/profile", body: .json(["confirmationCode": confirmationCode]))
        tokens.save(nil)
        await finishLogout()
    }

    private func finishLogout() async {
        // A late rejection from the previous account must not end a session that started since.
        guard state != .signedOut, tokens.load() == nil else { return }
        state = .signedOut
        user = nil
        for task in afterLogout { await task() }
    }
}
