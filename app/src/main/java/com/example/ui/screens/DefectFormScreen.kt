package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.DefectCategoryPresets
import com.example.data.DefectDepartment
import com.example.data.DefectPriority
import com.example.data.DefectStatus
import com.example.data.HotelDefectEntity
import com.example.data.HotelSettings
import com.example.ui.DefectViewModel
import com.example.ui.components.FullScreenPhotoDialog
import com.example.ui.components.PhotoUploadCard
import kotlinx.coroutines.launch
import java.io.File

private enum class PhotoTargetSlot { BEFORE, AFTER }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DefectFormScreen(
    defectId: Long?,
    viewModel: DefectViewModel,
    settings: HotelSettings,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var existingEntity by remember { mutableStateOf<HotelDefectEntity?>(null) }
    var defectCode by remember { mutableStateOf("") }
    var roomOrArea by remember { mutableStateOf("") }
    var floorOrZone by remember { mutableStateOf("") }
    var department by remember { mutableStateOf(settings.defaultDepartment) }
    var category by remember { mutableStateOf(DefectCategoryPresets.items.first()) }
    var description by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(DefectPriority.MEDIUM.label) }
    var status by remember { mutableStateOf(DefectStatus.OPEN.label) }
    var reportedBy by remember { mutableStateOf(settings.defaultReporter) }
    var assignedPic by remember { mutableStateOf("") }
    var actionTaken by remember { mutableStateOf("") }
    var beforePhotoPath by remember { mutableStateOf<String?>(null) }
    var afterPhotoPath by remember { mutableStateOf<String?>(null) }

    var categoryDropdownExpanded by remember { mutableStateOf(false) }
    var previewPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }
    var roomError by remember { mutableStateOf(false) }
    var descError by remember { mutableStateOf(false) }

    // Pending camera capture tracking
    var activeSlot by remember { mutableStateOf(PhotoTargetSlot.BEFORE) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(defectId) {
        if (defectId != null && defectId > 0L) {
            val loaded = viewModel.getDefectOnce(defectId)
            if (loaded != null) {
                existingEntity = loaded
                defectCode = loaded.defectCode
                roomOrArea = loaded.roomOrArea
                floorOrZone = loaded.floorOrZone
                department = loaded.department
                category = loaded.category
                description = loaded.description
                priority = loaded.priority
                status = loaded.status
                reportedBy = loaded.reportedBy
                assignedPic = loaded.assignedPic
                actionTaken = loaded.actionTaken
                beforePhotoPath = loaded.beforePhotoPath
                afterPhotoPath = loaded.afterPhotoPath
            }
        } else {
            defectCode = viewModel.nextDefectCode()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val prefix = if (activeSlot == PhotoTargetSlot.BEFORE) "before" else "after"
                val savedPath = viewModel.importPhotoFromUri(uri, prefix)
                if (savedPath != null) {
                    if (activeSlot == PhotoTargetSlot.BEFORE) {
                        beforePhotoPath = savedPath
                    } else {
                        afterPhotoPath = savedPath
                    }
                } else {
                    snackbarHostState.showSnackbar("Gagal memproses foto yang dipilih.")
                }
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedFile = pendingCameraFile
        if (success && capturedFile != null) {
            scope.launch {
                val prefix = if (activeSlot == PhotoTargetSlot.BEFORE) "before" else "after"
                val savedPath = viewModel.saveCameraPhotoFile(capturedFile, prefix)
                if (savedPath != null) {
                    if (activeSlot == PhotoTargetSlot.BEFORE) {
                        beforePhotoPath = savedPath
                    } else {
                        afterPhotoPath = savedPath
                    }
                } else {
                    snackbarHostState.showSnackbar("Gagal menyimpan foto kamera.")
                }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (uri, file) = viewModel.createCameraOutputUri()
            pendingCameraUri = uri
            pendingCameraFile = file
            takePictureLauncher.launch(uri)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Izin kamera ditolak. Gunakan Galeri atau izinkan kamera di Pengaturan.")
            }
        }
    }

    fun launchCameraFor(slot: PhotoTargetSlot) {
        activeSlot = slot
        val hasCameraPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCameraPerm) {
            val (uri, file) = viewModel.createCameraOutputUri()
            pendingCameraUri = uri
            pendingCameraFile = file
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun launchGalleryFor(slot: PhotoTargetSlot) {
        activeSlot = slot
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existingEntity != null) "Edit ${existingEntity!!.defectCode}" else "Tambah Defect Baru"
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("form_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 6.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Button(
                        onClick = {
                            roomError = roomOrArea.isBlank()
                            descError = description.isBlank()
                            if (roomError || descError) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Mohon isi Lokasi/Kamar dan Deskripsi Kerusakan.")
                                }
                                return@Button
                            }
                            val entity = (existingEntity ?: HotelDefectEntity(
                                defectCode = defectCode,
                                roomOrArea = "",
                                description = ""
                            )).copy(
                                defectCode = defectCode.ifBlank { "BDH-001" },
                                roomOrArea = roomOrArea.trim(),
                                floorOrZone = floorOrZone.trim(),
                                department = department,
                                category = category,
                                description = description.trim(),
                                priority = priority,
                                status = status,
                                reportedBy = reportedBy.trim(),
                                assignedPic = assignedPic.trim(),
                                actionTaken = actionTaken.trim(),
                                beforePhotoPath = beforePhotoPath,
                                afterPhotoPath = afterPhotoPath
                            )
                            viewModel.saveDefect(entity, onSaved = onSaved)
                        },
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_defect_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan Defect")
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Defect Code & Room
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = defectCode,
                        onValueChange = { defectCode = it },
                        label = { Text("Kode") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.35f)
                            .testTag("input_defect_code")
                    )
                    OutlinedTextField(
                        value = roomOrArea,
                        onValueChange = {
                            roomOrArea = it
                            if (it.isNotBlank()) roomError = false
                        },
                        label = { Text("Lokasi / No. Kamar *") },
                        placeholder = { Text("Contoh: Kamar 305") },
                        isError = roomError,
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.65f)
                            .testTag("input_room_area")
                    )
                }

                // Quick Location Suggestions
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Kamar ", "Lobby", "Koridor Lt.", "Restoran", "Pool Area", "Meeting Room").forEach { preset ->
                        FilterChip(
                            selected = roomOrArea.startsWith(preset),
                            onClick = { roomOrArea = preset },
                            label = { Text(preset.trim()) }
                        )
                    }
                }

                OutlinedTextField(
                    value = floorOrZone,
                    onValueChange = { floorOrZone = it },
                    label = { Text("Lantai / Zona") },
                    placeholder = { Text("Contoh: Lantai 3 / Wing Barat") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_floor_zone")
                )

                // Department Chips
                Column {
                    Text(
                        text = "Departemen Penanggung Jawab",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DefectDepartment.entries.forEach { dept ->
                            FilterChip(
                                selected = department == dept.label,
                                onClick = { department = dept.label },
                                label = { Text(dept.label) },
                                modifier = Modifier.testTag("form_dept_${dept.shortCode.lowercase()}")
                            )
                        }
                    }
                }

                // Category Dropdown
                ExposedDropdownMenuBox(
                    expanded = categoryDropdownExpanded,
                    onExpandedChange = { categoryDropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Kategori Kerusakan") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryDropdownExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .testTag("input_category")
                    )
                    ExposedDropdownMenu(
                        expanded = categoryDropdownExpanded,
                        onDismissRequest = { categoryDropdownExpanded = false }
                    ) {
                        DefectCategoryPresets.items.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item) },
                                onClick = {
                                    category = item
                                    categoryDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                // Description
                OutlinedTextField(
                    value = description,
                    onValueChange = {
                        description = it
                        if (it.isNotBlank()) descError = false
                    },
                    label = { Text("Deskripsi Kerusakan / Temuan *") },
                    placeholder = { Text("Jelaskan detail masalah, misalnya: AC kamar bocor di sisi jendela...") },
                    isError = descError,
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_description")
                )

                // Priority
                Column {
                    Text(
                        text = "Prioritas",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DefectPriority.entries.forEach { prio ->
                            FilterChip(
                                selected = priority == prio.label,
                                onClick = { priority = prio.label },
                                label = { Text(prio.label) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("form_priority_${prio.name.lowercase()}")
                            )
                        }
                    }
                }

                // Status
                Column {
                    Text(
                        text = "Status Pekerjaan",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DefectStatus.entries.forEach { st ->
                            FilterChip(
                                selected = status == st.label,
                                onClick = { status = st.label },
                                label = { Text(st.label) },
                                modifier = Modifier.testTag("form_status_${st.name.lowercase()}")
                            )
                        }
                    }
                }

                // Photos: Before & After
                PhotoUploadCard(
                    title = "Foto Temuan (Before)",
                    subtitle = "Wajib/disarankan untuk bukti temuan awal di Excel",
                    photoPath = beforePhotoPath,
                    testTagPrefix = "before_photo",
                    onTakeCamera = { launchCameraFor(PhotoTargetSlot.BEFORE) },
                    onPickGallery = { launchGalleryFor(PhotoTargetSlot.BEFORE) },
                    onRemovePhoto = { beforePhotoPath = null },
                    onPreviewPhoto = { path -> previewPhoto = path to "$defectCode • Foto Temuan" }
                )

                PhotoUploadCard(
                    title = "Foto Perbaikan (After)",
                    subtitle = "Opsional — dokumentasi hasil sesudah diperbaiki",
                    photoPath = afterPhotoPath,
                    testTagPrefix = "after_photo",
                    onTakeCamera = { launchCameraFor(PhotoTargetSlot.AFTER) },
                    onPickGallery = { launchGalleryFor(PhotoTargetSlot.AFTER) },
                    onRemovePhoto = { afterPhotoPath = null },
                    onPreviewPhoto = { path -> previewPhoto = path to "$defectCode • Foto Perbaikan" }
                )

                // Reporter, PIC & Action Taken
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = reportedBy,
                        onValueChange = { reportedBy = it },
                        label = { Text("Pelapor") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_reported_by")
                    )
                    OutlinedTextField(
                        value = assignedPic,
                        onValueChange = { assignedPic = it },
                        label = { Text("PIC / Teknisi") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_assigned_pic")
                    )
                }

                OutlinedTextField(
                    value = actionTaken,
                    onValueChange = { actionTaken = it },
                    label = { Text("Tindakan / Catatan Perbaikan") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_action_taken")
                )

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    previewPhoto?.let { (path, title) ->
        FullScreenPhotoDialog(
            photoPath = path,
            title = title,
            onDismiss = { previewPhoto = null }
        )
    }
}
