package com.ineedmypills.zenith.domain.testing

import com.ineedmypills.zenith.domain.service.LauncherIconManager

public class FakeLauncherIconManager : LauncherIconManager {
    public var currentIcon: String = "primary"
        private set

    override fun updateLauncherIcon(iconName: String) {
        currentIcon = iconName
    }
}
