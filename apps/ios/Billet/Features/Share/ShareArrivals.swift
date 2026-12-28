import Foundation
import Observation

/// Photos handed over by the share extension: the one waiting, and the one being reviewed.
@MainActor @Observable
final class ShareArrivals {
    private(set) var waiting: ShareInbox.Image?
    @ObservationIgnored private var opened: ShareInbox.Image?
    @ObservationIgnored private let inbox: ShareInbox?

    init(inbox: ShareInbox? = ShareInbox()) { self.inbox = inbox }

    /// Read on every activation, because the extension cannot always open the app.
    func check() {
        guard let inbox else { return }
        let next = inbox.waiting()
        waiting = next?.id == opened?.id ? nil : next
        inbox.clean(keep: [next, opened].compactMap { $0 })
    }

    func file(_ image: ShareInbox.Image) -> URL? { inbox?.file(image) }

    /// The photo is on the review screen now. One that it replaces is deleted.
    func open(_ image: ShareInbox.Image) {
        let previous = opened
        opened = image
        waiting = nil
        if let previous, previous.id != image.id { inbox?.remove(previous) }
    }

    /// The photo was saved, dropped or declined.
    func complete(id: String) {
        if opened?.id == id, let image = opened {
            opened = nil
            inbox?.remove(image)
        } else if let image = waiting, image.id == id {
            waiting = nil
            inbox?.remove(image)
            // The photo still under review must survive a restart.
            if let opened { try? inbox?.point(to: opened) }
        }
    }

    func clear() {
        waiting = nil
        opened = nil
        inbox?.clear()
    }
}

enum DraftState { case idle, clean, dirty, saving }

/// What to do with a shared photo that arrives while something may be on the review screen.
enum ArrivalDecision: Equatable {
    case open, replace, ask, wait

    init(draft: DraftState) {
        self = switch draft {
        case .idle: .open
        case .clean: .replace
        case .dirty: .ask
        case .saving: .wait
        }
    }
}
