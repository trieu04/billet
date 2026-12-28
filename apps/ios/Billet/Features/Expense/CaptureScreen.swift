import PhotosUI
import SwiftUI

/// Camera and review in one cover: the review replaces the camera once there is a photo.
struct CaptureScreen: View {
    @Environment(CaptureFlow.self) private var flow
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack {
            if let photo = flow.photo {
                CaptureReviewScreen(photo: photo)
                    .id(photo.id)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .scale(scale: 1.04)))
            } else {
                CameraScreen()
                    .transition(.opacity)
            }
        }
        .animation(.smooth(duration: 0.3), value: flow.photo?.id)
    }
}

struct CameraScreen: View {
    @Environment(CaptureFlow.self) private var flow
    @Environment(\.scenePhase) private var scenePhase
    @State private var camera = CameraController()
    @State private var samples = PlaceholderPhoto.selection()
    @State private var picked: PhotosPickerItem?
    @State private var isImporting = false
    @State private var alert: String?
    @State private var pinchStart: CGFloat?
    @State private var shutterFlash = false

    private var busy: Bool { camera.isCapturing || isImporting }

    var body: some View {
        VStack(spacing: 18) {
            header
            viewfinder
            sampleStrip
            controls
        }
        .padding(.bottom, 12)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Theme.camera.ignoresSafeArea())
        .environment(\.colorScheme, .dark)
        .statusBarHidden(false)
        .task(id: scenePhase) {
            if scenePhase == .active { await camera.start() } else if scenePhase == .background { camera.stop() }
        }
        .onDisappear { camera.stop() }
        .onChange(of: picked) { _, item in importPhoto(item) }
        .alert(alert ?? "", isPresented: Binding(get: { alert != nil }, set: { if !$0 { alert = nil } })) {
            Button("Đóng", role: .cancel) {}
        } message: {
            Text("Hãy thử lại hoặc dùng một ảnh khác.")
        }
    }

    private var header: some View {
        HStack {
            circleButton("xmark", label: "Đóng") { flow.close() }
            Spacer()
            Text("Thêm chi tiêu").font(.headline).foregroundStyle(.white).accessibilityAddTraits(.isHeader)
            Spacer()
            circleButton(
                camera.flash ? "bolt.fill" : "bolt.slash.fill",
                label: camera.flash ? "Tắt đèn flash" : "Bật đèn flash", isOn: camera.flash
            ) {
                camera.flash.toggle()
                Haptics.select()
            }
        }
        .disabled(busy)
        .padding(.horizontal, Theme.gutter)
    }

    private var viewfinder: some View {
        ZStack {
            Color.black
            switch camera.state {
            case .checking, .starting:
                ProgressView().tint(.white).controlSize(.large)
            case .needsPermission(let denied):
                // Scrolls when the text is large; the library and the samples stay usable below.
                ScrollView {
                    PermissionPrimer(permission: .camera, denied: denied, onCamera: true) {
                        Task { await camera.requestPermission() }
                    }
                }
                .defaultScrollAnchor(.center)
            case .unavailable:
                VStack(spacing: 14) {
                    Image(systemName: "camera.badge.ellipsis").font(.system(size: 34))
                    Text("Camera chưa khả dụng. Bạn có thể chọn ảnh từ thư viện hoặc dùng ảnh mẫu.")
                        .font(.subheadline).multilineTextAlignment(.center)
                    Button("Thử lại camera") { Task { await camera.start() } }
                        .buttonStyle(.secondary(fullWidth: false, tint: .white))
                }
                .foregroundStyle(.white)
                .padding(28)
            case .ready:
                CameraPreview(session: camera.hardware.session)
                    .accessibilityLabel("Khung ngắm camera")
                    .gesture(MagnifyGesture()
                        .onChanged { value in
                            let start = pinchStart ?? camera.zoom
                            pinchStart = start
                            camera.setZoom(start * value.magnification)
                        }
                        .onEnded { _ in pinchStart = nil })
                    .overlay(alignment: .bottom) { zoomButton }
            }
            if shutterFlash { Color.white }
        }
        .aspectRatio(3 / 4, contentMode: .fit)
        .clipShape(.rect(cornerRadius: 30, style: .continuous))
        .frame(maxHeight: .infinity)
        .padding(.horizontal, 8)
    }

    private var zoomButton: some View {
        Button {
            withAnimation { camera.setZoom(CaptureZoom.next(after: camera.zoom)) }
            Haptics.select()
        } label: {
            Text(CaptureZoom.label(camera.zoom))
                .font(.footnote.bold().monospacedDigit())
                .foregroundStyle(.white)
                .frame(width: 46, height: 46)
                .background(.black.opacity(0.45), in: .circle)
        }
        .buttonStyle(.press)
        .padding(.bottom, 14)
        .accessibilityLabel("Mức zoom \(CaptureZoom.label(camera.zoom))")
        .accessibilityHint("Chạm để đổi mức zoom hoặc chụm hai ngón để zoom")
    }

    private var sampleStrip: some View {
        ScrollView(.horizontal) {
            LazyHStack(spacing: 10) {
                ForEach(samples) { sample in
                    Button { flow.review(sample: sample) } label: {
                        SampleThumbnail(photo: sample)
                    }
                    .buttonStyle(.press)
                    .accessibilityLabel("Dùng ảnh mẫu \(sample.label)")
                }
            }
            .padding(.horizontal, Theme.gutter)
        }
        .scrollIndicators(.hidden)
        .frame(height: 66)
        .disabled(busy)
    }

    private var controls: some View {
        HStack {
            PhotosPicker(selection: $picked, matching: .images, preferredItemEncoding: .compatible) {
                controlIcon(isImporting ? nil : "photo.on.rectangle")
            }
            .buttonStyle(.press)
            .accessibilityLabel("Chọn ảnh từ thư viện")
            Spacer()
            Button(action: takePhoto) {
                ZStack {
                    Circle().strokeBorder(.white, lineWidth: 4)
                    Circle().fill(Theme.coral).padding(9)
                    if camera.isCapturing { ProgressView().tint(Theme.ink) }
                }
                .frame(width: 80, height: 80)
            }
            .buttonStyle(PressStyle(scale: 0.9))
            .disabled(camera.state != .ready)
            .opacity(camera.state == .ready ? 1 : 0.35)
            .accessibilityLabel("Chụp ảnh")
            Spacer()
            Button { Task { await camera.flip() } } label: { controlIcon("arrow.triangle.2.circlepath") }
                .buttonStyle(.press)
                .disabled(camera.state != .ready)
                .opacity(camera.state == .ready ? 1 : 0.35)
                .accessibilityLabel("Đổi camera")
        }
        .disabled(busy)
        .padding(.horizontal, 34)
    }

    private func controlIcon(_ symbol: String?) -> some View {
        ZStack {
            if let symbol { Image(systemName: symbol).font(.title3.weight(.semibold)) } else { ProgressView() }
        }
        .foregroundStyle(.white)
        .frame(width: 54, height: 54)
        .background(.white.opacity(0.14), in: .circle)
    }

    private func circleButton(
        _ symbol: String, label: String, isOn: Bool = false, action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Image(systemName: symbol).font(.body.weight(.semibold))
                .foregroundStyle(isOn ? Theme.ink : .white)
                .frame(width: 44, height: 44)
                .background(isOn ? Theme.near : .white.opacity(0.14), in: .circle)
        }
        .buttonStyle(.press)
        .accessibilityLabel(label)
    }

    private func takePhoto() {
        Task {
            Haptics.tap()
            shutterFlash = true
            withAnimation(.easeOut(duration: 0.25)) { shutterFlash = false }
            do {
                let jpeg = try await camera.takePhoto()
                try flow.review(jpeg: jpeg, source: .camera)
            } catch is CancellationError {
            } catch {
                alert = "Không thể chụp ảnh"
            }
        }
    }

    private func importPhoto(_ item: PhotosPickerItem?) {
        guard let item, !isImporting else { return }
        isImporting = true
        Task {
            defer {
                isImporting = false
                picked = nil
            }
            guard let data = try? await item.loadTransferable(type: Data.self),
                  let jpeg = await PhotoImport.jpeg(data),
                  (try? flow.review(jpeg: jpeg, source: .library)) != nil
            else {
                alert = "Không thể đọc ảnh"
                return
            }
        }
    }
}

private struct SampleThumbnail: View {
    let photo: PlaceholderPhoto
    @State private var image: UIImage?

    var body: some View {
        ZStack {
            Color.white.opacity(0.1)
            if let image { Image(uiImage: image).resizable().scaledToFill() }
        }
        .frame(width: 50, height: 66)
        .clipShape(.rect(cornerRadius: 12, style: .continuous))
        .task {
            if let url = photo.url { image = await MediaStore.decode(url, maxPixel: 200) }
        }
    }
}
