package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.core.database.UserSecurityAndAiPrefs
import com.example.core.design.TurquoiseAccent
import com.example.core.design.ZendegiYarTheme
import com.example.di.AppContainer
import com.example.feature.assistant.AssistantScreen
import com.example.feature.assistant.AssistantViewModel
import com.example.feature.dashboard.DashboardScreen
import com.example.feature.dashboard.DashboardViewModel
import com.example.feature.finance.FinanceScreen
import com.example.feature.finance.FinanceViewModel
import com.example.feature.planner.PlannerScreen
import com.example.feature.planner.PlannerViewModel
import com.example.feature.security.AppLockScreen
import com.example.feature.settings.ModelManagementScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.settings.SettingsViewModel
import kotlinx.serialization.Serializable

@Serializable
object RouteHome

@Serializable
data class RoutePlanner(val subTab: Int = 0)

@Serializable
data class RouteFinance(val subTab: Int = 0)

@Serializable
object RouteAssistant

@Serializable
object RouteProfile

@Serializable
object RouteModelManager

private data class TopNavItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
    val route: Any
)

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ZendegiYarApplication).container

        setContent {
            val prefsState by container.preferencesDataStore.prefsFlow.collectAsStateWithLifecycle(
                initialValue = null
            )
            var isUnlocked by rememberSaveable { mutableStateOf(false) }

            val prefs = prefsState
            ZendegiYarTheme(themeMode = prefs?.themeMode ?: com.example.core.design.ThemeMode.SYSTEM) {
                if (prefs == null) {
                    Box(modifier = Modifier.fillMaxSize())
                } else if (prefs.pinEnabled && !isUnlocked) {
                    AppLockScreen(
                        storedHash = prefs.pinHash,
                        storedSalt = prefs.pinSalt,
                        biometricEnabled = prefs.biometricEnabled,
                        onUnlocked = { isUnlocked = true }
                    )
                } else {
                    ZendegiYarMainShell(container = container)
                }
            }
        }
    }
}

@Composable
private fun ZendegiYarMainShell(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val navItems = remember {
        listOf(
            TopNavItem("خانه", Icons.Filled.Home, Icons.Outlined.Home, "nav_home", RouteHome),
            TopNavItem("برنامه‌ریزی", Icons.Filled.CalendarToday, Icons.Outlined.CalendarToday, "nav_planner", RoutePlanner(0)),
            TopNavItem("امور مالی", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_finance", RouteFinance(0)),
            TopNavItem("دستیار AI", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_assistant", RouteAssistant),
            TopNavItem("پروفایل", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile", RouteProfile)
        )
    }

    fun isRouteSelected(item: TopNavItem): Boolean {
        return when (item.route) {
            is RouteHome -> currentDest?.hasRoute<RouteHome>() == true
            is RoutePlanner -> currentDest?.hasRoute<RoutePlanner>() == true
            is RouteFinance -> currentDest?.hasRoute<RouteFinance>() == true
            is RouteAssistant -> currentDest?.hasRoute<RouteAssistant>() == true
            is RouteProfile -> currentDest?.hasRoute<RouteProfile>() == true
            else -> false
        }
    }

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = route !is RoutePlanner && route !is RouteFinance
        }
    }

    val dashboardViewModel: DashboardViewModel = viewModel(
        factory = DashboardViewModel.Factory(
            container.plannerRepository,
            container.financeRepository,
            container.goalsAndHabitsRepository,
            container.reminderRepository,
            container.profileSettingsRepository,
            container.preferencesDataStore,
            container.localAiEngine
        )
    )
    val plannerViewModel: PlannerViewModel = viewModel(
        factory = PlannerViewModel.Factory(
            container.plannerRepository,
            container.reminderRepository,
            container.goalsAndHabitsRepository,
            container.reminderScheduler,
            container.localAiEngine
        )
    )
    val financeViewModel: FinanceViewModel = viewModel(
        factory = FinanceViewModel.Factory(
            container.financeRepository,
            container.goalsAndHabitsRepository,
            container.reminderRepository,
            container.reminderScheduler,
            container.preferencesDataStore,
            container.localAiEngine
        )
    )
    val assistantViewModel: AssistantViewModel = viewModel(
        factory = AssistantViewModel.Factory(
            container.aiChatRepository,
            container.plannerRepository,
            container.financeRepository,
            container.knowledgeRepository,
            container.preferencesDataStore,
            container.localAiEngine
        )
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(
            container.profileSettingsRepository,
            container.preferencesDataStore,
            container.backupRepository,
            container.reminderRepository,
            container.reminderScheduler,
            container.localAiEngine
        )
    )

    val isModelManagerRoute = currentDest?.hasRoute<RouteModelManager>() == true

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail && !isModelManagerRoute) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = isRouteSelected(item)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = TurquoiseAccent,
                                    selectedTextColor = TurquoiseAccent,
                                    indicatorColor = TurquoiseAccent.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && !isModelManagerRoute) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.statusBarsPadding()
                    ) {
                        navItems.forEach { item ->
                            val selected = isRouteSelected(item)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = RouteHome
                    ) {
                        composable<RouteHome> {
                            val state by dashboardViewModel.uiState.collectAsStateWithLifecycle()
                            DashboardScreen(
                                state = state,
                                onToggleTask = { dashboardViewModel.toggleTaskCompletion(it) },
                                onNavigateToPlanner = { subTab -> navigateTopLevel(RoutePlanner(subTab)) },
                                onNavigateToFinance = { subTab -> navigateTopLevel(RouteFinance(subTab)) },
                                onNavigateToAssistant = { navigateTopLevel(RouteAssistant) }
                            )
                        }
                        composable<RoutePlanner> { entry ->
                            val args = entry.toRoute<RoutePlanner>()
                            val state by plannerViewModel.uiState.collectAsStateWithLifecycle()
                            PlannerScreen(
                                state = state,
                                initialSubTab = args.subTab,
                                viewModel = plannerViewModel
                            )
                        }
                        composable<RouteFinance> { entry ->
                            val args = entry.toRoute<RouteFinance>()
                            val state by financeViewModel.uiState.collectAsStateWithLifecycle()
                            FinanceScreen(
                                state = state,
                                initialSubTab = args.subTab,
                                viewModel = financeViewModel
                            )
                        }
                        composable<RouteAssistant> {
                            val state by assistantViewModel.uiState.collectAsStateWithLifecycle()
                            AssistantScreen(
                                state = state,
                                viewModel = assistantViewModel,
                                onOpenModelManager = {
                                    navController.navigate(RouteModelManager) { launchSingleTop = true }
                                }
                            )
                        }
                        composable<RouteProfile> {
                            val state by settingsViewModel.uiState.collectAsStateWithLifecycle()
                            SettingsScreen(
                                state = state,
                                viewModel = settingsViewModel,
                                onOpenModelManager = {
                                    navController.navigate(RouteModelManager) { launchSingleTop = true }
                                }
                            )
                        }
                        composable<RouteModelManager> {
                            val state by settingsViewModel.uiState.collectAsStateWithLifecycle()
                            ModelManagementScreen(
                                state = state,
                                viewModel = settingsViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
