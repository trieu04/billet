import Foundation

/// A drawn sample for people who would rather not take a photo. The files come from the Expo app's
/// `pnpm generate:placeholders`; each motif has three colour variants.
struct PlaceholderPhoto: Identifiable, Hashable {
    let motif: String
    let categoryCode: String
    let label: String
    var variant = 1

    var id: String { "\(motif)-\(variant)" }
    var url: URL? { Bundle.main.url(forResource: id, withExtension: "jpg") }

    static let variants = 1...3
    static let motifs: [PlaceholderPhoto] = [
        ("food-coffee", "Cà phê"), ("food-bowl", "Bữa ăn"), ("food-cupcake", "Bánh ngọt"),
        ("transport-bus", "Xe buýt"), ("transport-car", "Ô tô"),
        ("shopping-bag", "Túi mua sắm"), ("shopping-cart", "Giỏ hàng"),
        ("entertainment-gamepad", "Chơi game"), ("entertainment-ticket", "Vé xem phim"),
        ("bills-bulb", "Tiền điện"), ("bills-receipt", "Hóa đơn"),
        ("health-heart", "Sức khỏe"), ("health-pill", "Thuốc"),
        ("education-book", "Sách vở"), ("other-gift", "Quà tặng"),
    ].map { motif, label in
        PlaceholderPhoto(motif: motif, categoryCode: String(motif.prefix { $0 != "-" }), label: label)
    }

    /// Every motif once, in a fixed order, each in a random colour.
    static func selection() -> [PlaceholderPhoto] {
        motifs.map { photo in
            var photo = photo
            photo.variant = variants.randomElement() ?? 1
            return photo
        }
    }

    /// The neutral sample behind “Nhập tay”.
    static var manualEntry: PlaceholderPhoto {
        selection().first { $0.categoryCode == "other" } ?? motifs[0]
    }
}
