package com.example.core

import java.net.URI

/**
 * Validates user-entered API base URLs and external links.
 * Enforces HTTPS for remote hosts while allowing HTTP exclusively for explicit loopback servers.
 */
object UrlValidator {

    private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2", "::1")

    sealed interface Result {
        data class Valid(val normalizedUrl: String) : Result
        data class Invalid(val reason: String) : Result
    }

    fun validateApiBaseUrl(raw: String): Result {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return Result.Invalid("Base URL is required.")
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return Result.Invalid("Enter a valid URL (e.g. https://api.openai.com/v1).")
        }
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        if (scheme.isNullOrEmpty() || host.isNullOrEmpty()) {
            return Result.Invalid("URL must include https:// and a host name.")
        }
        return when (scheme) {
            "https" -> Result.Valid(trimmed)
            "http" -> {
                if (host in LOOPBACK_HOSTS) {
                    Result.Valid(trimmed)
                } else {
                    Result.Invalid("Use https:// for remote APIs (http:// is allowed only for localhost, 127.0.0.1, or 10.0.2.2).")
                }
            }
            else -> Result.Invalid("Only https:// (or local http://) endpoints are allowed.")
        }
    }

    fun isSafeWebUrl(raw: String): Boolean {
        val uri = try {
            URI(raw.trim())
        } catch (_: Exception) {
            return false
        }
        val scheme = uri.scheme?.lowercase()
        return (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
    }
}
