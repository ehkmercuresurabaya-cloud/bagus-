package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.DefectDepartment
import com.example.data.DefectPriority
import com.example.data.DefectStatus
import com.example.data.ExcelXlsxManager
import com.example.data.HotelDefectEntity
import com.example.data.PhotoStorageManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Bagus Defect Hotel", appName)
    }

    @Test
    fun `excel export and import round trip preserves defects and embedded photos`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val photoManager = PhotoStorageManager(context)
        val excelManager = ExcelXlsxManager(context, photoManager)

        // Create real JPEG test photos
        val beforeFile = File(context.cacheDir, "test_before.jpg")
        val afterFile = File(context.cacheDir, "test_after.jpg")
        createSampleJpeg(beforeFile, Color.RED)
        createSampleJpeg(afterFile, Color.GREEN)

        val defects = listOf(
            HotelDefectEntity(
                id = 1L,
                defectCode = "BDH-001",
                roomOrArea = "Kamar 308",
                floorOrZone = "Lantai 3",
                department = DefectDepartment.ENGINEERING.label,
                category = "AC / HVAC",
                description = "AC bocor dan suara berisik",
                priority = DefectPriority.URGENT.label,
                status = DefectStatus.IN_PROGRESS.label,
                reportedBy = "Inspector Rani",
                assignedPic = "Teknisi Andi",
                actionTaken = "Bersihkan saluran pembuangan",
                beforePhotoPath = beforeFile.absolutePath,
                afterPhotoPath = afterFile.absolutePath
            ),
            HotelDefectEntity(
                id = 2L,
                defectCode = "BDH-002",
                roomOrArea = "Lobby Utama",
                floorOrZone = "Ground Floor",
                department = DefectDepartment.HOUSEKEEPING.label,
                category = "Flooring & Carpet",
                description = "Noda kopi di karpet dekat resepsionis",
                priority = DefectPriority.MEDIUM.label,
                status = DefectStatus.OPEN.label,
                reportedBy = "FO Duty",
                assignedPic = "HK Team",
                actionTaken = "",
                beforePhotoPath = beforeFile.absolutePath,
                afterPhotoPath = null
            )
        )

        val outStream = ByteArrayOutputStream()
        val embeddedCount = excelManager.writeWorkbook(outStream, defects, "Grand Bagus Hotel")
        assertEquals(3, embeddedCount)

        val xlsxBytes = outStream.toByteArray()
        assertTrue(xlsxBytes.isNotEmpty())

        val preview = excelManager.parseWorkbookStream(
            ByteArrayInputStream(xlsxBytes),
            "test_export.xlsx"
        )
        assertEquals(2, preview.drafts.size)
        assertEquals(3, preview.photoCount)

        val first = preview.drafts[0]
        assertEquals("BDH-001", first.defectCode)
        assertEquals("Kamar 308", first.roomOrArea)
        assertEquals("Lantai 3", first.floorOrZone)
        assertEquals(DefectDepartment.ENGINEERING.label, first.department)
        assertEquals("AC bocor dan suara berisik", first.description)
        assertEquals(DefectPriority.URGENT.label, first.priority)
        assertEquals(DefectStatus.IN_PROGRESS.label, first.status)
        assertNotNull(first.beforePhotoBytes)
        assertNotNull(first.afterPhotoBytes)

        val second = preview.drafts[1]
        assertEquals("BDH-002", second.defectCode)
        assertEquals("Lobby Utama", second.roomOrArea)
        assertNotNull(second.beforePhotoBytes)
        assertEquals(null, second.afterPhotoBytes)

        // Verify Room persistence of materialized entities
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val entities = excelManager.materializeDrafts(preview.drafts)
        db.defectDao().insertAllDefects(entities)
        val stored = db.defectDao().getAllDefectsOnce()
        assertEquals(2, stored.size)
        assertTrue(File(stored[0].beforePhotoPath!!).exists())
        assertTrue(File(stored[0].afterPhotoPath!!).exists())
        db.close()
    }

    private fun createSampleJpeg(target: File, color: Int) {
        val bmp = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        FileOutputStream(target).use { fos ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, fos)
        }
        bmp.recycle()
    }
}
