# Technical Design — Thói quen và hiểu chi tiêu (nhịp chi, kích hoạt, tìm lại)

| Thông tin  | Giá trị                                                                                                                                                                                               |
| ---------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Phạm vi    | Expo (`features/statistics`, `features/journal`, `features/settings`, `features/expense`, `features/ui`, `features/auth`); server (`budget`, `report`, `expense`, `notification`, `reminder`, `user`) |
| Trạng thái | Đề xuất; đã chốt push, ngưỡng, bản đồ, tên kỳ (2026-12-17); chờ Product chốt phạm vi                                                                                                                  |
| Cập nhật   | 2026-12-17                                                                                                                                                                                            |
| Issue      | TBD                                                                                                                                                                                                   |
| Mockup     | [08-habit-and-insight-mockup.html](./08-habit-and-insight-mockup.html)                                                                                                                                |
| Kế hoạch   | [Implementation Plan 08](../implementation-plans/08-habit-and-insight.md)                                                                                                                             |

## 1. Tổng quan

### Bối cảnh

Billet đã ghi khoản chi nhanh, có nhật ký ảnh, lịch, thống kê, ngân sách tháng, nhắc ghi chép và xuất CSV. Các phần này vẫn còn thiếu ở ba chỗ:

- **Ngân sách chỉ có một con số mỗi tháng.** `monthly_budgets` lưu một hạn mức cho mỗi tháng dương lịch và mỗi loại tiền ([`budget/service.ts`](../../apps/server/src/modules/budget/service.ts)). Tổng đã chi lọc theo biên ngày SQL, chưa theo múi giờ tài khoản ([backend §4](./01-backend.md)). Hạn mức không lặp lại, nên người dùng phải đặt lại mỗi tháng. Thẻ ngân sách trong Thống kê đã tính "còn khoảng X/ngày" và nhịp chi so với số ngày đã trôi qua ([`budget-card.tsx`](../../apps/expo/features/statistics/components/budget-card.tsx)). Nhật ký, nơi người dùng mở app hằng ngày, chưa hiển thị con số này.
- **Người dùng mới không được dẫn dắt.** Đăng ký xong là vào thẳng nhật ký trống ("Chưa có khoản chi hôm nay. Chụp khoảnh khắc đầu tiên nhé."). Quyền camera có màn giải thích ([`quick-capture-screen.tsx`](../../apps/expo/features/expense/screens/quick-capture-screen.tsx)). Quyền vị trí bị xin ngay khi dùng, còn thông báo đẩy chưa hoạt động trên Expo: server có FCM (`POST /notifications/devices`), nhưng app chưa có `expo-notifications` hay SDK push nào.
- **Khó tìm lại khoản chi.** `GET /expenses` chỉ lọc theo `from`/`to`/`currency`. Chưa có tìm kiếm, lọc theo danh mục, chỗ hay số tiền. Toạ độ đã được lưu khi người dùng gắn vị trí ([`current-place.ts`](../../apps/expo/features/expense/current-place.ts)) nhưng chưa có màn nào dùng đến.

Một phân tích sản phẩm tham chiếu (app ghi chi tiêu tự động qua ngân hàng) cho thấy các mẫu UX đáng học: mức chi mỗi ngày trên màn chính, chu kỳ tháng theo ngày nhận lương, hạn mức theo danh mục, checklist kích hoạt, giải thích trước khi xin quyền, bộ lọc báo trước số kết quả, ẩn số tiền và nhập dữ liệu từ app cũ. Tài liệu này chỉ lấy mẫu tương tác. Không sao chép giao diện, lời văn hay logic nghiệp vụ của sản phẩm đó.

### Mục tiêu và phạm vi

| Mã  | Tính năng                                                               | Ưu tiên đề xuất | BRD                 |
| --- | ----------------------------------------------------------------------- | --------------- | ------------------- |
| F1  | Chu kỳ ngân sách theo ngày bắt đầu; hạn mức lặp lại                     | P1              | FR-14, FR-24        |
| F2  | Mức chi mỗi ngày và dải "Nhịp hôm nay" trên nhật ký                     | P1              | FR-25               |
| F3  | Hạn mức theo danh mục                                                   | P1              | FR-26               |
| F4  | Thông báo đẩy trên Expo; cảnh báo ngân sách; tóm tắt tuần/tháng         | P1              | FR-16, FR-27, FR-28 |
| F5  | Giới thiệu đầu, checklist "Bắt đầu với Billet", xin quyền theo ngữ cảnh | P1              | FR-29; BR-13        |
| F6  | Tìm kiếm và lọc khoản chi                                               | P1              | FR-30               |
| F7  | Ẩn số tiền trong app và trên thông báo                                  | P1              | FR-33               |
| F8  | Bản đồ khoảnh khắc                                                      | P2              | FR-31               |
| F9  | Nhập dữ liệu từ app khác (CSV)                                          | P2              | FR-32               |

Mục tiêu đo được ([BRD §2](../business-requirements.md)): tăng tỷ lệ kích hoạt và số ngày ghi chép mỗi tuần (G2), tăng tỷ lệ xem thống kê và khả năng tìm lại khoản chi (G3).

Ngoài phạm vi: đồng bộ ngân hàng, đọc biến động số dư, ghi khoản thu, gói trả phí/paywall, khảo sát nguồn marketing trong onboarding, widget màn hình chính, web (`apps/web`) ngoài việc giữ tương thích contract. Server đã triển khai F1 và phần tính toán của F2 (xem tiến độ trong [kế hoạch](../implementation-plans/08-habit-and-insight.md)); các phần còn lại chưa có code.

## 2. Thiết kế

### Nguyên tắc trải nghiệm

1. **Nhật ký vẫn là màn chính.** Các con số mới chỉ xuất hiện dưới dạng một dải gọn phía trên nhật ký ảnh, không dùng thẻ số liệu lớn. Ảnh vẫn chiếm phần lớn màn hình.
2. **Mỗi con số có câu giải thích.** "Còn 120.000đ/ngày trong 9 ngày" dễ hiểu hơn "Nền 120k". Con số nào chưa đủ dữ liệu thì nói khi nào sẽ có, không hiện 0.
3. **Không chặn ghi nhận.** Vượt hạn mức, từ chối quyền hay tắt thông báo đều không cản người dùng lưu khoản chi (BR-10, BR-13).
4. **Giải thích trước khi xin.** Trước mỗi hộp thoại quyền của hệ thống có một màn nói rõ để làm gì, dữ liệu nằm ở đâu, và người dùng có thể để sau.
5. **Không chỉ dùng màu.** Trạng thái vượt mức luôn có chữ ("Vượt 15.000đ") hoặc biểu tượng đi kèm (NFR-06).
6. **Trạng thái chờ giống bố cục thật.** Tải dữ liệu dùng skeleton đúng hình dạng nội dung. Spinner chỉ dùng trong nút đang xử lý.

Mockup: [08-habit-and-insight-mockup.html](./08-habit-and-insight-mockup.html) (mở trực tiếp được). Phần dưới đây ghi những quyết định mà implementation phải giữ.

### F1 — Chu kỳ ngân sách và hạn mức lặp lại

**Trải nghiệm.** Cài đặt › Ngân sách có ba nhóm:

- **Chu kỳ:** "Tháng của tôi bắt đầu từ ngày [1…28]", kèm câu xem trước "Tháng 12: 27/11 – 26/12".
- **Hạn mức tổng:** áp dụng từ kỳ này trở đi.
- **Hạn mức theo danh mục** (F3).

Ngân sách và Thống kê ở chế độ Tháng dùng chu kỳ. Tiêu đề kỳ có dạng "Tháng 12 · 27/11 – 26/12". Nếu ngày bắt đầu là 1 thì chỉ hiện "Tháng 12". Tab Lịch vẫn hiển thị theo tháng dương lịch vì lưới lịch phải khớp ngày trên lịch. Ở chế độ chu kỳ, các ngày thuộc kỳ hiện tại có viền nhạt phía sau để người dùng thấy ranh giới.

**Quy tắc (BR-15):**

- `startDay` nằm trong khoảng 1–28 để mọi tháng đều có ngày đó.
- Kỳ chứa ngày địa phương `d` bắt đầu từ ngày `startDay` gần nhất không sau `d`. Kỳ kết thúc trước ngày `startDay` của tháng kế tiếp, tính theo múi giờ tài khoản.
- **Tên kỳ** là tháng chứa phần lớn số ngày: `startDay ≤ 15` thì lấy tháng của ngày bắt đầu, `startDay ≥ 16` thì lấy tháng kế tiếp. Ví dụ: `startDay = 27` thì kỳ 27/11–26/12 có tên "Tháng 12". Khóa kỳ là `YYYY-MM` theo tên này.
- Đổi `startDay` có hiệu lực từ kỳ đang diễn ra. Thay đổi này không sửa khoản chi hay hạn mức đã lưu. Nếu kỳ hiện tại thay đổi biên, tổng đã chi được tính lại theo biên mới.

**Hạn mức lặp lại (BR-10 sửa đổi).** Một hạn mức là thiết lập _có hiệu lực từ một kỳ_. Hạn mức của kỳ `K` là bản ghi mới nhất có `effectiveMonth ≤ K`:

- Đặt hạn mức ở kỳ 12 thì kỳ 1, kỳ 2 dùng cùng con số cho tới khi người dùng đổi.
- "Bỏ hạn mức" ghi một bản ghi rỗng (`limitMinor = null`) từ kỳ hiện tại. Các kỳ trước giữ nguyên hạn mức cũ.
- Số dư không chuyển sang kỳ sau.

Dữ liệu cũ vẫn tương thích: mỗi dòng `monthly_budgets` cũ trở thành một mốc hiệu lực. Thay đổi hành vi duy nhất là các tháng sau lần đặt cuối cùng sẽ thấy hạn mức thay vì "Chưa đặt ngân sách". Đây là kết quả mong muốn.

### F2 — Mức chi mỗi ngày và "Nhịp hôm nay"

**Công thức (BR-16).** Tính theo múi giờ tài khoản, cho kỳ đang diễn ra:

```text
spentBeforeToday = tổng các khoản thuộc kỳ, occurredAt < 00:00 hôm nay
daysLeft         = số ngày từ hôm nay đến hết kỳ, tính cả hôm nay
allowance        = max(0, limit − spentBeforeToday) ÷ daysLeft   (làm tròn xuống theo đơn vị minor)
todayState       = spentToday ≤ 0,8·allowance → "trong mức"
                   spentToday ≤ allowance     → "gần mức"
                   spentToday > allowance     → "vượt mức"
```

- Mức chi mỗi ngày **cố định trong ngày**, nên con số không tụt xuống mỗi lần người dùng lưu thêm một khoản. Nó chỉ thay đổi khi sang ngày mới, khi đổi hạn mức, hoặc khi sửa/xóa khoản chi của những ngày trước.
- Chưa đặt hạn mức thì không có mức chi mỗi ngày. Không tự suy con số từ lịch sử chi tiêu.
- Đã vượt hạn mức kỳ (`limit − spentBeforeToday ≤ 0`) thì `allowance = 0`, và dải hiển thị "Đã vượt ngân sách tháng 12", không hiện "0đ/ngày".
- Thẻ ngân sách hiện có đang chia số còn lại (đã trừ cả hôm nay) cho số ngày còn lại. Thẻ phải chuyển sang dùng `allowance` từ API để mọi màn hiện cùng một con số.

**Dải "Nhịp hôm nay" trên nhật ký.** Dải nằm ngay dưới header, cao khoảng 56pt, trên nền `card`:

- Bên trái: "Hôm nay **85.000đ**", dòng phụ "Mức 120.000đ/ngày · còn 9 ngày".
- Bên phải: một vòng tiến độ nhỏ.
- Màu theo trạng thái: `sage` khi trong mức, `butter` khi gần mức, `peach` khi vượt mức, luôn kèm chữ "Vượt 15.000đ".
- Chạm vào dải mở Thống kê ở kỳ hiện tại. Dải có `accessibilityRole="button"` và nhãn đọc đủ câu.

Trạng thái thay thế:

- Chưa đặt hạn mức: dải không hiện. Checklist F5 có mục "Đặt ngân sách tháng".
- Checklist đã đóng mà vẫn chưa có hạn mức: hiện một dòng mời "Đặt ngân sách để biết mỗi ngày nên chi bao nhiêu". Đóng được, và không hiện lại trong 30 ngày.

**Thống kê.** Ở chế độ Tuần, nếu tuần đang xem giao với kỳ hiện tại, biểu đồ cột ([`spending-chart.tsx`](../../apps/expo/features/statistics/components/spending-chart.tsx)) có thêm đường gạch "Mức/ngày". Cột vượt mức có viền đậm và nhãn số tiền. Ở chế độ Tháng, thẻ ngân sách giữ dải nhịp đang có và thêm dòng "Hôm nay nên chi tối đa 120.000đ".

### F3 — Hạn mức theo danh mục

- Cài đặt › Ngân sách › Theo danh mục: danh sách danh mục có hạn mức, mỗi dòng có thanh tiến độ "320k / 1tr". Nút "+ Đặt hạn mức cho danh mục" mở bộ chọn danh mục rồi đến bàn nhập số.
- Thống kê › phân bổ danh mục ([`category-breakdown.tsx`](../../apps/expo/features/statistics/components/category-breakdown.tsx)): danh mục có hạn mức hiện thêm thanh tiến độ mảnh và "còn 680k", hoặc "vượt 40k".
- **Quy tắc (BR-17):**
  - Hạn mức danh mục độc lập với hạn mức tổng và cũng lặp lại theo kỳ như F1.
  - Tổng hạn mức danh mục được phép lớn hơn hạn mức tổng. Khi đó app hiện cảnh báo mềm "Tổng hạn mức danh mục (5,2tr) lớn hơn ngân sách tháng (5tr)", không chặn lưu.
  - Mỗi khoản chi chỉ được tính vào danh mục của nó.
  - Danh mục bị xóa (chỉ xóa được khi không còn khoản chi, theo [`category/service.ts`](../../apps/server/src/modules/category/service.ts)) thực chất được lưu trữ (`active = false`), nên FK cascade không chạy. Overview và cảnh báo bỏ qua hạn mức của danh mục đã lưu trữ.

### F4 — Thông báo đẩy, cảnh báo ngân sách, tóm tắt

**Nền tảng push trên Expo.**

- App xin quyền thông báo theo ngữ cảnh, vào một trong hai lúc: khi người dùng bật nhắc ghi chép hoặc cảnh báo, hoặc khi họ chọn mục checklist "Bật nhắc ghi chép".
- Sau khi được cấp quyền, app đăng ký token với `POST /notifications/devices` và hủy token khi đăng xuất.
- Chạm vào thông báo mở đúng màn theo `data.route`: `/capture`, `/statistics?period=month`, `/expense/:id`.
- **SDK (đã chốt):** Firebase. App dùng `@react-native-firebase/app` và `@react-native-firebase/messaging` để lấy token FCM trên cả iOS lẫn Android, giữ nguyên contract gửi FCM của server. `expo-notifications` chỉ lo quyền, hiển thị khi app đang mở và category nút hành động.

**Nhắc ghi chép có hành động** (sửa FR-16): thông báo hằng ngày có nút "Chụp ngay" mở camera. Nếu nền tảng không hỗ trợ nút hành động thì chạm vào thông báo cũng mở camera. Lời nhắc vẫn chống trùng theo ngày như hiện tại ([`reminder/service.ts`](../../apps/server/src/modules/reminder/service.ts)).

**Cảnh báo ngân sách (BR-18):**

- Ngưỡng cố định 80% và 100% (đã chốt) cho hạn mức tổng và cho từng hạn mức danh mục. Người dùng không tự chọn ngưỡng; chỉ bật hoặc tắt cảnh báo.
- Kiểm tra sau khi tạo hoặc sửa khoản chi, _sau commit_, giống cách gọi learner hiện nay. Lỗi chỉ ghi log, không ảnh hưởng kết quả lưu.
- Chỉ xét kỳ đang diễn ra. Khoản chi nhập lùi về kỳ đã đóng không gây cảnh báo.
- Mỗi tổ hợp (phạm vi, kỳ, ngưỡng) gửi tối đa một lần. `deduplicationKey` có dạng `budget:{total|category:<id>}:{YYYY-MM}:{80|100}`. Sửa hoặc xóa làm số đã chi giảm dưới ngưỡng thì không gửi thông báo thu hồi. Vượt lại ngưỡng trong cùng kỳ cũng không gửi lần nữa.
- Một khoản chi làm vượt cả hai ngưỡng thì chỉ gửi 100%. Đã gửi 100% thì không gửi 80% nữa, kể cả khi sửa khoản làm số đã chi giảm rồi tăng lại. Mỗi lần lưu chỉ xét hạn mức tổng và hạn mức của danh mục của khoản đó. Số tiền trong thông báo dùng cùng định dạng với app (`1.000.000₫`).
- Nội dung mẫu: "Đã dùng 80% ngân sách tháng 12 · còn 1.000.000đ cho 9 ngày". Khi ẩn số tiền (F7): "Bạn đã dùng 80% ngân sách tháng 12".
- Bật/tắt tại Cài đặt › Ngân sách (`budgetAlertsEnabled`, mặc định bật nếu đã có hạn mức).

**Tóm tắt tuần/tháng (FR-28)** là opt-in (`summaryEnabled`, mặc định tắt):

- Tóm tắt tuần gửi 9:00 thứ Hai, theo giờ địa phương, cho tuần trước. Tóm tắt tháng gửi 9:00 ngày đầu kỳ mới, cho kỳ vừa đóng.
- Nội dung: tổng, số khoảnh khắc, danh mục nhiều nhất, so với kỳ trước (theo FR-12: kỳ trước bằng 0 thì không ghi phần trăm).
- Kỳ không có khoản chi nào thì không gửi.
- Chống trùng bằng `summary:week:{ISO-week}` và `summary:cycle:{YYYY-MM}`.
- Chạm vào tóm tắt mở Thống kê đúng kỳ.

**Đã triển khai (2026-12-18), tóm tắt:**

- Nội dung mẫu: tiêu đề "Tuần 14/12 – 20/12" hoặc "Kỳ 25/11 – 24/12"; thân "Đã chi 1.250.000₫ · 14 khoảnh khắc · nhiều nhất cho Ăn uống · ít hơn tuần trước 12%". Khi ẩn số tiền: "14 khoảnh khắc đã ghi · …". Phần trăm làm tròn; dưới 0,5% ghi "gần bằng".
- Kỳ được xác định từ ngày địa phương của lượt đã lên lịch, không phải lúc chạy, nên chạy trễ vẫn tóm tắt đúng kỳ. Lượt trễ quá 24 giờ (server ngừng) thì bỏ qua.
- Đổi múi giờ hoặc ngày bắt đầu kỳ thì các lượt chưa đến hạn được tính lại. Lượt đã đến hạn mà ngày đó không còn là ngày đầu kỳ theo cài đặt mới thì bỏ qua và lên lịch lượt kế.
- Tiền tệ là `defaultCurrency` của tài khoản.
- Route là `/statistics?period=week|month&date=<ngày đầu kỳ>`. App đổi `date` thành offset của kỳ chứa ngày đó (theo ngày bắt đầu kỳ), nên chạm muộn vài ngày vẫn mở đúng kỳ. Cảnh báo ngân sách giữ `/statistics?period=month` (kỳ hiện tại).

### F5 — Bắt đầu với Billet

**Giới thiệu đầu** chỉ hiện một lần cho mỗi tài khoản, ngay sau khi đăng ký hoặc đăng nhập lần đầu trên một tài khoản chưa có khoản chi nào. Tối đa 4 màn, có thanh tiến độ chia đoạn, có "Bỏ qua" ở mọi màn:

1. **"Chụp là xong"**: demo chạy lặp: ảnh → nhập số tiền → thẻ "Đã lưu".
2. **"Mỗi khoản chi là một khoảnh khắc"**: hai thẻ nhật ký mẫu có ảnh và caption.
3. **"Biết hôm nay nên chi bao nhiêu"**: demo dải Nhịp hôm nay.
4. **"Trước giờ bạn ghi chi tiêu thế nào?"** với các lựa chọn: Chưa từng ghi · Từng ghi rồi bỏ · Dùng app khác · Sổ tay hoặc Excel.
   - Câu trả lời chỉ đổi lời màn kết thúc. Ví dụ với "Từng ghi rồi bỏ": "Lần này chỉ cần một tấm ảnh". Khi F9 có, câu trả lời "Dùng app khác" thêm mục checklist "Mang dữ liệu cũ vào".
   - Câu trả lời **không gửi lên server** và không đưa vào analytics.

Màn kết thúc có nút chính "Chụp khoảnh khắc đầu tiên" (mở camera) và nút phụ "Nhập tay". Các demo là hình vẽ tĩnh hoặc chuyển động; không dùng số liệu giả trong nhật ký thật (BRD §10: "không tạo sẵn số chi giả").

**Checklist "Bắt đầu với Billet"** là thẻ đầu nhật ký cho tài khoản mới, gồm ba mục:

- Lưu khoảnh khắc đầu tiên.
- Đặt ngân sách tháng.
- Bật nhắc ghi chép.

Trạng thái từng mục **suy ra từ dữ liệu thật** (số khoản chi, `budget.isSet`, `reminderEnabled`), nên làm ở thiết bị khác vẫn được tính. Thẻ có thanh tiến độ "1/3". Sau khi xong một mục, thẻ thu thành một dòng "Bắt đầu với Billet · 1/3 · Còn: Đặt ngân sách". Nút "Ẩn" lưu `checklistDismissedAt` trên server. Xong cả ba mục thì thẻ chuyển sang lời chúc mừng một lần rồi tự ẩn.

**Xin quyền theo ngữ cảnh.** Dùng một component chung `PermissionPrimer` gồm hình minh họa, tiêu đề, câu "để làm gì", câu "dữ liệu nằm ở đâu", nút "Cho phép" và "Để sau":

| Quyền     | Lúc xin                                                         | Câu "dữ liệu nằm ở đâu"                                                               |
| --------- | --------------------------------------------------------------- | ------------------------------------------------------------------------------------- |
| Camera    | Lần đầu mở camera (đã có, chỉnh lại lời và bố cục)              | Ảnh chỉ được lưu khi bạn bấm Lưu                                                      |
| Vị trí    | Lần đầu chạm "Dùng vị trí hiện tại", hoặc bật gợi ý theo vị trí | Toạ độ được lưu cùng khoản chi; tên chỗ do điện thoại tra cứu; tắt được trong Cài đặt |
| Thông báo | Khi bật nhắc, cảnh báo hoặc tóm tắt                             | Billet chỉ gửi những thông báo bạn đã bật                                             |

Bị từ chối thì màn liên quan hiện trạng thái tại chỗ, có nút "Mở Cài đặt". Ghi nhận bằng nhập tay vẫn dùng được (BR-13).

**Skeleton và trạng thái trống.** Thêm primitive `Skeleton` vào `features/ui`, dùng cho nhật ký, lịch và thống kê thay spinner toàn màn. Trạng thái trống luôn có một câu giải thích và một hành động tiếp theo. Ví dụ ở Bản đồ: "Chưa có khoảnh khắc nào có vị trí trong tháng này · Gắn vị trí khi lưu để xem lại trên bản đồ".

### F6 — Tìm kiếm và lọc

**Lối vào.** Header của Nhật ký và Lịch có thêm nút kính lúp, bên trái nút tài khoản. Nút mở màn `/search`.

**Màn tìm kiếm** có:

- Ô tìm theo caption, tên chỗ và địa điểm. Tìm không phân biệt dấu và hoa thường.
- Dải chip thời gian: Tháng này · Tháng trước · 30 ngày · Chọn ngày…
- Nút "Lọc", kèm số bộ lọc đang bật.
- Kết quả nhóm theo ngày, có tổng ngày. Chạm vào khoản mở chi tiết. Sửa hoặc xóa xong thì kết quả cập nhật.

**Sheet lọc** gồm:

- Danh mục: chọn nhiều.
- Chỗ: danh sách "Chỗ bạn hay chi" kèm ô tìm.
- Khoảng số tiền: Từ / Đến.
- Loại: Có ảnh · Không có ảnh.
- Nút "Đặt lại".
- Nút chính đếm trực tiếp: "Xem 12 khoản · 1,2tr". Khi không có kết quả, nút bị khóa và ghi "Không có khoản nào". Số đếm được gọi lại sau 300 ms kể từ thay đổi cuối cùng.

Trạng thái lọc nằm trên URL của màn (`/search?category=…`), nên quay lại vẫn giữ nguyên.

**Đã triển khai (2026-12-18):**

- "Chỗ" là `merchantKey` của luồng gợi ý, hoặc tên chỗ đã chuẩn hóa khi khoản được nhập tay (không có `merchantKey`). Server không tự điền `merchantKey` để không đổi dữ liệu learner dùng.
- Mỗi từ trong ô tìm phải xuất hiện trong `search_key` (AND). Tìm không phân biệt dấu, hoa thường và dấu câu.
- Expo chưa có client realtime, nên kết quả tải lại khi màn được focus lại (sau khi sửa hoặc xóa ở màn chi tiết).
- Benchmark 10.000 khoản/người trên PostgreSQL dev: p95 trong DB ≤ 6,6 ms cho mọi truy vấn (tìm cả lịch sử, tổng, không có kết quả, "Chỗ bạn hay chi"). Chưa cần `pg_trgm`. Backfill 20.000 dòng mất khoảng 2 giây.

### F7 — Ẩn số tiền

- **Trong app:** công tắc ở Cài đặt › Giao diện, và nút mắt trên header Thống kê. Cài đặt này lưu **theo thiết bị** (người dùng đưa máy cho người khác xem).
  - Mọi chỗ hiển thị số tiền dùng component `<Money>` dựa trên `formatMoney`. Khi bật ẩn, `<Money>` hiện "•••" với nhãn trợ năng "Số tiền đã ẩn".
  - Màn nhập và sửa số tiền vẫn hiện con số đang gõ. Biểu đồ vẫn hiện hình cột nhưng ẩn nhãn số.
- **Trên thông báo:** `notificationAmountsHidden` lưu trong `user_settings` vì server soạn nội dung. Mặc định tắt.
- **Quy tắc (BR-19):** ẩn chỉ đổi cách hiển thị. Dữ liệu, file xuất và API không thay đổi.

**Đã triển khai (2026-12-18), ẩn số tiền:**

- `MoneyVisibilityProvider` lưu cờ trong SecureStore (web: `localStorage`). Chuỗi có số tiền dùng `useMoneyVisibility().format`; nhãn trợ năng đọc "số tiền đã ẩn" thay cho "•••".
- Công tắc nằm ở Cài đặt › Giao diện và ngay trên Hồ sơ. Nút lọc của tìm kiếm bỏ phần tổng tiền khi ẩn.
- Test `features/ui/money-usage.test.ts` chặn lời gọi `formatMoney` mới ngoài danh sách cho phép (màn nhập và sửa).
- Nút mắt trên header Thống kê (thay chỗ nút tìm kiếm ở tab này) bật/tắt cùng cờ. Biểu đồ giữ cột, số đọc và nhãn "TB" thành "•••".

### F8 — Bản đồ khoảnh khắc (P2)

- Tab Lịch có segmented control "Lịch | Bản đồ", dùng chung bộ chọn tháng.
- Bản đồ chỉ hiện khoản chi có toạ độ trong tháng đang xem. Mỗi ghim là ảnh thu nhỏ hình tròn, hoặc icon danh mục nếu khoản không có ảnh. Thu nhỏ bản đồ thì ghim gom thành cụm "5 · 420k".
- Chạm ghim hoặc cụm mở bottom sheet liệt kê các khoản ở đó, mỗi dòng có ảnh, giờ và số tiền.
- Trạng thái trống như ở F5.
- **Quy tắc (BR-21):** chỉ dùng toạ độ người dùng đã lưu. Không suy toạ độ từ tên chỗ, và không theo dõi vị trí ngầm.
- **Bản đồ (đã chốt):** MapKit trên iOS, Google Maps SDK trên Android. Lớp bọc React Native (`expo-maps` hoặc `react-native-maps`, cả hai đều dùng đúng hai SDK này) chọn bằng spike ở giai đoạn P2. Android cần Google Maps API key, cấp qua biến môi trường của EAS và không commit vào repo.

### F9 — Nhập dữ liệu từ app khác (P2)

Cài đặt › Dữ liệu › Nhập từ app khác là một luồng 4 bước:

1. **Chọn nguồn:** danh sách app nguồn đã có adapter, cộng "File khác".
2. **Hướng dẫn xuất file** của nguồn đó: 3 bước ngắn, viết theo bản hiện hành của app nguồn.
3. **Chọn file** (tối đa 5 MB). Mục tiêu hỗ trợ mọi định dạng mà app nguồn xuất ra: CSV, Excel (`.xlsx`, `.xls`) và các định dạng khác gặp trong file mẫu. Danh sách adapter cụ thể chỉ chốt sau khi thu thập đủ file mẫu.
4. **Xem trước:**
   - "Sẽ nhập 1.248 khoản · bỏ qua 96 (thu nhập 80, chuyển khoản 10, trùng 6)".
   - Bảng ghép danh mục nguồn → danh mục Billet, có gợi ý theo tên. Danh mục không khớp được ghép vào "Khác". Người dùng sửa được từng dòng ghép.
   - Nút "Nhập".

Sau khi nhập xong, app hiện kết quả kèm nút **"Hoàn tác lần nhập"**, dùng được trong 24 giờ. File không đọc được thì báo "Không đọc được file này", nêu định dạng mong đợi và có nút "Chọn file khác".

**Quy tắc (BR-20):**

- Chỉ nhập khoản chi có số tiền dương. Các dòng thu nhập, chuyển khoản nội bộ và số âm bị bỏ qua và được đếm vào phần "bỏ qua".
- Thời điểm chi lấy theo múi giờ tài khoản.
- Mỗi dòng có khóa idempotency từ nội dung đã chuẩn hóa, nên nhập lại cùng file không tạo trùng (tương tự BR-07).
- Khoản nhập vào có `source = import` và không có ảnh.
- Hoàn tác xóa mềm mọi khoản của lần nhập đó, kể cả khoản người dùng đã sửa sau khi nhập. Hộp thoại xác nhận nêu rõ số khoản sẽ xóa.
- File gốc bị xóa khỏi storage khi job kết thúc, hoặc chậm nhất sau 24 giờ.

### Luồng xử lý chính

```text
Lưu/sửa khoản chi → ExpenseService commit
  ├─ learner (đã có)
  └─ BudgetAlertService.evaluate(userId, cycleKeysAffected ∩ {kỳ hiện tại})
       → BudgetService.overview → so ngưỡng → NotificationsService.create(dedupKey) → push

Mở Nhật ký → GET /budgets?month=<kỳ hiện tại> (overview) + GET /profile/settings
  → render dải Nhịp hôm nay + checklist (suy ra từ count, budget, reminder)

Mở bộ lọc → GET /expenses?…filters&limit=0 (chỉ totals) mỗi lần đổi bộ lọc (debounce 300 ms)
  → "Xem N khoản" → GET /expenses?…filters (cursor)
```

## 3. Contract và dữ liệu

Mọi thay đổi API đều là **bổ sung**: field mới, tham số tùy chọn, endpoint mới. Web và các bản Expo cũ vẫn đọc được response. Route và DTO chi tiết cập nhật trong OpenAPI khi triển khai.

### API

| Endpoint                                        | Thay đổi                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| ----------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `GET /budgets?month&currency`                   | `month` là khóa kỳ, bỏ trống thì lấy kỳ đang diễn ra. Thêm `effectiveFrom`; `cycle {key, startDay, timezone, startDate, endDate, from, to}` (`startDate`/`endDate` là ngày địa phương tính cả hai đầu, `from`/`to` là instant nửa mở); `today {date, spentMinor, spentBeforeTodayMinor, allowanceMinor \| null, overMinor \| null, daysLeft, state: 'within' \| 'near' \| 'over' \| null}`, `today = null` khi kỳ không phải kỳ đang diễn ra; `categories [{categoryId, limitMinor, effectiveFrom, spentMinor, remainingMinor}]` (chỉ danh mục đang có hạn mức; `remainingMinor` âm khi vượt). `spentMinor` tính theo biên kỳ trong múi giờ tài khoản. `isSet`, `limitMinor` giờ phản ánh hạn mức lặp lại (bản ghi hiệu lực mới nhất ≤ kỳ) |
| `PUT /budgets`                                  | Giữ body hiện tại; ghi mốc hiệu lực từ `month`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| `DELETE /budgets?month&currency`                | Mới: ghi mốc rỗng từ `month` ("Bỏ hạn mức")                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| `PUT/DELETE /budgets/categories/:categoryId`    | Mới: hạn mức danh mục, body `{month, currency, limitMinor}`. Kiểm danh mục thuộc người dùng hoặc là danh mục hệ thống                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| `GET/PATCH /profile/settings`                   | Thêm `budgetCycleStartDay` (1–28, mặc định 1), `budgetAlertsEnabled` (đã có), `summaryEnabled`, `notificationAmountsHidden`, `introCompletedAt`, `checklistDismissedAt`. Hai mốc onboarding chỉ đọc; `PATCH` nhận `introCompleted`/`checklistDismissed` (boolean) và server ghi thời điểm của nó, `false` xoá mốc                                                                                                                                                                                                                                                                                                                                                                                                                          |
| `GET /expenses`                                 | Thêm `q` (≤ 100 ký tự), `categoryId` (lặp được), `minAmountMinor`, `maxAmountMinor`, `hasMedia`, `merchantKey`. `totals` áp dụng cùng bộ lọc. Cho phép `limit=0`: chỉ trả `totals`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| `GET /expenses/places?currency&from&to&q&limit` | Mới: "Chỗ bạn hay chi", `[{merchantKey, merchant, count, totalMinor, lastOccurredAt}]`, sắp theo `count`. `currency` bắt buộc để `totalMinor` không cộng lẫn loại tiền; `q` lọc theo tên chỗ                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| `GET /reports/spending`                         | Thêm `compareFrom`/`compareTo` tùy chọn để so đúng kỳ trước của chu kỳ (các chu kỳ dài 28–31 ngày). Mặc định giữ cách so khoảng cùng độ dài như hiện tại                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| `GET /expenses/map?from&to&currency` (P2)       | Mới: tối đa 1.000 điểm `{id, latitude, longitude, amountMinor, mediaAssetId, categoryId, merchant, occurredAt}`, mới nhất trước; có cờ `truncated`. `categoryId` để vẽ icon danh mục cho khoản không có ảnh                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| `POST /imports` … (P2)                          | Mới: `POST /imports` (multipart, `format`) → `parsed` kèm preview; `PATCH /imports/:id` (ghép danh mục); `POST /imports/:id/confirm`; `GET /imports/:id`; `POST /imports/:id/undo`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |

Notification payload: `data = {type, route, cycleKey?}`. Loại mới: `budget.alert`, `summary.week`, `summary.cycle`. Thông báo nhắc dùng category `journal-reminder` để gắn nút hành động.

### Dữ liệu

| Thay đổi                  | Chi tiết                                                                                                                                                                                                                                                                       |
| ------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `user_settings`           | `budget_cycle_start_day smallint default 1 check (1..28)`, `budget_alerts_enabled bool default true`, `summary_enabled bool default false`, `notification_amounts_hidden bool default false`, `intro_completed_at timestamptz null`, `checklist_dismissed_at timestamptz null` |
| `monthly_budgets`         | `limit_minor` cho phép `null` (mốc "bỏ hạn mức"); `month` được hiểu là kỳ bắt đầu hiệu lực. Không đổi tên bảng, không di chuyển dữ liệu                                                                                                                                        |
| `category_budgets` (mới)  | `user_id`, `category_id` (FK cascade), `currency`, `effective_month date`, `limit_minor bigint null`; unique `(user_id, category_id, currency, effective_month)`                                                                                                               |
| `summary_schedules` (mới) | Giống `reminder_schedules`: `next_run_at`, `kind`, `last_period_key`, lease                                                                                                                                                                                                    |
| `expenses`                | `search_key varchar(900)` chuẩn hóa không dấu, chữ thường, từ caption, merchant, location; service cập nhật khi lưu; backfill bằng migration. Index `(user_id, occurred_at)` đã có. Thêm `pg_trgm` khi đo thấy chậm                                                            |
| `expenses` (P2)           | `source` thêm giá trị `import`; `import_job_id bigint null`                                                                                                                                                                                                                    |
| `import_jobs` (mới, P2)   | Owner, `format`, `status` (`uploaded → parsed → confirmed → completed \| failed \| undone`), `file_key`, `expires_at`, `preview jsonb`, `category_mapping jsonb`, các bộ đếm                                                                                                   |

Cài đặt ẩn số tiền trong app (F7) và cờ đã xem giới thiệu trên từng thiết bị (dùng khi server chưa trả `introCompletedAt`) lưu cục bộ, không đồng bộ.

## 4. Vận hành

- **Múi giờ:** `budget`, cảnh báo và tóm tắt dùng `user_settings.timezone`. Phần này đồng thời sửa giới hạn hiện tại "budget lọc theo biên ngày SQL" ([backend §4](./01-backend.md)).
- **Scheduler:** tóm tắt chạy vòng lặp mỗi phút như `reminder`, nhưng claim lịch đến hạn bằng `FOR UPDATE SKIP LOCKED` và lease 5 phút, nên chạy được nhiều process; deduplication key chặn gửi trùng khi thử lại. `reminder` vẫn giả định một process.
- **Hiệu năng:** `GET /budgets` chạy thêm 2 truy vấn tổng (hôm nay, theo danh mục) trên index `(user_id, currency, occurred_at)`. Tìm kiếm `ILIKE` trên `search_key` trong khoảng thời gian đã lọc đủ nhanh ở quy mô pilot; benchmark với 10.000 khoản/người trước khi phát hành.
- **Riêng tư:**
  - Không gửi câu hỏi onboarding, nội dung tìm kiếm hay số tiền vào analytics. Chỉ đo sự kiện: hoàn thành checklist, bật cảnh báo, bật tóm tắt.
  - Nội dung thông báo đi qua nhà cung cấp push, nên có tùy chọn ẩn số tiền.
  - File nhập được xóa theo BR-20. Không log nội dung file.
- **Quyền truy cập:** endpoint mới đều kiểm owner. `category_budgets` kiểm danh mục thuộc người dùng hoặc là danh mục hệ thống. Imports kiểm owner ở mọi bước (NFR-04).

## 5. Quyết định kỹ thuật

| Quyết định                                                        | Lý do và giới hạn                                                                                                                                                            |
| ----------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Hạn mức là mốc hiệu lực thay vì bản ghi mỗi tháng                 | Không phải đặt lại mỗi tháng; tương thích dữ liệu cũ; lịch sử kỳ cũ không đổi khi người dùng chỉnh hạn mức hiện tại                                                          |
| Mức chi mỗi ngày tính từ đầu ngày, cố định trong ngày             | Con số ổn định, dễ hiểu; so được "hôm nay đã chi" với một mốc không đổi. Đánh đổi: trong ngày không phản ánh hạn mức còn lại mới nhất                                        |
| Server tính `allowance` và `state`                                | Mọi client và thông báo dùng cùng con số; client không tự cộng lại tổng                                                                                                      |
| Lịch giữ tháng dương lịch; Thống kê/Ngân sách theo chu kỳ         | Lưới lịch phải khớp ngày; chu kỳ là khái niệm tài chính. Đánh đổi: hai màn có biên tháng khác nhau khi `startDay ≠ 1`, nên cần nhãn kỳ rõ ràng                               |
| Trạng thái checklist suy ra từ dữ liệu, chỉ lưu "đã ẩn"           | Không lệch giữa các thiết bị; không cần đồng bộ thêm trạng thái                                                                                                              |
| `search_key` chuẩn hóa trong service thay vì `unaccent` của DB    | Không phụ thuộc extension; dùng lại hàm chuẩn hóa `merchantKey` sẵn có. Đánh đổi: cần backfill và luôn đi qua service khi ghi                                                |
| Push qua Firebase (`@react-native-firebase/messaging`)            | Giữ contract FCM sẵn có của server, không cần adapter gửi mới; token FCM trên cả iOS và Android. Đánh đổi: cần development build và file cấu hình Firebase cho từng nền tảng |
| Ngưỡng cảnh báo cố định 80% và 100%                               | Đơn giản, dễ giải thích; tránh thêm cài đặt. Xem lại sau khi đo tỷ lệ tắt cảnh báo ở pilot                                                                                   |
| Bản đồ dùng MapKit (iOS) và Google Maps SDK (Android)             | Bản đồ gốc của từng nền tảng, quen thuộc với người dùng. Đánh đổi: Android cần API key và theo dõi chi phí                                                                   |
| Tên kỳ theo tháng chứa phần lớn số ngày                           | `startDay ≤ 15` lấy tháng bắt đầu, `startDay ≥ 16` lấy tháng kế tiếp; khớp thói quen gọi kỳ theo tháng nhận lương                                                            |
| Ẩn số tiền trong app theo thiết bị, trên thông báo theo tài khoản | Ngữ cảnh "đưa máy cho người khác xem" là theo thiết bị; còn nội dung push do server soạn                                                                                     |
| Câu trả lời onboarding không rời thiết bị                         | Đủ để cá nhân hóa lời văn; tránh thu dữ liệu không cần (BRD §2)                                                                                                              |

## 6. Kiểm chứng và triển khai

### Kiểm chứng

Unit test (Vitest/Jest), viết cho logic thuần:

- `cycleFor(date, startDay, tz)`: biên kỳ, tên kỳ, `startDay` 1/15/16/28, tháng 2, đổi giờ mùa hè (với múi giờ có DST).
- `allowance`: chưa đặt hạn mức, đã vượt, ngày cuối kỳ (`daysLeft = 1`), sửa khoản của hôm qua.
- Hạn mức hiệu lực: đặt, đổi, bỏ, xem kỳ cũ.
- Ngưỡng cảnh báo và khóa chống trùng.
- Chuẩn hóa `search_key`.
- Bộ ghép danh mục khi nhập, idempotency theo dòng.

Kịch bản nghiệm thu (bổ sung vào [BRD §10](../business-requirements.md)):

| Kịch bản                                                                            | Kết quả                                                                                  |
| ----------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| `startDay = 27`, hôm nay 15/12, hạn mức 5.000.000đ, đã chi trước hôm nay 1.400.000đ | Kỳ "Tháng 12 · 27/11 – 26/12"; còn 12 ngày; mức chi mỗi ngày 300.000đ                    |
| Cùng ngày lưu 250.000đ rồi 100.000đ                                                 | Mức chi vẫn 300.000đ; trạng thái "gần mức" rồi "vượt mức · Vượt 50.000đ"                 |
| Đặt hạn mức ở kỳ 12, mở kỳ 1                                                        | Kỳ 1 có cùng hạn mức; bỏ hạn mức ở kỳ 1 thì kỳ 12 vẫn giữ                                |
| Vượt 80% rồi xóa một khoản và vượt 80% lại                                          | Chỉ một cảnh báo 80% trong kỳ                                                            |
| Nhập lùi một khoản vào kỳ đã đóng làm kỳ đó vượt 100%                               | Không có cảnh báo                                                                        |
| Lọc "Ăn uống" + "Có ảnh" + 50k–200k                                                 | Nút đếm khớp danh sách kết quả và tổng; sửa một khoản ra ngoài khoảng thì nó rời kết quả |
| Tìm "pho ga" khi caption là "Phở gà"                                                | Có kết quả                                                                               |
| Bật ẩn số tiền                                                                      | Mọi màn hiện "•••", trình đọc màn hình đọc "Số tiền đã ẩn"; file CSV vẫn đủ số           |
| Từ chối quyền thông báo khi bật nhắc                                                | Nhắc không bật; có trạng thái "Thông báo đang tắt · Mở Cài đặt"; vẫn ghi nhận được       |
| Hai tài khoản: B gọi `/budgets/categories/:id` với danh mục của A                   | `404`                                                                                    |
| Nhập cùng một file hai lần (P2)                                                     | Lần hai báo "trùng N" và không tạo khoản mới; hoàn tác chỉ xóa khoản của lần nhập đó     |

Kiểm tra tay trên iOS và Android, giao diện sáng và tối, VoiceOver/TalkBack cho dải nhịp, checklist, sheet lọc và `<Money>` khi ẩn.

### Triển khai

1. Migration bổ sung cột và bảng (không phá vỡ). Backfill `search_key` theo lô.
2. Server phát hành trước. Các field mới không làm hỏng client cũ. Riêng việc `GET /budgets` trả hạn mức lặp lại là thay đổi hành vi có chủ đích: client cũ sẽ thấy hạn mức ở các tháng sau.
3. Expo bật từng tính năng theo giai đoạn của [kế hoạch](../implementation-plans/08-habit-and-insight.md). Push phải có trước cảnh báo và tóm tắt.
4. Rollback: tắt hiển thị trên client. Dữ liệu mới (`category_budgets`, cột settings) có thể giữ nguyên. Riêng `limit_minor = null` cần client mới hiểu, nên trước khi rollback server phải chuyển mốc rỗng thành xóa dòng.

## 7. Quyết định đã chốt và vấn đề còn mở

Quyết định đã chốt ngày 2026-12-17:

| Chủ đề                     | Quyết định                                                                                                  |
| -------------------------- | ----------------------------------------------------------------------------------------------------------- |
| SDK push                   | Firebase: `@react-native-firebase/messaging` cho token FCM, `expo-notifications` cho quyền và nút hành động |
| Ngưỡng cảnh báo            | Cố định 80% và 100%                                                                                         |
| Bản đồ (P2)                | MapKit trên iOS, Google Maps SDK trên Android                                                               |
| Định dạng nhập (P2)        | Hỗ trợ mọi định dạng mà app nguồn xuất ra; danh sách adapter chờ thu thập file mẫu                          |
| Tên kỳ khi `startDay ≥ 16` | Lấy tháng kế tiếp; `startDay ≤ 15` lấy tháng của ngày bắt đầu                                               |

Vấn đề còn mở:

1. **File mẫu cho từng app nguồn (P2):** cần file đã khử định danh do người dùng thật cung cấp; không lấy file từ nguồn không rõ. Danh sách adapter, thứ tự làm và cách đọc từng định dạng chốt sau khi có mẫu.
2. **Lớp bọc bản đồ (P2):** `expo-maps` hay `react-native-maps`, chọn bằng spike trên hai nền tảng.
3. **Product chốt ưu tiên P1/P2** và cập nhật BRD (đã đề xuất FR-24…FR-33, BR-15…BR-21 và sửa BR-10).

## 8. Tham chiếu

- [BRD](../business-requirements.md): FR-14, FR-16, FR-24…FR-33; BR-10, BR-13, BR-15…BR-21; NFR-04, NFR-06.
- [Backend](./01-backend.md), [Thiết kế 03 — gợi ý từ ảnh](./03-photo-expense-suggestion.md) (rule và `merchantKey`), [Thiết kế 05 — share intake](./05-share-intake.md).
- Source: [budget](../../apps/server/src/modules/budget/service.ts), [report](../../apps/server/src/modules/report/service.ts), [reminder](../../apps/server/src/modules/reminder/service.ts), [push](../../apps/server/src/modules/notification/services/push.service.ts), [user settings](../../apps/server/src/modules/user/entities/user-settings.entity.ts), [statistics model](../../apps/expo/features/statistics/screens/statistics-model.ts), [journal screen](../../apps/expo/features/journal/screens/journal-screen.tsx), [settings screen](../../apps/expo/features/settings/screens/settings-screen.tsx).
