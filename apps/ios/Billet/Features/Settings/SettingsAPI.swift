import Foundation

extension APIClient {
    /// Saves the patch. The server reschedules reminders only when asked to, so changes that move
    /// them are followed by a sync.
    @discardableResult
    func updateSettings(_ patch: SettingsPatch) async throws -> Settings {
        let settings: Settings = try await send(.patch, "/profile/settings", body: .json(patch))
        if patch.affectsReminders { try await perform(.post, "/reminders/sync") }
        return settings
    }
}
