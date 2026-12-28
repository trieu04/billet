package vn.devt.billet.feature.suggestion

import java.io.File
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhotoSessionTest {
    private val photo = File("photo.jpg")

    private class Fakes(private val scope: TestScope) : PhotoSessionDeps {
        val ocr = CompletableDeferred<List<OcrLine>?>()
        val compressed = CompletableDeferred<File?>()
        val decision = CompletableDeferred<InferenceResult?>()
        val place = CompletableDeferred<String?>()
        val requests = mutableListOf<DecisionRequest>()
        var calls = 0

        override suspend fun recognizeText(photo: File) = ocr.also { calls++ }.await()
        override suspend fun compress(photo: File, config: DecisionImageConfig) = compressed.also { calls++ }.await()
        override suspend fun requestDecision(request: DecisionRequest): InferenceResult? {
            requests += request
            return decision.await()
        }
        override suspend fun readPlaceKey() = place.also { calls++ }.await()
        override fun now(): Instant = CaptureInstant.plusMillis(scope.currentTime)
    }

    private val parkingRule = SuggestionRule(
        id = "rule-parking-a",
        origin = RuleOrigin.Learned,
        conditions = Conditions(choiceId = "choice-parking-a"),
        actions = Actions("5000", "VND", "cat-transport"),
        confidence = 0.8,
    )
    private val parking = InferenceResult(
        id = "77",
        status = "succeeded",
        imageType = InferenceChoice("parking_ticket", 0.93),
        personalChoice = InferenceChoice("choice-parking-a", 0.85),
    )

    private fun snapshot(
        rules: List<SuggestionRule> = listOf(parkingRule),
        features: SuggestionFeatures = SuggestionFeatures(suggestions = true, ruleLearning = true),
    ) = Snapshot(
        imageTypes = emptyList(),
        choices = listOf(PersonalChoice("choice-parking-a", "Gửi xe – Tòa A")),
        rules = rules,
        defaultRules = emptyList(),
        thresholds = Thresholds(0.8, 0.7, 0.6),
        decisionImage = DecisionImageConfig(1024, 0.6, 0.45, 150_000, 400_000),
        features = features,
    )

    private fun TestScope.session(fakes: Fakes, snapshot: Snapshot? = snapshot(), photo: File? = this@PhotoSessionTest.photo) =
        PhotoSession(TestScope(UnconfinedTestDispatcher(testScheduler)), fakes, photo, CaptureInstant, snapshot)

    private fun fixture(name: String) = ReceiptFixtures.first { it.name.startsWith(name) }.lines
    private val PhotoSession.draft get() = state.value.draft
    private fun PhotoSession.payload(omitCategory: Boolean = false): JsonObject =
        buildJsonObject { writePayload(this, omitCategory) }

    @Test
    fun mergesReceiptAndDecisionIntoOneDraft() = runTest {
        val fakes = Fakes(this)
        val session = session(fakes)
        session.start()
        assertEquals(Branch.Pending, session.state.value.ocr)
        assertEquals(Branch.Pending, session.state.value.decision)

        fakes.ocr.complete(fixture("parking ticket"))
        assertEquals("BÃI GIỮ XE TÒA A", session.draft.values[SuggestionField.Merchant])

        advanceTimeBy(300)
        fakes.compressed.complete(File("small.jpg"))
        val request = fakes.requests.single()
        assertEquals(SUGGESTION_BUDGET_MS - 300, request.deadlineMs)
        assertNull(request.placeKey)

        fakes.decision.complete(parking)
        assertEquals("5000", session.draft.values[SuggestionField.Amount])
        assertEquals("cat-transport", session.draft.values[SuggestionField.Category])
        assertEquals("Như lần trước: Gửi xe – Tòa A", session.sourceLabel(SuggestionField.Amount))
        assertEquals("Từ hóa đơn", session.sourceLabel(SuggestionField.Merchant))
        assertFalse(session.state.value.pending)

        val payload = session.payload()
        assertEquals("77", payload.getValue("inferenceId").jsonPrimitive.content)
        assertEquals("parking_ticket", payload.getValue("imageType").jsonPrimitive.content)
        assertEquals("choice-parking-a", payload.getValue("personalChoiceId").jsonPrimitive.content)
        assertEquals("bai giu xe toa a", payload.getValue("merchantKey").jsonPrimitive.content)
        assertFalse("placeKey" in payload)
        val amount = payload.getValue("fieldProvenance").jsonObject.getValue("amountMinor").jsonObject
        assertEquals("personal_rule", amount.getValue("source").jsonPrimitive.content)
        assertEquals("accepted", amount.getValue("outcome").jsonPrimitive.content)
        assertFalse("categoryId" in session.payload(omitCategory = true).getValue("fieldProvenance").jsonObject)
    }

    @Test
    fun neverSendsThePhotoWhenDecisionIsOff() = runTest {
        val fakes = Fakes(this)
        val session = session(fakes, snapshot(features = SuggestionFeatures(suggestions = true, decision = false)))
        session.start()
        fakes.ocr.complete(fixture("coffee shop"))
        assertEquals("58000", session.draft.values[SuggestionField.Amount])
        assertEquals(Branch.Skipped, session.state.value.decision)
        assertEquals(1, fakes.calls)
        assertTrue(fakes.requests.isEmpty())
    }

    @Test
    fun runsNothingWithoutPhotoConsentOrSnapshot() = runTest {
        val off = snapshot(features = SuggestionFeatures(suggestions = false, location = true))
        listOf(off to photo, null to photo, snapshot() to null).forEach { (snapshot, photo) ->
            val fakes = Fakes(this)
            val session = session(fakes, snapshot, photo)
            session.start()
            assertEquals(0, fakes.calls)
            assertFalse(session.state.value.live)
            session.edit(SuggestionField.Amount, "12000")
            assertEquals("12000", session.draft.values[SuggestionField.Amount])
        }
    }

    @Test
    fun stopsAtTheBudgetAndIgnoresLateResults() = runTest {
        val fakes = Fakes(this)
        val session = session(fakes)
        session.start()
        fakes.compressed.complete(File("small.jpg"))
        advanceTimeBy(SUGGESTION_BUDGET_MS)
        runCurrent()
        assertFalse(session.state.value.live)
        fakes.decision.complete(parking)
        fakes.ocr.complete(fixture("coffee shop"))
        assertNull(session.draft.values[SuggestionField.Amount])
        assertFalse("inferenceId" in session.payload())
    }

    @Test
    fun skipsTheRequestWhenTooLittleTimeIsLeft() = runTest {
        val fakes = Fakes(this)
        val session = session(fakes)
        session.start()
        advanceTimeBy(SUGGESTION_BUDGET_MS - MIN_DECISION_BUDGET_MS + 1)
        val small = File.createTempFile("small", ".jpg")
        fakes.compressed.complete(small)
        assertTrue(fakes.requests.isEmpty())
        assertFalse("Ảnh nén phải được xoá", small.exists())
        assertEquals(Branch.Failed, session.state.value.decision)
    }

    @Test
    fun stoppingDiscardsEverythingAfterwards() = runTest {
        val fakes = Fakes(this)
        val session = session(fakes)
        session.start()
        val small = File.createTempFile("small", ".jpg")
        fakes.compressed.complete(small)
        session.stop()
        fakes.ocr.complete(fixture("coffee shop"))
        fakes.decision.complete(parking)
        assertFalse(small.exists())
        assertNull(session.draft.values[SuggestionField.Amount])
    }

    @Test
    fun aFailedBranchOnlyLosesItsOwnSuggestions() = runTest {
        val fakes = Fakes(this)
        val session = session(fakes)
        session.start()
        fakes.ocr.completeExceptionally(IOException("vision"))
        fakes.compressed.complete(File("small.jpg"))
        fakes.decision.completeExceptionally(IOException("network"))
        assertEquals(Branch.Failed, session.state.value.ocr)
        assertEquals(Branch.Failed, session.state.value.decision)
        assertEquals(1, fakes.requests.size)
        session.edit(SuggestionField.Amount, "30000")
        assertEquals(setOf("fieldProvenance"), session.payload().keys)
    }

    @Test
    fun unavailableInferenceIsNotReported() = runTest {
        val fakes = Fakes(this)
        val session = session(fakes)
        session.start()
        fakes.compressed.complete(File("small.jpg"))
        fakes.decision.complete(InferenceResult("77", "unavailable", "timeout"))
        assertEquals(Branch.Failed, session.state.value.decision)
        assertFalse("inferenceId" in session.payload())
    }

    @Test
    fun resultsAfterAnEditWaitForATap() = runTest {
        val fakes = Fakes(this)
        val session = session(fakes)
        session.start()
        session.edit(SuggestionField.Amount, "4000")
        fakes.compressed.complete(File("small.jpg"))
        fakes.decision.complete(parking)
        assertEquals("4000", session.draft.values[SuggestionField.Amount])
        assertNull(session.draft.values[SuggestionField.Category])
        val suggestion = session.draft.pending(SuggestionField.Category).first()
        session.apply(SuggestionField.Category, suggestion.candidateId)
        assertEquals("cat-transport", session.draft.values[SuggestionField.Category])
    }

    @Test
    fun usesThePlaceWhenAllowedButNeverWaitsLong() = runTest {
        val located = SuggestionFeatures(suggestions = true, location = true)
        val placeRule = SuggestionRule(
            "rule-place", RuleOrigin.User, Conditions(placeKey = "w3gv2c1"), Actions(categoryId = "cat-place"), 0.9,
        )
        val fast = Fakes(this)
        val session = session(fast, snapshot(listOf(placeRule), located))
        session.start()
        fast.place.complete("w3gv2c1")
        assertEquals("cat-place", session.draft.values[SuggestionField.Category])
        fast.compressed.complete(File("small.jpg"))
        assertEquals("w3gv2c1", fast.requests.single().placeKey)
        assertEquals("w3gv2c1", session.payload().getValue("placeKey").jsonPrimitive.content)

        val slow = Fakes(this)
        session(slow, snapshot(features = located)).start()
        slow.compressed.complete(File("small.jpg"))
        assertTrue(slow.requests.isEmpty())
        advanceTimeBy(PLACE_KEY_TIMEOUT_MS)
        runCurrent()
        assertNull(slow.requests.single().placeKey)
    }

    @Test
    fun typingAMerchantRunsItsRules() = runTest {
        val coffee = parkingRule.copy(
            id = "rule-coffee",
            conditions = Conditions(merchantKey = "highlands coffee"),
            actions = Actions(categoryId = "cat-drink"),
        )
        val session = session(Fakes(this), snapshot(listOf(coffee)))
        session.start()
        session.edit(SuggestionField.Merchant, "Highlands Coffee")
        assertEquals("cat-drink", session.draft.pending(SuggestionField.Category).single().value)
    }
}
