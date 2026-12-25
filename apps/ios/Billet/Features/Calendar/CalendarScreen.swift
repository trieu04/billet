import SwiftUI

/// Every month with moments as a board of photos. A tap selects a day, a second one opens it.
struct CalendarScreen: View {
    @Environment(\.apiClient) private var api
    @Environment(Router.self) private var router
    @State private var months = Loader<[MonthGrid]>()
    @State private var overview = Loader<BudgetOverview>()
    @State private var selected: LocalDay?

    /// Shown only when cycles do not match the calendar months.
    private var cycle: BudgetCycle? {
        overview.value.flatMap { $0.budget.cycle.startDay == 1 ? nil : $0.budget.cycle }
    }
    private var selection: MonthGrid.Day? {
        months.value?.lazy.flatMap(\.days).first { $0.day == selected } ?? months.value?.last?.defaultSelection()
    }

    var body: some View {
        // Month heights are only estimates until they are laid out, so the anchor alone can miss.
        ScrollViewReader { proxy in
            board.onChange(of: months.value?.last?.id, initial: true) { _, newest in
                if let newest { proxy.scrollTo(newest, anchor: .bottom) }
            }
        }
        .safeAreaInset(edge: .top, spacing: 0) { weekdays }
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if let selection, let currency = months.value?.last?.currency {
                DaySummary(day: selection, currency: currency) { router.showJournal(day: selection.day) }
                    .padding(.horizontal, Theme.gutter).padding(.bottom, 10)
            }
        }
        .canvas()
        .navigationTitle("Bảng khoảnh khắc")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { TabToolbar(action: .search) }
        .task(id: router.revision) { await load() }
    }

    private var board: some View {
        ScrollView {
            LazyVStack(spacing: 18) {
                if let error = months.error { ErrorBanner(message: error) { Task { await load() } } }
                if let boards = months.value {
                    ForEach(boards) { board in
                        MonthBoard(board: board, cycle: cycle, selected: selection?.day, onPress: press)
                    }
                } else if months.error == nil {
                    CalendarSkeleton()
                }
            }
            .padding(.horizontal, Theme.gutter)
            .padding(.vertical, 10)
        }
        // The newest month is at the bottom.
        .defaultScrollAnchor(.bottom, for: .initialOffset)
        .defaultScrollAnchor(.bottom, for: .sizeChanges)
        .defaultScrollAnchor(.top, for: .alignment)
        .scrollIndicators(.hidden)
        .softScrollEdges()
    }

    private var weekdays: some View {
        HStack(spacing: 4) {
            ForEach(DateText.shortWeekdays, id: \.self) { name in
                Text(name).font(.caption.weight(.semibold)).foregroundStyle(Theme.secondary).frame(maxWidth: .infinity)
            }
        }
        .padding(.horizontal, Theme.gutter + 12)
        .padding(.vertical, 8)
        .background(Theme.canvas)
        .accessibilityHidden(true)
    }

    private func press(_ day: LocalDay) {
        Haptics.select()
        if day == selection?.day { router.showJournal(day: day) } else { withAnimation(.snappy) { selected = day } }
    }

    private func load() async {
        async let budget = overview.load { try await api.budgetOverview() }
        async let history = months.load {
            let history: CalendarHistory = try await api.send(.get, "/expenses/calendar/history", query: [
                .init(name: "throughMonth", value: LocalDay.today.monthKey), .init(name: "currency", value: "VND"),
                .init(name: "timezone", value: TimeZone.current.identifier),
            ])
            return history.months.compactMap { MonthGrid($0) }
        }
        _ = await (budget, history)
    }
}

private struct MonthBoard: View {
    let board: MonthGrid
    let cycle: BudgetCycle?
    let selected: LocalDay?
    let onPress: (LocalDay) -> Void

    private func inCycle(_ day: LocalDay) -> Bool {
        cycle.map { ($0.startDate...$0.endDate).contains(day) } ?? false
    }

    var body: some View {
        VStack(spacing: 14) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(board.title).font(.headline).accessibilityAddTraits(.isHeader)
                    if let cycle, board.days.contains(where: { inCycle($0.day) }) {
                        Text("Kỳ ngân sách \(BudgetText.span(cycle))").font(.caption).foregroundStyle(Theme.secondary)
                    }
                }
                Spacer()
                MoneyText(board.total, currency: board.currency).font(.amount(.subheadline)).foregroundStyle(Theme.link)
                    .lineLimit(1).minimumScaleFactor(0.6)
            }
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4), count: 7), spacing: 4) {
                ForEach(0..<board.leading, id: \.self) { _ in Color.clear.aspectRatio(0.82, contentMode: .fit) }
                ForEach(board.days) { day in
                    DayCell(day: day, inCycle: inCycle(day.day), isSelected: day.day == selected) { onPress(day.day) }
                }
            }
        }
        .foregroundStyle(Theme.text)
        .card(padding: 12)
    }
}

private struct DayCell: View {
    let day: MonthGrid.Day
    let inCycle: Bool
    let isSelected: Bool
    let action: () -> Void

    private var isToday: Bool { day.day == .today }

    var body: some View {
        Button(action: action) {
            VStack(spacing: 3) {
                ZStack {
                    if day.count > 0 {
                        PhotoStack(photos: day.photos)
                    } else {
                        Text("\(day.day.day)")
                            .font(.footnote.weight(isToday ? .heavy : .medium).monospacedDigit())
                            .foregroundStyle(isToday ? Theme.link : Theme.secondary)
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .overlay(alignment: .topLeading) {
                    if day.count > 0 {
                        Text("\(day.day.day)").font(.system(size: 10, weight: .bold).monospacedDigit())
                            .foregroundStyle(.white)
                            .padding(.horizontal, 4).padding(.vertical, 1)
                            .background(.black.opacity(0.45), in: .capsule)
                            .padding(3)
                    }
                }
                HStack(spacing: -2) {
                    ForEach(0..<min(5, day.count), id: \.self) { _ in
                        Circle().fill(Theme.heat[day.level - 1]).frame(width: 6, height: 6)
                    }
                }
                .frame(height: 6)
            }
            .padding(3)
            .aspectRatio(0.82, contentMode: .fit)
            .background(inCycle ? Theme.butter.opacity(0.55) : Theme.chip.opacity(0.7), in: .rect(cornerRadius: 12, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .strokeBorder(isSelected ? Theme.text : isToday ? Theme.coral : .clear, lineWidth: isSelected ? 2 : 1.5)
            }
            .overlay(alignment: .topTrailing) {
                if isSelected {
                    Image(systemName: "arrow.up.right").font(.system(size: 8, weight: .heavy))
                        .foregroundStyle(Theme.canvas).frame(width: 16, height: 16).background(Theme.text, in: .circle)
                        .offset(x: 3, y: -3)
                }
            }
            .opacity(day.isFuture ? 0.35 : 1)
        }
        .buttonStyle(PressStyle(scale: 0.93))
        .disabled(day.isFuture)
        .accessibilityLabel(label)
        .accessibilityHint(isSelected ? "Chạm lần nữa để mở dòng thời gian của ngày này" : "Chọn ngày này")
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    private var label: String {
        let state = day.isFuture ? "chưa tới" : day.count > 0 ? "\(day.count) khoản" : "chưa có khoản chi"
        return "\(isToday ? "Hôm nay, " : "")Ngày \(day.day.day) tháng \(day.day.month), \(state)"
    }
}

/// Up to two photos, the second one shifted over the first.
private struct PhotoStack: View {
    let photos: [String?]
    private let tints = [Theme.peach, Theme.sage]

    var body: some View {
        ZStack {
            ForEach(Array(photos.enumerated()), id: \.offset) { index, id in
                RemotePhoto(id: id, maxPixel: 200, tint: tints[index % 2], symbol: "receipt")
                    .clipShape(.rect(cornerRadius: 9, style: .continuous))
                    .overlay {
                        if photos.count > 1 {
                            RoundedRectangle(cornerRadius: 9, style: .continuous).strokeBorder(Theme.card, lineWidth: 1.5)
                        }
                    }
                    .padding(.leading, index == 1 ? 7 : 0)
                    .padding(.trailing, photos.count > 1 && index == 0 ? 7 : 0)
                    .padding(.top, index == 1 ? 5 : 0)
                    .padding(.bottom, photos.count > 1 && index == 0 ? 5 : 0)
            }
        }
    }
}

private struct DaySummary: View {
    let day: MonthGrid.Day
    let currency: String
    let action: () -> Void
    @Environment(MoneyVisibility.self) private var money

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                if day.count > 0 {
                    PhotoStack(photos: day.photos).frame(width: 46, height: 46)
                } else {
                    Image(systemName: "calendar").foregroundStyle(Theme.secondary).frame(width: 46, height: 46)
                        .background(Theme.chip, in: .rect(cornerRadius: 12))
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(DateText.dayTitle(day.day)).font(.subheadline.bold()).foregroundStyle(Theme.text)
                    Text(day.count > 0 ? "\(day.count) khoản · " : "Chưa có khoản chi · ").foregroundStyle(Theme.secondary)
                        .font(.caption)
                        + Text("Xem dòng thời gian").font(.caption.weight(.semibold)).foregroundStyle(Theme.link)
                }
                .lineLimit(1)
                Spacer(minLength: 0)
                Text(money.format(day.total, currency)).font(.amount(.headline)).foregroundStyle(Theme.text)
                    .lineLimit(1).minimumScaleFactor(0.7)
                    .contentTransition(.numericText())
            }
            .padding(12)
            .glass(in: .rect(cornerRadius: 24, style: .continuous))
        }
        .buttonStyle(.press)
        .accessibilityElement(children: .ignore)
        .accessibilityAddTraits(.isButton)
        .accessibilityLabel(MoneyVisibility.spoken(
            "\(DateText.dayTitle(day.day)), \(day.count > 0 ? "\(day.count) khoản" : "chưa có khoản chi"), tổng \(money.format(day.total, currency))"))
        .accessibilityHint("Mở dòng thời gian tại ngày này")
    }
}

private struct CalendarSkeleton: View {
    var body: some View {
        VStack(spacing: 14) {
            HStack {
                Skeleton(width: 130, height: 20)
                Spacer()
                Skeleton(width: 70, height: 20)
            }
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4), count: 7), spacing: 4) {
                ForEach(0..<35, id: \.self) { _ in Skeleton(radius: 12).aspectRatio(0.82, contentMode: .fit) }
            }
        }
        .card(padding: 12)
        .loading("Đang tải lịch")
    }
}
