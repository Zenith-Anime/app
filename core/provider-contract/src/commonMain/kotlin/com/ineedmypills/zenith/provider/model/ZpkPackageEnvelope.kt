package com.ineedmypills.zenith.provider.model

public object ZpkPackageEnvelope {
    public const val MAX_PACKAGE_SIZE_BYTES: Long = 16L * 1024 * 1024 // 16 MiB
    public const val MAX_TOTAL_UNCOMPRESSED_BYTES: Long = 32L * 1024 * 1024 // 32 MiB
    public const val MAX_MANIFEST_BYTES: Long = 256L * 1024 // 256 KiB
    public const val MAX_ENTRYPOINT_BYTES: Long = 5L * 1024 * 1024 // 5 MiB
    public const val MAX_SETTINGS_BYTES: Long = 128L * 1024 // 128 KiB
    public const val MAX_ICON_BYTES: Long = 256L * 1024 // 256 KiB
    public const val MAX_RESOURCE_BYTES: Long = 2L * 1024 * 1024 // 2 MiB
    public const val MAX_ENTRY_COUNT: Int = 100

    public data class ZpkEntry(val name: String, val size: Long,)

    public sealed interface ValidationResult {
        public val isValid: Boolean

        public data object Valid : ValidationResult {
            override val isValid: Boolean = true
        }

        public data class Invalid(val errors: List<String>,) : ValidationResult {
            override val isValid: Boolean = false
        }
    }

    public fun isSafeEntryName(name: String): Boolean {
        if (name.isBlank()) return false
        if (name.startsWith("/") || name.startsWith("\\")) return false
        if (name == "." || name == "..") return false
        if (name.contains("..")) return false
        if (name.contains("//") || name.contains("\\\\")) return false
        val parts = name.split('/', '\\')
        if (parts.any { it == "." || it == ".." || it.isBlank() }) return false
        return name.matches(Regex("^[a-zA-Z0-9_\\-./]+$"))
    }

    public fun validateEnvelope(
        manifest: PluginManifest,
        entries: Map<String, Long>,
    ): ValidationResult =
        validateEnvelope(
            manifest = manifest,
            entryList = entries.map { (name, size) -> ZpkEntry(name, size) },
        )

    private val FORBIDDEN_BINARY_EXTENSIONS = setOf(
        ".jar",
        ".dex",
        ".class",
        ".so",
        ".dll",
        ".dylib",
        ".exe",
        ".apk",
    )

    public fun validateEnvelope(
        manifest: PluginManifest,
        entryList: List<ZpkEntry>,
    ): ValidationResult {
        val errors = mutableListOf<String>()

        if (entryList.size > MAX_ENTRY_COUNT) {
            errors.add("Package entry count ${entryList.size} exceeds maximum limit of $MAX_ENTRY_COUNT")
        }

        var totalBytes = 0L
        val seenNames = mutableSetOf<String>()
        val entrypoint = manifest.entrypoint.ifBlank { "index.js" }

        for (entry in entryList) {
            totalBytes += entry.size
            validateEntry(entry, manifest, entrypoint, seenNames, errors)
        }

        validatePackageRequirements(manifest, entrypoint, totalBytes, seenNames, errors)

        return if (errors.isEmpty()) {
            ValidationResult.Valid
        } else {
            ValidationResult.Invalid(errors)
        }
    }

    private fun validateEntry(
        entry: ZpkEntry,
        manifest: PluginManifest,
        entrypoint: String,
        seenNames: MutableSet<String>,
        errors: MutableList<String>,
    ) {
        val (name, size) = entry
        if (!seenNames.add(name)) {
            errors.add("Duplicate entry in package: $name")
        }
        if (!isSafeEntryName(name)) {
            errors.add("Unsafe entry path in package: $name")
        }
        val lower = name.lowercase()
        if (FORBIDDEN_BINARY_EXTENSIONS.any { lower.endsWith(it) }) {
            errors.add("Forbidden executable binary in portable package: $name")
        }
        validateEntrySize(name, size, manifest, entrypoint, errors)
    }

    private fun validateEntrySize(
        name: String,
        size: Long,
        manifest: PluginManifest,
        entrypoint: String,
        errors: MutableList<String>,
    ) {
        if (name == "manifest.json" && size > MAX_MANIFEST_BYTES) {
            errors.add("manifest.json exceeds size limit of $MAX_MANIFEST_BYTES bytes")
        }
        if (name == entrypoint && size > MAX_ENTRYPOINT_BYTES) {
            errors.add("Entrypoint '$entrypoint' exceeds size limit of $MAX_ENTRYPOINT_BYTES bytes")
        }
        if (name == (manifest.settings ?: "settings.json") && size > MAX_SETTINGS_BYTES) {
            errors.add("Settings schema exceeds size limit of $MAX_SETTINGS_BYTES bytes")
        }
        if (name == (manifest.icon ?: "icon.png") && size > MAX_ICON_BYTES) {
            errors.add("Icon exceeds size limit of $MAX_ICON_BYTES bytes")
        }
    }

    private fun validatePackageRequirements(
        manifest: PluginManifest,
        entrypoint: String,
        totalBytes: Long,
        seenNames: Set<String>,
        errors: MutableList<String>,
    ) {
        if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
            errors.add("Total uncompressed size $totalBytes exceeds limit of $MAX_TOTAL_UNCOMPRESSED_BYTES bytes")
        }
        if (!seenNames.contains("manifest.json")) {
            errors.add("Package envelope is missing required entry: manifest.json")
        }
        if (manifest.packageFormat != PACKAGE_FORMAT) {
            errors.add("Unsupported packageFormat: '${manifest.packageFormat}'. Expected '$PACKAGE_FORMAT'")
        }
        if (!seenNames.contains(entrypoint)) {
            errors.add("Package envelope is missing declared entrypoint: $entrypoint")
        }
    }
}
