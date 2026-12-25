import Foundation
import Vision

/// On-device text recognition for receipts. The photo never leaves the phone for this.
enum PhotoText {
    static func recognize(_ photo: URL) async -> [OCRLine]? {
        let work = Recognition(photo)
        return await withTaskCancellationHandler {
            await withCheckedContinuation { continuation in
                DispatchQueue.global(qos: .userInitiated).async { continuation.resume(returning: work.run()) }
            }
        } onCancel: {
            work.cancel()
        }
    }

    private final class Recognition: @unchecked Sendable {
        private let photo: URL
        private let request = VNRecognizeTextRequest()

        init(_ photo: URL) {
            self.photo = photo
            request.recognitionLevel = .accurate
            request.recognitionLanguages = ["vi-VN", "en-US"]
            request.usesLanguageCorrection = true
        }

        func cancel() { request.cancel() }

        func run() -> [OCRLine]? {
            // Receipts are readable at this size, and Vision reads the orientation from pixels.
            guard let image = ImageFiles.thumbnail(photo, maxPixel: 2400)?.cgImage else { return nil }
            do {
                try VNImageRequestHandler(cgImage: image).perform([request])
            } catch {
                return nil
            }
            let lines = (request.results ?? []).compactMap { observation -> OCRLine? in
                guard let text = observation.topCandidates(1).first?.string.nonBlank else { return nil }
                // Vision measures from the bottom left.
                let box = observation.boundingBox
                return OCRLine(text: text, box: CGRect(
                    x: box.minX, y: 1 - box.maxY, width: box.width, height: box.height))
            }
            return lines.sorted { ($0.box!.minY, $0.box!.minX) < ($1.box!.minY, $1.box!.minX) }
        }
    }
}

enum DecisionImage {
    /// Encodes at the configured quality, once more at the lower one, and otherwise gives up.
    static func compress(_ photo: URL, _ config: DecisionImageConfig) async -> Data? {
        await Task.detached(priority: .userInitiated) {
            firstWithinBudget(config) { quality in
                ImageFiles.jpeg(photo, maxPixel: config.maxEdgePx, quality: quality)
            }
        }.value
    }

    static func firstWithinBudget(_ config: DecisionImageConfig, encode: (Double) -> Data?) -> Data? {
        for quality in [config.quality, config.retryQuality] {
            guard let data = encode(quality) else { return nil }
            if !data.isEmpty, Double(data.count) <= config.maxBytes { return data }
        }
        return nil
    }
}
