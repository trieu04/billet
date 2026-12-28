package vn.devt.billet.feature.suggestion

import java.time.Instant

internal val CaptureInstant: Instant = Instant.parse("2026-10-31T03:00:00.000Z")

internal class ReceiptFixture(
    val name: String,
    val lines: List<OcrLine>,
    val amount: Long? = null,
    val date: String? = null,
    val merchant: String? = null,
)

internal fun lines(text: String): List<OcrLine> = text.trimIndent().lines().map { OcrLine(it) }

private fun boxed(text: String, x: Double, y: Double, width: Double, height: Double) =
    OcrLine(text, OcrBox(x, y, width, height))

/** Văn bản hoá đơn như OCR trả về. Giá trị mong đợi trùng với app Expo để hai app đọc giống nhau. */
internal val ReceiptFixtures = listOf(
    ReceiptFixture(
        name = "coffee shop with diacritics, cash and change lines",
        lines = lines(
            """
            HIGHLANDS COFFEE
            CÔNG TY CP DỊCH VỤ CÀ PHÊ CAO NGUYÊN
            Địa chỉ: 12 Nguyễn Huệ, Q.1, TP.HCM
            ĐT: 028 3822 1234
            PHIẾU THANH TOÁN
            Ngày: 28/10/2026 08:42
            Thu ngân: Lan   Bàn: 12
            Tên hàng      SL   Thành tiền
            Cà phê sữa đá  1   29.000
            Bạc xỉu        1   29.000
            Tổng tiền hàng     58.000
            VAT 8%              4.296
            TỔNG CỘNG         58.000đ
            TIỀN MẶT         100.000đ
            TIỀN THỪA         42.000đ
            Cảm ơn quý khách!
            """,
        ),
        amount = 58000,
        date = "2026-10-28T01:42:00.000Z",
        merchant = "HIGHLANDS COFFEE",
    ),
    ReceiptFixture(
        name = "same coffee receipt with diacritics dropped and comma separators",
        lines = lines(
            """
            HIGHLANDS COFFEE
            CONG TY CP DICH VU CA PHE CAO NGUYEN
            Dia chi: 12 Nguyen Hue, Q.1, TP.HCM
            Ngay: 28-10-2026 08:42
            Ca phe sua da   1   29,000
            Bac xiu         1   29,000
            TONG CONG        58,000d
            TIEN MAT        100,000d
            TIEN THUA        42,000d
            """,
        ),
        amount = 58000,
        date = "2026-10-28T01:42:00.000Z",
        merchant = "HIGHLANDS COFFEE",
    ),
    ReceiptFixture(
        name = "convenience store with discount and THANH TOAN VND",
        lines = lines(
            """
            Circle K
            Số 5 Lê Lợi, Quận 1
            MST: 0312345678
            HÓA ĐƠN BÁN HÀNG
            30/10/26 19:05
            Mì Hảo Hảo x2       12.000
            Nước suối Aquafina  8.000
            Sữa tươi TH 1L      38.000
            Bánh mì sandwich    157.000
            Tổng tiền hàng      215.000
            Giảm giá            15.000
            THANH TOÁN        200.000 VND
            Tiền khách đưa    500.000
            Tiền thừa         300.000
            """,
        ),
        amount = 200000,
        date = "2026-10-30T12:05:00.000Z",
        merchant = "Circle K",
    ),
    ReceiptFixture(
        name = "restaurant total includes VAT note in parentheses",
        lines = lines(
            """
            Nhà hàng Cơm Niêu Sài Gòn
            45 Trần Hưng Đạo, P. Phạm Ngũ Lão
            Tel: 0903 123 456
            Ngày 27 tháng 10 năm 2026
            Gà nướng             1   420.000
            Cá kho tộ            1   380.000
            Canh chua            1   250.000
            Nước ngọt            4   200.000
            Tổng tiền (đã gồm VAT 8%)   1.250.000đ
            Thanh toán thẻ VISA
            """,
        ),
        amount = 1250000,
        date = "2026-10-27T05:00:00.000Z",
        merchant = "Nhà hàng Cơm Niêu Sài Gòn",
    ),
    ReceiptFixture(
        name = "label and amount recognized as separate lines with boxes",
        lines = listOf(
            boxed("PHỞ 24", 0.3, 0.05, 0.4, 0.04),
            boxed("Ngày: 29/10/2026", 0.1, 0.12, 0.5, 0.03),
            boxed("Phở bò tái", 0.1, 0.3, 0.4, 0.03),
            boxed("65.000", 0.75, 0.3, 0.15, 0.03),
            boxed("Tạm tính", 0.1, 0.4, 0.3, 0.03),
            boxed("65.000", 0.75, 0.4, 0.15, 0.03),
            boxed("TỔNG CỘNG", 0.1, 0.46, 0.35, 0.035),
            boxed("65.000", 0.74, 0.462, 0.16, 0.035),
            boxed("Tiền mặt", 0.1, 0.52, 0.3, 0.03),
            boxed("100.000", 0.72, 0.52, 0.18, 0.03),
        ),
        amount = 65000,
        date = "2026-10-29T05:00:00.000Z",
        merchant = "PHỞ 24",
    ),
    ReceiptFixture(
        name = "amount on the next line without boxes",
        lines = lines(
            """
            Bách Hóa XANH
            Ngày: 30/10/2026 10:15
            Tổng cộng
            152.500
            Tiền mặt
            200.000
            """,
        ),
        amount = 152500,
        date = "2026-10-30T03:15:00.000Z",
        merchant = "Bách Hóa XANH",
    ),
    ReceiptFixture(
        name = "parking ticket without a printed amount",
        lines = lines(
            """
            BÃI GIỮ XE TÒA A
            VÉ XE MÁY
            Biển số: 59X1-123.45
            Giờ vào: 07:45 31-10-26
            Vui lòng giữ vé cẩn thận
            """,
        ),
        date = "2026-10-31T00:45:00.000Z",
        merchant = "BÃI GIỮ XE TÒA A",
    ),
    ReceiptFixture(
        name = "OCR noise: lowercase d suffix, no separators, stray punctuation",
        lines = lines(
            """
            *** QUÁN CƠM TẤM 68 ***
            Tong tien: 1.250.000 VND
            TIEN KHACH DUA 1500000
            """,
        ),
        amount = 1250000,
        merchant = "QUÁN CƠM TẤM 68",
    ),
    ReceiptFixture(
        name = "anonymized bank transfer receipt ignores accounts, balance, reference and fee",
        lines = lines(
            """
            NGÂN HÀNG MẪU
            GIAO DỊCH THÀNH CÔNG
            Thời gian: 30/10/2026 21:17
            Tài khoản nguồn: 0123 4567 8901
            Người nhận: NGUYEN VAN A
            Số tài khoản: 0987 6543 2100
            Số tiền giao dịch: 850.000 VND
            Phí dịch vụ: 11.000 VND
            Số dư còn lại: 12.345.678 VND
            Mã giao dịch: FT261234567890
            Nội dung: THANH TOAN DON HANG
            """,
        ),
        amount = 850000,
        date = "2026-10-30T14:17:00.000Z",
        merchant = "NGÂN HÀNG MẪU",
    ),
    ReceiptFixture(
        name = "balance due stays a total",
        lines = lines(
            """
            CAFE MAU
            Balance due: 120.000
            """,
        ),
        amount = 120000,
    ),
    ReceiptFixture(
        name = "payment from an account stays a total",
        lines = lines(
            """
            NGÂN HÀNG MẪU
            Thanh toán từ tài khoản: 850.000 VND
            Số dư: 12.345.678 VND
            """,
        ),
        amount = 850000,
    ),
)
