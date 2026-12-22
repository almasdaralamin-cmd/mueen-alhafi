package com.example.data.recitation

import java.net.URI
import java.net.URLEncoder

/**
 * Security helper for opening verified HTTPS links in the device's external system browser
 * (`Intent.ACTION_VIEW`) without any embedded WebView or cleartext HTTP traffic.
 */
object SafeExternalLinks {
    const val SHAMELA_BASE_URL: String = "https://shamela.ws"

    val ALLOWED_DHIKR_DOMAINS: Set<String> = setOf("dorar.net", "shamela.ws", "sunnah.com")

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
     * Strictly accepts only HTTPS URLs hosted on dorar.net, shamela.ws, or sunnah.com
     * (including exact subdomains like www.dorar.net).
     */
    fun isAllowedDhikrReviewUrl(rawUrl: String): Boolean {
        if (!isValidHttpsUrl(rawUrl)) return false
        return runCatching {
            val host = URI(rawUrl.trim()).host?.lowercase() ?: return false
            ALLOWED_DHIKR_DOMAINS.any { allowed ->
                host == allowed || host.endsWith(".$allowed")
            }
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
