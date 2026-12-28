import Foundation
import Observation

/// Runs one request at a time and keeps its error for the form.
@MainActor @Observable
final class FormAction {
    private(set) var isBusy = false
    var error: String?

    func run(_ fallback: String, _ action: @escaping () async throws -> Void) {
        guard !isBusy else { return }
        isBusy = true
        error = nil
        Task {
            defer { isBusy = false }
            do {
                try await action()
            } catch where error.isCancellation {
            } catch {
                Haptics.warning()
                self.error = error.userMessage(fallback)
            }
        }
    }
}
