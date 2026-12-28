# Development guide

Hướng dẫn thiết lập, chạy và vận hành repository Billet. Xem [tổng quan dự án](../README.md) và [mục lục tài liệu](./index.md) để chọn tài liệu theo nhu cầu.

## Prerequisites

- Node.js 22 or newer
- pnpm 12.8.1 (Corepack recommended)
- Docker and Docker Compose (optional)
- Expo Go, or Xcode / Android Studio to build the Expo development client (optional; see [Expo development build](#expo-development-build))

## Setup

```sh
corepack enable
pnpm install
cp apps/server/.env.example apps/server/.env
cp apps/web/.env.example apps/web/.env
cp apps/expo/.env.example apps/expo/.env
pnpm dev
```

The default development URLs are:

- Server health: <http://localhost:6701/api/v1/health>
- Server API docs: <http://localhost:6701/docs>
- Server realtime: `ws://localhost:6701/ws`
- Web: <http://localhost:6702>
- Web health page: <http://localhost:6702/health>
- Expo/Metro: run `pnpm dev:expo` and use the URL or QR code printed by Expo (port `6703`)

## Commands

| Command                | Purpose                            |
| ---------------------- | ---------------------------------- |
| `pnpm dev`             | Run all apps in parallel           |
| `pnpm dev:server`      | Run only the NestJS API            |
| `pnpm dev:web`         | Run only the Vite web app          |
| `pnpm dev:expo`        | Run the preserved Expo app         |
| `pnpm changeset`       | Record an app-facing change        |
| `pnpm release:check`   | Validate release metadata          |
| `pnpm release:version` | Update app versions and changelogs |
| `pnpm build`           | Build the server and web app       |
| `pnpm lint`            | Lint every app                     |
| `pnpm typecheck`       | Type-check every app               |
| `pnpm test`            | Run every test suite               |
| `pnpm format`          | Format repository files            |
| `pnpm format:check`    | Check formatting without writes    |

Run an app command with pnpm filters, for example:

```sh
pnpm --filter @billet/server test:e2e
pnpm --filter @billet/web preview
```

## Native iOS app

The SwiftUI app in `apps/ios` is built with Xcode and XcodeGen, outside the pnpm workspace and Docker Compose. Its [README](../apps/ios/README.md) covers setup, configuration, the mock API and tests. It uses the same bundle ID as the Expo app, so only one of them can be installed on a device at a time.

## Native Android app

The Jetpack Compose app in `apps/android` is built with Gradle, outside the pnpm workspace and Docker Compose. Its [README](../apps/android/README.md) covers setup, configuration, signing and tests. Debug builds use the application ID `vn.devt.billet.debug` and can sit next to the Expo app; release builds use `vn.devt.billet` and replace it.

## Expo development build

Photo expense suggestions read receipts with on-device OCR from the local Expo module `apps/expo/modules/billet-ocr` (Apple Vision on iOS, ML Kit Text Recognition v2 on Android). Native modules do not run in Expo Go, so the Expo app uses a development build (`expo-dev-client`) generated with prebuild. `apps/expo/ios` and `apps/expo/android` are generated output and ignored by Git; never commit them.

```sh
cd apps/expo
pnpm prebuild      # generate ios/ and android/ from app.json and config plugins
pnpm run:ios       # build and install the development client on an iOS Simulator (Xcode)
pnpm run:android   # build and install it on an Android emulator or device (JDK 17, Android SDK)
pnpm dev           # start Metro on port 6703; open the project from the installed development client
```

Run `pnpm prebuild` again after adding a native dependency, changing a config plugin in `app.json`, or editing `modules/billet-ocr`. Use `pnpm prebuild --clean` to regenerate the native folders from scratch (this discards local edits inside `ios/` and `android/`).

- Expo Go still works with `pnpm --dir apps/expo start:go` (the Docker Compose Expo service also starts in Expo Go mode). Expo Go and the web build have no OCR: that branch is skipped and suggestions come only from the server Decision API and rules, if enabled.
- Suggestions only appear when the server enables them (`EXPENSE_DECISION_PROVIDER` other than `disabled` for the Decision API) and the account settings allow them (Profile → “Gợi ý tự động”). Manual entry always works.
- Location is used only when the user turns on “Dùng vị trí” and has already granted Billet foreground location permission; Billet never asks for permission just to make a suggestion.

### Test push notifications

Push uses Firebase Cloud Messaging on both platforms: `@react-native-firebase/messaging` gets the FCM token and `expo-notifications` handles permission, foreground display and the "Chụp ngay" reminder action. Push is built in only when Firebase client configuration is present; without it the app builds and runs with push disabled (Expo Go and web always have it disabled).

1. From the Firebase console of the Billet project, download `google-services.json` (Android, package `vn.devt.billet`) and `GoogleService-Info.plist` (iOS, bundle `vn.devt.billet`) into `apps/expo/`. Both are ignored by Git and Docker; EAS builds read them from the file environment variables `GOOGLE_SERVICES_JSON` and `GOOGLE_SERVICE_INFO_PLIST` instead.
2. For iOS delivery, upload an APNs authentication key (`.p8`) in Firebase → Project settings → Cloud Messaging.
3. On the server, set `FCM_ENABLED=true` and `FCM_SERVICE_ACCOUNT_FILE` to the Firebase Admin service-account JSON (for Docker, mount `keys/` at `/keys`).
4. Run `pnpm prebuild`, then build the development client (`pnpm run:android`, or Xcode/`xcodebuild` with your team for a physical iPhone). iOS uses dynamic frameworks because React Native Firebase resolves the Firebase SDK through Swift Package Manager.
5. Turn on Settings → Nhắc ghi chép → Nhắc mỗi ngày: the app asks for notification permission at that moment and registers the device with `POST /notifications/devices`. Logging out unregisters it.

A physical Android device reaches Metro and a Mac-hosted API through `adb reverse tcp:6703 tcp:6703` and `adb reverse tcp:6701 tcp:6701`. A development client relaunches through its launcher, so a notification tapped while the app is fully closed opens the journal instead of its route; check that case with a release build (`pnpm run:android --variant release`).

### Test Expo share intake

Share intake requires the generated development client; Expo Go and the web export intentionally disable the native adapter. The config plugin generates the iOS Share Extension with App Group `group.vn.devt.billet`, bundle ID `vn.devt.billet.share-extension`, and the Android single-image `ACTION_SEND` filter with `MainActivity.launchMode=singleTask`. Enable the same App Group for both iOS identifiers in Apple Developer before signing a device or release build.

After `pnpm prebuild`, build the client with `pnpm run:ios` or `pnpm run:android`. On iOS Simulator, add a PNG or JPEG to Photos, share it, and select Billet; device validation must also use a signed build because extension signing and source-app behavior can differ from Simulator. On Android emulator or device, share one image from Photos or Files and select Billet. Verify the image opens in review only after login and biometric unlock, can be discarded or saved once, does not return after reopening from Recents, and expires or is removed on logout. PDF, text, links, and multiple images are intentionally unsupported.

## Docker

Build and run PostgreSQL, the API, web application, and the preserved Expo/Metro server:

```sh
cp .env.example .env
cp apps/server/.env.example apps/server/.env
cp apps/web/.env.example apps/web/.env
cp apps/expo/.env.example apps/expo/.env
docker compose up --build
```

The dedicated Compose gateway container is available on <http://localhost:6700>. It proxies `/` to the web container, `/api` to the API, `/expo` to Expo/Metro, `/ws` to the realtime server, and `/docs` to the API documentation. Each application container also keeps a dedicated published port for direct access: API `6701`, web `6702`, and Expo/Metro `6703`. Native builds are produced with their platform toolchains and are not served by Docker Compose.

Each Docker application service reads its own `apps/<app>/.env` file. For a physical device using the Compose-hosted Expo bundle, configure `apps/expo/.env` with the reachable gateway and packager host:

```dotenv
EXPO_PUBLIC_BILLET_API_BASE_URL=http://192.168.1.10:6700/api/v1
EXPO_TOKEN=replace-with-an-expo-access-token
EXPO_PACKAGER_HOSTNAME=192.168.1.10
```

Keep `EXPO_TOKEN` private and never prefix it with `EXPO_PUBLIC_`. The phone and development machine must be on the same network.

PostgreSQL is exposed on local port `6710`; the server applies checked-in migrations when it starts.

## Port allocation

Billet reserves ports by service ownership. For Docker Compose, the published application ports are:

- `6700`: main gateway (`billet.devt.vn` in production).
- `6701`: direct API access.
- `6702`: direct web access.
- `6703`: direct Expo/Metro access.
- `6710–6719`: external infrastructure used by the application, such as PostgreSQL, Redis, or local emulators. PostgreSQL should use `6710` when introduced.

Container, published, and non-Compose development ports are aligned for each service: API `6701`, web `6702`, and Expo/Metro `6703`.

Do not assign a port outside these ranges without updating this policy and checking for collisions across local and Docker environments.

## Environment variables

Every app has a committed `.env.example` containing safe development defaults. Copy it to `.env` in the same app directory before running Docker Compose; all real environment files are ignored. Compose overrides only container-specific values such as internal hostnames and ports. Variables prefixed with `VITE_` or `EXPO_PUBLIC_` are bundled into client applications and must never contain secrets. The web `.env` is mounted only for the Vite build and is not copied into the resulting image. The root `.env` is reserved for Docker Compose host settings such as `COMPOSE_*_HOST_PORT` values. The example reserves ports `6700–6703` and `6710`; clear an individual value to let Docker allocate an available host port instead.

## Architecture notes

- The server uses Nest modules, global configuration, validation, CORS, and shutdown hooks.
- The web app uses feature-first folders, centralized routes/providers, React Query, Tailwind CSS, and Vitest.
- Mobile session restoration (Expo) keeps the saved access token during network or server failures. Only a `401` response from session validation clears the token and requires login again; explicit logout also clears it.

See [AGENTS.md](../AGENTS.md) for repository rules and completion checks.

## Versions and changelogs

The server and web apps are versioned independently with [Changesets](https://github.com/changesets/changesets). For a change that affects a shipped app, run `pnpm changeset`, select every affected app, choose the SemVer bump, and commit the generated `.changeset/*.md` file with the code. Pure documentation, test, refactor, and CI changes do not need a changeset.

After changes reach `main`, the release metadata workflow maintains a Version Packages pull request. That pull request consumes pending changesets and updates the selected app manifests and their `apps/<app>/CHANGELOG.md` files.

Run `pnpm release:check` locally to validate the release metadata.

The Expo app is a standalone pnpm project outside the root workspace, so Changesets does not version it; App Store and Google Play builds and their versions follow the [release guide](./release-guide.md).
