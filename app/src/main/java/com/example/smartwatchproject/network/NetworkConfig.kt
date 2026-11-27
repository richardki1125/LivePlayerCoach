package com.example.smartwatchproject.network

import android.content.Context
import com.example.smartwatchproject.BuildConfig

object NetworkConfig {
    private const val PREFS_NAME = "network_prefs"
    private const val KEY_BASE_URL = "backend_base_url"

    @Volatile
    private var currentBaseUrl: String = normalizeUrl(BuildConfig.BACKEND_BASE_URL)

    val BASE_URL: String
        get() = currentBaseUrl

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_BASE_URL, null)
        currentBaseUrl = normalizeUrl(saved ?: BuildConfig.BACKEND_BASE_URL)
        ApiClient.rebuild()
    }

    fun updateBaseUrl(context: Context, rawInput: String): String {
        val normalized = normalizeUrl(rawInput)
        currentBaseUrl = normalized
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BASE_URL, normalized)
            .apply()
        ApiClient.rebuild()
        return normalized
    }

    fun normalizeUrl(rawInput: String): String {
        var trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            trimmed = BuildConfig.BACKEND_BASE_URL.trim()
        }
        val hasScheme = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        if (!hasScheme) {
            trimmed = "http://$trimmed"
        }
        val withoutTrailingSlash = trimmed.trimEnd('/')
        val schemeEnd = withoutTrailingSlash.indexOf("://")
        val authorityStart = if (schemeEnd >= 0) schemeEnd + 3 else 0
        val pathStart = withoutTrailingSlash.indexOf('/', authorityStart)
        val authority = if (pathStart >= 0) {
            withoutTrailingSlash.substring(authorityStart, pathStart)
        } else {
            withoutTrailingSlash.substring(authorityStart)
        }
        val isHttps = withoutTrailingSlash.startsWith("https://", ignoreCase = true)
        val withPort = if (!isHttps && !authority.contains(':')) {
            if (pathStart >= 0) {
                withoutTrailingSlash.substring(0, pathStart) + ":3000" + withoutTrailingSlash.substring(pathStart)
            } else {
                "$withoutTrailingSlash:3000"
            }
        } else {
            withoutTrailingSlash
        }
        return "$withPort/"
    }
}
