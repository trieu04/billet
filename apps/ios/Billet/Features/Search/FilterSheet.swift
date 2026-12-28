import SwiftUI

/// Category, place, amount and photo filters, with a live count on the button.
struct FilterSheet: View {
    @Binding var filters: SearchFilters
    @Environment(\.apiClient) private var api
    @Environment(\.dismiss) private var dismiss
    @Environment(CategoryStore.self) private var categories
    @Environment(MoneyVisibility.self) private var money
    @State private var draft: SearchFilters
    @State private var count: Count?
    @State private var placeText = ""
    @State private var places: [SpendingPlace]?
    @State private var currency: String?

    /// Remembers which filters it counted, so an old count never labels the button.
    private struct Count { var filters: SearchFilters; var totals: [ExpenseTotal]? }
    private struct PlaceQuery: Equatable { var text: String; var currency: String? }

    init(filters: Binding<SearchFilters>) {
        _filters = filters
        _draft = State(initialValue: filters.wrappedValue)
    }

    private var button: ResultButton {
        let current = count?.filters == draft ? count : nil
        return ResultButton(current?.totals, failed: current != nil && current?.totals == nil) { total in
            money.hidden ? nil : money.compact(total.totalMinor, total.currency)
        }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 26) {
                    section("Danh mục") {
                        FlowLayout {
                            ForEach(categories.all) { category in
                                Chip(
                                    label: category.name, systemImage: CategoryStyle.symbol(category.icon),
                                    isSelected: draft.categoryIDs.contains(category.id)) { toggle(category.id) }
                            }
                        }
                    }
                    section("Chỗ") { placeList }
                    section("Số tiền") {
                        HStack(spacing: 12) {
                            amount("Từ", $draft.minAmount)
                            amount("Đến", $draft.maxAmount)
                        }
                        if let low = draft.minAmount, let high = draft.maxAmount, low > high {
                            FormError(message: "Số “Từ” đang lớn hơn số “Đến”.")
                        }
                    }
                    section("Loại") {
                        Picker("Loại", selection: $draft.photo) {
                            Text("Tất cả").tag(SearchFilters.Photo?.none)
                            Text("Có ảnh").tag(SearchFilters.Photo?.some(.with))
                            Text("Không có ảnh").tag(SearchFilters.Photo?.some(.without))
                        }
                        .pickerStyle(.segmented)
                    }
                }
                .padding(20)
            }
            .scrollDismissesKeyboard(.interactively)
            .canvas()
            .navigationTitle("Lọc")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Hủy") { dismiss() } }
                ToolbarItem(placement: .primaryAction) {
                    Button("Đặt lại") { draft.resetSheet() }.disabled(draft.sheetCount == 0)
                }
            }
            .safeAreaInset(edge: .bottom) {
                Button(button.label) {
                    filters = draft
                    dismiss()
                }
                .buttonStyle(.primary).disabled(!button.isEnabled)
                .padding(.horizontal, 20).padding(.vertical, 10).background(.bar)
            }
        }
        .tint(Theme.link)
        .task(id: draft) { await updateCount() }
        .task {
            let settings: Settings? = try? await api.send(.get, "/profile/settings")
            currency = settings?.defaultCurrency ?? "VND"
        }
        .task(id: PlaceQuery(text: placeText, currency: currency)) { await updatePlaces() }
    }

    private func section(_ title: String, @ViewBuilder content: () -> some View) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(title).font(.headline).foregroundStyle(Theme.text).accessibilityAddTraits(.isHeader)
            content()
        }
    }

    @ViewBuilder private var placeList: some View {
        HStack {
            Image(systemName: "magnifyingglass").foregroundStyle(Theme.secondary)
            TextField("Tìm chỗ", text: $placeText).autocorrectionDisabled()
        }
        .padding(.horizontal, 14).frame(minHeight: 46)
        .background(Theme.card, in: .rect(cornerRadius: 14, style: .continuous))
        VStack(spacing: 0) {
            // The chosen place stays visible when the list no longer has it.
            if let place = draft.place, !(places ?? []).contains(where: { $0.merchantKey == place.key }) {
                placeRow(place, count: nil)
            }
            ForEach(places ?? []) { placeRow(.init(key: $0.merchantKey, name: $0.merchant), count: $0.count) }
            if places?.isEmpty == true, draft.place == nil {
                Text(placeText.nonBlank == nil ? "Chưa có chỗ nào. Ghi tên chỗ khi lưu để lọc theo chỗ." : "Không có chỗ nào khớp")
                    .font(.subheadline).foregroundStyle(Theme.secondary).padding(.vertical, 8)
            }
        }
    }

    private func placeRow(_ place: SearchFilters.Place, count: Int?) -> some View {
        let isSelected = draft.place?.key == place.key
        return Button { draft.place = isSelected ? nil : place } label: {
            HStack(spacing: 10) {
                Image(systemName: "mappin.and.ellipse").foregroundStyle(Theme.link)
                Text(place.name).foregroundStyle(Theme.text).lineLimit(1)
                Spacer()
                if let count { Text("\(count) khoản").font(.footnote).foregroundStyle(Theme.secondary) }
                Image(systemName: "checkmark").font(.footnote.bold()).foregroundStyle(Theme.link).opacity(isSelected ? 1 : 0)
            }
            .frame(minHeight: 46)
        }
        .buttonStyle(.press)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    private func amount(_ label: String, _ value: Binding<MinorAmount?>) -> some View {
        HStack(spacing: 6) {
            Text(label).font(.subheadline).foregroundStyle(Theme.secondary)
            TextField("0", text: Binding(
                get: { value.wrappedValue.map { Money.grouped($0.value) } ?? "" },
                set: { value.wrappedValue = MinorAmount(text: AmountInput.digits($0)) }))
                .keyboardType(.numberPad).multilineTextAlignment(.trailing)
                .accessibilityLabel("Số tiền \(label.lowercased())")
            Text("₫").foregroundStyle(Theme.secondary).accessibilityHidden(true)
        }
        .padding(.horizontal, 14).frame(minHeight: 48)
        .background(Theme.card, in: .rect(cornerRadius: 14, style: .continuous))
    }

    private func toggle(_ id: String) {
        if let index = draft.categoryIDs.firstIndex(of: id) { draft.categoryIDs.remove(at: index) } else { draft.categoryIDs.append(id) }
        Haptics.select()
    }

    private func updateCount() async {
        let filters = draft
        try? await Task.sleep(for: .milliseconds(300))
        guard !Task.isCancelled else { return }
        let totals = try? await api.search(filters, limit: 0).totals
        if !Task.isCancelled { count = Count(filters: filters, totals: totals) }
    }

    private func updatePlaces() async {
        guard let currency else { return }
        if places != nil { try? await Task.sleep(for: .milliseconds(300)) }
        guard !Task.isCancelled else { return }
        let next = (try? await api.places(currency: currency, matching: placeText)) ?? []
        if !Task.isCancelled { places = next }
    }
}
