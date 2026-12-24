import SwiftUI

/// “Bắt đầu với Billet” at the top of the journal.
struct StartChecklist: View {
    /// The journal's own overview, so both read the same cycle. Missing until loaded.
    let budget: Budget?
    @Environment(\.apiClient) private var api
    @Environment(Router.self) private var router
    @State private var profile = Loader<Profile>()
    @State private var expanded = false
    @State private var closed = false
    @State private var celebrating = false

    var body: some View {
        content
            .task(id: router.revision) { await profile.load { try await api.send(.get, "/profile") } }
    }

    @ViewBuilder private var content: some View {
        if !closed, let profile = profile.value, let budget {
            let flags = OnboardingFlags(userID: profile.id)
            let list = Checklist(
                expenseCount: profile.expenseCount, budgetSet: budget.isSet,
                reminderEnabled: profile.settings.reminderEnabled)
            let presentation = list.presentation(
                dismissedAt: profile.settings.checklistDismissedAt,
                celebrated: flags.date(.checklistCelebrated) != nil && !celebrating,
                inviteClosedAt: flags.date(.budgetInviteClosedAt))
            switch presentation {
            case .hidden: EmptyView()
            case .budgetInvite: invite(flags)
            case .celebrate:
                celebration.onAppear {
                    celebrating = true
                    flags.mark(.checklistCelebrated)
                }
            case .collapsed where !expanded: collapsed(list)
            case .collapsed, .full: full(list, canCollapse: presentation == .collapsed)
            }
        }
    }

    private func invite(_ flags: OnboardingFlags) -> some View {
        HStack(spacing: 4) {
            Button { router.openSettings(.budget) } label: {
                Label("Đặt ngân sách để biết mỗi ngày nên chi bao nhiêu", systemImage: "target")
                    .font(.subheadline.weight(.medium)).foregroundStyle(Theme.text)
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
            }
            .buttonStyle(.press)
            Button("Đóng", systemImage: "xmark") {
                withAnimation { closed = true }
                flags.mark(.budgetInviteClosedAt)
            }
            .labelStyle(.iconOnly).font(.footnote.weight(.semibold)).tint(Theme.secondary)
            .frame(width: 44, height: 44)
            .accessibilityHint("Ẩn lời mời này trong 30 ngày")
        }
        .card(padding: 10, radius: 20)
    }

    private var celebration: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label("Xong cả ba bước", systemImage: "party.popper.fill").font(.headline).foregroundStyle(Theme.green)
            Text("Billet đã sẵn sàng: chụp khi chi, xem nhịp mỗi ngày và nhận lời nhắc đúng giờ.")
                .font(.subheadline).foregroundStyle(Theme.secondary)
            textButton("Đóng") { closed = true }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .card()
    }

    private func collapsed(_ list: Checklist) -> some View {
        Button { withAnimation(.snappy) { expanded = true } } label: {
            HStack(spacing: 12) {
                segments(list).frame(width: 48)
                Text(list.summary).font(.subheadline.weight(.medium)).foregroundStyle(Theme.text)
                    .multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                Image(systemName: "chevron.down").font(.footnote.weight(.semibold)).foregroundStyle(Theme.secondary)
            }
            .card(padding: 14, radius: 20)
        }
        .buttonStyle(.press)
        .accessibilityHint("Mở danh sách các bước")
    }

    private func full(_ list: Checklist, canCollapse: Bool) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("Bắt đầu với Billet").font(.headline).accessibilityAddTraits(.isHeader)
                Spacer()
                Text(list.progress).font(.subheadline.weight(.semibold).monospacedDigit()).foregroundStyle(Theme.secondary)
            }
            segments(list)
            ForEach(Checklist.Step.allCases, id: \.self) { step in
                let done = list.done.contains(step)
                Button { open(step) } label: {
                    HStack(spacing: 12) {
                        Image(systemName: done ? "checkmark.circle.fill" : "circle")
                            .font(.title3).foregroundStyle(done ? Theme.green : Theme.secondary)
                        Text(Checklist.label(step)).foregroundStyle(done ? Theme.secondary : Theme.text).strikethrough(done)
                        Spacer()
                        if !done { Image(systemName: "chevron.right").font(.footnote.weight(.semibold)).foregroundStyle(Theme.secondary) }
                    }
                    .frame(minHeight: 44)
                }
                .buttonStyle(.press)
                .disabled(done)
                .accessibilityLabel(Checklist.label(step) + (done ? ", đã xong" : ""))
            }
            HStack {
                if canCollapse { textButton("Thu gọn") { expanded = false } }
                Spacer()
                textButton("Ẩn") {
                    closed = true
                    Task { try? await api.updateSettings(SettingsPatch(checklistDismissed: true)) }
                }
                .accessibilityHint("Không hiện thẻ này nữa trên mọi thiết bị")
            }
        }
        .foregroundStyle(Theme.text)
        .card()
    }

    private func segments(_ list: Checklist) -> some View {
        HStack(spacing: 4) {
            ForEach(0..<Checklist.Step.allCases.count, id: \.self) { index in
                Capsule().fill(index < list.done.count ? Theme.within : Theme.line).frame(height: 5)
            }
        }
        .accessibilityHidden(true)
    }

    private func textButton(_ title: String, action: @escaping () -> Void) -> some View {
        Button(title) { withAnimation(.snappy) { action() } }
            .font(.subheadline.weight(.semibold)).tint(Theme.link).frame(minHeight: 44)
    }

    private func open(_ step: Checklist.Step) {
        switch step {
        case .firstMoment: router.capture()
        case .budget: router.openSettings(.budget)
        case .reminder: router.openSettings(.reminder)
        }
    }
}
