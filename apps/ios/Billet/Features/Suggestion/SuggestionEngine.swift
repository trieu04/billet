import CoreLocation
import Foundation
import Observation

/// Owns the account's suggestion configuration and creates one session per photo.
@MainActor @Observable
final class SuggestionEngine {
    private(set) var snapshot: SuggestionSnapshot?
    /// The account's answers on this device to sending photos, by provider id.
    private(set) var consents: [String: Bool] = [:]
    @ObservationIgnored private var userID: String?
    @ObservationIgnored private var generation = 0
    @ObservationIgnored private weak var current: SuggestionSession?
    @ObservationIgnored private let api: APIClient
    @ObservationIgnored private let directory: URL
    @ObservationIgnored private let defaults: UserDefaults

    init(api: APIClient, directory: URL? = nil, defaults: UserDefaults = .standard) {
        self.api = api
        self.defaults = defaults
        self.directory = directory ?? URL.applicationSupportDirectory.appending(path: "suggestion-config")
    }

    /// Reads the cached copy for the user and revalidates it. Offline, the cached copy stays.
    func load(userID: String) async {
        if self.userID != userID {
            self.userID = userID
            snapshot = (try? Data(contentsOf: file(userID))).flatMap(Self.decode)
            consents = PhotoConsent(defaults: defaults, userID: userID).answers
        }
        await refresh()
    }

    /// Cheap: the server answers 304 when nothing changed.
    func refresh() async {
        guard let userID else { return }
        var headers: [String: String] = [:]
        headers["If-None-Match"] = snapshot?.etag
        guard let (data, _) = try? await api.raw(.get, "/suggestion-config", headers: headers),
              self.userID == userID, let next = Self.decode(data)
        else { return }
        snapshot = next
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        try? data.write(to: file(userID), options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }

    func clear() {
        current?.cancel()
        userID = nil
        snapshot = nil
        consents = [:]
        try? FileManager.default.removeItem(at: directory)
    }

    /// Remembers the answer and passes it to the photo that is waiting for it.
    func answer(_ question: PhotoQuestion, _ allowed: Bool) {
        guard let userID else { return }
        for provider in question.providers { consents[provider.id] = allowed }
        PhotoConsent(defaults: defaults, userID: userID).save(consents)
        current?.answer(question, allowed)
    }

    /// A session for a photo; it starts when the review screen shows the photo. The one before it
    /// is over by then.
    func session(photo: URL, capturedAt: Date) -> SuggestionSession {
        current?.cancel()
        generation += 1
        let session = SuggestionSession(
            generation: generation, photo: photo, capturedAt: capturedAt, snapshot: snapshot,
            consents: consents, services: services)
        current = session
        return session
    }

    private var services: SuggestionServices {
        let api = api
        return SuggestionServices(
            recognizeText: { await PhotoText.recognize($0) },
            compress: { await DecisionImage.compress($0, $1) },
            decide: { [weak self] image, providers, placeKey, deadline in
                let result = try? await Self.requestInference(
                    api, image: image, providers: providers, placeKey: placeKey, deadline: deadline)
                // Learn who the provider is now, to ask with the next photo.
                if result?.needsConsent == true { Task { await self?.refresh() } }
                return result
            },
            placeKey: { await PlaceReader.existingPlaceKey() })
    }

    nonisolated static func requestInference(
        _ api: APIClient, image: Data, providers: [String], placeKey: String?, deadline: Duration
    ) async throws -> InferenceResult {
        var form = MultipartForm()
        form.field("clientRequestId", "photo-\(UUID().uuidString.lowercased())")
        form.field("timezone", TimeZone.current.identifier)
        form.field("locale", requestLocale(Locale.current.identifier(.bcp47)))
        form.field("consentedProviders", providers.joined(separator: ","))
        if let placeKey { form.field("placeKey", placeKey) }
        form.file("image", name: "photo.jpg", contentType: "image/jpeg", image)
        let milliseconds = max(0, Int(deadline / .milliseconds(1)))
        return try await api.send(
            .post, "/expense-inferences", body: .data(form.data, contentType: form.contentType),
            headers: ["X-Billet-Deadline-Ms": String(milliseconds)])
    }

    /// `vi-VN` from `vi-VN-u-hc-h23`; the server rejects Unicode extensions.
    nonisolated static func requestLocale(_ raw: String) -> String {
        let tags: [String] = raw.split { $0 == "-" || $0 == "_" }.map { String($0) }
        let kept: [String] = Array(tags.prefix { $0.count > 1 }.prefix(4))
        let locale = kept.joined(separator: "-")
        return locale.wholeMatch(of: /[A-Za-z]{2,3}(-[A-Za-z0-9]{2,8}){0,3}/) == nil ? "vi-VN" : locale
    }

    private static func decode(_ data: Data) -> SuggestionSnapshot? {
        try? JSONDecoder.billet.decode(SuggestionSnapshot.self, from: data)
    }

    private func file(_ userID: String) -> URL {
        let name = userID.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? "user"
        return directory.appending(path: "\(name).json")
    }
}

struct MultipartForm {
    private let boundary = "billet-\(UUID().uuidString)"
    private var body = Data()

    var contentType: String { "multipart/form-data; boundary=\(boundary)" }
    var data: Data { body + Data("--\(boundary)--\r\n".utf8) }

    mutating func field(_ name: String, _ value: String) {
        body += Data("--\(boundary)\r\nContent-Disposition: form-data; name=\"\(name)\"\r\n\r\n\(value)\r\n".utf8)
    }

    mutating func file(_ field: String, name: String, contentType: String, _ content: Data) {
        body += Data("--\(boundary)\r\nContent-Disposition: form-data; name=\"\(field)\"; filename=\"\(name)\"\r\nContent-Type: \(contentType)\r\n\r\n".utf8)
        body += content + Data("\r\n".utf8)
    }
}
