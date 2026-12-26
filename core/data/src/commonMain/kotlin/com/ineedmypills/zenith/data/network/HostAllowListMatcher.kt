package com.ineedmypills.zenith.data.network

public object HostAllowListMatcher {
    public fun isHostAllowed(
        host: String,
        allowedHosts: List<String>,
    ): Boolean {
        if (allowedHosts.isEmpty()) return false
        val normalizedHost = host.trim().lowercase()
        return allowedHosts.any { pattern -> matchesPattern(normalizedHost, pattern.trim().lowercase()) }
    }

    private fun matchesPattern(
        host: String,
        pattern: String,
    ): Boolean =
        when {
            pattern == "*" || pattern == host -> true
            pattern.startsWith("*.") -> matchesSuffix(host, pattern.removePrefix("*."))
            pattern.startsWith(".") -> matchesSuffix(host, pattern.removePrefix("."))
            else -> false
        }

    private fun matchesSuffix(
        host: String,
        suffix: String,
    ): Boolean = host == suffix || host.endsWith(".$suffix")
}
