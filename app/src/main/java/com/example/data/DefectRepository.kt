package com.example.data

import kotlinx.coroutines.flow.Flow
import java.util.Locale

class DefectRepository(
    private val dao: DefectDao,
    private val photoManager: PhotoStorageManager
) {
    val allDefects: Flow<List<HotelDefectEntity>> = dao.observeAllDefects()

    fun observeDefect(id: Long): Flow<HotelDefectEntity?> = dao.observeDefectById(id)

    suspend fun getAllDefectsOnce(): List<HotelDefectEntity> = dao.getAllDefectsOnce()

    suspend fun getDefectOnce(id: Long): HotelDefectEntity? = dao.getDefectByIdOnce(id)

    suspend fun nextDefectCode(): String {
        val existing = dao.getAllDefectsOnce()
        val maxNum = existing.mapNotNull { item ->
            val digits = item.defectCode.substringAfterLast("-", "").toIntOrNull()
            digits
        }.maxOrNull() ?: 0
        return String.format(Locale.US, "BDH-%03d", maxNum + 1)
    }

    suspend fun saveDefect(defect: HotelDefectEntity): Long {
        val now = System.currentTimeMillis()
        val statusEnum = DefectStatus.fromString(defect.status)
        val resolvedTimestamp = when {
            statusEnum == DefectStatus.RESOLVED || statusEnum == DefectStatus.VERIFIED ->
                defect.resolvedAt ?: now
            else -> null
        }

        val normalized = if (defect.id == 0L) {
            val code = defect.defectCode.ifBlank { nextDefectCode() }
            defect.copy(
                defectCode = code,
                createdAt = now,
                updatedAt = now,
                resolvedAt = resolvedTimestamp
            )
        } else {
            defect.copy(
                updatedAt = now,
                resolvedAt = resolvedTimestamp
            )
        }
        return dao.insertDefect(normalized)
    }

    suspend fun updateStatusQuick(defect: HotelDefectEntity, newStatus: DefectStatus) {
        val now = System.currentTimeMillis()
        val resolvedAt = if (newStatus == DefectStatus.RESOLVED || newStatus == DefectStatus.VERIFIED) {
            defect.resolvedAt ?: now
        } else {
            null
        }
        dao.updateDefect(
            defect.copy(
                status = newStatus.label,
                updatedAt = now,
                resolvedAt = resolvedAt
            )
        )
    }

    suspend fun deleteDefect(defect: HotelDefectEntity) {
        photoManager.deletePhotoIfManaged(defect.beforePhotoPath)
        photoManager.deletePhotoIfManaged(defect.afterPhotoPath)
        dao.deleteDefectById(defect.id)
    }

    suspend fun importDefects(
        imported: List<HotelDefectEntity>,
        replaceExisting: Boolean
    ) {
        if (replaceExisting) {
            val old = dao.getAllDefectsOnce()
            val newPhotoPaths = imported.flatMap { listOfNotNull(it.beforePhotoPath, it.afterPhotoPath) }.toSet()
            old.forEach { oldItem ->
                if (oldItem.beforePhotoPath !in newPhotoPaths) {
                    photoManager.deletePhotoIfManaged(oldItem.beforePhotoPath)
                }
                if (oldItem.afterPhotoPath !in newPhotoPaths) {
                    photoManager.deletePhotoIfManaged(oldItem.afterPhotoPath)
                }
            }
            dao.deleteAllDefects()
        }
        if (imported.isNotEmpty()) {
            dao.insertAllDefects(imported)
        }
    }

    suspend fun clearAll() {
        val old = dao.getAllDefectsOnce()
        old.forEach {
            photoManager.deletePhotoIfManaged(it.beforePhotoPath)
            photoManager.deletePhotoIfManaged(it.afterPhotoPath)
        }
        dao.deleteAllDefects()
    }
}
