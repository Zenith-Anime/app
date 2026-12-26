package com.ineedmypills.zenith.data.vpy

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.domain.model.VapourSynthEnvironmentProber
import com.ineedmypills.zenith.domain.model.VapourSynthStatus
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

public class JvmVapourSynthEnvironmentProber(private val appDispatchers: AppDispatchers,) :
    VapourSynthEnvironmentProber {
    override suspend fun probe(customPluginsPath: String?): VapourSynthStatus =
        withContext(appDispatchers.io) {
            val pyScript = buildProbeScript(customPluginsPath)
            var lastFailureMessage = "Python executable not found in PATH"
            for (executable in PYTHON_EXECUTABLES) {
                val (status, failureMessage) = probeExecutable(executable, pyScript, lastFailureMessage)
                if (status != null) {
                    return@withContext status
                }
                lastFailureMessage = failureMessage
            }

            Logger.withTag("VapourSynthProber").w { "VapourSynth unavailable: $lastFailureMessage" }
            VapourSynthStatus(
                isVapourSynthInstalled = false,
                isRifePluginFound = false,
                isMvToolsFound = false,
                diagnosticMessage = lastFailureMessage,
            )
        }

    private fun buildProbeScript(customPluginsPath: String?): String =
        buildString {
            appendLine("import os, sys, vapoursynth as vs")
            appendLine("c = vs.core")
            if (!customPluginsPath.isNullOrBlank()) {
                val safePath = customPluginsPath.replace("\\", "/").replace("\"", "\\\"")
                appendLine("_p = \"$safePath\"")
                appendLine("try:")
                appendLine("    if os.path.isdir(_p):")
                appendLine("        for _f in sorted(os.listdir(_p)):")
                appendLine("            if _f.endswith(('.so', '.dll', '.dylib')):")
                appendLine("                try:")
                appendLine("                    c.std.LoadPlugin(os.path.join(_p, _f))")
                appendLine("                except Exception:")
                appendLine("                    pass")
                appendLine("    elif os.path.isfile(_p):")
                appendLine("        c.std.LoadPlugin(_p)")
                appendLine("except Exception:")
                appendLine("    pass")
            }
            appendLine("sys.stdout.write('VS_OK\\n')")
            appendLine("sys.stdout.write('RIFE:' + str(hasattr(c, 'rife')) + '\\n')")
            appendLine("sys.stdout.write('MV:' + str(hasattr(c, 'mv')) + '\\n')")
        }

    private fun probeExecutable(
        executable: String,
        pyScript: String,
        fallbackFailure: String,
    ): Pair<VapourSynthStatus?, String> =
        try {
            val process =
                ProcessBuilder(executable, "-c", pyScript)
                    .redirectErrorStream(true)
                    .start()

            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                VapourSynthStatus(
                    isVapourSynthInstalled = false,
                    isRifePluginFound = false,
                    isMvToolsFound = false,
                    diagnosticMessage = "VapourSynth probe timed out after 5 seconds",
                ) to fallbackFailure
            } else {
                parseProbeOutput(process, fallbackFailure)
            }
        } catch (e: IOException) {
            null to (e.message ?: fallbackFailure)
        } catch (e: SecurityException) {
            null to (e.message ?: fallbackFailure)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            null to (e.message ?: fallbackFailure)
        }

    private fun parseProbeOutput(
        process: Process,
        fallbackFailure: String,
    ): Pair<VapourSynthStatus?, String> {
        val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
        if (output.contains("VS_OK")) {
            val isRifeOk = output.contains("RIFE:True")
            val isMvOk = output.contains("MV:True")
            val status =
                VapourSynthStatus(
                    isVapourSynthInstalled = true,
                    isRifePluginFound = isRifeOk,
                    isMvToolsFound = isMvOk,
                    diagnosticMessage = "VapourSynth ready (RIFE: $isRifeOk, MVTools: $isMvOk)",
                )
            return status to fallbackFailure
        }
        val failure = if (output.isNotBlank()) output.trim().take(200) else fallbackFailure
        return null to failure
    }

    private companion object {
        val PYTHON_EXECUTABLES = listOf("python3", "python", "py")
    }
}
