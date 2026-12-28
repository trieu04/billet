import Foundation

enum Habit: String, CaseIterable, Identifiable {
    case never, lapsed, otherApp, notebook
    var id: String { rawValue }

    var label: String {
        switch self {
        case .never: "Chưa từng ghi"
        case .lapsed: "Từng ghi rồi bỏ"
        case .otherApp: "Dùng app khác"
        case .notebook: "Sổ tay hoặc Excel"
        }
    }

    /// Closing words of the introduction. The answer stays on this screen and changes nothing else.
    static func ending(_ habit: Habit?) -> (title: String, body: String) {
        switch habit {
        case .never: ("Bắt đầu nhẹ thôi", "Trả tiền xong thì chụp một tấm. Tổng, danh mục và biểu đồ để Billet lo.")
        case .lapsed: ("Lần này chỉ cần một tấm ảnh", "Không cần ghi đủ từng khoản. Khoản nào chụp được thì Billet giữ giúp bạn.")
        case .otherApp: ("Nhanh hơn một chút", "Chụp, nhập số tiền là xong. Danh mục được gợi ý từ những gì bạn đã chọn.")
        case .notebook: ("Để Billet cộng giúp bạn", "Bạn chỉ chụp và nhập số tiền; tổng theo ngày, tháng và danh mục có sẵn.")
        case nil: ("Sẵn sàng rồi", "Khoảnh khắc đầu tiên chỉ mất vài giây.")
        }
    }
}

/// Per-account marks kept on this device.
struct OnboardingFlags {
    enum Flag: String { case introDone, checklistCelebrated, budgetInviteClosedAt }
    var defaults: UserDefaults = .standard
    let userID: String

    private func key(_ flag: Flag) -> String { "billet.onboarding.\(flag.rawValue).\(userID)" }
    func date(_ flag: Flag) -> Date? { defaults.object(forKey: key(flag)) as? Date }
    func mark(_ flag: Flag, _ date: Date = Date()) { defaults.set(date, forKey: key(flag)) }
}

/// The three first steps. They follow the account's data, so work on another device counts.
struct Checklist: Equatable {
    enum Step: CaseIterable { case firstMoment, budget, reminder }
    enum Presentation { case hidden, full, collapsed, celebrate, budgetInvite }

    var done: Set<Step>

    init(expenseCount: Int, budgetSet: Bool, reminderEnabled: Bool) {
        done = []
        if expenseCount > 0 { done.insert(.firstMoment) }
        if budgetSet { done.insert(.budget) }
        if reminderEnabled { done.insert(.reminder) }
    }

    static func label(_ step: Step) -> String {
        switch step {
        case .firstMoment: "Lưu khoảnh khắc đầu tiên"
        case .budget: "Đặt ngân sách tháng"
        case .reminder: "Bật nhắc ghi chép"
        }
    }

    var progress: String { "\(done.count)/\(Step.allCases.count)" }

    /// `Bắt đầu với Billet · 2/3 · Còn: Bật nhắc`
    var summary: String {
        let left = Step.allCases.filter { !done.contains($0) }.map { step in
            switch step {
            case .firstMoment: "Lưu khoảnh khắc đầu"
            case .budget: "Đặt ngân sách"
            case .reminder: "Bật nhắc"
            }
        }
        return "Bắt đầu với Billet · \(progress)" + (left.isEmpty ? "" : " · Còn: \(left.joined(separator: ", "))")
    }

    static let invitePause: TimeInterval = 30 * 24 * 60 * 60

    /// A dismissed list leaves only an invitation to set a budget, paused for 30 days when closed.
    func presentation(dismissedAt: Date?, celebrated: Bool, inviteClosedAt: Date?, now: Date = Date()) -> Presentation {
        if dismissedAt != nil {
            if done.contains(.budget) { return .hidden }
            guard let inviteClosedAt else { return .budgetInvite }
            return now.timeIntervalSince(inviteClosedAt) >= Self.invitePause ? .budgetInvite : .hidden
        }
        if done.count == Step.allCases.count { return celebrated ? .hidden : .celebrate }
        return done.isEmpty ? .full : .collapsed
    }
}

/// Shows the introduction once per account, only before the first expense and never over a shared photo.
enum IntroGate {
    static func shouldShow(completedAt: Date?, expenseCount: Int, doneOnDevice: Bool, sharePending: Bool) -> Bool {
        completedAt == nil && expenseCount == 0 && !doneOnDevice && !sharePending
    }
}
