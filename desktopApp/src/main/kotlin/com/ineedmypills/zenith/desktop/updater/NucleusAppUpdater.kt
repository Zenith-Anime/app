package com.ineedmypills.zenith.desktop.updater

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.domain.model.AppBuildInfo
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.ui.updater.AppUpdateState
import com.ineedmypills.zenith.ui.updater.AppUpdater
import dev.nucleusframework.updater.NucleusUpdater
import dev.nucleusframework.updater.UpdateInfo
import dev.nucleusframework.updater.UpdateResult
import dev.nucleusframework.updater.UpdaterConfig
import dev.nucleusframework.updater.provider.GitHubProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Desktop [AppUpdater] implementation backed by Nucleus `updater-runtime`.
 */
public class NucleusAppUpdater(
    private val appDispatchers: AppDispatchers,
    private val updater: NucleusUpdater =
        NucleusUpdater(
            UpdaterConfig().apply {
                provider = GitHubProvider(owner = "Zenith-Anime", repo = "app")
                currentVersion = AppBuildInfo.VERSION_NAME
                allowPrerelease = AppBuildInfo.VERSION_NAME.contains("-")
            },
        ),
) : AppUpdater {
    private val logger = Logger.withTag("NucleusAppUpdater")
    private val scope = CoroutineScope(SupervisorJob() + appDispatchers.io)

    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    override val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    override val isSupported: Boolean
        get() = updater.isUpdateSupported()

    private var availableUpdate: UpdateInfo? = null
    private var downloadedInstaller: File? = null

    override fun checkForUpdates() {
        if (_state.value is AppUpdateState.Checking || _state.value is AppUpdateState.Downloading) return
        scope.launch {
            _state.value = AppUpdateState.Checking
            val result =
                try {
                    updater.checkForUpdates()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (ignored: Exception) {
                    logger.w(ignored) { "Update check failed" }
                    _state.value = AppUpdateState.Error(ignored.message ?: "Unknown error")
                    return@launch
                }
            when (result) {
                is UpdateResult.Available -> {
                    availableUpdate = result.info
                    downloadedInstaller = null
                    _state.value =
                        AppUpdateState.Available(
                            version = result.info.version,
                            releaseDate = result.info.releaseDate,
                        )
                }

                UpdateResult.NotAvailable -> {
                    availableUpdate = null
                    _state.value = AppUpdateState.UpToDate
                }

                is UpdateResult.Error -> {
                    logger.w(result.exception) { "Update check returned error" }
                    _state.value = AppUpdateState.Error(result.exception.message ?: "Update check failed")
                }
            }
        }
    }

    override fun downloadAndInstall() {
        val info = availableUpdate ?: return
        if (_state.value is AppUpdateState.Downloading) return
        scope.launch {
            try {
                var installerFile: File? = null
                updater.downloadUpdate(info).collect { progress ->
                    _state.value =
                        AppUpdateState.Downloading(
                            percent = progress.percent.toInt().coerceIn(0, 100),
                            bytesDownloaded = progress.bytesDownloaded,
                            totalBytes = progress.totalBytes,
                        )
                    progress.file?.let { installerFile = it }
                }
                val file = installerFile
                if (file != null && file.exists()) {
                    downloadedInstaller = file
                    _state.value = AppUpdateState.ReadyToInstall(info.version)
                } else {
                    _state.value = AppUpdateState.Error("Downloaded installer file is missing")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (ignored: Exception) {
                logger.e(ignored) { "Failed to download update" }
                _state.value = AppUpdateState.Error(ignored.message ?: "Download failed")
            }
        }
    }

    override fun installAndRestart() {
        val file = downloadedInstaller ?: return
        runCatching {
            updater.installAndRestart(file)
        }.onFailure { error ->
            logger.e(error) { "Failed to launch update installer" }
            _state.value = AppUpdateState.Error(error.message ?: "Install failed")
        }
    }
}
