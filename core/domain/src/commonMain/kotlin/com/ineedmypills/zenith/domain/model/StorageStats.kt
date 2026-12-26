package com.ineedmypills.zenith.domain.model

public data class StorageStats(
    val videoBytes: Long,
    val posterBytes: Long,
    val coilCacheBytes: Long,
    val freeBytes: Long,
    val totalBytes: Long,
)
