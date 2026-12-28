import SwiftUI
import UIKit

extension UIColor {
    convenience init(hex: UInt32) {
        self.init(
            red: CGFloat((hex >> 16) & 0xFF) / 255, green: CGFloat((hex >> 8) & 0xFF) / 255,
            blue: CGFloat(hex & 0xFF) / 255, alpha: 1)
    }
}

extension Color {
    init(hex: UInt32) { self.init(uiColor: UIColor(hex: hex)) }

    /// `#RRGGBB` from the API; a neutral tint when the text is not a colour.
    init(hexText: String) {
        self.init(hex: UInt32(hexText.trimmingCharacters(in: ["#"]), radix: 16) ?? 0xB9A38D)
    }

    init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { $0.userInterfaceStyle == .dark ? UIColor(hex: dark) : UIColor(hex: light) })
    }
}

/// Billet's palette by meaning. Every token has a light and a dark value.
enum Theme {
    static let canvas = Color(light: 0xF5F0E8, dark: 0x171412)
    static let card = Color(light: 0xFFFDF9, dark: 0x231F1C)
    static let chip = Color(light: 0xF3EEE6, dark: 0x302A26)
    static let line = Color(light: 0xE6DFD4, dark: 0x3C3530)
    static let text = Color(light: 0x2A2522, dark: 0xF6F0E7)
    static let secondary = Color(light: 0x6F665D, dark: 0xB8ADA2)
    static let link = Color(light: 0x8A4A2E, dark: 0xF2AB8E)
    static let strong = Color(light: 0x5C2D16, dark: 0xF8C8B2)
    static let green = Color(light: 0x2F4A2A, dark: 0xBFDAB5)
    static let error = Color(light: 0xB3333C, dark: 0xFF938A)

    static let peach = Color(light: 0xF8D9C8, dark: 0x4C3025)
    static let sage = Color(light: 0xCFE0C8, dark: 0x2F3E2B)
    static let lavender = Color(light: 0xDAD3EE, dark: 0x39334C)
    static let butter = Color(light: 0xF3E6B8, dark: 0x453C21)

    /// Brand coral. Text on it is always `ink`, which keeps the contrast readable.
    static let coral = Color(hex: 0xE3705A)
    static let ink = Color(hex: 0x2A2521)
    static let camera = Color(hex: 0x1F1B18)

    /// Moments per day on the calendar, from one to five or more.
    static let heat: [Color] = [0xF6CDB9, 0xEFA282, 0xE36A55, 0xC93A3A, 0x8F1D24].map { Color(hex: $0) }

    static let within = Color(hex: 0x7FAE86)
    static let near = Color(hex: 0xE2B84A)
    static let over = Color(hex: 0xE07F55)

    static let gutter: CGFloat = 16
    static let radius: CGFloat = 24
}

extension Font {
    /// Rounded and heavy, for amounts.
    static func amount(_ style: Font.TextStyle) -> Font {
        .system(style, design: .rounded, weight: .heavy).monospacedDigit()
    }
}

extension View {
    func card(padding: CGFloat = 18, radius: CGFloat = Theme.radius) -> some View {
        self.padding(padding)
            .background(Theme.card, in: .rect(cornerRadius: radius, style: .continuous))
            .shadow(color: Color(hex: 0x5A3C1E).opacity(0.07), radius: 14, y: 6)
    }

    func canvas() -> some View { background(Theme.canvas.ignoresSafeArea()) }

    /// Liquid Glass where the system has it, a material elsewhere.
    @ViewBuilder func glass(in shape: some Shape) -> some View {
        if #available(iOS 26.0, *) {
            glassEffect(.regular.interactive(), in: shape)
        } else {
            background(.ultraThinMaterial, in: shape)
        }
    }

    @ViewBuilder func softScrollEdges() -> some View {
        if #available(iOS 26.0, *) { scrollEdgeEffectStyle(.soft, for: .all) } else { self }
    }
}
