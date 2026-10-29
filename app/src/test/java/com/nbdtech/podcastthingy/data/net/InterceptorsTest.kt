package com.nbdtech.podcastthingy.data.net

import okhttp3.Call
import okhttp3.Connection
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

class InterceptorsTest {

    /** Answers each request with [answer]; records the URLs and requests it was asked for. */
    private class FakeChain(
        private val request: Request,
        private val canceled: Boolean = false,
        private val answer: (Request) -> Int,
    ) : Interceptor.Chain {
        val requests = mutableListOf<Request>()
        val urls get() = requests.map { it.url.toString() }

        override fun request() = request

        override fun proceed(request: Request): Response {
            requests.add(request)
            val code = answer(request)
            if (code < 0) throw IOException("Connection failed")
            return Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("")
                .body("".toResponseBody())
                .build()
        }

        override fun call(): Call = object : Call by FakeCall {
            override fun isCanceled() = canceled
        }

        override fun connection(): Connection? = null
        override fun connectTimeoutMillis() = 0
        override fun withConnectTimeout(timeout: Int, unit: TimeUnit) = this
        override fun readTimeoutMillis() = 0
        override fun withReadTimeout(timeout: Int, unit: TimeUnit) = this
        override fun writeTimeoutMillis() = 0
        override fun withWriteTimeout(timeout: Int, unit: TimeUnit) = this
    }

    // Only isCanceled is used.
    private object FakeCall : Call {
        override fun request() = throw UnsupportedOperationException()
        override fun execute() = throw UnsupportedOperationException()
        override fun enqueue(responseCallback: okhttp3.Callback) = throw UnsupportedOperationException()
        override fun cancel() = throw UnsupportedOperationException()
        override fun isExecuted() = throw UnsupportedOperationException()
        override fun isCanceled() = throw UnsupportedOperationException()
        override fun timeout() = throw UnsupportedOperationException()
        override fun clone() = throw UnsupportedOperationException()
    }

    private fun request(url: String) = Request.Builder().url(url).build()

    @Test
    fun httpsRequestIsSentAsIs() {
        val chain = FakeChain(request("https://example.com/feed")) { 200 }
        val response = HttpsFirstInterceptor().intercept(chain)
        assertEquals(listOf("https://example.com/feed"), chain.urls)
        assertEquals(200, response.code)
    }

    @Test
    fun httpRequestTriesHttpsFirst() {
        val chain = FakeChain(request("http://example.com/feed?id=1")) { 200 }
        val response = HttpsFirstInterceptor().intercept(chain)
        assertEquals(listOf("https://example.com/feed?id=1"), chain.urls)
        assertEquals("https://example.com/feed?id=1", response.request.url.toString())
    }

    @Test
    fun httpRequestFallsBackToHttpWhenHttpsCantConnect() {
        val chain = FakeChain(request("http://example.com/feed")) { if (it.url.isHttps) -1 else 200 }
        val response = HttpsFirstInterceptor().intercept(chain)
        assertEquals(listOf("https://example.com/feed", "http://example.com/feed"), chain.urls)
        assertEquals("http://example.com/feed", response.request.url.toString())
    }

    @Test
    fun httpRequestFallsBackToHttpWhenHttpsFails() {
        val chain = FakeChain(request("http://example.com/feed")) { if (it.url.isHttps) 404 else 200 }
        val response = HttpsFirstInterceptor().intercept(chain)
        assertEquals(listOf("https://example.com/feed", "http://example.com/feed"), chain.urls)
        assertEquals(200, response.code)
    }

    @Test
    fun httpRequestOnAnotherPortIsSentAsIs() {
        // https wouldn't be on the same port.
        val chain = FakeChain(request("http://example.com:8080/feed")) { 200 }
        HttpsFirstInterceptor().intercept(chain)
        assertEquals(listOf("http://example.com:8080/feed"), chain.urls)
    }

    @Test
    fun canceledCallDoesNotFallBack() {
        val chain = FakeChain(request("http://example.com/feed"), canceled = true) { -1 }
        assertThrows(IOException::class.java) { HttpsFirstInterceptor().intercept(chain) }
        assertEquals(listOf("https://example.com/feed"), chain.urls)
    }

    @Test
    fun userAgentIsAdded() {
        val chain = FakeChain(request("https://example.com/feed")) { 200 }
        UserAgentInterceptor("PodcastThingy/1.0").intercept(chain)
        assertEquals("PodcastThingy/1.0", chain.requests.single().header("User-Agent"))
    }
}
