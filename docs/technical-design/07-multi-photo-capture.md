# Technical Design — Nhiều ảnh cho một khoản chi (ảnh đính kèm dạng sticker)

| Thông tin  | Giá trị                                                                                                                                                 |
| ---------- | ------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Phạm vi    | Expo (`features/expense`, `features/journal`, `features/share`, `features/suggestion`, `features/ui`); đề xuất contract cho server (`expense`, `media`) |
| Trạng thái | Đề xuất                                                                                                                                                 |
| Cập nhật   | 2026-11-27                                                                                                                                              |
| Issue      | TBD                                                                                                                                                     |
| Mockup     | [07-multi-photo-capture-mockup.html](./07-multi-photo-capture-mockup.html)                                                                              |

## 1. Tổng quan

### Bối cảnh

Hiện mỗi khoản chi có đúng một ảnh ([FR-05](../business-requirements.md): "ghi nhận một ảnh mỗi khoản ở MVP"). Expo lưu ảnh qua `POST /media` rồi gửi một `mediaAssetId` trong `POST /expenses` ([`capture-review-screen.tsx`](../../apps/expo/features/expense/screens/capture-review-screen.tsx)); `Expense` trên client chỉ có `mediaAssetId: string | null` ([`types.ts`](../../apps/expo/features/api/types.ts)). Ảnh hiển thị ở khung dọc 3:4 (`expensePhotoAspectRatio` trong [`media.ts`](../../apps/expo/features/ui/media.ts)), lớp gradient phía dưới chứa tiêu đề, số tiền và danh mục ([`photo-expense-overlay.tsx`](../../apps/expo/features/expense/components/photo-expense-overlay.tsx)).

Chủ sản phẩm nêu hai vấn đề:

- Một ảnh không đủ cho hóa đơn dài (siêu thị, nhà hàng nhiều món).
- Người dùng muốn kèm thêm ảnh cạnh ảnh chính: hóa đơn/biên lai thứ hai, hoặc ảnh chụp màn hình chuyển khoản chia sẻ từ app ngân hàng ([share intake](./05-share-intake.md)). Ảnh chuyển khoản làm ảnh chính thì nhật ký trông khô khan, mất tinh thần "Locket meets Money Tracker".

### Mục tiêu và phạm vi

- Một khoản chi có **một ảnh chính** (khoảnh khắc) và **tối đa 5 ảnh đính kèm**.
- Ảnh đính kèm hiển thị là **sticker** dán trên ảnh chính: nhỏ, nghiêng nhẹ, có kiểu (polaroid, biên lai xé…). Chạm sticker mở **trình xem toàn màn hình**, vuốt qua mọi ảnh của khoản chi.
- Sticker chỉ được vẽ lúc hiển thị. Ảnh chính lưu nguyên bản; mỗi ảnh đính kèm là một media riêng. Không ghép sticker vào file ảnh.
- Luồng nhanh không chậm đi: chụp một ảnh rồi lưu vẫn như hiện tại; thêm ảnh là bước tùy chọn.
- Gợi ý từ ảnh ([thiết kế 03](./03-photo-expense-suggestion.md)) đọc được cả ảnh đính kèm, nhất là hóa đơn dài nhiều đoạn và biên lai chuyển khoản.

Ngoài phạm vi: ghép (stitch) ảnh hóa đơn dài thành một file, nhận nhiều ảnh trong một lần chia sẻ (05 chỉ bật `ACTION_SEND`), PDF, video, native `apps/ios`/`apps/android`, web (`apps/web`) ngoài việc đọc contract mới. Đây là tài liệu thiết kế UI/UX; chưa có code triển khai.

## 2. Thiết kế

### Trải nghiệm người dùng

Mockup tương tác: [07-multi-photo-capture-mockup.html](./07-multi-photo-capture-mockup.html) (mở trực tiếp, không cần mạng). Phần này ghi các quyết định mà implementation phải giữ.

**Nguyên tắc**

1. **Ảnh chính là khoảnh khắc, ảnh đính kèm là bằng chứng.** Món ăn, quán, người đi cùng nằm ở ảnh chính; hóa đơn, biên lai, chuyển khoản là sticker. Người dùng vẫn được chọn khác.
2. **Chụp trước, thêm sau.** Bấm chụp vẫn vào thẳng review như hôm nay. Thêm ảnh nằm trong review, không chặn lưu.
3. **Sticker không bao giờ che nội dung chính.** Tiêu đề, số tiền, danh mục và nhãn nguồn luôn đọc được; sticker tự né.
4. **Chạm sticker luôn mở ảnh đó.** Ở mọi màn hình, cùng một cử chỉ, cùng một kết quả. Chỉnh sửa sticker đi qua khay ảnh hoặc nhấn giữ.
5. **Mọi thao tác có đường không cần cử chỉ.** Kéo, vuốt, nhấn giữ chỉ là lối tắt.

**Thuật ngữ**

| Thuật ngữ    | Nghĩa                                                                                                            |
| ------------ | ---------------------------------------------------------------------------------------------------------------- |
| Ảnh chính    | Ảnh nền của thẻ khoản chi, vị trí `0`. Có thể trống: khi đó thẻ dùng nền giấy theo màu danh mục (xem dưới)       |
| Ảnh đính kèm | Ảnh vị trí `1…5`, có `kind` và kiểu sticker                                                                      |
| `kind`       | `receipt` (hóa đơn), `transfer` (chuyển khoản/biên lai ngân hàng), `other`; ảnh chính cũ bị đổi xuống có `photo` |
| Đoạn hóa đơn | Một ảnh trong nhóm "Hóa đơn dài", cùng `groupId`, hiển thị như một sticker                                       |
| Khay ảnh     | Hàng thumbnail dưới ảnh chính ở review và màn sửa; nơi quản lý ảnh                                               |

#### Hành trình

**J1 — Chụp ảnh chính rồi thêm ảnh.** Camera ([`quick-capture-screen.tsx`](../../apps/expo/features/expense/screens/quick-capture-screen.tsx)) không đổi: chụp → review. Ở review, khay ảnh dưới ảnh chính có ô **＋ Thêm ảnh**. Chạm mở action sheet:

- **Chụp thêm** → camera ở chế độ đính kèm (`/capture?mode=attach`): tiêu đề "Thêm ảnh đính kèm", nút chụp xong quay lại review, ảnh mới vào khay với `kind = receipt`.
- **Chụp hóa đơn dài** → camera chế độ `mode=long-receipt` (J2).
- **Chọn từ thư viện** → `ImagePicker` cho chọn nhiều (`allowsMultipleSelection`, `selectionLimit` = số chỗ còn lại). Ảnh từ thư viện mặc định `kind = other`, đổi thành `receipt`/`transfer` nếu OCR nhận ra (xem mục Gợi ý).

Sticker mới "dán" vào ảnh chính bằng animation nhỏ (phóng 1,15 → 1, xoay về góc nghiêng). Với `useReducedMotion` ([`motion.tsx`](../../apps/expo/features/ui/motion.tsx)) chỉ fade 150 ms.

**J2 — Hóa đơn dài (chụp liên tiếp).** Có hai lối vào: chip chế độ **Ảnh · Hóa đơn dài** ngay trên nút chụp ở camera, hoặc "Chụp hóa đơn dài" trong review.

- Mỗi lần bấm chụp thêm một đoạn; khay đoạn ở dưới hiện `1 2 3…`, bỏ đoạn cuối bằng nút "Bỏ đoạn cuối".
- Mép trên khung ngắm hiện dải mờ là 15% phía dưới của đoạn trước, kèm chữ "Khớp mép này với đoạn trước" để chồng lấn khi chụp. Không bắt buộc khớp.
- Nút **Xong (3)** về review. Nếu vào từ camera (chưa có ảnh chính), hỏi trên review: ảnh chính trống, CTA "Chụp ảnh khoảnh khắc" (giống J3); người dùng có thể bỏ qua.
- Các đoạn thành một nhóm `receipt` (cùng `groupId`, theo thứ tự chụp), hiển thị là **một** sticker biên lai xé dài có nhãn `1/3`, chỉ chiếm một chỗ sticker. Trong trình xem, nhóm hiển thị liền nhau theo chiều dọc ("Xem liền") để đọc như một tờ.
- Mỗi đoạn tính vào giới hạn 5 ảnh đính kèm; camera tắt nút chụp khi hết chỗ và nói rõ "Đã đủ 5 ảnh đính kèm".

**J3 — Nhận ảnh chuyển khoản từ app ngân hàng.** Thay đổi so với [05](./05-share-intake.md): ảnh chia sẻ vào review làm **ảnh đính kèm `transfer`**, không làm ảnh chính.

- Ảnh chính để trống, hiện nền giấy theo màu danh mục với sticker chuyển khoản lớn ở giữa. Ngay dưới ảnh là thẻ "Thêm ảnh khoảnh khắc?" với hai nút **Chụp ảnh**, **Chọn ảnh** và dòng nhỏ "Hoặc lưu luôn, Billet dùng nền giấy". Nút không đặt trên ảnh để không tranh chỗ với sticker và overlay.
- Người dùng có thể lưu ngay. Khoản chi không có ảnh chính hiển thị nền giấy (gradient `colors.sage → colors.butter` hoặc màu danh mục, như `PhotoFallback` ở [`expense-detail-screen.tsx`](../../apps/expo/features/expense/screens/expense-detail-screen.tsx)), sticker chuyển khoản vẫn bấm được.
- "Đặt làm ảnh chính" luôn có trong sheet ảnh nếu người dùng thật sự muốn ảnh chụp màn hình làm nền.
- Đang soạn một khoản chi mà nhận ảnh chia sẻ mới: hộp thoại ba lựa chọn **Đính kèm vào khoản này** / **Tạo khoản mới** (đi theo quy tắc xung đột hiện có của 05) / **Bỏ ảnh mới**. Hết chỗ đính kèm thì ẩn lựa chọn đầu.

**J4 — Đổi ảnh chính.** Chạm thumbnail trong khay → sheet **Ảnh 2 / 4** → **Đặt làm ảnh chính**. Ảnh chính cũ thành ảnh đính kèm `kind = photo`, kiểu polaroid, nằm vào vị trí của ảnh vừa được nâng. Animation hoán đổi chỗ hai ảnh; reduced motion thì crossfade. Vị trí sticker tùy chỉnh (P2) của ảnh được nâng bị bỏ; ảnh bị hạ dùng bố cục tự động.

**J5 — Sắp xếp, xóa.** Trong khay: nhấn giữ rồi kéo để đổi thứ tự (ảnh chính luôn đứng đầu, kéo vào ô đầu tương đương "Đặt làm ảnh chính"). Sheet ảnh có **Đưa lên trước**, **Đưa ra sau**, **Xóa ảnh**. Xóa trong bản nháp không hỏi lại mà hiện snackbar "Đã xóa ảnh · Hoàn tác" 5 giây. Xóa ảnh chính: ảnh đính kèm đầu tiên không tự lên thay; ảnh chính trở về trạng thái trống như J3, để người dùng chủ động chọn.

**J6 — Sửa khoản chi đã lưu.** Màn sửa ([`expense-edit-form.tsx`](../../apps/expo/features/expense/components/expense-edit-form.tsx)) nhận khay ảnh giống review. Thêm, xóa, đổi thứ tự, đổi kiểu chỉ áp dụng khi bấm Lưu, cùng `version` của khoản chi (FR-08: dữ liệu đổi đồng thời phải có thông báo). Ảnh mới được upload trước, nên Lưu chỉ gửi một request đổi danh sách ảnh. Không tự chạy lại nhận diện cho khoản đã lưu ([03](./03-photo-expense-suggestion.md) không PATCH expense đã lưu); ảnh đính kèm thêm khi sửa chỉ chạy OCR và hiện gợi ý dạng chip, không tự điền.

#### Màn hình và trạng thái

| #   | Màn hình                | Nội dung chính                                                                                                                                                                                | File chịu ảnh hưởng                                                                     |
| --- | ----------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| 1   | Camera                  | Chip chế độ **Ảnh · Hóa đơn dài**; `mode=attach` đổi tiêu đề và đích quay về; khay đoạn và dải khớp mép ở chế độ hóa đơn dài                                                                  | `quick-capture-screen.tsx`, `app/capture.tsx` (param)                                   |
| 2   | Review                  | Ảnh chính + sticker; khay ảnh dưới ảnh; sheet ảnh; trạng thái upload từng ảnh; nhãn nguồn gợi ý chỉ rõ ảnh nào ("Từ chuyển khoản · ảnh 2")                                                    | `capture-review-screen.tsx`, `photo-expense-editor.tsx`, `suggestion-chip.tsx`          |
| 3   | Thẻ nhật ký             | 2 ô sticker (ô cuối thành `+N` khi dư); ảnh chính trống dùng nền giấy                                                                                                                         | `expense-ticket.tsx`, `journal-screen.tsx`                                              |
| 4   | Chi tiết khoản chi      | 3 ô sticker (ô cuối thành `+N` khi dư); hàng **Ảnh đính kèm (5) ›** trong thẻ chi tiết mở trình xem từ ảnh 2                                                                                  | `expense-detail-screen.tsx`, `expense-detail-row.tsx`                                   |
| 5   | Trình xem toàn màn hình | Nền `colors.camera`; pager ngang qua mọi ảnh; nhóm hóa đơn dài cuộn dọc; thanh trên "2/4 · Chuyển khoản" + nút Đóng; dải thumbnail dưới; trong ngữ cảnh sửa có nút **Tùy chỉnh** mở sheet ảnh | mới: `features/expense/screens/photo-viewer-screen.tsx`, route `app/photos.tsx` (modal) |
| 6   | Sheet ảnh               | Preview; `kind` (Hóa đơn · Chuyển khoản · Khác); kiểu sticker (5 mẫu, xem trực tiếp trên ảnh chính phía trên sheet); Đặt làm ảnh chính; Đưa lên trước/ra sau; Xóa ảnh                         | mới: `features/expense/components/attachment-sheet.tsx`                                 |
| 7   | Lịch                    | Không vẽ sticker trên thumbnail vuông; chỉ huy hiệu nhỏ icon `paperclip` + số ảnh ("3") ở góc nếu có ảnh đính kèm                                                                             | `calendar-screen.tsx`                                                                   |

Trạng thái phải có (đều có trong mockup):

| Trạng thái            | Hành vi                                                                                                                                                                                                 |
| --------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Không có ảnh đính kèm | Như hôm nay. Review có ô **＋ Thêm ảnh** nét đứt trong khay và gợi ý một lần "Thêm hóa đơn hoặc chuyển khoản làm sticker" (ẩn sau khi người dùng dùng tính năng hoặc đóng gợi ý)                        |
| 1 ảnh đính kèm        | Một sticker ở ô 1 (trên phải)                                                                                                                                                                           |
| Nhiều ảnh             | Thẻ nhật ký có 2 ô sticker, chi tiết/review có 3 ô. Khi số ảnh đính kèm vượt số ô, ô cuối thành chồng thẻ `+N` (ví dụ 5 ảnh ở chi tiết: 2 sticker + `+3`). Chạm chồng mở trình xem ở ảnh đầu tiên bị ẩn |
| Đầy (5 ảnh đính kèm)  | Ô ＋ đổi thành "Đã đủ 5 ảnh" (disabled, có nhãn đọc màn hình); picker giới hạn `selectionLimit`                                                                                                         |
| Đang upload           | Sticker và thumbnail có vòng tiến độ nhỏ; nút Lưu vẫn bấm được. Bấm Lưu khi còn ảnh đang upload thì nút hiện "Đang tải ảnh 2/4…" (như `saveStage` hiện tại)                                             |
| Upload lỗi            | Sticker có huy hiệu `!` nền `danger` + viền; thumbnail ghi "Lỗi · Thử lại". Bấm Lưu: hỏi **Thử lại** / **Lưu không kèm ảnh lỗi** / **Ở lại**. Ảnh chính lỗi thì chỉ có Thử lại hoặc Ở lại               |
| Offline               | Băng nhỏ dưới header "Đang offline · Ảnh giữ trên máy". Thêm/xóa/sắp xếp vẫn chạy cục bộ; Lưu báo lỗi như hiện tại (chưa có hàng đợi offline), bản nháp giữ trong phiên (NFR-02)                        |
| Đang tải ảnh đã lưu   | Sticker hiện khung đúng kiểu với nền `colors.chip` nhấp nháy nhẹ (tắt khi reduced motion); vẫn chạm mở được                                                                                             |
| Tải ảnh đã lưu lỗi    | Sticker hiện icon ảnh hỏng, không ẩn đi (để tổng số ảnh không đổi); trình xem có nút "Tải lại"                                                                                                          |
| Ảnh chính trống       | Nền giấy theo danh mục, sticker đầu tiên lớn ở giữa trên; trong review có hai CTA trên ảnh                                                                                                              |

#### Kiểu sticker

Năm kiểu, vẽ bằng `View`/`react-native-svg` quanh ảnh thumbnail (không chỉnh sửa ảnh). Mỗi kiểu chỉ là khung; ảnh bên trong luôn `cover` theo tỉ lệ khung kiểu đó.

| Kiểu `stickerStyle` | Mô tả                                                                                                  | Tỉ lệ khung | Mặc định cho         |
| ------------------- | ------------------------------------------------------------------------------------------------------ | ----------- | -------------------- |
| `polaroid`          | Viền trắng `colors.card`, đáy dày hơn, một miếng băng dính washi `peachSoft` bán trong suốt ở mép trên | 4:5         | `photo`, `other`     |
| `torn`              | Giấy biên lai, mép dưới răng cưa xé; với nhóm hóa đơn dài thì cao hơn và có nhãn `1/3`                 | 3:5 (dài)   | `receipt`            |
| `card`              | Thẻ bo tròn 14 pt, bóng `cardShadow`, viền trắng 3 pt; trông như màn hình điện thoại thu nhỏ           | 9:16        | —                    |
| `stamp`             | Tem thư: mép răng cưa tròn, viền trong; con dấu tròn "ĐÃ CHUYỂN" mờ ở góc, chỉ đè lên viền tem         | 4:5         | `transfer`           |
| `ticket`            | Cuống vé: hai khuyết tròn hai bên và đường đục lỗ, cùng ngôn ngữ vé ở [06](./06-friends-bill-split.md) | 5:4 (ngang) | — (vé xe, vé gửi xe) |

- **Góc nghiêng** không phải một kiểu mà là thuộc tính của mọi kiểu: bố cục tự động gán góc theo ô (bảng dưới) cộng lệch ±2° suy từ hash `id` của ảnh, nên ổn định giữa các lần render và thiết bị.
- **Chọn kiểu:** trong sheet ảnh, hàng 5 mẫu (radio group), chọn là thấy ngay trên ảnh chính phía trên sheet. Không có bước "áp dụng".
- **Mặc định theo `kind`:** lưu `stickerStyle = null` nghĩa là "theo mặc định của `kind`". Đổi `kind` thì kiểu mặc định đổi theo; chỉ khi người dùng chọn tay kiểu mới được lưu cố định. Nhờ vậy đổi bảng mặc định sau này áp dụng được cho khoản cũ.

#### Quy tắc bố cục sticker

Mọi tọa độ chuẩn hóa theo **khung hiển thị 3:4 của ảnh chính** (`expensePhotoAspectRatio`), không theo pixel của file ảnh: ảnh chính luôn `cover` vào khung 3:4 nên khung này giống nhau trên thẻ nhật ký, chi tiết, review, mọi cỡ màn hình và web. Gốc `(0,0)` ở góc trên trái, `(1,1)` ở góc dưới phải.

**Kích thước:** chiều rộng sticker = `0.26 × chiều rộng khung` ở chi tiết/review (~89 pt trên khung 343 pt), `0.30` ở thẻ nhật ký (~66 pt trên thẻ 220 pt, theo `expenseCardWidth`). Tối thiểu 56 pt hiển thị; vùng chạm mở rộng bằng `hitSlop` để đạt ≥ 44 × 44 pt. Ảnh chính trống: sticker đầu rộng `0.55`.

**Ô tự động** (tâm sticker, góc nghiêng):

| Ô   | Tâm `(x, y)`   | Góc   | Dùng ở             |
| --- | -------------- | ----- | ------------------ |
| 1   | `(0.77, 0.17)` | `+6°` | mọi nơi            |
| 2   | `(0.23, 0.21)` | `−5°` | mọi nơi            |
| 3   | `(0.79, 0.44)` | `−3°` | chi tiết và review |

Thứ tự ảnh đính kèm quyết định ô. Ô cuối hiển thị được trở thành chồng `+N` khi số sticker vượt số ô (thẻ nhật ký: 2; chi tiết/review: 3). Nhóm hóa đơn dài chiếm một ô.

**Vùng an toàn** — tâm sticker bị kẹp (clamp) vào vùng cho phép, mép sticker phải cách mép khung ≥ 4%:

- Cấm vùng dưới `y > 1 − h_overlay`, trong đó `h_overlay` là chiều cao thực đo của `PhotoOverlaySurface` (tiêu đề 1–2 dòng, số tiền, danh mục) cộng 8 pt. Tiêu đề xuống hai dòng thì sticker tự lùi lên.
- Cấm vùng nhãn trên ảnh: `SuggestionPending`/`SourceBadge` ở review, nhãn "từ Linh" của [06](./06-friends-bill-split.md), nút zoom. Mỗi nhãn đăng ký một hình chữ nhật cấm qua context của lớp sticker.
- Ở review, khi bàn phím mở và `PhotoExpenseEditor` đang focus, sticker mờ còn 35% và không nhận chạm để không vướng ô nhập.

**Di chuyển/đổi cỡ (P2, không có ở MVP):** người dùng bật **Sắp xếp sticker** trong sheet ảnh. Kéo để di chuyển, chụm hai ngón để đổi cỡ (`0.7–1.4` lần cỡ mặc định), xoay hai ngón trong `−15°…+15°`; sticker hút về ô gần nhất khi thả cách tâm ô dưới 6%; vùng cấm hiện viền đứt khi đang kéo. Đường không cử chỉ: trong sheet có bốn nút mũi tên (mỗi bước 4%), **Lớn hơn/Nhỏ hơn**, **Xoay trái/phải**, **Về vị trí tự động**. Trên web: phím mũi tên khi sticker đang focus ở chế độ sắp xếp.

**Lưu vị trí:** `placement = { x, y, scale, rotation } | null`, `x, y ∈ [0, 1]` là tâm theo khung 3:4, `scale` so với cỡ mặc định của màn hình đang vẽ, `rotation` theo độ. `null` = bố cục tự động (mặc định của MVP). Vị trí đã lưu là **ý muốn**, không phải mệnh lệnh: renderer vẫn kẹp vào vùng an toàn của màn hình đang vẽ, nên nội dung chính không bao giờ bị che dù overlay thay đổi. Thẻ nhật ký vẽ tối đa 2 sticker theo thứ tự, dùng `placement` nếu có, ô 2 nếu sticker thứ hai trùng chồng `+N`.

**Thứ tự lớp:** ảnh chính → sticker (sticker sau đè sticker trước, chồng `+N` trên cùng) → overlay gradient và nhãn chữ. Vùng an toàn bảo đảm sticker không chồng lên chữ; nếu vẫn chạm nhau do lỗi đo, chữ luôn thắng.

#### Trình xem toàn màn hình

- Mở bằng chạm sticker, chồng `+N`, hàng "Ảnh đính kèm" ở chi tiết, hoặc nút **Xem** trong sheet ảnh. Mở đúng ảnh được chạm; thứ tự là ảnh chính rồi ảnh đính kèm theo `position`.
- Vuốt ngang chuyển ảnh, chụm/chạm đúp để zoom (dùng lại `use-pinch-zoom.ts`), vuốt xuống để đóng. Nhóm hóa đơn dài là một trang cuộn dọc, các đoạn liền nhau với vạch răng cưa mảnh giữa đoạn.
- Không cần cử chỉ: nút **Đóng**, **Ảnh trước/Ảnh sau** (luôn hiện trên web và khi bật trình đọc màn hình, ẩn dần trên mobile), dải thumbnail chạm được. Trên web: `←`/`→`, `Esc`.
- Mở/đóng dùng shared-element nhẹ từ sticker (phóng ra, xoay về 0°); reduced motion thì fade.
- Ảnh trong trình xem tải bản đầy đủ qua `AuthenticatedImage` ([`authenticated-image.tsx`](../../apps/expo/features/api/authenticated-image.tsx)); sticker dùng cùng nguồn, cache theo `mediaAssetId`.

### Kiến trúc

| Thành phần               | Vị trí đề xuất                                                                                   | Trách nhiệm                                                                                                             |
| ------------------------ | ------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------- |
| Mô hình ảnh của bản nháp | `features/expense/photo-set-model.ts` (mới, hàm thuần)                                           | Thêm/xóa/sắp xếp/đổi ảnh chính, giới hạn 5, nhóm đoạn, `kind` mặc định theo lối vào; có unit test                       |
| Bố cục sticker           | `features/expense/sticker-layout.ts` (mới, hàm thuần)                                            | Ô tự động, hash góc nghiêng, kẹp vùng an toàn, gộp `+N`; dùng chung mọi màn hình, kể cả web                             |
| Lớp sticker              | `features/expense/components/sticker-layer.tsx`, `sticker-frame.tsx` (mới)                       | Vẽ 5 kiểu khung, đo overlay, đăng ký vùng cấm, accessibility                                                            |
| Khay ảnh và sheet ảnh    | `features/expense/components/photo-tray.tsx`, `attachment-sheet.tsx` (mới)                       | Quản lý ảnh ở review và màn sửa                                                                                         |
| Upload nền               | `features/expense/photo-uploads.ts` (mới)                                                        | Upload từng ảnh ngay khi vào khay, tối đa 2 song song, retry, hủy khi xóa ảnh; tách logic upload khỏi `save()` hiện tại |
| Trình xem                | `features/expense/screens/photo-viewer-screen.tsx`, `app/photos.tsx`                             | Route modal chỉ re-export như các route khác                                                                            |
| Nhận diện nhiều ảnh      | `features/suggestion` (`session.ts`, `merge.ts`, `receipt-parser.ts`, `use-photo-suggestion.ts`) | Thêm khái niệm nguồn ảnh vào candidate; ghép văn bản OCR của nhóm đoạn                                                  |
| Share intake             | `features/expense/shared-capture.tsx`, `features/share/share-model.ts`                           | Ảnh chia sẻ thành `transfer` đính kèm; quyết định thêm vào bản nháp đang soạn                                           |

Hướng phụ thuộc giữ như hiện tại: `journal` chỉ dùng public API của `features/expense` (`ExpenseTicket`, thêm `StickerLayer` nếu cần qua `index.ts`); `share` không biết `expense`. Lớp sticker không phụ thuộc `suggestion`.

### Luồng xử lý

```mermaid
sequenceDiagram
  participant U as Người dùng
  participant R as Review
  participant P as photo-set-model
  participant Up as photo-uploads
  participant S as suggestion
  participant API as Server
  U->>R: Chụp ảnh chính
  R->>S: prepareSuggestion(ảnh chính) như hiện tại
  U->>R: ＋ Thêm ảnh (camera / hóa đơn dài / thư viện / share)
  R->>P: add(ảnh, kind)
  R->>Up: upload(ảnh) nền
  R->>S: addSource(ảnh, kind) → OCR on-device
  S-->>R: candidate có sourceImage
  U->>R: Lưu
  R->>Up: chờ ảnh còn đang upload
  R->>API: POST /expenses { images[], ... , idempotencyKey }
  API-->>R: Expense { images[] }
```

1. Ảnh chính vẫn chạy pipeline 03 không đổi (OCR + Decision trong 8 giây).
2. Mỗi ảnh đính kèm khi vào khay: upload nền và (nếu `kind ≠ photo`) OCR on-device. Không gửi Decision cho ảnh đính kèm ở MVP.
3. Lưu: chờ upload còn dở (hiện tiến độ), sau đó một `POST /expenses` mang toàn bộ danh sách ảnh. Retry dùng cùng `idempotencyKey`; ảnh đã upload không upload lại (giữ `mediaAssetId` theo ảnh, như `uploadedMedia` hiện tại).
4. Hủy review: hủy upload đang chạy; media đã upload nhưng không gắn vào khoản chi hết hạn theo `expiresAt` của media ([`media-asset.entity.ts`](../../apps/server/src/modules/media/entities/media-asset.entity.ts)).

### Gợi ý và nhận diện hóa đơn

| Ảnh                      | OCR on-device | Decision (server) | Ghi chú                                                                                                      |
| ------------------------ | ------------- | ----------------- | ------------------------------------------------------------------------------------------------------------ |
| Ảnh chính                | Có            | Có                | Như 03; Decision chọn `imageType`, danh mục, choice cá nhân                                                  |
| Đính kèm `receipt`       | Có            | Không (MVP)       | Tổng tiền, ngày, cửa hàng                                                                                    |
| Đính kèm `transfer`      | Có            | Không (MVP)       | Số tiền đã chuyển và thời điểm chuyển là tín hiệu mạnh nhất; dùng fixture biên lai ngân hàng của 05          |
| Đính kèm `other`/`photo` | Không         | Không             | Ảnh từ thư viện được OCR một lần để đoán `kind`; nếu không có tiền/ngày thì giữ `other`, không tạo candidate |

- **Nguồn ảnh trong provenance:** candidate OCR mang thêm `sourceImageRef` (vị trí trong bản nháp, đổi thành `imageId` sau khi lưu). Nhãn nguồn hiện "Từ chuyển khoản · ảnh 2", "Từ hóa đơn · ảnh 3". Thứ tự ưu tiên đề xuất cho `amountMinor`: `user` > `ocr` của `transfer` > `ocr` của `receipt` (nhóm hoặc đơn) > `ocr` của ảnh chính > rule; `occurredAt`: `user` > `ocr transfer` > `ocr receipt` > thời điểm chụp. Lý do: chuyển khoản là số thực trả (đã gồm giảm giá, tip).
- **Mâu thuẫn:** hai nguồn cùng cấp cho số khác nhau (hai hóa đơn) thì không prefill, cả hai hiện là chip gợi ý trên thanh nhập. Hai hóa đơn khác cửa hàng là dấu hiệu người dùng gộp hai khoản; không tự cộng.
- **Hóa đơn dài:** OCR chạy từng đoạn; parser nhận văn bản ghép theo thứ tự đoạn, bỏ dòng trùng ở chỗ chồng lấn (so khớp ≤ 5 dòng cuối đoạn trước với ≤ 5 dòng đầu đoạn sau sau khi chuẩn hóa khoảng trắng). Từ khóa tổng (`TỔNG CỘNG`, `THANH TOÁN`) thường ở đoạn cuối, nên đoạn cuối được chấm điểm cao hơn khi có nhiều ứng viên. Không ghép ảnh.
- **Thời gian:** ảnh đính kèm thêm vào sau khi người dùng đã sửa (draft `locked`) chỉ tạo chip, không thay giá trị (BR-06). Cửa sổ 8 giây của 03 áp dụng riêng cho mỗi ảnh tính từ khi ảnh vào khay; ảnh đính kèm có generation con trong cùng phiên, `merge` idempotent theo `(generation, candidateId)`.
- **Quyền riêng tư:** OCR on-device không gửi ảnh đi. Tắt "Gợi ý tự động" thì không OCR ảnh đính kèm. Không log văn bản OCR (như 03, 05).
- **Sau này (P2):** Decision nhận tối đa 3 ảnh trong một request (ảnh chính + 2 bằng chứng) để chọn danh mục tốt hơn khi ảnh chính là món ăn. Cần benchmark chi phí/latency trước.

### Quy tắc và trạng thái

- Tối đa **1 ảnh chính + 5 ảnh đính kèm** mỗi khoản chi; ảnh chính có thể trống khi có ít nhất một ảnh đính kèm. Khoản chi không ảnh vẫn hợp lệ (FR-02).
- `position` liên tục `0…n`; `0` là ảnh chính nếu `isMain`. Nhóm đoạn hóa đơn có `position` liền nhau và cùng `groupId`.
- Thay đổi danh sách ảnh của khoản đã lưu là một thao tác nguyên tử theo `version` (không có trạng thái nửa vời: hoặc toàn bộ danh sách mới, hoặc cũ).
- BR-11 không đổi: "số khoảnh khắc" đếm khoản chi, không đếm ảnh.
- Sticker là dữ liệu hiển thị; xóa sticker là xóa ảnh đính kèm khỏi khoản chi.

### Accessibility

- **Sticker trên chi tiết/review:** mỗi sticker `accessibilityRole="imagebutton"` (web: `button`), nhãn "Ảnh đính kèm 2 trên 4, chuyển khoản. Chạm hai lần để xem toàn màn hình". Chồng `+N`: "Thêm 2 ảnh đính kèm. Mở trình xem". Ảnh đang upload thêm trạng thái `busy`; lỗi đọc "Tải ảnh lỗi".
- **Thẻ nhật ký:** thẻ là một `button`; không lồng nút. Sticker bị ẩn khỏi cây trợ năng, nhãn thẻ thêm "kèm 3 ảnh", và thẻ có `accessibilityActions` **Xem ảnh đính kèm** mở trình xem. Người dùng cảm ứng vẫn chạm thẳng sticker.
- **Thứ tự đọc:** ảnh chính → tiêu đề/số tiền/danh mục → sticker theo `position` → khay ảnh.
- **Mọi cử chỉ có nút:** kéo sắp xếp → Đưa lên trước/ra sau; vuốt trong trình xem → Ảnh trước/sau (và `adjustable` với `increment/decrement` cho pager); nhấn giữ sticker → chạm thumbnail trong khay; vuốt xuống đóng → nút Đóng; chụm zoom → chạm đúp hoặc nút **Phóng to** trên web.
- **Tương phản:** khung sticker trắng `colors.card` tách sticker khỏi ảnh bất kể nền; chữ `+N` và `1/3` màu `colors.text` trên `colors.card` (≈ 14:1); huy hiệu lỗi chữ trắng trên `#B3433C` (≈ 5,3:1). Không dùng chỉ màu để báo lỗi: luôn kèm icon `!` và chữ trong khay.
- **Reduced motion:** tắt animation dán sticker, shared-element của trình xem, nhấp nháy khi tải, hoán đổi ảnh chính; dùng fade ≤ 150 ms. Góc nghiêng tĩnh vẫn giữ (không phải chuyển động).
- **Vùng chạm** ≥ 44 pt; khay ảnh thumbnail 56 × 56 pt.
- **Thông báo:** thêm/xóa ảnh gọi `announceForAccessibility` ("Đã thêm ảnh đính kèm, 3 trên 5"; "Đã xóa ảnh, có thể hoàn tác").

## 3. Contract và dữ liệu

> **Đề xuất cho team server, chưa chốt.** Tên field là gợi ý; OpenAPI là nguồn chuẩn khi triển khai. Không trả entity database cho client; client chỉ thấy DTO dưới đây.

### API / Event

`ExpenseImageDto` (response):

```ts
type ExpenseImageKind = 'photo' | 'receipt' | 'transfer' | 'other'
type StickerStyle = 'polaroid' | 'torn' | 'card' | 'stamp' | 'ticket'

type ExpenseImageDto = {
  id: string
  mediaAssetId: string
  isMain: boolean
  position: number // 0..5, liên tục
  kind: ExpenseImageKind
  groupId: string | null // nhóm đoạn hóa đơn dài
  stickerStyle: StickerStyle | null // null = mặc định theo kind
  placement: { x: number; y: number; scale: number; rotation: number } | null // null = tự động
}
```

| Endpoint                   | Thay đổi đề xuất                                                                                                                                                                                                             |
| -------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `POST /expenses`           | Thêm `images?: ExpenseImageInput[]` (`mediaAssetId`, `isMain`, `kind`, `groupId?` do client sinh, `stickerStyle?`, `placement?`; thứ tự mảng là `position`). Không gửi `images` thì `mediaAssetId` cũ hoạt động như hiện tại |
| `GET /expenses`, `/:id`    | Thêm `images: ExpenseImageDto[]` (≤ 6 phần tử, đủ cho thẻ nhật ký vẽ sticker không cần request thêm). Giữ `mediaAssetId` = ảnh chính (null nếu ảnh chính trống) cho client cũ                                                |
| `PUT /expenses/:id/images` | Thay toàn bộ danh sách ảnh theo `version` của khoản chi; `409` khi lệch version. Dùng cho sửa (J6), đổi ảnh chính, sắp xếp, đổi kiểu                                                                                         |
| `PATCH /expenses/:id`      | Không đổi; các trường ảnh không đi qua đây để tránh hai đường sửa                                                                                                                                                            |
| Create/update expense (03) | `fieldProvenance[field]` thêm `imageId?` (sau lưu) để biết candidate OCR đến từ ảnh nào                                                                                                                                      |

Validate phía server:

- Tối đa 6 ảnh; tối đa một ảnh `isMain = true` và ảnh đó phải có `position = 0`. Danh sách không có ảnh `isMain` là hợp lệ (ảnh chính trống), khi đó tối đa 5 ảnh.
- Mỗi `mediaAssetId` thuộc cùng người dùng (BR-01), là ảnh, đã upload xong, chưa gắn vào khoản chi khác; không trùng trong một danh sách. Lỗi trả `400` kèm `code` riêng (`image_limit_exceeded`, `media_not_owned`, `media_not_ready`, `media_in_use`).
- `placement`: `x, y ∈ [0,1]`, `scale ∈ [0.7, 1.4]`, `rotation ∈ [-15, 15]`; ngoài khoảng thì `400`, không tự kẹp (client mới là nơi kẹp theo vùng an toàn).
- `stickerStyle`, `kind` là enum; giá trị lạ từ client mới hơn bị từ chối, giá trị lạ trong response thì client cũ hiển thị bằng mặc định (`polaroid`).
- Idempotency theo `idempotencyKey` hiện có của `POST /expenses` bao gồm cả `images`.

Compatibility: client cũ chỉ đọc `mediaAssetId` và vẫn thấy ảnh chính. Khoản chi ảnh chính trống có `mediaAssetId = null`, client cũ hiện như khoản không ảnh. Không có event realtime mới; event cập nhật expense hiện có mang theo `images` nếu payload đã chứa expense.

### Dữ liệu

Đề xuất bảng `expense_images` thuộc module `expense`: `id`, `expenseId` (FK, xóa theo expense), `userId`, `mediaAssetId` (unique — một media chỉ gắn một ảnh), `isMain`, `position`, `kind`, `groupId`, `stickerStyle`, `placementX/Y/Scale/Rotation` (nullable), `createdAt`. Unique `(expenseId, position)`; partial unique `(expenseId) WHERE isMain`.

- Migration: mỗi expense có `media_asset_id` sinh một dòng `isMain = true, position = 0, kind = 'photo'`. Giữ cột `expenses.media_asset_id` một thời gian, đồng bộ bằng service khi ghi, để client cũ đọc được; bỏ sau khi mọi client dùng `images`.
- Xóa khoản chi xóa dòng `expense_images` và chuyển media sang trạng thái chờ dọn như hiện tại. Xóa một ảnh khỏi danh sách cũng thả media đó.
- Export CSV (BR-14) không kèm ảnh; có thể thêm cột "số ảnh" nếu Product muốn.
- Ảnh đính kèm, nhất là `transfer`, chứa họ tên và số tài khoản: cùng mức riêng tư với ảnh chính (NFR-04), không public URL, không log.

## 4. Vận hành

- **Dung lượng và chi phí:** tối đa 6 ảnh × ≤ `MEDIA_MAX_FILE_SIZE_BYTES`. Đề xuất ảnh đính kèm từ camera nén như ảnh chính (`quality 0.85`), ảnh share/thư viện chuẩn hóa JPEG cạnh dài ≤ 3000 px như 05. Theo dõi số ảnh trung bình mỗi khoản và dung lượng mỗi người dùng trước khi mở rộng giới hạn.
- **Upload nền trước khi lưu:** ảnh rời thiết bị trước khi người dùng bấm Lưu (khác hiện tại, upload khi Lưu). Media chưa gắn hết hạn theo `expiresAt`; cần xác nhận job dọn media `pending`/chưa gắn đang chạy và thời hạn phù hợp chính sách NFR-07.
- **Hiệu năng hiển thị:** nhật ký vẽ tối đa 2 sticker mỗi thẻ, ảnh sticker tải bản đầy đủ qua cache hiện có; nếu đo thấy chậm trên máy tầm trung, đề xuất server cung cấp thumbnail (ngoài phạm vi MVP). OCR ảnh đính kèm chạy tuần tự, không song song với OCR ảnh chính, để không giật UI.
- **Observability:** đếm (không nội dung) số ảnh đính kèm khi lưu, tỉ lệ upload lỗi, tỉ lệ dùng hóa đơn dài, tỉ lệ đổi ảnh chính, tỉ lệ chấp nhận gợi ý theo nguồn ảnh.

## 5. Quyết định kỹ thuật

| Quyết định                                                    | Lý do                                                                                                                       | Đánh đổi / phương án khác                                                                                   |
| ------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- |
| Sticker vẽ lúc hiển thị, không ghép vào ảnh                   | Ảnh gốc nguyên vẹn cho OCR, trình xem và export; đổi kiểu/vị trí không phải upload lại                                      | Mỗi nền tảng phải tự vẽ khung; giải quyết bằng `sticker-layout.ts` thuần và bảng kiểu cố định               |
| Tọa độ chuẩn hóa theo khung 3:4, không theo pixel ảnh         | Khung 3:4 là bất biến của app ([`media.ts`](../../apps/expo/features/ui/media.ts)); ảnh `cover` nên pixel ảnh không ổn định | Nếu sau này đổi tỉ lệ khung, cần quy đổi; ghi tỉ lệ khung vào contract nếu điều đó xảy ra                   |
| MVP chỉ bố cục tự động, kéo thả ở P2                          | Phần lớn giá trị đến từ việc có sticker; kéo thả cần thêm gesture, a11y và test vùng an toàn trên nhiều màn hình            | Người dùng chưa tự đặt được; contract đã có `placement` nên P2 không cần đổi API                            |
| `stickerStyle = null` nghĩa là mặc định theo `kind`           | Đổi bảng mặc định áp dụng cho dữ liệu cũ; ít dữ liệu thừa                                                                   | Client phải biết bảng mặc định; giữ bảng trong `sticker-layout.ts`, server không cần biết                   |
| Ảnh chia sẻ thành đính kèm `transfer`, ảnh chính có thể trống | Đúng yêu cầu "ảnh chuyển khoản làm ảnh chính thì khô khan"; nền giấy giữ thẻ nhật ký vẫn đẹp                                | Thay đổi hành vi 05 đang chạy local; người muốn ảnh chụp màn hình làm nền phải bấm thêm "Đặt làm ảnh chính" |
| Hóa đơn dài là nhiều ảnh cùng `groupId`, không ghép ảnh       | Ghép ảnh trên thiết bị dễ lệch, tốn bộ nhớ; OCR theo đoạn đủ để đọc tổng tiền                                               | Trình xem phải tự xếp liền; ảnh lệch chồng lấn vẫn đọc được bằng cách cuộn                                  |
| Upload nền từng ảnh khi vào khay                              | 6 ảnh upload lúc Lưu làm Lưu chậm rõ rệt (NFR-03); upload nền không khóa nhập (NFR-02)                                      | Ảnh rời máy sớm hơn; ảnh bị bỏ tốn băng thông và dựa vào dọn media hết hạn                                  |
| `PUT /expenses/:id/images` thay toàn bộ danh sách             | Một đường sửa, nguyên tử theo `version`; client gửi đúng thứ nó đang hiển thị                                               | Payload lớn hơn PATCH từng ảnh, nhưng tối đa 6 phần tử                                                      |
| Decision chỉ chạy trên ảnh chính ở MVP                        | Giữ chi phí và latency của 03; OCR on-device đã lấy được số tiền từ biên lai                                                | Ảnh chính là món ăn thì danh mục kém chính xác hơn; P2 thử Decision nhiều ảnh                               |

## 6. Kiểm chứng và triển khai

### Kiểm chứng

Dự kiến, chưa chạy:

- **Unit (Vitest):** `photo-set-model` (giới hạn 5, đổi ảnh chính, xóa ảnh chính → trống, nhóm đoạn chiếm một ô, sắp xếp liên tục); `sticker-layout` (ô theo số lượng và màn hình, `+N`, hash góc ổn định, kẹp vùng an toàn khi overlay cao lên, `placement` ngoài vùng bị kẹp); merge với `sourceImageRef` (ưu tiên `transfer` > `receipt`, mâu thuẫn không prefill, ảnh thêm sau khi `locked`); parser ghép đoạn bỏ dòng trùng với fixture hóa đơn dài 3 đoạn.
- **Integration server:** giới hạn 6 ảnh, media của người khác, media đã gắn, `PUT` lệch `version`, migration giữ ảnh cũ, client cũ vẫn đọc `mediaAssetId`, idempotency khi retry có `images`.
- **Thiết bị:** iPhone và Android tầm trung, cỡ chữ lớn nhất, VoiceOver/TalkBack: đi hết J1–J6 không dùng cử chỉ; sticker không đè tiêu đề hai dòng; web export hiển thị cùng vị trí sticker với mobile ở cùng dữ liệu.

| Kịch bản                                                  | Kết quả mong đợi                                            |
| --------------------------------------------------------- | ----------------------------------------------------------- |
| Chụp món ăn, thêm 1 hóa đơn, lưu                          | Thẻ nhật ký có 1 sticker biên lai xé; chạm mở đúng hóa đơn  |
| Hóa đơn dài 3 đoạn, tổng ở đoạn 3                         | Một sticker `1/3`; số tiền gợi ý "Từ hóa đơn · ảnh 2–4"     |
| Chia sẻ biên lai ngân hàng, không chọn ảnh chính, lưu     | Thẻ nền giấy với sticker tem; số tiền và giờ từ biên lai    |
| 5 ảnh đính kèm                                            | Nhật ký: 1 sticker + `+4`; chi tiết: 2 sticker + `+3`       |
| Một ảnh upload lỗi, bấm Lưu, chọn "Lưu không kèm ảnh lỗi" | Một khoản chi, thiếu đúng ảnh lỗi; không có khoản trùng     |
| Mất mạng khi Lưu rồi thử lại                              | Chỉ một khoản chi (FR-06, BR-07)                            |
| Hai thiết bị cùng sửa ảnh của một khoản                   | Thiết bị sau nhận `409` và thông báo dữ liệu đã đổi (FR-08) |

### Triển khai

1. **Server:** bảng `expense_images`, migration từ `media_asset_id`, `images` trong create/read, `PUT /expenses/:id/images`, cập nhật OpenAPI và [backend](./01-backend.md). Client cũ không bị ảnh hưởng.
2. **Expo MVP:** `photo-set-model`, `sticker-layout`, lớp sticker (5 kiểu, bố cục tự động), khay + sheet ảnh, upload nền, trình xem, thẻ nhật ký/chi tiết, camera `mode=attach` và hóa đơn dài, share intake thành `transfer`, OCR ảnh đính kèm với `sourceImageRef`. Bật sau cờ `features` của snapshot ([03](./03-photo-expense-suggestion.md)) để tắt được mà không phát hành lại.
3. **P2:** kéo/đổi cỡ/xoay sticker (đã có chỗ trong contract), Decision nhiều ảnh, nhận nhiều ảnh trong một lần chia sẻ (`ACTION_SEND_MULTIPLE`), thumbnail server, web `apps/web` hiển thị sticker.

Rollback: tắt cờ → review quay về một ảnh; khoản chi đã có nhiều ảnh vẫn hiển thị ảnh chính qua `mediaAssetId`, ảnh đính kèm còn nguyên trên server.

## 7. Vấn đề chưa chốt

| Vấn đề                                                                                         | Đề xuất mặc định                                                                                            | Điều kiện chốt                                |
| ---------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- | --------------------------------------------- |
| BRD: FR-05 đang ghi "một ảnh mỗi khoản ở MVP"; FR-19 coi ảnh chia sẻ là ảnh của khoản chi      | Sửa FR-05 thành "một ảnh chính và tối đa 5 ảnh đính kèm"; FR-19 thêm "ảnh chia sẻ vào làm ảnh đính kèm"     | Product duyệt trước khi bắt đầu Expo MVP      |
| Giới hạn 5 ảnh đính kèm có đủ không (hóa đơn siêu thị rất dài + chuyển khoản)?                 | 5; theo dõi tỉ lệ chạm giới hạn trong pilot                                                                 | Sau pilot nội bộ                              |
| Ảnh chia sẻ luôn vào làm đính kèm, hay chỉ khi OCR nhận ra là chuyển khoản?                    | Luôn làm đính kèm `transfer` (đoán được, không phụ thuộc OCR); người dùng đổi `kind` hoặc đặt làm ảnh chính | Product chọn; ảnh hưởng hành vi 05 đang có    |
| Khoản chi chỉ có ảnh đính kèm (ảnh chính trống) có được coi là "có ảnh" ở lịch/thống kê không? | Lịch dùng sticker đầu làm ảnh đại diện vuông; "có ảnh" = có ít nhất một ảnh                                 | Product chốt cùng FR-10                       |
| Có cho kéo thả sticker ở MVP không?                                                            | Không; P2                                                                                                   | Product chọn sau khi xem mockup               |
| Upload nền trước khi Lưu có chấp nhận được về quyền riêng tư (biên lai ngân hàng)?             | Chấp nhận, kèm dọn media chưa gắn trong 24 giờ và ghi rõ trong chính sách NFR-07                            | Product và người phụ trách chính sách dữ liệu |
| Kiểu `ticket` có cần ở MVP không (chưa có `kind` mặc định)?                                    | Có, vì rẻ và hợp với vé gửi xe/vé tàu; nếu cần cắt phạm vi thì bỏ trước tiên                                | Product chọn                                  |

## 8. Tham chiếu

- [Business Requirements](../business-requirements.md): FR-02, FR-03, FR-05, FR-06, FR-08, FR-19, BR-01, BR-06, BR-07, BR-11, BR-14, NFR-02, NFR-03, NFR-04, NFR-06, NFR-07.
- [Technical Design — Gợi ý chi tiêu từ ảnh](./03-photo-expense-suggestion.md), [Nhận ảnh chia sẻ](./05-share-intake.md), [Bạn bè và chia bill](./06-friends-bill-split.md) (ngôn ngữ cuống vé), [Backend](./01-backend.md).
- [Bảng màu](../brand/colors.md), [Logo](../brand/logo.md).
- Source chịu ảnh hưởng: [`quick-capture-screen.tsx`](../../apps/expo/features/expense/screens/quick-capture-screen.tsx), [`capture-review-screen.tsx`](../../apps/expo/features/expense/screens/capture-review-screen.tsx), [`expense-detail-screen.tsx`](../../apps/expo/features/expense/screens/expense-detail-screen.tsx), [`expense-edit-form.tsx`](../../apps/expo/features/expense/components/expense-edit-form.tsx), [`expense-ticket.tsx`](../../apps/expo/features/expense/components/expense-ticket.tsx), [`photo-expense-overlay.tsx`](../../apps/expo/features/expense/components/photo-expense-overlay.tsx), [`photo-expense-editor.tsx`](../../apps/expo/features/expense/components/photo-expense-editor.tsx), [`capture-flow.tsx`](../../apps/expo/features/expense/capture-flow.tsx), [`shared-capture.tsx`](../../apps/expo/features/expense/shared-capture.tsx), [`journal-screen.tsx`](../../apps/expo/features/journal/screens/journal-screen.tsx), [`calendar-screen.tsx`](../../apps/expo/features/journal/screens/calendar-screen.tsx), [`share-model.ts`](../../apps/expo/features/share/share-model.ts), [`features/suggestion`](../../apps/expo/features/suggestion), [`media.ts`](../../apps/expo/features/ui/media.ts), [`motion.tsx`](../../apps/expo/features/ui/motion.tsx), [`blur-header.tsx`](../../apps/expo/features/ui/blur-header.tsx), [`types.ts`](../../apps/expo/features/api/types.ts), [expense DTO](../../apps/server/src/modules/expense/dto.ts), [media asset entity](../../apps/server/src/modules/media/entities/media-asset.entity.ts).
