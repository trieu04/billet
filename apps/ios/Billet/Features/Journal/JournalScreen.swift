import SwiftUI

/// The timeline: one shelf of photos per day, newest first.
struct JournalScreen: View {
    @Environment(\.apiClient) private var api
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(Router.self) private var router
    @Environment(CaptureFlow.self) private var flow
    @Environment(CategoryStore.self) private var categories
    @State private var timeline = Loader<Loaded>()
    @State private var overview = Loader<BudgetOverview>()
    @State private var highlighted: LocalDay?
    @State private var handledFocus: UUID?

    /// The list with the first day it covers, so a day is only called empty when it was loaded.
    private struct Loaded { var expenses: [Expense]; var start: LocalDay }
    private struct Request: Equatable { var start: LocalDay; var revision: Int }

    private var focus: LocalDay? { router.journalFocus?.day }
    private var start: LocalDay { Timeline.start(today: .today, focus: focus) }
    private var days: [JournalDay] {
        let loaded = timeline.value
        let expenses = SavedCaptures.merge(loaded?.expenses ?? [], with: flow.saved, from: start.date)
        let covered = focus.flatMap { day in loaded.map { $0.start <= day } ?? false ? day : nil }
        return Timeline.including(covered, in: Timeline.group(expenses))
    }

    var body: some View {
        let days = days
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(spacing: 22) {
                    VStack(spacing: 12) {
                        StartChecklist(budget: overview.value?.budget)
                        TodayPaceCard(budget: overview.value?.budget)
                    }
                    .padding(.horizontal, Theme.gutter)
                    .id("top")

                    if let error = timeline.error {
                        ErrorBanner(message: error) { Task { await loadTimeline() } }.padding(.horizontal, Theme.gutter)
                    }
                    if days.isEmpty {
                        if timeline.value == nil, timeline.error == nil {
                            JournalSkeleton()
                        } else if timeline.error == nil {
                            EmptyState(
                                systemImage: "camera.fill", title: "Chưa có khoản chi nào gần đây",
                                message: "Chụp khoảnh khắc đầu tiên nhé.")
                                .padding(.horizontal, 32)
                                .containerRelativeFrame(.vertical) { height, _ in height * 0.5 }
                        }
                    }
                    ForEach(days) { day in
                        DayShelf(day: day, isHighlighted: highlighted == day.day).id(day.day)
                    }
                }
                .padding(.top, 8)
                .padding(.bottom, 96)
            }
            .softScrollEdges()
            .refreshable { await reload() }
            .onChange(of: days.map(\.day)) { reveal(proxy) }
            .onChange(of: router.journalFocus) { reveal(proxy) }
            .onChange(of: timeline.value?.start) { reveal(proxy) }
            .onAppear { reveal(proxy) }
            .onChange(of: flow.justSaved) { _, id in
                guard id != nil else { return }
                router.journalFocus = nil
                withAnimation(reduceMotion ? nil : .smooth) { proxy.scrollTo("top", anchor: .top) }
            }
        }
        .canvas()
        .navigationTitle("Nhật ký")
        .toolbar { TabToolbar(action: .search) }
        .overlay(alignment: .bottom) { captureButton }
        .task(id: Request(start: start, revision: router.revision)) { await reload() }
        // A day opened from the calendar lasts until another tab is chosen.
        .onChange(of: router.tab) { _, tab in if tab != .journal { router.journalFocus = nil } }
    }

    private var captureButton: some View {
        Button {
            Haptics.tap()
            router.capture()
        } label: {
            Label("Thêm chi tiêu", systemImage: "camera.fill")
                .font(.headline)
                .foregroundStyle(Theme.ink)
                .padding(.horizontal, 26)
                .frame(minHeight: 56)
                .background(Theme.coral, in: .capsule)
                .shadow(color: Theme.coral.opacity(0.35), radius: 16, y: 8)
        }
        .buttonStyle(PressStyle(scale: 0.94))
        .padding(.bottom, 14)
        .accessibilityIdentifier("capture")
    }

    private func reload() async {
        async let list: Void = loadTimeline()
        async let names: Void = categories.refresh()
        async let budget = overview.load { try await api.budgetOverview() }
        _ = await (list, names, budget)
    }

    private func loadTimeline() async {
        let start = start
        await timeline.load { Loaded(expenses: try await api.expenses(from: start), start: start) }
        if let loaded = timeline.value { flow.reconcile(with: loaded.expenses) }
    }

    /// Scrolls to the day the calendar asked for, once it is loaded.
    private func reveal(_ proxy: ScrollViewProxy) {
        guard let request = router.journalFocus, handledFocus != request.id,
              let loaded = timeline.value, loaded.start <= request.day
        else { return }
        handledFocus = request.id
        Task {
            // The new shelves need one layout pass before they can be scrolled to.
            try? await Task.sleep(for: .milliseconds(80))
            withAnimation(reduceMotion ? nil : .smooth) {
                proxy.scrollTo(request.day, anchor: .top)
                highlighted = request.day
            }
            try? await Task.sleep(for: .seconds(1.6))
            withAnimation(.easeOut(duration: 0.6)) { if highlighted == request.day { highlighted = nil } }
        }
    }
}

private struct DayShelf: View {
    let day: JournalDay
    let isHighlighted: Bool
    @Environment(MoneyVisibility.self) private var money

    private var total: String {
        day.totals.isEmpty ? money.format(0) : day.totals.map { money.format($0.totalMinor, $0.currency) }.joined(separator: " + ")
    }

    var body: some View {
        VStack(spacing: 12) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 1) {
                    Text(DateText.dayTitle(day.day)).font(.title3.bold())
                    Text(day.expenses.isEmpty ? "Chưa có khoảnh khắc" : "\(day.expenses.count) khoảnh khắc")
                        .font(.footnote).foregroundStyle(Theme.secondary)
                }
                Spacer()
                Text(total).font(.amount(.headline)).contentTransition(.numericText())
                    .accessibilityLabel(MoneyVisibility.spoken(total))
            }
            .foregroundStyle(Theme.text)
            .padding(.horizontal, Theme.gutter)
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(.isHeader)

            if day.expenses.isEmpty {
                Label("Ngày này chưa ghi khoản chi nào.", systemImage: "sun.max")
                    .font(.subheadline).foregroundStyle(Theme.secondary)
                    .frame(maxWidth: .infinity, minHeight: 90)
                    .background(Theme.chip, in: .rect(cornerRadius: 22, style: .continuous))
                    .padding(.horizontal, Theme.gutter)
            } else {
                ScrollView(.horizontal) {
                    LazyHStack(alignment: .top, spacing: 12) {
                        ForEach(Array(day.expenses.enumerated()), id: \.element.id) { index, expense in
                            ExpenseCard(expense: expense, tint: index.isMultiple(of: 2) ? Theme.sage : Theme.peach)
                                .containerRelativeFrame(.horizontal) { width, _ in min(230, width * 0.62) }
                        }
                    }
                    .scrollTargetLayout()
                }
                .contentMargins(.horizontal, Theme.gutter, for: .scrollContent)
                .scrollTargetBehavior(.viewAligned)
                .scrollIndicators(.hidden)
                .scrollClipDisabled()
            }
        }
        .padding(.vertical, 10)
        .background(Theme.peach.opacity(isHighlighted ? 0.75 : 0))
    }
}

private struct ExpenseCard: View {
    let expense: Expense
    let tint: Color
    @Environment(CaptureFlow.self) private var flow
    @Environment(Router.self) private var router
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var arrived = true

    private var isNew: Bool { flow.justSaved == expense.id }

    var body: some View {
        Button { router.push(.expense(id: expense.id)) } label: {
            VStack(alignment: .leading, spacing: 8) {
                RemotePhoto(id: expense.mediaAssetId, tint: tint, symbol: "receipt")
                    .aspectRatio(3 / 4, contentMode: .fit)
                    .overlay(alignment: .bottom) { PhotoCaption(expense: expense) }
                    .clipShape(.rect(cornerRadius: 24, style: .continuous))
                    .shadow(color: Color(hex: 0x5A3C1E).opacity(0.14), radius: 12, y: 6)
                if isNew {
                    Label("Đã lưu vào dòng thời gian", systemImage: "checkmark.circle.fill")
                        .font(.footnote.weight(.semibold)).foregroundStyle(Theme.green)
                        .transition(.opacity)
                }
            }
        }
        .buttonStyle(.press)
        .scaleEffect(arrived ? 1 : 0.6)
        .opacity(arrived ? 1 : 0)
        .accessibilityElement(children: .combine)
        .accessibilityHint("Mở chi tiết")
        .onAppear {
            guard isNew else { return }
            if !reduceMotion {
                arrived = false
                withAnimation(.spring(duration: 0.55, bounce: 0.3).delay(0.35)) { arrived = true }
            }
            let id = expense.id
            Task {
                try? await Task.sleep(for: .seconds(4))
                withAnimation { if flow.justSaved == id { flow.justSaved = nil } }
            }
        }
    }
}

private struct JournalSkeleton: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                VStack(alignment: .leading, spacing: 8) {
                    Skeleton(width: 110, height: 18)
                    Skeleton(width: 80, height: 12)
                }
                Spacer()
                Skeleton(width: 90, height: 18)
            }
            HStack(spacing: 12) {
                ForEach(0..<2, id: \.self) { _ in Skeleton(width: 220, height: 293, radius: 24) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, Theme.gutter)
        .loading("Đang tải nhật ký")
    }
}
