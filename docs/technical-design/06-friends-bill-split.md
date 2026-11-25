# Technical Design — Bạn bè và chia bill

| Thông tin  | Giá trị                                                                        |
| ---------- | ------------------------------------------------------------------------------ |
| Phạm vi    | Server (`friend`, `bill-split`, thay đổi nhỏ ở `expense`), Expo; web tối thiểu |
| Trạng thái | Đề xuất; chờ Product chốt phạm vi                                              |
| Cập nhật   | 2026-11-12                                                                     |
| Issue      | [DEV-72](https://linear.app/devtvn/issue/DEV-72)                               |
| Mockup     | [06-friends-bill-split-mockup.html](./06-friends-bill-split-mockup.html)       |

## 1. Tổng quan

### Bối cảnh

Billet hiện là nhật ký cá nhân: mọi dữ liệu thuộc một owner và mọi boundary kiểm owner ([backend](./01-backend.md)). Khi đi ăn nhóm, một người trả cả hóa đơn. Người trả phải ghi 600.000đ dù thực chi của họ chỉ 200.000đ; những người còn lại tự ghi tay phần mình; không ai có nơi theo dõi đã trả lại hay chưa.

[BRD](../business-requirements.md) mục 4 đang xếp "bạn bè" và "chia bill" vào **ngoài phạm vi ban đầu**. Thiết kế này chỉ triển khai sau khi Product đưa hai nhóm vào phạm vi và thêm mã FR (đề xuất ở mục 7).

### Mục tiêu và phạm vi

- **Bạn bè:** kết bạn bằng mã QR/link mời hoặc username; chấp nhận, từ chối, hủy kết bạn, chặn.
- **Chia bill:** từ một khoản chi đã lưu, người trả chia cho bạn bè hoặc khách không có tài khoản, chia đều hoặc theo số tiền từng người.
- **Nhật ký đúng thực chi:** mỗi người chỉ có **phần của mình** trong nhật ký, lịch, report, budget.
- **Công nợ:** số dư theo từng người bạn và loại tiền; báo đã trả, xác nhận đã nhận, nhắc.
- **Giữ tinh thần Billet:** bill là một tấm vé có ảnh; người được chia nhận một "cuống vé" kèm ảnh của người trả và đưa vào nhật ký bằng một chạm.

Ngoài phạm vi: chuyển tiền trong app, quy đổi tỷ giá, chia theo từng món, nhóm cố định kiểu "chuyến đi", bill nhiều người trả, feed ảnh bạn bè và reaction (hướng [DEV-73](https://linear.app/devtvn/issue/DEV-73), thiết kế riêng), netting công nợ nhiều bên.

## 2. Thiết kế

### Trải nghiệm người dùng

Mockup các màn hình: [06-friends-bill-split-mockup.html](./06-friends-bill-split-mockup.html). Phần này ghi các quyết định UX mà cơ chế bên dưới phải phục vụ.

**Nguyên tắc**

1. **Ghi trước, chia sau.** Luồng chụp và lưu không thêm bước. Chia bill luôn bắt đầu từ một khoản chi đã lưu; chia lỗi thì khoản chi vẫn còn.
2. **Bill là tấm vé, phần chia là cuống vé.** Dùng lại ngôn ngữ vé đã có ở [`expense-ticket.tsx`](../../apps/expo/features/expense/components/expense-ticket.tsx) (đường răng cưa, hai khuyết tròn). Mỗi người là một cuống xé ra từ vé; trạng thái của cuống là trạng thái công nợ.
3. **Một con số cho mỗi người bạn.** Người dùng không đọc sổ nợ. Mỗi người bạn chỉ có một dòng: "nợ bạn 200.000đ" hoặc "bạn nợ 150.000đ".
4. **Mọi việc cần mình làm nằm ở một chỗ.** Tab Bạn bè mở đầu bằng mục "Cần bạn xử lý"; app Expo chưa có hộp thông báo nên mục này là hộp thư của tính năng.
5. **Không ai ghi vào nhật ký của người khác.** Người được chia phải bấm nhận thì khoản chi mới xuất hiện trong nhật ký của họ.

**Điều hướng**

Thêm tab thứ tư **Bạn bè** vào [`tab-routes.ts`](../../apps/expo/features/ui/tab-routes.ts), sau Thống kê, có chấm đếm số việc cần xử lý. Lý do không đặt trong Hồ sơ: lời mời nhận phần và báo đã trả cần được thấy ngay, và công nợ được mở thường xuyên hơn cài đặt.

**Màn hình**

| #   | Màn hình                   | Vào từ                                       | Nội dung chính                                                                                                                                                     |
| --- | -------------------------- | -------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 1   | Chi tiết khoản chi         | Nhật ký (đã có)                              | Thêm hàng **Chia bill** dưới Địa điểm. Sau khi chia: hàng hiện chồng avatar và "2/3 đã trả"; ảnh hiện số tiền là phần của mình, dòng phụ "Đã trả 600.000đ"         |
| 2   | Sheet chia bill            | Hàng Chia bill; chip "Chia bill" sau khi lưu | Tổng bill; dải avatar bạn bè (gần đây trước) để chạm chọn; nút **+ Khách** và **Quét QR**; danh sách cuống với số tiền từng người; nút "Chia 600.000đ cho 3 người" |
| 3   | Vé đã chia (người trả)     | Hàng Chia bill của khoản đã chia             | Ảnh, tổng, các cuống với trạng thái; hành động theo cuống: Nhắc, Đã nhận tiền; Sửa và Hủy chia                                                                     |
| 4   | Cuống vé (người được chia) | Push, mục "Cần bạn xử lý"                    | Ảnh của người trả, "Linh đã trả 600.000đ", **Phần của bạn 200.000đ**, chip danh mục chọn sẵn; nút chính **Nhận vào nhật ký**, nút phụ "Không phải của mình"        |
| 5   | Tab Bạn bè                 | Tab bar                                      | "Cần bạn xử lý"; hai số tổng "Bạn được nợ / Bạn nợ"; danh sách bạn kèm số dư; nút thêm bạn                                                                         |
| 6   | Một người bạn              | Tab Bạn bè                                   | Số dư lớn; nút **Mình đã trả** hoặc **Đã nhận tiền** cho toàn bộ; lịch sử bill chung; menu hủy kết bạn, chặn                                                       |
| 7   | Thêm bạn                   | Tab Bạn bè, sheet chia bill                  | Mã QR của tôi ở trên, nút quét, ô nhập username, nút chia sẻ link                                                                                                  |

**Sheet chia bill (màn 2)**

- Mở ra đã có cuống "Bạn" với toàn bộ số tiền. Mỗi lần chạm một avatar, một cuống mới được thêm và tiền chia đều lại.
- Chạm số tiền trên một cuống để nhập tay; cuống đó được ghim (biểu tượng ghim) và phần còn lại chia đều cho các cuống chưa ghim. Bỏ ghim để trở về chia đều.
- Chia đều làm tròn theo bước của loại tiền (VND: 1.000đ); người được chia nhận số tròn, phần lẻ thuộc về người trả. Ví dụ 100.000đ cho 3 người: hai bạn 33.000đ, người trả 34.000đ. Lý do: người ta chuyển khoản số tròn.
- Nút chính bị vô hiệu khi tổng các cuống khác tổng bill; dòng "Còn lệch 20.000đ" hiện ngay trên nút.
- Bạn chưa kết bạn đang ngồi cùng bàn: bấm **Quét QR**, quét mã của bạn hoặc đưa mã của mình. Kết bạn bằng mã có hiệu lực ngay nên người đó xuất hiện trong dải avatar mà không rời sheet.
- Khi gửi, vé xé theo đường răng cưa và từng cuống bay về avatar tương ứng. Với `useReducedMotion` (đã có ở [`motion.tsx`](../../apps/expo/features/ui/motion.tsx)) thay bằng fade.

**Trạng thái của cuống** — màu lấy từ [`theme.ts`](../../apps/expo/features/ui/theme.ts), luôn kèm chữ, không chỉ dựa vào màu:

| Trạng thái        | Nhãn với người trả     | Nhãn với người được chia | Màu nền     |
| ----------------- | ---------------------- | ------------------------ | ----------- |
| Chưa phản hồi     | Chờ nhận               | Chờ bạn xác nhận         | `butter`    |
| Đã nhận, chưa trả | Chưa trả               | Bạn nợ                   | `peachSoft` |
| Báo đã trả        | Báo đã trả · Xác nhận? | Chờ Linh xác nhận        | `lavender`  |
| Xong              | Đã trả                 | Đã trả                   | `sage`      |
| Từ chối           | Từ chối · Cần xử lý    | (không hiển thị)         | viền `line` |

**Khi một người từ chối**, vé của người trả hiện băng "Minh từ chối phần 200.000đ" với ba lựa chọn: _Tôi nhận phần này_, _Chia lại cho những người còn lại_, _Vẫn theo dõi như khách_. Cả ba đều là thao tác sửa bill.

**Nhật ký của người được chia**: khoản đã nhận hiển thị như mọi khoản chi, dùng ảnh của người trả, thêm nhãn nhỏ "từ Linh" trên ảnh. Bấm vào mở chi tiết, hàng Chia bill dẫn tới cuống vé.

**Trạng thái rỗng và lỗi**

- Tab Bạn bè chưa có bạn: hiện mã QR của tôi và một câu "Đưa mã này cho người ngồi cùng bàn".
- Sheet chia bill khi chưa có bạn: dải avatar chỉ có **+ Khách** và **Quét QR**; vẫn chia được với khách.
- Mất mạng khi gửi: giữ nguyên sheet, báo lỗi và cho thử lại với cùng `idempotencyKey`.

**Accessibility**: mỗi cuống là một phần tử có nhãn đầy đủ ("Minh, 200.000 đồng, chưa trả"); avatar chọn người là `checkbox`; vùng chạm tối thiểu 44pt; số tiền dùng `tabular-nums`; animation xé vé tôn trọng reduced motion.

### Kiến trúc

Hai feature module mới, theo hướng composition → feature → shared primitive:

| Module       | Trách nhiệm                                                                              | Phụ thuộc (public service)                                           |
| ------------ | ---------------------------------------------------------------------------------------- | -------------------------------------------------------------------- |
| `friend`     | Lời mời, quan hệ bạn bè, chặn, mã mời, tra cứu username                                  | `user`, `notification`, `realtime`                                   |
| `bill-split` | Bill, phần chia, phản hồi, thanh toán, số dư theo người, đọc ảnh bill cho người tham gia | `friend`, `expense`, `media`, `category`, `notification`, `realtime` |

`expense` không biết tới bill. Nó chỉ thêm khái niệm khóa field: expense có `lockedFields` thì `update` từ client không đổi được các field đó; chỉ caller nội bộ qua `ExpenseService.applyManagedUpdate()` mới đổi được, và lệnh này không gọi learner. Nhờ vậy `report`, `budget`, `export`, `calendar` không phải sửa: họ tiếp tục cộng `expenses.amountMinor`, giờ là phần thực chi.

```
Expense của A (600k) ──chia──▶ bill (tổng 600k, người trả A)
                                 ├─ cuống A 200k     → expense của A đổi thành 200k, khóa số tiền
                                 ├─ cuống B 200k     → B nhận → tạo expense 200k cho B, khóa số tiền
                                 └─ cuống "Minh" 200k (khách) → không có expense, chỉ là công nợ của A
```

Trên Expo: `features/friend` (tab Bạn bè, thêm bạn, QR) và `features/bill-split` (sheet chia, vé, cuống). `features/expense` chỉ nhận một slot để hiển thị hàng Chia bill; composition ở `app/` gắn hai feature với nhau, feature không import nội bộ của nhau.

### Luồng xử lý

**Kết bạn**

1. Bằng mã: B quét QR hoặc mở link `billet://invite/<code>` của A → app hiện thẻ hồ sơ của A → B bấm Kết bạn → thành bạn ngay. Người tạo mã đã chủ động đưa mã nên không cần bước chấp nhận.
2. Bằng username: A tra cứu chính xác username của B và gửi lời mời; B chấp nhận hoặc từ chối trong mục "Cần bạn xử lý". Nếu B đã có lời mời đang chờ tới A thì lời mời của A thành chấp nhận luôn.
3. Server trả lỗi chung "không tìm thấy" khi một bên chặn bên kia.

**Chia bill**

1. A mở sheet chia bill từ một expense của mình, chọn người và số tiền.
2. `POST /bills` với `expenseId`, `expenseVersion`, `idempotencyKey`, danh sách phần chia đã tính sẵn. Trong một transaction: tạo `bills` và `bill_shares`; đổi `amountMinor` của expense A thành phần của A; khóa `amountMinor`, `currency`.
3. Sau commit: notification và realtime tới từng người được chia có tài khoản.
4. B mở cuống vé. **Nhận** → server tạo expense cho B qua `ExpenseService.create` (idempotency key suy ra từ `shareId`): amount là phần của B, `occurredAt` và timezone của bill, category B chọn, không có `mediaAssetId`. **Từ chối** → cuống chuyển `declined`, A được báo để xử lý.
5. Thanh toán: B bấm "Mình đã trả" → `claimed`; A bấm "Đã nhận tiền" → `settled`. A có thể đánh dấu `settled` trực tiếp (nhận tiền mặt) kể cả khi B chưa phản hồi. Phần của khách chỉ A đánh dấu.

**Sửa, gỡ người và hủy**

- Chỉ người trả sửa bill, theo `version`. Đổi tổng hoặc phần chia cập nhật expense đang khóa của người liên quan trong cùng transaction và báo cho người có số tiền thay đổi ("Phần của bạn đổi từ 200.000đ thành 250.000đ").
- Không đổi số tiền của cuống đã `settled`; phải bỏ đánh dấu trước.
- **Bill không bao giờ xóa khoản chi của người khác.** Khi A gỡ B khỏi bill hoặc hủy chia, expense của B được mở khóa và giữ nguyên trong nhật ký của B; B nhận thông báo kèm lối tắt xóa khoản đó. Expense của A được mở khóa và trả về tổng bill.
- A xóa expense gốc thì bill bị hủy theo quy tắc trên. B xóa expense của mình thì cuống của B trở về chưa phản hồi; công nợ không đổi.

### Quy tắc và trạng thái

**Friendship** — một dòng mỗi cặp: `pending → accepted | declined`. Hủy kết bạn xóa dòng. Từ chối là âm thầm: người gửi vẫn thấy "đã gửi" và không gửi lại được cho cặp đó trong 30 ngày. Chặn ghi riêng, xóa quan hệ và lời mời giữa hai bên. Hủy kết bạn hoặc chặn **không** đổi bill đã có, chỉ chặn tạo bill mới và thêm người.

**Cuống** có hai trục độc lập:

```mermaid
stateDiagram-v2
  direction LR
  state "Phản hồi (response)" as R {
    [*] --> pending
    pending --> accepted: nhận vào nhật ký
    pending --> declined: không phải của mình
    accepted --> pending: tự xóa expense
  }
  state "Thanh toán (payment)" as P {
    [*] --> unpaid
    unpaid --> claimed: người nợ báo đã trả
    unpaid --> settled: người trả xác nhận
    claimed --> settled: người trả xác nhận
    claimed --> unpaid: người trả bác bỏ
    settled --> unpaid: bỏ đánh dấu
  }
```

- Cuống của người trả luôn `accepted` + `settled`. Cuống của khách luôn `accepted`, chỉ có trục thanh toán.
- Chỉ từ chối được khi `payment = unpaid`.

**Invariant**

- `sum(bill_shares.amountMinor) = bills.totalMinor`; một currency mỗi bill; số tiền là số nguyên minor units, không âm. Server chỉ kiểm tổng; cách chia và làm tròn do client quyết định.
- Expense của người trả luôn bằng phần của người trả; expense gắn với cuống luôn bằng số tiền của cuống. Mọi thay đổi bill và expense liên quan nằm trong cùng transaction.
- Một expense gắn với tối đa một bill.
- Chỉ thêm được người đang là bạn tại thời điểm thêm; tối đa 20 cuống mỗi bill.
- Tạo bill idempotent theo `(payerId, idempotencyKey)`; nhận cuống idempotent (nhận lại trả expense đã tạo).
- Người được chia chỉ đọc bill qua cuống của mình: thấy ảnh, caption, merchant, ngày, tổng, tên hiển thị và số tiền của những người cùng bill. Không thấy danh mục, vị trí, tọa độ hay dữ liệu khác của người trả.

**Số dư** giữa hai người theo từng currency = tổng cuống `response ≠ declined` và `payment ≠ settled` mà người này trả cho người kia, trừ chiều ngược lại. Tính trực tiếp từ `bill_shares`, hai phía luôn thấy cùng một con số. Cuống chưa phản hồi vẫn tính vào số dư và được gắn nhãn "chưa xác nhận". Cuống `claimed` vẫn tính cho tới khi người trả xác nhận.

**Nhắc**: người trả nhắc một cuống tối đa một lần mỗi 24 giờ, dùng `deduplicationKey` của notification.

## 3. Contract và dữ liệu

### API / Event

Tất cả dưới `/api/v1`, cần access token. ID bigint và số tiền là chuỗi như các API hiện có. DTO chi tiết thuộc OpenAPI khi triển khai.

| Route                                                                               | Mục đích                                                                                                                      |
| ----------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| `GET /friends`                                                                      | Danh sách bạn kèm `balances[]` theo currency                                                                                  |
| `GET /friends/requests?direction=in\|out`                                           | Lời mời đang chờ                                                                                                              |
| `POST /friends/requests` `{ username }` hoặc `{ inviteCode }`                       | Gửi lời mời; với `inviteCode` thành bạn ngay                                                                                  |
| `POST /friends/requests/:id/accept`, `.../decline`, `DELETE /friends/requests/:id`  | Trả lời hoặc thu hồi                                                                                                          |
| `GET /friends/invite`, `POST /friends/invite/rotate`                                | Mã mời của tôi; `GET /friends/invite/:code` trả hồ sơ công khai của chủ mã                                                    |
| `DELETE /friends/:userId`                                                           | Hủy kết bạn                                                                                                                   |
| `POST /friends/blocks` `{ userId }`, `DELETE /friends/blocks/:userId`               | Chặn, bỏ chặn                                                                                                                 |
| `GET /friends/:userId/bills`                                                        | Lịch sử bill chung với một người (cursor)                                                                                     |
| `POST /friends/:userId/settlement` `{ action: 'claim' \| 'settle', currency }`      | Áp dụng cho mọi cuống đang mở mà tôi nợ (`claim`) hoặc được nợ (`settle`) với người đó                                        |
| `POST /bills`                                                                       | `expenseId`, `expenseVersion`, `idempotencyKey`, `shares[]` (`userId` hoặc `guestName`, `amountMinor`), gồm cả phần người trả |
| `GET /bills/inbox`                                                                  | Việc cần tôi xử lý: cuống chờ phản hồi, báo đã trả chờ xác nhận, cuống bị từ chối                                             |
| `GET /bills/:id`, `PATCH /bills/:id`, `DELETE /bills/:id`                           | Xem; người trả sửa theo `version`; người trả hủy chia                                                                         |
| `GET /bills/:id/media`                                                              | Ảnh bill cho người tham gia, stream qua API                                                                                   |
| `POST /bills/:id/shares/:shareId/accept` `{ categoryId }`, `.../decline`            | Người được chia phản hồi                                                                                                      |
| `POST /bills/:id/shares/:shareId/claim`, `.../settle`, `.../unsettle`, `.../remind` | Báo đã trả; người trả xác nhận, bỏ đánh dấu, nhắc                                                                             |

Lỗi: `404` cho tài nguyên ngoài quyền đọc (kể cả bị chặn); `409` cho sai `version`/`expenseVersion`, idempotency khác nội dung, sửa cuống đã `settled`; `422` cho tổng lệch, người không phải bạn, quá 20 cuống; `429` cho nhắc quá hạn mức.

Response expense thêm `lockedFields: string[]` và `bill: { id, role, totalMinor, payerDisplayName, hasMedia, shareCount, settledCount } | null`. `PATCH /expenses/:id` đổi field bị khóa trả `422`. Client cũ vẫn hoạt động, chỉ nhận lỗi khi sửa số tiền của khoản đã chia; web cần vô hiệu ô số tiền theo `lockedFields`.

Realtime, chỉ là tín hiệu tải lại theo [contract](../../apps/server/src/modules/realtime/README.md): `friend.updated { userId }`, `bill.updated { billId }`. Payload không chứa số tiền, tên hay caption.

Notification: `friend.request`, `friend.accepted`, `bill.share.created`, `bill.share.changed`, `bill.share.declined`, `bill.share.claimed`, `bill.share.settled`, `bill.share.reminder`, `bill.detached`. `metadata` chứa `billId`/`shareId` để client mở đúng màn hình.

### Dữ liệu

| Bảng             | Cột và ràng buộc chính                                                                                                                                                                                                                        |
| ---------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `friendships`    | `user_low_id`, `user_high_id` (`CHECK low < high`, unique cặp), `requester_id`, `status`, `responded_at`                                                                                                                                      |
| `user_blocks`    | `blocker_id`, `blocked_id`, unique cặp có chiều                                                                                                                                                                                               |
| `friend_invites` | `user_id` unique, `code_hash` unique (mã ngẫu nhiên ≥ 128 bit, chỉ lưu hash), `rotated_at`                                                                                                                                                    |
| `bills`          | `payer_id`, `payer_expense_id` unique, `total_minor`, `currency`, `media_asset_id`, `display_caption`, `display_merchant`, `occurred_at`, `occurred_timezone`, `idempotency_key` + `request_hash` unique theo payer, `version`, `canceled_at` |
| `bill_shares`    | `bill_id`, `participant_user_id` hoặc `guest_name` (đúng một trong hai), `amount_minor`, `response`, `payment`, `expense_id` nullable unique, `position`, `claimed_at`, `settled_at`, `reminded_at`; unique `(bill_id, participant_user_id)`  |
| `expenses`       | Thêm `locked_fields text[] default '{}'`                                                                                                                                                                                                      |

- Bill giữ bản chụp `display_caption`, `display_merchant`, thời gian và `media_asset_id` của expense người trả, để người được chia không đọc bảng `expenses` của người khác. `bill-split` cập nhật bản chụp sau khi expense của người trả được sửa (hook sau commit như learner).
- Index cho số dư và inbox: `bill_shares (participant_user_id, payment)`, `bills (payer_id)`.
- Xóa tài khoản ([DEV-70](https://linear.app/devtvn/issue/DEV-70)): xóa cứng quan hệ, chặn, mã mời. Ở bill của người khác, cuống của user thành khách tên "Người dùng đã xóa", giữ số tiền để số dư của người còn lại đúng. Bill do user trả bị hủy theo quy tắc gỡ: expense của người được chia mở khóa và giữ nguyên.
- Migration chỉ thêm bảng và một cột có mặc định; không đổi dữ liệu cũ.

## 4. Vận hành

- **Riêng tư:** mọi truy vấn bill lọc theo `payer_id = me` hoặc có cuống của tôi. Ảnh chỉ đọc qua `GET /bills/:id/media`; `bill-split` kiểm quyền rồi gọi một method của `MediaService` dành cho media đã được kiểm quyền bên ngoài, route `/media/:id/content` vẫn chỉ cho chủ sở hữu. Tra cứu username chỉ khớp chính xác.
- **Chống spam:** 20 lời mời kết bạn mỗi giờ mỗi user; 30 lượt tra cứu username mỗi giờ; mã mời xoay được khi lộ.
- **Concurrency:** tạo, sửa, hủy bill khóa dòng `bills` và expense của người trả (`SELECT … FOR UPDATE`); nhận, từ chối, thanh toán khóa dòng cuống. Kết bạn khóa theo cặp đã chuẩn hóa.
- **Push:** dùng `notification` và FCM hiện có. Expo cần đăng ký push device; chưa có thì mục "Cần bạn xử lý" và realtime vẫn đủ để dùng.
- **Analytics:** chỉ đếm sự kiện (tạo bill, số cuống, nhận, thanh toán); không gửi tên, caption hay số tiền.

## 5. Quyết định kỹ thuật

| Quyết định                                    | Lý do và giới hạn                                                                                                                                             |
| --------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Expense lưu phần của mình, bill lưu tổng      | Report, budget, calendar, export đúng thực chi mà không sửa consumer. Đổi lại expense người trả đổi số tiền khi chia và client phải hiện tổng từ `bill`       |
| Phản hồi và thanh toán là hai trục riêng      | Người trả ghi nhận được tiền mặt khi bạn chưa mở app; người được chia nhận vào nhật ký độc lập với việc đã trả hay chưa                                       |
| Cuống chưa phản hồi vẫn tính vào số dư        | Người trả thấy đủ số được nợ ngay sau khi chia; người được chia có nút từ chối. Giới hạn: một người có thể bị ghi nợ sai cho tới khi họ từ chối               |
| Phải bấm nhận mới có expense                  | Giữ nguyên tắc người dùng quyết định nội dung đã lưu (BRD mục 1)                                                                                              |
| Hủy hoặc gỡ không xóa expense của người khác  | Tổng của một người không đổi nếu họ không làm gì. Giới hạn: có thể còn khoản thừa, bù bằng thông báo có lối tắt xóa                                           |
| Client tính phần chia, server chỉ kiểm tổng   | Chia đều, ghim, làm tròn là tương tác UI; contract không cần `mode` và mở rộng (tỷ lệ, tip) không đổi server. Giới hạn: quy tắc làm tròn lặp lại ở mỗi client |
| Mã mời thành bạn ngay, username cần chấp nhận | Kết bạn tại bàn ăn phải xong trong một lần quét. Username có thể bị người lạ đoán nên cần đồng ý                                                              |
| Không copy media sang người được chia         | Không nhân bản ảnh; hủy chia là thu hồi quyền xem. Giới hạn: expense của người được chia mất ảnh sau khi bị gỡ                                                |
| Hỗ trợ khách không có tài khoản               | Nhóm thực tế hiếm khi ai cũng dùng Billet; khách chỉ là dòng công nợ của người trả                                                                            |
| Tab Bạn bè thay vì mục trong Hồ sơ            | Việc cần xử lý và công nợ cần thấy ngay; app chưa có hộp thông báo                                                                                            |

## 6. Kiểm chứng và triển khai

### Kiểm chứng

Dự kiến, chưa có bằng chứng:

- **Unit (client):** chia đều và làm tròn theo bước tiền, ghim và chia lại, phát hiện lệch tổng, nhãn trạng thái cuống.
- **Unit (server):** kiểm tổng, state machine hai trục, số dư hai chiều, quy tắc chặn, chuẩn hóa cặp bạn bè.
- **Integration:** tạo bill đổi expense người trả và report tháng giảm đúng; nhận cuống hai lần chỉ tạo một expense; sửa bill cập nhật expense đã nhận; hủy chia trả expense người trả về tổng và giữ expense người được chia; `PATCH /expenses` từ chối field bị khóa; người ngoài bill nhận `404` cho bill và media; hai phía của một cặp thấy cùng số dư.
- **E2E:** A và B kết bạn bằng QR → A chụp hóa đơn 600.000đ → chia đều 3 người, một khách → B nhận → nhật ký A và B đều 200.000đ → B báo đã trả → A xác nhận → số dư A–B về 0, khách còn 200.000đ.
- **Thử với người dùng:** kiểm tra sheet chia bill bằng mockup trước khi code, đặc biệt thao tác ghim số tiền và ý nghĩa "phần của bạn" so với "đã trả".

### Triển khai

1. **Bạn bè:** module `friend`, migration; Expo tab Bạn bè, thêm bạn bằng QR/link/username, deep link `billet://invite/<code>`.
2. **Chia và nhận:** module `bill-split`, `lockedFields` ở `expense`; sheet chia bill, vé, cuống, hiển thị trong nhật ký; web vô hiệu ô số tiền bị khóa.
3. **Công nợ:** báo đã trả, xác nhận, nhắc, số dư theo bạn, thanh toán gộp.

Bật bằng flag server `BILL_SPLIT_ENABLED`; client ẩn tab và hàng Chia bill khi tắt. Rollback: tắt flag. Expense đang khóa giữ phần chia (dữ liệu đúng) và không sửa được số tiền cho tới khi bật lại.

## 7. Vấn đề chưa chốt

- **Phạm vi BRD:** Product chuyển "bạn bè" và "chia bill" khỏi mục ngoài phạm vi và thêm FR. Đề xuất: FR-20 kết bạn và chặn, FR-21 chia bill từ khoản chi, FR-22 nhận phần chia vào nhật ký, FR-23 công nợ và đánh dấu đã trả.
- **Tab thứ tư:** tab bar hiện có ba tab; cần xác nhận thêm tab Bạn bè thay vì đặt sau nút tài khoản ở header.
- **Mã nhận tiền (VietQR):** người trả lưu số tài khoản để người nợ mở mã QR có sẵn số tiền. Không phải thanh toán trong app nhưng chạm tới dữ liệu ngân hàng; cần Product và pháp lý quyết định.
- **Trùng khoản khi trả nợ:** người nợ chuyển khoản rồi chia sẻ biên lai vào Billet ([share intake](./05-share-intake.md)) sẽ tạo thêm một khoản chi cho số tiền đã có trong phần chia. Cần quyết định có gợi ý "Đây là tiền trả bill cho Linh?" ở màn review hay không.
- **Khách thành tài khoản:** khi khách cài app sau, có cho người trả gán cuống khách vào tài khoản đó không.
- **Avatar:** hồ sơ chưa có ảnh đại diện; thiết kế dùng chữ cái đầu trên nền màu pastel suy từ user id.

## 8. Tham chiếu

- [Business Requirements](../business-requirements.md), [Backend](./01-backend.md), [realtime contract](../../apps/server/src/modules/realtime/README.md).
- Source chịu ảnh hưởng: [expense service](../../apps/server/src/modules/expense/service.ts), [media service](../../apps/server/src/modules/media/service.ts), [notification service](../../apps/server/src/modules/notification/services/notification.service.ts), [expense detail screen](../../apps/expo/features/expense/screens/expense-detail-screen.tsx), [tab routes](../../apps/expo/features/ui/tab-routes.ts).
