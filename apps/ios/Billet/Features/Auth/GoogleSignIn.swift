import AuthenticationServices
import CryptoKit
import UIKit

/// Google sign-in through the system browser sheet with PKCE. No SDK and no client secret.
@MainActor
final class GoogleSignIn: NSObject, ASWebAuthenticationPresentationContextProviding {
    private var running: ASWebAuthenticationSession?
    private var waiting: CheckedContinuation<URL, Error>?

    func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow }.first ?? ASPresentationAnchor()
    }

    func identityToken(clientID: String) async throws -> String {
        let scheme = clientID.split(separator: ".").reversed().joined(separator: ".")
        let redirect = "\(scheme):/oauth2redirect"
        let verifier = Self.random()
        let state = Self.random()
        var page = URLComponents(string: "https://accounts.google.com/o/oauth2/v2/auth")!
        page.queryItems = [
            .init(name: "client_id", value: clientID),
            .init(name: "redirect_uri", value: redirect),
            .init(name: "response_type", value: "code"),
            .init(name: "scope", value: "openid email profile"),
            .init(name: "code_challenge", value: Self.base64URL(Data(SHA256.hash(data: Data(verifier.utf8))))),
            .init(name: "code_challenge_method", value: "S256"),
            .init(name: "state", value: state),
            .init(name: "prompt", value: "select_account"),
        ]
        let callback = try await open(page.url!, scheme: scheme)
        let answer = URLComponents(url: callback, resolvingAgainstBaseURL: false)?.queryItems ?? []
        guard answer.first(where: { $0.name == "state" })?.value == state,
              let code = answer.first(where: { $0.name == "code" })?.value
        else { throw UserFacingError("Google không trả về mã đăng nhập hợp lệ") }
        return try await exchange(code, verifier: verifier, clientID: clientID, redirect: redirect)
    }

    private func open(_ url: URL, scheme: String) async throws -> URL {
        defer { running = nil }
        return try await withCheckedThrowingContinuation { continuation in
            waiting = continuation
            let session = ASWebAuthenticationSession(url: url, callback: .customScheme(scheme)) { callback, error in
                let isCancel = (error as? ASWebAuthenticationSessionError)?.code == .canceledLogin
                Task { @MainActor in
                    self.finish(callback.map { .success($0) } ?? .failure(isCancel ? CancellationError() : Self.unopened))
                }
            }
            session.presentationContextProvider = self
            running = session
            // Without a start the callback may never come.
            if !session.start() { finish(.failure(Self.unopened)) }
        }
    }

    private static let unopened = UserFacingError("Không mở được trang đăng nhập Google")

    /// Only the first answer counts.
    private func finish(_ result: Result<URL, Error>) {
        waiting?.resume(with: result)
        waiting = nil
    }

    private func exchange(_ code: String, verifier: String, clientID: String, redirect: String) async throws -> String {
        struct Tokens: Decodable { let id_token: String }
        var form = URLComponents()
        form.queryItems = [
            .init(name: "client_id", value: clientID), .init(name: "code", value: code),
            .init(name: "code_verifier", value: verifier), .init(name: "grant_type", value: "authorization_code"),
            .init(name: "redirect_uri", value: redirect),
        ]
        var request = URLRequest(url: URL(string: "https://oauth2.googleapis.com/token")!)
        request.httpMethod = "POST"
        request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        request.httpBody = form.percentEncodedQuery.map { Data($0.replacingOccurrences(of: "+", with: "%2B").utf8) }
        let (data, _) = try await URLSession.shared.data(for: request)
        guard let tokens = try? JSONDecoder().decode(Tokens.self, from: data) else {
            throw UserFacingError("Google không trả về token đăng nhập")
        }
        return tokens.id_token
    }

    private static func random() -> String {
        base64URL(Data((0..<32).map { _ in UInt8.random(in: .min ... .max) }))
    }

    private static func base64URL(_ data: Data) -> String {
        data.base64EncodedString().replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
    }
}
