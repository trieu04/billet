package vn.devt.billet.feature.onboarding

import java.time.Duration
import java.time.Instant
import vn.devt.billet.core.format.parseInstant
import vn.devt.billet.core.model.Profile
import vn.devt.billet.core.store.LocalPrefs

enum class Habit(val label: String, val endingTitle: String, val endingBody: String) {
    Never(
        "Chưa từng ghi",
        "Bắt đầu nhẹ thôi",
        "Trả tiền xong thì chụp một tấm. Tổng, danh mục và biểu đồ để Billet lo.",
    ),
    Lapsed(
        "Từng ghi rồi bỏ",
        "Lần này chỉ cần một tấm ảnh",
        "Không cần ghi đủ từng khoản. Khoản nào chụp được thì Billet giữ giúp bạn.",
    ),
    OtherApp(
        "Dùng app khác",
        "Nhanh hơn một chút",
        "Chụp, nhập số tiền là xong. Danh mục được gợi ý từ những gì bạn đã chọn.",
    ),
    Notebook(
        "Sổ tay hoặc Excel",
        "Để Billet cộng giúp bạn",
        "Bạn chỉ chụp và nhập số tiền; tổng theo ngày, tháng và danh mục có sẵn.",
    ),
}

/** Phần giới thiệu hiện một lần cho tài khoản chưa lưu gì, và không bao giờ che ảnh đang chờ nhập. */
fun shouldShowIntro(profile: Profile, doneOnDevice: Boolean, sharePending: Boolean): Boolean =
    profile.settings.introCompletedAt == null && profile.expenseCount == 0 && !doneOnDevice && !sharePending

enum class ChecklistItem(val label: String, val short: String) {
    FirstMoment("Lưu khoảnh khắc đầu tiên", "Lưu khoảnh khắc đầu"),
    Budget("Đặt ngân sách tháng", "Đặt ngân sách"),
    Reminder("Bật nhắc ghi chép", "Bật nhắc"),
}

enum class ChecklistView { Hidden, Full, Collapsed, Celebrate, BudgetInvite }

private val InvitePause: Duration = Duration.ofDays(30)

/**
 * Nội dung đầu trang Nhật ký. Checklist đã ẩn thì còn lời mời đặt ngân sách khi chưa có hạn mức, và
 * mỗi lần đóng lời mời thì tạm nghỉ 30 ngày. Xong hết thì chúc mừng một lần rồi thôi.
 */
fun checklistView(
    done: Set<ChecklistItem>,
    dismissed: Boolean,
    celebrated: Boolean,
    inviteClosedAt: Instant?,
    now: Instant,
): ChecklistView = when {
    dismissed && ChecklistItem.Budget in done -> ChecklistView.Hidden
    dismissed ->
        if (inviteClosedAt == null || Duration.between(inviteClosedAt, now) >= InvitePause) {
            ChecklistView.BudgetInvite
        } else {
            ChecklistView.Hidden
        }
    done.size == ChecklistItem.entries.size -> if (celebrated) ChecklistView.Hidden else ChecklistView.Celebrate
    done.isEmpty() -> ChecklistView.Full
    else -> ChecklistView.Collapsed
}

/** Cờ theo tài khoản chỉ giữ trên máy này. Mất cờ thì cùng lắm phần giới thiệu hiện thêm một lần. */
class OnboardingFlags(private val prefs: LocalPrefs, private val userId: String) {
    private fun key(name: String) = "billet.onboarding.$name.$userId"

    var introDone: Boolean
        get() = prefs.getBoolean(key("introDone"))
        set(value) = prefs.putBoolean(key("introDone"), value)
    var celebrated: Boolean
        get() = prefs.getBoolean(key("checklistCelebrated"))
        set(value) = prefs.putBoolean(key("checklistCelebrated"), value)
    var inviteClosedAt: Instant?
        get() = prefs.getString(key("budgetInviteClosedAt"))?.let(::parseInstant)
        set(value) = prefs.putString(key("budgetInviteClosedAt"), value?.toString())
}
