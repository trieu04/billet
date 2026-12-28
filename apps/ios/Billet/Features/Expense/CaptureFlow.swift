import Foundation
import Observation

/// The photo behind a new expense.
struct CapturedPhoto: Identifiable {
    enum Source: Equatable {
        case camera, library
        case sample(categoryCode: String)
        case shared(id: String)
    }

    let id = UUID()
    let url: URL
    let capturedAt: Date
    let source: Source
    let suggestions: SuggestionSession

    var sampleCategoryCode: String? {
        if case .sample(let code) = source { code } else { nil }
    }
    var sharedID: String? {
        if case .shared(let id) = source { id } else { nil }
    }
}

/// From taking a photo to seeing the expense in the journal.
@MainActor @Observable
final class CaptureFlow {
    /// Set while the review screen is up; otherwise the camera shows.
    private(set) var photo: CapturedPhoto?
    private(set) var saved: [Expense] = []
    /// The newest save, highlighted once in the journal.
    var justSaved: String?
    var draft: DraftState = .idle { didSet { router.captureHasDraft = draft == .dirty || draft == .saving } }

    @ObservationIgnored private let router: Router
    @ObservationIgnored private let suggestions: SuggestionEngine
    @ObservationIgnored private let arrivals: ShareArrivals
    @ObservationIgnored private let media: MediaStore

    init(router: Router, suggestions: SuggestionEngine, arrivals: ShareArrivals, media: MediaStore) {
        self.router = router
        self.suggestions = suggestions
        self.arrivals = arrivals
        self.media = media
    }

    /// Writes the picture to a temporary file and opens the review.
    func review(jpeg: Data, source: CapturedPhoto.Source) throws {
        let url = URL.temporaryDirectory.appending(path: "capture-\(UUID().uuidString).jpg")
        try jpeg.write(to: url, options: .atomic)
        review(url, capturedAt: Date(), source: source)
    }

    /// Samples carry their own category and are no receipts, so they skip the suggestions.
    func review(sample: PlaceholderPhoto) {
        guard let url = sample.url else { return }
        review(url, capturedAt: Date(), source: .sample(categoryCode: sample.categoryCode))
    }

    func enterManually() {
        review(sample: .manualEntry)
        router.capture()
    }

    func review(shared image: ShareInbox.Image) {
        guard let url = arrivals.file(image) else { return }
        arrivals.open(image)
        review(url, capturedAt: image.receivedAt, source: .shared(id: image.id))
        router.capture()
    }

    private func review(_ url: URL, capturedAt: Date, source: CapturedPhoto.Source) {
        photo?.suggestions.cancel()
        if let photo, photo.source == .camera || photo.source == .library { try? FileManager.default.removeItem(at: photo.url) }
        let session: SuggestionSession = if case .sample = source {
            .manual(capturedAt: capturedAt)
        } else {
            suggestions.session(photo: url, capturedAt: capturedAt)
        }
        draft = .clean
        photo = CapturedPhoto(url: url, capturedAt: capturedAt, source: source, suggestions: session)
    }

    /// Drops the photo and shows the camera again.
    func discardPhoto() {
        photo?.suggestions.cancel()
        release()
    }

    func close() {
        discardPhoto()
        router.isCapturing = false
    }

    func didSave(_ expense: Expense) {
        photo?.suggestions.finish()
        if let photo, let mediaID = expense.mediaAssetId {
            // The picture is already here; no need to download it for the journal.
            let copy = URL.temporaryDirectory.appending(path: "saved-\(UUID().uuidString).jpg")
            try? FileManager.default.copyItem(at: photo.url, to: copy)
            Task { [media] in
                await media.store(copy, for: mediaID)
                try? FileManager.default.removeItem(at: copy)
            }
        }
        saved.insert(expense, at: 0)
        justSaved = expense.id
        release()
        router.isCapturing = false
        router.tab = .journal
        router.dataChanged()
    }

    func reconcile(with expenses: [Expense]) {
        let known = Set(expenses.map(\.id))
        saved.removeAll { known.contains($0.id) }
    }

    func remove(_ id: String) { saved.removeAll { $0.id == id } }

    func reset() {
        discardPhoto()
        saved = []
        justSaved = nil
    }

    private func release() {
        if let photo {
            switch photo.source {
            case .shared(let id): arrivals.complete(id: id)
            case .camera, .library: try? FileManager.default.removeItem(at: photo.url)
            case .sample: break
            }
        }
        photo = nil
        draft = .idle
    }
}
