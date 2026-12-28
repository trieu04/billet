import SwiftUI

/// The top-right buttons of the three tabs: one action of the screen, then the account.
struct TabToolbar: ToolbarContent {
    enum Action { case search, hideMoney }
    let action: Action
    @Environment(Router.self) private var router
    @Environment(Session.self) private var session
    @Environment(MoneyVisibility.self) private var money

    var body: some ToolbarContent {
        ToolbarItemGroup(placement: .primaryAction) {
            switch action {
            case .search:
                Button("Tìm kiếm", systemImage: "magnifyingglass") { router.push(.search) }
            case .hideMoney:
                Button("Ẩn số tiền", systemImage: money.hidden ? "eye.slash" : "eye") {
                    withAnimation { money.hidden.toggle() }
                }
                .contentTransition(.symbolEffect(.replace))
                .accessibilityAddTraits(.isToggle)
                .accessibilityValue(money.hidden ? "Bật" : "Tắt")
                .accessibilityHint("Chỉ áp dụng trên máy này")
            }
            Button { router.push(.profile) } label: {
                Group {
                    if let initial = session.user?.displayName.trimmed.first {
                        Text(String(initial).uppercased()).font(.subheadline.bold())
                    } else {
                        Image(systemName: "person.fill").font(.subheadline)
                    }
                }
                .foregroundStyle(Theme.ink)
                .frame(width: 32, height: 32)
                .background(Color(hex: 0xF4B89C), in: .circle)
            }
            .accessibilityLabel("Tài khoản")
            .accessibilityHint("Mở hồ sơ và cài đặt")
            .accessibilityIdentifier("account")
        }
    }
}
