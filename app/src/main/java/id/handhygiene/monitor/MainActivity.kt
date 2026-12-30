package id.handhygiene.monitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.handhygiene.monitor.navigation.BottomDestination
import id.handhygiene.monitor.navigation.Routes
import id.handhygiene.monitor.presentation.dashboard.DashboardScreen
import id.handhygiene.monitor.presentation.dashboard.DashboardViewModel
import id.handhygiene.monitor.presentation.history.HistoryScreen
import id.handhygiene.monitor.presentation.history.HistoryViewModel
import id.handhygiene.monitor.presentation.monitoring.MonitoringScreen
import id.handhygiene.monitor.presentation.monitoring.MonitoringViewModel
import id.handhygiene.monitor.presentation.personnel.PersonnelScreen
import id.handhygiene.monitor.presentation.personnel.PersonnelViewModel
import id.handhygiene.monitor.presentation.reports.ReportsScreen
import id.handhygiene.monitor.presentation.reports.ReportsViewModel
import id.handhygiene.monitor.presentation.settings.SettingsScreen
import id.handhygiene.monitor.presentation.settings.SettingsViewModel
import id.handhygiene.monitor.ui.theme.HandHygieneTheme
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as HandHygieneApp).container
        setContent {
            HandHygieneTheme {
                HandHygieneRoot(container = container)
            }
        }
    }
}

@Composable
private fun HandHygieneRoot(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = BottomDestination.entries.any { it.route == currentRoute }

    val dashboardVm: DashboardViewModel = viewModel(
        factory = DashboardViewModel.Factory(
            container.observationRepository,
            container.settingsRepository,
            container.errorLogStore,
            container.timeProvider
        )
    )
    val monitoringVm: MonitoringViewModel = viewModel(
        factory = MonitoringViewModel.Factory(
            container.observationRepository,
            container.draftRepository,
            container.personnelRepository,
            container.settingsRepository,
            container.nameMatcher,
            container.errorLogStore,
            container.timeProvider
        )
    )
    val personnelVm: PersonnelViewModel = viewModel(
        factory = PersonnelViewModel.Factory(
            container.personnelRepository,
            container.errorLogStore
        )
    )
    val historyVm: HistoryViewModel = viewModel(
        factory = HistoryViewModel.Factory(
            container.observationRepository,
            container.draftRepository,
            container.settingsRepository,
            container.errorLogStore,
            container.timeProvider
        )
    )
    val reportsVm: ReportsViewModel = viewModel(
        factory = ReportsViewModel.Factory(
            container.observationRepository,
            container.settingsRepository,
            container.reportExporter,
            container.errorLogStore,
            container.timeProvider
        )
    )

    // Refresh date-filtered views when resuming (handles crossing midnight while app is open).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                dashboardVm.onRefreshDateBoundary()
                monitoringVm.refreshTodayBoundary()
                historyVm.onCheckDateBoundary()
                reportsVm.onRefreshDateBoundary()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    BottomDestination.entries.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToTab(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = {
                                Text(
                                    text = stringResource(dest.labelRes),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            alwaysShowLabel = true
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = BottomDestination.DASHBOARD.route,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable(BottomDestination.DASHBOARD.route) {
                DashboardScreen(
                    viewModel = dashboardVm,
                    onGoMonitoring = { navigateToTab(BottomDestination.MONITORING.route) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                )
            }
            composable(BottomDestination.MONITORING.route) {
                MonitoringScreen(
                    viewModel = monitoringVm,
                    isDraftEditMode = false,
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                )
            }
            composable(BottomDestination.PERSONNEL.route) {
                PersonnelScreen(
                    viewModel = personnelVm,
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                )
            }
            composable(BottomDestination.HISTORY.route) {
                HistoryScreen(
                    viewModel = historyVm,
                    onContinueDraft = { id -> navController.navigate(Routes.editDraft(id)) },
                    onGoMonitoring = { navigateToTab(BottomDestination.MONITORING.route) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                )
            }
            composable(BottomDestination.REPORTS.route) {
                ReportsScreen(
                    viewModel = reportsVm,
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                )
            }
            composable(Routes.SETTINGS) {
                val settingsVm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(
                        container.appContext,
                        container.settingsRepository,
                        container.backupManager,
                        container.errorLogStore
                    )
                )
                SettingsScreen(
                    viewModel = settingsVm,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(
                route = Routes.EDIT_DRAFT,
                arguments = listOf(navArgument("draftId") { type = NavType.StringType })
            ) { entry ->
                val rawId = entry.arguments?.getString("draftId")
                val uuid = runCatching { UUID.fromString(rawId) }.getOrNull()
                if (uuid == null) {
                    LaunchedEffect(Unit) {
                        navController.popBackStack()
                    }
                    return@composable
                }
                val draftVm: MonitoringViewModel = viewModel(
                    key = "draft_$rawId",
                    factory = MonitoringViewModel.Factory(
                        container.observationRepository,
                        container.draftRepository,
                        container.personnelRepository,
                        container.settingsRepository,
                        container.nameMatcher,
                        container.errorLogStore,
                        container.timeProvider,
                        editDraftId = uuid
                    )
                )
                MonitoringScreen(
                    viewModel = draftVm,
                    isDraftEditMode = true,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}
