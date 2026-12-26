package com.ineedmypills.zenith.data.loader

import com.ineedmypills.zenith.provider.model.AuthType
import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ProviderMirrorSpec
import com.ineedmypills.zenith.provider.model.ProviderSettingSpec
import com.ineedmypills.zenith.provider.model.SettingType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

internal object ProviderPackageSettingsSchema {
    private const val MAX_SETTING_ITEMS = 64
    private const val MAX_MIRRORS = 64
    private const val MAX_OPTIONS = 64
    private const val MAX_LABEL_LENGTH = 256
    private const val MAX_DESCRIPTION_LENGTH = 2_048
    private const val MAX_DEFAULT_VALUE_LENGTH = 4_096
    private const val MAX_OPTION_LENGTH = 4_096
    private val SETTING_KEY_PATTERN = Regex("[A-Za-z0-9._-]{1,128}")
    private val json = Json { ignoreUnknownKeys = true }

    fun apply(
        manifest: PluginManifest,
        rawSettingsJson: String?,
    ): PluginManifest {
        if (rawSettingsJson == null) return manifest
        val parsed = parse(rawSettingsJson)
        if (parsed.specs.isEmpty() && parsed.mirrors.isEmpty()) return manifest

        val explicit = manifest.settingsSchema.associateBy { it.key }
        require(explicit.size == manifest.settingsSchema.size) { "Provider manifest contains duplicate setting keys" }
        val mergedSpecs = (manifest.settingsSchema + parsed.specs).distinctBy { it.key }
        val mirrors = if (manifest.mirrors.isNotEmpty()) manifest.mirrors else parsed.mirrors
        return manifest.copy(settingsSchema = mergedSpecs, mirrors = mirrors)
    }

    private fun parse(source: String): ParsedSchema {
        val items =
            when (val root = json.parseToJsonElement(source)) {
                is JsonArray -> root
                is JsonObject -> root["items"]?.jsonArray ?: return ParsedSchema()
                is kotlinx.serialization.json.JsonPrimitive -> return ParsedSchema()
            }
        require(items.size <= MAX_SETTING_ITEMS) { "Provider settings schema has too many items" }

        val specs = mutableListOf<ProviderSettingSpec>()
        val mirrors = mutableListOf<ProviderMirrorSpec>()
        val seenKeys = mutableSetOf<String>()
        val seenActionIds = mutableSetOf<String>()
        items.forEach { item ->
            specs.add(parseSettingItem(item.jsonObject, seenKeys, seenActionIds, mirrors))
        }
        require(mirrors.size <= MAX_MIRRORS) { "Provider settings schema has too many mirrors" }
        require(mirrors.map { it.url }.toSet().size == mirrors.size) {
            "Provider settings schema contains duplicate mirrors"
        }
        return ParsedSchema(specs, mirrors)
    }

    private fun parseSettingItem(
        setting: JsonObject,
        seenKeys: MutableSet<String>,
        seenActionIds: MutableSet<String>,
        mirrors: MutableList<ProviderMirrorSpec>,
    ): ProviderSettingSpec {
        val type = setting.requiredString("type").uppercase()
        val key = resolveAndTrackKey(setting, type, seenKeys, seenActionIds)
        val common = parseCommonFields(setting, key)
        return buildSettingSpec(setting, type, common, mirrors)
    }

    private fun resolveAndTrackKey(
        setting: JsonObject,
        type: String,
        seenKeys: MutableSet<String>,
        seenActionIds: MutableSet<String>,
    ): String {
        val id = setting.string("key") ?: setting.string("id")
        val key = id ?: if (type == "ACTION") setting.string("actionId") else null
        require(key != null && key.matches(SETTING_KEY_PATTERN)) { "Provider setting has an invalid or missing key" }
        if (type == "ACTION") {
            val actionId = setting.string("actionId") ?: key
            require(actionId.matches(SETTING_KEY_PATTERN)) { "Provider action ID is invalid" }
            require(seenActionIds.add(actionId)) { "Provider settings schema contains duplicate action IDs" }
        } else {
            require(seenKeys.add(key)) { "Provider settings schema contains duplicate keys" }
        }
        return key
    }

    private fun parseCommonFields(
        setting: JsonObject,
        key: String,
    ): CommonSettingFields {
        val label = setting.string("label") ?: setting.string("title") ?: key
        require(label.length <= MAX_LABEL_LENGTH) { "Provider setting label exceeds the size limit" }
        val description =
            setting.string("description")?.also {
                require(it.length <= MAX_DESCRIPTION_LENGTH) { "Provider setting description exceeds the size limit" }
            }
        val defaultValue = setting.value("defaultValue") ?: setting.value("default")
        require(defaultValue == null || defaultValue.length <= MAX_DEFAULT_VALUE_LENGTH) {
            "Provider setting default exceeds the size limit"
        }
        return CommonSettingFields(
            key = key,
            label = label,
            description = description,
            defaultValue = defaultValue,
            required = setting.boolean("required") ?: false,
            placeholder = setting.string("placeholder"),
        )
    }

    private fun buildSettingSpec(
        setting: JsonObject,
        type: String,
        common: CommonSettingFields,
        mirrors: MutableList<ProviderMirrorSpec>,
    ): ProviderSettingSpec =
        when (type) {
            "STRING", "TEXT" ->
                buildScalarSpec(
                    common,
                    if (setting.boolean("isSecret") == true) SettingType.PASSWORD else SettingType.STRING,
                )

            "PASSWORD" -> buildScalarSpec(common, SettingType.PASSWORD)

            "URL" -> buildScalarSpec(common, SettingType.URL)

            "BOOLEAN", "TOGGLE" -> buildScalarSpec(common, SettingType.BOOLEAN)

            "SELECT", "CHOICE" -> {
                val (values, labels) = setting.optionsWithLabels("options")
                buildScalarSpec(common, SettingType.SELECT).copy(
                    options = values,
                    optionLabels = labels,
                )
            }

            "MIRRORLIST", "MIRROR_LIST" -> buildMirrorListSpec(setting, common, mirrors)

            "ACTION" -> buildActionSpec(setting, common)

            "AUTHFORM", "AUTH_FORM" -> buildAuthFormSpec(setting, common)

            "INFO", "NOTE", "COMMENT" -> buildInfoSpec(setting, common)

            else -> throw IllegalArgumentException("Unsupported provider setting type: $type")
        }

    private fun buildScalarSpec(
        common: CommonSettingFields,
        type: SettingType,
    ): ProviderSettingSpec =
        ProviderSettingSpec(
            key = common.key,
            label = common.label,
            type = type,
            required = common.required,
            defaultValue = common.defaultValue,
            description = common.description,
            placeholder = common.placeholder,
        )

    private fun buildMirrorListSpec(
        setting: JsonObject,
        common: CommonSettingFields,
        mirrors: MutableList<ProviderMirrorSpec>,
    ): ProviderSettingSpec {
        val rawMirrors = setting.stringList("mirrors", "defaultMirrors")
        rawMirrors.forEach { url -> mirrors.add(ProviderMirrorSpec(url = url, displayName = url)) }
        return buildScalarSpec(common, SettingType.MIRROR_LIST).copy(
            defaultMirrors = rawMirrors,
            allowCustom = setting.boolean("allowCustom") ?: true,
        )
    }

    private fun buildActionSpec(
        setting: JsonObject,
        common: CommonSettingFields,
    ): ProviderSettingSpec =
        ProviderSettingSpec(
            key = common.key,
            label = common.label,
            type = SettingType.ACTION,
            description = common.description,
            buttonLabel =
                setting.string("buttonLabel")?.also {
                    require(it.length <= MAX_LABEL_LENGTH) { "Provider action label exceeds the size limit" }
                } ?: common.label,
            actionId = setting.string("actionId") ?: common.key,
        )

    private fun buildAuthFormSpec(
        setting: JsonObject,
        common: CommonSettingFields,
    ): ProviderSettingSpec =
        ProviderSettingSpec(
            key = common.key,
            label = common.label,
            type = SettingType.AUTH_FORM,
            required = common.required,
            description = common.description,
            authType = setting.string("authType")?.let { AuthType.valueOf(it.uppercase()) } ?: AuthType.LOGIN_PASSWORD,
            loginUrl = setting.string("loginUrl"),
        )

    private fun buildInfoSpec(
        setting: JsonObject,
        common: CommonSettingFields,
    ): ProviderSettingSpec =
        ProviderSettingSpec(
            key = common.key,
            label = common.label,
            type = SettingType.INFO,
            description = common.description,
            steps = setting.stringList("steps"),
            url =
                (setting.string("url") ?: setting.string("actionUrl"))?.also { url ->
                    require(url.startsWith("https://") || url.startsWith("http://")) {
                        "Provider info URL must use http or https"
                    }
                },
            buttonLabel =
                setting.string("buttonLabel")?.also {
                    require(it.length <= MAX_LABEL_LENGTH) { "Provider info button label exceeds the size limit" }
                },
        )

    private data class CommonSettingFields(
        val key: String,
        val label: String,
        val description: String?,
        val defaultValue: String?,
        val required: Boolean,
        val placeholder: String? = null,
    )

    private fun JsonObject.requiredString(key: String): String =
        string(key)?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException("Provider setting is missing $key")

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.boolean(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.value(key: String): String? {
        val element = this[key] ?: return null
        if (element == JsonNull) return null
        return (element as? JsonPrimitive)?.contentOrNull
            ?: throw IllegalArgumentException("Provider setting $key must be a scalar value")
    }

    private fun JsonObject.optionsWithLabels(key: String): Pair<List<String>, Map<String, String>> {
        val raw = this[key] ?: return emptyList<String>() to emptyMap()
        val values = mutableListOf<String>()
        val labels = linkedMapOf<String, String>()
        raw.jsonArray.forEach { element ->
            when (element) {
                is JsonPrimitive -> {
                    val value = element.contentOrNull
                        ?: throw IllegalArgumentException("Provider setting options must be strings")
                    values.add(value)
                }

                is JsonObject -> {
                    val value =
                        element.string("value")
                            ?: element.string("label")
                            ?: throw IllegalArgumentException("Provider setting options must be strings")
                    val label = element.string("label") ?: value
                    values.add(value)
                    labels[value] = label
                }

                is JsonArray, JsonNull -> throw IllegalArgumentException("Provider setting options must be strings")
            }
        }
        require(values.size <= MAX_OPTIONS) { "Provider setting has too many options" }
        require(values.all { it.length <= MAX_OPTION_LENGTH }) { "Provider setting option exceeds the size limit" }
        return values to labels
    }

    private fun JsonObject.stringList(vararg keys: String): List<String> {
        val value = keys.firstNotNullOfOrNull { this[it] } ?: return emptyList()
        val values = value.jsonArray.map { element ->
            (element as? JsonPrimitive)?.contentOrNull
                ?: (element as? JsonObject)?.get("value")?.let { (it as? JsonPrimitive)?.contentOrNull }
                ?: (element as? JsonObject)?.get("label")?.let { (it as? JsonPrimitive)?.contentOrNull }
                ?: throw IllegalArgumentException("Provider setting options must be strings")
        }
        require(values.size <= MAX_OPTIONS) { "Provider setting has too many options" }
        require(values.all { it.length <= MAX_OPTION_LENGTH }) { "Provider setting option exceeds the size limit" }
        return values
    }

    private data class ParsedSchema(
        val specs: List<ProviderSettingSpec> = emptyList(),
        val mirrors: List<ProviderMirrorSpec> = emptyList(),
    )
}
