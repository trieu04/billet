import SwiftUI

/// The frame shared by sign-in, sign-up and password reset.
struct AuthLayout<Content: View>: View {
    let title: String
    var subtitle: String?
    @ViewBuilder let content: Content

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Wordmark(height: 34).padding(.bottom, 20)
                Text(title).font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
                if let subtitle { Text(subtitle).font(.body).foregroundStyle(Theme.secondary) }
                content
            }
            .foregroundStyle(Theme.text)
            .frame(maxWidth: 440, alignment: .leading)
            .padding(24)
            .frame(maxWidth: .infinity)
            .containerRelativeFrame(.vertical, alignment: .center) { height, _ in height * 0.92 }
        }
        .scrollBounceBehavior(.basedOnSize)
        .scrollDismissesKeyboard(.interactively)
        .background(alignment: .top) {
            LinearGradient(colors: [Theme.peach, Theme.canvas], startPoint: .top, endPoint: .bottom)
                .frame(height: 320)
                .ignoresSafeArea()
        }
        .canvas()
    }
}

/// A labelled text field on a card. Passwords can be shown while typing.
struct AuthField: View {
    let label: String
    var placeholder: String?
    @Binding var text: String
    var isSecure = false
    @State private var revealed = false

    var body: some View {
        HStack {
            Group {
                if isSecure, !revealed {
                    SecureField(placeholder ?? label, text: $text)
                } else {
                    TextField(placeholder ?? label, text: $text)
                }
            }
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .accessibilityLabel(label)
            if isSecure {
                Button { revealed.toggle() } label: {
                    Image(systemName: revealed ? "eye.slash" : "eye").foregroundStyle(Theme.secondary)
                        .frame(width: 44, height: 44)
                }
                .accessibilityLabel(revealed ? "Ẩn mật khẩu" : "Hiện mật khẩu")
            }
        }
        .padding(.leading, 18)
        .padding(.trailing, isSecure ? 6 : 18)
        .frame(minHeight: 54)
        .background(Theme.card, in: .rect(cornerRadius: 18, style: .continuous))
        .overlay { RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(Theme.line) }
    }
}

/// The four-digit code from an email.
struct CodeField: View {
    @Binding var code: String

    var body: some View {
        AuthField(label: "Mã xác nhận", text: Binding(
            get: { code }, set: { code = String($0.filter { $0.isASCII && $0.isNumber }.prefix(4)) }))
            .keyboardType(.numberPad)
            .textContentType(.oneTimeCode)
            .font(.title2.monospacedDigit().weight(.semibold))
    }
}
