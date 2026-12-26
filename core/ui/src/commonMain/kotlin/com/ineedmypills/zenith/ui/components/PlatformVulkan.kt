package com.ineedmypills.zenith.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.ineedmypills.zenith.domain.model.AppPlatform
import com.ineedmypills.zenith.ui.LocalPlatformInfoProvider

@Composable
public expect fun rememberVulkanSupported(): Boolean

@Composable
@ReadOnlyComposable
public fun rememberIsMobile(): Boolean = LocalPlatformInfoProvider.current.platform != AppPlatform.Desktop
