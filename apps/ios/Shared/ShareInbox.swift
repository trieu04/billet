import Foundation

/// The single slot where the share extension leaves a photo for the app. The photo is written
/// first and the manifest last, so a manifest always points at a complete file.
struct ShareInbox: Sendable {
    static let group = "group.vn.devt.billet"
    static let lifetime: TimeInterval = 24 * 60 * 60
    static let maxPixel: CGFloat = 3000

    struct Image: Codable, Equatable, Sendable {
        var id: String
        var receivedAt: Date
    }

    let directory: URL

    /// `nil` when the App Group is not part of the build's signing.
    init?() {
        guard let container = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: Self.group)
        else { return nil }
        self.init(directory: container.appending(path: "share-inbox", directoryHint: .isDirectory))
    }

    init(directory: URL) { self.directory = directory }

    private var manifest: URL { directory.appending(path: "manifest.json") }
    func file(_ image: Image) -> URL { directory.appending(path: "\(image.id).jpg") }

    /// Stores a JPEG and makes it the waiting photo. The previous one stays on disk until the app
    /// cleans up, because it may still be on the review screen.
    @discardableResult
    func store(_ jpeg: Data, now: Date = Date()) throws -> Image {
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let image = Image(id: UUID().uuidString, receivedAt: now)
        try jpeg.write(to: file(image), options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        try point(to: image)
        return image
    }

    func point(to image: Image) throws {
        try JSONEncoder().encode(image).write(to: manifest, options: .atomic)
    }

    /// The waiting photo, unless it is older than a day or its file is gone.
    func waiting(now: Date = Date()) -> Image? {
        guard let data = try? Data(contentsOf: manifest),
              let image = try? JSONDecoder().decode(Image.self, from: data),
              UUID(uuidString: image.id) != nil,
              now.timeIntervalSince(image.receivedAt) < Self.lifetime,
              FileManager.default.fileExists(atPath: file(image).path)
        else { return nil }
        return image
    }

    func remove(_ image: Image) {
        if waiting()?.id == image.id { try? FileManager.default.removeItem(at: manifest) }
        try? FileManager.default.removeItem(at: file(image))
    }

    /// Deletes every photo except those in `keep`. An expired manifest goes too.
    func clean(keep: [Image]) {
        let names = Set(keep.map { file($0).lastPathComponent })
        let files = (try? FileManager.default.contentsOfDirectory(at: directory, includingPropertiesForKeys: nil)) ?? []
        for url in files where url.pathExtension == "jpg" && !names.contains(url.lastPathComponent) {
            try? FileManager.default.removeItem(at: url)
        }
        if waiting() == nil { try? FileManager.default.removeItem(at: manifest) }
    }

    func clear() { try? FileManager.default.removeItem(at: directory) }
}
