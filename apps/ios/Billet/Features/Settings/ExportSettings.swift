import SwiftUI
import UIKit

/// Creates a CSV on the server and shares it from this device.
struct ExportSettings: View {
    @Environment(\.apiClient) private var api
    @State private var jobs = Loader<[ExportJob]>()
    @State private var currency = "VND"
    @State private var action = FormAction()
    @State private var downloading: String?
    @State private var file: SharedFile?

    private struct SharedFile: Identifiable { let url: URL; var id: URL { url } }
    private struct CreateExport: Encodable { var currency: String }
    private var isRunning: Bool { jobs.value?.contains(where: \.isRunning) ?? false }

    var body: some View {
        CardList {
            Section {
                Button(isRunning ? "Đang chuẩn bị…" : "Tạo file CSV") {
                    action.run("Không thể tạo file") {
                        try await api.perform(.post, "/exports", body: .json(CreateExport(currency: currency)))
                        await load()
                    }
                }
                .buttonStyle(.primary(busy: action.isBusy)).disabled(isRunning || action.isBusy)
                .listRowInsets(EdgeInsets()).listRowBackground(Color.clear)
            } footer: {
                VStack(alignment: .leading, spacing: 8) {
                    Text("Tạo file CSV riêng tư cho các khoản chi bằng \(currency). File hoàn tất có hiệu lực trong 24 giờ.")
                    FormError(message: action.error ?? jobs.error)
                }
            }
            if let jobs = jobs.value, !jobs.isEmpty { Section("Gần đây") { ForEach(jobs, content: row) } }
        }
        .task {
            if let settings: Settings = try? await api.send(.get, "/profile/settings") { currency = settings.defaultCurrency }
        }
        .task { await load() }
        .task(id: isRunning) {
            while isRunning, !Task.isCancelled {
                try? await Task.sleep(for: .seconds(2))
                await load()
            }
        }
        .sheet(item: $file) { ShareSheet(url: $0.url).presentationDetents([.medium, .large]) }
    }

    private func row(_ job: ExportJob) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 3) {
                Text(DateText.full(job.createdAt)).foregroundStyle(Theme.text)
                Text(status(job)).font(.footnote).foregroundStyle(job.status == .failed ? Theme.error : Theme.secondary)
            }
            Spacer()
            if job.isRunning || downloading == job.id {
                ProgressView()
            } else if job.isDownloadable() {
                Button("Tải và chia sẻ file", systemImage: "square.and.arrow.up") { download(job) }
                    .labelStyle(.iconOnly).frame(width: 44, height: 44).disabled(downloading != nil)
            }
        }
    }

    private func status(_ job: ExportJob) -> String {
        switch job.status {
        case .succeeded: job.isDownloadable() ? "Sẵn sàng tải xuống" : "Đã hết hạn"
        case .failed: job.failureReason ?? "Xuất dữ liệu thất bại"
        case .canceled: "Đã hủy"
        case .pending, .processing: "Đang chuẩn bị file"
        }
    }

    private func load() async {
        await jobs.load { try await api.send(.get, "/exports", query: [.init(name: "limit", value: "10")]) }
    }

    private func download(_ job: ExportJob) {
        downloading = job.id
        action.run("Không thể tải file") {
            defer { downloading = nil }
            let (data, _) = try await api.raw(.get, "/exports/\(job.id)/download")
            let url = URL.temporaryDirectory.appending(path: "billet-export-\(job.id).csv")
            try data.write(to: url, options: [.atomic, .completeFileProtection])
            file = SharedFile(url: url)
        }
    }
}

private struct ShareSheet: UIViewControllerRepresentable {
    let url: URL

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: [url], applicationActivities: nil)
    }

    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}

    func makeCoordinator() -> URL { url }

    /// The export holds private data and must not stay behind, shared or not.
    static func dismantleUIViewController(_ controller: UIActivityViewController, coordinator: URL) {
        try? FileManager.default.removeItem(at: coordinator)
    }
}
