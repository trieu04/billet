# Billet for iOS

Native SwiftUI client for Billet, with the features of the Expo app in `apps/expo`. iPhone only, iOS 18 or later; Liquid Glass is used on iOS 26 and later.

## Run

Requires Xcode 26 or later and [XcodeGen](https://github.com/yonaskolb/XcodeGen). `Billet.xcodeproj` is generated from `project.yml` and ignored by Git.

```bash
cd apps/ios
xcodegen generate
open Billet.xcodeproj
```

The simulator calls the API at `http://localhost:6701/api/v1`. Start the real server (see the [development guide](../../docs/development-guide.md)), or the in-memory mock on the same port:

```bash
node Tools/mock-api.mjs
```

The mock takes any username with the password `devt`, and keeps data until it stops. `GET /mock/reset` restores the sample data; `GET /mock/reset?empty` starts with no expenses. `GET /mock/providers?id=openai&name=OpenAI` adds an AI provider.

## Configuration

Everything in `Config/*.xcconfig` ships inside the app, so never put secrets there. Override values in the ignored `Config/Local.xcconfig`:

| Setting                      | Purpose                                                                       |
| ---------------------------- | ----------------------------------------------------------------------------- |
| `API_BASE_URL`               | API address. Debug builds on a device and Release builds use the hosted API   |
| `GOOGLE_IOS_OAUTH_CLIENT_ID` | iOS OAuth client. Without it the Google button is hidden                      |
| `APPLE_SIGN_IN_ENABLED`      | `YES` shows Sign in with Apple; the App ID needs the capability               |
| `BILLET_ENTITLEMENTS`        | Entitlements file; use the one with Apple sign-in together with the row above |

The app asks before it sends photos to an AI provider. The server names the providers (`decisionProviders` in `GET /suggestion-config`), the app keeps one answer per provider and account, and asks again when a new one appears, so changing the provider needs no app release. Update the privacy policy before the server switches. When a provider starts to receive other data than the sheet lists, change the text and raise the version in `PhotoConsent`.

Push needs a Firebase client file at `Config/GoogleService-Info.plist` (ignored) or a path in `GOOGLE_SERVICE_INFO_PLIST`. Without it the app builds and reports push as unavailable.

The bundle ID is `vn.devt.billet`, the same as the Expo app: installing one replaces the other. Sharing uses the App Group `group.vn.devt.billet`, which both the app and `BilletShare` need when signing.

## Structure

- `Billet/App`: entry point, tabs and the wiring between features.
- `Billet/Features/<feature>`: screens, models and requests of one feature.
- `Billet/Core`: API client, session, money, dates and routing.
- `Billet/Design`: colours, text styles and shared controls.
- `Shared`: code used by both the app and the Share Extension.
- `BilletShare`: the Share Extension.
- `Tools/mock-api.mjs`: the mock API.

## Test

Unit tests need no server. UI tests need the mock API, not the real server, and are skipped when it is not running.

```bash
xcodebuild test -project Billet.xcodeproj -scheme Billet -destination 'platform=iOS Simulator,name=iPhone 16' -only-testing:BilletTests
```

```bash
xcodebuild test -project Billet.xcodeproj -scheme Billet -destination 'platform=iOS Simulator,name=iPhone 16' -only-testing:BilletUITests -collect-test-diagnostics never
```

The camera, push, Face ID, Google and Apple sign-in, and the Share Extension need a signed build on a real iPhone.

## Differences from the Expo app

- Real dark mode, following the system or set in the profile.
- Amounts in currencies with minor units, such as USD, are shown in major units; Expo shows the raw minor amount.
- iPhone only, while the Expo configuration allows iPad.
- Photos go to the AI provider only after the user agrees, and the profile links to the privacy policy and terms.
- The development-only map spike screen is not ported.
