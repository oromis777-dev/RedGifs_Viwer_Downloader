package com.example.data.network

import com.squareup.moshi.Moshi
import okhttp3.Authenticator
import okhttp3.ConnectionPool
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Потокобезпечний менеджер тимчасового Bearer-токена RedGifs API v2.
 * Автоматично запитує GET /v2/auth/temporary та прозоро оновлює токен на HTTP 401.
 */
class RedGifsAuthManager(
    moshi: Moshi,
    connectionPool: ConnectionPool = ConnectionPool()
) {
    companion object {
        const val BASE_URL = "https://api.redgifs.com/"
        const val USER_AGENT = "RedFlow/1.0 (Android; JetpackCompose)"
        private const val AUTH_ENDPOINT = "https://api.redgifs.com/v2/auth/temporary"
    }

    private val authResponseAdapter = moshi.adapter(AuthResponseDto::class.java)

    private val authHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(connectionPool)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val lock = Any()

    @Volatile
    private var cachedToken: String? = null

    fun getValidToken(forceRefresh: Boolean = false): String? {
        if (!forceRefresh) {
            cachedToken?.let { return it }
        }
        synchronized(lock) {
            if (!forceRefresh) {
                cachedToken?.let { return it }
            }
            val fetched = fetchTemporaryTokenSync()
            if (!fetched.isNullOrBlank()) {
                cachedToken = fetched
            }
            return cachedToken
        }
    }

    private fun fetchTemporaryTokenSync(): String? {
        val request = Request.Builder()
            .url(AUTH_ENDPOINT)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        return try {
            authHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                authResponseAdapter.fromJson(body)?.token?.takeIf { it.isNotBlank() }
            }
        } catch (_: IOException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    val authInterceptor = Interceptor { chain ->
        val original = chain.request()
        val isAuthCall = original.url.encodedPath.contains("auth/temporary")
        val builder = original.newBuilder()
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")

        if (!isAuthCall) {
            val token = getValidToken(forceRefresh = false)
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
        }
        chain.proceed(builder.build())
    }

    val tokenAuthenticator = Authenticator { _: Route?, response: Response ->
        if (responseCount(response) >= 2) {
            return@Authenticator null
        }
        val currentHeader = response.request.header("Authorization")
        val freshToken = synchronized(lock) {
            val existing = cachedToken
            if (existing != null && currentHeader != "Bearer $existing") {
                existing
            } else {
                getValidToken(forceRefresh = true)
            }
        } ?: return@Authenticator null

        response.request.newBuilder()
            .header("Authorization", "Bearer $freshToken")
            .header("User-Agent", USER_AGENT)
            .build()
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
