package com.ineedmypills.zenith.data.sync

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.domain.model.SyncBundleCodec
import com.ineedmypills.zenith.domain.model.ZenithSyncBundle
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import me.tatarka.inject.annotations.Inject
import okio.IOException

private const val MAX_SYNC_BUNDLE_BYTES = 256L * 1024 * 1024

@Inject
public class DefaultSyncBundleCodec(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    },
) : SyncBundleCodec {
    private val logger = Logger.withTag("SyncBundleCodec")

    override fun encode(bundle: ZenithSyncBundle): ByteArray {
        val jsonString = json.encodeToString(ZenithSyncBundle.serializer(), bundle)
        val rawBytes = jsonString.encodeToByteArray()
        return GzipCompression.compress(rawBytes)
    }

    override fun decode(compressedBytes: ByteArray): Either<DomainError, ZenithSyncBundle> =
        try {
            if (compressedBytes.isEmpty()) {
                DomainError.Parsing("Empty sync bundle payload").left()
            } else if (compressedBytes.size > MAX_SYNC_BUNDLE_BYTES) {
                DomainError.Storage("Google Drive sync bundle exceeds the 256 MiB compressed size limit").left()
            } else {
                val decompressedBytes = GzipCompression.decompress(compressedBytes, MAX_SYNC_BUNDLE_BYTES)
                val jsonString = decompressedBytes.decodeToString()
                json.decodeFromString(ZenithSyncBundle.serializer(), jsonString).right()
            }
        } catch (e: IOException) {
            logger.e(e) { "Failed to decode and decompress ZenithSyncBundle" }
            DomainError.Parsing("Failed to decompress sync bundle: ${e.message.orEmpty()}", e).left()
        } catch (e: SerializationException) {
            logger.e(e) { "Failed to decode and decompress ZenithSyncBundle" }
            DomainError.Parsing("Failed to decompress sync bundle: ${e.message.orEmpty()}", e).left()
        } catch (e: IllegalArgumentException) {
            logger.e(e) { "Failed to decode and decompress ZenithSyncBundle" }
            DomainError.Parsing("Failed to decompress sync bundle: ${e.message.orEmpty()}", e).left()
        } catch (e: IllegalStateException) {
            logger.e(e) { "Failed to decode and decompress ZenithSyncBundle" }
            DomainError.Parsing("Failed to decompress sync bundle: ${e.message.orEmpty()}", e).left()
        }
}
