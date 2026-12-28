# iOS agent guide

These instructions extend the repository-level `AGENTS.md` for `apps/ios`.

## Architecture

- `App` composes features, features use `Core` and `Design`, and `Shared` holds only what the Share Extension also needs.
- Edit `project.yml`, never the generated `Billet.xcodeproj`. Run `xcodegen generate` after adding or removing files.
- Keep user-facing text in Vietnamese, and money in integer minor units until it is formatted.
- Respect the “Ẩn số tiền” setting: show amounts through `MoneyText` or `MoneyVisibility`.
- Use `Theme` colours so both appearances work, and text styles so Dynamic Type works.

## Scoped completion checks

- Build the `Billet` scheme and run `BilletTests` for any Swift change.
- Run the affected `BilletUITests` journey against `Tools/mock-api.mjs` when a flow or its accessibility labels change.
- Check changed screens in light, dark and a large text size on the simulator.
- Update `Tools/mock-api.mjs` when a request or response contract changes.
- Format-check changed Markdown, JSON and JavaScript with `pnpm exec oxfmt --check <changed-files>` from the repository root.
