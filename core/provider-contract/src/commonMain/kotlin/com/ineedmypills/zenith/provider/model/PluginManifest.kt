package com.ineedmypills.zenith.provider.model

import kotlinx.serialization.Serializable

public const val PACKAGE_FORMAT: String = "zpk"
public const val CURRENT_MODULE_API_VERSION: String = "1.0.0"

@Serializable
public data class PluginArtifactEntry(val js: String = "index.js",)

@Serializable
public data class PluginManifest(
    val id: ProviderId,
    val name: String,
    val version: String,
    val sdkVersion: String = ProviderSdkInfo.VERSION,
    val packageFormat: String = PACKAGE_FORMAT,
    val moduleApiVersion: String = CURRENT_MODULE_API_VERSION,
    val entrypoint: String = "index.js",
    val description: String = "",
    val author: String? = null,
    val homepage: String? = null,
    val icon: String? = null,
    val capabilities: Set<ProviderCapability> = emptySet(),
    val hosts: List<String> = emptyList(),
    val entry: PluginArtifactEntry = PluginArtifactEntry(),
    val settings: String? = null,
    val pros: List<String> = emptyList(),
    val cons: List<String> = emptyList(),
    val highlights: List<String> = emptyList(),
    val badges: Set<ProviderBadge> = emptySet(),
    val contentTypes: Set<ContentType> = emptySet(),
    val targetLanguages: List<String> = emptyList(),
    val isNsfw: Boolean = false,
    val changelog: Map<String, String> = emptyMap(),
    val i18n: Map<String, ProviderLocaleBundle> = emptyMap(),
    val rateLimit: ProviderRateLimitSpec? = null,
    val settingsSchema: List<ProviderSettingSpec> = emptyList(),
    val mirrors: List<ProviderMirrorSpec> = emptyList(),
    val supportedModes: List<String> = emptyList(),
    val importExtensions: List<String> = emptyList(),
    val streamExtractors: List<String> = emptyList(),
    val auth: ProviderAuthSpec? = null,
)

public fun PluginManifest.localizedName(locale: String? = null): String {
    if (locale.isNullOrBlank()) return name
    val exactBundle = i18n[locale]?.name
    if (!exactBundle.isNullOrBlank()) return exactBundle
    val lang = locale.substringBefore('-').substringBefore('_')
    val langBundle = i18n[lang]?.name
    if (!langBundle.isNullOrBlank()) return langBundle
    return name
}

public fun PluginManifest.localizedDescription(locale: String? = null): String {
    if (locale.isNullOrBlank()) return description
    val exactBundle = i18n[locale]?.description
    if (!exactBundle.isNullOrBlank()) return exactBundle
    val lang = locale.substringBefore('-').substringBefore('_')
    val langBundle = i18n[lang]?.description
    if (!langBundle.isNullOrBlank()) return langBundle
    return description
}

public fun PluginManifest.localizedPros(locale: String? = null): List<String> {
    if (locale.isNullOrBlank()) return pros
    val exactBundle = i18n[locale]?.pros?.takeIf { it.isNotEmpty() }
    if (exactBundle != null) return exactBundle
    val lang = locale.substringBefore('-').substringBefore('_')
    val langBundle = i18n[lang]?.pros?.takeIf { it.isNotEmpty() }
    return langBundle ?: pros
}

public fun PluginManifest.localizedCons(locale: String? = null): List<String> {
    if (locale.isNullOrBlank()) return cons
    val exactBundle = i18n[locale]?.cons?.takeIf { it.isNotEmpty() }
    if (exactBundle != null) return exactBundle
    val lang = locale.substringBefore('-').substringBefore('_')
    val langBundle = i18n[lang]?.cons?.takeIf { it.isNotEmpty() }
    return langBundle ?: cons
}

public fun PluginManifest.localizedHighlights(locale: String? = null): List<String> {
    if (locale.isNullOrBlank()) return highlights
    val exactBundle = i18n[locale]?.highlights?.takeIf { it.isNotEmpty() }
    if (exactBundle != null) return exactBundle
    val lang = locale.substringBefore('-').substringBefore('_')
    val langBundle = i18n[lang]?.highlights?.takeIf { it.isNotEmpty() }
    return langBundle ?: highlights
}

public fun PluginManifest.localizedString(
    key: String,
    locale: String? = null,
    fallback: String? = null,
): String {
    if (locale.isNullOrBlank()) return fallback ?: key
    val exact = i18n[locale]?.strings?.get(key)
    if (exact != null) return exact
    val lang = locale.substringBefore('-').substringBefore('_')
    val langMatch = i18n[lang]?.strings?.get(key)
    return langMatch ?: fallback ?: key
}

public fun PluginManifest.toSettingItems(): List<SettingItemSpec> {
    val items = mutableListOf<SettingItemSpec>()
    val mirrorSetting = settingsSchema.firstOrNull { it.type == SettingType.MIRROR_LIST }
    if (mirrors.isNotEmpty() && mirrorSetting == null) {
        items.add(
            SettingItemSpec.MirrorList(
                key = "base_url",
                title = "Mirrors",
                description = "List of available working provider mirrors",
                defaultMirrors = mirrors.map { it.url },
                allowCustom = true,
            ),
        )
    }
    for (spec in settingsSchema) {
        items.add(spec.toSettingItemSpec(mirrors))
    }
    return items
}

private fun ProviderSettingSpec.toSettingItemSpec(
    mirrors: List<ProviderMirrorSpec>,
): SettingItemSpec =
    when (type) {
        SettingType.BOOLEAN -> SettingItemSpec.Toggle(
            key = key,
            title = label,
            description = description,
            defaultValue = defaultValue?.toBooleanStrictOrNull() ?: false,
        )

        SettingType.PASSWORD -> toTextSettingItemSpec(isSecret = true)

        SettingType.SELECT -> toChoiceSettingItemSpec()

        SettingType.MIRROR_LIST -> toMirrorListSettingItemSpec(mirrors)

        SettingType.ACTION -> toActionSettingItemSpec()

        SettingType.AUTH_FORM -> SettingItemSpec.AuthForm(
            key = key,
            title = label,
            description = description,
            authType = authType,
            loginUrl = loginUrl,
        )

        SettingType.INFO -> SettingItemSpec.Info(
            key = key,
            title = label,
            description = description,
            steps = steps,
            url = url,
            buttonLabel = buttonLabel,
        )

        SettingType.STRING, SettingType.URL -> toTextSettingItemSpec(isSecret = false)
    }

private fun ProviderSettingSpec.toChoiceSettingItemSpec(): SettingItemSpec.Choice =
    SettingItemSpec.Choice(
        key = key,
        title = label,
        description = description,
        options = options.map { ChoiceOption(value = it, label = optionLabels[it] ?: it) },
        defaultValue = defaultValue.orEmpty(),
    )

private fun ProviderSettingSpec.toMirrorListSettingItemSpec(
    mirrors: List<ProviderMirrorSpec>,
): SettingItemSpec.MirrorList =
    SettingItemSpec.MirrorList(
        key = key,
        title = label,
        description = description,
        defaultMirrors = defaultMirrors.ifEmpty { mirrors.map { it.url } },
        allowCustom = allowCustom,
    )

private fun ProviderSettingSpec.toActionSettingItemSpec(): SettingItemSpec.Action =
    SettingItemSpec.Action(
        key = key,
        title = label,
        description = description,
        buttonLabel = buttonLabel ?: label,
        actionId = actionId ?: key,
    )

private fun ProviderSettingSpec.toTextSettingItemSpec(isSecret: Boolean): SettingItemSpec.Text =
    SettingItemSpec.Text(
        key = key,
        title = label,
        description = description,
        defaultValue = defaultValue.orEmpty(),
        placeholder = placeholder ?: defaultValue.orEmpty(),
        isSecret = isSecret,
        required = required,
    )
