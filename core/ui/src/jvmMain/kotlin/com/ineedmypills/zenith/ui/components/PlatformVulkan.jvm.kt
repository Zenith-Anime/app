package com.ineedmypills.zenith.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Result of probing Vulkan loader and hardware GPU availability on Desktop.
 */
public data class DesktopVulkanProbeResult(val hasVulkanHardware: Boolean, val isSoftwareRenderer: Boolean,)

/**
 * Probes desktop Vulkan loader libraries and vulkaninfo summary without loading native libs into JVM.
 */
public object DesktopVulkanCapabilities {
    @Volatile
    private var cached: DesktopVulkanProbeResult? = null

    public fun probe(): DesktopVulkanProbeResult {
        cached?.let { return it }
        val result = detectVulkan()
        cached = result
        return result
    }

    private fun detectVulkan(): DesktopVulkanProbeResult =
        probeVulkanInfo()
            ?: DesktopVulkanProbeResult(
                hasVulkanHardware = hasVulkanLoaderLibrary(),
                isSoftwareRenderer = false,
            )

    private fun probeVulkanInfo(): DesktopVulkanProbeResult? {
        val summary = runCommand(listOf("vulkaninfo", "--summary")) ?: return null
        val lower = summary.lowercase()
        val hasDevice = lower.contains("physicaldevice") || lower.contains("gpuname") || lower.contains("devicename")
        if (!hasDevice) return null
        val isSoftware = lower.contains("llvmpipe") || lower.contains("lavapipe") || lower.contains("swiftshader")
        return DesktopVulkanProbeResult(
            hasVulkanHardware = true,
            isSoftwareRenderer = isSoftware,
        )
    }

    private fun hasVulkanLoaderLibrary(): Boolean {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val candidatePaths = when {
            os.contains("win") -> {
                val sysRoot = System.getenv("SystemRoot") ?: "C:\\Windows"
                listOf(File(sysRoot, "System32\\vulkan-1.dll").path)
            }

            os.contains("mac") || os.contains("darwin") -> listOf(
                "/usr/local/lib/libvulkan.1.dylib",
                "/opt/homebrew/lib/libvulkan.1.dylib",
                "/opt/homebrew/lib/libMoltenVK.dylib",
            )

            else -> listOf(
                "/usr/lib/libvulkan.so.1",
                "/usr/lib/x86_64-linux-gnu/libvulkan.so.1",
                "/usr/lib/aarch64-linux-gnu/libvulkan.so.1",
                "/usr/lib64/libvulkan.so.1",
            )
        }
        return candidatePaths.any { File(it).isFile }
    }

    private fun runCommand(command: List<String>): String? =
        runCatching {
            val process = ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(900, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                return null
            }
            if (process.exitValue() != 0) return null
            process.inputStream.bufferedReader().readText()
        }.getOrNull()
}

@Composable
public actual fun rememberVulkanSupported(): Boolean =
    remember {
        val probe = DesktopVulkanCapabilities.probe()
        probe.hasVulkanHardware && !probe.isSoftwareRenderer
    }
