package vn.devt.billet.app

import android.content.Intent
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "vi-w411dp-h891dp-xhdpi")
class AppFlowTest {
    @get:Rule
    val app = BilletAppRule()

    @Test
    @MainThreadEffects
    fun savesAnExpenseFromASamplePhoto() {
        app.launch()
        app.awaitCard("Phở bò tái")
        app.awaitLabel("Thêm chi tiêu").performClick()
        app.tap("Nhập tay")
        app.awaitLabel("Số tiền")
        app.tap("Lưu chi tiêu")
        app.awaitText("Nhập số tiền lớn hơn 0.")
        app.ui.onNode(hasSetTextAction() and hasContentDescription("Số tiền")).performTextInput("58000")
        app.tap("Lưu chi tiêu")
        app.awaitRequest("POST /expenses")
        assertEquals(58_000L, app.server.expenses.last().amountMinor)
        app.awaitText("Đã lưu vào dòng thời gian")
    }

    @Test
    fun deletesAnExpenseAfterConfirming() {
        app.launch()
        app.awaitCard("Phở bò tái").performClick()
        app.awaitText("Xoá khoản chi").performScrollTo().performClick()
        assertFalse(app.server.requests.any { it.startsWith("DELETE") })
        app.tap("Xoá")
        app.awaitRequest("DELETE /expenses/1")
        app.awaitCard("Cà phê sáng")
        assertTrue(app.server.expenses.none { it.id == "1" })
    }

    @Test
    fun searchesByText() {
        app.launch()
        app.awaitCard("Phở bò tái")
        app.awaitLabel("Tìm kiếm").performClick()
        app.awaitLabel("Tìm khoản chi").performTextInput("điện")
        app.awaitCard("Tiền điện")
        app.ui.waitUntil(10_000) {
            app.ui.onAllNodes(hasContentDescription("Phở bò tái", substring = true)).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun keepsTheSearchPositionAfterOpeningAnExpense() {
        val sample = app.server.expenses.first { it.id == "6" }
        repeat(80) { app.server.expenses += sample.copy(id = "${200 + it}", caption = "Khoản số $it") }
        app.launch()
        app.awaitCard("Phở bò tái")
        app.awaitLabel("Tìm kiếm").performClick()
        app.awaitLabel("Tìm khoản chi").performTextInput("khoản số")
        app.awaitCard("Khoản số 0")
        app.scrollToCard("Khoản số 70").performClick()
        app.awaitText("Xoá khoản chi")
        val seen = app.server.requests.count { it == "GET /expenses" }
        app.awaitLabel("Quay lại").performClick()
        app.awaitCard("Khoản số 70")
        app.ui.waitUntil(10_000) {
            app.ui.waitForIdle()
            app.server.requests.count { it == "GET /expenses" } > seen
        }
        app.awaitCard("Khoản số 70")
    }

    @Test
    fun showsAChangedSettingWhenReturningToTheProfile() {
        app.launch()
        app.awaitLabel("Tài khoản").performClick()
        app.awaitText("Tiền tệ").performScrollTo().performClick()
        app.awaitText("USD", substring = true).performClick()
        app.awaitRequest("PATCH /profile/settings")
        app.awaitText("Đã lưu thay đổi")
        app.awaitLabel("Quay lại").performClick()
        app.awaitText("Hồ sơ")
        app.awaitText("USD")
    }

    @Test
    fun savesOverAnExpenseChangedElsewhere() {
        app.launch()
        app.awaitCard("Phở bò tái").performClick()
        app.awaitLabel("Sửa khoản chi").performClick()
        app.ui.onNode(hasSetTextAction() and hasContentDescription("Số tiền")).performTextReplacement("70000")
        val index = app.server.expenses.indexOfFirst { it.id == "1" }
        app.server.expenses[index] = app.server.expenses[index].let { it.copy(version = it.version + 1) }
        app.tap("Lưu thay đổi")
        app.awaitText("Khoản chi này vừa được sửa ở nơi khác", substring = true)
        assertEquals(65_000L, app.server.expenses[index].amountMinor)
        app.tap("Lưu thay đổi")
        app.awaitText("Xoá khoản chi")
        assertEquals(70_000L, app.server.expenses[index].amountMinor)
    }

    @Test
    @MainThreadEffects
    fun aNotificationWaitsForAnUnsavedEdit() {
        app.launch()
        app.awaitCard("Phở bò tái").performClick()
        app.awaitLabel("Sửa khoản chi").performClick()
        app.ui.onNode(hasSetTextAction() and hasContentDescription("Số tiền")).performTextReplacement("70000")
        app.ui.waitForIdle()
        app.notify("/statistics?period=month")
        app.ui.waitForIdle()
        app.awaitText("Sửa khoản chi")
        app.tap("Huỷ")
        app.tap("Bỏ thay đổi")
        app.awaitRequest("GET /reports/spending")
    }

    @Test
    @MainThreadEffects
    fun aNotificationLeavesAnUntouchedSharedPhoto() {
        app.launch()
        app.awaitCard("Phở bò tái")
        app.share()
        app.awaitText("Lưu chi tiêu")
        app.notify("/statistics?period=month")
        app.awaitRequest("GET /reports/spending")
        app.ui.waitForIdle()
        assertTrue(app.ui.onAllNodesWithText("Lưu chi tiêu").fetchSemanticsNodes().isEmpty())
        assertEquals(null, app.container.inbox.pending)
    }

    @Test
    fun ignoresANotificationReplayedFromRecents() {
        app.launch()
        app.awaitCard("Phở bò tái")
        app.notify("/capture", Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertEquals(null, app.container.push.route.value)
    }

    @Test
    fun switchesTabs() {
        app.launch()
        app.awaitCard("Phở bò tái")
        app.ui.onNode(hasText("Thống kê") and hasClickAction())
            .performClick().assertIsSelected()
        app.awaitRequest("GET /reports/spending")
        app.ui.onNode(hasText("Bảng") and hasClickAction())
            .performClick().assertIsSelected()
        app.awaitRequest("GET /expenses/calendar/history")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "vi-w411dp-h891dp-xhdpi")
class LoginFlowTest {
    @get:Rule
    val app = BilletAppRule(signedIn = false)

    @Test
    fun explainsAWrongPasswordThenSignsIn() {
        app.launch()
        app.awaitText("Chào mừng trở lại")
        app.field("Username, email hoặc số điện thoại").performTextInput("devt")
        app.field("Mật khẩu").performTextInput("nope")
        app.tap("Đăng nhập")
        app.awaitText("Sai tài khoản hoặc mật khẩu")
        assertTrue("POST /auth/login" in app.server.requests)
    }

    @Test
    fun signingOutReturnsToLogin() {
        app.launch()
        app.awaitText("Chào mừng trở lại")
        app.field("Username, email hoặc số điện thoại").performTextInput("devt")
        app.field("Mật khẩu").performTextInput("devt")
        app.tap("Đăng nhập")
        app.awaitLabel("Tài khoản").performClick()
        app.awaitText("Đăng xuất")
        runBlocking { app.container.services.session.logout() }
        app.awaitText("Chào mừng trở lại")
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "vi-w411dp-h891dp-xhdpi")
class IntroFlowTest {
    @get:Rule
    val app = BilletAppRule()

    @Test
    @MainThreadEffects
    fun aNewAccountSeesTheIntroOnce() {
        app.server.expenses.clear()
        app.server.settings = app.server.settings.copy(introCompletedAt = null)
        app.launch()
        app.awaitText("Bỏ qua")
        app.shoot("light-intro")
        app.tap("Bỏ qua")
        app.awaitRequest("PATCH /profile/settings")
        assertTrue(app.server.settings.introCompletedAt != null)
    }
}
