# Billet — Business Requirements Document

Trạng thái: **Bản nháp nghiệp vụ, chưa phê duyệt phạm vi phát hành** · Cập nhật: 2026-12-17 · [DEV-21](https://linear.app/devtvn/issue/DEV-21).

Bản 2026-12-17 đề xuất nhóm "thói quen và hiểu chi tiêu" (FR-24…FR-33, BR-15…BR-21, sửa FR-14, FR-16, BR-10) theo [thiết kế 08](./technical-design/08-habit-and-insight.md). Các mục này vẫn chờ Product duyệt như phần còn lại của BRD.

BRD xác định mục tiêu, phạm vi, quy tắc và tiêu chí nghiệm thu của Billet. Các mã FR/BR/NFR là điểm truy vết cho backlog và kiểm thử; sự hiện diện của yêu cầu không chứng minh tính năng đã hoàn thành. Phân khúc người dùng, ưu tiên phát hành và KPI vẫn cần Product review.

Nguồn: [giới thiệu sản phẩm](../README.md), [Figma iOS](https://www.figma.com/design/80rXESXakYSS23nyN8NcT7/Billet?node-id=8-102), [backend](./technical-design/01-backend.md), [gợi ý chi tiêu từ ảnh](./technical-design/03-photo-expense-suggestion.md) và [thói quen và hiểu chi tiêu](./technical-design/08-habit-and-insight.md).

## 1. Bối cảnh và cơ hội

Ghi chép chi tiêu thường đòi hỏi người dùng dừng việc đang làm để nhập thông tin. Nếu trì hoãn, họ dễ quên khoản nhỏ và mất ngữ cảnh của khoản chi. Một danh sách con số cũng khó gợi nhớ vì sao đã chi hoặc trải nghiệm đó có ý nghĩa gì.

Billet đặt ảnh và câu chuyện ngắn bên cạnh số tiền: chụp hóa đơn, lưu một bữa ăn hoặc ghi lại một lần mua sắm; dữ liệu chi tiêu được tổng hợp để người dùng xem lại và hiểu thói quen của mình.

Giả thuyết sản phẩm là trải nghiệm ghi nhận ít thao tác, có tính cá nhân sẽ giúp duy trì thói quen tốt hơn. Giả thuyết này cần được kiểm chứng bằng thử nghiệm người dùng; chưa có số liệu xác nhận trong dự án.

### Giá trị cốt lõi

- **Ghi ngay:** tạo khoản chi lúc trải nghiệm còn mới, không cần hoàn thiện mọi thông tin.
- **Nhớ lại được:** ảnh và caption giúp hiểu bối cảnh, không chỉ nhìn số tiền.
- **Hiểu chi tiêu:** nhật ký, lịch, thống kê và ngân sách phản ánh cùng dữ liệu đáng tin cậy.
- **Giữ quyền kiểm soát:** người dùng quyết định nội dung đã lưu; gợi ý tự động có thể sửa hoặc bỏ qua.

## 2. Mục tiêu và cách đo thành công

| Mục tiêu                         | Kết quả mong muốn                                                  | Chỉ số theo dõi                                                         |
| -------------------------------- | ------------------------------------------------------------------ | ----------------------------------------------------------------------- |
| G1 — Giảm công sức ghi nhận      | Người dùng lưu được khoản chi mà không bị buộc nhập nhiều metadata | Thời gian hoàn thành; tỷ lệ hoàn thành luồng ghi nhận                   |
| G2 — Hình thành thói quen        | Người dùng quay lại ghi chép qua nhiều ngày                        | Tỷ lệ kích hoạt; số ngày ghi chép mỗi tuần; duy trì D7/D30              |
| G3 — Tăng khả năng hiểu chi tiêu | Người dùng xem lại lịch sử và nhận biết khoản chi, nhóm chi tiêu   | Tỷ lệ xem lịch/thống kê; phản hồi về khả năng tìm và hiểu khoản chi     |
| G4 — Tạo niềm tin vào dữ liệu    | Tổng tiền đúng, chỉnh sửa được phản ánh đầy đủ, dữ liệu riêng tư   | Sai lệch đối soát; khoản chi trùng; lỗi lưu và sự cố truy cập trái phép |

Định nghĩa đo lường đề xuất:

- **Kích hoạt:** tài khoản mới có khoản chi đầu tiên được lưu thành công trong 24 giờ từ khi tạo tài khoản.
- **Hoàn thành ghi nhận:** số phiên bắt đầu tạo khoản chi và lưu thành công trong 30 phút, chia cho tổng phiên bắt đầu. Một lần thử lại trong cùng phiên không được đếm thành nhiều khoản thành công.
- **Thời gian ghi nhận:** từ mở luồng tạo đến xác nhận đã lưu; báo cáo trung vị và nhóm 10% chậm nhất, tách nhập tay với ảnh và trạng thái mạng.
- **D7/D30:** tỷ lệ người đã kích hoạt có hoạt động có ý nghĩa vào ngày 7/30 sau kích hoạt; hoạt động gồm lưu khoản chi hoặc xem nhật ký/thống kê, không chỉ mở app hay nhận thông báo. Báo cáo thêm tỷ lệ thực sự ghi khoản chi để tránh nhầm xem với ghi.
- **Số ngày ghi chép:** số ngày địa phương có ít nhất một khoản chi được tạo thành công trong tuần; không dùng ngày chi tiền được nhập lùi để đo hành vi quay lại.

Chưa đặt ngưỡng tăng trưởng vì chưa có baseline. Product phụ trách đề xuất mục tiêu sau pilot và chốt trước đánh giá phát hành. Các chỉ số hành vi chỉ thu thập metadata cần thiết; không gửi ảnh, caption, nội dung hóa đơn hoặc thông tin tài chính chi tiết vào công cụ analytics.

## 3. Người dùng và các bên liên quan

### Người dùng mục tiêu — giả thuyết ban đầu

| Nhóm                                       | Nhu cầu chính                                              | Giá trị Billet cần chứng minh           |
| ------------------------------------------ | ---------------------------------------------------------- | --------------------------------------- |
| Người hay bỏ quên khoản chi nhỏ            | Ghi nhanh ngay sau mua hàng, ăn uống, đi lại               | Ít thao tác, nhập tay luôn dùng được    |
| Người muốn gắn chi tiêu với trải nghiệm    | Xem lại đã mua gì, ở đâu, vì sao đáng nhớ                  | Nhật ký có ảnh và caption dễ nhận biết  |
| Người theo dõi chi tiêu cá nhân theo tháng | Biết đã chi bao nhiêu, nhóm nào nhiều, còn ngân sách không | Tổng hợp nhất quán, dễ hiểu và sửa được |

Chưa mặc định phân khúc theo tuổi, nghề nghiệp hoặc mức thu nhập. Cần phỏng vấn/pilot để kiểm chứng ai có nhu cầu thường xuyên và điều gì khiến họ tiếp tục dùng.

### Trách nhiệm phê duyệt

Product chốt phạm vi và các quyết định còn mở; Design kiểm chứng trải nghiệm; Engineering đánh giá khả thi; QA nghiệm thu; vận hành chốt hỗ trợ và vòng đời dữ liệu. Đây là vai trò cần phân công trước pilot, chưa phải danh sách nhân sự.

## 4. Phạm vi và ưu tiên

### Phạm vi nền tảng

Repository có web, server và app Expo cho iOS/Android; client native iOS/Android riêng đã được gỡ. Đề xuất xác thực trải nghiệm ghi nhận trên mobile trước, dùng iOS làm tham chiếu thiết kế. Chưa mặc định web hoặc Android phải phát hành đồng thời hay có đầy đủ tính năng như iOS; phạm vi từng nền tảng cần được chốt trước lập kế hoạch phát hành.

Các yêu cầu nghiệp vụ về tiền, thời gian, quyền sở hữu và tổng hợp áp dụng nhất quán trên mọi nền tảng được đưa vào phạm vi.

### Phạm vi chức năng đề xuất

**P0:** cần cho bản thử nghiệm đầu tiên hoàn chỉnh về giá trị cốt lõi. **P1:** thuộc hướng sản phẩm nhưng có thể triển khai sau khi luồng cốt lõi ổn định. **P2:** hướng mở rộng sau P1, cần kiểm chứng nhu cầu hoặc phụ thuộc kỹ thuật trước khi lên lịch. Thứ tự này chưa phải quyết định loại bỏ tính năng khỏi sản phẩm.

| Nhóm               | Phạm vi                                                                | Ưu tiên |
| ------------------ | ---------------------------------------------------------------------- | ------- |
| Tài khoản          | Truy cập tài khoản cá nhân, đăng xuất, khôi phục truy cập              | P0      |
| Ghi nhận           | Nhập tay, chụp/chọn ảnh, số tiền, thời gian, caption tùy chọn          | P0      |
| Suy luận từ ảnh    | Gợi ý cá nhân hóa từ ảnh và lịch sử đã xác nhận                        | P1      |
| Nhận chia sẻ       | Nhận một ảnh từ share sheet của app khác để ghi khoản chi              | P1      |
| Nhật ký            | Xem khoản chi theo ngày, tổng ngày, chi tiết và ảnh                    | P0      |
| Quản lý khoản chi  | Sửa thông tin, xóa có xác nhận, không tạo trùng khi thử lại            | P0      |
| Lịch và thống kê   | Xem lịch tháng, tổng kỳ, biểu đồ và phân bổ danh mục                   | P0      |
| Tùy chọn cơ bản    | Hồ sơ, múi giờ, tiền tệ mặc định theo loại được hỗ trợ                 | P0      |
| Ngân sách          | Hạn mức tháng, đã chi, còn lại và vượt hạn mức                         | P1      |
| Nhịp chi tiêu      | Chu kỳ theo ngày bắt đầu, mức chi mỗi ngày, hạn mức danh mục, cảnh báo | P1      |
| Kích hoạt          | Giới thiệu đầu, checklist bắt đầu, xin quyền theo ngữ cảnh             | P1      |
| Tìm lại            | Tìm kiếm và lọc khoản chi theo nội dung, danh mục, chỗ, số tiền        | P1      |
| Nhắc ghi chép      | Bật/tắt và chọn giờ nhắc; thông báo có hành động; tóm tắt tuần/tháng   | P1      |
| Cá nhân hóa        | Giao diện, khóa ứng dụng bằng sinh trắc, ẩn số tiền                    | P1      |
| Insight            | Nhận xét có bằng chứng về thói quen chi tiêu                           | P1      |
| Xuất dữ liệu       | Xuất thông tin chi tiêu thành CSV                                      | P1      |
| Bản đồ khoảnh khắc | Xem khoản chi đã gắn vị trí trên bản đồ                                | P2      |
| Nhập dữ liệu       | Nhập khoản chi từ file xuất của app khác (CSV, Excel, …)               | P2      |

Quy trình xử lý yêu cầu xóa tài khoản/dữ liệu và thông báo quyền riêng tư cần được chốt trước thử nghiệm với người dùng bên ngoài; chưa mặc định phải có màn hình tự phục vụ trong P0.

Suy luận cá nhân hóa từ ảnh là giả thuyết mở rộng, chưa phải cam kết triển khai P1. MVP dùng nhập số tiền thủ công vì nhanh và chắc chắn hơn việc chờ suy luận rồi xác nhận. Thiết kế thử nghiệm nằm trong [gợi ý chi tiêu từ ảnh](./technical-design/03-photo-expense-suggestion.md); chỉ bật sau kiểm chứng hiệu quả và độ tin cậy.

### Ngoài phạm vi ban đầu

Chia sẻ xã hội, bạn bè, like/comment; ví và số dư tài khoản; đồng bộ ngân hàng; thu nhập, chuyển khoản nội bộ, hoàn tiền; chia bill; giao dịch định kỳ; quản lý từng món trong hóa đơn; quy đổi tỷ giá; kế toán doanh nghiệp hoặc tư vấn tài chính; đồng bộ chỉnh sửa offline hai chiều.

Danh mục tùy biến có implementation riêng tại [DEV-37](https://linear.app/devtvn/issue/DEV-37); chưa xếp lại ưu tiên phát hành trong BRD này. Không coi việc đã có source là bằng chứng nghiệm thu hoặc phê duyệt P0.

Mô hình thu phí, gói premium, quảng cáo và mục tiêu doanh thu chưa được xác định. BRD này không đặt yêu cầu thanh toán hoặc đăng ký thuê bao.

## 5. Hành trình nghiệp vụ chính

| Hành trình                 | Luồng chính                                                                                                                              | Ngoại lệ phải xử lý                                                                               |
| -------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------- |
| J1 — Bắt đầu               | Truy cập tài khoản → giới thiệu ngắn (bỏ qua được) → lưu khoản chi đầu tiên → thấy trong nhật ký → checklist gợi ý đặt ngân sách và nhắc | Chưa có dữ liệu cần lời hướng dẫn; lỗi tài khoản có cách xử lý; từ chối quyền vẫn nhập tay được   |
| J2 — Ghi nhanh             | Chụp/chọn ảnh → xác nhận dùng ảnh → nhập tiền → thêm caption nếu muốn → lưu                                                              | Có thể chụp/chọn lại trước upload; từ chối camera vẫn nhập tay được                               |
| J3 — Xem lại và sửa        | Mở nhật ký/lịch → chọn khoản chi → sửa hoặc xóa → thấy kết quả cập nhật                                                                  | Thay đổi từ thiết bị khác không bị ghi đè âm thầm; hủy xóa giữ nguyên dữ liệu                     |
| J4 — Hiểu chi tiêu         | Chọn kỳ → xem tổng và danh mục → so với kỳ trước → xem khoản chi liên quan qua nhật ký/lịch                                              | Kỳ rỗng hoặc chưa có cơ sở so sánh phải thể hiện rõ                                               |
| J5 — Duy trì thói quen     | Đặt ngân sách/chu kỳ/giờ nhắc → mở nhật ký thấy hôm nay nên chi bao nhiêu → ghi thêm khoản chi → nhận cảnh báo hoặc tóm tắt nếu đã bật   | Tắt quyền thông báo hoặc vượt ngân sách không chặn ghi nhận                                       |
| J6 — Mang dữ liệu ra ngoài | Chọn phạm vi xuất → chờ hoàn tất → tải file                                                                                              | Tác vụ lỗi hoặc liên kết hết hạn có hướng thử lại                                                 |
| J7 — Tìm lại khoản chi     | Tìm theo chữ hoặc lọc theo danh mục/chỗ/số tiền → thấy số kết quả trước khi xem → mở chi tiết                                            | Không có kết quả phải nói rõ; sửa khoản chi cập nhật kết quả đang xem                             |
| J8 — Mang dữ liệu vào — P2 | Chọn app nguồn → làm theo hướng dẫn xuất file → chọn file → xem trước và ghép danh mục → nhập                                            | File sai định dạng có hướng dẫn; nhập lại cùng file không tạo trùng; hoàn tác được trong thời hạn |

Luồng ghi nhận thành công kết thúc khi khoản chi được xác nhận đã lưu và có thể xem lại. Chụp hoặc tải ảnh xong chưa được coi là đã ghi chi tiêu.

## 6. Yêu cầu chức năng và tiêu chí nghiệm thu

Mã yêu cầu dùng để liên kết với thiết kế, backlog và kiểm thử. Ưu tiên theo mục 4; tiêu chí dưới đây mô tả kết quả người dùng nhận được, không quy định giải pháp kỹ thuật.

### Tài khoản và ghi nhận

| Mã    | Yêu cầu                                                            | Tiêu chí nghiệm thu                                                                                                                                                                                                                                      |
| ----- | ------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| FR-01 | Người dùng truy cập tài khoản cá nhân và có thể khôi phục truy cập | Có thể đăng nhập, đăng xuất và đi qua quy trình khôi phục; người chưa xác thực không xem được nhật ký cá nhân                                                                                                                                            |
| FR-02 | Tạo khoản chi bằng nhập tay                                        | Không bắt buộc ảnh, caption, cửa hàng hoặc GPS; tiền và thời gian hợp lệ thì lưu được; khoản mới xuất hiện trong ngày tương ứng                                                                                                                          |
| FR-03 | Chụp hoặc chọn ảnh để ghi nhận                                     | Có preview và chụp/chọn lại; hủy trước lưu không tạo khoản chi; từ chối camera vẫn có lựa chọn nhập tay                                                                                                                                                  |
| FR-04 | Nhận gợi ý cá nhân hóa từ ảnh — P1                                 | Có thể gửi ảnh đã nén để phân loại ngay khi chụp/chọn, chỉ dùng cho lượt đó và không lưu; chụp lại/hủy dừng xử lý; người dùng tắt được; không chặn nhập hoặc lưu; nêu cơ sở và độ tin cậy; mọi gợi ý có thể sửa/bỏ qua; không ghi đè dữ liệu đã nhập/lưu |
| FR-05 | Lưu ảnh và caption cùng khoản chi                                  | Sau lưu, mở chi tiết thấy đúng ảnh và caption; caption trống vẫn hợp lệ; ghi nhận một ảnh mỗi khoản ở MVP                                                                                                                                                |
| FR-06 | Biết rõ trạng thái lưu và thử lại an toàn                          | Phân biệt chưa lưu, đang lưu, đã lưu và lỗi; mất mạng không báo thành công; thử lại cùng thao tác không tạo thêm khoản chi                                                                                                                               |
| FR-19 | Nhận ảnh chia sẻ từ app khác — P1                                  | Từ share sheet của app khác, chọn Billet là tới màn hình review với đúng ảnh đó; chưa lưu thì không tạo khoản chi; chưa đăng nhập vẫn giữ ảnh tới khi đăng nhập; đăng xuất hoặc hủy thì ảnh bị xóa khỏi thiết bị; phạm vi nền tảng là Expo               |

### Nhật ký và tổng hợp

| Mã    | Yêu cầu                        | Tiêu chí nghiệm thu                                                                                                                                           |
| ----- | ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| FR-07 | Xem nhật ký theo thời gian     | Hiển thị khoản chi, thời gian, tiền và ảnh nếu có; tổng ngày/số khoản tính đủ dữ liệu, không phụ thuộc phần danh sách đang hiển thị                           |
| FR-08 | Xem và sửa chi tiết            | Sửa được tiền, caption, danh mục, cửa hàng, thời gian và địa điểm tùy chọn; thông tin không sửa được giữ nguyên; dữ liệu đổi đồng thời phải có thông báo      |
| FR-09 | Xóa khoản chi                  | Có xác nhận và khả năng hủy trước khi xóa; sau xác nhận khoản chi không còn trong nhật ký hoặc tổng; thử lại yêu cầu lưu cũ không làm khoản chi xuất hiện lại |
| FR-10 | Xem lịch chi tiêu theo tháng   | Có tổng tháng, số khoản/tổng theo ngày và ảnh đại diện khi có; chọn ngày xem đúng các khoản thuộc ngày đó; ngày trống không bị coi là lỗi                     |
| FR-11 | Xem thống kê tuần/tháng/năm    | Tổng, biểu đồ theo thời gian và phân bổ danh mục khớp nhật ký cùng phạm vi; kỳ không có chi tiêu hiển thị phù hợp                                             |
| FR-12 | So sánh với kỳ trước           | Thể hiện khoảng so sánh; kỳ trước bằng không báo chưa có cơ sở tính phần trăm; không đưa số phần trăm vô nghĩa                                                |
| FR-13 | Nhận insight về thói quen — P1 | Nhận xét có khoảng thời gian và dữ liệu hỗ trợ; dữ liệu ít thì không khẳng định thói quen; suy đoán như “bữa trưa” phải thể hiện là ước tính                  |

### Quản lý cá nhân

| Mã    | Yêu cầu                               | Tiêu chí nghiệm thu                                                                                                                                                                                           |
| ----- | ------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| FR-14 | Đặt và xem ngân sách tháng — P1       | Nhập hạn mức dương; thấy đã chi/còn lại đúng theo kỳ của FR-24; chưa đặt ngân sách có trạng thái riêng; vượt hạn mức vẫn lưu khoản chi được; hạn mức áp dụng cho các kỳ sau cho tới khi đổi hoặc bỏ (BR-10)   |
| FR-15 | Quản lý tùy chọn cá nhân              | Xem hồ sơ, số khoản đã ghi, múi giờ và tiền tệ mặc định được hỗ trợ; đổi tiền tệ mặc định không biến đổi khoản chi cũ                                                                                         |
| FR-16 | Nhắc ghi chép theo giờ lựa chọn — P1  | Bật/tắt hoặc đổi giờ có hiệu lực với lịch tiếp theo; không tạo hai thông báo nhắc trong hộp thư cho cùng ngày; không hứa nhận push nếu thiết bị chặn thông báo; từ thông báo mở được camera bằng một thao tác |
| FR-17 | Cá nhân hóa hiển thị và khóa app — P1 | Giao diện theo lựa chọn; chỉ đề nghị khóa sinh trắc khi thiết bị hỗ trợ; không bật được sinh trắc vẫn có cách truy cập tài khoản hợp lệ                                                                       |
| FR-18 | Xuất dữ liệu — P1                     | Chọn phạm vi, biết trạng thái, tải CSV khi hoàn tất; dữ liệu khớp thời điểm xuất được công bố; file lỗi/hết hạn không hiển thị là sẵn sàng                                                                    |

### Thói quen và hiểu chi tiêu

FR-20…FR-23 đã được [thiết kế 06](./technical-design/06-friends-bill-split.md) đề xuất dùng cho bạn bè và chia bill; nhóm dưới đây bắt đầu từ FR-24. Thiết kế: [08](./technical-design/08-habit-and-insight.md).

| Mã    | Yêu cầu                                 | Tiêu chí nghiệm thu                                                                                                                                                                                               |
| ----- | --------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| FR-24 | Chu kỳ ngân sách theo ngày bắt đầu — P1 | Chọn ngày bắt đầu từ 1 đến 28; thấy trước biên kỳ; ngân sách và thống kê tháng dùng cùng kỳ (BR-15); lịch tháng vẫn theo tháng dương lịch và cho thấy ranh giới kỳ; đổi ngày bắt đầu không sửa khoản chi đã lưu   |
| FR-25 | Mức chi mỗi ngày và nhịp hôm nay — P1   | Khi đã đặt hạn mức, nhật ký cho thấy hôm nay đã chi, mức chi mỗi ngày và số ngày còn lại (BR-16); trạng thái trong/gần/vượt mức có chữ, không chỉ màu; chưa đặt hạn mức thì không hiện con số tự suy              |
| FR-26 | Hạn mức theo danh mục — P1              | Đặt, đổi, bỏ hạn mức cho từng danh mục; thấy đã chi/còn lại theo kỳ; tổng hạn mức danh mục lớn hơn hạn mức tổng chỉ được cảnh báo, không bị chặn (BR-17)                                                          |
| FR-27 | Cảnh báo ngân sách — P1                 | Khi bật, nhận thông báo lúc đạt 80% và 100% của hạn mức tổng hoặc danh mục trong kỳ hiện tại; mỗi ngưỡng nhiều nhất một lần mỗi kỳ (BR-18); tắt được; không chặn ghi nhận                                         |
| FR-28 | Tóm tắt tuần và tháng — P1              | Opt-in; nhận tóm tắt có tổng, số khoảnh khắc, danh mục nhiều nhất và so sánh theo FR-12; kỳ không có khoản chi thì không gửi; mở thông báo tới đúng kỳ                                                            |
| FR-29 | Bắt đầu với Billet — P1                 | Tài khoản mới thấy giới thiệu ngắn một lần, bỏ qua được ở mọi màn; checklist trên nhật ký phản ánh đúng việc đã làm kể cả từ thiết bị khác; ẩn được; mỗi quyền có lời giải thích trước hộp thoại hệ thống (BR-13) |
| FR-30 | Tìm kiếm và lọc khoản chi — P1          | Tìm theo caption, tên chỗ, địa điểm không phân biệt dấu; lọc theo thời gian, danh mục, chỗ, khoảng tiền, có/không ảnh; thấy số khoản và tổng trước khi xem; kết quả và tổng khớp nhật ký cùng phạm vi             |
| FR-31 | Bản đồ khoảnh khắc — P2                 | Xem khoản chi đã gắn vị trí trong tháng trên bản đồ, gom nhóm khi thu nhỏ; chọn một chỗ thấy các khoản ở đó; không có vị trí thì có hướng dẫn (BR-21)                                                             |
| FR-32 | Nhập dữ liệu từ app khác — P2           | Chọn nguồn có hướng dẫn xuất file; xem trước số khoản sẽ nhập/bỏ qua và ghép danh mục trước khi xác nhận; nhập lại cùng file không tạo trùng; hoàn tác cả lần nhập trong thời hạn (BR-20)                         |
| FR-33 | Ẩn số tiền — P1                         | Bật/tắt ẩn số tiền trên thiết bị; mọi màn xem hiển thị ký hiệu thay số và trình đọc màn hình báo đã ẩn; có tùy chọn ẩn số tiền trên thông báo; dữ liệu và file xuất không đổi (BR-19)                             |

## 7. Quy tắc nghiệp vụ

| Mã    | Quy tắc                                                                                                                                                                                                                                                                                                                                                          |
| ----- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| BR-01 | Khoản chi thuộc một người dùng; mọi dữ liệu kèm theo cũng phải thuộc quyền sử dụng của người đó. Nhật ký mặc định riêng tư.                                                                                                                                                                                                                                      |
| BR-02 | Đề xuất chỉ ghi nhận khoản chi có tiền lớn hơn không và thời gian hợp lệ. Không dùng số không thay cho chưa biết tiền. Số âm/hoàn tiền nằm ngoài phạm vi ban đầu.                                                                                                                                                                                                |
| BR-03 | Một khoản chi có một loại tiền. Tổng hợp và ngân sách không cộng trực tiếp khác loại tiền; thay mặc định chỉ ảnh hưởng khoản mới.                                                                                                                                                                                                                                |
| BR-04 | Thời điểm chi tiền quyết định ngày/tháng của báo cáo, có thể khác ngày ghi nhận. Các phần tổng hợp dùng cùng múi giờ tài khoản.                                                                                                                                                                                                                                  |
| BR-05 | Danh mục ban đầu phẳng, có “Khác” cho khoản chưa phân loại. Một khoản không được cộng vào hai danh mục; danh sách cụ thể cần chốt.                                                                                                                                                                                                                               |
| BR-06 | Người dùng quyết định dữ liệu đã lưu. Gợi ý nhận diện không phải sự thật chắc chắn và không tự ghi đè chỉnh sửa.                                                                                                                                                                                                                                                 |
| BR-07 | Mỗi lần ghi nhận chỉ tạo một khoản chi dù có thử lại. Chụp lại/nhận diện lại không tự tăng tổng chi.                                                                                                                                                                                                                                                             |
| BR-08 | Sửa hoặc xóa phải cập nhật nhật ký, lịch, thống kê, ngân sách và số khoản trong hồ sơ. Đổi ngày phải cập nhật cả ngày cũ và mới.                                                                                                                                                                                                                                 |
| BR-09 | Tuần bắt đầu thứ Hai. Đề xuất so kỳ đang diễn ra với cùng phần đã trôi qua của kỳ trước; kỳ đã đóng so toàn kỳ. Tháng ngắn hơn được giới hạn ở ngày cuối tháng.                                                                                                                                                                                                  |
| BR-10 | Ngân sách là hạn mức tham khảo theo kỳ/loại tiền; số còn lại có thể âm. Hạn mức có hiệu lực từ kỳ được đặt và lặp lại cho các kỳ sau tới khi người dùng đổi hoặc bỏ; đổi ở kỳ hiện tại không sửa kỳ đã qua. Không chuyển số dư giữa các kỳ.                                                                                                                      |
| BR-11 | “Số khoảnh khắc đã lưu” đề xuất là số khoản chi còn hiệu lực, gồm nhập tay; không phải số ảnh hoặc số lần nhận diện.                                                                                                                                                                                                                                             |
| BR-12 | Bản nháp/chưa đồng bộ được phân biệt với khoản đã lưu. Tổng chính thức chỉ tính dữ liệu đã được xác nhận lưu.                                                                                                                                                                                                                                                    |
| BR-13 | Quyền camera, ảnh, vị trí, thông báo và sinh trắc được xin theo ngữ cảnh. Từ chối quyền không làm mất khả năng ghi nhận bằng nhập tay.                                                                                                                                                                                                                           |
| BR-14 | File xuất gồm dữ liệu chi tiêu trong phạm vi người dùng chọn; MVP chưa kèm ảnh, bí mật tài khoản hoặc dữ liệu nhận diện thô.                                                                                                                                                                                                                                     |
| BR-15 | Kỳ ngân sách bắt đầu từ ngày người dùng chọn (1–28) và kết thúc trước ngày đó của tháng sau, theo múi giờ tài khoản. Kỳ mang tên tháng chứa phần lớn số ngày: ngày bắt đầu ≤ 15 lấy tháng bắt đầu, ≥ 16 lấy tháng kế tiếp. Đổi ngày bắt đầu có hiệu lực từ kỳ đang diễn ra.                                                                                      |
| BR-16 | Mức chi mỗi ngày = phần hạn mức còn lại tính đến đầu hôm nay ÷ số ngày còn lại của kỳ kể cả hôm nay, không âm; giữ nguyên trong ngày. Đã vượt hạn mức kỳ thì báo vượt thay vì hiện 0. Không có hạn mức thì không có mức chi mỗi ngày.                                                                                                                            |
| BR-17 | Hạn mức danh mục độc lập với hạn mức tổng và lặp lại theo BR-10. Mỗi khoản chi chỉ tính vào danh mục của nó. Xóa danh mục thì xóa hạn mức của danh mục đó.                                                                                                                                                                                                       |
| BR-18 | Cảnh báo ngân sách chỉ xét kỳ đang diễn ra; mỗi phạm vi (tổng hoặc từng danh mục) và mỗi ngưỡng gửi nhiều nhất một lần trong một kỳ, kể cả khi tổng giảm rồi vượt lại. Khoản nhập lùi vào kỳ đã đóng không tạo cảnh báo.                                                                                                                                         |
| BR-19 | Ẩn số tiền chỉ thay đổi cách hiển thị trên thiết bị hoặc nội dung thông báo; không thay đổi dữ liệu, tổng hợp, API hay file xuất. Màn nhập và sửa vẫn hiện số đang nhập.                                                                                                                                                                                         |
| BR-20 | Nhập dữ liệu chỉ tạo khoản chi có số tiền dương; thu nhập, chuyển khoản nội bộ và số âm bị bỏ qua và được báo số lượng. Mỗi dòng có khóa chống trùng từ nội dung đã chuẩn hóa. Khoản nhập không có ảnh, không dùng để học gợi ý. Hoàn tác xóa mọi khoản của lần nhập sau khi người dùng xác nhận số lượng. File gốc bị xóa khi xử lý xong, chậm nhất sau 24 giờ. |
| BR-21 | Bản đồ chỉ dùng vị trí người dùng đã lưu cùng khoản chi; không suy vị trí từ tên chỗ và không theo dõi vị trí nền.                                                                                                                                                                                                                                               |

Quy tắc đề xuất trong BRD và thiết kế backend cần được cập nhật cùng nhau khi có quyết định khác. Một bản thiết kế đã có không tự biến giả định thành yêu cầu đã được duyệt.

## 8. Yêu cầu chất lượng

| Mã     | Yêu cầu                     | Cách nghiệm thu                                                                                                                                                           |
| ------ | --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| NFR-01 | Đúng và nhất quán           | Đối soát cùng dữ liệu trên nhật ký/lịch/thống kê/ngân sách, trước và sau sửa/xóa; không chấp nhận sai tiền hoặc khoản trùng trong kịch bản nghiệm thu                     |
| NFR-02 | Phản hồi rõ ràng            | Mọi tác vụ chờ có trạng thái; upload không khóa thao tác nhập; lỗi giữ thông tin đang nhập trong phiên để thử lại                                                         |
| NFR-03 | Hiệu năng phù hợp ghi nhanh | Đo riêng thời gian phản hồi, upload và lưu trên thiết bị/mạng đại diện; suy luận ảnh trong tương lai không được chặn nhập tiền hoặc lưu khoản chi                         |
| NFR-04 | Riêng tư và quyền truy cập  | Kiểm tra chéo hai tài khoản: không xem/sửa/xóa/tải dữ liệu của nhau; ảnh/file không công khai; không lộ thông tin cá nhân qua log hoặc analytics                          |
| NFR-05 | Khả năng phục hồi           | Mất mạng/thử lại/đóng mở app không báo lưu thành công giả; khoản đã xác nhận lưu có thể xem lại; đề xuất giữ draft qua lần mở app, cần kiểm chứng trên nền tảng phát hành |
| NFR-06 | Dễ tiếp cận và bản địa hóa  | Nhãn điều khiển rõ, đọc được tiền/ngày, không chỉ dùng màu để truyền đạt; luồng chính dùng được với trình đọc màn hình; web có bàn phím nếu thuộc scope phát hành         |
| NFR-07 | Minh bạch dữ liệu           | Có chính sách về xử lý ảnh, nhà cung cấp nhận diện, thời hạn lưu/xóa và file xuất; quy trình yêu cầu xóa tài khoản/dữ liệu được xác định trước thử nghiệm bên ngoài       |

Độ sẵn sàng dịch vụ, thời gian khôi phục và mức mất dữ liệu tối đa cần được Product và vận hành thống nhất theo quy mô thử nghiệm. Không tự coi các ngưỡng chưa xác định là đã đạt hoặc dùng BRD này như cam kết SLA.

## 9. Dữ liệu nghiệp vụ

| Đối tượng             | Ý nghĩa với người dùng                                                                      |
| --------------------- | ------------------------------------------------------------------------------------------- |
| Tài khoản và tùy chọn | Danh tính cá nhân, cách hiển thị và nhận nhắc                                               |
| Khoản chi             | Một lần chi tiêu có số tiền, thời gian, danh mục và ngữ cảnh tùy chọn                       |
| Ảnh/caption           | Thông tin gợi nhớ trải nghiệm, không thay thế giá trị tiền đã xác nhận                      |
| Gợi ý nhận diện       | Thông tin hệ thống đề xuất để giảm nhập liệu                                                |
| Ngân sách             | Hạn mức tổng và theo danh mục người dùng đặt để đối chiếu trong một kỳ; ngày bắt đầu kỳ     |
| Thông báo             | Lời nhắc, cảnh báo ngân sách và tóm tắt theo lựa chọn của người dùng                        |
| File xuất             | Bản dữ liệu chi tiêu trong phạm vi và thời điểm xác định                                    |
| Lần nhập — P2         | File người dùng tải lên, bản xem trước, cách ghép danh mục và các khoản đã tạo, để hoàn tác |

Không yêu cầu thu thập vị trí chính xác để ghi chi tiêu. Không lưu dữ liệu sinh trắc của thiết bị. Câu trả lời trong phần giới thiệu và nội dung tìm kiếm không được lưu trên server hay gửi vào analytics. Chính sách giữ ảnh bỏ dở, khoản đã xóa và file xuất phải được duyệt; các thời hạn trong tài liệu backend hiện là đề xuất kỹ thuật.

## 10. Nghiệm thu nghiệp vụ

Product và QA dùng các kịch bản sau để đánh giá; đây là tiêu chí cho sản phẩm tương lai, chưa phải các kiểm thử sản phẩm đã chạy trong lần viết BRD.

| Kịch bản                                                                                      | Kết quả mong đợi                                                         | Yêu cầu liên quan                 |
| --------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------ | --------------------------------- |
| Tài khoản mới chưa có khoản chi                                                               | Có hướng dẫn ghi khoản đầu tiên, không tạo sẵn số chi giả                | FR-01, FR-02, FR-07               |
| Tạo ba khoản 58.000, 95.000 và 95.000 VND cùng ngày                                           | Tổng 248.000 VND, số khoản 3 trên các nơi liên quan                      | FR-07, FR-10, FR-11; BR-03, BR-08 |
| Sửa khoản 58.000 thành 60.000, sau đó xóa một khoản 95.000                                    | Tổng lần lượt 250.000 rồi 155.000; số khoản cuối là 2                    | FR-08, FR-09; BR-08               |
| Suy luận ảnh P1 lỗi hoặc trả kết quả sau khi người dùng sửa                                   | Vẫn lưu bằng nhập tay; giá trị đã sửa không bị thay đổi                  | FR-02, FR-04; BR-06               |
| Mạng lỗi ngay sau khi bấm lưu, người dùng thử lại                                             | Chỉ có một khoản chi; trạng thái cuối phản ánh đúng kết quả              | FR-06; BR-07                      |
| Chuyển khoản chi sang ngày thuộc tháng khác                                                   | Ngày/tháng cũ giảm đúng, ngày/tháng mới tăng đúng                        | FR-08, FR-10, FR-11; BR-04, BR-08 |
| Chưa có chi tiêu kỳ trước hoặc ngân sách bị vượt                                              | Không chia cho không; phần ngân sách còn lại âm và vẫn ghi thêm được     | FR-12, FR-14                      |
| Người dùng B mở khoản chi/ảnh/file của A                                                      | B không truy cập được dữ liệu                                            | BR-01; NFR-04                     |
| Tắt nhắc hoặc đổi giờ — P1                                                                    | Lịch sau thay đổi đúng, không tạo nhắc lặp cùng ngày                     | FR-16                             |
| Xuất trong lúc lịch sử đang được sửa — P1                                                     | File nhất quán với thời điểm xuất được công bố; chỉ chủ sở hữu tải được  | FR-18; BR-14                      |
| Kỳ bắt đầu ngày 27, hôm nay 15/12, hạn mức 5.000.000, đã chi trước hôm nay 1.400.000 VND — P1 | Kỳ “Tháng 12 · 27/11 – 26/12”; còn 12 ngày; mức chi mỗi ngày 300.000 VND | FR-24, FR-25; BR-15, BR-16        |
| Cùng ngày đó lưu 250.000 rồi 100.000 VND — P1                                                 | Mức chi mỗi ngày vẫn 300.000; trạng thái “gần mức” rồi “vượt 50.000”     | FR-25; BR-16                      |
| Đặt hạn mức ở kỳ 12, xem kỳ 1, rồi bỏ hạn mức ở kỳ 1 — P1                                     | Kỳ 1 có cùng hạn mức; sau khi bỏ, kỳ 12 vẫn giữ hạn mức cũ               | FR-14; BR-10                      |
| Vượt 80% hạn mức, xóa một khoản, rồi vượt 80% lần nữa — P1                                    | Chỉ nhận một cảnh báo 80% trong kỳ                                       | FR-27; BR-18                      |
| Tìm “pho ga” khi caption là “Phở gà”, lọc thêm 50.000–200.000 — P1                            | Có kết quả; số khoản và tổng trên nút khớp danh sách                     | FR-30                             |
| Bật ẩn số tiền rồi xuất CSV — P1                                                              | Mọi màn xem hiện ký hiệu ẩn; file CSV vẫn đủ số tiền                     | FR-33, FR-18; BR-19               |
| Tài khoản mới bỏ qua giới thiệu, đặt ngân sách trên thiết bị khác — P1                        | Checklist ghi nhận mục ngân sách đã xong                                 | FR-29                             |
| Nhập cùng một file hai lần, rồi hoàn tác lần đầu — P2                                         | Lần hai không tạo khoản mới; hoàn tác chỉ xóa khoản của lần nhập đó      | FR-32; BR-20                      |

### Điều kiện chuyển sang thử nghiệm người dùng

- Các yêu cầu P0 trong phạm vi nền tảng đã chọn có bằng chứng nghiệm thu; không còn lỗi gây sai tiền, mất khoản đã lưu, tạo trùng hoặc truy cập chéo tài khoản.
- Luồng ghi nhận, upload lỗi, mất mạng, sửa/xóa và dữ liệu rỗng đã được kiểm chứng trên thiết bị đại diện.
- Các quyết định chặn phát hành ở mục 12 được chốt hoặc có giới hạn phạm vi được Product chấp nhận rõ ràng.
- Có người phụ trách hỗ trợ, cách tiếp nhận lỗi và cơ chế đo các chỉ số đã thống nhất.
- Tính năng P1 chưa hoàn thành được ghi rõ, không trình bày như khả năng đã có. Việc duyệt BRD, duyệt UAT và quyết định phát hành là ba bước riêng.

## 11. Phụ thuộc và rủi ro

| Phụ thuộc / rủi ro                               | Ảnh hưởng                                         | Hướng xử lý nghiệp vụ                                                                            |
| ------------------------------------------------ | ------------------------------------------------- | ------------------------------------------------------------------------------------------------ |
| Suy luận cá nhân hóa từ ảnh không ổn định        | Gợi ý sai hoặc người dùng mất thời gian sửa       | Luôn cho nhập tay; chỉ thử nghiệm sau khi có dữ liệu đã xác nhận và đo tỷ lệ chấp nhận/sửa gợi ý |
| Người dùng quên ghi hoặc thấy quá nhiều thao tác | Dữ liệu thiếu, khó hình thành thói quen           | Giảm thông tin bắt buộc; pilot luồng ghi nhận trước mở rộng tính năng                            |
| Mạng, quyền camera hoặc thông báo bị chặn        | Luồng chụp/nhắc không hoàn tất                    | Có phương án nhập tay, trạng thái rõ và thử lại; không hứa nhắc offline                          |
| Phân loại chưa thống nhất                        | Biểu đồ gây hiểu nhầm                             | Chốt bộ danh mục và cách diễn giải insight trước nghiệm thu                                      |
| Chi phí lưu ảnh và suy luận trong tương lai      | Khó duy trì dịch vụ khi tăng sử dụng              | Đánh giá chi phí trên mỗi người dùng/ảnh trước thử nghiệm; quota nếu có phải được Product duyệt  |
| Ảnh chứa dữ liệu nhạy cảm                        | Rủi ro riêng tư và mất niềm tin                   | Giới hạn thu thập, chọn nhà cung cấp phù hợp, minh bạch xử lý/xóa dữ liệu                        |
| Phạm vi mobile/web chưa chốt                     | Kế hoạch và tiêu chí nghiệm thu bị mở rộng        | Chốt nền tảng phát hành và mức tương đương chức năng trước ước lượng                             |
| Thông báo cảnh báo/tóm tắt gây phiền             | Người dùng tắt toàn bộ thông báo, mất nhắc        | Mỗi ngưỡng một lần mỗi kỳ; tóm tắt là opt-in; đo tỷ lệ tắt sau pilot                             |
| Giới thiệu đầu làm chậm khoản chi đầu tiên       | Giảm tỷ lệ kích hoạt                              | Tối đa 4 màn, bỏ qua được; so thời gian từ đăng ký tới khoản đầu tiên trước và sau               |
| Chu kỳ khác tháng dương lịch gây nhầm lẫn        | Người dùng thấy tổng ở Lịch và Thống kê khác nhau | Luôn ghi biên kỳ cạnh tên kỳ; Lịch cho thấy ranh giới kỳ                                         |

Các chức năng xác thực, thông báo và realtime đã có nền tảng kỹ thuật; điều đó chưa chứng minh hành trình sản phẩm tương ứng đã hoàn chỉnh. Cần kiểm chứng tích hợp thực tế, không nghiệm thu chỉ bằng sự hiện diện của module.

## 12. Giả định và quyết định cần chốt

| Mã  | Quyết định                                         | Đề xuất hiện tại                                                                                                                                                    | Thời điểm cần chốt                                     |
| --- | -------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------ |
| D1  | Người dùng và nền tảng thử nghiệm đầu tiên         | Cá nhân ghi chi tiêu trên mobile, iOS làm tham chiếu                                                                                                                | Trước lập kế hoạch pilot                               |
| D2  | Điều kiện lưu khi chưa có số tiền                  | Chưa ghi thành khoản chính thức; giữ nháp                                                                                                                           | Trước chốt luồng ghi nhận                              |
| D3  | Loại tiền được hỗ trợ                              | VND cho MVP; không quy đổi                                                                                                                                          | Trước chốt phạm vi P0                                  |
| D4  | Danh mục và nhận xét về bữa ăn                     | Danh mục phẳng; insight suy ra phải ghi là ước tính                                                                                                                 | Trước hoàn thiện thống kê                              |
| D5  | Múi giờ và kỳ so sánh                              | Theo tài khoản; so cùng phần kỳ trước                                                                                                                               | Trước nghiệm thu tổng hợp                              |
| D6  | Độ bền draft offline và nhiều thiết bị             | Giữ nháp; chưa hỗ trợ sửa offline hai chiều                                                                                                                         | Trước nghiệm thu mất mạng                              |
| D7  | Cách lặp ngân sách và nhắc                         | Hạn mức lặp lại theo kỳ tới khi đổi (BR-10); một lịch nhắc/ngày                                                                                                     | Trước triển khai P1 tương ứng                          |
| D8  | Xóa tài khoản, retention và nhà cung cấp nhận diện | Cần chính sách và quy trình rõ; chưa chốt thời hạn                                                                                                                  | Trước thử nghiệm bên ngoài                             |
| D9  | KPI, hiệu năng và điều kiện đo                     | Thu baseline pilot; chốt ngưỡng hiệu năng trước pilot                                                                                                               | Trước pilot và trước đánh giá phát hành                |
| D10 | Mức đầu tư, lịch phát hành, người phê duyệt        | Chưa xác định; không suy ra từ roadmap kỹ thuật                                                                                                                     | Trước cam kết kế hoạch                                 |
| D11 | Vai trò AI trong luồng ghi nhận                    | MVP nhập tiền thủ công; AI cá nhân hóa là hướng thử nghiệm sau                                                                                                      | Trước khi bật suy luận ảnh trong sản phẩm              |
| D12 | Tên kỳ khi ngày bắt đầu ≥ 16                       | Đã chốt 2026-12-17: lấy tháng kế tiếp; ngày bắt đầu ≤ 15 lấy tháng bắt đầu (BR-15)                                                                                  | Đã chốt                                                |
| D13 | Ngưỡng cảnh báo ngân sách                          | Đã chốt 2026-12-17: cố định 80% và 100%                                                                                                                             | Đã chốt                                                |
| D14 | Nhà cung cấp push trên mobile                      | Đã chốt 2026-12-17: Firebase (FCM) trên iOS và Android                                                                                                              | Đã chốt                                                |
| D15 | Bản đồ và định dạng nhập                           | Đã chốt bản đồ: MapKit (iOS), Google Maps SDK (Android). Nhập: hỗ trợ mọi định dạng app nguồn xuất ra; danh sách cụ thể chờ thu thập file mẫu thật đã khử định danh | Định dạng nhập: sau khi có file mẫu, trước lên lịch P2 |

Product owner chốt các quyết định cùng thiết kế, phát triển và vận hành tùy nội dung. Chưa có người được chỉ định hoặc ngày cam kết trong BRD này.

## 13. Sử dụng và cập nhật BRD

Sau review, mỗi nhóm yêu cầu được chuyển thành công việc triển khai và liên kết bằng mã FR/BR/NFR. Những thay đổi ảnh hưởng mục tiêu, phạm vi, quy tắc hoặc quyền riêng tư cần ghi lại quyết định và cập nhật tiêu chí nghiệm thu liên quan.

BRD mô tả sản phẩm cần đạt điều gì; Figma mô tả trải nghiệm; [thiết kế backend](./technical-design/01-backend.md) mô tả cách tổ chức kỹ thuật. Khi các tài liệu không khớp, chốt quyết định nghiệp vụ rồi đồng bộ tài liệu, không tự coi tài liệu nào mới hơn là đã được phê duyệt.
