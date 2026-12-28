import SwiftUI

/// Picks a range on a month grid: the first tap sets one end, the second the other.
struct DateRangeSheet: View {
    let onDone: (ClosedRange<LocalDay>) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var month: LocalDay
    @State private var first: LocalDay?
    @State private var second: LocalDay?

    init(initial: ClosedRange<LocalDay>?, onDone: @escaping (ClosedRange<LocalDay>) -> Void) {
        self.onDone = onDone
        let base = initial?.upperBound ?? .today
        _month = State(initialValue: LocalDay(year: base.year, month: base.month, day: 1))
        _first = State(initialValue: initial?.lowerBound)
        _second = State(initialValue: initial?.upperBound)
    }

    private var range: ClosedRange<LocalDay>? {
        first.map { first in
            let other = second ?? first
            return min(first, other)...max(first, other)
        }
    }

    private var summary: String {
        func text(_ day: LocalDay) -> String { "\(day.short)/\(day.year)" }
        guard let range, let first else { return "Chạm ngày bắt đầu" }
        return second == nil ? "Từ \(text(first)) · chạm ngày kết thúc" : "\(text(range.lowerBound)) – \(text(range.upperBound))"
    }

    private func month(offset: Int) -> LocalDay {
        let index = month.year * 12 + month.month - 1 + offset
        return LocalDay(year: index / 12, month: index % 12 + 1, day: 1)
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                Text(summary).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.link).contentTransition(.numericText())
                HStack {
                    arrow("chevron.left", "Tháng trước", -1)
                    Text("Tháng \(month.month), \(String(month.year))").font(.headline).frame(maxWidth: .infinity)
                    arrow("chevron.right", "Tháng sau", 1)
                }
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 0), count: 7), spacing: 4) {
                    ForEach(DateText.shortWeekdays, id: \.self) {
                        Text($0).font(.caption.weight(.semibold)).foregroundStyle(Theme.secondary).accessibilityHidden(true)
                    }
                    ForEach(0..<month.weekdayIndex, id: \.self) { _ in Color.clear.frame(height: 44) }
                    ForEach(0..<month.days(until: month(offset: 1)), id: \.self) { cell(month.adding(days: $0)) }
                }
                Spacer(minLength: 0)
            }
            .foregroundStyle(Theme.text)
            .padding(20)
            .canvas()
            .navigationTitle("Chọn ngày")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Hủy") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Xong") {
                        if let range { onDone(range) }
                        dismiss()
                    }
                    .disabled(range == nil)
                }
            }
        }
        .tint(Theme.link)
        .presentationDetents([.medium, .large])
    }

    private func arrow(_ symbol: String, _ label: String, _ step: Int) -> some View {
        Button { month = month(offset: step) } label: {
            Image(systemName: symbol).font(.body.weight(.semibold)).frame(width: 44, height: 44)
        }
        .accessibilityLabel(label)
    }

    private func cell(_ day: LocalDay) -> some View {
        let isEnd = day == range?.lowerBound || day == range?.upperBound
        return Button {
            if first == nil || second != nil { (first, second) = (day, nil) } else { second = day }
            Haptics.select()
        } label: {
            Text("\(day.day)")
                .font(.body.weight(isEnd || day == .today ? .bold : .regular).monospacedDigit())
                .foregroundStyle(isEnd ? Theme.ink : day == .today ? Theme.link : Theme.text)
                .frame(maxWidth: .infinity, minHeight: 44)
                .background { if isEnd { Circle().fill(Theme.coral) } }
                .background { if range?.contains(day) == true, !isEnd { Rectangle().fill(Theme.peach) } }
        }
        .buttonStyle(.press)
        .accessibilityLabel("\(day.short)/\(day.year)")
        .accessibilityAddTraits(isEnd ? .isSelected : [])
    }
}
