package vn.devt.billet.feature.suggestion

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.DecisionChoice
import vn.devt.billet.core.model.ExpenseRule
import vn.devt.billet.core.model.RuleActions
import vn.devt.billet.core.model.RuleConditions

class SettingsModelTest {
    private val rule = ExpenseRule(
        id = "9",
        conditions = RuleConditions(choiceId = "4", placeKey = "w3gv2c1"),
        actions = RuleActions(5_000, "VND", "2"),
    )

    @Test
    fun describesRulesInPlainVietnamese() {
        val choice = DecisionChoice("4", "personal", label = "Gửi xe – Tòa A")
        assertEquals(
            "Khi “Gửi xe – Tòa A” · tại một địa điểm",
            describeConditions(rule.conditions, listOf(choice), emptyList()),
        )
        assertEquals("Điền 5.000₫ · Di chuyển", describeActions(rule.actions, listOf(Category("2", name = "Di chuyển"))))
        assertEquals("Học từ lịch sử", originLabel("learned"))
        assertEquals("Bạn tạo", originLabel("user"))
    }

    @Test
    fun editingKeepsThePlaceKey() {
        val input = rule.toForm().copy(amount = "6.000").toInput() as RuleInput.Valid
        assertEquals(
            Json.parseToJsonElement(
                """{"conditions":{"choiceId":"4","placeKey":"w3gv2c1"},""" +
                    """"actions":{"amountMinor":"6000","currency":"VND","categoryId":"2"}}""",
            ),
            buildJsonObject { input.write(this) },
        )
    }

    @Test
    fun needsAConditionAndAnAction() {
        assertEquals(RuleInput.Invalid("Chọn ít nhất một điều kiện."), RuleForm().toInput())
        assertEquals(RuleInput.Invalid("Chọn ít nhất một giá trị để điền."), RuleForm(imageType = "food").toInput())
        assertEquals(
            RuleInput.Invalid("Số tiền chỉ gồm chữ số và lớn hơn 0."),
            RuleForm(imageType = "food", amount = "0").toInput(),
        )
    }
}
