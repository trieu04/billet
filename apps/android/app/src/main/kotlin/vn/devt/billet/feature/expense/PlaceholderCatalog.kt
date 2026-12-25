package vn.devt.billet.feature.expense

/** Ảnh mẫu cho người không muốn chụp. Các biến thể cùng motif chỉ khác màu. */
data class PlaceholderPhoto(
    val id: String,
    val motifId: String,
    /** Khớp `Category.code` để màn nhập chọn sẵn danh mục. */
    val categoryCode: String,
    val label: String,
) {
    val asset get() = "placeholders/$id.jpg"
    val thumbnailUri get() = "file:///android_asset/placeholders/thumbs/$id.jpg"
}

val PlaceholderPhotos: List<PlaceholderPhoto> = listOf(
    PlaceholderPhoto("food-coffee-1", "food-coffee", "food", "Cà phê"),
    PlaceholderPhoto("food-bowl-1", "food-bowl", "food", "Bữa ăn"),
    PlaceholderPhoto("food-cupcake-1", "food-cupcake", "food", "Bánh ngọt"),
    PlaceholderPhoto("transport-bus-1", "transport-bus", "transport", "Xe buýt"),
    PlaceholderPhoto("transport-car-1", "transport-car", "transport", "Ô tô"),
    PlaceholderPhoto("shopping-bag-1", "shopping-bag", "shopping", "Túi mua sắm"),
    PlaceholderPhoto("shopping-cart-1", "shopping-cart", "shopping", "Giỏ hàng"),
    PlaceholderPhoto("entertainment-gamepad-1", "entertainment-gamepad", "entertainment", "Chơi game"),
    PlaceholderPhoto("entertainment-ticket-1", "entertainment-ticket", "entertainment", "Vé xem phim"),
    PlaceholderPhoto("bills-receipt-1", "bills-receipt", "bills", "Hóa đơn"),
    PlaceholderPhoto("bills-bulb-1", "bills-bulb", "bills", "Tiền điện"),
    PlaceholderPhoto("health-heart-1", "health-heart", "health", "Sức khỏe"),
    PlaceholderPhoto("health-pill-1", "health-pill", "health", "Thuốc"),
    PlaceholderPhoto("education-book-1", "education-book", "education", "Sách vở"),
    PlaceholderPhoto("other-gift-1", "other-gift", "other", "Quà tặng"),
    PlaceholderPhoto("food-coffee-2", "food-coffee", "food", "Cà phê"),
    PlaceholderPhoto("food-bowl-2", "food-bowl", "food", "Bữa ăn"),
    PlaceholderPhoto("food-cupcake-2", "food-cupcake", "food", "Bánh ngọt"),
    PlaceholderPhoto("transport-bus-2", "transport-bus", "transport", "Xe buýt"),
    PlaceholderPhoto("transport-car-2", "transport-car", "transport", "Ô tô"),
    PlaceholderPhoto("shopping-bag-2", "shopping-bag", "shopping", "Túi mua sắm"),
    PlaceholderPhoto("shopping-cart-2", "shopping-cart", "shopping", "Giỏ hàng"),
    PlaceholderPhoto("entertainment-gamepad-2", "entertainment-gamepad", "entertainment", "Chơi game"),
    PlaceholderPhoto("entertainment-ticket-2", "entertainment-ticket", "entertainment", "Vé xem phim"),
    PlaceholderPhoto("bills-receipt-2", "bills-receipt", "bills", "Hóa đơn"),
    PlaceholderPhoto("bills-bulb-2", "bills-bulb", "bills", "Tiền điện"),
    PlaceholderPhoto("health-heart-2", "health-heart", "health", "Sức khỏe"),
    PlaceholderPhoto("health-pill-2", "health-pill", "health", "Thuốc"),
    PlaceholderPhoto("education-book-2", "education-book", "education", "Sách vở"),
    PlaceholderPhoto("other-gift-2", "other-gift", "other", "Quà tặng"),
    PlaceholderPhoto("food-coffee-3", "food-coffee", "food", "Cà phê"),
    PlaceholderPhoto("food-bowl-3", "food-bowl", "food", "Bữa ăn"),
    PlaceholderPhoto("food-cupcake-3", "food-cupcake", "food", "Bánh ngọt"),
    PlaceholderPhoto("transport-bus-3", "transport-bus", "transport", "Xe buýt"),
    PlaceholderPhoto("transport-car-3", "transport-car", "transport", "Ô tô"),
    PlaceholderPhoto("shopping-bag-3", "shopping-bag", "shopping", "Túi mua sắm"),
    PlaceholderPhoto("shopping-cart-3", "shopping-cart", "shopping", "Giỏ hàng"),
    PlaceholderPhoto("entertainment-gamepad-3", "entertainment-gamepad", "entertainment", "Chơi game"),
    PlaceholderPhoto("entertainment-ticket-3", "entertainment-ticket", "entertainment", "Vé xem phim"),
    PlaceholderPhoto("bills-receipt-3", "bills-receipt", "bills", "Hóa đơn"),
    PlaceholderPhoto("bills-bulb-3", "bills-bulb", "bills", "Tiền điện"),
    PlaceholderPhoto("health-heart-3", "health-heart", "health", "Sức khỏe"),
    PlaceholderPhoto("health-pill-3", "health-pill", "health", "Thuốc"),
    PlaceholderPhoto("education-book-3", "education-book", "education", "Sách vở"),
    PlaceholderPhoto("other-gift-3", "other-gift", "other", "Quà tặng"),
)

/** Nhập tay dùng ảnh mẫu trung tính, để khoản không có ảnh thật vẫn có thẻ trong Nhật ký. */
fun manualEntryPhoto(): PlaceholderPhoto =
    PlaceholderPhotos.firstOrNull { it.categoryCode == "other" } ?: PlaceholderPhotos.first()
