package org.wikipedia.dataclient.okhttp

import okhttp3.Interceptor
import okhttp3.Response
import org.wikipedia.dataclient.liftwing.LiftWingModelService
import org.wikipedia.util.UriUtil
import java.io.IOException

internal class TitleEncodeInterceptor : Interceptor {
    @Throws(IOException::class)
    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url
        return if (url.pathSize > 2 && !url.toString().startsWith(LiftWingModelService.API_URL)) {
            val pathSegments = url.pathSegments
            val builder = url.newBuilder()
            for (i in pathSegments.indices) {
                builder.setEncodedPathSegment(i, UriUtil.encodeURL(pathSegments[i]))
            }
            chain.proceed(chain.request().newBuilder().url(builder.build()).build())
        } else {
            chain.proceed(chain.request())
        }
    }
}
