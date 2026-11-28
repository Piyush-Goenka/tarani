package com.cohelper.net

import com.cohelper.core.model.AgentStepResponse
import com.cohelper.core.model.FamilyJoinResponse
import com.cohelper.core.model.LogActionResponse
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.PairResponse
import com.cohelper.core.model.SttResponse
import com.cohelper.core.model.TtsResponse
import com.cohelper.core.model.UnderstandRequest
import com.cohelper.core.model.UnderstandResponse
import com.cohelper.core.net.BackendHealth
import com.cohelper.core.net.RecordingBackendHealth
import com.cohelper.core.ports.BackendError
import com.cohelper.fakes.fixture
import com.cohelper.fakes.fixtureText
import com.cohelper.fakes.readContract
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Rule
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** HttpBackendClient against a local MockWebServer: paths, headers, time limits and error mapping. */
class HttpBackendClientTest {

    @get:Rule
    val server = MockWebServer()

    private val anyEvent = fixture<LogEvent>("log-event.request.task-done")
    private val anyReq = fixture<UnderstandRequest>("understand.request.ride-hi")

    /** Five seconds for every call, so a broken test fails fast instead of waiting out the real limits. */
    private val fast = HttpBackendClient.Timeouts(
        sttMs = 5_000, ttsMs = 5_000, understandMs = 5_000, agentStepMs = 5_000,
        logMs = 5_000, pairMs = 5_000, familyJoinMs = 5_000, familyTokenMs = 5_000,
    )

    /** This test's own network signal, so no test reaches the app-wide NetworkHealth. */
    private val health = RecordingBackendHealth()

    private fun client(
        token: String? = "tok",
        appKey: String = "app-key",
        memberToken: String? = null,
        logTimeoutMs: Long = fast.logMs,
        timeouts: HttpBackendClient.Timeouts = fast.copy(logMs = logTimeoutMs),
        baseUrl: String = server.url("/").toString(),
        http: OkHttpClient = HttpBackendClient.defaultClient(),
        health: BackendHealth = this.health,
        clock: () -> Long = { CLOCK_NOW },
    ) = HttpBackendClient(baseUrl, appKey, { token }, { memberToken }, http, timeouts, health, clock)

    private fun json(body: String): MockResponse =
        MockResponse().setHeader("Content-Type", "application/json; charset=utf-8").setBody(body)

    /** An OkHttpClient that counts the calls OkHttp saw cancelled. */
    private fun countingCancels(cancels: AtomicInteger): OkHttpClient = OkHttpClient.Builder()
        .eventListener(object : EventListener() {
            override fun canceled(call: Call) {
                cancels.incrementAndGet()
            }
        })
        .build()

    private fun Result<*>.backendError(): BackendError =
        exceptionOrNull() as? BackendError ?: fail("expected a BackendError, got $this")

    private fun RecordedRequest.headerNames(): Set<String> = headers.names().map { it.lowercase() }.toSet()

    private fun elapsedMs(startNanos: Long): Long = (System.nanoTime() - startNanos) / 1_000_000

    // ---------------------------------------------------------------------------------------------
    // The card's tests

    @Test
    fun sendsDeviceTokenHeader() = runTest {
        server.enqueue(json(fixtureText("stt.response.hindi")))
        val reply = client(token = "tok").stt(fixture("stt.request.hindi"))
        assertEquals(fixture<SttResponse>("stt.response.hindi"), reply.getOrThrow())
        val request = server.takeRequest()
        assertEquals("tok", request.getHeader("x-device-token"))
        assertNull(request.getHeader("x-app-key"))
        assertNull(request.getHeader("x-member-token"))
    }

    @Test
    fun pairSendsAppKeyNotToken() = runTest {
        server.enqueue(json(fixtureText("pair.response.default")))
        val reply = client(token = "tok", appKey = "k").pair(fixture("pair.request.default"))
        assertEquals(fixture<PairResponse>("pair.response.default"), reply.getOrThrow())
        server.takeRequest().let {
            assertEquals("k", it.getHeader("x-app-key"))
            assertNull(it.getHeader("x-device-token"))
            assertNull(it.getHeader("x-member-token"))
        }
    }

    @Test
    fun pairWorksBeforeThePhoneHasADeviceToken() = runTest {
        server.enqueue(json(fixtureText("pair.response.default")))
        assertTrue(client(token = null, appKey = "k").pair(fixture("pair.request.default")).isSuccess)
        assertEquals("k", server.takeRequest().getHeader("x-app-key"))
    }

    @Test
    fun parsesUnderstandFixture() = runTest {
        server.enqueue(json(fixtureText("understand.response.ride-hi")))
        assertEquals(
            fixture<UnderstandResponse>("understand.response.ride-hi"),
            client().understand(fixture("understand.request.ride-hi")).getOrThrow(),
        )
    }

    @Test
    fun errorBodyMapsToBackendError() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody(fixtureText("error.response.unauthorized")))
        val error = client().log(anyEvent).backendError()
        assertEquals("unauthorized", error.code)
        assertEquals("missing or unknown x-device-token", error.message)
    }

    @Test
    fun timeoutMapsToNetwork() = runTest {
        // mockwebserver 5 applies a body delay only to a response that has a body, so each one gets
        // a body. First the headers arrive and the body stalls; then nothing arrives at all.
        server.enqueue(json(fixtureText("log-event.response.first")).setBodyDelay(30, TimeUnit.SECONDS))
        server.enqueue(json(fixtureText("log-event.response.first")).setHeadersDelay(30, TimeUnit.SECONDS))
        val cancels = AtomicInteger()
        repeat(2) {
            val started = System.nanoTime()
            val error = client(logTimeoutMs = 200, http = countingCancels(cancels)).log(anyEvent).backendError()
            assertEquals("network", error.code)
            assertTrue(elapsedMs(started) < 10_000, "the 200 ms limit ended the call, not the 30 s delay")
        }
        assertEquals(2, cancels.get(), "each timed-out HTTP call was cancelled, not left running")
    }

    @Test
    fun aHungDnsLookupStillEndsAtTheLimit() = runTest {
        // OkHttp cannot interrupt a lookup that blocks its thread, so only the client's own clock
        // keeps the promise that the parent hears the network phrase in time.
        val release = CountDownLatch(1)
        val hungDns = OkHttpClient.Builder()
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    release.await(30, TimeUnit.SECONDS)
                    throw UnknownHostException("released")
                }
            })
            .build()
        try {
            val started = System.nanoTime()
            val error = client(logTimeoutMs = 300, http = hungDns).log(anyEvent).backendError()
            assertEquals("network", error.code)
            assertTrue(elapsedMs(started) < 10_000, "ended by the 300 ms limit, not by the lookup")
        } finally {
            release.countDown()
        }
    }

    @Test
    fun aSlowAnswerWithinTheLimitIsNotCutShort() = runTest {
        // agent-step may take longer than OkHttp's default 10 s read timeout; the per-call limit
        // (18 s there) decides, so a client's shorter read timeout must not end the call first.
        server.enqueue(json(fixtureText("understand.response.ride-hi")).setHeadersDelay(600, TimeUnit.MILLISECONDS))
        val impatient = OkHttpClient.Builder().readTimeout(100, TimeUnit.MILLISECONDS).build()
        assertEquals(
            fixture<UnderstandResponse>("understand.response.ride-hi"),
            client(http = impatient).understand(anyReq).getOrThrow(),
        )
    }

    @Test
    fun missingTokenFailsFast() = runTest {
        assertEquals("unauthorized", client(token = null).understand(anyReq).backendError().code)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun everyDeviceCallNeedsTheDeviceToken() = runTest {
        for (token in listOf(null, "", "   ")) {
            val unpaired = client(token = token)
            val results = listOf(
                unpaired.stt(fixture("stt.request.hindi")),
                unpaired.tts(fixture("tts.request.tamil")),
                unpaired.understand(anyReq),
                unpaired.agentStep(fixture("agent-step.request.uber-confirm")),
                unpaired.log(anyEvent),
            )
            for (result in results) {
                val error = result.backendError()
                assertEquals("unauthorized", error.code)
                assertEquals("not paired", error.message)
            }
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun postsToTheRightPaths() = runTest {
        val calls = listOf(
            "stt" to "stt.request.hindi",
            "tts" to "tts.request.tamil",
            "understand" to "understand.request.ride-hi",
            "agent-step" to "agent-step.request.uber-confirm",
            "log-action" to "log-event.request.task-done",
            "pair" to "pair.request.default",
            "family-join" to "family-join.request.default",
            "family-token" to "family-token.request.default",
        )
        listOf(
            "stt.response.hindi", "tts.response.tamil", "understand.response.ride-hi", "agent-step.response.uber-confirm",
            "log-event.response.first", "pair.response.default", "family-join.response.default", "family-token.response.ok",
        ).forEach { server.enqueue(json(fixtureText(it))) }

        val c = client(token = "tok", memberToken = "m1")
        assertEquals(fixture<SttResponse>("stt.response.hindi"), c.stt(fixture("stt.request.hindi")).getOrThrow())
        assertEquals(fixture<TtsResponse>("tts.response.tamil"), c.tts(fixture("tts.request.tamil")).getOrThrow())
        assertEquals(fixture<UnderstandResponse>("understand.response.ride-hi"), c.understand(anyReq).getOrThrow())
        assertEquals(
            fixture<AgentStepResponse>("agent-step.response.uber-confirm"),
            c.agentStep(fixture("agent-step.request.uber-confirm")).getOrThrow(),
        )
        assertEquals(fixture<LogActionResponse>("log-event.response.first"), c.log(anyEvent).getOrThrow())
        assertEquals(fixture<PairResponse>("pair.response.default"), c.pair(fixture("pair.request.default")).getOrThrow())
        assertEquals(
            fixture<FamilyJoinResponse>("family-join.response.default"),
            c.familyJoin(fixture("family-join.request.default")).getOrThrow(),
        )
        assertEquals(Unit, c.familyToken(fixture("family-token.request.default")).getOrThrow())

        for ((function, requestFixture) in calls) {
            val request = server.takeRequest()
            assertEquals("POST", request.method, function)
            assertEquals("/$function", request.path)
            assertEquals("application/json", request.getHeader("Content-Type"), function)
            // The body is the request exactly as the contract writes it.
            assertEquals(
                Json.parseToJsonElement(fixtureText(requestFixture)),
                Json.parseToJsonElement(request.body.readUtf8()),
                function,
            )
        }
    }

    @Test
    fun keepsTheFunctionsPathOfTheBaseUrl() = runTest {
        // BACKEND_BASE_URL is "<SUPABASE_URL>/functions/v1", with or without a trailing slash.
        for (base in listOf("/functions/v1", "/functions/v1/")) {
            server.enqueue(json(fixtureText("understand.response.ride-hi")))
            client(baseUrl = server.url(base).toString()).understand(anyReq).getOrThrow()
            assertEquals("/functions/v1/understand", server.takeRequest().path)
        }
    }

    @Test
    fun familyJoinSendsAppKey() = runTest {
        server.enqueue(json(fixtureText("family-join.response.default")))
        server.enqueue(json(fixtureText("family-join.response.default")))
        val reply = client(token = "tok", appKey = "k", memberToken = "m1").familyJoin(fixture("family-join.request.default"))
        assertEquals(fixture<FamilyJoinResponse>("family-join.response.default"), reply.getOrThrow())
        server.takeRequest().let {
            assertEquals("k", it.getHeader("x-app-key"))
            assertNull(it.getHeader("x-device-token"))
            assertNull(it.getHeader("x-member-token"))
        }
        // A family phone is never paired, so it joins without a device token.
        assertTrue(client(token = null, appKey = "k").familyJoin(fixture("family-join.request.default")).isSuccess)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun familyTokenSendsMemberToken() = runTest {
        server.enqueue(json(fixtureText("family-token.response.ok")))
        server.enqueue(json(fixtureText("family-token.response.ok")))
        assertTrue(client(token = "tok", memberToken = "m1").familyToken(fixture("family-token.request.default")).isSuccess)
        server.takeRequest().let {
            assertEquals("m1", it.getHeader("x-member-token"))
            assertNull(it.getHeader("x-device-token"))
            assertNull(it.getHeader("x-app-key"))
        }
        // A family phone has a member token and no device token.
        assertTrue(client(token = null, memberToken = "m1").familyToken(fixture("family-token.request.default")).isSuccess)
        assertEquals("m1", server.takeRequest().getHeader("x-member-token"))

        for (memberToken in listOf(null, "")) {
            val error = client(memberToken = memberToken).familyToken(fixture("family-token.request.default")).backendError()
            assertEquals("unauthorized", error.code)
            assertEquals("not joined", error.message)
        }
        assertEquals(2, server.requestCount)
    }

    // ---------------------------------------------------------------------------------------------
    // Error mapping beyond the card's examples

    @Test
    fun otherErrorBodiesMapToInternalWithTheStatus() = runTest {
        // A gateway page, the Supabase gateway's own error shape (function not deployed), an
        // ErrorBody whose code is not a contract code, and an empty body.
        server.enqueue(MockResponse().setResponseCode(502).setBody("<html>Bad gateway</html>"))
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"code":"NOT_FOUND","message":"Requested function was not found"}"""))
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":{"code":"network","message":"not a contract code"}}"""))
        server.enqueue(MockResponse().setResponseCode(503))
        for (status in listOf(502, 404, 500, 503)) {
            val error = client().understand(anyReq).backendError()
            assertEquals("internal", error.code)
            assertEquals("HTTP $status", error.message)
        }
    }

    @Test
    fun everyContractErrorCodeComesThrough() = runTest {
        val schema = Json.parseToJsonElement(readContract("schemas/error.schema.json")).jsonObject
        val codes = schema["\$defs"]!!.jsonObject["response"]!!.jsonObject["properties"]!!.jsonObject["error"]!!
            .jsonObject["properties"]!!.jsonObject["code"]!!.jsonObject["enum"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(codes.toSet(), CONTRACT_ERROR_CODES)
        for (code in codes) {
            server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"code":"$code","message":"m-$code"}}"""))
            val error = client().understand(anyReq).backendError()
            assertEquals(code, error.code)
            assertEquals("m-$code", error.message)
        }
    }

    @Test
    fun undecodableAnswerMapsToBadResponse() = runTest {
        server.enqueue(json("""{"intent":"ride"}"""))
        server.enqueue(json("not json"))
        server.enqueue(MockResponse().setResponseCode(200))
        server.enqueue(json(fixtureText("understand.response.ride-hi").replace("\"ride\"", "\"fly\"")))
        repeat(4) {
            assertEquals("bad_response", client().understand(anyReq).backendError().code)
        }
    }

    @Test
    fun droppedConnectionMapsToNetwork() = runTest {
        // Enough drops for OkHttp's own reconnect attempt too: the call still ends as network.
        repeat(3) { server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START)) }
        assertEquals("network", client().understand(anyReq).backendError().code)
    }

    @Test
    fun unreachableServerMapsToNetwork() = runTest {
        val base = server.url("/").toString()
        server.shutdown()
        assertEquals("network", client(baseUrl = base).log(anyEvent).backendError().code)
    }

    @Test
    fun redirectsAreNotFollowed() = runTest {
        // A token header must never travel to another address.
        server.enqueue(MockResponse().setResponseCode(307).setHeader("Location", server.url("/elsewhere").toString()))
        val error = client().understand(anyReq).backendError()
        assertEquals("internal", error.code)
        assertEquals("HTTP 307", error.message)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun aTokenThatCannotBeAHeaderFailsWithoutARequest() = runTest {
        val error = client(token = "s3cret\nInjected: 1").understand(anyReq).backendError()
        assertEquals("unauthorized", error.code)
        assertTrue("s3cret" !in error.message.orEmpty(), "the token is never echoed in the message")
        assertEquals(0, server.requestCount)
    }

    @Test
    fun sendsOnlyTheHeadersItNeeds() = runTest {
        server.enqueue(json(fixtureText("understand.response.ride-hi")))
        client(token = "tok", appKey = "k", memberToken = "m1").understand(anyReq).getOrThrow()
        val names = server.takeRequest().headerNames()
        assertTrue("x-device-token" in names)
        assertTrue("x-app-key" !in names && "x-member-token" !in names && "authorization" !in names, names.toString())
    }

    // ---------------------------------------------------------------------------------------------
    // Cancellation, time limits and construction

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun cancellingTheCallerEndsTheCallAtOnce() = runTest {
        // "Ruko" cancels the task's coroutine; the HTTP call must stop with it.
        server.enqueue(json(fixtureText("understand.response.ride-hi")).setHeadersDelay(30, TimeUnit.SECONDS))
        val cancels = AtomicInteger()
        val c = client(timeouts = HttpBackendClient.Timeouts(), http = countingCancels(cancels))
        val job = launch { c.understand(anyReq) }
        runCurrent()
        assertNotNull(server.takeRequest(5, TimeUnit.SECONDS), "the request reached the server")
        val started = System.nanoTime()
        job.cancel()
        job.join()
        assertTrue(elapsedMs(started) < 5_000, "cancelled at once, not after the 15 s limit")
        assertEquals(1, cancels.get(), "the HTTP call itself was cancelled")
    }

    @Test
    fun defaultTimeoutsAreTheCards() {
        // CH-25's limits, with stt and agent-step shortened by CH-27 so that a stall plus the phone's
        // own voice stays within the 20 s in which the parent must hear the network phrase (Review Focus 3).
        val t = HttpBackendClient.Timeouts()
        assertEquals(
            listOf(13_000L, 15_000L, 15_000L, 18_000L, 10_000L, 15_000L, 15_000L, 10_000L),
            listOf(t.sttMs, t.ttsMs, t.understandMs, t.agentStepMs, t.logMs, t.pairMs, t.familyJoinMs, t.familyTokenMs),
        )
        assertFailsWith<IllegalArgumentException> { HttpBackendClient.Timeouts(logMs = 0) }
    }

    @Test
    fun rejectsABaseUrlThatIsNotHttp() {
        for (bad in listOf("", "   ", "not a url", "ftp://example.com/functions/v1")) {
            assertFailsWith<IllegalArgumentException>(bad) { HttpBackendClient(bad, "k", { "tok" }) }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // CH-27: the shared network signal and the 20 s budget (plan > Review Focus 3)

    @Test
    fun networkFailureIsRecorded() = runTest {
        // The server takes the request and never answers, like a stalled mobile network.
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val started = System.nanoTime()
        val error = client(timeouts = fast.copy(sttMs = 300), clock = { elapsedMs(started) })
            .stt(fixture("stt.request.hindi")).backendError()
        assertEquals("network", error.code)
        val failedAt = health.failures.single()
        assertTrue(failedAt >= 300, "stamped when the call ended ($failedAt ms in), not when it started")
        assertTrue(health.successes.isEmpty())
    }

    @Test
    fun successRecordsSuccess() = runTest {
        server.enqueue(json(fixtureText("stt.response.hindi")))
        client().stt(fixture("stt.request.hindi")).getOrThrow()
        assertEquals(listOf(CLOCK_NOW), health.successes)
        assertTrue(health.failures.isEmpty())
    }

    @Test
    fun defaultTimeoutsFitTheTwentySecondBudget() {
        // A stalled call ends at its limit, and the phone's own voice then speaks the network phrase at
        // once (CloudSpeechOutput skips /tts after a network failure), so the parent hears it within 20 s.
        val t = HttpBackendClient.Timeouts()
        assertTrue(t.sttMs <= 13_000, "stt ${t.sttMs} ms")
        assertTrue(t.agentStepMs <= 18_000, "agent-step ${t.agentStepMs} ms")
        assertEquals(15_000, t.understandMs)
    }

    @Test
    fun onlyNetworkFailuresAndTwoHundredsAreRecorded() = runTest {
        // An error answer, or a call that never left the phone, says nothing about the network...
        server.enqueue(MockResponse().setResponseCode(401).setBody(fixtureText("error.response.unauthorized")))
        server.enqueue(MockResponse().setResponseCode(502).setBody("<html>Bad gateway</html>"))
        assertEquals("unauthorized", client().log(anyEvent).backendError().code)
        assertEquals("internal", client().understand(anyReq).backendError().code)
        assertEquals("unauthorized", client(token = null).understand(anyReq).backendError().code)
        assertTrue(health.failures.isEmpty() && health.successes.isEmpty(), "nothing recorded yet")
        // ... a 2xx shows the network works, even when its body does not decode ...
        server.enqueue(json("not json"))
        assertEquals("bad_response", client().understand(anyReq).backendError().code)
        assertEquals(listOf(CLOCK_NOW), health.successes)
        // ... and a dropped connection is a network failure.
        repeat(3) { server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START)) }
        assertEquals("network", client().understand(anyReq).backendError().code)
        assertEquals(listOf(CLOCK_NOW), health.failures)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun cancellingIsNotANetworkFailure() = runTest {
        // "Ruko" cancels the task and its call; that says nothing about the network.
        server.enqueue(json(fixtureText("understand.response.ride-hi")).setHeadersDelay(30, TimeUnit.SECONDS))
        val job = launch { client().understand(anyReq) }
        runCurrent()
        assertNotNull(server.takeRequest(5, TimeUnit.SECONDS), "the request reached the server")
        job.cancel()
        job.join()
        assertTrue(health.failures.isEmpty() && health.successes.isEmpty())
    }
}

/** What the injected clock says in tests that do not move it. */
private const val CLOCK_NOW = 1_764_300_000_000L
