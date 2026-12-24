import SwiftUI

struct StatisticsScreen: View {
    @Environment(\.apiClient) private var api
    @Environment(\.scenePhase) private var scenePhase
    @Environment(Router.self) private var router
    @Environment(CategoryStore.self) private var categories
    @Environment(MoneyVisibility.self) private var money
    @State private var period: StatisticsPeriod = .week
    @State private var offset = 0
    /// A linked day decides the offset once the cycle start day is known, until the user moves on.
    @State private var anchor: LocalDay?
    /// Arrives with the first budget.
    @State private var cycleStartDay = 1
    @State private var today = LocalDay.today
    @State private var selection: String?
    @State private var loader = Loader<Loaded>()

    private struct Loaded { var window: ReportWindow; var report: SpendingReport; var budget: Budget? }
    private struct Request: Equatable { var window: ReportWindow; var revision: Int }
    private static let currency = "VND"

    private var window: ReportWindow {
        let offset = anchor.map {
            ReportWindow.offset(of: $0, period, today: today, cycleStartDay: cycleStartDay)
        } ?? offset
        return ReportWindow(period, offset: offset, today: today, cycleStartDay: cycleStartDay)
    }

    var body: some View {
        let window = window
        let isStale = loader.value.map { $0.window != window } ?? false
        ScrollView {
            VStack(spacing: 18) {
                switcher(window)
                if let loaded = loader.value, !(isStale && loader.error != nil && !loader.isLoading) {
                    report(loaded)
                        .opacity(isStale ? 0.45 : 1)
                        .animation(.easeOut(duration: 0.2), value: isStale)
                } else if loader.error == nil {
                    StatisticsSkeleton()
                }
                if let error = loader.error, !loader.isLoading {
                    ErrorBanner(message: error) { Task { await load(window) } }
                }
            }
            .padding(.horizontal, Theme.gutter)
            .padding(.top, 4)
            .padding(.bottom, 32)
        }
        .refreshable { await load(window) }
        .softScrollEdges()
        .canvas()
        .navigationTitle("Thống kê")
        .toolbar { TabToolbar(action: .hideMoney) }
        .task(id: Request(window: window, revision: router.revision)) { await load(window) }
        .task(id: router.revision) { await categories.refresh() }
        .onChange(of: router.statisticsLink, initial: true) { _, link in
            guard let link else { return }
            period = link.period == .week ? .week : .month
            offset = 0
            anchor = link.day
            selection = nil
            router.statisticsLink = nil
        }
        .onChange(of: scenePhase) { _, phase in if phase == .active { today = .today } }
    }

    // MARK: Period

    private func switcher(_ window: ReportWindow) -> some View {
        VStack(spacing: 14) {
            Picker("Kỳ", selection: Binding(get: { period }, set: { value in
                period = value
                move(to: 0)
            })) {
                ForEach(StatisticsPeriod.allCases) { Text($0.label).tag($0) }
            }
            .pickerStyle(.segmented)
            HStack {
                step("chevron.left", "\(period.label) trước") { move(to: window.offset - 1) }
                VStack(spacing: 2) {
                    Text(window.title(today: today)).font(.headline).lineLimit(1).minimumScaleFactor(0.8)
                    HStack(spacing: 8) {
                        Text(window.caption).font(.footnote).foregroundStyle(Theme.secondary)
                        if !window.isCurrent {
                            Button { move(to: 0) } label: {
                                Label("Hiện tại", systemImage: "arrow.uturn.forward").font(.caption.weight(.semibold))
                            }
                            .tint(Theme.link)
                            .accessibilityLabel("Về \(period.label.lowercased()) hiện tại")
                        }
                    }
                }
                .frame(maxWidth: .infinity)
                step("chevron.right", "\(period.label) sau") { move(to: window.offset + 1) }
                    .disabled(window.isCurrent).opacity(window.isCurrent ? 0.3 : 1)
            }
            .foregroundStyle(Theme.text)
        }
    }

    private func step(_ symbol: String, _ label: String, action: @escaping () -> Void) -> some View {
        Button {
            action()
            Haptics.select()
        } label: {
            Image(systemName: symbol).font(.body.weight(.semibold)).frame(width: 44, height: 44)
                .background(Theme.card, in: .circle)
        }
        .buttonStyle(.press)
        .accessibilityLabel(label)
    }

    private func move(to offset: Int) {
        self.offset = min(0, offset)
        anchor = nil
        selection = nil
    }

    // MARK: Report

    private func report(_ loaded: Loaded) -> some View {
        let report = loaded.report
        let window = loaded.window
        let buckets = ChartBucket.all(window, report.series, today: today)
        let reached = buckets.reached.count
        // The budget is shown only for the cycle the report covers, so both spent totals agree.
        let budget = loaded.budget.flatMap { window.period == .month && $0.cycle.startDate == window.start ? $0 : nil }
        return VStack(spacing: 18) {
            Hero(report: report)
            if report.count == 0 {
                EmptyState(
                    systemImage: "chart.bar.fill", title: "Chưa có khoản chi trong kỳ này",
                    message: window.isCurrent
                        ? "Ghi lại khoảnh khắc chi tiêu đầu tiên, Billet sẽ tự vẽ biểu đồ cho bạn."
                        : "Thử chọn một kỳ khác để xem lại chi tiêu.",
                    actionLabel: window.isCurrent ? "Ghi khoản chi" : nil,
                    action: window.isCurrent ? { router.capture() } : nil)
                    .card()
            } else {
                SpendingChart(
                    buckets: buckets, currency: report.currency,
                    average: reached > 1 ? MinorAmount(Int64(report.totalMinor.double / Double(reached))) : nil,
                    dailyLimit: loaded.budget?.dailyLimit(in: window), selection: $selection)
                    .id("\(window.period)-\(window.start)")
            }
            if let budget { BudgetCard(budget: budget) { router.openSettings(.budget) } }
            if report.count > 0 {
                if !report.categories.isEmpty {
                    CategoryBreakdown(shares: report.categories, currency: report.currency, limits: budget?.categories ?? [])
                }
                VStack(alignment: .leading, spacing: 12) {
                    Text("Điểm nhấn").font(.headline).foregroundStyle(Theme.text).accessibilityAddTraits(.isHeader)
                    HighlightGrid(items: Highlight.all(report, window, buckets) { money.format($0, report.currency) })
                }
            }
        }
    }

    private func load(_ window: ReportWindow) async {
        await loader.load {
            async let report: SpendingReport = api.send(.get, "/reports/spending", query: window.query(currency: Self.currency))
            // Weeks need the cycle in progress for the daily limit. A failed budget only hides its card.
            async let budget: Budget? = window.period == .year ? nil : try? api.budget(Self.currency, month: window.cycleKey)
            return try await Loaded(window: window, report: report, budget: budget)
        }
        // Another start day moves the month's bounds, which loads again.
        if let day = loader.value?.budget?.cycle.startDay { cycleStartDay = day }
    }
}

private struct Hero: View {
    let report: SpendingReport
    @Environment(MoneyVisibility.self) private var money

    var body: some View {
        let comparison = ComparisonSummary(report)
        let total = money.format(report.totalMinor, report.currency)
        VStack(alignment: .leading, spacing: 8) {
            Text("Tổng chi").font(.subheadline.weight(.medium)).foregroundStyle(Theme.secondary)
            Text(total).font(.system(size: 46, weight: .heavy, design: .rounded).monospacedDigit())
                .lineLimit(1).minimumScaleFactor(0.5).contentTransition(.numericText())
            HStack(spacing: 10) {
                Text(comparison.text).font(.footnote.bold())
                    .foregroundStyle(comparison.tone == .up ? Theme.strong : comparison.tone == .down ? Theme.green : Theme.secondary)
                    .padding(.horizontal, 10).padding(.vertical, 5)
                    .background(comparison.tone == .up ? Theme.peach : comparison.tone == .down ? Theme.sage : Theme.chip, in: .capsule)
                Text("\(comparison.detail) · \(report.count) khoản").font(.footnote).foregroundStyle(Theme.secondary)
            }
        }
        .foregroundStyle(Theme.text)
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(MoneyVisibility.spoken(
            "Tổng chi \(total), \(report.count) khoản. \(comparison.text) \(comparison.detail)."))
    }
}

private struct StatisticsSkeleton: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Skeleton(width: 70, height: 14)
            Skeleton(width: 200, height: 40)
            Skeleton(height: 250, radius: 24)
            Skeleton(height: 180, radius: 24)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .loading("Đang tải thống kê")
    }
}
