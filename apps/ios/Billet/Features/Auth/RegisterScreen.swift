import SwiftUI

struct RegisterScreen: View {
    @Environment(Session.self) private var session
    @State private var email = ""
    @State private var password = ""
    @State private var code = ""
    @State private var codeSent = false
    @State private var action = FormAction()

    private var canSubmit: Bool {
        !action.isBusy && (codeSent ? code.count == 4 : email.nonBlank != nil && !password.isEmpty)
    }

    var body: some View {
        AuthLayout(
            title: codeSent ? "Xác nhận email" : "Tạo tài khoản",
            subtitle: codeSent
                ? "Nhập mã 4 số đã gửi tới \(email.trimmed)."
                : "Bắt đầu lưu lại những câu chuyện chi tiêu của bạn."
        ) {
            if codeSent {
                CodeField(code: $code).onChange(of: code) { if code.count == 4 { submit() } }
                Button("Dùng email khác") {
                    codeSent = false
                    code = ""
                    action.error = nil
                }
                .font(.subheadline.weight(.semibold)).tint(Theme.link).frame(minHeight: 44).disabled(action.isBusy)
            } else {
                AuthField(label: "Email", text: $email)
                    .keyboardType(.emailAddress).textContentType(.username)
                AuthField(
                    label: "Mật khẩu", placeholder: "Mật khẩu (chữ hoa, chữ thường và số)", text: $password,
                    isSecure: true)
                    .textContentType(.newPassword)
                LegalNote()
            }
            FormError(message: action.error)
            Button(codeSent ? "Xác nhận & đăng ký" : "Gửi mã xác nhận", action: submit)
                .buttonStyle(.primary(busy: action.isBusy)).disabled(!canSubmit)
        }
    }

    private func submit() {
        guard canSubmit else { return }
        action.run("Không thể đăng ký") {
            if codeSent {
                try await session.register(email: email.trimmed, password: password, code: code)
            } else {
                try await session.requestRegistration(email: email.trimmed)
                withAnimation { codeSent = true }
            }
        }
    }
}

struct ForgotPasswordScreen: View {
    @Environment(Session.self) private var session
    @Environment(\.dismiss) private var dismiss
    @State private var email = ""
    @State private var password = ""
    @State private var code = ""
    @State private var codeSent = false
    @State private var action = FormAction()

    private var canSubmit: Bool {
        !action.isBusy && (codeSent ? code.count == 4 && !password.isEmpty : email.nonBlank != nil)
    }

    var body: some View {
        AuthLayout(
            title: codeSent ? "Đặt mật khẩu mới" : "Quên mật khẩu",
            subtitle: codeSent
                ? "Nhập mã 4 số đã gửi tới \(email.trimmed)."
                : "Chúng tôi sẽ gửi mã đặt lại nếu email thuộc một tài khoản đã xác minh."
        ) {
            if codeSent {
                CodeField(code: $code)
                AuthField(label: "Mật khẩu mới", text: $password, isSecure: true).textContentType(.newPassword)
            } else {
                AuthField(label: "Email", text: $email).keyboardType(.emailAddress).textContentType(.username)
            }
            FormError(message: action.error)
            Button(codeSent ? "Đổi mật khẩu" : "Gửi mã đặt lại", action: submit)
                .buttonStyle(.primary(busy: action.isBusy)).disabled(!canSubmit)
        }
    }

    private func submit() {
        guard canSubmit else { return }
        action.run("Không thể đặt lại mật khẩu") {
            if codeSent {
                try await session.resetPassword(email: email.trimmed, code: code, newPassword: password)
                Haptics.success()
                dismiss()
            } else {
                try await session.requestPasswordReset(email: email.trimmed)
                withAnimation { codeSent = true }
            }
        }
    }
}
