import Foundation

struct APIError: LocalizedError, Equatable {
    let message: String
    let status: Int
    var errorDescription: String? { message }
}

struct AuthTokens: Equatable {
    var access: String
    var refresh: String?
}

/// Where tokens live. The Keychain in the app, memory in tests.
protocol TokenStore: Sendable {
    func load() -> AuthTokens?
    func save(_ tokens: AuthTokens?)
}

struct EmptyResponse: Decodable {}

/// HTTP client for the Billet API: bearer token, error messages, and one shared refresh when an
/// access token expires.
actor APIClient {
    enum Method: String { case get = "GET", post = "POST", put = "PUT", patch = "PATCH", delete = "DELETE" }

    enum Body {
        case json(any Encodable)
        case data(Data, contentType: String)
        case file(URL, contentType: String)
    }

    let baseURL: URL
    private let session: URLSession
    private let tokens: TokenStore
    private var refreshing: Task<Bool, Error>?
    private var onSignedOut: (@Sendable () -> Void)?

    init(baseURL: URL, tokens: TokenStore, session: URLSession = .shared) {
        self.baseURL = baseURL
        self.tokens = tokens
        self.session = session
    }

    /// Called when the server rejects the refresh token, after the stored tokens were removed.
    func setSignedOutHandler(_ handler: @escaping @Sendable () -> Void) { onSignedOut = handler }

    // MARK: Requests

    func send<T: Decodable>(
        _ method: Method = .get, _ path: String, query: [URLQueryItem] = [], body: Body? = nil,
        headers: [String: String] = [:], authenticated: Bool = true, as type: T.Type = T.self
    ) async throws -> T {
        let (data, _) = try await raw(
            method, path, query: query, body: body, headers: headers, authenticated: authenticated)
        if T.self == EmptyResponse.self { return EmptyResponse() as! T }
        do {
            return try JSONDecoder.billet.decode(T.self, from: data)
        } catch {
            #if DEBUG
            print("Decoding \(path) failed: \(error)")
            #endif
            throw APIError(message: "Máy chủ trả về dữ liệu không đọc được.", status: 200)
        }
    }

    func perform(
        _ method: Method, _ path: String, query: [URLQueryItem] = [], body: Body? = nil,
        authenticated: Bool = true
    ) async throws {
        _ = try await raw(method, path, query: query, body: body, authenticated: authenticated)
    }

    /// The response bytes. Any status outside 200–299 throws `APIError`, 304 included.
    func raw(
        _ method: Method = .get, _ path: String, query: [URLQueryItem] = [], body: Body? = nil,
        headers: [String: String] = [:], authenticated: Bool = true
    ) async throws -> (Data, HTTPURLResponse) {
        var request = URLRequest(url: Self.resolve(path, query: query, base: baseURL))
        request.httpMethod = method.rawValue
        request.cachePolicy = .reloadIgnoringLocalCacheData
        for (name, value) in headers { request.setValue(value, forHTTPHeaderField: name) }
        var file: URL?
        switch body {
        case .json(let value):
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.httpBody = try JSONEncoder.billet.encode(value)
        case .data(let data, let contentType):
            request.setValue(contentType, forHTTPHeaderField: "Content-Type")
            request.httpBody = data
        case .file(let url, let contentType):
            request.setValue(contentType, forHTTPHeaderField: "Content-Type")
            file = url
        case nil: break
        }

        let used = authenticated ? tokens.load()?.access : nil
        var result = try await exchange(request, token: used, file: file)
        if result.1.statusCode == 401, let used, try await refresh(replacing: used) {
            result = try await exchange(request, token: tokens.load()?.access, file: file)
        }
        guard (200..<300).contains(result.1.statusCode) else {
            throw APIError(
                message: Self.errorMessage(result.0) ?? "Yêu cầu thất bại (\(result.1.statusCode))",
                status: result.1.statusCode)
        }
        return result
    }

    private func exchange(
        _ base: URLRequest, token: String?, file: URL?
    ) async throws -> (Data, HTTPURLResponse) {
        var request = base
        if let token { request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        do {
            let (data, response) = if let file {
                try await session.upload(for: request, fromFile: file)
            } else {
                try await session.data(for: request)
            }
            guard let http = response as? HTTPURLResponse else { throw URLError(.badServerResponse) }
            return (data, http)
        } catch let error as URLError where error.code != .cancelled {
            throw APIError(message: Self.connectionMessage(error), status: 0)
        }
    }

    // MARK: Refresh

    /// Rotates the token pair once, however many requests failed together. Only a rejected refresh
    /// token ends the session; a network failure keeps it so the user can retry.
    private func refresh(replacing used: String) async throws -> Bool {
        if let current = tokens.load(), current.access != used { return true }
        if let refreshing { return try await refreshing.value }
        let task = Task { try await self.rotate() }
        refreshing = task
        defer { refreshing = nil }
        return try await task.value
    }

    private func rotate() async throws -> Bool {
        guard let refresh = tokens.load()?.refresh else {
            signOutLocally()
            return false
        }
        do {
            let response: AuthResponse = try await send(
                .post, "/auth/refresh", body: .json(["refreshToken": refresh]), authenticated: false)
            guard let next = response.refreshToken else {
                signOutLocally()
                return false
            }
            // A logout that finished meanwhile must not be undone, and another account that signed
            // in since must not get this request.
            guard tokens.load()?.refresh == refresh else { return false }
            tokens.save(AuthTokens(access: response.accessToken, refresh: next))
            return true
        } catch let error as APIError where (400..<500).contains(error.status) && error.status != 429 {
            // The rejection says nothing about an account that signed in since.
            if tokens.load()?.refresh == refresh { signOutLocally() }
            return false
        }
    }

    private func signOutLocally() {
        tokens.save(nil)
        onSignedOut?()
    }

    // MARK: Helpers

    /// Joins a path to the base URL. Paths that already carry the base path (upload URLs from the
    /// server do) are resolved against the origin instead.
    static func resolve(_ path: String, query: [URLQueryItem] = [], base: URL) -> URL {
        var components = URLComponents(url: base, resolvingAgainstBaseURL: false)!
        while components.path.hasSuffix("/") { components.path.removeLast() }
        let prefix = components.path
        let pieces = path.split(separator: "?", maxSplits: 1).map(String.init)
        let route = (pieces.first ?? "").hasPrefix("/") ? pieces[0] : "/" + (pieces.first ?? "")
        components.path = route == prefix || route.hasPrefix(prefix + "/") ? route : prefix + route
        if pieces.count > 1 { components.percentEncodedQuery = pieces[1] }
        if !query.isEmpty {
            components.queryItems = (components.queryItems ?? []) + query
            // `+` is legal in a query but servers read it as a space.
            components.percentEncodedQuery = components.percentEncodedQuery?
                .replacingOccurrences(of: "+", with: "%2B")
        }
        return components.url!
    }

    static func errorMessage(_ data: Data) -> String? {
        guard let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return nil }
        if let message = object["message"] as? String { return message.nonBlank }
        if let messages = object["message"] as? [String], !messages.isEmpty {
            return messages.joined(separator: "\n")
        }
        return nil
    }

    private static func connectionMessage(_ error: URLError) -> String {
        switch error.code {
        case .notConnectedToInternet, .dataNotAllowed: "Không có kết nối mạng. Hãy thử lại khi có mạng."
        case .timedOut: "Máy chủ phản hồi quá lâu. Hãy thử lại."
        default: "Không kết nối được tới Billet. Hãy thử lại."
        }
    }
}

extension JSONDecoder {
    static let billet: JSONDecoder = {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .custom { decoder in
            let container = try decoder.singleValueContainer()
            guard let date = ISODate.parse(try container.decode(String.self)) else {
                throw DecodingError.dataCorruptedError(in: container, debugDescription: "Invalid date")
            }
            return date
        }
        return decoder
    }()
}

extension JSONEncoder {
    static let billet: JSONEncoder = {
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .custom { date, encoder in
            var container = encoder.singleValueContainer()
            try container.encode(ISODate.string(date))
        }
        return encoder
    }()
}

extension Error {
    var isCancellation: Bool {
        self is CancellationError || (self as? URLError)?.code == .cancelled
    }

    /// Text for the user; `fallback` when the error carries none of its own.
    func userMessage(_ fallback: String) -> String {
        (self as? LocalizedError)?.errorDescription ?? fallback
    }
}

/// A message to show as is.
struct UserFacingError: LocalizedError {
    let message: String
    init(_ message: String) { self.message = message }
    var errorDescription: String? { message }
}
