# Implementation Plan — Thói quen và hiểu chi tiêu

| Thông tin  | Giá trị                                                                                                                   |
| ---------- | ------------------------------------------------------------------------------------------------------------------------- |
| Thiết kế   | [Technical Design 08 — Thói quen và hiểu chi tiêu](../technical-design/08-habit-and-insight.md)                           |
| Phạm vi    | `apps/server`, `apps/expo`; `apps/web` chỉ cần giữ tương thích contract                                                   |
| Trạng thái | Đang triển khai: push kiểm nhận trên Android và iOS; GĐ 0–2 server, GĐ 4 và GĐ 5 xong local; GĐ 1.5 Expo một phần (PR #2) |
| Cập nhật   | 2026-12-18                                                                                                                |
| Issue      | TBD (tạo theo mục 4 sau khi Product chốt phạm vi)                                                                         |

## 1. Nguyên tắc

- **Server trước, client sau.** Mọi thay đổi API là bổ sung, nên server phát hành được độc lập. Web và các bản Expo cũ vẫn chạy.
- **Logic ngày tháng là hàm thuần có test.** `cycleFor`, `allowance`, hạn mức hiệu lực và ngưỡng cảnh báo nằm trong module riêng của `budget`. Unit test chạy trên nhiều múi giờ, gồm cả múi giờ có DST.
- **Push phải có trước cảnh báo và tóm tắt.** Giai đoạn 0 kiểm chứng push Firebase trên máy thật trước khi viết logic thông báo.
- **Mỗi giai đoạn tự đứng được:** có giá trị cho người dùng, kiểm thử được, và tắt được ở client nếu cần.
- Không động vào các thay đổi chưa commit đang có ở `features/statistics` và `features/journal`. Giai đoạn 1 chỉ bắt đầu khi phần việc đó đã được merge.

## 2. Hiện trạng cần thay đổi

| Khu vực                                                  | Hiện trạng                                                                                                                        |
| -------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| `server/modules/budget`                                  | Một bản ghi cho mỗi tháng dương lịch; `spent` lọc theo `::date`, chưa theo timezone; không có hạn mức danh mục, không có `DELETE` |
| `server/modules/report`                                  | So khoảng cùng độ dài ngay trước; chưa nhận khoảng so sánh từ client                                                              |
| `server/modules/expense`                                 | `GET /expenses` chỉ có `from`/`to`/`currency`/`cursor`/`limit`; đã trả `totals`; đã lưu `latitude`/`longitude`                    |
| `server/modules/reminder`, `notification`                | Nhắc hằng ngày có `deduplicationKey`; gửi push qua FCM `sendEachForMulticast`; chưa có category hành động                         |
| `server/modules/user`                                    | `user_settings` chưa có chu kỳ, cảnh báo, tóm tắt, onboarding                                                                     |
| `expo/package.json`                                      | Chưa có `expo-notifications` hay SDK push; chưa có thư viện bản đồ hay document picker                                            |
| `expo/features/statistics/components/budget-card.tsx`    | Tự tính "còn khoảng X/ngày" bằng số còn lại chia số ngày còn lại; sẽ chuyển sang dùng `today.allowanceMinor`                      |
| `expo/features/journal/screens/journal-screen.tsx`       | Trạng thái trống là một dòng chữ; chưa có dải nhịp hay checklist                                                                  |
| `expo/features/expense/screens/quick-capture-screen.tsx` | Đã có `PermissionPrompt` cho camera; sẽ chuyển sang `PermissionPrimer` dùng chung                                                 |
| `expo/features/settings/screens/settings-screen.tsx`     | Các section `budget`, `reminder`, `appearance`… trong một file 909 dòng; section mới sẽ tách thành file riêng                     |

## 3. Các giai đoạn

### Tiến độ

| Phần                                                    | Trạng thái                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| ------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| GĐ 0.1–0.2 Push Firebase                                | Android (Samsung A51, Android 13) và iOS (iPhone 15) đạt: token, nhắc từ scheduler, nền, foreground một thông báo, nút "Chụp ngay", chạm mở `/capture`. Cold start từ thông báo đã kiểm trên bản release Android; iOS khi app đã tắt chưa kiểm                                                                                                                                                                                                                                                                                                                                                                                     |
| GĐ 0.3 Budget theo timezone                             | Xong local (`budget/cycle.ts`, `BudgetService.overview`)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| GĐ 0.4 `Skeleton`, `PermissionPrimer`                   | Xong: `features/ui/skeleton.tsx`, `features/ui/permission-primer.tsx`; nội dung primer có test. Chưa dùng ở màn nào (thay ở GĐ 3)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  |
| GĐ 1.1–1.4 Migration, `budget`, `user`, `report` server | Xong local; migration kiểm up/down trên bản sao schema dev                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| GĐ 1.5 Expo                                             | Xong local: `features/budget` (`TodayPaceStrip` ở Nhật ký, `budget-model` có test), Cài đặt › Ngân sách chọn ngày bắt đầu 1–28 kèm xem trước kỳ, "Bỏ hạn mức", Hồ sơ theo kỳ, Thống kê Tuần có đường "Mức/ngày" và cột vượt mức, thẻ ngân sách có "Hôm nay nên chi tối đa", Lịch tô kỳ khi `startDay ≠ 1`                                                                                                                                                                                                                                                                                                                          |
| GĐ 2 server                                             | Xong local: `category_budgets`, `PUT/DELETE /budgets/categories/:categoryId`, `categories[]` trong overview, `BudgetAlertService` gọi sau khi tạo/sửa khoản chi, `budgetAlertsEnabled` trong settings                                                                                                                                                                                                                                                                                                                                                                                                                              |
| GĐ 2 Expo                                               | Xong local: Cài đặt › Ngân sách › Theo danh mục (danh sách có thanh tiến độ, chọn danh mục, sửa/bỏ, cảnh báo mềm khi tổng danh mục lớn hơn hạn mức tổng), công tắc "Cảnh báo ngân sách" kèm primer thông báo; `category-breakdown.tsx` có thanh mảnh và "Còn/Vượt" theo hạn mức của kỳ đang xem. Push thật 80%/100% chưa kiểm lại trên máy                                                                                                                                                                                                                                                                                         |
| GĐ 3 Bắt đầu với Billet                                 | Xong local: server nhận `introCompleted`/`checklistDismissed` (boolean, server ghi thời điểm) và trả `introCompletedAt`/`checklistDismissedAt`; Expo `features/onboarding` (4 màn, thanh tiến độ, "Bỏ qua", câu hỏi thói quen chỉ ở state, cờ cục bộ dự phòng, bỏ qua khi có ảnh chia sẻ đang chờ), `StartChecklistCard` (đầy đủ, thu gọn, chúc mừng một lần, lời mời đặt ngân sách tạm ẩn 30 ngày); primer camera, vị trí (`LocationPrimerSheet`), thông báo khi bật nhắc; `Skeleton` thay spinner ở Nhật ký, Lịch, Thống kê; "Nhập tay" mở form với ảnh mẫu. Chưa kiểm tay với tài khoản mới trên máy thật và VoiceOver/TalkBack |
| GĐ 4 Tìm kiếm và lọc                                    | Xong local: migration `AddExpenseSearchKey` (backfill theo lô), bộ lọc `GET /expenses`, `limit=0`, `GET /expenses/places`; Expo `features/search`, route `/search`, nút kính lúp ở tab Bảng và Nhật ký. Benchmark 10.000 khoản/người: p95 ≤ 6,6 ms, chưa cần `pg_trgm`                                                                                                                                                                                                                                                                                                                                                             |
| GĐ 5 server                                             | Xong local: `summaryEnabled`, `notificationAmountsHidden` trong settings; migration `AddSummarySchedules`; module `summary` (`SummaryService` claim bằng `FOR UPDATE SKIP LOCKED`, lease 5 phút, bỏ lượt trễ quá 24 giờ). Sửa lỗi có sẵn: `PATCH /profile/settings` thiếu `reminderEnabled` từng xóa giờ nhắc                                                                                                                                                                                                                                                                                                                      |
| GĐ 5 Expo                                               | Xong local: `MoneyVisibilityProvider`, `<Money>` và `useMoneyVisibility().format` ở mọi màn hiển thị (tìm kiếm, chi tiết, hồ sơ, Nhật ký, Lịch, Thống kê, biểu đồ); công tắc ẩn ở Giao diện, Hồ sơ và nút mắt trên header Thống kê; "Tóm tắt tuần và tháng" kèm primer và "Ẩn số tiền trong thông báo" ở Cài đặt › Nhắc và tóm tắt; Thống kê đọc `period` và `date` nên chạm tóm tắt mở đúng tuần/kỳ đã tóm tắt; test `money-usage` chặn `formatMoney` mới                                                                                                                                                                         |
| GĐ 6 P2                                                 | Một phần: `GET /expenses/map` (tối đa 1.000 điểm, `truncated`, chỉ toạ độ đã lưu) có e2e; Expo `features/map` (gom cụm theo lưới, nhãn "5 · 420k", vùng hiển thị, lời trạng thái trống) có test, chưa có giao diện. Còn chờ: spike `expo-maps`/`react-native-maps` và bản dev build mới, Google Maps API key qua EAS cho Android; nhập dữ liệu chờ file mẫu đã khử định danh từ app nguồn                                                                                                                                                                                                                                          |

### Giai đoạn 0 — Nền tảng: push trên Expo và sửa timezone của budget

Mục tiêu: tích hợp push qua Firebase (đã chốt, thiết kế §7) và gỡ lỗi biên ngày trước khi xây tính năng lên trên.

1. **Kiểm chứng Firebase** trên nhánh thử, chạy trên iPhone và máy Android thật bằng development build:
   - Thêm `@react-native-firebase/app` + `@react-native-firebase/messaging` để lấy token FCM, cộng `expo-notifications` để xin quyền và đăng ký category `journal-reminder` với nút "Chụp ngay".
   - Cấu hình config plugin trong `app.json`, `GoogleService-Info.plist`/`google-services.json` qua EAS file secret (không commit), APNs key trong Firebase.
   - Ghi lại: token FCM trên iOS/Android, nút hành động có hiện trên cả hai nền tảng không, deep link khi app đang tắt.
2. Sau khi push chạy được:
   - Tạo `features/notifications` (Expo) với `requestPermissionInContext()`, `registerDevice()` gọi `POST /notifications/devices`, `unregisterDevice()` gọi khi đăng xuất, và router `data.route` → `expo-router`.
   - Server: payload thêm `data.route`, `data.type`, và `apns.payload.aps.category` cho thông báo nhắc.
3. **Budget theo timezone:** truy vấn `spent` dùng biên kỳ `AT TIME ZONE` của tài khoản, giống `report`/`calendar`. Thêm Jest test cho khoản chi lúc 23:30 ngày cuối tháng, giờ Việt Nam.
4. `features/ui/skeleton.tsx` và `PermissionPrimer` (chưa dùng ở đâu, có story/test render).

Kiểm tra: `pnpm --filter @billet/server test` (budget, push), `pnpm --dir apps/expo test`, `lint`, `typecheck`, `build`; nhận push thật trên hai máy; `start:go` vẫn chạy (push được bỏ qua trong Expo Go).

Tiêu chí ra: cập nhật [development guide](../development-guide.md) và [release guide](../release-guide.md) (Firebase, EAS secret, APNs); push nhắc ghi chép hoạt động end-to-end trên hai nền tảng.

### Giai đoạn 1 — Chu kỳ, hạn mức lặp lại và Nhịp hôm nay (F1, F2)

1. **Migration** `AddBudgetCycleAndOnboarding`: thêm các cột `user_settings` theo thiết kế §3; `monthly_budgets.limit_minor` cho phép null.
2. **Server `budget`:**
   - `cycle.ts`: `cycleFor(localDate, startDay)`, `cycleKey`, `cycleBounds(key, startDay, tz)`; test các trường hợp ở thiết kế §6.
   - `BudgetService.overview(userId, month, currency)`: hạn mức hiệu lực, `spent` theo biên kỳ, `today` (`spentBeforeToday`, `spentToday`, `allowance`, `daysLeft`, `state`).
   - `GET /budgets` trả overview (field bổ sung); `PUT` ghi mốc hiệu lực; thêm `DELETE`. Cập nhật DTO/OpenAPI.
3. **Server `user`:** `UpdateSettingsDto` nhận `budgetCycleStartDay` (1–28). Client tải lại overview sau khi lưu settings; realtime hiện chỉ có `expense.changed`, nên thiết bị khác nhận chu kỳ mới ở lần tải kế tiếp.
4. **Server `report`:** nhận `compareFrom`/`compareTo` tùy chọn; giữ hành vi mặc định.
5. **Expo:**
   - `features/budget` (mới) với `useBudgetOverview(month)` và hàm định dạng kỳ "Tháng 12 · 27/11 – 26/12". Không import nội bộ của `statistics`.
   - `statistics-model.ts`: kỳ Tháng dùng biên chu kỳ từ settings, truyền `compareFrom`/`compareTo` của kỳ trước.
   - `budget-card.tsx`: dùng `today.allowanceMinor`, thêm dòng "Hôm nay nên chi tối đa…".
   - `spending-chart.tsx`: đường "Mức/ngày" ở chế độ Tuần khi tuần giao với kỳ hiện tại; cột vượt mức có viền và nhãn.
   - `journal-screen.tsx`: component `TodayPaceStrip` (trong `features/budget`, được journal dùng qua public export) với 4 trạng thái của thiết kế §2/F2, `accessibilityLabel` đọc đủ câu.
   - Cài đặt › Ngân sách: tách thành `budget-settings-section.tsx`, gồm chọn ngày bắt đầu, xem trước biên kỳ, "Bỏ hạn mức".
   - Tab Lịch: tô nền nhạt các ngày thuộc kỳ hiện tại khi `startDay ≠ 1`.

Kiểm tra: Jest cho `cycle.ts` và `overview`; e2e server cho `GET/PUT/DELETE /budgets` (owner, timezone, mốc rỗng); Vitest cho model kỳ và trạng thái dải; tay trên iOS/Android, sáng/tối, VoiceOver/TalkBack. Đối chiếu kịch bản F1/F2 ở thiết kế §6.

### Giai đoạn 2 — Hạn mức danh mục và cảnh báo (F3, F4 phần cảnh báo)

Phụ thuộc: giai đoạn 0 (push) và 1.

1. **Migration** `AddCategoryBudgets`: bảng `category_budgets` với FK cascade tới `categories`.
2. **Server:**
   - `PUT/DELETE /budgets/categories/:categoryId`; overview trả `categories[]` (một truy vấn `GROUP BY category_id` trong biên kỳ).
   - `BudgetAlertService.evaluate(userId, occurredAt[])`, được `ExpenseService` gọi sau commit của create/update. Tách lỗi giống learner. Chỉ xét kỳ hiện tại. Gọi `NotificationsService.create` với `deduplicationKey` của BR-18 và tôn trọng `budgetAlertsEnabled` cùng `notificationAmountsHidden`.
   - Test: không gửi hai lần; khoản nhập lùi về kỳ đã đóng không gửi; sửa khoản làm vượt ngưỡng thì gửi.
3. **Expo:**
   - Cài đặt › Ngân sách › Theo danh mục: danh sách, bộ chọn danh mục, cảnh báo mềm khi tổng lớn hơn hạn mức tổng, công tắc cảnh báo. Bật công tắc khi chưa có quyền thì gọi `PermissionPrimer` thông báo.
   - `category-breakdown.tsx`: thanh tiến độ mảnh và "còn/vượt" cho danh mục có hạn mức.
   - Chạm thông báo `budget.alert` mở `/statistics?period=month`.

Kiểm tra: Jest/e2e cho endpoint và evaluator (gồm kiểm chéo hai tài khoản); push thật cho 80% và 100%; Vitest cho model danh mục.

### Giai đoạn 3 — Bắt đầu với Billet (F5) và nhắc có hành động

Phụ thuộc: giai đoạn 1 (checklist cần `budget.isSet`); phần nhắc có hành động cần giai đoạn 0.

1. **Expo `features/onboarding`** (mới):
   - 4 màn giới thiệu với thanh tiến độ chia đoạn, "Bỏ qua", demo bằng hình tĩnh hoặc Reanimated. Tôn trọng `reduceMotion`.
   - Câu hỏi thói quen chỉ lưu trong state cục bộ của luồng.
   - Điều kiện hiện: chưa có `introCompletedAt` và tài khoản chưa có khoản chi. Hoàn tất thì `PATCH /profile/settings { introCompletedAt }`. Có cờ cục bộ dự phòng khi mạng lỗi.
   - Route gắn sau `SessionGuard`, trước tabs. Không chặn luồng share intake đang chờ ([thiết kế 05](../technical-design/05-share-intake.md)): nếu có ảnh chia sẻ đang chờ thì bỏ qua giới thiệu.
2. **Checklist** `StartChecklistCard` trên nhật ký:
   - Trạng thái suy ra từ `GET /expenses?limit=0` (đếm), budget overview và settings.
   - Có trạng thái thu gọn, "Ẩn" (`checklistDismissedAt`), lời chúc mừng một lần.
3. **Quyền theo ngữ cảnh:**
   - Thay `PermissionPrompt` camera bằng `PermissionPrimer`.
   - Thêm primer vị trí trong `use-location-field.ts` trước `requestForegroundPermissionsAsync`.
   - Thêm primer thông báo khi bật nhắc, cảnh báo hoặc tóm tắt.
   - Trạng thái bị từ chối có nút "Mở Cài đặt" (`Linking.openSettings`).
4. **Nhắc có hành động:** đăng ký category; hành động "Chụp ngay" mở `/capture`.
5. Thay spinner toàn màn ở nhật ký, lịch và thống kê bằng `Skeleton`. Rà lại lời trạng thái trống theo thiết kế §2/F5.

Kiểm tra: Vitest cho điều kiện hiện giới thiệu và trạng thái checklist; tay với tài khoản mới (luồng đầy đủ, bỏ qua giữa chừng, mất mạng ở màn cuối, đăng nhập lại trên máy thứ hai); VoiceOver/TalkBack đọc đúng tiến độ "1/3".

### Giai đoạn 4 — Tìm kiếm và lọc (F6)

Có thể làm song song với giai đoạn 2–3 vì không phụ thuộc push.

1. **Migration** `AddExpenseSearchKey`: cột `search_key` và backfill theo lô 1.000 dòng. Hàm chuẩn hóa dùng chung với `merchantKey` (bỏ dấu, chữ thường, gộp khoảng trắng; đ → d).
2. **Server `expense`:**
   - `ExpenseQueryDto` thêm `q`, `categoryId[]`, `minAmountMinor`, `maxAmountMinor`, `hasMedia`, `merchantKey`; `limit` cho phép 0. `totals` dùng chung mệnh đề `WHERE`. Cursor vẫn ổn định khi có bộ lọc.
   - `GET /expenses/places`.
   - Benchmark với 10.000 khoản/người. Thêm index `pg_trgm` chỉ khi p95 vượt mục tiêu đã chốt.
3. **Expo:**
   - Route `/search` và nút kính lúp trong `TabHeader` cho Nhật ký và Lịch.
   - `features/search` gồm `search-model.ts` (bộ lọc ↔ query string, debounce đếm 300 ms), sheet lọc với nút đếm, kết quả nhóm theo ngày. Kết quả làm mới khi nhận realtime `expense.changed`.

Kiểm tra: Jest/e2e cho từng bộ lọc và tổ hợp, `limit=0`, owner; Vitest cho `search-model`; tay "pho" → "Phở", đổi danh mục một khoản trong kết quả.

### Giai đoạn 5 — Ẩn số tiền và tóm tắt (F7, F4 phần tóm tắt)

1. **Expo:**
   - `MoneyVisibilityProvider` (lưu cục bộ) và component `<Money>`.
   - Thay dần các chỗ gọi `formatMoney` trong JSX hiển thị. Màn nhập/sửa giữ nguyên. Thêm lint rule hoặc grep check trong CI để chỗ mới không bỏ qua `<Money>`.
   - Công tắc ở Cài đặt › Giao diện và nút mắt trên header Thống kê.
2. **Server:**
   - `notificationAmountsHidden` áp dụng cho mọi nội dung push có số tiền (nhắc, cảnh báo, tóm tắt).
   - `SummaryService` và bảng `summary_schedules`, theo mẫu `ReminderService`: tuần (thứ Hai 9:00) và kỳ (ngày đầu kỳ 9:00). Bỏ qua kỳ không có khoản chi. Nội dung dựng từ `ReportService`, `deduplicationKey` theo thiết kế.
3. **Expo:** công tắc "Tóm tắt tuần và tháng" (kèm primer thông báo); chạm tóm tắt mở Thống kê đúng kỳ.

Kiểm tra: Vitest cho `<Money>` (nhãn trợ năng khi ẩn); Jest cho lịch tóm tắt (DST, đổi `startDay` giữa kỳ, không có khoản chi); push thật.

### Giai đoạn 6 — P2: Bản đồ (F8) và nhập dữ liệu (F9)

Chỉ bắt đầu khi Product xếp lịch P2. Hai phần độc lập với nhau.

**Bản đồ:**

1. Bản đồ dùng MapKit trên iOS và Google Maps SDK trên Android (đã chốt). Spike chọn lớp bọc `expo-maps` hay `react-native-maps` trên hai nền tảng: hiệu năng 300 ghim có ảnh, gom cụm, hành vi trong Expo Go. Google Maps API key cho Android cấp qua biến môi trường EAS, giới hạn theo package name và theo dõi chi phí.
2. Server `GET /expenses/map` (giới hạn 1.000 điểm, cờ `truncated`).
3. Expo: segmented "Lịch | Bản đồ" trong tab Lịch, ghim ảnh thu nhỏ, gom cụm, bottom sheet, trạng thái trống.

**Nhập dữ liệu:**

1. Thu thập file mẫu đã khử định danh từ người dùng thật cho từng nguồn. Đây là điều kiện bắt đầu: mục tiêu hỗ trợ mọi định dạng app nguồn xuất ra (CSV, Excel `.xlsx`/`.xls` và định dạng khác gặp trong mẫu), nhưng danh sách adapter và thứ tự làm chỉ chốt sau khi có mẫu. Viết fixture tổng hợp cho test; không commit file thật.
2. Migration: `import_jobs`, `expenses.import_job_id`, thêm `import` vào enum `source`.
3. Server module `import`:
   - Tầng đọc file theo định dạng (CSV, Excel, …) tách khỏi adapter theo app nguồn; cả hai là hàm thuần, có test.
   - Luồng upload → parse/preview → mapping → confirm (job nền giống `export`) → undo.
   - Idempotency theo dòng; xóa file theo BR-20.
   - Cập nhật consumer của `expenses` (`report`, `budget`, `export`, learner) để chấp nhận `source = import`. Learner **không** học từ khoản nhập.
4. Expo: thêm `expo-document-picker`; luồng 4 bước, xem trước, sửa ghép danh mục, kết quả, hoàn tác.

Kiểm tra: test adapter với fixture; e2e upload → confirm → undo; nhập cùng file hai lần; file 5 MB và 10.000 dòng; kiểm chéo hai tài khoản.

### Hoàn thiện sau mỗi giai đoạn

- Cập nhật OpenAPI, [backend](../technical-design/01-backend.md) (module, bảng, giới hạn đã sửa) và thiết kế 08 theo thực tế. Đổi trạng thái trong [docs/index.md](../index.md).
- Format-check các file đổi: `pnpm exec oxfmt --check <changed-files>`.
- Server: `pnpm --filter @billet/server lint`, `typecheck`, `test`, `test:e2e` (giai đoạn có đổi API/DB), `build`.
- Expo: `pnpm --dir apps/expo lint`, `typecheck`, `test`, `build`.
- Web: `pnpm --filter @billet/web typecheck` và `build` sau khi đổi response `budgets`/`expenses`, để chắc client web còn đọc được.

### Kết quả spike push (2026-12-17)

- Android: thông báo khi app ở nền hoặc đã tắt do FCM hiển thị, nên **không có nút hành động**; chạm vẫn mở `/capture`. Khi app đang mở, RNFirebase nhận tin và app hiển thị lại bằng `expo-notifications`, lúc đó có nút "Chụp ngay". Muốn có nút ở mọi trạng thái thì phải chuyển sang tin data-only và tự hiển thị trong background handler.
- Dev client mở lại app qua launcher nên mất dữ liệu thông báo khi cold start; bản release mở đúng route.
- Server gửi Android với `priority: 'high'` và kênh `default`; iOS có `aps.category = journal-reminder`.
- iOS dùng `useFrameworks: 'dynamic'` (RNFirebase 27 lấy Firebase qua Swift Package Manager).
- iOS (iPhone 15): FCM qua APNs tới được, có nút "Chụp ngay", chạm mở `/capture`. Khi app đang mở, iOS vẫn giao thông báo cho handler của `expo-notifications` nên app **không** hiển thị lại như Android (nếu không sẽ bị hai thông báo).

## 4. Issue đề xuất

Tạo trong project Billet trên Linear sau khi Product chốt. Label theo app.

| Issue                                               | Giai đoạn | Label            | Phụ thuộc              |
| --------------------------------------------------- | --------- | ---------------- | ---------------------- |
| Tích hợp push Firebase trên Expo                    | 0         | `expo`, `server` | —                      |
| Budget tính theo timezone tài khoản                 | 0         | `server`         | —                      |
| Chu kỳ ngân sách, hạn mức lặp lại, mức chi mỗi ngày | 1         | `server`, `expo` | Budget timezone        |
| Hạn mức theo danh mục                               | 2         | `server`, `expo` | Chu kỳ ngân sách       |
| Cảnh báo ngân sách                                  | 2         | `server`, `expo` | Push, Hạn mức danh mục |
| Giới thiệu đầu, checklist, xin quyền theo ngữ cảnh  | 3         | `expo`, `server` | Chu kỳ ngân sách       |
| Nhắc ghi chép có hành động                          | 3         | `expo`, `server` | Push                   |
| Tìm kiếm và lọc khoản chi                           | 4         | `server`, `expo` | —                      |
| Ẩn số tiền                                          | 5         | `expo`, `server` | —                      |
| Tóm tắt tuần và tháng                               | 5         | `server`, `expo` | Push, Chu kỳ ngân sách |
| Bản đồ khoảnh khắc (P2)                             | 6         | `expo`, `server` | Spike lớp bọc bản đồ   |
| Nhập dữ liệu từ app khác (P2)                       | 6         | `server`, `expo` | File mẫu               |

## 5. Rủi ro

| Rủi ro                                                               | Giảm thiểu                                                                              |
| -------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| Cấu hình Firebase/APNs sai làm push iOS không tới                    | Kiểm chứng trên máy thật ở giai đoạn 0 trước mọi tính năng dùng push                    |
| Thiếu file mẫu làm chậm phần nhập dữ liệu                            | Bắt đầu thu thập mẫu sớm, song song các giai đoạn P1; làm adapter theo thứ tự mẫu về    |
| Lỗi biên ngày khi đổi chu kỳ hoặc DST                                | Hàm thuần có test nhiều múi giờ; server là nguồn duy nhất tính `allowance`              |
| Hạn mức lặp lại làm người dùng cũ bất ngờ thấy ngân sách ở tháng sau | Ghi trong release note; Cài đặt hiển thị "Áp dụng từ tháng…" và nút "Bỏ hạn mức"        |
| Thông báo cảnh báo gây phiền                                         | Mỗi ngưỡng một lần mỗi kỳ; tắt được; đo tỷ lệ tắt sau pilot                             |
| Tìm kiếm chậm khi dữ liệu lớn                                        | Lọc theo khoảng thời gian trước; benchmark 10.000 khoản; `pg_trgm` khi cần              |
| Onboarding kéo dài thời gian tới khoản chi đầu tiên                  | Tối đa 4 màn, "Bỏ qua" mọi màn; đo thời gian từ đăng ký tới khoản đầu tiên trước và sau |
| Bỏ sót chỗ hiển thị số tiền khi ẩn                                   | Component `<Money>` và kiểm tra tự động cho `formatMoney` trong JSX                     |
| File nhập chứa dữ liệu nhạy cảm                                      | Không log nội dung, xóa file theo BR-20, fixture tổng hợp thay vì file thật             |
