package com.ineedmypills.zenith.data.torrent.engine.impl

import co.touchlab.kermit.Logger
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.alerts.AlertType
import com.frostwire.jlibtorrent.alerts.MetadataReceivedAlert
import com.frostwire.jlibtorrent.alerts.SaveResumeDataAlert
import com.ineedmypills.zenith.data.PlatformContext
import com.ineedmypills.zenith.data.cacheDir
import com.ineedmypills.zenith.data.local.dao.ZenithDownloadDao
import com.ineedmypills.zenith.data.torrent.TorrentCacheManager
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.di.BootstrapHttpClient
import com.ineedmypills.zenith.domain.model.TorrentMetrics
import com.ineedmypills.zenith.domain.model.TorrentPhase
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.TorrentClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject
import okio.FileSystem
import okio.Path
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

private const val LOG_TAG = "JLibtorrentClient"
private const val PIECE_BUCKETS = 64
private const val SPEED_MULTIPLIER_PERCENT = 100f

@AppScope
public class JLibtorrentClient
    @Inject
    constructor(
        private val context: PlatformContext,
        internal val cacheManager: TorrentCacheManager,
        private val httpClient: BootstrapHttpClient,
        private val appDispatchers: AppDispatchers,
        private val dao: ZenithDownloadDao? = null,
        internal val proxy: com.ineedmypills.zenith.data.torrent.proxy.StreamProxy,
    ) : TorrentClient {
        private var session: SessionManager? = null
        private var isSessionStarted = false

        internal var torrentHandle: TorrentHandle? = null
        internal var targetEpisode: Int = 1
        private var currentMagnetUri: String? = null
        private var currentInfoHash: String? = null
        private var lastResumeData: ByteArray? = null

        internal val mutableMetrics = MutableStateFlow(TorrentMetrics())
        override val metrics: StateFlow<TorrentMetrics> = mutableMetrics.asStateFlow()

        internal val mutableSelectedFileFlow = MutableStateFlow<Path?>(null)
        internal val mutableSelectedFilePathFlow = MutableStateFlow<String?>(null)
        override val selectedFilePathFlow: StateFlow<String?> = mutableSelectedFilePathFlow.asStateFlow()

        internal val mutableProxyUrl = MutableStateFlow<String?>(null)
        override val proxyUrl: StateFlow<String?> = mutableProxyUrl.asStateFlow()

        private var updateJob: Job? = null
        private var startJob: Job? = null
        internal val clientScope = CoroutineScope(SupervisorJob() + appDispatchers.io)
        private var isRunning = false

        private val alertListener =
            object : com.frostwire.jlibtorrent.AlertListener {
                override fun types(): IntArray? =
                    intArrayOf(
                        AlertType.METADATA_RECEIVED.swig(),
                        AlertType.STATE_CHANGED.swig(),
                        AlertType.BLOCK_FINISHED.swig(),
                        AlertType.SAVE_RESUME_DATA.swig(),
                        AlertType.SAVE_RESUME_DATA_FAILED.swig(),
                    )

                override fun alert(alert: com.frostwire.jlibtorrent.alerts.Alert<*>?) {
                    when (alert) {
                        is MetadataReceivedAlert -> {
                            val handle = alert.handle()
                            if (handle != null && handle.isValid) {
                                torrentHandle = handle
                                currentInfoHash = handle.infoHash()?.toHex()?.lowercase() ?: currentInfoHash
                                mutableMetrics.value = mutableMetrics.value.copy(phase = TorrentPhase.CONNECTING_PEERS)
                                selectAndPrioritizeFile(handle)
                            }
                        }

                        is SaveResumeDataAlert -> {
                            val bytes = TorrentResumeManager.extractResumeData(alert)
                            if (bytes != null) {
                                lastResumeData = bytes
                                val hash = alert
                                    .handle()
                                    ?.infoHash()
                                    ?.toHex()
                                    ?.lowercase() ?: currentInfoHash
                                if (hash != null) {
                                    clientScope.launch(appDispatchers.io) {
                                        dao?.insertTorrentResume(
                                            infoHash = hash,
                                            magnetUri = currentMagnetUri.orEmpty(),
                                            targetEpisode = targetEpisode.toLong(),
                                            resumeData = bytes,
                                            timestamp = Clock.System.now().toEpochMilliseconds(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

        @Synchronized
        private fun ensureSessionStarted(): SessionManager {
            val current = session
            if (current != null && isSessionStarted) return current
            runCatching {
                System.loadLibrary("jlibtorrent-2.0.12.7")
            }.onFailure {
                runCatching { System.loadLibrary("jlibtorrent") }.let { }
            }
            runCatching {
                FileSystem.SYSTEM.listOrNull(context.cacheDir)?.forEach { file ->
                    if (file.name.startsWith("jlibtorrent")) {
                        FileSystem.SYSTEM.delete(file, mustExist = false)
                    }
                }
            }.let { }
            val newSession = SessionManager()
            newSession.addListener(alertListener)
            newSession.start()
            session = newSession
            isSessionStarted = true
            return newSession
        }

        override fun start(
            magnetUri: String,
            targetEpisode: Int,
            resumeData: ByteArray?,
        ) {
            ensureSessionStarted()
            stop()
            this.targetEpisode = targetEpisode
            this.currentMagnetUri = magnetUri
            this.currentInfoHash = TorrentResumeManager.extractInfoHash(magnetUri)
            mutableMetrics.value = TorrentMetrics(phase = TorrentPhase.RESOLVING_METADATA)
            isRunning = true

            startJob =
                clientScope.launch {
                    try {
                        cacheManager.performCleanup()
                        val saveDir = cacheManager.getTorrentCacheDir()
                        if (!FileSystem.SYSTEM.exists(saveDir)) FileSystem.SYSTEM.createDirectories(saveDir)

                        val activeSession = ensureSessionStarted()
                        val effectiveResume =
                            resumeData ?: currentInfoHash?.let { dao?.getTorrentResume(it)?.resumeData }
                        val restored =
                            TorrentResumeManager.restoreTorrentHandle(magnetUri, saveDir, activeSession, effectiveResume)
                        val handle = restored ?: resolveHandle(magnetUri, saveDir, activeSession)
                        if (handle != null && handle.isValid) {
                            torrentHandle = handle
                            configureTorrentHandle(handle) {
                                mutableMetrics.value = mutableMetrics.value.copy(phase = TorrentPhase.CONNECTING_PEERS)
                                selectAndPrioritizeFile(handle)
                            }
                        }
                        startPolling()
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (ignored: Exception) {
                        Logger.withTag(LOG_TAG).e(ignored) { "Failed to start torrent" }
                        mutableMetrics.value = mutableMetrics.value.copy(phase = TorrentPhase.ERROR)
                    }
                }
        }

        private suspend fun resolveHandle(
            magnetUri: String,
            saveDir: Path,
            activeSession: SessionManager,
        ): TorrentHandle? {
            val inlineBytes = decodeDataTorrentUri(magnetUri)
            return when {
                inlineBytes != null -> resolveTorrentBytesHandle(activeSession, inlineBytes, saveDir)

                magnetUri.startsWith("http://") || magnetUri.startsWith("https://") ->
                    resolveTorrentFileHandle(httpClient, activeSession, magnetUri, saveDir)

                else -> resolveMagnetHandle(activeSession, magnetUri, saveDir)
            }
        }

        override fun isRangeDownloaded(
            fileOffset: Long,
            length: Long,
        ): Boolean = TorrentPrioritizer.isRangeDownloaded(torrentHandle, mutableSelectedFileFlow.value, fileOffset, length)

        override fun prioritizeRange(
            offset: Long,
            length: Long,
        ) {
            val handle = torrentHandle ?: return
            if (!handle.isValid) return
            val info = handle.torrentFile() ?: return
            val file = mutableSelectedFileFlow.value ?: return
            TorrentPrioritizer.prioritizeRange(handle, info, file, offset, length)
        }

        private fun startPolling() {
            updateJob?.cancel()
            updateJob =
                clientScope.launch {
                    while (isRunning) {
                        runCatching { pollStatus() }.let { }
                        delay(1.seconds)
                    }
                }
        }

        private fun pollStatus() {
            val handle = torrentHandle ?: return
            if (!handle.isValid) return
            val status = handle.status()
            val info = handle.torrentFile()
            val pieceMap = buildPieceMap(status, info, PIECE_BUCKETS)

            if (handle.needSaveResumeData()) {
                handle.saveResumeData(TorrentHandle.SAVE_INFO_DICT)
            }

            mutableMetrics.value =
                mutableMetrics.value.copy(
                    progress = status.progress() * SPEED_MULTIPLIER_PERCENT,
                    downloadSpeedBytesPerSec = status.downloadRate().toLong(),
                    uploadSpeedBytesPerSec = status.uploadRate().toLong(),
                    activePeers = status.numPeers(),
                    totalPeers = status.listPeers(),
                    pieceMap = pieceMap,
                    phase = if (status.isFinished) TorrentPhase.FINISHED else mutableMetrics.value.phase,
                )
        }

        override fun getSelectedFilePath(): String? = mutableSelectedFilePathFlow.value

        override fun getResumeData(): ByteArray? = lastResumeData

        override fun stop() {
            isRunning = false
            startJob?.cancel()
            startJob = null
            updateJob?.cancel()
            updateJob = null

            val activeSession = session
            torrentHandle?.let { handle ->
                runCatching {
                    if (handle.isValid && activeSession != null) {
                        handle.saveResumeData(TorrentHandle.SAVE_INFO_DICT)
                        handle.pause()
                        activeSession.remove(handle)
                    }
                }.let { }
            }
            torrentHandle = null
            mutableProxyUrl.value = null
            mutableSelectedFileFlow.value = null
            mutableSelectedFilePathFlow.value = null
            mutableMetrics.value = TorrentMetrics(phase = TorrentPhase.IDLE)
            proxy.stop()
        }

        override fun release() {
            stop()
            clientScope.cancel()
            val activeSession = session ?: return
            runCatching {
                activeSession.removeListener(alertListener)
                activeSession.stop()
            }.let { }
            session = null
            isSessionStarted = false
        }
    }
