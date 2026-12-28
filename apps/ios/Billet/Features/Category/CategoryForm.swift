import SwiftUI

/// Creates or edits a category: name, colour and icon with a live preview.
struct CategoryForm: View {
    var category: Category?
    var onSaved: (Category) -> Void = { _ in }

    @Environment(CategoryStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var color = CategoryStyle.colors[0]
    @State private var icon = "coffee"
    @State private var saving = false
    @State private var error: String?
    @FocusState private var nameFocused: Bool

    private let columns = [GridItem(.adaptive(minimum: 52), spacing: 12)]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    VStack(spacing: 12) {
                        CategoryBadge(icon: icon, color: color, size: 72)
                        Text(name.nonBlank ?? "Tên danh mục").font(.title3.bold())
                            .foregroundStyle(name.nonBlank == nil ? Theme.secondary : Theme.text)
                    }
                    .frame(maxWidth: .infinity)
                    .animation(.snappy, value: icon + color)
                    .accessibilityHidden(true)

                    field("Tên") {
                        TextField("Ví dụ: Cà phê", text: $name)
                            .focused($nameFocused)
                            .submitLabel(.done)
                            .onChange(of: name) { _, value in name = String(value.prefix(80)) }
                            .padding(14)
                            .background(Theme.card, in: .rect(cornerRadius: 14))
                            .accessibilityLabel("Tên danh mục")
                    }
                    field("Màu") {
                        LazyVGrid(columns: columns, spacing: 12) {
                            ForEach(Array(zip(CategoryStyle.colors, CategoryStyle.colorNames)), id: \.0) { value, label in
                                option(isSelected: color == value, label: "Màu \(label)") {
                                    color = value
                                } content: {
                                    Circle().fill(Color(hexText: value))
                                        .overlay {
                                            if color == value {
                                                Image(systemName: "checkmark").font(.body.bold()).foregroundStyle(Theme.ink)
                                            }
                                        }
                                }
                            }
                        }
                    }
                    field("Biểu tượng") {
                        LazyVGrid(columns: columns, spacing: 12) {
                            ForEach(CategoryStyle.icons) { item in
                                option(isSelected: icon == item.id, label: "Biểu tượng \(item.label)") {
                                    icon = item.id
                                } content: {
                                    Image(systemName: item.symbol).font(.title3)
                                        .foregroundStyle(icon == item.id ? Theme.ink : Theme.text)
                                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                                        .background(icon == item.id ? Color(hexText: color) : Theme.chip,
                                                    in: .rect(cornerRadius: 16, style: .continuous))
                                }
                            }
                        }
                    }
                    FormError(message: error)
                }
                .padding(20)
            }
            .canvas()
            .scrollDismissesKeyboard(.interactively)
            .navigationTitle(category == nil ? "Danh mục mới" : "Sửa danh mục")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Hủy") { dismiss() }.disabled(saving) }
                ToolbarItem(placement: .confirmationAction) {
                    if saving {
                        ProgressView()
                    } else {
                        Button("Lưu", action: save).disabled(name.nonBlank == nil)
                            .accessibilityLabel("Lưu danh mục")
                    }
                }
            }
        }
        .interactiveDismissDisabled(saving)
        .onAppear {
            guard let category else {
                nameFocused = true
                return
            }
            name = category.name
            color = category.color
            icon = category.icon
        }
    }

    private func field(_ title: String, @ViewBuilder content: () -> some View) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.secondary)
            content()
        }
    }

    private func option(
        isSelected: Bool, label: String, action: @escaping () -> Void, @ViewBuilder content: () -> some View
    ) -> some View {
        Button {
            action()
            Haptics.select()
        } label: {
            content().frame(height: 52)
        }
        .buttonStyle(.press)
        .accessibilityLabel(label)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    private func save() {
        guard let name = name.nonBlank, !saving else { return }
        saving = true
        error = nil
        Task {
            defer { saving = false }
            do {
                onSaved(try await store.save(.init(name: name, color: color, icon: icon), id: category?.id))
                Haptics.success()
                dismiss()
            } catch {
                self.error = error.userMessage("Không thể lưu danh mục")
            }
        }
    }
}
