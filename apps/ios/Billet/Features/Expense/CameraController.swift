import AVFoundation
import Observation
import SwiftUI

/// The camera session behind the viewfinder. Session work runs on its own queue.
@MainActor @Observable
final class CameraController {
    enum State: Equatable { case checking, needsPermission(denied: Bool), starting, ready, unavailable }

    private(set) var state: State = .checking
    private(set) var position: AVCaptureDevice.Position = .back
    private(set) var zoom: CGFloat = 1
    private(set) var isCapturing = false
    var flash = false

    @ObservationIgnored let hardware = CameraHardware()

    func start() async {
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized: await configure()
        case .notDetermined: state = .needsPermission(denied: false)
        default: state = .needsPermission(denied: true)
        }
    }

    func requestPermission() async {
        _ = await AVCaptureDevice.requestAccess(for: .video)
        await start()
    }

    func stop() {
        hardware.stop()
        if state == .ready { state = .checking }
    }

    func flip() async {
        position = position == .back ? .front : .back
        await configure()
    }

    func setZoom(_ factor: CGFloat) {
        zoom = CaptureZoom.clamp(factor)
        hardware.setZoom(zoom)
    }

    /// A JPEG that is upright and carries no metadata.
    func takePhoto() async throws -> Data {
        guard state == .ready, !isCapturing else { throw CancellationError() }
        isCapturing = true
        defer { isCapturing = false }
        let data = try await hardware.capture(flash: flash)
        guard let jpeg = await PhotoImport.jpeg(data) else { throw CocoaError(.fileReadCorruptFile) }
        return jpeg
    }

    private func configure() async {
        state = .starting
        let ready = await hardware.configure(position)
        state = ready ? .ready : .unavailable
        zoom = 1
    }
}

enum PhotoImport {
    /// Re-encodes any picture the system can read as an upright JPEG without metadata.
    static func jpeg(_ data: Data) async -> Data? {
        await Task.detached(priority: .userInitiated) {
            let file = URL.temporaryDirectory.appending(path: "import-\(UUID().uuidString)")
            defer { try? FileManager.default.removeItem(at: file) }
            do { try data.write(to: file) } catch { return nil }
            return ImageFiles.jpeg(file, maxPixel: 4032, quality: 0.85)
        }.value
    }
}

/// Everything that touches the capture session, confined to `queue`.
final class CameraHardware: NSObject, @unchecked Sendable, AVCapturePhotoCaptureDelegate {
    let session = AVCaptureSession()
    private let queue = DispatchQueue(label: "vn.devt.billet.camera")
    private let output = AVCapturePhotoOutput()
    private var device: AVCaptureDevice?
    private var rotation: AVCaptureDevice.RotationCoordinator?
    private var pending: CheckedContinuation<Data, Error>?

    func configure(_ position: AVCaptureDevice.Position) async -> Bool {
        await withCheckedContinuation { continuation in
            queue.async { continuation.resume(returning: self.setUp(position)) }
        }
    }

    private func setUp(_ position: AVCaptureDevice.Position) -> Bool {
        guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: position),
              let input = try? AVCaptureDeviceInput(device: device)
        else { return false }
        session.beginConfiguration()
        session.sessionPreset = .photo
        session.inputs.forEach(session.removeInput)
        let connected = session.canAddInput(input)
        if connected { session.addInput(input) }
        if !session.outputs.contains(output), session.canAddOutput(output) { session.addOutput(output) }
        session.commitConfiguration()
        guard connected, session.outputs.contains(output) else { return false }
        self.device = device
        rotation = AVCaptureDevice.RotationCoordinator(device: device, previewLayer: nil)
        if !session.isRunning { session.startRunning() }
        return session.isRunning
    }

    func stop() {
        queue.async { if self.session.isRunning { self.session.stopRunning() } }
    }

    func setZoom(_ factor: CGFloat) {
        queue.async {
            guard let device = self.device, (try? device.lockForConfiguration()) != nil else { return }
            device.videoZoomFactor = min(max(factor, device.minAvailableVideoZoomFactor), device.maxAvailableVideoZoomFactor)
            device.unlockForConfiguration()
        }
    }

    func capture(flash: Bool) async throws -> Data {
        try await withCheckedThrowingContinuation { continuation in
            queue.async {
                guard self.pending == nil, self.session.isRunning,
                      let connection = self.output.connection(with: .video), connection.isActive
                else {
                    continuation.resume(throwing: CocoaError(.featureUnsupported))
                    return
                }
                self.pending = continuation
                if let angle = self.rotation?.videoRotationAngleForHorizonLevelCapture,
                   connection.isVideoRotationAngleSupported(angle) { connection.videoRotationAngle = angle }
                let settings = AVCapturePhotoSettings(format: [AVVideoCodecKey: AVVideoCodecType.jpeg])
                if flash, self.output.supportedFlashModes.contains(.on) { settings.flashMode = .on }
                self.output.capturePhoto(with: settings, delegate: self)
            }
        }
    }

    func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
        let result: Result<Data, Error> = if let data = photo.fileDataRepresentation(), error == nil {
            .success(data)
        } else {
            .failure(error ?? CocoaError(.fileReadCorruptFile))
        }
        queue.async {
            self.pending?.resume(with: result)
            self.pending = nil
        }
    }

    /// Always the last call. A capture that was cut short, by a phone call for example, may get no
    /// photo before it.
    func photoOutput(
        _ output: AVCapturePhotoOutput, didFinishCaptureFor resolvedSettings: AVCaptureResolvedPhotoSettings, error: Error?
    ) {
        queue.async {
            self.pending?.resume(throwing: error ?? CocoaError(.fileReadCorruptFile))
            self.pending = nil
        }
    }
}

struct CameraPreview: UIViewRepresentable {
    let session: AVCaptureSession

    final class PreviewView: UIView {
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        var preview: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }
    }

    func makeUIView(context: Context) -> PreviewView {
        let view = PreviewView()
        view.preview.session = session
        view.preview.videoGravity = .resizeAspectFill
        return view
    }

    func updateUIView(_ view: PreviewView, context: Context) {}
}
