/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.innertube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * The way out to the internet that every part of the app shares: the proxy, if one is set, and
 * how names such as music.youtube.com are turned into addresses.
 *
 * With Secure DNS on, names are asked of Cloudflare or Google over HTTPS instead of the
 * network's own name server, which on some networks hides or redirects YouTube. The servers are
 * reached by their fixed numbers, so a name server that blocks things cannot block the way
 * round it either.
 */
object NetworkRoute {
    enum class SecureDns(internal val endpoint: String?) {
        OFF(null),
        CLOUDFLARE("https://1.1.1.1/dns-query"),
        GOOGLE("https://8.8.8.8/resolve"),
    }

    @Volatile
    var secureDns: SecureDns = SecureDns.OFF
        set(value) {
            field = value
            answers.clear()
        }

    /** Reads [secureDns] on every lookup, so a change applies to clients already built. */
    val dns: Dns = Dns { host -> lookup(host) }

    private class Answer(val addresses: List<InetAddress>, val until: Long)

    private val answers = ConcurrentHashMap<String, Answer>()

    private val asker by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .proxy(java.net.Proxy.NO_PROXY)
            .build()
    }

    private val json = Json { ignoreUnknownKeys = true }

    private fun lookup(host: String): List<InetAddress> {
        val endpoint = secureDns.endpoint ?: return Dns.SYSTEM.lookup(host)
        // Numbers need no asking, and the servers themselves are reached by number.
        if (host.firstOrNull()?.isDigit() == true || host.contains(':')) return Dns.SYSTEM.lookup(host)
        answers[host]?.takeIf { it.until > System.currentTimeMillis() }?.let { return it.addresses }
        val found = runCatching { ask(endpoint, host, 1) + ask(endpoint, host, 28) }.getOrDefault(emptyList())
        if (found.isEmpty()) {
            // A Secure DNS server that cannot be reached must not leave the app with no way out.
            return Dns.SYSTEM.lookup(host)
        }
        answers[host] = Answer(found, System.currentTimeMillis() + ANSWER_KEPT_MS)
        return found
    }

    private fun ask(endpoint: String, host: String, type: Int): List<InetAddress> {
        val url = endpoint.toHttpUrl().newBuilder()
            .addQueryParameter("name", host)
            .addQueryParameter("type", type.toString())
            .build()
        val request = Request.Builder().url(url).header("Accept", "application/dns-json").build()
        asker.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = json.parseToJsonElement(response.body.string()).jsonObject
            val records = body["Answer"]?.jsonArray ?: return emptyList()
            return records.mapNotNull { record ->
                val fields = record.jsonObject
                if (fields["type"]?.jsonPrimitive?.int != type) return@mapNotNull null
                val data = fields["data"]?.jsonPrimitive?.content ?: return@mapNotNull null
                runCatching { InetAddress.getByName(data) }.getOrNull()
                    ?.let { InetAddress.getByAddress(host, it.address) }
            }
        }
    }

    /** Gives [builder] the shared way out: the proxy, its sign-in and the name lookup. */
    fun applyTo(builder: OkHttpClient.Builder): OkHttpClient.Builder = builder.apply {
        YouTube.proxy?.let { proxy(it) }
        YouTube.proxyAuth?.let { auth ->
            proxyAuthenticator { _, response ->
                response.request.newBuilder().header("Proxy-Authorization", auth).build()
            }
        }
        dns(this@NetworkRoute.dns)
    }

    private const val ANSWER_KEPT_MS = 5 * 60_000L
}
