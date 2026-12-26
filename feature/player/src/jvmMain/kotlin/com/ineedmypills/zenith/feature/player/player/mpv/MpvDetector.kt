package com.ineedmypills.zenith.feature.player.player.mpv

import java.io.File

public data class MpvInstallGuide(
    val isInstalled: Boolean,
    val isLibMpvAvailable: Boolean,
    val isBinaryAvailable: Boolean,
    val osName: String,
    val installCommand: String,
    val manualInstructions: String,
)

public object MpvDetector {
    private var cachedGuide: MpvInstallGuide? = null

    public fun getGuide(forceRefresh: Boolean = false): MpvInstallGuide {
        val existing = cachedGuide
        if (!forceRefresh && existing != null) {
            return existing
        }

        val libAvailable = isLibMpvAvailable()
        val binAvailable = isBinaryAvailable()
        val isInstalled = libAvailable

        val osProperty = System.getProperty("os.name", "").lowercase()
        val guide =
            when {
                osProperty.contains("linux") -> createLinuxGuide(isInstalled, libAvailable, binAvailable)
                osProperty.contains("mac") || osProperty.contains("darwin") -> createMacGuide(isInstalled, libAvailable, binAvailable)
                osProperty.contains("win") -> createWindowsGuide(isInstalled, libAvailable, binAvailable)
                else -> createGenericGuide(isInstalled, libAvailable, binAvailable)
            }

        cachedGuide = guide
        return guide
    }

    public fun isLibMpvAvailable(): Boolean =
        try {
            LibMpv.INSTANCE != null
        } catch (_: Throwable) {
            false
        }

    public fun isBinaryAvailable(): Boolean {
        val pathDirs = System.getenv("PATH")?.split(File.pathSeparator).orEmpty()
        val binaryNames = if (System.getProperty("os.name", "").lowercase().contains("win")) {
            listOf("mpv.exe", "mpv.com")
        } else {
            listOf("mpv")
        }

        for (dir in pathDirs) {
            for (name in binaryNames) {
                val file = File(dir, name)
                if (file.exists() && file.canExecute()) {
                    return true
                }
            }
        }
        // Fallback common locations
        val commonLocations = listOf("/usr/bin/mpv", "/usr/local/bin/mpv", "/opt/homebrew/bin/mpv")
        return commonLocations.any { File(it).exists() }
    }

    private data class LinuxDistroRule(val markers: List<String>, val command: String, val displayName: String,)

    private val linuxDistroRules =
        listOf(
            LinuxDistroRule(
                markers = listOf("ID=arch", "ID_LIKE=arch", "ID=manjaro", "ID=endeavouros"),
                command = "sudo pacman -S mpv",
                displayName = "Arch Linux / Manjaro",
            ),
            LinuxDistroRule(
                markers = listOf("ID=ubuntu", "ID=debian", "ID=linuxmint", "ID=pop", "ID_LIKE=debian", "ID_LIKE=ubuntu"),
                command = "sudo apt update && sudo apt install -y libmpv-dev mpv",
                displayName = "Ubuntu / Debian / Mint",
            ),
            LinuxDistroRule(
                markers = listOf("ID=fedora", "ID=rhel", "ID=nobara", "ID_LIKE=fedora"),
                command = "sudo dnf install -y mpv-libs-devel mpv",
                displayName = "Fedora / RHEL",
            ),
            LinuxDistroRule(
                markers = listOf("ID=opensuse", "ID_LIKE=suse"),
                command = "sudo zypper in -y mpv-devel mpv",
                displayName = "openSUSE",
            ),
            LinuxDistroRule(
                markers = listOf("ID=alpine"),
                command = "apk add mpv-libs mpv",
                displayName = "Alpine Linux",
            ),
            LinuxDistroRule(
                markers = listOf("ID=void"),
                command = "sudo xbps-install -S mpv mpv-devel",
                displayName = "Void Linux",
            ),
            LinuxDistroRule(
                markers = listOf("ID=gentoo"),
                command = "sudo emerge --ask media-video/mpv",
                displayName = "Gentoo",
            ),
        )

    private fun createLinuxGuide(
        isInstalled: Boolean,
        libAvailable: Boolean,
        binAvailable: Boolean,
    ): MpvInstallGuide {
        val osReleaseFile = File("/etc/os-release")
        val osInfo =
            if (osReleaseFile.exists()) {
                runCatching { osReleaseFile.readText() }.getOrDefault("")
            } else {
                ""
            }

        val matchedRule = linuxDistroRules.firstOrNull { rule -> rule.markers.any { osInfo.contains(it) } }
        val cmd = matchedRule?.command ?: "sudo apt install libmpv-dev mpv # или аналог в вашем дистрибутиве"
        val name = matchedRule?.displayName ?: "Linux"

        return MpvInstallGuide(
            isInstalled = isInstalled,
            isLibMpvAvailable = libAvailable,
            isBinaryAvailable = binAvailable,
            osName = name,
            installCommand = cmd,
            manualInstructions = "Для встроенного видеоплеера приложения необходима системная библиотека libmpv (входит в пакет mpv).",
        )
    }

    private fun createMacGuide(
        isInstalled: Boolean,
        libAvailable: Boolean,
        binAvailable: Boolean,
    ): MpvInstallGuide =
        MpvInstallGuide(
            isInstalled = isInstalled,
            isLibMpvAvailable = libAvailable,
            isBinaryAvailable = binAvailable,
            osName = "macOS",
            installCommand = "brew install mpv",
            manualInstructions = "Установите Homebrew и выполните команду 'brew install mpv' в Терминале.",
        )

    private fun createWindowsGuide(
        isInstalled: Boolean,
        libAvailable: Boolean,
        binAvailable: Boolean,
    ): MpvInstallGuide =
        MpvInstallGuide(
            isInstalled = isInstalled,
            isLibMpvAvailable = libAvailable,
            isBinaryAvailable = binAvailable,
            osName = "Windows",
            installCommand = "winget install mpv.net # или choco install mpv",
            manualInstructions = "Скачайте MPV / libmpv и добавьте в системный PATH или установите через winget / scoop / chocolatey.",
        )

    private fun createGenericGuide(
        isInstalled: Boolean,
        libAvailable: Boolean,
        binAvailable: Boolean,
    ): MpvInstallGuide =
        MpvInstallGuide(
            isInstalled = isInstalled,
            isLibMpvAvailable = libAvailable,
            isBinaryAvailable = binAvailable,
            osName = "Неизвестная ОС",
            installCommand = "mpv",
            manualInstructions = "Установите mpv и libmpv для вашей операционной системы.",
        )
}
