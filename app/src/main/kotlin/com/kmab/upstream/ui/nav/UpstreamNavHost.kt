package com.kmab.upstream.ui.nav

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kmab.upstream.AppContainer
import com.kmab.upstream.data.prefs.ThemeMode
import com.kmab.upstream.debug.DebugHooks
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.reminders.RemindersScreen
import com.kmab.upstream.ui.reminders.RemindersViewModel
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamTheme
import com.kmab.upstream.ui.today.TodayScreen
import com.kmab.upstream.ui.today.TodayViewModel
import com.kmab.upstream.viewModelFactory
import android.text.format.DateFormat
import kotlinx.coroutines.launch

private data class NavDest(
    val route: String,
    val label: String,
    val icon: String,
)

private val DESTINATIONS = listOf(
    NavDest("today", "Today", "water"),
    NavDest("reminders", "Reminders", "notifications"),
    NavDest("log", "Log", "history"),
    NavDest("sources", "Sources", "sensors"),
)

@Composable
fun UpstreamAppShell(
    container: AppContainer,
    themeOverride: ThemeMode?,
    onThemeOverride: (ThemeMode?) -> Unit,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "today"
    val context = LocalContext.current
    val use24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val scope = rememberCoroutineScope()
    val infoSnack = remember { SnackbarHostState() }
    var debugSheetOpen by remember { mutableStateOf(false) }

    val todayVm: TodayViewModel = viewModel(
        factory = viewModelFactory {
            TodayViewModel(
                reminderRepo = container.reminderRepo,
                occurrenceRepo = container.occurrenceRepo,
                sourceRepo = container.sourceRepo,
                stateStore = container.stateStore,
                registry = container.registry,
                clock = container.clock,
                clockTick = container.clockTick,
                use24Hour = use24Hour,
            )
        }
    )
    val remindersVm: RemindersViewModel = viewModel(
        factory = viewModelFactory {
            RemindersViewModel(
                reminderRepo = container.reminderRepo,
                sourceRepo = container.sourceRepo,
                settingsStore = container.settingsStore,
                registry = container.registry,
                clock = container.clock,
            )
        }
    )

    Scaffold(
        containerColor = t.bg,
        snackbarHost = { SnackbarHost(infoSnack) },
        bottomBar = {
            NavigationBar(
                containerColor = t.surface,
                tonalElevation = 0.dp,
            ) {
                DESTINATIONS.forEach { dest ->
                    val selected = currentRoute == dest.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(dest.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = UpstreamIcons.byName(dest.icon),
                                contentDescription = dest.label,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        label = {
                            Text(dest.label, style = UpstreamTheme.type.m3.labelMedium)
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = t.current,
                            selectedTextColor = t.current,
                            indicatorColor = t.current.copy(alpha = if (t.isDark) 0.20f else 0.14f),
                            unselectedIconColor = t.muted,
                            unselectedTextColor = t.muted,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "today",
            modifier = Modifier.padding(innerPadding),
            enterTransition = {
                fadeIn(UpstreamMotion.standard(reduced)) + slideInHorizontally(UpstreamMotion.standard(reduced)) { 48 }
            },
            exitTransition = {
                fadeOut(UpstreamMotion.quick(reduced)) + slideOutHorizontally(UpstreamMotion.quick(reduced)) { -32 }
            },
            popEnterTransition = {
                fadeIn(UpstreamMotion.standard(reduced)) + slideInHorizontally(UpstreamMotion.standard(reduced)) { -48 }
            },
            popExitTransition = {
                fadeOut(UpstreamMotion.quick(reduced)) + slideOutHorizontally(UpstreamMotion.quick(reduced)) { 32 }
            },
        ) {
            composable("today") {
                TodayScreen(
                    viewModel = todayVm,
                    onOpenDebugClock = { debugSheetOpen = true },
                    onNewReminderClick = {
                        scope.launch { infoSnack.showSnackbar("Editor and templates arrive in M3") }
                    },
                )
            }
            composable("reminders") {
                RemindersScreen(
                    viewModel = remindersVm,
                    onNewReminderClick = {
                        scope.launch { infoSnack.showSnackbar("Editor and templates arrive in M3") }
                    },
                )
            }
            composable("log") {
                PlaceholderScreen(
                    title = "Log",
                    subtitle = "Coming in M4 — history, daily rollups, and edit entry.",
                )
            }
            composable("sources") {
                PlaceholderScreen(
                    title = "Sources",
                    subtitle = "Coming in M5 — live gauges, API-key adapters, and Browser bridge.",
                )
            }
        }
    }

    DebugHooks.ClockSheet(
        visible = debugSheetOpen,
        themeOverride = themeOverride,
        onThemeOverride = onThemeOverride,
        onDismiss = { debugSheetOpen = false },
        onAdvanceMinutes = { mins ->
            scope.launch { container.advanceByMinutes(mins) }
        },
        onNextEvent = {
            scope.launch { container.advanceToNextEvent() }
        },
        onReset = {
            scope.launch { container.resetSeededDay() }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceholderScreen(
    title: String,
    subtitle: String,
) {
    val t = UpstreamTheme.tokens
    Scaffold(
        containerColor = t.bg,
        topBar = {
            TopAppBar(
                title = { Text(title, style = UpstreamTheme.type.m3.headlineMedium, color = t.text) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.bg),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = UpstreamTheme.type.m3.titleLarge, color = t.text)
            Spacer(modifier = Modifier.height(8.dp))
            Text(subtitle, style = UpstreamTheme.type.m3.bodyMedium, color = t.muted)
        }
    }
}
