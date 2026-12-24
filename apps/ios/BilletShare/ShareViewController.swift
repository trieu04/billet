import SwiftUI
import UIKit
import UniformTypeIdentifiers

/// Takes one photo from another app, stores it for Billet and hands over.
@objc(ShareViewController)
final class ShareViewController: UIViewController {
    private let status = ShareStatus()

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .clear
        let host = UIHostingController(rootView: ShareStatusView(
            status: status, open: { [weak self] in self?.openApp() }, close: { [weak self] in self?.finish() }))
        host.view.backgroundColor = .clear
        addChild(host)
        host.view.frame = view.bounds
        host.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(host.view)
        host.didMove(toParent: self)
        Task { await receive() }
    }

    private func receive() async {
        let providers = (extensionContext?.inputItems as? [NSExtensionItem] ?? []).flatMap { $0.attachments ?? [] }
        guard providers.count == 1, let provider = providers.first,
              provider.hasItemConformingToTypeIdentifier(UTType.image.identifier)
        else {
            status.phase = .failed("Billet hiện chỉ nhận một ảnh.")
            return
        }
        guard let jpeg = await Self.jpeg(from: provider) else {
            status.phase = .failed("Không thể đọc ảnh được chia sẻ.")
            return
        }
        do {
            guard let inbox = ShareInbox() else { throw CocoaError(.fileNoSuchFile) }
            try inbox.store(jpeg)
        } catch {
            status.phase = .failed("Không thể chuyển ảnh sang Billet.")
            return
        }
        status.phase = .stored
        openApp()
    }

    private static func jpeg(from provider: NSItemProvider) async -> Data? {
        let file: Data? = await withCheckedContinuation { continuation in
            provider.loadFileRepresentation(forTypeIdentifier: UTType.image.identifier) { url, _ in
                // The file only exists during this call.
                continuation.resume(returning: url.flatMap {
                    ImageFiles.jpeg($0, maxPixel: ShareInbox.maxPixel, quality: 0.9)
                })
            }
        }
        if let file { return file }
        // Screenshots shared straight from the editor arrive as an image without a file.
        let image: UIImage? = await withCheckedContinuation { continuation in
            guard provider.canLoadObject(ofClass: UIImage.self) else {
                continuation.resume(returning: nil)
                return
            }
            _ = provider.loadObject(ofClass: UIImage.self) { object, _ in
                continuation.resume(returning: object as? UIImage)
            }
        }
        return image?.jpegData(compressionQuality: 0.9)
    }

    /// Extensions have no public way to open their app. When this finds none, the sheet stays and
    /// says what to do; the app reads the inbox whenever it becomes active.
    private func openApp() {
        guard let url = URL(string: "billet://share") else { return }
        var responder: UIResponder? = self
        while let current = responder {
            if let application = current as? UIApplication {
                application.open(url, options: [:]) { [weak self] opened in
                    if opened { self?.finish() }
                }
                return
            }
            responder = current.next
        }
    }

    private func finish() { extensionContext?.completeRequest(returningItems: nil) }
}

@MainActor @Observable
final class ShareStatus {
    enum Phase: Equatable { case receiving, stored, failed(String) }
    var phase: Phase = .receiving
}

private struct ShareStatusView: View {
    let status: ShareStatus
    let open: () -> Void
    let close: () -> Void

    var body: some View {
        VStack(spacing: 14) {
            switch status.phase {
            case .receiving:
                ProgressView()
                Text("Đang chuyển ảnh sang Billet…").font(.headline)
            case .stored:
                Image(systemName: "checkmark.circle.fill").font(.largeTitle).foregroundStyle(.green)
                Text("Ảnh đã ở Billet").font(.headline)
                Text("Mở Billet để thêm số tiền và lưu.").font(.subheadline).foregroundStyle(.secondary)
                Button("Mở Billet", action: open).buttonStyle(.borderedProminent)
            case .failed(let message):
                Image(systemName: "exclamationmark.triangle.fill").font(.largeTitle).foregroundStyle(.orange)
                Text(message).font(.headline)
            }
            if status.phase != .receiving { Button("Đóng", action: close).frame(minHeight: 44) }
        }
        .multilineTextAlignment(.center)
        .padding(24)
        .frame(maxWidth: 320)
        .background(.regularMaterial, in: .rect(cornerRadius: 28))
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color.black.opacity(0.25).ignoresSafeArea())
        .tint(Color(red: 0.89, green: 0.44, blue: 0.35))
    }
}
