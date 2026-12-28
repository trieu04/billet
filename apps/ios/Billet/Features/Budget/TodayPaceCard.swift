import SwiftUI

/// Today's spending against the daily allowance; opens the cycle in statistics.
struct TodayPaceCard: View {
    let budget: Budget?
    @Environment(MoneyVisibility.self) private var money
    @Environment(Router.self) private var router

    var body: some View {
        if let budget, let pace = TodayPace(budget) {
            let words = pace.words { money.format($0, budget.currency) }
            Button { router.showStatistics(.month, day: budget.today?.date) } label: {
                HStack(spacing: 14) {
                    PaceRing(progress: pace.progress, color: pace.color)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(words.title).font(.headline).foregroundStyle(Theme.text)
                        Text(words.detail).font(.subheadline)
                            .foregroundStyle(pace.tone == .over || pace.tone == .overBudget ? Theme.link : Theme.secondary)
                    }
                    .contentTransition(.numericText())
                    .multilineTextAlignment(.leading)
                    Spacer(minLength: 0)
                    Image(systemName: "chevron.right").font(.footnote.weight(.semibold)).foregroundStyle(Theme.secondary)
                }
                .card(padding: 16, radius: 22)
            }
            .buttonStyle(.press)
            .accessibilityElement(children: .ignore)
            .accessibilityAddTraits(.isButton)
            .accessibilityLabel(MoneyVisibility.spoken(words.spoken))
            .accessibilityHint("Mở thống kê kỳ này")
        }
    }
}

struct PaceRing: View {
    let progress: Double
    let color: Color
    var size: CGFloat = 42
    @State private var shown = 0.0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack {
            Circle().stroke(Theme.line, lineWidth: 5)
            Circle().trim(from: 0, to: shown)
                .stroke(color, style: StrokeStyle(lineWidth: 5, lineCap: .round))
                .rotationEffect(.degrees(-90))
        }
        .padding(2.5)
        .frame(width: size, height: size)
        .onChange(of: progress, initial: true) { _, value in
            withAnimation(reduceMotion ? nil : .smooth(duration: 0.7)) { shown = value }
        }
        .accessibilityHidden(true)
    }
}
