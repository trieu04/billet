import AuthenticationServices
import SwiftUI

struct LoginScreen: View {
    private enum Step: Hashable { case register, forgotPassword }
    private enum Field { case identifier, password }

    @Environment(Session.self) private var session
    @State private var identifier = ""
    @State private var password = ""
    @State private var action = FormAction()
    @State private var google = GoogleSignIn()
    @State private var path: [Step] = []
    @FocusState private var focus: Field?

    private let configuration = AppConfiguration.current

    private var canSubmit: Bool { identifier.nonBlank != nil && !password.isEmpty && !action.isBusy }

    var body: some View {
        NavigationStack(path: $path) {
            AuthLayout(title: "Chào mừng trở lại") {
                AuthField(
                    label: "Tên đăng nhập, email hoặc số điện thoại",
                    placeholder: "Username, email hoặc số điện thoại", text: $identifier)
                    .textContentType(.username)
                    .focused($focus, equals: .identifier)
                    .submitLabel(.next)
                    .onSubmit { focus = .password }
                    .accessibilityIdentifier("identifier")
                AuthField(label: "Mật khẩu", text: $password, isSecure: true)
                    .textContentType(.password)
                    .focused($focus, equals: .password)
                    .submitLabel(.go)
                    .onSubmit(submit)
                    .accessibilityIdentifier("password")
                Button("Quên mật khẩu?") { path.append(.forgotPassword) }
                    .font(.subheadline.weight(.semibold)).tint(Theme.link).frame(minHeight: 44)
                FormError(message: action.error)
                Button("Đăng nhập", action: submit)
                    .buttonStyle(.primary(busy: action.isBusy))
                    .disabled(!canSubmit)
                    .accessibilityIdentifier("login")
                social
                Button { path.append(.register) } label: {
                    Text("Chưa có tài khoản? ").foregroundStyle(Theme.secondary)
                        + Text("Đăng ký").foregroundStyle(Theme.link).bold()
                }
                .font(.subheadline)
                .frame(maxWidth: .infinity, minHeight: 44)
            }
            .navigationDestination(for: Step.self) { step in
                switch step {
                case .register: RegisterScreen()
                case .forgotPassword: ForgotPasswordScreen()
                }
            }
        }
        .tint(Theme.link)
    }

    private func submit() {
        guard canSubmit else { return }
        focus = nil
        action.run("Không thể đăng nhập") { try await session.login(identifier: identifier, password: password) }
    }

    @ViewBuilder private var social: some View {
        if configuration.googleClientID != nil || configuration.appleSignInEnabled {
            HStack {
                VStack { Divider() }
                Text("HOẶC").font(.caption.weight(.semibold)).foregroundStyle(Theme.secondary)
                VStack { Divider() }
            }
            .padding(.vertical, 4)
            if let clientID = configuration.googleClientID {
                Button("Tiếp tục với Google") {
                    action.run("Không thể đăng nhập") {
                        try await session.socialLogin(.google, identityToken: google.identityToken(clientID: clientID))
                    }
                }
                .buttonStyle(.secondary).disabled(action.isBusy)
            }
            if configuration.appleSignInEnabled {
                SignInWithAppleButton(.signIn) { $0.requestedScopes = [.fullName, .email] } onCompletion: { result in
                    signInWithApple(result)
                }
                .frame(height: 50)
                .clipShape(.capsule)
                .disabled(action.isBusy)
            }
            // Signing in this way creates the account when there is none.
            LegalNote()
        }
    }

    private func signInWithApple(_ result: Result<ASAuthorization, Error>) {
        action.run("Không thể đăng nhập") {
            let authorization: ASAuthorization
            do {
                authorization = try result.get()
            } catch let error as ASAuthorizationError where error.code == .canceled {
                return
            }
            guard let credential = authorization.credential as? ASAuthorizationAppleIDCredential,
                  let token = credential.identityToken.flatMap({ String(data: $0, encoding: .utf8) })
            else { throw UserFacingError("Apple không trả về token đăng nhập") }
            let name = [credential.fullName?.givenName, credential.fullName?.familyName].compactMap { $0 }
            try await session.socialLogin(.apple, identityToken: token, displayName: name.joined(separator: " "))
        }
    }
}
