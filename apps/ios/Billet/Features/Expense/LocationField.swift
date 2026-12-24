import Foundation
import Observation

/// The place of an expense, typed or filled from the current position.
@MainActor @Observable
final class LocationField {
    private(set) var text: String
    private(set) var place: Place?
    private(set) var isLocating = false
    /// Set while the primer explains the permission; the value says whether it was denied before.
    var primer: Primer?
    var message: String?

    struct Primer: Identifiable { let id = UUID(); let denied: Bool }

    @ObservationIgnored private let reader = PlaceReader()
    /// Changes with every typed character, so a slow position never overwrites typing.
    @ObservationIgnored private var revision = 0

    init(_ text: String = "") { self.text = text }

    func type(_ value: String) {
        let value = String(value.prefix(240))
        guard value != text else { return }
        revision += 1
        text = value
        place = nil
    }

    func fillCurrentPlace() {
        message = nil
        switch reader.permission {
        case .granted: fill()
        case .undetermined: primer = Primer(denied: false)
        case .denied: primer = Primer(denied: true)
        }
    }

    func allow() {
        primer = nil
        Task {
            if await reader.requestPermission() == .granted {
                fill()
            } else {
                message = "Billet chưa có quyền truy cập vị trí. Bạn vẫn có thể nhập tay."
            }
        }
    }

    private func fill() {
        guard !isLocating else { return }
        isLocating = true
        let started = revision
        Task {
            defer { isLocating = false }
            guard let place = await reader.currentPlace() else {
                message = "Không lấy được vị trí hiện tại. Bạn vẫn có thể nhập tay."
                return
            }
            guard started == revision else { return }
            text = place.label
            self.place = place
            Haptics.tap()
        }
    }
}
