import SwiftUI

/// One saved expense, with its photo. Tapping a detail starts editing there.
struct ExpenseDetailScreen: View {
    let id: String

    @Environment(\.apiClient) private var api
    @Environment(\.dismiss) private var dismiss
    @Environment(MoneyVisibility.self) private var money
    @Environment(CategoryStore.self) private var categories
    @Environment(CaptureFlow.self) private var flow
    @Environment(Router.self) private var router
    @State private var loader = Loader<Expense>()
    @State private var editing: Edit?
    @State private var confirmingDelete = false
    @State private var deleting = false
    @State private var deleteError: String?
    @State private var showingPhoto = false

    private struct Edit: Identifiable { let id = UUID(); var field: ExpenseField? }

    var body: some View {
        ScrollView {
            if let expense = loader.value {
                content(expense)
            } else if let error = loader.error {
                VStack(spacing: 16) {
                    ErrorBanner(message: error) { Task { await load() } }
                    Button("Quay lại") { dismiss() }.buttonStyle(.secondary(fullWidth: false))
                }
                .padding(Theme.gutter)
            } else {
                VStack(spacing: 16) {
                    Skeleton(radius: 30).aspectRatio(3 / 4, contentMode: .fit)
                    Skeleton(height: 180, radius: Theme.radius)
                }
                .padding(Theme.gutter)
                .loading("Đang mở khoảnh khắc")
            }
        }
        .canvas()
        .navigationTitle("Chi tiết")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if loader.value != nil {
                ToolbarItem(placement: .primaryAction) { Button("Sửa") { editing = Edit() } }
            }
        }
        .refreshable { await load() }
        .task { await load() }
        .task { if categories.all.isEmpty { await categories.refresh() } }
        .fullScreenCover(item: $editing, onDismiss: editorDidClose) { edit in
            if let expense = loader.value {
                ExpenseEditScreen(expense: expense, initialField: edit.field) { updated in
                    loader.value = updated
                    flow.remove(updated.id)
                    router.dataChanged()
                }
            }
        }
        .fullScreenCover(isPresented: $showingPhoto) {
            if let media = loader.value?.mediaAssetId { PhotoViewer(id: media) }
        }
        .alert("Không thể xóa", isPresented: Binding(get: { deleteError != nil }, set: { if !$0 { deleteError = nil } })) {
            Button("Đóng", role: .cancel) {}
        } message: {
            Text(deleteError ?? "")
        }
    }

    private func content(_ expense: Expense) -> some View {
        VStack(spacing: 18) {
            Button { showingPhoto = true } label: {
                RemotePhoto(id: expense.mediaAssetId, maxPixel: 1600, tint: Theme.sage, symbol: "receipt")
                    .aspectRatio(3 / 4, contentMode: .fit)
                    .overlay(alignment: .bottom) { PhotoCaption(expense: expense, large: true) }
                    .clipShape(.rect(cornerRadius: 30, style: .continuous))
            }
            .buttonStyle(PressStyle(scale: 0.985))
            .disabled(expense.mediaAssetId == nil)
            .accessibilityElement(children: .combine)
            .accessibilityHint(expense.mediaAssetId == nil ? "" : "Mở ảnh toàn màn hình")

            VStack(spacing: 0) {
                detail("Thời gian", "clock", DateText.timestamp(expense.occurredAt)) { editing = Edit(field: .time) }
                Divider().padding(.leading, 56)
                detail("Cửa hàng", "bag", expense.merchant, placeholder: "Thêm cửa hàng") { editing = Edit(field: .merchant) }
                Divider().padding(.leading, 56)
                detail("Địa điểm", "mappin.and.ellipse", expense.location, placeholder: "Thêm địa điểm") {
                    editing = Edit(field: .location)
                }
            }
            .background(Theme.card, in: .rect(cornerRadius: Theme.radius, style: .continuous))

            Button(role: .destructive) { confirmingDelete = true } label: {
                if deleting { ProgressView() } else { Label("Xóa khoản chi", systemImage: "trash") }
            }
            .buttonStyle(.secondary(tint: Theme.error))
            .disabled(deleting)
            .confirmationDialog("Xóa khoản chi?", isPresented: $confirmingDelete, titleVisibility: .visible) {
                Button("Xóa", role: .destructive) { delete(expense) }
                Button("Hủy", role: .cancel) {}
            } message: {
                Text("Khoản chi này sẽ bị xóa khỏi Nhật ký.")
            }
        }
        .padding(.horizontal, Theme.gutter)
        .padding(.top, 8)
        .padding(.bottom, 32)
    }

    private func detail(
        _ label: String, _ symbol: String, _ value: String?, placeholder: String = "", action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: 14) {
                Image(systemName: symbol).font(.body.weight(.medium)).foregroundStyle(Theme.link).frame(width: 28)
                VStack(alignment: .leading, spacing: 3) {
                    Text(label).font(.caption.weight(.medium)).foregroundStyle(Theme.secondary)
                    Text(value?.nonBlank ?? placeholder)
                        .foregroundStyle(value?.nonBlank == nil ? Theme.secondary : Theme.text)
                        .multilineTextAlignment(.leading)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.right").font(.footnote.weight(.semibold)).foregroundStyle(Theme.secondary)
            }
            .padding(14)
        }
        .buttonStyle(.press)
        .accessibilityElement(children: .combine)
        .accessibilityHint("Sửa \(label.lowercased())")
    }

    private func load() async { await loader.load { try await api.expense(id) } }

    /// Loads again because a save fails for good when another device changed the expense first.
    private func editorDidClose() {
        router.editorDidClose()
        Task { await load() }
    }

    private func delete(_ expense: Expense) {
        deleting = true
        Task {
            defer { deleting = false }
            do {
                try await api.deleteExpense(expense.id)
                flow.remove(expense.id)
                router.dataChanged()
                Haptics.success()
                dismiss()
            } catch {
                deleteError = error.userMessage("Hãy thử lại.")
            }
        }
    }
}

/// Caption, amount and category over the lower part of a photo.
struct PhotoCaption: View {
    let expense: Expense
    var large = false
    @Environment(CategoryStore.self) private var categories
    @Environment(MoneyVisibility.self) private var money

    var body: some View {
        HStack(alignment: .bottom, spacing: 8) {
            VStack(alignment: .leading, spacing: 3) {
                Text(expense.title)
                    .font(large ? .headline : .subheadline.weight(.semibold)).lineLimit(large ? 2 : 1)
                MoneyText(expense.amountMinor, currency: expense.currency)
                    .font(.amount(large ? .largeTitle : .title3)).lineLimit(1).minimumScaleFactor(0.6)
            }
            .shadow(color: .black.opacity(0.35), radius: 5, y: 1)
            Spacer(minLength: 0)
            if let category = categories[expense.categoryId] {
                CategoryBadge(category, size: large ? 44 : 32).accessibilityHidden(false)
                    .accessibilityLabel(category.name)
            }
        }
        .foregroundStyle(.white)
        .multilineTextAlignment(.leading)
        .padding(large ? 18 : 12)
        .padding(.top, 50)
        .background(LinearGradient(colors: [.clear, .black.opacity(0.7)], startPoint: .top, endPoint: .bottom))
    }
}

/// The whole photo, uncropped, with pinch to zoom.
private struct PhotoViewer: View {
    let id: String
    @Environment(\.dismiss) private var dismiss
    @State private var scale: CGFloat = 1
    @State private var pinch: CGFloat = 1

    var body: some View {
        ScrollView([.horizontal, .vertical]) {
            RemotePhoto(id: id, maxPixel: 1600, contentMode: .fit, tint: .black)
                .containerRelativeFrame([.horizontal, .vertical]) { length, _ in length * scale * pinch }
                .accessibilityLabel("Ảnh khoản chi")
                .accessibilityAddTraits(.isImage)
        }
        .scrollIndicators(.hidden)
        .background(Color.black.ignoresSafeArea())
        .gesture(MagnifyGesture()
            .onChanged { pinch = min(max($0.magnification, 1 / scale), 4 / scale) }
            .onEnded { _ in
                scale *= pinch
                pinch = 1
            })
        .onTapGesture(count: 2) { withAnimation(.snappy) { scale = scale > 1 ? 1 : 2.5 } }
        .overlay(alignment: .topTrailing) {
            Button { dismiss() } label: {
                Image(systemName: "xmark").font(.body.weight(.semibold)).foregroundStyle(.white)
                    .frame(width: 44, height: 44).background(.white.opacity(0.18), in: .circle)
            }
            .padding(16)
            .accessibilityLabel("Đóng")
        }
        .statusBarHidden()
    }
}
