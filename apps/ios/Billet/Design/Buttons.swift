import SwiftUI

/// Shrinks slightly while pressed; still under Reduce Motion.
struct PressStyle: ButtonStyle {
    var scale: CGFloat = 0.97
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .contentShape(.rect)
            .scaleEffect(configuration.isPressed && !reduceMotion ? scale : 1)
            .opacity(configuration.isPressed ? 0.85 : 1)
            .animation(.snappy(duration: 0.18), value: configuration.isPressed)
    }
}

/// The one main action of a screen.
struct PrimaryStyle: ButtonStyle {
    var busy = false
    var fullWidth = true
    @Environment(\.isEnabled) private var isEnabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.headline)
            .opacity(busy ? 0 : 1)
            .overlay { if busy { ProgressView().tint(Theme.ink) } }
            .foregroundStyle(Theme.ink)
            .padding(.horizontal, 22)
            .frame(maxWidth: fullWidth ? .infinity : nil, minHeight: 52)
            .background(Theme.coral, in: .capsule)
            .opacity(isEnabled || busy ? (configuration.isPressed ? 0.85 : 1) : 0.4)
            .scaleEffect(configuration.isPressed ? 0.98 : 1)
            .animation(.snappy(duration: 0.18), value: configuration.isPressed)
    }
}

struct SecondaryStyle: ButtonStyle {
    var fullWidth = true
    var tint = Theme.text
    @Environment(\.isEnabled) private var isEnabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(tint)
            .padding(.horizontal, 18)
            .frame(maxWidth: fullWidth ? .infinity : nil, minHeight: 46)
            .background(Theme.chip, in: .capsule)
            .opacity(isEnabled ? (configuration.isPressed ? 0.7 : 1) : 0.4)
    }
}

extension ButtonStyle where Self == PressStyle {
    static var press: PressStyle { PressStyle() }
}

extension ButtonStyle where Self == PrimaryStyle {
    static var primary: PrimaryStyle { PrimaryStyle() }
    static func primary(busy: Bool = false, fullWidth: Bool = true) -> PrimaryStyle {
        PrimaryStyle(busy: busy, fullWidth: fullWidth)
    }
}

extension ButtonStyle where Self == SecondaryStyle {
    static var secondary: SecondaryStyle { SecondaryStyle() }
    static func secondary(fullWidth: Bool = true, tint: Color = Theme.text) -> SecondaryStyle {
        SecondaryStyle(fullWidth: fullWidth, tint: tint)
    }
}

/// A selectable pill.
struct Chip: View {
    let label: String
    var systemImage: String?
    var isSelected = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let systemImage { Image(systemName: systemImage).font(.footnote.weight(.semibold)) }
                Text(label).font(.subheadline.weight(.medium)).lineLimit(1)
            }
            .foregroundStyle(isSelected ? Theme.canvas : Theme.text)
            .padding(.horizontal, 14)
            .frame(minHeight: 38)
            .background(isSelected ? Theme.text : Theme.card, in: .capsule)
            .overlay(Capsule().strokeBorder(isSelected ? .clear : Theme.line))
            // Keeps the 44 pt touch target without making the pill look heavy.
            .padding(.vertical, 3)
        }
        .buttonStyle(.press)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}
