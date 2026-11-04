package org.schabi.newpipe.util.image

import android.net.Uri
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import java.util.Locale
import org.schabi.newpipe.extractor.ServiceList

/** Refreshes old YouTube video images without discarding other cached images. */
class YoutubeThumbnailCacheInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val uri = Uri.parse(request.data.toString())
        val host = uri.host?.lowercase(Locale.ROOT)
        val path = uri.path.orEmpty()
        val isVideoThumbnail = uri.scheme in setOf("https", "http") &&
            (host == "ytimg.com" || host?.endsWith(".ytimg.com") == true) &&
            listOf("/vi/", "/vi_webp/", "/an_webp/").any { path.startsWith(it) }
        if (!isVideoThumbnail) return chain.proceed()

        // A new namespace bypasses blurred copies saved before account thumbnails were used.
        // Keep anonymous and signed-in images apart without putting account data in cache keys.
        val session = if (ServiceList.YouTube.isSignedIn) "account" else "anonymous"
        val prefix = "youtube-thumbnails-v2:$session:"
        val updated = request.newBuilder()
            .memoryCacheKey(prefix + (request.memoryCacheKey ?: request.data.toString()))
            .diskCacheKey(prefix + (request.diskCacheKey ?: request.data.toString()))
            .build()
        return chain.withRequest(updated).proceed()
    }
}
