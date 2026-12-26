package com.ineedmypills.zenith.domain.model

public data class BookmarkImportState(
    val status: Status = Status.IDLE,
    val progress: Float = 0f,
    val current: Int = 0,
    val total: Int = 0,
    val currentAnimeName: String = "",
    val fileName: String? = null,
    val sourceName: String? = null,
    val fileBytes: ByteArray? = null,
    val fileExtension: String? = null,
    val report: BookmarkImportReport? = null,
    val error: String? = null,
) {
    public enum class Status {
        IDLE,
        IMPORTING,
        COMPLETED,
        ERROR,
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BookmarkImportState) return false
        return hasSameProgress(other) &&
            hasSameSource(other) &&
            report == other.report &&
            error == other.error &&
            fileBytes.contentEquals(other.fileBytes)
    }

    private fun hasSameProgress(other: BookmarkImportState): Boolean =
        status == other.status &&
            progress == other.progress &&
            current == other.current &&
            total == other.total &&
            currentAnimeName == other.currentAnimeName

    private fun hasSameSource(other: BookmarkImportState): Boolean =
        fileName == other.fileName &&
            sourceName == other.sourceName &&
            fileExtension == other.fileExtension

    override fun hashCode(): Int {
        var result = status.hashCode()
        result = 31 * result + progress.hashCode()
        result = 31 * result + current
        result = 31 * result + total
        result = 31 * result + currentAnimeName.hashCode()
        result = 31 * result + (fileName?.hashCode() ?: 0)
        result = 31 * result + (sourceName?.hashCode() ?: 0)
        result = 31 * result + (fileBytes?.contentHashCode() ?: 0)
        result = 31 * result + (fileExtension?.hashCode() ?: 0)
        result = 31 * result + (report?.hashCode() ?: 0)
        result = 31 * result + (error?.hashCode() ?: 0)
        return result
    }
}
