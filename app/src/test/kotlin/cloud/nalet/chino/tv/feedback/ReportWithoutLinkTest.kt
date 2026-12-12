package cloud.nalet.chino.tv.feedback

import cloud.nalet.chino.tv.data.api.AccountBearers
import cloud.nalet.chino.tv.data.api.ChinoApi
import cloud.nalet.chino.tv.data.api.FeedbackResponse
import cloud.nalet.chino.tv.data.api.RetrofitFactory
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Issue 36: the answer to POST /api/v1/feedback names the ticket's link only
 * where the server's tracker may be named to the app (16.C26); without it,
 * empty or absent, the report was filed all the same. The app takes it so:
 * a report from Settings is filed, and a crash report kept for sending is
 * sent once and let go - against a fake chino-api (the app's own client and
 * JSON, an interceptor answering in place of the network).
 */
class ReportWithoutLinkTest {
    @get:Rule val folder = TemporaryFolder()

    /** chino-api answering each report with 201 and [body]. */
    private class FakeChino(private val body: String) {
        val reports = CopyOnWriteArrayList<String>()

        val api: ChinoApi = RetrofitFactory.retrofit(
            "https://media.example.org/api/",
            RetrofitFactory.httpClient(tokenProvider = { "tok-1" }, forceRefresh = { null }, accounts = AccountBearers.None)
                .addInterceptor { chain ->
                    val request = chain.request()
                    val (status, answer) = if (request.method == "POST" && request.url.encodedPath == "/api/v1/feedback") {
                        reports += request.url.encodedPath
                        201 to body
                    } else {
                        404 to "404 page not found"
                    }
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(status)
                        .message("fake")
                        .body(answer.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
        ).create(ChinoApi::class.java)
    }

    private fun reporter(chino: FakeChino) =
        BugReporter(chino.api, staticContext = mapOf("client" to "tv"), pendingStore = FilePendingReportStore(folder.root))

    private fun fileFromSettings(body: String): FeedbackResponse = runBlocking {
        reporter(FakeChino(body)).reportManual(title = "Playback", description = "Playback (reported from TV settings)")
    }

    @Test
    fun aReportAnsweredWithoutALinkIsFiled() {
        val filed = fileFromSettings("""{"id":42,"duplicate":false}""")
        assertEquals(42L, filed.id)
        assertNull(filed.url)
    }

    @Test
    fun aReportAnsweredWithAnEmptyLinkIsFiled() {
        val filed = fileFromSettings("""{"id":42,"url":"","duplicate":true}""")
        assertEquals(42L, filed.id)
        assertEquals("", filed.url)
        assertTrue(filed.duplicate)
    }

    @Test
    fun aReportAnsweredWithANullLinkIsFiled() {
        assertNull(fileFromSettings("""{"id":42,"url":null}""").url)
    }

    @Test
    fun aReportAnsweredWithALinkKeepsIt() {
        assertEquals("https://tracker.example.org/t/42", fileFromSettings("""{"id":42,"url":"https://tracker.example.org/t/42"}""").url)
    }

    @Test
    fun aCrashReportAnsweredWithoutALinkIsSentOnceAndLetGo() = runBlocking {
        val store = FilePendingReportStore(folder.root)
        store.writeCrashSync("java.lang.IllegalStateException: boom", "f".repeat(64), mapOf("screen" to "library"))
        assertEquals(1, store.list().size)
        val chino = FakeChino("""{"id":42}""")
        BugReporter(chino.api, staticContext = emptyMap(), pendingStore = store).flushPending()
        assertEquals("sent", 1, chino.reports.size)
        assertEquals("let go once filed", 0, store.list().size)
    }
}
