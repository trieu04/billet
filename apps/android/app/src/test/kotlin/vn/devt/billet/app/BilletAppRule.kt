package vn.devt.billet.app

import android.app.Application
import android.content.Intent
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import mockwebserver3.MockWebServer
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.store.StoredTokens
import vn.devt.billet.core.store.TokenStore

/**
 * Effect của test này về luồng chính như máy thật; cần khi app điều hướng sau một việc chạy nền.
 * Không dùng cho mọi test vì `performScrollTo` không dừng với dispatcher này.
 */
@Target(AnnotationTarget.FUNCTION)
annotation class MainThreadEffects

/** Chạy cả app trên JVM, nói chuyện HTTP thật với [FakeBillet]. */
class BilletAppRule(private val signedIn: Boolean = true) : TestRule {
    val server = FakeBillet()
    lateinit var container: AppContainer
        private set

    private val web = MockWebServer()
    private lateinit var compose: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>
    val ui get() = compose

    private val network = object : ExternalResource() {
        override fun before() {
            web.dispatcher = server
            web.start()
        }

        override fun after() = web.close()
    }

    override fun apply(base: Statement, description: Description): Statement {
        val onMain = description.getAnnotation(MainThreadEffects::class.java) != null
        compose = createAndroidComposeRule<ComponentActivity>(
            if (onMain) StandardTestDispatcher() else UnconfinedTestDispatcher(),
        )
        return RuleChain.outerRule(network).around(compose).apply(base, description)
    }

    /**
     * Phần native của Robolectric khởi tạo không an toàn khi nhiều luồng cùng giải mã ảnh lần đầu
     * (treo hoặc sập JVM), nên giải mã sẵn một ảnh trên luồng test.
     */
    private fun warmUpImageDecoder() {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(File("src/main/assets/placeholders/food-bowl-1.jpg")))
    }

    fun launch() {
        warmUpImageDecoder()
        val tokens = object : TokenStore {
            private var value = if (signedIn) StoredTokens("a", "r") else null
            override fun load() = value
            override fun save(tokens: StoredTokens?) {
                value = tokens
            }
        }
        val application = ApplicationProvider.getApplicationContext<Application>()
        compose.runOnUiThread {
            container = AppContainer(
                application,
                AppServices(application, web.url("/api/v1").toString().trimEnd('/'), tokens),
            )
            compose.activity.setContent { BilletApp(container) }
        }
    }

    fun awaitText(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        explain {
            compose.waitUntil("chờ \"$text\"", TIMEOUT_MS) {
                compose.onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty()
            }
        }
        return compose.onAllNodesWithText(text, substring).onFirst()
    }

    /** Thẻ khoản chi trên Nhật ký; nội dung nằm trong nhãn trợ năng của cả thẻ. */
    fun awaitCard(title: String): SemanticsNodeInteraction {
        val card = hasContentDescription(title, substring = true) and hasClickAction()
        explain { compose.waitUntil("chờ thẻ $title", TIMEOUT_MS) { compose.onAllNodes(card).fetchSemanticsNodes().isNotEmpty() } }
        return compose.onAllNodes(card).onFirst()
    }

    fun awaitLabel(label: String): SemanticsNodeInteraction {
        explain {
            compose.waitUntil("chờ [$label]", TIMEOUT_MS) {
                compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()
            }
        }
        return compose.onAllNodesWithContentDescription(label).onFirst()
    }

    /** Khi chờ quá giờ, kèm nội dung đang hiện và các request đã nhận để biết app dừng ở đâu. */
    private fun explain(wait: () -> Unit) = try {
        wait()
    } catch (error: ComposeTimeoutException) {
        val visible = compose.onAllNodes(SemanticsMatcher("có chữ") { SemanticsProperties.Text in it.config })
            .fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.Text] }
        throw AssertionError("${error.message}\nĐang hiện: $visible\nRequest: ${server.requests}", error)
    }

    fun awaitRequest(line: String) = compose.waitUntil("chờ $line", TIMEOUT_MS) {
        // Điều kiện không đọc cây giao diện thì phải tự cho luồng chính chạy tiếp.
        compose.waitForIdle()
        line in server.requests
    }

    fun shoot(name: String) {
        // Ảnh giải mã ở luồng nền nên chờ thêm một nhịp thật sau khi giao diện đứng yên.
        repeat(6) {
            Thread.sleep(80)
            compose.waitForIdle()
        }
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/screens/$name.png")
    }

    /** Danh sách lười chỉ dựng thẻ đang thấy, nên cuộn từng đoạn tới khi thẻ xuất hiện. */
    fun scrollToCard(title: String): SemanticsNodeInteraction {
        val card = hasContentDescription(title, substring = true) and hasClickAction()
        explain {
            compose.waitUntil("cuộn tới $title", TIMEOUT_MS) {
                val found = compose.onAllNodes(card).fetchSemanticsNodes().isNotEmpty()
                if (!found) compose.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
                found
            }
        }
        return compose.onAllNodes(card).onFirst()
    }

    /** Như khi chạm một thông báo có đích [route]. */
    fun notify(route: String, flags: Int = 0) = compose.runOnUiThread {
        container.push.open(Intent().putExtra("route", route).addFlags(flags))
    }

    /** Như khi chia sẻ một ảnh vào Billet từ app khác. */
    fun share() = compose.runOnUiThread {
        val uri = Uri.fromFile(File("src/main/assets/placeholders/food-bowl-1.jpg").absoluteFile)
        val intent = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
        // Hộp nhận ảnh thay intent của Activity, mà ActivityScenario nhận ra Activity bằng chính intent đó.
        val original = compose.activity.intent
        container.inbox.receive(compose.activity, intent, recreated = false)
        compose.activity.intent = original
    }

    fun tap(text: String) = awaitText(text).performClick()

    fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))

    private companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
