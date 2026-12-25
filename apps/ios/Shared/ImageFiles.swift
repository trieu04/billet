import ImageIO
import UIKit
import UniformTypeIdentifiers

/// Image decoding and re-encoding shared by the app and the share extension. ImageIO works from the
/// file, so a large photo is never fully decoded just to be made smaller.
enum ImageFiles {
    static func thumbnail(_ url: URL, maxPixel: CGFloat) -> UIImage? {
        CGImageSourceCreateWithURL(url as CFURL, [kCGImageSourceShouldCache: false] as CFDictionary)
            .flatMap { cgImage($0, maxPixel: maxPixel) }
            .map { UIImage(cgImage: $0) }
    }

    /// JPEG with the longest edge at most `maxPixel`. Re-encoding drops EXIF, GPS included.
    static func jpeg(_ url: URL, maxPixel: CGFloat, quality: CGFloat) -> Data? {
        guard let source = CGImageSourceCreateWithURL(
            url as CFURL, [kCGImageSourceShouldCache: false] as CFDictionary),
            let image = cgImage(source, maxPixel: maxPixel)
        else { return nil }
        return encode(image, quality: quality)
    }

    static func encode(_ image: CGImage, quality: CGFloat) -> Data? {
        let data = NSMutableData()
        guard let destination = CGImageDestinationCreateWithData(
            data, UTType.jpeg.identifier as CFString, 1, nil)
        else { return nil }
        CGImageDestinationAddImage(
            destination, image, [kCGImageDestinationLossyCompressionQuality: quality] as CFDictionary)
        return CGImageDestinationFinalize(destination) ? data as Data : nil
    }

    static func cgImage(_ source: CGImageSource, maxPixel: CGFloat) -> CGImage? {
        CGImageSourceCreateThumbnailAtIndex(source, 0, [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceThumbnailMaxPixelSize: maxPixel,
        ] as CFDictionary)
    }
}
