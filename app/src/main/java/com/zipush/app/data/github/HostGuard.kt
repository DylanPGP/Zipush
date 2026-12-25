package com.zipush.app.data.github

import com.zipush.app.core.HostPolicy
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class HostGuard : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        if (!req.isHttps) throw IOException("Blocked non-HTTPS request")
        if (!HostPolicy.mayConnect(req.url.host)) throw IOException("Blocked request to an unexpected host")
        val safe = if (req.header("Authorization") != null && !HostPolicy.mayReceiveToken(req.url.host)) {
            req.newBuilder().removeHeader("Authorization").build()
        } else req
        return chain.proceed(safe)
    }
}
