package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TableView
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.DefectViewModel
import com.example.ui.screens.DefectDetailScreen
import com.example.ui.screens.DefectFormScreen
import com.example.ui.screens.DefectListScreen
import com.example.ui.screens.ExcelCenterScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BagusDefectHotelTheme

object AppRoutes {
    const val DEFECTS = "defects"
    const val EXCEL = "excel"
    const val SETTINGS = "settings"
    const val DETAIL = "defect_detail/{defectId}"
    const val FORM_NEW = "defect_form"
    const val FORM_EDIT = "defect_form/{defectId}"

    fun detail(id: Long) = "defect_detail/$id"
    fun formEdit(id: Long) = "defect_form/$id"
}

private data class TopTabItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BagusDefectHotelTheme {
                BagusDefectHotelApp()
            }
        }
    }
}

@Composable
fun BagusDefectHotelApp(
    viewModel: DefectViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppRoutes.DEFECTS

    val allDefects by viewModel.allDefects.collectAsStateWithLifecycle()
    val filteredDefects by viewModel.filteredDefects.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val stats by viewModel.summaryStats.collectAsStateWithLifecycle()
    val settings by viewModel.hotelSettings.collectAsStateWithLifecycle()
    val excelState by viewModel.excelState.collectAsStateWithLifecycle()

    val tabs = listOf(
        TopTabItem(
            route = AppRoutes.DEFECTS,
            label = "Defect List",
            selectedIcon = Icons.Filled.FactCheck,
            unselectedIcon = Icons.Outlined.FactCheck,
            testTag = "nav_tab_defects"
        ),
        TopTabItem(
            route = AppRoutes.EXCEL,
            label = "Excel (.xlsx)",
            selectedIcon = Icons.Filled.TableView,
            unselectedIcon = Icons.Outlined.TableView,
            testTag = "nav_tab_excel"
        ),
        TopTabItem(
            route = AppRoutes.SETTINGS,
            label = "Pengaturan",
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            testTag = "nav_tab_settings"
        )
    )

    val showTopLevelNav = currentRoute in setOf(
        AppRoutes.DEFECTS,
        AppRoutes.EXCEL,
        AppRoutes.SETTINGS
    )

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentRoute == AppRoutes.DEFECTS) {
                    ExtendedFloatingActionButton(
                        onClick = { navController.navigate(AppRoutes.FORM_NEW) },
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = { Text("Tambah Defect") },
                        modifier = Modifier.testTag("fab_add_defect")
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        header = {
                            FloatingActionButton(
                                onClick = { navController.navigate(AppRoutes.FORM_NEW) },
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier
                                    .padding(vertical = 8.dp)
                                    .testTag("rail_add_defect")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Tambah Defect")
                            }
                        }
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppRoutes.DEFECTS,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(AppRoutes.DEFECTS) {
                        DefectListScreen(
                            defects = filteredDefects,
                            totalUnfilteredCount = allDefects.size,
                            stats = stats,
                            filterState = filterState,
                            settings = settings,
                            onSearchChange = viewModel::updateSearchQuery,
                            onStatusFilterChange = viewModel::updateStatusFilter,
                            onDepartmentFilterChange = viewModel::updateDepartmentFilter,
                            onClearFilters = viewModel::clearFilters,
                            onDefectClick = { id -> navController.navigate(AppRoutes.detail(id)) },
                            onQuickAdvanceStatus = viewModel::updateStatusQuick,
                            onAddClick = { navController.navigate(AppRoutes.FORM_NEW) },
                            onGoToExcel = { navigateTopTab(AppRoutes.EXCEL) }
                        )
                    }

                    composable(AppRoutes.EXCEL) {
                        ExcelCenterScreen(
                            stats = stats,
                            filteredCount = filteredDefects.size,
                            excelState = excelState,
                            viewModel = viewModel,
                            onNavigateToDefects = { navigateTopTab(AppRoutes.DEFECTS) }
                        )
                    }

                    composable(AppRoutes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            stats = stats,
                            onSaveSettings = viewModel::updateSettings,
                            onClearAllData = viewModel::clearAllDefects
                        )
                    }

                    composable(
                        route = AppRoutes.DETAIL,
                        arguments = listOf(navArgument("defectId") { type = NavType.LongType })
                    ) { entry ->
                        val defectId = entry.arguments?.getLong("defectId") ?: 0L
                        val defect by viewModel.observeDefect(defectId).collectAsStateWithLifecycle(initialValue = null)
                        DefectDetailScreen(
                            defect = defect,
                            onBack = { navController.popBackStack() },
                            onEdit = { id -> navController.navigate(AppRoutes.formEdit(id)) },
                            onDelete = { entity ->
                                viewModel.deleteDefect(entity) {
                                    navController.popBackStack()
                                }
                            },
                            onUpdateStatus = viewModel::updateStatusQuick
                        )
                    }

                    composable(AppRoutes.FORM_NEW) {
                        DefectFormScreen(
                            defectId = null,
                            viewModel = viewModel,
                            settings = settings,
                            onBack = { navController.popBackStack() },
                            onSaved = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = AppRoutes.FORM_EDIT,
                        arguments = listOf(navArgument("defectId") { type = NavType.LongType })
                    ) { entry ->
                        val defectId = entry.arguments?.getLong("defectId") ?: 0L
                        DefectFormScreen(
                            defectId = defectId,
                            viewModel = viewModel,
                            settings = settings,
                            onBack = { navController.popBackStack() },
                            onSaved = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
