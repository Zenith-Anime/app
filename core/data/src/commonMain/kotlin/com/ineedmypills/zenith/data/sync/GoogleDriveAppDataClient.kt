package com.ineedmypills.zenith.data.sync

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.FileListResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import me.tatarka.inject.annotations.Inject
import okio.IOException

@Inject
public class GoogleDriveAppDataClient(
    private val httpClient: HttpClient,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    },
) {
    private val logger = Logger.withTag("GoogleDriveAppDataClient")

    public suspend fun findFileId(
        token: String,
        name: String
    ): String? =
        executeDriveCall("Failed to find file '$name' in appDataFolder", default = null) {
            val response = httpClient.get("https://www.googleapis.com/drive/v3/files") {
                header(HttpHeaders.Authorization, "Bearer $token")
                url {
                    parameters.append("spaces", "appDataFolder")
                    parameters.append("q", "name = '$name' and trashed = false")
                    parameters.append("fields", "files(id, name)")
                }
            }
            if (!response.status.isSuccess()) return@executeDriveCall null
            val fileList: FileListResponse = json.decodeFromString(response.bodyAsText())
            fileList.files.firstOrNull()?.id
        }

    public suspend fun readFileBytes(
        token: String,
        fileId: String
    ): ByteArray? =
        executeDriveCall("Failed to read file $fileId from Drive", default = null) {
            val response = httpClient.get("https://www.googleapis.com/drive/v3/files/$fileId?alt=media") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }
            if (response.status.isSuccess()) response.body<ByteArray>() else null
        }

    public suspend fun createFile(
        token: String,
        name: String,
        bytes: ByteArray,
        mimeType: String = "application/octet-stream",
    ): Boolean =
        executeDriveCall("Failed to create file '$name' in appDataFolder", default = false) {
            val boundary = "zenith_sync_boundary_98765"
            val metadata = """{"name": "$name", "parents": ["appDataFolder"]}"""
            val metadataHeader = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n"
            val contentHeader = "--$boundary\r\nContent-Type: $mimeType\r\n\r\n"
            val footer = "\r\n--$boundary--"

            val fullBody = metadataHeader.encodeToByteArray() +
                contentHeader.encodeToByteArray() +
                bytes +
                footer.encodeToByteArray()

            val response = httpClient.post("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.parse("multipart/related; boundary=$boundary"))
                setBody(fullBody)
            }
            response.status.isSuccess()
        }

    public suspend fun updateFile(
        token: String,
        fileId: String,
        bytes: ByteArray,
        mimeType: String = "application/octet-stream",
    ): Boolean =
        executeDriveCall("Failed to update file $fileId in appDataFolder", default = false) {
            val response =
                httpClient.patch("https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.parse(mimeType))
                setBody(bytes)
            }
            response.status.isSuccess()
        }

    public suspend fun createFileText(
        token: String,
        name: String,
        content: String,
    ): Boolean =
        executeDriveCall("Failed to create text file '$name' in appDataFolder", default = false) {
            val boundary = "foo_bar_baz"
            val metadata = """{"name": "$name", "parents": ["appDataFolder"]}"""
            val bodyStr =
                "--$boundary\r\n" +
                    "Content-Type: application/json; charset=UTF-8\r\n\r\n" +
                    "$metadata\r\n" +
                    "--$boundary\r\n" +
                    "Content-Type: application/json\r\n\r\n" +
                    "$content\r\n" +
                    "--$boundary--"

            val response = httpClient.post("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.parse("multipart/related; boundary=$boundary"))
                setBody(bodyStr)
            }
            response.status.isSuccess()
        }

    public suspend fun updateFileText(
        token: String,
        fileId: String,
        content: String,
    ): Boolean =
        executeDriveCall("Failed to update text file $fileId in appDataFolder", default = false) {
            val response =
                httpClient.patch("https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(content)
            }
            response.status.isSuccess()
        }

    public suspend fun deleteFile(
        token: String,
        fileId: String
    ): Boolean =
        executeDriveCall("Failed to delete file $fileId from appDataFolder", default = false) {
            val response = httpClient.delete("https://www.googleapis.com/drive/v3/files/$fileId") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }
            response.status.isSuccess()
        }

    private suspend inline fun <T> executeDriveCall(
        errorMessage: String,
        default: T,
        block: suspend () -> T,
    ): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            logger.e(e) { errorMessage }
            default
        } catch (e: SerializationException) {
            logger.e(e) { errorMessage }
            default
        } catch (e: ResponseException) {
            logger.e(e) { errorMessage }
            default
        } catch (e: IllegalArgumentException) {
            logger.e(e) { errorMessage }
            default
        } catch (e: IllegalStateException) {
            logger.e(e) { errorMessage }
            default
        }
}
