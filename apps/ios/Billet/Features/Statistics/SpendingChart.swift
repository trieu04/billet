import Charts
import SwiftUI

/// Spending per day or month. Touch or drag to read a column.
struct SpendingChart: View {
    let buckets: [ChartBucket]
    let currency: String
    let average: MinorAmount?
    /// Today's allowance; columns above it are marked.
    let dailyLimit: MinorAmount?
    @Binding var selection: String?

    @Environment(MoneyVisibility.self) private var money
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var grown = false
    @State private var width: CGFloat = 0

    private var selected: ChartBucket? {
        buckets.reached.first { $0.id == selection } ?? buckets.reached.initialSelection
    }
    private var maximum: Double {
        max(1, dailyLimit?.double ?? 0, buckets.map(\.amount.double).max() ?? 0) * 1.18
    }
    private var isDense: Bool { buckets.count > 12 }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            VStack(alignment: .leading, spacing: 2) {
                Text(selected?.label ?? " ").font(.footnote.weight(.medium)).foregroundStyle(Theme.secondary)
                HStack(alignment: .firstTextBaseline) {
                    Text(money.format(selected?.amount ?? .zero, currency)).font(.amount(.title3))
                        .contentTransition(.numericText())
                    Spacer()
                    Text(selected.map { $0.count > 0 ? "\($0.count) khoản" : "Không có khoản chi" } ?? "")
                        .font(.footnote).foregroundStyle(Theme.secondary)
                }
            }
            .animation(.snappy(duration: 0.2), value: selected)
            .accessibilityHidden(true)

            chart.frame(height: 176)

            if dailyLimit != nil || average != nil { legend }
        }
        .foregroundStyle(Theme.text)
        .card()
        .onAppear { withAnimation(reduceMotion ? nil : .smooth(duration: 0.6)) { grown = true } }
    }

    private var chart: some View {
        Chart {
            ForEach(buckets) { bucket in
                BarMark(
                    x: .value("Thời gian", bucket.id),
                    y: .value("Số tiền", grown ? bucket.amount.double : 0),
                    width: .ratio(isDense ? 0.72 : 0.62))
                    .cornerRadius(isDense ? 3 : 7)
                    .foregroundStyle(color(bucket))
                    .accessibilityLabel(bucket.label)
                    .accessibilityValue(MoneyVisibility.spoken(
                        "\(money.format(bucket.amount, currency)), \(bucket.count) khoản\(isOver(bucket) ? ", vượt mức mỗi ngày" : "")"))
                    .accessibilityHidden(bucket.isFuture)
                    .annotation(position: .top, spacing: 3) {
                        if isOver(bucket) {
                            Text(money.compact(bucket.amount, currency))
                                .font(.caption2.weight(.semibold)).foregroundStyle(Theme.link)
                                .accessibilityHidden(true)
                        }
                    }
            }
            if let average {
                RuleMark(y: .value("Trung bình", average.double))
                    .lineStyle(StrokeStyle(lineWidth: 1, dash: [4, 4])).foregroundStyle(Theme.secondary.opacity(0.7))
                    .accessibilityHidden(true)
            }
            if let dailyLimit {
                RuleMark(y: .value("Mức mỗi ngày", dailyLimit.double))
                    .lineStyle(StrokeStyle(lineWidth: 1.5, dash: [7, 4])).foregroundStyle(Theme.link)
                    .accessibilityHidden(true)
            }
        }
        .chartYScale(domain: 0...maximum)
        .chartYAxis(.hidden)
        .chartXAxis {
            AxisMarks(values: buckets.filter { !$0.axisLabel.isEmpty }.map(\.id)) { value in
                AxisValueLabel {
                    let bucket = buckets.first { $0.id == value.as(String.self) }
                    Text(bucket?.axisLabel ?? "")
                        .font(.caption2.weight(bucket == selected ? .bold : .medium))
                        .foregroundStyle(bucket == selected ? Theme.text : Theme.secondary)
                }
            }
        }
        // Hold and drag to read across the columns. The gesture reports no value when it ends; the column stays selected.
        .chartXSelection(value: Binding(get: { selection }, set: select))
        // Inside a scroll view that gesture ignores a plain tap. Columns share the full width: the chart has no y axis.
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        .simultaneousGesture(SpatialTapGesture().onEnded { tap in
            let index = Int(tap.location.x / max(1, width) * CGFloat(buckets.count))
            if buckets.indices.contains(index) { select(buckets[index].id) }
        })
        .accessibilityLabel("Biểu đồ chi tiêu")
    }

    private func select(_ id: String?) {
        guard let id, id != selection, buckets.reached.contains(where: { $0.id == id }) else { return }
        selection = id
        Haptics.select()
    }

    private var legend: some View {
        FlowLayout(spacing: 14) {
            if let average { guide("Trung bình \(money.compact(average, currency))", Theme.secondary, [4, 4]) }
            if let dailyLimit { guide("Mức mỗi ngày \(money.compact(dailyLimit, currency))", Theme.link, [7, 4]) }
        }
    }

    private func guide(_ label: String, _ color: Color, _ dash: [CGFloat]) -> some View {
        HStack(spacing: 6) {
            Path { path in
                path.move(to: CGPoint(x: 0, y: 1))
                path.addLine(to: CGPoint(x: 18, y: 1))
            }
            .stroke(color, style: StrokeStyle(lineWidth: 1.5, dash: dash)).frame(width: 18, height: 2)
            Text(label).font(.caption).foregroundStyle(Theme.secondary)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(MoneyVisibility.spoken(label))
    }

    private func isOver(_ bucket: ChartBucket) -> Bool {
        dailyLimit.map { !bucket.isFuture && bucket.amount > $0 } ?? false
    }

    private func color(_ bucket: ChartBucket) -> Color {
        if bucket.id == selected?.id { return Theme.coral }
        return bucket.isFuture ? Theme.line.opacity(0.4) : Color(light: 0xF0B79F, dark: 0x8A5544)
    }
}
