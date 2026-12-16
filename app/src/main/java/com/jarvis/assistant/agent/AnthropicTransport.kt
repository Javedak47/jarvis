package com.jarvis.assistant.agent

import com.anthropic.core.RequestOptions
import com.anthropic.core.http.Headers
import com.anthropic.core.http.HttpClient
import com.anthropic.core.http.HttpRequest
import com.anthropic.core.http.HttpResponse
import com.jarvis.assistant.ai.Endpoints
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** A cancellation handle owned by exactly one HTTP request. */
internal class AnthropicRequestCall {
    private val call = AtomicReference<Call?>()

    fun attach(value: Call) {
        call.set(value)
    }

    fun cancel() {
        call.get()?.cancel()
    }

    fun clear(value: Call) {
        call.compareAndSet(value, null)
    }
}

/** SDK transport for a single session. The messages API is the only endpoint Jarvis uses. */
internal class AnthropicTransport(private val key: String, client: OkHttpClient = defaultClient) : HttpClient {
    private val http = client.newBuilder().followRedirects(false).build()
    private val cancelled = AtomicBoolean()
    private val activeCalls = ConcurrentHashMap.newKeySet<Call>()
    private val pending = ConcurrentHashMap.newKeySet<CompletableFuture<HttpResponse>>()

    override fun execute(request: HttpRequest, requestOptions: RequestOptions): HttpResponse =
        executeRequest(request, requestOptions, AtomicBoolean(), AnthropicRequestCall())

    private fun executeRequest(request: HttpRequest, requestOptions: RequestOptions, requestCancelled: AtomicBoolean, requestCall: AnthropicRequestCall): HttpResponse {
        val url = (request.baseUrl ?: ORIGIN).toHttpUrl().newBuilder()
        request.pathSegments.forEach(url::addPathSegment)
        request.queryParams.keys().forEach { name ->
            request.queryParams.values(name).forEach { url.addQueryParameter(name, it) }
        }
        val address = url.build()
        require(Endpoints.sameOrigin(address.toString(), ORIGIN)) { "Unexpected Claude endpoint." }
        val builder = Request.Builder().url(address)
        request.headers.names().forEach { name -> request.headers.values(name).forEach { builder.addHeader(name, it) } }
        builder.header("x-api-key", key)
        if (request.headers.values("anthropic-version").isEmpty()) builder.header("anthropic-version", "2023-06-01")
        val body = request.body?.let { source ->
            object : RequestBody() {
                override fun contentType() = source.contentType()?.toMediaTypeOrNull()
                override fun contentLength() = source.contentLength()
                override fun writeTo(sink: BufferedSink) = source.writeTo(sink.outputStream())
            }
        }
        val call = http.newCall(builder.method(request.method.name, body).build())
        requestCall.attach(call)
        activeCalls.add(call)
        if (cancelled.get() || requestCancelled.get()) requestCall.cancel()
        val response = try {
            call.execute()
        } catch (error: Throwable) {
            requestCall.clear(call)
            activeCalls.remove(call)
            throw error
        } finally {
            request.body?.close()
        }
        if (response.code == 401 || response.code == 403) {
            val status = response.code
            response.close()
            requestCall.clear(call)
            activeCalls.remove(call)
            val reason = if (status == 401) "invalid or revoked API key" else "access denied; check account permissions and model access"
            throw ProviderAuthenticationException("Anthropic", reason, status)
        }
        return object : HttpResponse {
            override fun statusCode() = response.code
            override fun headers() = Headers.builder().apply {
                for ((name, value) in response.headers) put(name, value)
            }.build()
            override fun body() = response.body?.byteStream() ?: throw IOException("Empty Claude response")
            override fun close() { response.close(); requestCall.clear(call); activeCalls.remove(call) }
        }
    }

    override fun executeAsync(request: HttpRequest, requestOptions: RequestOptions): CompletableFuture<HttpResponse> {
        val future = CompletableFuture<HttpResponse>()
        pending.add(future)
        val requestCancelled = AtomicBoolean()
        val requestCall = AnthropicRequestCall()
        future.whenComplete { _, _ ->
            pending.remove(future)
            if (future.isCancelled) {
                requestCancelled.set(true)
                requestCall.cancel()
            }
        }
        try {
            ASYNC_EXECUTOR.execute {
                if (future.isCancelled || cancelled.get()) {
                    future.cancel(false)
                } else {
                    try {
                        val response = executeRequest(request, requestOptions, requestCancelled, requestCall)
                        if (future.isCancelled) response.close() else future.complete(response)
                    } catch (error: Throwable) {
                        future.completeExceptionally(error)
                    }
                }
            }
        } catch (rejected: RejectedExecutionException) {
            future.completeExceptionally(IOException("Anthropic request queue is full; try again shortly.", rejected))
        }
        return future
    }

    override fun close() {
        cancelled.set(true)
        pending.toList().forEach { it.cancel(true) }
        activeCalls.toList().forEach { it.cancel() }
    }

    companion object {
        const val ORIGIN = "https://api.anthropic.com"
        private val defaultClient = OkHttpClient.Builder().readTimeout(120, TimeUnit.SECONDS).build()
        private val ASYNC_EXECUTOR = ThreadPoolExecutor(
            2, 2, 30, TimeUnit.SECONDS, ArrayBlockingQueue(8),
            { task -> Thread(task, "jarvis-anthropic").apply { isDaemon = true } },
            ThreadPoolExecutor.AbortPolicy(),
        ).apply { allowCoreThreadTimeOut(true) }
    }
}
