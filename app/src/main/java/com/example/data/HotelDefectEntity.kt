package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "hotel_defects")
data class HotelDefectEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val defectCode: String,
    val roomOrArea: String,
    val floorOrZone: String = "",
    val department: String = DefectDepartment.ENGINEERING.label,
    val category: String = DefectCategoryPresets.items.first(),
    val description: String,
    val priority: String = DefectPriority.MEDIUM.label,
    val status: String = DefectStatus.OPEN.label,
    val reportedBy: String = "",
    val assignedPic: String = "",
    val actionTaken: String = "",
    val beforePhotoPath: String? = null,
    val afterPhotoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val resolvedAt: Long? = null
)
