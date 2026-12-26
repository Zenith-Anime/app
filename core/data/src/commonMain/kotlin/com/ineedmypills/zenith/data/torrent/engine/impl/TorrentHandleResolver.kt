package com.ineedmypills.zenith.data.torrent.engine.impl

import com.frostwire.jlibtorrent.AnnounceEntry
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.TorrentFlags
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.TorrentInfo
import com.frostwire.jlibtorrent.swig.error_code
import com.frostwire.jlibtorrent.swig.libtorrent
import com.ineedmypills.zenith.di.BootstrapHttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import okio.Path
import java.util.Base64

private const val DATA_TORRENT_PREFIX = "data:application/x-bittorrent;base64,"

internal fun decodeDataTorrentUri(uri: String): ByteArray? {
    if (!uri.startsWith(DATA_TORRENT_PREFIX, ignoreCase = true)) return null
    val encoded = uri.substring(DATA_TORRENT_PREFIX.length).trim()
    return runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()
}

internal val PUBLIC_TRACKERS =
    listOf(
        "udp://open.tracker.cl:1337/announce",
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://tracker.openbittorrent.com:6969/announce",
        "https://tracker.gbitt.info/announce",
    )

internal suspend fun resolveTorrentFileHandle(
    httpClient: BootstrapHttpClient,
    session: SessionManager,
    url: String,
    saveDir: Path,
): TorrentHandle? {
    val torrentBytes = httpClient.get(url).readRawBytes()
    return resolveTorrentBytesHandle(session, torrentBytes, saveDir)
}

internal fun resolveTorrentBytesHandle(
    session: SessionManager,
    torrentBytes: ByteArray,
    saveDir: Path,
): TorrentHandle? {
    val torrentInfo = TorrentInfo(torrentBytes)
    val existing = session.find(torrentInfo)
    if (existing != null && existing.isValid) {
        return existing
    }
    session.download(torrentInfo, saveDir.toFile())
    return session.find(torrentInfo)
}

internal fun resolveMagnetHandle(
    session: SessionManager,
    magnetUri: String,
    saveDir: Path,
): TorrentHandle? {
    val ec = error_code()
    val params = libtorrent.parse_magnet_uri(magnetUri, ec)
    params.save_path = saveDir.toString()
    val innerEc = error_code()
    val swigHandle = session.swig().add_torrent(params, innerEc)
    return if (swigHandle != null && swigHandle.is_valid) TorrentHandle(swigHandle) else null
}

internal fun configureTorrentHandle(
    handle: TorrentHandle,
    onReady: () -> Unit,
) {
    handle.setFlags(
        handle
            .flags()
            .or_(TorrentFlags.SEQUENTIAL_DOWNLOAD)
            .or_(TorrentFlags.AUTO_MANAGED),
    )
    if (handle.torrentFile()?.swig()?.priv() != true) {
        PUBLIC_TRACKERS.forEach { url -> handle.addTracker(AnnounceEntry(url)) }
    }
    handle.forceReannounce()
    if (handle.torrentFile() != null) {
        onReady()
    }
}
