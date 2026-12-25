import SwiftUI

struct CategorySettings: View {
    @Environment(CategoryStore.self) private var store
    @State private var editing: Category?
    @State private var creating = false
    @State private var deleting: Category?
    @State private var inUse = false
    @State private var error: String?

    var body: some View {
        CardList {
            Section {
                Button("Thêm danh mục", systemImage: "plus") { creating = true }
            } footer: {
                Text("Billet tự đưa các danh mục bạn dùng nhiều lên đầu. Chỉ số sử dụng được giữ ẩn để danh sách luôn gọn.")
            }
            if let error = store.loader.error {
                ErrorBanner(message: error) { Task { await store.refresh() } }.listRowInsets(EdgeInsets()).listRowBackground(Color.clear)
            }
            Section { ForEach(store.all, content: row) }
        }
        .task { await store.refresh() }
        .overlay { if store.all.isEmpty, store.loader.isLoading { ProgressView() } }
        .sheet(isPresented: $creating) { CategoryForm() }
        .sheet(item: $editing) { CategoryForm(category: $0) }
        .alert("Danh mục đang được sử dụng", isPresented: $inUse) {
            Button("Đóng", role: .cancel) {}
        } message: {
            Text("Bạn có thể đổi tên, màu hoặc biểu tượng nhưng chưa thể xóa danh mục này.")
        }
        .alert("Xóa danh mục?", isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }), presenting: deleting) { category in
            Button("Xóa", role: .destructive) { delete(category) }
            Button("Hủy", role: .cancel) {}
        } message: { category in
            Text("“\(category.name)” sẽ không còn xuất hiện khi ghi khoản chi mới.")
        }
        .alert("Không thể xóa danh mục", isPresented: Binding(get: { error != nil }, set: { if !$0 { error = nil } })) {
            Button("Đóng", role: .cancel) {}
        } message: {
            Text(error ?? "")
        }
    }

    private func row(_ category: Category) -> some View {
        HStack(spacing: 12) {
            CategoryBadge(category)
            VStack(alignment: .leading, spacing: 2) {
                Text(category.name).foregroundStyle(Theme.text).lineLimit(1)
                Text(category.isCustom ? "Của bạn" : "Mặc định").font(.footnote).foregroundStyle(Theme.secondary)
            }
            Spacer()
            if category.isCustom {
                Menu {
                    Button("Sửa", systemImage: "pencil") { editing = category }
                    Button("Xóa", systemImage: "trash", role: .destructive) { askDelete(category) }
                } label: {
                    Image(systemName: "ellipsis").frame(width: 44, height: 44)
                }
                .accessibilityLabel("Tùy chọn cho \(category.name)")
            }
        }
        .swipeActions {
            if category.isCustom {
                Button("Xóa", systemImage: "trash") { askDelete(category) }.tint(Theme.error)
                Button("Sửa", systemImage: "pencil") { editing = category }.tint(Theme.coral)
            }
        }
    }

    private func askDelete(_ category: Category) {
        if category.usageCount > 0 { inUse = true } else { deleting = category }
    }

    private func delete(_ category: Category) {
        Task {
            do {
                try await store.delete(category.id)
                Haptics.success()
            } catch {
                self.error = error.userMessage("Vui lòng thử lại.")
            }
        }
    }
}
