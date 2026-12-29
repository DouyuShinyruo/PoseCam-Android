package com.posecam.app.data

import android.content.Context
import java.io.File

/** 拍摄元数据存储：filesDir/shots.tsv，一行一条 ShotRecord。 */
class ShotStore(context: Context) {

    private val file = File(context.filesDir, "shots.tsv")

    @Synchronized
    fun load(): List<ShotRecord> {
        if (!file.exists()) return emptyList()
        return try {
            file.readLines().mapNotNull { ShotRecord.decode(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun find(fileName: String): ShotRecord? = load().firstOrNull { it.fileName == fileName }

    @Synchronized
    fun upsert(record: ShotRecord) {
        save(load().filterNot { it.fileName == record.fileName } + record)
    }

    @Synchronized
    fun update(fileName: String, block: (ShotRecord) -> ShotRecord): ShotRecord {
        val list = load()
        val current = list.firstOrNull { it.fileName == fileName } ?: ShotRecord(fileName)
        val updated = block(current)
        save(list.filterNot { it.fileName == fileName } + updated)
        return updated
    }

    @Synchronized
    fun delete(fileName: String) {
        save(load().filterNot { it.fileName == fileName })
    }

    private fun save(list: List<ShotRecord>) {
        try {
            file.writeText(list.joinToString("\n") { it.encode() })
        } catch (e: Exception) {
            // 元数据写失败不影响照片本身
        }
    }
}
