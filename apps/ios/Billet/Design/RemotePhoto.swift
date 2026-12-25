import SwiftUI

/// A private photo that fills its frame, with a tinted fallback until it arrives.
struct RemotePhoto: View {
    let id: String?
    var maxPixel: CGFloat = 800
    var contentMode: ContentMode = .fill
    var tint: Color = Theme.peach
    var symbol = "photo"
    @Environment(\.mediaStore) private var media
    @State private var image: UIImage?

    var body: some View {
        ZStack {
            LinearGradient(colors: [tint, tint.opacity(0.55)], startPoint: .topLeading, endPoint: .bottomTrailing)
            if let image {
                Color.clear
                    .overlay {
                        Image(uiImage: image).resizable().aspectRatio(contentMode: contentMode)
                    }
                    .clipped()
                    .transition(.opacity)
            } else {
                GeometryReader { proxy in
                    Image(systemName: symbol)
                        .font(.system(size: min(proxy.size.width, proxy.size.height) * 0.28, weight: .medium))
                        .foregroundStyle(Theme.text.opacity(0.35))
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            }
        }
        .task(id: id) {
            image = nil
            guard let id, let media else { return }
            if let loaded = try? await media.image(id, maxPixel: maxPixel), !Task.isCancelled {
                withAnimation(.easeOut(duration: 0.2)) { image = loaded }
            }
        }
    }
}

extension EnvironmentValues {
    @Entry var mediaStore: MediaStore?
}
