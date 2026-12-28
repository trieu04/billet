import SwiftUI

/// Placeholder shape while content loads. Pulses unless Reduce Motion is on.
struct Skeleton: View {
    var width: CGFloat?
    var height: CGFloat?
    var radius: CGFloat = 8
    @State private var dim = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        RoundedRectangle(cornerRadius: radius, style: .continuous)
            .fill(Theme.line)
            .frame(width: width, height: height)
            .opacity(dim ? 0.45 : 0.9)
            .onAppear {
                guard !reduceMotion else { return }
                withAnimation(.easeInOut(duration: 0.8).repeatForever(autoreverses: true)) { dim = true }
            }
    }
}

extension View {
    /// Announces a group of skeletons as one loading element.
    func loading(_ label: String) -> some View {
        accessibilityElement(children: .ignore).accessibilityLabel(label)
    }
}

/// A failed load, with the way to try again.
struct ErrorBanner: View {
    let message: String
    var retry: (() -> Void)?

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: "exclamationmark.triangle.fill").foregroundStyle(Theme.error)
            Text(message).font(.subheadline).foregroundStyle(Theme.text)
                .frame(maxWidth: .infinity, alignment: .leading)
            if let retry {
                Button("Thử lại", action: retry)
                    .font(.subheadline.weight(.semibold)).tint(Theme.link)
                    .frame(minHeight: 44)
            }
        }
        .card(padding: 14, radius: 18)
        .accessibilityElement(children: .contain)
    }
}

/// Text for a failed field or form.
struct FormError: View {
    let message: String?

    var body: some View {
        if let message {
            Label(message, systemImage: "exclamationmark.circle.fill")
                .font(.footnote.weight(.medium))
                .foregroundStyle(Theme.error)
                .frame(maxWidth: .infinity, alignment: .leading)
                .transition(.opacity)
                .onAppear { AccessibilityNotification.Announcement(message).post() }
                .onChange(of: message) { _, new in AccessibilityNotification.Announcement(new).post() }
        }
    }
}

struct EmptyState: View {
    let systemImage: String
    let title: String
    var message: String?
    var actionLabel: String?
    var action: (() -> Void)?

    var body: some View {
        VStack(spacing: 10) {
            Image(systemName: systemImage)
                .font(.title2).foregroundStyle(Theme.link)
                .frame(width: 60, height: 60)
                .background(Theme.peach, in: .circle)
                .accessibilityHidden(true)
            Text(title).font(.headline).foregroundStyle(Theme.text)
            if let message { Text(message).font(.subheadline).foregroundStyle(Theme.secondary) }
            if let actionLabel, let action {
                Button(actionLabel, action: action).buttonStyle(.primary(fullWidth: false)).padding(.top, 8)
            }
        }
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity)
        .padding(.vertical, 24)
    }
}
