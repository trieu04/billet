import SwiftUI

/// First-run introduction: four pages, skippable from any of them.
struct IntroScreen: View {
    enum Outcome { case skip, capture, manual }
    let onFinish: (Outcome) -> Void

    @State private var step = 0
    @State private var habit: Habit?

    private static let pages: [(title: String, body: String)] = [
        ("Chụp là xong", "Trả tiền xong thì chụp một tấm, nhập số tiền. Billet lưu lại cùng giờ và nơi bạn chi."),
        ("Mỗi khoản chi là một khoảnh khắc", "Nhật ký giữ ảnh và lời ghi chú, nên xem lại là nhớ ngay mình đã chi cho gì."),
        ("Biết hôm nay nên chi bao nhiêu", "Đặt ngân sách tháng, Billet chia ra mức mỗi ngày và cho bạn biết khi sắp chạm."),
        ("Trước giờ bạn ghi chi tiêu thế nào?", "Câu trả lời chỉ nằm trên máy này, để Billet nói chuyện với bạn cho hợp."),
    ]
    private var isLast: Bool { step == Self.pages.count - 1 }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 14) {
                HStack(spacing: 6) {
                    ForEach(Self.pages.indices, id: \.self) { index in
                        Capsule().fill(index <= step ? Theme.coral : Theme.line).frame(height: 5)
                    }
                }
                .animation(.snappy, value: step)
                .accessibilityElement()
                .accessibilityLabel("Bước \(step + 1)/\(Self.pages.count)")
                Button("Bỏ qua") { onFinish(.skip) }
                    .font(.subheadline.weight(.semibold)).tint(Theme.secondary).frame(minWidth: 44, minHeight: 44)
                    .accessibilityHint("Bỏ qua phần giới thiệu và vào nhật ký")
            }
            .padding(.horizontal, 20)

            TabView(selection: $step) {
                ForEach(Self.pages.indices, id: \.self) { index in page(index).tag(index) }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))

            VStack(spacing: 10) {
                if isLast {
                    Button { onFinish(.capture) } label: { Label("Chụp khoảnh khắc đầu tiên", systemImage: "camera.fill") }
                        .buttonStyle(.primary)
                    Button("Nhập tay") { onFinish(.manual) }.buttonStyle(.secondary)
                } else {
                    Button("Tiếp tục") { withAnimation { step += 1 } }.buttonStyle(.primary)
                }
            }
            .padding(20)
        }
        .foregroundStyle(Theme.text)
        .canvas()
    }

    private func page(_ index: Int) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                demo(index)
                    .frame(maxWidth: .infinity, minHeight: index == 3 ? 130 : 260)
                    .accessibilityHidden(true)
                Text(Self.pages[index].title).font(.title.bold()).accessibilityAddTraits(.isHeader)
                Text(Self.pages[index].body).font(.body).foregroundStyle(Theme.secondary)
                if index == 3 { habits }
            }
            .padding(24)
        }
        .scrollBounceBehavior(.basedOnSize)
    }

    private var habits: some View {
        VStack(alignment: .leading, spacing: 10) {
            ForEach(Habit.allCases) { option in
                Button {
                    withAnimation(.snappy) { habit = option }
                    Haptics.select()
                } label: {
                    HStack(spacing: 12) {
                        Image(systemName: habit == option ? "checkmark.circle.fill" : "circle").foregroundStyle(Theme.link)
                        Text(option.label).foregroundStyle(Theme.text)
                        Spacer()
                    }
                    .padding(.horizontal, 16).frame(minHeight: 50)
                    .background(habit == option ? Theme.peach : Theme.card, in: .rect(cornerRadius: 16, style: .continuous))
                }
                .buttonStyle(.press)
                .accessibilityAddTraits(habit == option ? .isSelected : [])
            }
            let ending = Habit.ending(habit)
            VStack(alignment: .leading, spacing: 4) {
                Text(ending.title).font(.headline)
                Text(ending.body).font(.subheadline).foregroundStyle(Theme.secondary)
            }
            .padding(.top, 8)
        }
    }

    /// Drawings of the product. None of these figures reach the journal.
    @ViewBuilder private func demo(_ index: Int) -> some View {
        switch index {
        case 0:
            HStack(spacing: 10) {
                tile(Theme.camera) { Image(systemName: "camera.fill").font(.title2).foregroundStyle(Color(hex: 0xF4B89C)) }
                Image(systemName: "arrow.right").foregroundStyle(Theme.secondary)
                tile(Theme.card) { Text("45.000₫").font(.amount(.callout)) }
                Image(systemName: "arrow.right").foregroundStyle(Theme.secondary)
                tile(Theme.sage) {
                    VStack(spacing: 4) {
                        Image(systemName: "checkmark").font(.title3.bold())
                        Text("Đã lưu").font(.caption.weight(.semibold))
                    }
                    .foregroundStyle(Theme.green)
                }
            }
        case 1:
            HStack(spacing: -18) {
                moment("Cà phê sáng", "cup.and.saucer.fill", Theme.peach).rotationEffect(.degrees(-5))
                moment("Chợ cuối tuần", "bag.fill", Theme.sage).rotationEffect(.degrees(4)).offset(y: 18)
            }
        case 2:
            HStack(spacing: 16) {
                PaceRing(progress: 0.5, color: Theme.within, size: 58)
                VStack(alignment: .leading, spacing: 3) {
                    Text("Hôm nay 60.000₫").font(.headline)
                    Text("Mức 120.000₫/ngày · còn 14 ngày").font(.footnote).foregroundStyle(Theme.secondary)
                }
            }
            .card()
        default:
            Image(systemName: "book.pages.fill").font(.system(size: 40)).foregroundStyle(Theme.link)
                .frame(width: 100, height: 100).background(Theme.peach, in: .rect(cornerRadius: 30, style: .continuous))
        }
    }

    private func tile(_ color: Color, @ViewBuilder content: () -> some View) -> some View {
        content().frame(width: 88, height: 112)
            .background(color, in: .rect(cornerRadius: 22, style: .continuous))
            .shadow(color: .black.opacity(0.08), radius: 10, y: 5)
    }

    private func moment(_ caption: String, _ symbol: String, _ color: Color) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Image(systemName: symbol).font(.largeTitle).foregroundStyle(Theme.text)
                .frame(width: 124, height: 142).background(color, in: .rect(cornerRadius: 16, style: .continuous))
            Text(caption).font(.footnote.weight(.semibold))
        }
        .padding(10)
        .background(Theme.card, in: .rect(cornerRadius: 22, style: .continuous))
        .shadow(color: .black.opacity(0.1), radius: 12, y: 6)
    }
}
