# Android agent guide

These instructions extend the repository-level `AGENTS.md` for `apps/android`.

## Architecture

- Keep navigation and wiring between features in `app`. A `feature/<feature>` package must not reach into another feature's internals; move shared code to `core`.
- Build on the existing theme and controls in `core/ui`. Check both light and dark theme.
- Preserve content descriptions, roles, 48dp touch targets and support for large text.
- The app is a separate Gradle project, outside the pnpm workspace. It does not claim a local service port.
- Keep suggestion keys compatible with `apps/expo/features/suggestion/test-vectors.json`.

## Scoped completion checks

- Run the closest relevant test first: `./gradlew testDebugUnitTest --tests '<pattern>'`.
- Run `./gradlew testDebugUnitTest lintDebug assembleDebug` for Kotlin, resource or dependency changes.
- Run `./gradlew assembleRelease` when dependencies, reflection, serialization or ProGuard rules change.
- Run `./gradlew recordRoborazziDebug` and look at the images for UI changes.
- Check the camera, OCR, biometrics, location, push and Google sign-in on a device when a change touches them.
