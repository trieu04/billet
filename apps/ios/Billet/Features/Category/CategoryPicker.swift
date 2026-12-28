import SwiftUI

/// A horizontal row of categories that ends with a way to add one.
struct CategoryPicker: View {
    let selectedID: String?
    let onSelect: (String) -> Void
    @Environment(CategoryStore.self) private var store
    @State private var creating = false
    // Badges grow with the text size, so their column does too.
    @ScaledMetric(relativeTo: .body) private var column: CGFloat = 74
    @ScaledMetric(relativeTo: .body) private var tile: CGFloat = 52

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView(.horizontal) {
                HStack(alignment: .top, spacing: 6) {
                    ForEach(store.all) { category in
                        item(category).id(category.id)
                    }
                    Button { creating = true } label: {
                        VStack(spacing: 6) {
                            Image(systemName: "plus").font(.title3.weight(.semibold))
                                .frame(width: tile, height: tile)
                                .background(Theme.chip, in: .rect(cornerRadius: 18, style: .continuous))
                            Text("Thêm").font(.caption.weight(.medium))
                        }
                        .foregroundStyle(Theme.link)
                        .frame(width: column)
                    }
                    .buttonStyle(.press)
                    .accessibilityLabel("Thêm danh mục")
                }
                .padding(.horizontal, Theme.gutter)
                .padding(.vertical, 4)
            }
            .scrollIndicators(.hidden)
            // A suggested category may be off screen.
            .onChange(of: selectedID, initial: true) { _, id in
                withAnimation { proxy.scrollTo(id, anchor: .center) }
            }
        }
        .sheet(isPresented: $creating) { CategoryForm { onSelect($0.id) } }
    }

    private func item(_ category: Category) -> some View {
        let isSelected = category.id == selectedID
        return Button {
            onSelect(category.id)
            Haptics.select()
        } label: {
            VStack(spacing: 6) {
                CategoryBadge(category, size: 46)
                    .padding(3)
                    .overlay {
                        RoundedRectangle(cornerRadius: 19, style: .continuous)
                            .strokeBorder(isSelected ? Theme.text : .clear, lineWidth: 2)
                    }
                Text(category.name)
                    .font(.caption.weight(isSelected ? .bold : .medium))
                    .foregroundStyle(isSelected ? Theme.text : Theme.secondary)
                    .lineLimit(1)
            }
            .frame(width: column)
        }
        .buttonStyle(.press)
        .accessibilityLabel(category.name)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}
