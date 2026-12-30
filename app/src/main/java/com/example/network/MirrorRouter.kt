package com.example.network

import com.example.network.adapters.TrackSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Staggered Multi-API Router with per-host health metrics, exponential 429 cooldowns
 * (honoring `Retry-After`), 450ms hedge delay strictly across HEALTHY mirrors,
 * bounded request concurrency, and race-free in-flight request coalescing.
 */
class MirrorRouter(
    private val defaultClient: OkHttpClient,
    private val fastClient: OkHttpClient,
    private val json: Json,
    val primarySaavnBase: String = "https://saavnx.vercel.app/api",
    val fallbackSaavnBase: String = "https://saavn.sumit.co/api"
) {
    data class HostHealth(
        var lastFailureTime: Long = 0L,
        var cooldownUntil: Long = 0L,
        var avgLatencyMs: Long = 0L,
        var successCount: Int = 0,
        var failureCount: Int = 0,
        var consecutive429s: Int = 0
    )

    data class RoutedJsonResponse(
        val root: JsonObject,
        val baseUrl: String,
        val source: TrackSource
    )

    private val routerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val healthTable = ConcurrentHashMap<String, HostHealth>()
    private val inFlightJson = ConcurrentHashMap<String, Deferred<RoutedJsonResponse?>>()
    // Limit simultaneous outbound router calls to avoid saturating OkHttp / emulator CPU
    private val concurrencyGate = Semaphore(permits = 6)

    @Volatile
    private var customPrimaryBase: String? = null

    @Volatile
    var activeMirror: String = primarySaavnBase
        private set

    fun setCustomPrimaryHost(rawBaseUrl: String?) {
        val cleaned = rawBaseUrl?.trim()?.trimEnd('/')?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        customPrimaryBase = cleaned?.let { if (it.endsWith("/api")) it else "$it/api" }
        updateActiveMirror()
    }

    fun saavnHostPool(): List<Pair<String, String>> {
        val custom = customPrimaryBase
        val list = mutableListOf<Pair<String, String>>()
        if (!custom.isNullOrBlank()) {
            list.add("Custom Saavn Instance" to custom)
        }
        if (primarySaavnBase != custom) {
            list.add("Primary Saavn (saavnx.vercel.app)" to primarySaavnBase)
        }
        if (fallbackSaavnBase != custom && fallbackSaavnBase != primarySaavnBase) {
            list.add("Backup Mirror (saavn.sumit.co)" to fallbackSaavnBase)
        }
        return list
    }

    fun sourceForHost(baseUrl: String): TrackSource {
        val custom = customPrimaryBase
        return if (baseUrl == custom || baseUrl == primarySaavnBase) {
            TrackSource.JIOSAAVN_PRIMARY
        } else {
            TrackSource.JIOSAAVN_MIRROR
        }
    }

    fun isInCooldown(baseUrl: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val st = healthTable[baseUrl] ?: return false
        return st.cooldownUntil > nowMs
    }

    fun recordSuccess(baseUrl: String, latencyMs: Long) {
        val st = healthTable.getOrPut(baseUrl) { HostHealth() }
        synchronized(st) {
            st.successCount++
            st.consecutive429s = 0
            st.cooldownUntil = 0L
            st.avgLatencyMs = if (st.avgLatencyMs == 0L) latencyMs else ((st.avgLatencyMs * 2L + latencyMs) / 3L)
        }
        updateActiveMirror()
    }

    fun recordRateLimit429(baseUrl: String, retryAfterHeader: String?, latencyMs: Long) {
        val now = System.currentTimeMillis()
        val st = healthTable.getOrPut(baseUrl) { HostHealth() }
        synchronized(st) {
            st.failureCount++
            st.lastFailureTime = now
            st.consecutive429s++
            st.avgLatencyMs = if (st.avgLatencyMs == 0L) latencyMs else ((st.avgLatencyMs * 2L + latencyMs) / 3L)
            val expCooldownMs = when (st.consecutive429s) {
                1 -> 30_000L       // 30s
                2 -> 120_000L      // 2m
                else -> 300_000L   // 5m
            }
            val retryAfterMs = retryAfterHeader?.trim()?.toLongOrNull()?.let { (it * 1000L).coerceIn(5_000L, 600_000L) }
            st.cooldownUntil = now + maxOf(expCooldownMs, retryAfterMs ?: 0L)
        }
        updateActiveMirror()
    }

    fun recordFailure(baseUrl: String, latencyMs: Long, applyCooldown: Boolean = true) {
        val now = System.currentTimeMillis()
        val st = healthTable.getOrPut(baseUrl) { HostHealth() }
        synchronized(st) {
            st.failureCount++
            st.lastFailureTime = now
            if (latencyMs > 0L) {
                st.avgLatencyMs = if (st.avgLatencyMs == 0L) latencyMs else ((st.avgLatencyMs * 2L + latencyMs) / 3L)
            }
            if (applyCooldown) {
                st.cooldownUntil = maxOf(st.cooldownUntil, now + SERVER_FAILURE_COOLDOWN_MS)
            }
        }
        updateActiveMirror()
    }

    private fun updateActiveMirror() {
        orderedHealthyOrRecoveryHosts().firstOrNull()?.let { activeMirror = it }
    }

    /**
     * Strictly returns healthy (non-cooling) hosts ordered by priority + avg latency.
     * Hosts currently on 429/5xx cooldown are NEVER hammered while another healthy host exists;
     * only if ALL hosts are cooling do we return the single host expiring soonest for recovery.
     */
    fun orderedHealthyOrRecoveryHosts(): List<String> {
        val now = System.currentTimeMillis()
        val all = saavnHostPool().map { it.second }
        val (healthy, cooling) = all.partition { url ->
            val st = healthTable[url]
            st == null || st.cooldownUntil <= now
        }
        if (healthy.isNotEmpty()) {
            return healthy
                .map { url ->
                    val priority = if (!customPrimaryBase.isNullOrBlank() && url == customPrimaryBase) 0 else 1
                    val st = healthTable[url]
                    val latency = when {
                        st == null || st.successCount == 0 -> if (url == primarySaavnBase) 200L else 500L
                        else -> st.avgLatencyMs
                    }
                    Triple(url, priority, latency)
                }
                .sortedWith(compareBy<Triple<String, Int, Long>> { it.second }.thenBy { it.third })
                .map { it.first }
        }
        // All hosts are cooling: probe only the soonest-expiring host to recover cleanly
        val nextRecovery = cooling.minByOrNull { healthTable[it]?.cooldownUntil ?: Long.MAX_VALUE }
        return listOfNotNull(nextRecovery)
    }

    fun getHealthStatuses(extraHosts: List<Pair<String, String>> = emptyList()): List<MirrorHealthStatus> {
        val now = System.currentTimeMillis()
        val all = saavnHostPool() + extraHosts
        return all.map { (name, url) ->
            val st = healthTable[url] ?: HostHealth()
            val inCooldown = st.cooldownUntil > now
            MirrorHealthStatus(
                name = if (url == activeMirror) "$name ★" else name,
                baseUrl = url,
                isHealthy = !inCooldown && (st.successCount > 0 || st.failureCount == 0),
                inCooldown = inCooldown,
                successCount = st.successCount,
                failureCount = st.failureCount,
                lastLatencyMs = st.avgLatencyMs
            )
        }
    }

    /**
     * Executes a staggered failover GET across healthy Saavn mirrors with race-free coalescing:
     * 1) Calls the highest-ranked healthy host immediately.
     * 2) Only hedges to a backup HEALTHY host if the first fails or exceeds `450ms`.
     * 3) Strictly skips hosts in 429/5xx cooldown while a healthy host is available.
     * 4) Cancels slower calls immediately once a valid JSON response returns.
     */
    suspend fun fetchStaggeredJson(
        pathAndQuery: String,
        bypassCacheUrl: Boolean = false,
        useFastClient: Boolean = false
    ): RoutedJsonResponse? {
        val coalesceKey = "${if (useFastClient) "fast" else "std"}:${if (bypassCacheUrl) "nc" else "c"}:$pathAndQuery"

        while (true) {
            val existing = inFlightJson[coalesceKey]
            if (existing != null) {
                if (existing.isActive) {
                    return existing.await()
                }
                inFlightJson.remove(coalesceKey, existing)
            }

            val created = routerScope.async {
                concurrencyGate.withPermit {
                    executeStaggeredAcrossHosts(
                        hosts = orderedHealthyOrRecoveryHosts(),
                        pathAndQuery = pathAndQuery,
                        bypassCacheUrl = bypassCacheUrl,
                        client = if (useFastClient) fastClient else defaultClient
                    )
                }
            }
            val raced = inFlightJson.putIfAbsent(coalesceKey, created)
            if (raced == null) {
                created.invokeOnCompletion {
                    inFlightJson.remove(coalesceKey, created)
                }
                return created.await()
            } else {
                created.cancel()
                if (raced.isActive) {
                    return raced.await()
                }
                inFlightJson.remove(coalesceKey, raced)
            }
        }
    }

    private suspend fun executeStaggeredAcrossHosts(
        hosts: List<String>,
        pathAndQuery: String,
        bypassCacheUrl: Boolean,
        client: OkHttpClient
    ): RoutedJsonResponse? = coroutineScope {
        if (hosts.isEmpty()) return@coroutineScope null
        val activeCalls = ConcurrentHashMap.newKeySet<Call>()
        val activeDeferreds = mutableListOf<Deferred<RoutedJsonResponse?>>()

        try {
            val firstHost = hosts.first()
            val firstDeferred = async {
                executeSingleCall(client, firstHost, pathAndQuery, bypassCacheUrl, activeCalls)
            }
            activeDeferreds.add(firstDeferred)

            // Wait up to 450ms for the highest-ranked healthy host before hedging to a healthy backup
            val quickResult = withTimeoutOrNull(STAGGER_DELAY_MS) {
                firstDeferred.await()
            }
            if (quickResult != null) {
                return@coroutineScope quickResult
            }

            val remainingHosts = hosts.drop(1)
            if (remainingHosts.isEmpty()) {
                return@coroutineScope firstDeferred.await()
            }

            for (backupHost in remainingHosts) {
                val backupDeferred = async {
                    executeSingleCall(client, backupHost, pathAndQuery, bypassCacheUrl, activeCalls)
                }
                activeDeferreds.add(backupDeferred)
                val candidate = if (activeDeferreds.size == 2 && !firstDeferred.isCompleted) {
                    select<RoutedJsonResponse?> {
                        firstDeferred.onAwait { res ->
                            if (res != null) res else backupDeferred.await()
                        }
                        backupDeferred.onAwait { res ->
                            if (res != null) res else firstDeferred.await()
                        }
                    }
                } else {
                    backupDeferred.await()
                }
                if (candidate != null) {
                    return@coroutineScope candidate
                }
            }
            null
        } finally {
            activeDeferreds.forEach { it.cancel() }
            activeCalls.forEach { it.cancel() }
        }
    }

    private suspend fun executeSingleCall(
        client: OkHttpClient,
        baseUrl: String,
        pathAndQuery: String,
        bypassCacheUrl: Boolean,
        activeCalls: MutableSet<Call>
    ): RoutedJsonResponse? = suspendCancellableCoroutine { cont ->
        val startMs = System.currentTimeMillis()
        val reqBuilder = Request.Builder()
            .url("$baseUrl$pathAndQuery")
            .header("User-Agent", "Auralis/1.0 (Android)")
        if (bypassCacheUrl) {
            reqBuilder.header("Cache-Control", "no-cache")
        }
        val call = client.newCall(reqBuilder.build())
        activeCalls.add(call)
        cont.invokeOnCancellation {
            activeCalls.remove(call)
            call.cancel()
        }

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                activeCalls.remove(call)
                val elapsed = System.currentTimeMillis() - startMs
                if (!call.isCanceled()) {
                    val isHardFailure = e is UnknownHostException ||
                        e is SocketTimeoutException ||
                        e.message?.contains("timeout", true) == true
                    recordFailure(baseUrl, elapsed, applyCooldown = isHardFailure)
                }
                if (cont.isActive) cont.resume(null)
            }

            override fun onResponse(call: Call, response: Response) {
                activeCalls.remove(call)
                val elapsed = System.currentTimeMillis() - startMs
                val result = response.use { resp ->
                    when {
                        resp.code == 429 -> {
                            recordRateLimit429(baseUrl, resp.header("Retry-After"), elapsed)
                            null
                        }
                        resp.code in 500..599 -> {
                            recordFailure(baseUrl, elapsed, applyCooldown = true)
                            null
                        }
                        !resp.isSuccessful -> {
                            recordFailure(baseUrl, elapsed, applyCooldown = false)
                            null
                        }
                        else -> {
                            val parsed = parseValidMirrorJson(resp.body?.string())
                            if (parsed != null) {
                                recordSuccess(baseUrl, elapsed)
                                RoutedJsonResponse(parsed, baseUrl, sourceForHost(baseUrl))
                            } else {
                                recordFailure(baseUrl, elapsed, applyCooldown = false)
                                null
                            }
                        }
                    }
                }
                if (cont.isActive) cont.resume(result)
            }
        })
    }

    private fun parseValidMirrorJson(raw: String?): JsonObject? {
        if (raw.isNullOrBlank()) return null
        return try {
            val root = json.parseToJsonElement(raw).jsonObject
            val success = root["success"]?.jsonPrimitive?.contentOrNull
            if (success == "true" || root.containsKey("data") || root.containsKey("trending") || root.containsKey("charts")) {
                root
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val STAGGER_DELAY_MS = 450L
        const val SERVER_FAILURE_COOLDOWN_MS = 60_000L
    }
}
