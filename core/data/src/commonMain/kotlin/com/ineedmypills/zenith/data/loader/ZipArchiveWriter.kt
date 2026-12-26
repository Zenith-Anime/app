package com.ineedmypills.zenith.data.loader

import okio.Buffer

public class ZipArchiveWriter {
    private val entries = mutableMapOf<String, ByteArray>()

    public fun putEntry(
        name: String,
        data: ByteArray,
    ) {
        entries[name] = data
    }

    public fun toByteArray(): ByteArray {
        val buffer = Buffer()
        val entryMeta = entries.map { (name, data) -> writeLocalEntry(buffer, name, data) }
        val centralDirOffset = buffer.size
        entryMeta.forEach { writeCentralDirectoryHeader(buffer, it) }
        writeEndOfCentralDirectory(buffer, entryMeta.size, buffer.size - centralDirOffset, centralDirOffset)
        return buffer.readByteArray()
    }

    private fun writeLocalEntry(
        buffer: Buffer,
        name: String,
        data: ByteArray,
    ): EntryMetadata {
        val nameBytes = name.encodeToByteArray()
        val crc = Crc32.compute(data)
        val offset = buffer.size
        buffer.writeIntLe(0x04034b50)
        buffer.writeShortLe(20)
        buffer.writeShortLe(0x0800)
        buffer.writeShortLe(0)
        buffer.writeShortLe(0)
        buffer.writeShortLe(0x0021)
        buffer.writeIntLe(crc)
        buffer.writeIntLe(data.size)
        buffer.writeIntLe(data.size)
        buffer.writeShortLe(nameBytes.size)
        buffer.writeShortLe(0)
        buffer.write(nameBytes)
        buffer.write(data)
        return EntryMetadata(nameBytes, crc, data.size, offset)
    }

    private fun writeCentralDirectoryHeader(
        buffer: Buffer,
        meta: EntryMetadata,
    ) {
        buffer.writeIntLe(0x02014b50)
        buffer.writeShortLe(20)
        buffer.writeShortLe(20)
        buffer.writeShortLe(0x0800)
        buffer.writeShortLe(0)
        buffer.writeShortLe(0)
        buffer.writeShortLe(0x0021)
        buffer.writeIntLe(meta.crc)
        buffer.writeIntLe(meta.size)
        buffer.writeIntLe(meta.size)
        buffer.writeShortLe(meta.nameBytes.size)
        buffer.writeShortLe(0)
        buffer.writeShortLe(0)
        buffer.writeShortLe(0)
        buffer.writeShortLe(0)
        buffer.writeIntLe(0)
        buffer.writeIntLe(meta.offset.toInt())
        buffer.write(meta.nameBytes)
    }

    private fun writeEndOfCentralDirectory(
        buffer: Buffer,
        entryCount: Int,
        centralDirSize: Long,
        centralDirOffset: Long,
    ) {
        buffer.writeIntLe(0x06054b50)
        buffer.writeShortLe(0)
        buffer.writeShortLe(0)
        buffer.writeShortLe(entryCount)
        buffer.writeShortLe(entryCount)
        buffer.writeIntLe(centralDirSize.toInt())
        buffer.writeIntLe(centralDirOffset.toInt())
        buffer.writeShortLe(0)
    }

    private data class EntryMetadata(val nameBytes: ByteArray, val crc: Int, val size: Int, val offset: Long,)

    private object Crc32 {
        private val table = IntArray(256) { i ->
            var c = i
            repeat(8) {
                c = if ((c and 1) != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1
            }
            c
        }

        fun compute(bytes: ByteArray): Int {
            var crc = 0xFFFFFFFF.toInt()
            for (b in bytes) {
                val index = (crc xor b.toInt()) and 0xFF
                crc = (crc ushr 8) xor table[index]
            }
            return crc xor 0xFFFFFFFF.toInt()
        }
    }
}
