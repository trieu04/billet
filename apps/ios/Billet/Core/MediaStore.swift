import CryptoKit
import ImageIO
import UIKit

/// Private photos: downloaded with the session, kept on disk per asset, and decoded at display size.
actor MediaStore {
    private let api: APIClient
    private let directory: URL
    private let memory = NSCache<NSString, UIImage>()
    private var downloads: [String: Task<URL, Error>] = [:]

    init(api: APIClient, directory: URL? = nil) {
        self.api = api
        self.directory = directory ?? URL.cachesDirectory.appending(path: "billet-media", directoryHint: .isDirectory)
        memory.totalCostLimit = 96 * 1024 * 1024
    }

    func image(_ id: String, maxPixel: CGFloat) async throws -> UIImage {
        // Three decode sizes are enough for every screen and keep the cache effective.
        let size: CGFloat = maxPixel <= 200 ? 200 : maxPixel <= 800 ? 800 : 1600
        let key = "\(id)@\(Int(size))" as NSString
        if let cached = memory.object(forKey: key) { return cached }
        let file = try await file(id)
        guard let image = await Self.decode(file, maxPixel: size) else {
            try? FileManager.default.removeItem(at: file)
            throw UserFacingError("Không đọc được ảnh.")
        }
        memory.setObject(image, forKey: key, cost: Int(image.size.width * image.size.height * 4))
        return image
    }

    /// Keeps a photo that was just uploaded, so it is not downloaded again.
    func store(_ source: URL, for id: String) {
        let target = path(id)
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        try? FileManager.default.copyItem(at: source, to: target)
    }

    /// Photos belong to one account; nothing stays after signing out.
    func clear() {
        downloads.values.forEach { $0.cancel() }
        downloads = [:]
        memory.removeAllObjects()
        try? FileManager.default.removeItem(at: directory)
    }

    private func file(_ id: String) async throws -> URL {
        let target = path(id)
        if FileManager.default.fileExists(atPath: target.path) { return target }
        if let running = downloads[id] { return try await running.value }
        let task = Task {
            let (data, _) = try await api.raw(.get, "/media/\(id)/content")
            try Task.checkCancellation()
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            try data.write(to: target, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
            return target
        }
        downloads[id] = task
        defer { downloads[id] = nil }
        return try await task.value
    }

    private func path(_ id: String) -> URL {
        let name = SHA256.hash(data: Data(id.utf8)).map { String(format: "%02x", $0) }.joined()
        return directory.appending(path: name)
    }

    @concurrent static func decode(_ url: URL, maxPixel: CGFloat) async -> UIImage? {
        ImageFiles.thumbnail(url, maxPixel: maxPixel)
    }
}
