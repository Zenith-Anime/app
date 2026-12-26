package com.ineedmypills.zenith.data.repository

import com.ineedmypills.zenith.data.PlatformContext
import com.ineedmypills.zenith.data.downloadsDir
import com.ineedmypills.zenith.domain.repository.ReportExportRepository
import kotlinx.coroutines.CancellationException
import me.tatarka.inject.annotations.Inject
import okio.FileSystem
import okio.IOException

@Inject
public class DefaultReportExportRepositoryImpl(
    private val context: PlatformContext,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) : ReportExportRepository {
    override suspend fun exportReport(
        fileName: String,
        content: String,
        mimeType: String,
    ): String? =
        try {
            val targetDir = context.downloadsDir
            fileSystem.createDirectories(targetDir)
            val targetFile = targetDir / fileName
            fileSystem.write(targetFile) {
                writeUtf8(content)
            }
            @Suppress("NullableToStringCall") // human-approved-suppress: okio.Path operator / returns non-null Path
            targetFile.toString()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            logExportFailure(e)
            null
        } catch (e: IllegalArgumentException) {
            logExportFailure(e)
            null
        } catch (e: IllegalStateException) {
            logExportFailure(e)
            null
        }

    private fun logExportFailure(e: Throwable) {
        co.touchlab.kermit.Logger
            .withTag("ReportExporter")
            .e(e) { "Failed exporting report to file" }
    }
}
