import SwiftUI

/// The limit of the reported cycle against what was spent, with today's pace marked on the bar.
struct BudgetCard: View {
    let budget: Budget
    let onEdit: () -> Void
    @Environment(MoneyVisibility.self) private var money

    var body: some View {
        if budget.isSet, let limit = budget.limitMinor {
            card(limit)
        } else if budget.today != nil {
            HStack(spacing: 14) {
                Image(systemName: "target").font(.title3).frame(width: 44, height: 44).background(Theme.butter, in: .circle)
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    Text("Chưa đặt ngân sách").font(.headline)
                    Text("Đặt hạn mức để theo dõi nhịp chi tiêu trong tháng.").font(.footnote).foregroundStyle(Theme.secondary)
                }
                Spacer(minLength: 0)
                Button("Đặt", action: onEdit).buttonStyle(.secondary(fullWidth: false, tint: Theme.link))
                    .accessibilityLabel("Đặt ngân sách tháng này")
            }
            .foregroundStyle(Theme.text)
            .card()
        }
    }

    private func card(_ limit: MinorAmount) -> some View {
        let pace = BudgetPace(budget)
        let ratio = limit > 0 ? budget.spentMinor.double / limit.double : 0
        let tone = pace.tone(ratio: ratio)
        let remaining = budget.remainingMinor ?? .zero
        let format = { (amount: MinorAmount) in money.format(amount, budget.currency) }
        let message = remaining < 0
            ? "Vượt hạn mức \(format(-remaining))"
            : pace.elapsed != nil && pace.daysLeft > 0
                ? "Còn \(format(remaining)) · \(pace.daysLeft) ngày nữa" : "Còn dư \(format(remaining))"
        let allowance = budget.today?.allowanceMinor.flatMap { $0 > 0 ? "Hôm nay nên chi tối đa \(format($0))" : nil }
        let title = "Ngân sách tháng \(BudgetText.monthNumber(budget.month))"

        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(title).font(.headline)
                Spacer()
                Text("\(Int((ratio * 100).rounded()))%").font(.subheadline.bold().monospacedDigit())
            }
            (Text(format(budget.spentMinor)).font(.amount(.title3)) + Text(" / \(format(limit))").font(.subheadline)
                .foregroundStyle(Theme.secondary))
            GeometryReader { proxy in
                ZStack(alignment: .leading) {
                    Capsule().fill(Theme.chip)
                    Capsule().fill(tone == .over ? Theme.over : tone == .ahead ? Theme.near : Theme.within)
                        .frame(width: proxy.size.width * min(1, max(0.02, ratio)))
                    if let elapsed = pace.elapsed {
                        Capsule().fill(Theme.text).frame(width: 2.5, height: 18).offset(x: proxy.size.width * elapsed - 1)
                    }
                }
            }
            .frame(height: 10)
            .padding(.vertical, 4)
            if tone == .over {
                Label(message, systemImage: "exclamationmark.circle.fill").font(.subheadline.weight(.semibold)).foregroundStyle(Theme.link)
            } else {
                Text(message).font(.subheadline).foregroundStyle(Theme.secondary)
            }
            if let allowance { Text(allowance).font(.subheadline.weight(.semibold)) }
            if tone == .ahead { Text("Đang chi nhanh hơn nhịp của tháng.").font(.footnote).foregroundStyle(Theme.secondary) }
        }
        .foregroundStyle(Theme.text)
        .card()
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(MoneyVisibility.spoken(
            "\(title): đã chi \(format(budget.spentMinor)) trên \(format(limit)). \(message)." + (allowance.map { " \($0)." } ?? "")))
    }
}

/// Where the money went: one stacked bar, then the categories by amount.
struct CategoryBreakdown: View {
    let shares: [SpendingReport.CategoryShare]
    let currency: String
    /// Limits of the cycle this report covers.
    let limits: [BudgetCategoryLimit]
    @Environment(MoneyVisibility.self) private var money
    @Environment(CategoryStore.self) private var categories
    @State private var expanded = false
    private static let collapsedCount = 5

    private func color(_ share: SpendingReport.CategoryShare, _ index: Int) -> String {
        categories[share.categoryId]?.color ?? CategoryStyle.colors[index % CategoryStyle.colors.count]
    }

    var body: some View {
        let rows = Array(shares.enumerated())
        VStack(alignment: .leading, spacing: 16) {
            HStack(alignment: .firstTextBaseline) {
                Text("Theo danh mục").font(.headline).accessibilityAddTraits(.isHeader)
                Spacer()
                Text("\(shares.count) danh mục").font(.footnote).foregroundStyle(Theme.secondary)
            }
            stack(rows)
            ForEach(expanded ? rows : Array(rows.prefix(Self.collapsedCount)), id: \.element.id) { index, share in
                row(share, color: color(share, index))
            }
            if shares.count > Self.collapsedCount {
                Button { withAnimation(.snappy) { expanded.toggle() } } label: {
                    Label(expanded ? "Thu gọn" : "Xem tất cả \(shares.count) danh mục", systemImage: expanded ? "chevron.up" : "chevron.down")
                        .font(.subheadline.weight(.semibold)).frame(maxWidth: .infinity, minHeight: 44)
                }
                .tint(Theme.link)
            }
        }
        .foregroundStyle(Theme.text)
        .card()
    }

    private func stack(_ rows: [(offset: Int, element: SpendingReport.CategoryShare)]) -> some View {
        GeometryReader { proxy in
            let weights = rows.map { max($0.element.sharePercent ?? 0, 1) }
            let free = proxy.size.width - CGFloat(max(0, rows.count - 1)) * 2
            HStack(spacing: 2) {
                ForEach(rows, id: \.element.id) { index, share in
                    Rectangle().fill(Color(hexText: color(share, index)))
                        .frame(width: max(0, free * weights[index] / weights.reduce(0, +)))
                }
            }
        }
        .frame(height: 14)
        .clipShape(.capsule)
        .accessibilityHidden(true)
    }

    private func row(_ share: SpendingReport.CategoryShare, color: String) -> some View {
        let top = max(1, shares.first?.totalMinor.double ?? 1)
        let percent = Int((share.sharePercent ?? 0).rounded())
        let limit = limits.first { $0.categoryId == share.categoryId }
        let status = limit.map(CategoryLimitStatus.init)
        let format = { (amount: MinorAmount) in money.format(amount, currency) }
        let limitText = limit.flatMap { limit in status.map { "\($0.text(format)) / \(format(limit.limitMinor))" } }
        return HStack(spacing: 12) {
            CategoryBadge(icon: categories[share.categoryId]?.icon, color: color, size: 38)
            VStack(alignment: .leading, spacing: 5) {
                HStack(alignment: .firstTextBaseline) {
                    Text(share.name).font(.subheadline.weight(.semibold)).lineLimit(1)
                    Spacer()
                    Text(format(share.totalMinor)).font(.amount(.subheadline))
                }
                HStack(spacing: 10) {
                    Meter(value: share.totalMinor.double / top, color: Color(hexText: color))
                    Text("\(percent)% · \(share.count) khoản").font(.caption.monospacedDigit()).foregroundStyle(Theme.secondary)
                }
                if let status, let limitText {
                    HStack(spacing: 10) {
                        Meter(value: status.progress, color: status.color, height: 4)
                        Text(limitText).font(.caption)
                            .foregroundStyle(status.tone == .over ? Theme.link : Theme.secondary)
                    }
                }
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(MoneyVisibility.spoken(
            "\(share.name): \(format(share.totalMinor)), \(percent)%, \(share.count) khoản" + (limitText.map { ". Hạn mức: \($0)" } ?? "")))
    }
}

/// A thin horizontal bar, 0–1.
struct Meter: View {
    let value: Double
    let color: Color
    var height: CGFloat = 7

    var body: some View {
        GeometryReader { proxy in
            ZStack(alignment: .leading) {
                Capsule().fill(Theme.chip)
                Capsule().fill(color).frame(width: proxy.size.width * min(1, max(0.03, value)))
            }
        }
        .frame(height: height)
        .accessibilityHidden(true)
    }
}

struct HighlightGrid: View {
    let items: [Highlight]
    private let tints = [Theme.butter, Theme.lavender, Theme.sage, Theme.peach]

    var body: some View {
        LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible())], spacing: 12) {
            ForEach(Array(items.enumerated()), id: \.element.id) { index, item in
                VStack(alignment: .leading, spacing: 6) {
                    Label(item.label, systemImage: item.symbol).font(.caption.weight(.medium))
                        .lineLimit(2, reservesSpace: true)
                    Text(item.value).font(.amount(.title3)).lineLimit(1).minimumScaleFactor(0.6)
                    Text(item.detail ?? " ").font(.caption).foregroundStyle(Theme.secondary).lineLimit(1)
                }
                .foregroundStyle(Theme.text)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(14)
                .background(tints[index % tints.count], in: .rect(cornerRadius: 20, style: .continuous))
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(MoneyVisibility.spoken("\(item.label): \(item.value)" + (item.detail.map { ", \($0)" } ?? "")))
            }
        }
    }
}
