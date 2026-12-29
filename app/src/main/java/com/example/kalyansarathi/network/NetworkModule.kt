/** Shared OkHttp clients (normal and shorter selector timeouts) and the app-wide [AiClient] instance. */
package com.example.kalyansarathi.network

import com.example.kalyansarathi.BuildConfig
import com.example.kalyansarathi.rag.SELECTOR_TIMEOUT_MS
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** Builds the shared OkHttp client used for the AI calls. */
object NetworkModule {
    private const val CONNECT_TIMEOUT_SECONDS = 15L
    private const val READ_TIMEOUT_SECONDS = 45L
    private const val CALL_TIMEOUT_SECONDS = 60L

    // No logging interceptor on purpose: request headers/bodies would expose the API key and user questions.
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    // The selector is optional (the app falls back without it), so it gives up sooner than the chat calls.
    private val selectorHttpClient = okHttpClient.newBuilder()
        .readTimeout(SELECTOR_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .callTimeout(SELECTOR_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()

    val ai: AiClient by lazy { AnthropicHttpClient(BuildConfig.ANTHROPIC_API_KEY, okHttpClient, selectorHttp = selectorHttpClient) }
}
