package com.mirrorstore.app.core.network

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Token-bucket / minimum-spacing rate limiter per host so MirrorStore never hammers APKMirror
 * or custom repository servers.
 */
@Singleton
class HostRateLimiter @Inject constructor() {

    private val hostMutexes = ConcurrentHashMap<String, Mutex>()
    private val lastRequestTimestamps = ConcurrentHashMap<String, Long>()

    /** Minimum spacing between uncached network hits to the same host (default 1,100 ms). */
    var minIntervalMs: Long = 1_100L

    suspend fun acquire(url: String, nowProvider: () -> Long = { System.currentTimeMillis() }) {
        val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: "default"
        val mutex = hostMutexes.computeIfAbsent(host) { Mutex() }

        mutex.withLock {
            val now = nowProvider()
            val last = lastRequestTimestamps[host] ?: 0L
            val elapsed = now - last
            if (elapsed in 0 until minIntervalMs) {
                delay(minIntervalMs - elapsed)
            }
            lastRequestTimestamps[host] = nowProvider()
        }
    }
}

/**
 * Lightweight RFC 9309 robots.txt parser and evaluator that respects `User-agent`, `Allow`,
 * `Disallow`, and `Crawl-delay` directives for MirrorStore's User-Agent.
 */
class RobotsTxtPolicy(
    val disallowedPrefixes: List<String>,
    val allowedPrefixes: List<String>,
    val crawlDelayMs: Long?
) {
    fun isAllowed(path: String): Boolean {
        val normalizedPath = if (path.startsWith("/")) path else "/$path"

        val longestAllow = allowedPrefixes
            .filter { prefix -> prefix.isNotEmpty() && normalizedPath.startsWith(prefix) }
            .maxByOrNull { it.length }

        val longestDisallow = disallowedPrefixes
            .filter { prefix -> prefix.isNotEmpty() && normalizedPath.startsWith(prefix) }
            .maxByOrNull { it.length }

        if (longestDisallow == null) return true
        if (longestAllow != null && longestAllow.length >= longestDisallow.length) return true
        return false
    }

    companion object {
        val Permissive = RobotsTxtPolicy(
            disallowedPrefixes = listOf("/wp-admin/"),
            allowedPrefixes = listOf("/wp-admin/admin-ajax.php"),
            crawlDelayMs = 1_100L
        )

        fun parse(rawRobotsTxt: String, botToken: String = "mirrorstore"): RobotsTxtPolicy {
            val disallowed = mutableListOf<String>()
            val allowed = mutableListOf<String>()
            var crawlDelaySeconds: Double? = null

            var currentAgents = mutableListOf<String>()
            var seenRuleInGroup = false

            rawRobotsTxt.lineSequence()
                .map { line -> line.substringBefore('#').trim() }
                .filter { it.isNotEmpty() && it.contains(':') }
                .forEach { line ->
                    val directive = line.substringBefore(':').trim().lowercase()
                    val value = line.substringAfter(':').trim()

                    when (directive) {
                        "user-agent" -> {
                            if (seenRuleInGroup) {
                                currentAgents = mutableListOf()
                                seenRuleInGroup = false
                            }
                            currentAgents.add(value.lowercase())
                        }
                        "disallow" -> {
                            seenRuleInGroup = true
                            if (appliesToBot(currentAgents, botToken) && value.isNotEmpty()) {
                                disallowed.add(cleanPattern(value))
                            }
                        }
                        "allow" -> {
                            seenRuleInGroup = true
                            if (appliesToBot(currentAgents, botToken) && value.isNotEmpty()) {
                                allowed.add(cleanPattern(value))
                            }
                        }
                        "crawl-delay" -> {
                            seenRuleInGroup = true
                            if (appliesToBot(currentAgents, botToken)) {
                                crawlDelaySeconds = value.toDoubleOrNull() ?: crawlDelaySeconds
                            }
                        }
                    }
                }

            return RobotsTxtPolicy(
                disallowedPrefixes = disallowed.distinct(),
                allowedPrefixes = allowed.distinct(),
                crawlDelayMs = crawlDelaySeconds?.let { (it * 1_000).toLong().coerceIn(500L, 10_000L) }
            )
        }

        private fun appliesToBot(agents: List<String>, botToken: String): Boolean {
            return agents.any { it == "*" || it.contains(botToken) }
        }

        private fun cleanPattern(raw: String): String {
            return raw.substringBefore('*').trim()
        }
    }
}
