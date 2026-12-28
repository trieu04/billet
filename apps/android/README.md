# Billet for Android

Native Kotlin and Jetpack Compose client for Billet, with the features of the Expo app in `apps/expo`. Android 8.0 (API 26) or later.

## Run

Requires JDK 17 and the Android SDK with platform 37. Set the SDK path in `ANDROID_HOME` or `local.properties` (`sdk.dir`), or open `apps/android` in Android Studio.

```bash
cd apps/android
./gradlew installDebug
```

Debug builds call the API at `http://localhost:6701/api/v1`. Start the server (see the [development guide](../../docs/development-guide.md)), then forward the port from the emulator or USB device:

```bash
adb reverse tcp:6701 tcp:6701
```

Debug builds use the application ID `vn.devt.billet.debug`, so they install next to the Expo app. Release builds use `vn.devt.billet`: they replace an Expo build signed with the same key, and cannot be installed over one signed with a different key.

## Configuration

Each value is read from an environment variable, then a Gradle property (`-P`), then the ignored `local.properties`.

| Setting                         | Purpose                                                                                         |
| ------------------------------- | ----------------------------------------------------------------------------------------------- |
| `BILLET_API_BASE_URL`           | API address. Defaults to localhost in debug and the hosted API in release                       |
| `BILLET_GOOGLE_WEB_CLIENT_ID`   | Google **web** OAuth client, the audience the server checks. Without it the button is hidden    |
| `BILLET_VERSION_CODE`           | Version code, `1` by default. Every upload to Google Play needs a higher one than the last      |
| `BILLET_RELEASE_STORE_FILE`     | Release keystore, absolute or relative to `app/`. Without it the release build is left unsigned |
| `BILLET_RELEASE_STORE_PASSWORD` | Keystore password. Secret                                                                       |
| `BILLET_RELEASE_KEY_ALIAS`      | Key alias                                                                                       |
| `BILLET_RELEASE_KEY_PASSWORD`   | Key password. Secret                                                                            |

The API address and Google client ID ship inside the app and are public. Never commit the keystore or its passwords.

Google sign-in also needs an Android OAuth client in the same Google Cloud project for each application ID and signing certificate SHA-1.

Push needs `app/google-services.json` (ignored) from the Firebase project. It must list both `vn.devt.billet` and `vn.devt.billet.debug`, or the variant that is missing will not build. Without the file the app builds and reports push as unavailable.

## Structure

- `app`: entry point, navigation, tabs and the wiring between features.
- `feature/<feature>`: screens, models and requests of one feature.
- `core`: API client, session, storage, formatting, theme and shared controls.

These are packages under `app/src/main/kotlin/vn/devt/billet`. Dependencies go from `app` to `feature` to `core`.

## Test

Tests run on the JVM and need no device or server. They cover the models, the main flows of the whole app against a fake API, and screenshots of the main screens in light and dark theme.

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

To write the screenshots to `app/build/outputs/screens`:

```bash
./gradlew recordRoborazziDebug
```

`KeysTest` reads `apps/expo/features/suggestion/test-vectors.json`, so both apps produce the same learning keys.

The camera, receipt OCR, biometric lock, location, push and Google sign-in are not covered by these tests and need a real device.

## Differences from Expo

- Follows the system dark theme, and opens the capture button from every tab.
- Refreshing the session signs the user out only when the server rejects the token, not on a rate limit or timeout.
- Signing out also clears cached photos and exported files.
- Photos picked from the library lose their GPS metadata before upload.
- With the app lock on, the app's content is hidden in Recents.
- `/expenses/map` is a development spike in Expo and is not ported.
