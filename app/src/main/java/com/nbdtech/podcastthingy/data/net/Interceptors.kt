package com.nbdtech.podcastthingy.data.net

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

// Many old feeds and episode files still use http:// URLs. They're tried over https first, and only fetched over
// plain http when that fails. URLs with their own port are sent as they are, since https wouldn't be on that port.
class HttpsFirstInterceptor : Interceptor {

    private companion object {
        const val HTTP = "http"
        const val HTTPS = "https"
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        if (url.scheme != HTTP || url.port != HttpUrl.defaultPort(HTTP)) return chain.proceed(request)
        try {
            val response = chain.proceed(request.newBuilder().url(url.newBuilder().scheme(HTTPS).build()).build())
            if (response.isSuccessful) return response
            response.close()
        } catch (e: IOException) {
            if (chain.call().isCanceled()) throw e
        }
        return chain.proceed(request)
    }
}

// Some podcast hosts refuse requests with OkHttp's default User-Agent.
class UserAgentInterceptor(private val userAgent: String) : Interceptor {

    private companion object {
        const val USER_AGENT = "User-Agent"
    }

    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().header(USER_AGENT, userAgent).build())
}
