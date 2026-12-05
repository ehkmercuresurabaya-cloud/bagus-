package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.DefectDepartment
import com.example.data.DefectStatus
import com.example.data.HotelDefectEntity
import com.example.data.HotelSettings
import com.example.ui.DefectFilterState
import com.example.ui.DefectSummaryStats
import com.example.ui.components.DepartmentBadge
import com.example.ui.components.FullScreenPhotoDialog
import com.example.ui.components.PriorityBadge
import com.example.ui.components.StatusBadge
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DefectListScreen(
    defects: List<HotelDefectEntity>,
    totalUnfilteredCount: Int,
    stats: DefectSummaryStats,
    filterState: DefectFilterState,
    settings: HotelSettings,
    onSearchChange: (String) -> Unit,
    onStatusFilterChange: (DefectStatus?) -> Unit,
    onDepartmentFilterChange: (DefectDepartment?) -> Unit,
    onClearFilters: () -> Unit,
    onDefectClick: (Long) -> Unit,
    onQuickAdvanceStatus: (HotelDefectEntity, DefectStatus) -> Unit,
    onAddClick: () -> Unit,
    onGoToExcel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var previewPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .testTag("defect_list_lazy_column"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hospitality Hero & KPI Banner
            item(key = "hero_banner") {
                HotelOpsHeaderCard(
                    settings = settings,
                    stats = stats,
                    onGoToExcel = onGoToExcel
                )
            }

            // Search Bar
            item(key = "search_bar") {
                OutlinedTextField(
                    value = filterState.query,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("defect_search_input"),
                    placeholder = { Text("Cari kamar, kode BDH, kerusakan, atau PIC...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Cari defect"
                        )
                    },
                    trailingIcon = {
                        if (filterState.query.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.testTag("clear_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Clear,
                                    contentDescription = "Hapus pencarian"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }

            // Status Filter Chips
            item(key = "status_filters") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        FilterChip(
                            selected = filterState.statusFilter == null,
                            onClick = { onStatusFilterChange(null) },
                            label = { Text("Semua (${stats.total})") },
                            modifier = Modifier.testTag("filter_status_all")
                        )
                    }
                    items(DefectStatus.entries) { status ->
                        FilterChip(
                            selected = filterState.statusFilter == status,
                            onClick = {
                                onStatusFilterChange(
                                    if (filterState.statusFilter == status) null else status
                                )
                            },
                            label = { Text(status.label) },
                            modifier = Modifier.testTag("filter_status_${status.name.lowercase()}")
                        )
                    }
                }
            }

            // Department Filter Chips
            item(key = "dept_filters") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(DefectDepartment.entries) { dept ->
                        val selected = filterState.departmentFilter == dept
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onDepartmentFilterChange(if (selected) null else dept)
                            },
                            label = { Text(dept.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.testTag("filter_dept_${dept.shortCode.lowercase()}")
                        )
                    }
                }
            }

            // Active Filter Notice
            if (filterState.query.isNotBlank() ||
                filterState.statusFilter != null ||
                filterState.departmentFilter != null
            ) {
                item(key = "active_filter_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Menampilkan ${defects.size} dari $totalUnfilteredCount temuan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onClearFilters,
                            modifier = Modifier.testTag("reset_filters_button")
                        ) {
                            Text("Reset Filter")
                        }
                    }
                }
            }

            // Empty State or Defect Cards
            if (defects.isEmpty()) {
                item(key = "empty_state") {
                    EmptyDefectsCard(
                        hasAnyData = totalUnfilteredCount > 0,
                        onAddClick = onAddClick,
                        onGoToExcel = onGoToExcel,
                        onClearFilters = onClearFilters
                    )
                }
            } else {
                items(defects, key = { it.id }) { defect ->
                    DefectItemCard(
                        defect = defect,
                        onClick = { onDefectClick(defect.id) },
                        onPreviewPhoto = { path, label -> previewPhoto = path to label },
                        onQuickAdvanceStatus = onQuickAdvanceStatus
                    )
                }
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

@Composable
private fun HotelOpsHeaderCard(
    settings: HotelSettings,
    stats: DefectSummaryStats,
    onGoToExcel: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primary,
        tonalElevation = 4.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_hotel_banner_1796469959906),
                contentDescription = stringResource(id = R.string.cd_hotel_banner),
                contentScale = ContentScale.Crop,
                alpha = 0.24f,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.96f)
                            )
                        )
                    )
            )

            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "BAGUS DEFECT HOTEL",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Apartment,
                                contentDescription = null,
                                tint = Color(0xFFE6BE6B),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = settings.hotelName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = CircleShape
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudOff,
                                contentDescription = null,
                                tint = Color(0xFFE6BE6B),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Offline Ready",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KpiMiniTile(
                        label = "Open",
                        value = stats.openCount.toString(),
                        accent = Color(0xFFFFB4AB),
                        modifier = Modifier.weight(1f)
                    )
                    KpiMiniTile(
                        label = "Proses",
                        value = stats.inProgressCount.toString(),
                        accent = Color(0xFFFFD180),
                        modifier = Modifier.weight(1f)
                    )
                    KpiMiniTile(
                        label = "Selesai",
                        value = stats.resolvedCount.toString(),
                        accent = Color(0xFF9DF2B6),
                        modifier = Modifier.weight(1f)
                    )
                    KpiMiniTile(
                        label = "Foto",
                        value = stats.totalPhotos.toString(),
                        accent = Color(0xFFE6BE6B),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    onClick = onGoToExcel,
                    color = Color.White.copy(alpha = 0.13f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("banner_excel_shortcut")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TableView,
                                contentDescription = null,
                                tint = Color(0xFFE6BE6B),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Impor & Ekspor Foto MS Excel (.xlsx)",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ArrowForward,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiMiniTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.1f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun DefectItemCard(
    defect: HotelDefectEntity,
    onClick: () -> Unit,
    onPreviewPhoto: (String, String) -> Unit,
    onQuickAdvanceStatus: (HotelDefectEntity, DefectStatus) -> Unit
) {
    val dateStr = remember(defect.createdAt) {
        SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(defect.createdAt))
    }
    val hasBefore = !defect.beforePhotoPath.isNullOrBlank() && File(defect.beforePhotoPath).exists()
    val hasAfter = !defect.afterPhotoPath.isNullOrBlank() && File(defect.afterPhotoPath).exists()
    val status = DefectStatus.fromString(defect.status)
    val nextStatus = when (status) {
        DefectStatus.OPEN -> DefectStatus.IN_PROGRESS
        DefectStatus.IN_PROGRESS -> DefectStatus.RESOLVED
        DefectStatus.RESOLVED -> DefectStatus.VERIFIED
        DefectStatus.VERIFIED -> null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("defect_card_${defect.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Top Row: Code, Room, Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = defect.defectCode,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = defect.roomOrArea,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (defect.floorOrZone.isNotBlank() || defect.category.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = listOfNotNull(
                        defect.floorOrZone.takeIf { it.isNotBlank() },
                        defect.category.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Description + Photo Thumbnails
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = defect.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (hasBefore || hasAfter) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (hasBefore && defect.beforePhotoPath != null) {
                            PhotoThumbBox(
                                path = defect.beforePhotoPath,
                                badge = "Before",
                                onClick = {
                                    onPreviewPhoto(
                                        defect.beforePhotoPath,
                                        "${defect.defectCode} • Foto Temuan"
                                    )
                                }
                            )
                        }
                        if (hasAfter && defect.afterPhotoPath != null) {
                            PhotoThumbBox(
                                path = defect.afterPhotoPath,
                                badge = "After",
                                onClick = {
                                    onPreviewPhoto(
                                        defect.afterPhotoPath,
                                        "${defect.defectCode} • Foto Perbaikan"
                                    )
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Badges + Quick Action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    PriorityBadge(defect.priority)
                    StatusBadge(defect.status)
                    DepartmentBadge(defect.department)
                }

                AnimatedVisibility(visible = nextStatus != null) {
                    if (nextStatus != null) {
                        TextButton(
                            onClick = { onQuickAdvanceStatus(defect, nextStatus) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("quick_advance_${defect.id}")
                        ) {
                            Text(
                                text = "→ ${nextStatus.label}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoThumbBox(
    path: String,
    badge: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(62.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = File(path),
            contentDescription = badge,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }
    }
}

@Composable
private fun EmptyDefectsCard(
    hasAnyData: Boolean,
    onAddClick: () -> Unit,
    onGoToExcel: () -> Unit,
    onClearFilters: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (hasAnyData) Icons.Filled.Search else Icons.Filled.FactCheck,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (hasAnyData) "Tidak ada defect yang cocok" else "Belum ada catatan defect hotel",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasAnyData) {
                    "Coba ubah kata kunci pencarian atau reset filter status/departemen."
                } else {
                    "Mulai catat temuan inspeksi kamar & area hotel lengkap dengan foto kamera/galeri, atau impor file MS Excel (.xlsx)."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(18.dp))
            if (hasAnyData) {
                Button(
                    onClick = onClearFilters,
                    modifier = Modifier.testTag("empty_reset_filter_button")
                ) {
                    Text("Reset Filter")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onAddClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("empty_add_defect_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tambah Defect")
                    }
                    OutlinedButton(
                        onClick = onGoToExcel,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("empty_import_excel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FileUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Impor Excel")
                    }
                }
            }
        }
    }
}
