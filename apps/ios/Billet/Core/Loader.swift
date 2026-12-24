import Foundation
import Observation

/// Loads one value for a screen. Only the newest request may change the state, so a slow earlier
/// response never replaces a newer one, and a failed reload keeps what is already on screen.
@MainActor @Observable
final class Loader<Value> {
    var value: Value?
    private(set) var error: String?
    private(set) var isLoading = false
    @ObservationIgnored private var latest = 0

    @discardableResult
    func load(_ operation: () async throws -> Value) async -> Bool {
        latest += 1
        let request = latest
        isLoading = true
        defer { if request == latest { isLoading = false } }
        do {
            let next = try await operation()
            guard request == latest else { return false }
            value = next
            error = nil
            return true
        } catch {
            guard request == latest, !error.isCancellation else { return false }
            self.error = error.userMessage("Không thể tải dữ liệu")
            return false
        }
    }

    func reset() {
        latest += 1
        value = nil
        error = nil
        isLoading = false
    }
}
