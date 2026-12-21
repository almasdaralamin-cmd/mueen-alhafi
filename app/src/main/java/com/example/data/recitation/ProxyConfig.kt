package com.example.data.recitation

import java.net.URI
import java.net.URLEncoder

/**
 * Security-first configuration for the optional external recitation proxy server.
 * Zero API keys are embedded inside this Android application.
 */
object ProxyConfig {
    /**
     * Default endpoint is intentionally empty until the supervisor configures their own
     * HTTPS proxy server in DataStore settings.
     */
    const val RECITATION_ENDPOINT: String = ""

    const val SHAMELA_BASE_URL: String = "https://shamela.ws"

    /**
     * Strictly accepts only well-formed HTTPS URLs with a non-empty host.
     * Rejects http://, javascript:, file://, and malformed strings.
     */
    fun isValidHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        return runCatching {
            val uri = URI(trimmed)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    /**
     * Builds a safe HTTPS search URL for Al-Maktaba Al-Shamela.
     */
    fun buildShamelaSearchUrl(query: String): String {
        val clean = query.trim()
        if (clean.isEmpty()) return SHAMELA_BASE_URL
        val encoded = URLEncoder.encode(clean, Charsets.UTF_8.name())
        return "$SHAMELA_BASE_URL/search?q=$encoded"
    }
}
