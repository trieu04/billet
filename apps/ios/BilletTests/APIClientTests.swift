import Foundation
import Testing
@testable import Billet

/// Answers requests without a network.
private final class StubProtocol: URLProtocol {
    nonisolated(unsafe) static var handler: ((URLRequest) throws -> (Int, String))?
    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func stopLoading() {}
    override func startLoading() {
        do {
            let (status, body) = try Self.handler!(request)
            let response = HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: nil, headerFields: nil)!
            client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
            client?.urlProtocol(self, didLoad: Data(body.utf8))
            client?.urlProtocolDidFinishLoading(self)
        } catch { client?.urlProtocol(self, didFailWithError: error) }
    }
}

private final class MemoryTokens: TokenStore, @unchecked Sendable {
    private let lock = NSLock()
    private var tokens: AuthTokens?
    init(_ tokens: AuthTokens?) { self.tokens = tokens }
    func load() -> AuthTokens? { lock.withLock { tokens } }
    func save(_ tokens: AuthTokens?) { lock.withLock { self.tokens = tokens } }
}

private final class Counter: @unchecked Sendable {
    private let lock = NSLock()
    private var counts: [String: Int] = [:]
    func add(_ key: String) { lock.withLock { counts[key, default: 0] += 1 } }
    subscript(_ key: String) -> Int { lock.withLock { counts[key] ?? 0 } }
}

@MainActor @Suite(.serialized)
struct APIClientTests {
    private static let user = #"{"id":"1","username":"billet","email":"user@example.com","displayName":"User"}"#
    private let base = URL(string: "http://localhost:6701/api/v1")!

    private func client(_ tokens: MemoryTokens) -> APIClient {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [StubProtocol.self]
        return APIClient(baseURL: base, tokens: tokens, session: URLSession(configuration: configuration))
    }

    private func restore(_ tokens: MemoryTokens, _ handler: @escaping (URLRequest) throws -> (Int, String)) async -> Session {
        StubProtocol.handler = handler
        let session = Session(api: client(tokens), tokens: tokens)
        await session.restore()
        return session
    }

    @Test func resolvesPathsAgainstTheBase() {
        #expect(APIClient.resolve("/expenses", base: base).absoluteString == "http://localhost:6701/api/v1/expenses")
        #expect(APIClient.resolve("/api/v1/media/42/content", base: base).absoluteString
            == "http://localhost:6701/api/v1/media/42/content")
        #expect(APIClient.resolve("/x", query: [.init(name: "q", value: "a+b &c")], base: base).query(percentEncoded: true)
            == "q=a%2Bb%20%26c")
    }

    @Test func restoresAValidSession() async {
        let session = await restore(MemoryTokens(.init(access: "saved", refresh: nil))) { request in
            #expect(request.value(forHTTPHeaderField: "Authorization") == "Bearer saved")
            return (200, Self.user)
        }
        #expect(session.state == .signedIn && session.user?.username == "billet")
    }

    @Test(arguments: [500, 503, 429, 403])
    func keepsTheSessionOnOtherErrors(status: Int) async {
        let tokens = MemoryTokens(.init(access: "saved", refresh: "r"))
        let session = await restore(tokens) { _ in (status, "") }
        #expect(session.state == .signedIn && session.user == nil && tokens.load()?.access == "saved")
    }

    @Test func keepsTheSessionOffline() async {
        let tokens = MemoryTokens(.init(access: "saved", refresh: "r"))
        let session = await restore(tokens) { _ in throw URLError(.notConnectedToInternet) }
        #expect(session.state == .signedIn && tokens.load() != nil)
    }

    @Test func signsOutWhenTheRefreshTokenIsRejected() async {
        let tokens = MemoryTokens(.init(access: "saved", refresh: "r"))
        let session = await restore(tokens) { _ in (401, "") }
        #expect(session.state == .signedOut && tokens.load() == nil)
    }

    @Test(arguments: [nil, "r"])
    func aSessionRejectedAtLaunchRunsTheCleanupOnce(refresh: String?) async throws {
        let tokens = MemoryTokens(.init(access: "saved", refresh: refresh))
        StubProtocol.handler = { _ in (401, "") }
        let session = Session(api: client(tokens), tokens: tokens)
        var cleanups = 0
        session.onAfterLogout { cleanups += 1 }
        await session.restore()
        try await Task.sleep(for: .milliseconds(100))
        #expect(session.state == .signedOut && cleanups == 1)
    }

    @Test func keepsTheLastReminderTimeWhileAnotherIsBeingSaved() async throws {
        let saved = Counter()
        func settings(_ time: String) -> String {
            #"{"defaultCurrency":"VND","timezone":"UTC","appearance":"system","reminderEnabled":true,"reminderTime":"\#(time)","suggestionsEnabled":true,"ruleLearningEnabled":true,"suggestionLocationEnabled":false,"budgetCycleStartDay":1,"budgetAlertsEnabled":true,"summaryEnabled":false,"notificationAmountsHidden":false}"#
        }
        StubProtocol.handler = { request in
            guard request.httpMethod == "PATCH" else { return (200, settings("20:00")) }
            let stream = request.httpBodyStream!
            stream.open()
            var bytes = [UInt8](repeating: 0, count: 500)
            let text = String(decoding: bytes[..<stream.read(&bytes, maxLength: 500)], as: UTF8.self)
            let time = text.contains("08:00") ? "08:00" : "21:30"
            saved.add(time)
            Thread.sleep(forTimeInterval: 0.3)
            return (200, settings(time))
        }
        let store = SettingsStore(api: client(MemoryTokens(.init(access: "a", refresh: nil))))
        await store.load()
        store.setReminderTime("08:00", pause: .zero)
        try await Task.sleep(for: .milliseconds(100))
        store.setReminderTime("21:30", pause: .zero)
        #expect(store.isSaving && store.reminderTimeDraft == "21:30")
        for _ in 0..<50 where store.reminderTimeDraft != nil { try await Task.sleep(for: .milliseconds(50)) }
        #expect(store.value?.reminderTime == "21:30" && saved["21:30"] == 1)
    }

    @Test func manyExpiredRequestsShareOneRefresh() async throws {
        let tokens = MemoryTokens(.init(access: "old", refresh: "r1"))
        let counter = Counter()
        StubProtocol.handler = { request in
            if request.url!.path.hasSuffix("/auth/refresh") {
                counter.add("refresh")
                return (200, #"{"accessToken":"new","refreshToken":"r2","user":\#(Self.user)}"#)
            }
            return request.value(forHTTPHeaderField: "Authorization") == "Bearer new" ? (200, Self.user) : (401, "")
        }
        let api = client(tokens)
        try await withThrowingTaskGroup(of: User.self) { group in
            for _ in 0..<5 { group.addTask { try await api.send(.get, "/auth/me") } }
            for try await user in group { #expect(user.id == "1") }
        }
        #expect(counter["refresh"] == 1)
        #expect(tokens.load() == AuthTokens(access: "new", refresh: "r2"))
    }

    /// The first account's refresh is answered only after a second account signed in.
    @Test(arguments: [401, 200])
    func aLateRefreshLeavesTheNextAccountAlone(status: Int) async throws {
        let next = AuthTokens(access: "b", refresh: "rb")
        let tokens = MemoryTokens(.init(access: "a", refresh: "ra"))
        let counter = Counter()
        StubProtocol.handler = { request in
            counter.add(request.value(forHTTPHeaderField: "Authorization") ?? "none")
            guard request.url!.path.hasSuffix("/auth/refresh") else { return (401, "") }
            tokens.save(next)
            return (status, status == 200 ? #"{"accessToken":"a2","refreshToken":"ra2","user":\#(Self.user)}"# : "")
        }
        await #expect(throws: APIError.self) { try await client(tokens).perform(.post, "/expenses") }
        #expect(tokens.load() == next)
        #expect(counter["Bearer b"] == 0, "The first account's request must not reach the second account")
    }

    @Test func showsTheNewNameAfterAProfileChange() async {
        let session = await restore(MemoryTokens(.init(access: "saved", refresh: nil))) { _ in (200, Self.user) }
        StubProtocol.handler = { _ in (200, Self.user.replacingOccurrences(of: "\"User\"", with: "\"Bình\"")) }
        await session.refreshUser()
        #expect(session.user?.displayName == "Bình")
    }

    @Test func showsTheServersMessage() async {
        StubProtocol.handler = { _ in (400, #"{"message":["Một","Hai"]}"#) }
        await #expect(throws: APIError(message: "Một\nHai", status: 400)) {
            try await client(MemoryTokens(nil)).perform(.post, "/x")
        }
    }
}
