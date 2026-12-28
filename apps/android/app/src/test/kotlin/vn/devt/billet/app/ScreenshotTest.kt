package vn.devt.billet.app

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Vẽ từng màn ở chế độ sáng và tối. Chạy thường chỉ kiểm tra màn dựng được; ảnh ghi ra
 * `build/outputs/screens` khi chạy `recordRoborazziDebug`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "vi-w411dp-h891dp-xhdpi")
class ScreenshotTest(private val appearance: String) {
    @get:Rule
    val app = BilletAppRule()

    @Before
    fun open() {
        app.server.settings = app.server.settings.copy(appearance = appearance)
    }

    private fun home() {
        app.launch()
        app.awaitCard("Phở bò tái")
    }

    private fun shoot(name: String) = app.shoot("$appearance-$name")

    private fun tab(label: String) = app.ui.onNode(hasText(label) and hasClickAction()).performClick()

    @Test
    fun journal() {
        home()
        shoot("journal")
    }

    @Test
    fun calendar() {
        home()
        tab("Bảng")
        app.awaitRequest("GET /expenses/calendar/history")
        shoot("calendar")
    }

    @Test
    fun statistics() {
        home()
        tab("Thống kê")
        app.awaitText("Điểm nhấn")
        shoot("statistics")
        app.awaitText("Điểm nhấn").performScrollTo()
        shoot("statistics-more")
    }

    @Test
    fun detail() {
        home()
        app.awaitCard("Phở bò tái").performClick()
        app.awaitText("13 Lò Đúc, Hai Bà Trưng")
        shoot("detail")
    }

    @Test
    @MainThreadEffects
    fun captureAndReview() {
        home()
        app.awaitLabel("Thêm chi tiêu").performClick()
        app.awaitText("Nhập tay")
        shoot("capture")
        app.tap("Nhập tay")
        app.awaitLabel("Số tiền")
        shoot("review")
    }

    @Test
    fun search() {
        home()
        app.awaitLabel("Tìm kiếm").performClick()
        app.awaitLabel("Tìm khoản chi")
        shoot("search")
    }

    @Test
    fun profile() {
        home()
        app.awaitLabel("Tài khoản").performClick()
        app.awaitText("Đăng xuất")
        shoot("profile")
    }

    @Test
    fun settings() {
        home()
        app.awaitLabel("Tài khoản").performClick()
        app.tap("Quản lý danh mục")
        app.awaitText("Di chuyển")
        shoot("categories")
        app.ui.runOnUiThread { app.ui.activity.onBackPressedDispatcher.onBackPressed() }
        app.tap("Gợi ý tự động")
        app.awaitText("Gửi xe – Tòa A", substring = true)
        shoot("suggestions")
    }

    @Test
    @MainThreadEffects
    fun captureSheets() {
        home()
        app.awaitLabel("Thêm chi tiêu").performClick()
        app.tap("Nhập tay")
        app.awaitText("Hôm nay", substring = true).performClick()
        app.awaitText("Thời gian")
        shoot("sheet-time")
    }

    @Test
    @MainThreadEffects
    fun leavingSheet() {
        home()
        app.awaitLabel("Thêm chi tiêu").performClick()
        app.tap("Nhập tay")
        app.awaitLabel("Số tiền")
        app.ui.onNode(hasSetTextAction() and hasContentDescription("Số tiền")).performTextInput("58000")
        shoot("review-typing")
        app.ui.runOnUiThread { app.ui.activity.onBackPressedDispatcher.onBackPressed() }
        app.awaitText("Bỏ khoản chi này?")
        shoot("sheet-leave")
    }

    @Test
    fun filterSheet() {
        home()
        app.awaitLabel("Tìm kiếm").performClick()
        app.tap("Lọc")
        app.awaitText("Có ảnh")
        shoot("sheet-filter")
    }

    @Test
    fun categorySheet() {
        home()
        app.awaitLabel("Tài khoản").performClick()
        app.tap("Quản lý danh mục")
        app.tap("Thêm danh mục")
        app.awaitText("Danh mục mới")
        shoot("sheet-category")
    }

    @Test
    fun ruleSheet() {
        home()
        app.awaitLabel("Tài khoản").performClick()
        app.tap("Gợi ý tự động")
        app.awaitText("Gửi xe – Tòa A", substring = true)
        app.ui.onAllNodesWithText("Thêm").onLast().performClick()
        app.awaitText("Quy tắc mới")
        shoot("sheet-rule")
    }

    @Test
    fun budget() {
        home()
        app.awaitLabel("Tài khoản").performClick()
        app.tap("Ngân sách tháng ${java.time.LocalDate.now().monthValue}")
        app.awaitText("Ăn uống")
        shoot("budget")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun appearances() = listOf("light", "dark")
    }
}
