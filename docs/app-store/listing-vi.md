# App Store — nội dung hồ sơ Billet cho iOS

Nội dung điền vào App Store Connect cho app native `apps/ios`. Ngôn ngữ chính: Tiếng Việt.

## Thông tin app

| Trường             | Giá trị                                                 |
| ------------------ | ------------------------------------------------------- |
| Tên                | Billet                                                  |
| Tên dự phòng       | Billet: Nhật ký chi tiêu                                |
| Phụ đề             | Nhật ký chi tiêu bằng ảnh                               |
| Bundle ID          | `vn.devt.billet`                                        |
| SKU                | `billet`                                                |
| Danh mục chính     | Finance                                                 |
| Danh mục phụ       | Lifestyle                                               |
| Giá                | Miễn phí, không mua trong app; chỉ phát hành ở Việt Nam |
| Quyền riêng tư     | <https://billet.devt.vn/privacy>                        |
| Hỗ trợ             | <https://billet.devt.vn/terms> (mục 14 Liên hệ)         |
| Trang giới thiệu   | <https://billet.devt.vn>                                |
| Bản quyền          | 2026 Trương Quốc Triệu                                  |
| Mã hóa             | Chỉ HTTPS và mã hóa của hệ điều hành: được miễn         |
| Nội dung bên thứ 3 | Không                                                   |

## Văn bản quảng cáo

Trả tiền xong, chụp một tấm và ghi số tiền. Billet giữ lại thành cuốn nhật ký chi tiêu bằng ảnh, để cuối tháng nhìn lại là nhớ mình đã chi cho điều gì.

## Mô tả

Billet là nhật ký chi tiêu bằng ảnh. Trả tiền xong, bạn chụp một tấm, nhập số tiền, vậy là đủ. Mỗi khoản chi thành một khoảnh khắc có ảnh, có nơi chốn và lời ghi chú, nên xem lại là nhớ ngay.

CHỤP LÀ XONG
• Chụp hóa đơn, ly cà phê hay món đồ vừa mua, hoặc chọn ảnh có sẵn.
• Billet đọc số tiền trên hóa đơn ngay trên iPhone để bạn kiểm tra rồi lưu.
• Chia sẻ một tấm ảnh từ ứng dụng khác thẳng vào Billet.
• Không có ảnh vẫn ghi được.

NHÌN LẠI LÀ NHỚ
• Nhật ký xếp theo ngày, có ảnh và lời ghi chú.
• Bảng khoảnh khắc theo tháng cho thấy từng ngày bạn đã chi cho gì.

HIỂU TIỀN ĐI ĐÂU
• Thống kê theo tuần, tháng và danh mục.
• Đặt ngân sách tháng, Billet chia ra mức mỗi ngày và cho biết bạn còn bao nhiêu.
• Tự tạo danh mục theo cách sống của bạn.

RIÊNG TƯ THEO Ý BẠN
• Khóa nhật ký bằng Face ID hoặc Touch ID.
• Ẩn số tiền khi mở app ở nơi đông người.
• Billet hỏi trước khi gửi ảnh tới dịch vụ AI để gợi ý danh mục. Bạn có thể từ chối và vẫn dùng app bình thường.
• Xuất dữ liệu ra CSV, hoặc xóa tài khoản cùng toàn bộ dữ liệu ngay trong app.
• Không quảng cáo.

Billet không kết nối với ngân hàng và không thực hiện thanh toán. Mọi khoản chi do bạn tự ghi. Cần có tài khoản Billet và kết nối mạng.

Điều khoản sử dụng: https://billet.devt.vn/terms
Chính sách quyền riêng tư: https://billet.devt.vn/privacy

## Từ khóa

chi tiêu,quản lý,tiền,ngân sách,hóa đơn,sổ,thu chi,tiết kiệm,tài chính,ghi chép,biên lai,thống kê

## Độ tuổi

Trả lời “Không” cho mọi nội dung nhạy cảm, cờ bạc, web không giới hạn, chat và nội dung người dùng công khai (ảnh chỉ chủ tài khoản xem được). Sau đó nâng độ tuổi lên **16+**, vì điều khoản sử dụng yêu cầu người dùng từ 16 tuổi.

## Ảnh chụp màn hình

Tải bộ `screenshots/iphone-6.3/` (1206×2622) theo thứ tự tên file; App Store Connect dùng bộ này cho mọi cỡ iPhone. Bộ `screenshots/iphone-6.9/` (1320×2868) để dự phòng. App chỉ dành cho iPhone nên không cần ảnh iPad.

## App Privacy

Không theo dõi (tracking). Mọi loại dưới đây đều liên kết với danh tính người dùng.

| Loại dữ liệu trên App Store Connect | Mục đích                     | Nguồn                                    |
| ----------------------------------- | ---------------------------- | ---------------------------------------- |
| Name                                | App Functionality            | Tên hiển thị                             |
| Email Address                       | App Functionality            | Đăng ký, mã xác minh                     |
| Other Financial Info                | App Functionality            | Khoản chi, ngân sách                     |
| Precise Location                    | App Functionality            | Tọa độ khoản chi khi người dùng cho phép |
| Photos or Videos                    | App Functionality            | Ảnh khoản chi; gợi ý AI sau khi đồng ý   |
| Other User Content                  | App Functionality            | Chú thích, nơi chi, danh mục tự tạo      |
| User ID                             | App Functionality            | Tài khoản                                |
| Device ID                           | App Functionality            | Token thông báo đẩy (Firebase)           |
| Product Interaction                 | Analytics, App Functionality | Chính sách mục 3–4                       |
| Other Diagnostic Data               | Analytics, App Functionality | Chính sách mục 3–4                       |

## Ghi chú cho App Review

Billet is a personal photo expense journal in Vietnamese. It does not connect to banks, move money, or offer financial advice.

- Sign in with the demo account in the Sign-In Information fields. It already contains sample expenses.
- To add an expense: tap the camera button, take or pick a photo, enter an amount, then tap the save button.
- Before the first photo is sent to a third-party AI service, the app names the provider and asks for permission ("Cho phép gửi ảnh" = allow, "Không gửi ảnh" = decline). All features remain usable after declining. The choice can be changed in Hồ sơ (Profile) › Gợi ý tự động.
- Location is optional and only used while the app is open, to fill in where the expense happened.
- Face ID lock is optional: Hồ sơ (Profile) › Khóa bằng Face ID.
- Account deletion: Hồ sơ (Profile) › Xóa tài khoản. Please do not delete the demo account.
- All content is private to the account owner. There is no social feed and no in-app purchase.
