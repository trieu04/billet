import SwiftUI

/// The icon names and colours the API stores for categories, and how iOS draws them.
enum CategoryStyle {
    static let colors = ["#F4B89C", "#F2CB70", "#9CCFB8", "#8DC8E8", "#B9AFE3", "#E99AA6", "#B5C67A", "#B9A38D"]
    static let colorNames = ["Đào", "Vàng", "Xanh bạc hà", "Xanh trời", "Tím", "Hồng", "Xanh ô liu", "Nâu cát"]

    struct Icon: Identifiable {
        let id: String
        let symbol: String
        let label: String
    }

    static let icons = [
        Icon(id: "coffee", symbol: "cup.and.saucer.fill", label: "Đồ uống"),
        Icon(id: "navigation", symbol: "car.fill", label: "Di chuyển"),
        Icon(id: "shopping-bag", symbol: "bag.fill", label: "Mua sắm"),
        Icon(id: "play-circle", symbol: "play.circle.fill", label: "Giải trí"),
        Icon(id: "file-text", symbol: "doc.text.fill", label: "Hóa đơn"),
        Icon(id: "heart", symbol: "heart.fill", label: "Sức khỏe"),
        Icon(id: "book-open", symbol: "book.fill", label: "Học tập"),
        Icon(id: "home", symbol: "house.fill", label: "Nhà cửa"),
        Icon(id: "gift", symbol: "gift.fill", label: "Quà tặng"),
        Icon(id: "map-pin", symbol: "mappin.and.ellipse", label: "Địa điểm"),
        Icon(id: "smartphone", symbol: "iphone", label: "Thiết bị"),
        Icon(id: "tool", symbol: "wrench.and.screwdriver.fill", label: "Sửa chữa"),
        Icon(id: "star", symbol: "star.fill", label: "Yêu thích"),
        Icon(id: "grid", symbol: "square.grid.2x2.fill", label: "Khác"),
    ]

    static func symbol(_ icon: String?) -> String {
        icons.first { $0.id == icon }?.symbol ?? "square.grid.2x2.fill"
    }
}

struct CategoryBadge: View {
    var icon: String?
    var color: String?
    @ScaledMetric var size: CGFloat = 40

    init(icon: String?, color: String?, size: CGFloat = 40) {
        self.icon = icon
        self.color = color
        _size = ScaledMetric(wrappedValue: size, relativeTo: .body)
    }

    init(_ category: Category?, size: CGFloat = 40) {
        self.init(icon: category?.icon, color: category?.color, size: size)
    }

    var body: some View {
        Image(systemName: CategoryStyle.symbol(icon))
            .font(.system(size: size * 0.42, weight: .semibold))
            .foregroundStyle(Theme.ink)
            .frame(width: size, height: size)
            .background(Color(hexText: color ?? "#B9A38D"), in: .rect(cornerRadius: size * 0.34, style: .continuous))
            .accessibilityHidden(true)
    }
}
