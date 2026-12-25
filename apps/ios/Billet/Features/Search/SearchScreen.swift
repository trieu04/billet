import SwiftUI

/// Finds expenses by words, period and the filter sheet.
struct SearchScreen: View {
    @Environment(\.apiClient) private var api
    @Environment(Router.self) private var router
    @Environment(CategoryStore.self) private var categories
    @Environment(MoneyVisibility.self) private var money
    @State private var filters = SearchFilters()
    @State private var results = Loader<Results>()
    @State private var isSearching = true
    @State private var isLoadingMore = false
    @State private var showsFilters = false
    @State private var showsDates = false

    private struct Results { var filters: SearchFilters; var expenses: [Expense]; var cursor: String?; var totals: [ExpenseTotal] }
    private struct Request: Equatable { var filters: SearchFilters; var revision: Int }

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 10) {
                chips
                content
            }
            .padding(.bottom, 32)
        }
        .scrollDismissesKeyboard(.immediately)
        .canvas()
        .navigationTitle("Tìm kiếm")
        .navigationBarTitleDisplayMode(.inline)
        .searchable(
            text: $filters.text.limited(SearchFilters.maxQuery), isPresented: $isSearching,
            placement: .navigationBarDrawer(displayMode: .always), prompt: "Ghi chú, tên chỗ, địa điểm")
        .autocorrectionDisabled()
        .task(id: Request(filters: filters, revision: router.revision)) { await search() }
        .task { await categories.refresh() }
        .sheet(isPresented: $showsFilters) { FilterSheet(filters: $filters) }
        .sheet(isPresented: $showsDates) {
            DateRangeSheet(initial: { if case .custom(let days) = filters.period { days } else { nil } }()) {
                filters.period = .custom($0)
            }
        }
    }

    // MARK: Filters

    private var chips: some View {
        ScrollView(.horizontal) {
            HStack(spacing: 8) {
                Chip(
                    label: filters.sheetCount > 0 ? "Lọc · \(filters.sheetCount)" : "Lọc", systemImage: "slider.horizontal.3",
                    isSelected: filters.sheetCount > 0) { showsFilters = true }
                period("Tháng này", .thisMonth)
                period("Tháng trước", .lastMonth)
                period("30 ngày", .last30Days)
                if case .custom(let days) = filters.period {
                    Chip(label: SearchFilters.label(days), systemImage: "calendar", isSelected: true) { showsDates = true }
                    Button("Bỏ khoảng ngày", systemImage: "xmark") { filters.period = nil }
                        .labelStyle(.iconOnly).tint(Theme.secondary).frame(width: 44, height: 44)
                } else {
                    Chip(label: "Chọn ngày…", systemImage: "calendar") { showsDates = true }
                }
            }
            .padding(.horizontal, Theme.gutter)
        }
        .scrollIndicators(.hidden)
        .padding(.vertical, 6)
    }

    private func period(_ label: String, _ value: SearchFilters.Period) -> some View {
        Chip(label: label, isSelected: filters.period == value) {
            filters.period = filters.period == value ? nil : value
            Haptics.select()
        }
    }

    // MARK: Results

    @ViewBuilder private var content: some View {
        if let current = results.value, current.filters == filters {
            if current.expenses.isEmpty {
                EmptyState(
                    systemImage: "magnifyingglass",
                    title: filters.isEmpty ? "Chưa có khoản chi nào" : "Không có khoản nào khớp",
                    message: filters.isEmpty ? nil : "Thử bớt bộ lọc hoặc tìm từ khác.",
                    actionLabel: filters.isEmpty ? nil : "Xóa bộ lọc",
                    action: filters.isEmpty ? nil : { filters = SearchFilters() })
                    .padding(.top, 40).padding(.horizontal, 32)
            } else {
                let summary = "\(current.totals.reduce(0) { $0 + $1.count }) khoản · " + amounts(current.totals)
                Text(summary).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.secondary)
                    .padding(.horizontal, Theme.gutter).accessibilityLabel(MoneyVisibility.spoken(summary))
                ForEach(Timeline.group(current.expenses)) { day in
                    section(day)
                }
                if current.cursor != nil {
                    ProgressView().frame(maxWidth: .infinity, minHeight: 60)
                        .task(id: current.cursor) { await loadMore() }
                }
            }
        } else if let error = results.error, !results.isLoading {
            ErrorBanner(message: error) { Task { await search() } }.padding(.horizontal, Theme.gutter)
        } else {
            VStack(spacing: 16) {
                ForEach(0..<6, id: \.self) { _ in
                    HStack(spacing: 12) {
                        Skeleton(width: 48, height: 48, radius: 14)
                        VStack(alignment: .leading, spacing: 6) {
                            Skeleton(width: 160, height: 14)
                            Skeleton(width: 100, height: 12)
                        }
                        Spacer()
                        Skeleton(width: 64, height: 14)
                    }
                }
            }
            .padding(Theme.gutter)
            .loading("Đang tìm")
        }
    }

    private func section(_ day: JournalDay) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(DateText.dayTitle(day.day)).font(.subheadline.bold()).foregroundStyle(Theme.text)
                Spacer()
                Text(amounts(day.totals)).font(.amount(.footnote)).foregroundStyle(Theme.secondary)
                    .accessibilityLabel(MoneyVisibility.spoken(amounts(day.totals)))
            }
            .padding(.horizontal, 4)
            .accessibilityAddTraits(.isHeader)
            VStack(spacing: 0) {
                ForEach(day.expenses) { expense in
                    row(expense)
                    if expense.id != day.expenses.last?.id { Divider().padding(.leading, 74) }
                }
            }
            .background(Theme.card, in: .rect(cornerRadius: 22, style: .continuous))
        }
        .padding(.horizontal, Theme.gutter)
        .padding(.vertical, 6)
    }

    private func row(_ expense: Expense) -> some View {
        let category = categories[expense.categoryId]
        let title = expense.caption?.nonBlank ?? expense.merchant?.nonBlank ?? category?.name ?? "Khoản chi"
        let place = [expense.merchant == title ? nil : expense.merchant?.nonBlank, expense.location?.nonBlank]
            .compactMap { $0 }.joined(separator: " · ")
        let detail = [DateText.time(expense.occurredAt), place.nonBlank ?? category?.name].compactMap { $0 }.joined(separator: " · ")
        let amount = money.format(expense.amountMinor, expense.currency)
        return Button { router.push(.expense(id: expense.id)) } label: {
            HStack(spacing: 12) {
                if expense.mediaAssetId != nil {
                    RemotePhoto(id: expense.mediaAssetId, maxPixel: 200, tint: Theme.sage, symbol: "receipt")
                        .frame(width: 48, height: 48).clipShape(.rect(cornerRadius: 14, style: .continuous))
                } else {
                    CategoryBadge(category, size: 48)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.text)
                    Text(detail).font(.caption).foregroundStyle(Theme.secondary)
                }
                .lineLimit(1)
                Spacer(minLength: 4)
                Text(amount).font(.amount(.subheadline)).foregroundStyle(Theme.text).lineLimit(1).layoutPriority(1)
            }
            .padding(12)
        }
        .buttonStyle(.press)
        .accessibilityElement(children: .ignore)
        .accessibilityAddTraits(.isButton)
        .accessibilityLabel("\(title), \(MoneyVisibility.spoken(amount)), \(detail)")
        .accessibilityHint("Mở chi tiết khoản chi")
    }

    private func amounts(_ totals: [ExpenseTotal]) -> String {
        totals.map { money.format($0.totalMinor, $0.currency) }.joined(separator: " · ")
    }

    // MARK: Loading

    private func search() async {
        let filters = filters
        // Typing waits for a pause; the first load and other filters do not.
        if let last = results.value?.filters, last.text != filters.text {
            try? await Task.sleep(for: .milliseconds(300))
        }
        guard !Task.isCancelled else { return }
        await results.load {
            let page = try await api.search(filters)
            return Results(filters: filters, expenses: page.data, cursor: page.nextCursor, totals: page.totals)
        }
    }

    private func loadMore() async {
        guard !isLoadingMore, let current = results.value, let cursor = current.cursor else { return }
        isLoadingMore = true
        defer { isLoadingMore = false }
        // On a failure the list stays as it is; scrolling back to the end tries again.
        guard let page = try? await api.search(current.filters, cursor: cursor),
              results.value?.filters == current.filters, results.value?.cursor == cursor
        else { return }
        results.value?.expenses += page.data
        results.value?.cursor = page.nextCursor
    }
}
