package com.ineedmypills.zenith.domain.model

import com.ineedmypills.zenith.provider.model.PluginManifest

public data class InstalledProviderPackage(val manifest: PluginManifest, val modifiedAtMillis: Long,)
