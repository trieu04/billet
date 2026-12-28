package vn.devt.billet.core.data

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import vn.devt.billet.core.api.ApiClient
import vn.devt.billet.core.api.ApiException
import vn.devt.billet.core.model.User
import vn.devt.billet.core.store.StoredTokens
import vn.devt.billet.core.store.TokenStore

class SessionTest {
    private class MemoryStore(var tokens: StoredTokens?) : TokenStore {
        override fun load() = tokens
        override fun save(tokens: StoredTokens?) {
            this.tokens = tokens
        }
    }

    private val server = MockWebServer()
    private val store = MemoryStore(StoredTokens("old", "refresh-1"))
    private lateinit var api: ApiClient
    private lateinit var session: Session
    private var cleared = 0

    @Before
    fun setUp() {
        server.start()
        api = ApiClient(server.url("/api/v1").toString().trimEnd('/')) { session }
        session = Session(store, CoroutineScope(SupervisorJob() + Dispatchers.IO)) { api }
        session.addClearTask { cleared++ }
    }

    @After
    fun tearDown() = server.close()

    private fun reply(code: Int, body: String = "") = MockResponse(code = code, body = body)
    private val user = """{"id":"1","username":"billet","displayName":"User"}"""
    private val rotated = """{"accessToken":"new","refreshToken":"refresh-2","user":$user}"""

    @Test
    fun restoresAValidSession() = runBlocking {
        server.enqueue(reply(200, user))
        session.restore()
        assertEquals("User", (session.state.value as SessionState.SignedIn).user?.displayName)
        val request = server.takeRequest()
        assertEquals("/api/v1/auth/me", request.url.encodedPath)
        assertEquals("Bearer old", request.headers["Authorization"])
    }

    @Test
    fun keepsTheSessionWhenTheServerIsUnwell() = listOf(500, 503, 408, 429, 403).forEach { code ->
        runBlocking {
            // OkHttp tự thử lại 408 và 503 một lần.
            server.dispatcher = always(reply(code))
            session.restore()
            assertEquals("$code", SessionState.SignedIn(null), session.state.value)
            assertEquals("old", store.tokens?.access)
        }
    }

    @Test
    fun keepsTheSessionOffline() = runBlocking {
        server.close()
        session.restore()
        assertEquals(SessionState.SignedIn(null), session.state.value)
        assertEquals("old", store.tokens?.access)
    }

    @Test
    fun keepsTheSessionBehindAWifiLoginPage() = runBlocking {
        server.enqueue(reply(200, "<html>Đăng nhập wifi</html>"))
        session.restore()
        assertEquals(SessionState.SignedIn(null), session.state.value)
        assertEquals("old", store.tokens?.access)
    }

    @Test
    fun readsResponsesOffTheCallingThread() = runBlocking {
        server.enqueue(reply(200, user))
        val caller = Thread.currentThread()
        val reader = api.execute("/profile", auth = false, build = {}) { Thread.currentThread() }
        assertTrue(reader !== caller)
    }

    @Test
    fun rotatesAnExpiredToken() = runBlocking {
        server.enqueue(reply(401))
        server.enqueue(reply(200, rotated))
        server.enqueue(reply(200, user))
        session.restore()
        assertTrue(session.state.value is SessionState.SignedIn)
        assertEquals(StoredTokens("new", "refresh-2"), store.tokens)
    }

    @Test
    fun endsTheSessionWhenRefreshIsRejected() = runBlocking {
        server.dispatcher = always(reply(401))
        session.restore()
        assertEquals(SessionState.SignedOut, session.state.value)
        assertNull(store.tokens)
        assertTrue(cleared > 0)
    }

    @Test
    fun keepsTheSessionWhenRefreshFailsOnTheServer() = runBlocking {
        server.dispatcher = on { path -> if (path.endsWith("/auth/refresh")) reply(500) else reply(401) }
        signIn()
        assertThrows(ApiException::class.java) { runBlocking { api.get<User>("/profile") } }
        assertEquals("old", store.tokens?.access)
    }

    @Test
    fun concurrentRequestsRefreshOnce() = runBlocking {
        var refreshes = 0
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = when {
                request.url.encodedPath.endsWith("/auth/refresh") -> {
                    refreshes++
                    reply(200, rotated)
                }
                request.headers["Authorization"] == "Bearer new" -> reply(200, user)
                else -> reply(401)
            }
        }
        signIn()
        List(6) { async(Dispatchers.IO) { api.get<User>("/profile") } }.awaitAll()
        assertEquals(1, refreshes)
    }

    @Test
    fun aRefreshFinishingAfterLogoutDoesNotSignBackIn() = runBlocking {
        server.dispatcher = on { path ->
            when {
                path.endsWith("/auth/refresh") ->
                    MockResponse.Builder().code(200).body(rotated).headersDelay(400, TimeUnit.MILLISECONDS).build()
                path.endsWith("/auth/logout") -> reply(204)
                else -> reply(401)
            }
        }
        signIn()
        val request = async(Dispatchers.IO) { runCatching { api.get<User>("/profile") } }
        while (server.requestCount < baseline + 2) delay(10)
        session.logout()
        request.await()
        assertEquals(SessionState.SignedOut, session.state.value)
        assertNull(store.tokens)
    }

    @Test
    fun showsTheServerMessage() {
        server.enqueue(reply(401, """{"message":"Sai tài khoản hoặc mật khẩu"}"""))
        val error = assertThrows(ApiException::class.java) { runBlocking { session.login("a", "b") } }
        assertEquals("Sai tài khoản hoặc mật khẩu", error.message)
        assertNull(server.takeRequest().headers["Authorization"])
    }

    /** Nạp token đã lưu mà không cần server xác nhận. */
    private suspend fun signIn() {
        val live = server.dispatcher
        server.dispatcher = always(reply(500))
        session.restore()
        server.dispatcher = live
        baseline = server.requestCount
    }

    private var baseline = 0

    private fun always(response: MockResponse) = on { response }

    private fun on(answer: (String) -> MockResponse) = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest) = answer(request.url.encodedPath)
    }
}
