package com.cohelper.family

import com.cohelper.core.model.FamilyFeedResponse
import com.cohelper.core.model.FamilyJoinResponse
import com.cohelper.core.ports.BackendError
import com.cohelper.fakes.fixture
import com.cohelper.fakes.fixtureText
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FamilyFeedClientTest {

    private val server = MockWebServer()

    // No silent retry, so a dropped connection is reported instead of taking the next queued reply.
    private val http = OkHttpClient.Builder()
        .retryOnConnectionFailure(false)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    @BeforeTest
    fun start() = server.start()

    @AfterTest
    fun stop() = server.shutdown()

    private fun client(base: String = server.url("/").toString()) = FamilyFeedClient(base, http)

    private fun codeOf(result: Result<FamilyFeedResponse>) = (result.exceptionOrNull() as BackendError).code

    @Test
    fun feedClientCallsFamilyFeed() = runTest {
        server.enqueue(MockResponse().setBody(fixtureText("family-feed.response.demo")))
        val feed = client().fetch("abc", 0).getOrThrow()
        assertEquals(13, feed.events.size)
        assertEquals(fixture<FamilyFeedResponse>("family-feed.response.demo"), feed)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/family-feed?key=abc&after_seq=0", request.path)

        server.enqueue(MockResponse().setResponseCode(401).setBody(fixtureText("error.response.unauthorized")))
        assertEquals(BackendError.UNAUTHORIZED, codeOf(client().fetch("abc", 13)))

        // A dropped connection: the server has gone away. (OkHttp 5's legacy MockWebServer bridge does not
        // drop the socket for SocketPolicy.DISCONNECT_AT_START, so the test closes the server itself.)
        val gone = MockWebServer().apply { start() }
        val goneUrl = gone.url("/").toString()
        gone.shutdown()
        assertEquals(BackendError.NETWORK, codeOf(client(goneUrl).fetch("abc", 13)))
    }

    @Test
    fun aServerThatNeverAnswersTimesOutAsNetwork() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val impatient = http.newBuilder().callTimeout(1, TimeUnit.SECONDS).build()
        assertEquals(BackendError.NETWORK, codeOf(FamilyFeedClient(server.url("/").toString(), impatient).fetch("abc", 0)))
    }

    @Test
    fun encodesTheKeyAndJoinsTheBaseUrl() = runTest {
        server.enqueue(MockResponse().setBody(fixtureText("family-feed.response.demo")))
        client(server.url("/functions/v1/").toString()).fetch("a b/c+d", 7).getOrThrow()
        val url = server.takeRequest().requestUrl!!
        assertEquals("/functions/v1/family-feed", url.encodedPath)
        assertEquals("a b/c+d", url.queryParameter("key"))
        assertEquals("7", url.queryParameter("after_seq"))
    }

    @Test
    fun otherFailuresMapToTheBackendClientCodes() = runTest {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":{"code":"not_found","message":"unknown view key"}}"""))
        assertEquals(BackendError.NOT_FOUND, codeOf(client().fetch("abc", 0)))
        server.enqueue(MockResponse().setResponseCode(502).setBody("<html>bad gateway</html>"))
        assertEquals("internal", codeOf(client().fetch("abc", 0)))
        server.enqueue(MockResponse().setBody("""{"nope":1}"""))
        assertEquals(BackendError.BAD_RESPONSE, codeOf(client().fetch("abc", 0)))
        assertEquals(BackendError.NOT_CONFIGURED, codeOf(client(base = "").fetch("abc", 0)))
    }

    @Test
    fun viewKeyFromDashboardUrl() {
        assertEquals("abc", ViewKey.fromDashboardUrl("https://dash.example.com/?key=abc"))
        assertNull(ViewKey.fromDashboardUrl("https://dash.example.com/"))
        assertNull(ViewKey.fromDashboardUrl(null))
    }

    @Test
    fun viewKeyFromJoinedAndRelativeUrls() {
        val joined = fixture<FamilyJoinResponse>("family-join.response.default")
        assertEquals("example-view-key-00000", ViewKey.fromDashboardUrl(joined.dashboard_url))
        // The backend's link when DASHBOARD_BASE_URL is not set: relative, but it still carries the key.
        assertEquals("abc", ViewKey.fromDashboardUrl("/?key=abc"))
        assertEquals("a/b c", ViewKey.fromDashboardUrl("https://x.example/?v=1&key=a%2Fb%20c#top"))
        assertNull(ViewKey.fromDashboardUrl("https://x.example/?key="))
        assertNull(ViewKey.fromDashboardUrl("https://x.example/?monkey=abc"))
        assertNull(ViewKey.fromDashboardUrl("https://x.example/?key=%zz"))
    }
}
