package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DefectDao {
    @Query("SELECT * FROM hotel_defects ORDER BY updatedAt DESC")
    fun observeAllDefects(): Flow<List<HotelDefectEntity>>

    @Query("SELECT * FROM hotel_defects WHERE id = :id LIMIT 1")
    fun observeDefectById(id: Long): Flow<HotelDefectEntity?>

    @Query("SELECT * FROM hotel_defects ORDER BY createdAt ASC")
    suspend fun getAllDefectsOnce(): List<HotelDefectEntity>

    @Query("SELECT * FROM hotel_defects WHERE id = :id LIMIT 1")
    suspend fun getDefectByIdOnce(id: Long): HotelDefectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDefect(defect: HotelDefectEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllDefects(defects: List<HotelDefectEntity>)

    @Update
    suspend fun updateDefect(defect: HotelDefectEntity)

    @Query("DELETE FROM hotel_defects WHERE id = :id")
    suspend fun deleteDefectById(id: Long)

    @Query("DELETE FROM hotel_defects")
    suspend fun deleteAllDefects()

    @Query("SELECT COUNT(*) FROM hotel_defects")
    suspend fun countDefects(): Int
}
