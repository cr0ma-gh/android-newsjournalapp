package com.newsjournal.app.data

import com.anthropic.core.RequestOptions
import com.anthropic.core.http.Headers
import com.anthropic.core.http.HttpClient
import com.anthropic.core.http.HttpRequest
import com.anthropic.core.http.HttpResponse
import android.util.Log
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.dnsoverhttps.DnsOverHttps
import okio.BufferedSink
import java.io.InputStream
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Client HTTP per l'SDK di Claude: usa il DNS del telefono e, se non riesce a risolvere
 * il nome (DNS privato, filtri, rete), ripiega su DNS-over-HTTPS (Cloudflare, poi Google).
 */
class FallbackDnsHttpClient(forceDoh: Boolean = false) : HttpClient {

    private val bootstrap = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).build()

    private val resolvers: List<Dns> = listOf(
        DnsOverHttps.Builder().client(bootstrap)
            .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1"))
            .build(),
        DnsOverHttps.Builder().client(bootstrap)
            .url("https://dns.google/dns-query".toHttpUrl())
            .bootstrapDnsHosts(InetAddress.getByName("8.8.8.8"), InetAddress.getByName("8.8.4.4"))
            .build(),
    )

    private val dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val systemError = if (forceDoh) UnknownHostException("forced") else
                try {
                    return Dns.SYSTEM.lookup(hostname).also { log("DNS sistema $hostname -> $it") }
                } catch (e: UnknownHostException) {
                    log("DNS sistema fallito per $hostname: $e"); e
                }
            for ((i, resolver) in resolvers.withIndex()) {
                try {
                    val result = resolver.lookup(hostname)
                    log("DoH #$i $hostname -> $result")
                    if (result.isNotEmpty()) return result
                } catch (e: Exception) {
                    log("DoH #$i fallito per $hostname: $e")
                    systemError.addSuppressed(e)
                }
            }
            throw systemError
        }
    }

    private val ok = OkHttpClient.Builder()
        .dns(dns)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.MINUTES)
        .writeTimeout(2, TimeUnit.MINUTES)
        .build()

    override fun execute(request: HttpRequest, requestOptions: RequestOptions): HttpResponse {
        log("${request.method.name} ${request.url()}")
        val response = try {
            ok.newCall(request.toOkHttp()).execute()
        } catch (e: Exception) {
            log("Richiesta fallita: $e"); throw e
        }
        log("Risposta HTTP ${response.code}")
        val headers = Headers.builder().apply {
            response.headers.names().forEach { name -> put(name, response.headers.values(name)) }
        }.build()
        return object : HttpResponse {
            override fun statusCode(): Int = response.code
            override fun headers(): Headers = headers
            override fun body(): InputStream = response.body!!.byteStream()
            override fun close() = response.close()
        }
    }

    override fun executeAsync(request: HttpRequest, requestOptions: RequestOptions): CompletableFuture<HttpResponse> =
        CompletableFuture.supplyAsync { execute(request, requestOptions) }

    override fun close() {
        ok.dispatcher.executorService.shutdown()
        ok.connectionPool.evictAll()
    }

    private fun HttpRequest.toOkHttp(): Request {
        val sdkBody = body().orElse(null)
        val okBody = sdkBody?.let { b ->
            object : RequestBody() {
                override fun contentType() = b.contentType()?.toMediaTypeOrNull()
                override fun contentLength() = b.contentLength()
                override fun isOneShot() = !b.repeatable()
                override fun writeTo(sink: BufferedSink) = b.writeTo(sink.outputStream())
            }
        }
        val builder = Request.Builder().url(url())
        val sdkHeaders = headers
        sdkHeaders.names().forEach { name -> sdkHeaders.values(name).forEach { v -> builder.addHeader(name, v) } }
        val method = this.method.name
        val bodyForMethod = okBody ?: if (method in setOf("POST", "PUT", "PATCH")) RequestBody.create(null, ByteArray(0)) else null
        return builder.method(method, bodyForMethod).build()
    }

    private fun log(msg: String) {
        runCatching { Log.i("NewsJournal", msg) }
    }
}
