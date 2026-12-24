# Release guide — App Store và Google Play

Hướng dẫn build, ký và phát hành app Expo (`apps/expo`) lên App Store và Google Play bằng EAS. Xem [Development guide](./development-guide.md) cho môi trường local.

- Trạng thái: cấu hình build đã có trong repo; chưa phát hành bản nào lên store.
- Cập nhật: 2026-11-21.

## Định danh cố định

Không đổi các giá trị này sau lần submit đầu tiên: store gắn app, dữ liệu Keychain và Sign in with Apple với chúng.

| Mục                         | Giá trị                          |
| --------------------------- | -------------------------------- |
| Tên hiển thị                | `Billet`                         |
| iOS bundle ID               | `vn.devt.billet`                 |
| iOS Share Extension         | `vn.devt.billet.share-extension` |
| App Group (app + extension) | `group.vn.devt.billet`           |
| Android application ID      | `vn.devt.billet`                 |
| URL scheme                  | `billet`                         |
| API production              | `https://billet.devt.vn/api/v1`  |
| Chính sách quyền riêng tư   | <https://billet.devt.vn/privacy> |
| Điều khoản                  | <https://billet.devt.vn/terms>   |

Nguồn: `apps/expo/app.json`, `apps/expo/eas.json`.

## Phiên bản và build number

- Version hiển thị (`CFBundleShortVersionString`, `versionName`) lấy từ `apps/expo/package.json` qua `app.config.js`. `apps/expo` là project pnpm riêng, không thuộc workspace gốc nên Changesets không quản lý nó: tăng version SemVer trong `apps/expo/package.json` bằng tay trong commit phát hành. Không đặt version trong `app.json`.
- Build number (`CFBundleVersion`, `versionCode`) do EAS quản lý (`appVersionSource: remote`) và tự tăng ở profile `production`. Không commit build number.
- Mỗi lần gửi store phải có build number mới; cùng version có thể có nhiều build.

## Build profile

| Profile       | Dùng cho                                  | Phân phối                  | API                               |
| ------------- | ----------------------------------------- | -------------------------- | --------------------------------- |
| `development` | Development client (thay `pnpm run:*`)    | Internal, iOS Simulator    | Biến môi trường EAS `development` |
| `preview`     | QA trên thiết bị thật trước khi gửi store | Internal (ad hoc iOS, APK) | Production                        |
| `production`  | App Store và Google Play                  | Store (IPA, AAB)           | Production                        |

Giá trị `EXPO_PUBLIC_*` không bí mật được khai báo trong `eas.json`. Các OAuth client ID của Google được đặt bằng biến môi trường EAS (`eas env:create`) cho môi trường `preview` và `production`; file `.env` local không được upload lên EAS vì bị Git ignore.

| Biến                                         | Nguồn      | Ghi chú                                                      |
| -------------------------------------------- | ---------- | ------------------------------------------------------------ |
| `EXPO_PUBLIC_BILLET_API_BASE_URL`            | `eas.json` | Phải là HTTPS; ATS chặn HTTP ngoài mạng local.               |
| `EXPO_PUBLIC_APPLE_SIGN_IN_ENABLED`          | `eas.json` | `true` ở bản store (App Review Guideline 4.8 khi có Google). |
| `EXPO_PUBLIC_APPLE_OAUTH_CLIENT_ID`          | `eas.json` | Bundle ID; native Apple token có audience là bundle ID.      |
| `EXPO_PUBLIC_GOOGLE_IOS_OAUTH_CLIENT_ID`     | EAS env    | iOS OAuth client cho `vn.devt.billet`.                       |
| `EXPO_PUBLIC_GOOGLE_ANDROID_OAUTH_CLIENT_ID` | EAS env    | Android OAuth client với SHA-1 của khóa ký Play App Signing. |
| `EXPO_PUBLIC_GOOGLE_WEB_OAUTH_CLIENT_ID`     | EAS env    | Web client dùng làm audience cho server.                     |

## Thiết lập một lần

### Expo / EAS

1. Cài CLI: `npm install --global eas-cli`, rồi `eas login`.
2. Trong `apps/expo`, chạy `eas init` để tạo project. Vì config là `app.config.js`, EAS in ra `extra.eas.projectId` (và `owner`) cần thêm thủ công vào `app.json`; commit thay đổi đó.
3. Tạo biến môi trường Google OAuth cho `preview` và `production` (`eas env:create --environment production --visibility plaintext ...`).
4. Tạo biến kiểu file cho cấu hình Firebase của từng môi trường: `GOOGLE_SERVICES_JSON` (`google-services.json`) và `GOOGLE_SERVICE_INFO_PLIST` (`GoogleService-Info.plist`), ví dụ `eas env:create --environment production --type file --visibility secret --name GOOGLE_SERVICES_JSON --value ./google-services.json`. Thiếu hai biến này thì bản build không có push.

### Apple

1. Đăng ký Apple Developer Program (tài khoản cá nhân hoặc tổ chức; tên người bán hiển thị trên App Store).
2. Trong Certificates, Identifiers & Profiles: tạo App ID `vn.devt.billet` (bật **App Groups** và **Sign in with Apple**) và `vn.devt.billet.share-extension` (bật **App Groups**); gán cả hai vào App Group `group.vn.devt.billet`. EAS có thể tự tạo identifier khi build lần đầu, nhưng kiểm tra lại capability.
3. Tạo app trong App Store Connect với bundle ID `vn.devt.billet`, rồi thêm `ascAppId` vào `submit.production.ios` trong `eas.json`. Tạo App Store Connect API key và lưu vào EAS credentials (`eas credentials`) để `eas submit` không cần đăng nhập Apple ID.
4. Để EAS quản lý distribution certificate và provisioning profile cho cả app và Share Extension. App ID `vn.devt.billet` cần thêm capability **Push Notifications**.
5. Tạo APNs authentication key (`.p8`) trong Keys và upload vào Firebase → Project settings → Cloud Messaging, nếu không push trên iOS không tới.

### Google Play

1. Đăng ký Google Play Console. Tài khoản **cá nhân** tạo sau 13/11/2023 phải chạy closed testing với ít nhất 12 tester liên tục 14 ngày trước khi được xin quyền phát hành production; tính thời gian này vào kế hoạch.
2. Tạo app `Billet`, bật Play App Signing (mặc định).
3. Bản AAB đầu tiên phải upload thủ công trong Play Console (Internal testing); các bản sau dùng `eas submit`.
4. Tạo service account có quyền release trên Google Cloud, mời vào Play Console và upload JSON key vào EAS credentials. Không đặt key trong repo (`keys/` bị Git ignore).
5. Lấy SHA-1 của **app signing key** (Play Console → Test and release → App integrity) và tạo Android OAuth client cho `vn.devt.billet`; nếu cài APK `preview` ngoài Play, thêm SHA-1 của upload key do EAS quản lý.

### Server production

- `https://billet.devt.vn/api/v1/health` phải trả `200` trước khi build: app không có chế độ offline cho đăng nhập lần đầu và reviewer sẽ từ chối nếu không đăng nhập được.
- `AUTH_APPLE_OIDC_CLIENT_IDS` chứa `vn.devt.billet`; `AUTH_GOOGLE_OIDC_CLIENT_IDS` chứa các Google client ID dùng trong app.
- `FCM_ENABLED=true` và `FCM_SERVICE_ACCOUNT_FILE` trỏ tới service account Firebase Admin của project Billet (mount từ ngoài image, không commit).
- Tạo tài khoản demo trên production cho App Review và Google Play (không dùng tài khoản seed `devt` của môi trường local) và nạp sẵn vài khoản chi có ảnh.

## Hồ sơ trên store

### Nội dung chung

- Danh mục: Finance. Không quảng cáo, không mua trong app, không nhắm tới trẻ em.
- Mô tả, từ khóa và ảnh chụp màn hình tiếng Việt (bổ sung tiếng Anh nếu phát hành ngoài Việt Nam).
- Ảnh chụp: iPhone 6.9", **iPad 13"** (bắt buộc vì `ios.supportsTablet` đang là `true`; đặt `false` nếu chưa muốn hỗ trợ iPad), Android phone và feature graphic 1024×500.
- Thông tin đăng nhập demo và ghi chú cho reviewer: Face ID/vân tay là tùy chọn; OCR chạy trên thiết bị; gợi ý tự động phụ thuộc cấu hình server.

### Quyền truy cập trong app

| Quyền                   | Lý do (đã khai trong `app.json`)                                             |
| ----------------------- | ---------------------------------------------------------------------------- |
| Camera                  | Chụp biên lai và khoảnh khắc chi tiêu                                        |
| Thư viện ảnh            | Chọn ảnh biên lai (Android dùng Photo Picker, không xin `READ_MEDIA_IMAGES`) |
| Vị trí khi đang dùng    | Điền nơi chi tiêu khi người dùng bật “Dùng vị trí”                           |
| Face ID / sinh trắc học | Khóa nhật ký chi tiêu                                                        |
| Thông báo               | Nhắc ghi chép hằng ngày; chỉ xin khi người dùng bật nhắc                     |

`RECORD_AUDIO` và `SYSTEM_ALERT_WINDOW` bị chặn trên Android; app không dùng vị trí nền.

### App Privacy (Apple) và Data safety (Google)

Khai báo phải khớp [Chính sách quyền riêng tư](https://billet.devt.vn/privacy). Dữ liệu được liên kết với danh tính người dùng, không dùng để theo dõi (tracking) hoặc quảng cáo, được mã hóa khi truyền và người dùng có thể yêu cầu xóa.

| Loại dữ liệu                         | Mục đích                      |
| ------------------------------------ | ----------------------------- |
| Tên, email, số điện thoại            | Tài khoản, xác minh           |
| User ID                              | Chức năng app                 |
| Thông tin tài chính (khoản chi)      | Chức năng app                 |
| Ảnh                                  | Chức năng app, gợi ý chi tiêu |
| Vị trí chính xác/gần đúng (tùy chọn) | Chức năng app                 |
| Chẩn đoán, sự cố, dữ liệu sử dụng    | Phân tích, cải thiện sản phẩm |

### Xóa tài khoản

- Trong app: Hồ sơ → Xóa tài khoản (đáp ứng App Review Guideline 5.1.1(v)).
- Google Play yêu cầu thêm URL web để yêu cầu xóa: dùng <https://billet.devt.vn/privacy> (mục 11). Mục này hiện chỉ mô tả yêu cầu qua email; nên bổ sung hướng dẫn xóa trong app trước khi submit.

### Export compliance

App chỉ dùng HTTPS/TLS và mã hóa của hệ điều hành, nên được miễn; `ios.config.usesNonExemptEncryption` là `false` để App Store Connect không hỏi lại mỗi build.

## Quy trình phát hành

1. Tăng `version` trong `apps/expo/package.json` (ví dụ `1.0.0` cho bản store đầu tiên) và merge vào `main`.
2. Kiểm tra app: `pnpm --dir apps/expo lint`, `typecheck`, `test`, `build`.
3. Build bản QA: `pnpm --dir apps/expo eas:build:preview`; cài lên iPhone/Android thật và kiểm tra đăng nhập (mật khẩu, Google, Apple), chụp/chọn ảnh, OCR, share ảnh từ app khác, khóa sinh trắc học và xóa tài khoản trên API production.
4. Build bản store: `pnpm --dir apps/expo eas:build:production`.
5. Gửi store: `pnpm --dir apps/expo eas:submit:production` (iOS vào TestFlight; Android vào track `internal` ở trạng thái draft).
6. Kiểm tra trên TestFlight và Internal testing, rồi promote: App Store Connect → Submit for Review; Play Console → closed testing/production.

Hai store không hỗ trợ hạ build number hoặc thu hồi bản đã phát hành; sửa lỗi bằng một build mới.
