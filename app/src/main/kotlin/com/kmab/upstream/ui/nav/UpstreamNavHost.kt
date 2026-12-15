package com.kmab.upstream.ui.nav

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kmab.upstream.AppContainer
import com.kmab.upstream.data.prefs.ThemeMode
import com.kmab.upstream.debug.DebugHooks
import com.kmab.upstream.runtime.ReliabilityInspector
import com.kmab.upstream.runtime.WakeReason
import com.kmab.upstream.ui.components.RiverBackground
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.onboarding.OnboardingScreen
import com.kmab.upstream.ui.reminders.RemindersScreen
import com.kmab.upstream.ui.reminders.RemindersViewModel
import com.kmab.upstream.ui.settings.ReliabilityScreen
import com.kmab.upstream.ui.settings.SettingsScreen
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamTheme
import com.kmab.upstream.ui.today.TodayScreen
import com.kmab.upstream.ui.today.TodayViewModel
import com.kmab.upstream.viewModelFactory
import kotlinx.coroutines.flow.first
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
    val initialOnboarding by produceState<Boolean?>(initialValue = null, container) {
        value = container.settingsStore.onboardingCompleted.first()
    }
    val completed = initialOnboarding
    if (completed == null) {
        RiverBackground(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize())
        }
        return
    }

    val reduced = LocalReducedMotion.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val startRoute = remember(completed) { if (completed) "today" else "onboarding" }
    val currentRoute = backStack?.destination?.route ?: startRoute
    val tabRoutes = remember { DESTINATIONS.map { it.route }.toSet() }
    val showBottomBar = currentRoute in tabRoutes

    val context = LocalContext.current
    val use24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val scope = rememberCoroutineScope()
    var debugSheetOpen by remember { mutableStateOf(false) }

    var reliability by remember { mutableStateOf(ReliabilityInspector.inspect(context)) }
    val themeMode by container.settingsStore.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
    val lastWake by container.settingsStore.lastWake.collectAsState(initial = null)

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
                engineRunner = container.engineRunner,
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
                engineRunner = container.engineRunner,
            )
        }
    )

    Scaffold(
        containerColor = t.bg,
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically(
                    animationSpec = tween(durationMillis = if (reduced) 1 else 280, easing = FastOutSlowInEasing),
                ) { it } + fadeIn(tween(durationMillis = if (reduced) 1 else 220)),
                exit = slideOutVertically(
                    animationSpec = tween(durationMillis = if (reduced) 1 else 220, easing = FastOutSlowInEasing),
                ) { it } + fadeOut(tween(durationMillis = if (reduced) 1 else 180)),
            ) {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = t.line)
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
                                        popUpTo("today") {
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
                }
            }
        },
    ) { innerPadding ->
        val navSpec = if (reduced) tween<Float>(1) else tween(320, easing = FastOutSlowInEasing)
        val slideSpec = if (reduced) tween<androidx.compose.ui.unit.IntOffset>(1) else tween(320, easing = FastOutSlowInEasing)
        NavHost(
            navController = navController,
            startDestination = startRoute,
            modifier = Modifier.padding(innerPadding),
            enterTransition = {
                val fromTab = initialState.destination.route in tabRoutes
                val toTab = targetState.destination.route in tabRoutes
                if (fromTab && toTab) {
                    fadeIn(tween(if (reduced) 1 else 240, easing = FastOutSlowInEasing)) +
                        scaleIn(tween(if (reduced) 1 else 240, easing = FastOutSlowInEasing), initialScale = 0.985f)
                } else {
                    fadeIn(navSpec) + slideInHorizontally(slideSpec) { it / 5 }
                }
            },
            exitTransition = {
                val fromTab = initialState.destination.route in tabRoutes
                val toTab = targetState.destination.route in tabRoutes
                if (fromTab && toTab) {
                    fadeOut(tween(if (reduced) 1 else 180, easing = FastOutSlowInEasing))
                } else {
                    fadeOut(tween(if (reduced) 1 else 220, easing = FastOutSlowInEasing)) +
                        slideOutHorizontally(slideSpec) { -it / 8 }
                }
            },
            popEnterTransition = {
                val fromTab = initialState.destination.route in tabRoutes
                val toTab = targetState.destination.route in tabRoutes
                if (fromTab && toTab) {
                    fadeIn(tween(if (reduced) 1 else 240, easing = FastOutSlowInEasing))
                } else {
                    fadeIn(navSpec) + slideInHorizontally(slideSpec) { -it / 5 }
                }
            },
            popExitTransition = {
                val fromTab = initialState.destination.route in tabRoutes
                val toTab = targetState.destination.route in tabRoutes
                if (fromTab && toTab) {
                    fadeOut(tween(if (reduced) 1 else 180, easing = FastOutSlowInEasing))
                } else {
                    fadeOut(tween(if (reduced) 1 else 220, easing = FastOutSlowInEasing)) +
                        slideOutHorizontally(slideSpec) { it / 5 }
                }
            },
        ) {
            composable("onboarding") {
                OnboardingScreen(
                    onPickReminder = { template, delayMinutes ->
                        scope.launch {
                            container.createReminderFromTemplate(template, delayMinutes)
                        }
                    },
                    onComplete = {
                        scope.launch {
                            container.settingsStore.setOnboardingCompleted(true)
                        }
                        navController.navigate("today") {
                            popUpTo("onboarding") { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable("today") {
                TodayScreen(
                    viewModel = todayVm,
                    onOpenDebugClock = { debugSheetOpen = true },
                    onOpenSettings = { navController.navigate("settings") },
                    reliability = reliability,
                    onResumeRefresh = {
                        reliability = ReliabilityInspector.inspect(context)
                        scope.launch {
                            container.engineRunner.runNow(WakeReason.APP_RESUME)
                        }
                    },
                    onMinuteTick = {
                        DebugHooks.bumpTick()
                        scope.launch {
                            container.engineRunner.runIfDue()
                        }
                    },
                    onFixNotifications = {
                        context.startActivity(ReliabilityInspector.notificationSettingsIntent(context))
                    },
                    onFixExactAlarms = {
                        context.startActivity(ReliabilityInspector.exactAlarmSettingsIntent(context))
                    },
                    onPickTemplate = { template, delayMinutes ->
                        scope.launch {
                            container.createReminderFromTemplate(template, delayMinutes)
                        }
                    },
                )
            }
            composable("reminders") {
                RemindersScreen(
                    viewModel = remindersVm,
                    onPickTemplate = { template, delayMinutes ->
                        scope.launch {
                            container.createReminderFromTemplate(template, delayMinutes)
                        }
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
            composable("settings") {
                SettingsScreen(
                    themeMode = themeMode,
                    reliability = reliability,
                    lastWake = lastWake,
                    onBack = { navController.popBackStack() },
                    onSelectTheme = { mode ->
                        scope.launch { container.settingsStore.setThemeMode(mode) }
                    },
                    onOpenReliability = { navController.navigate("settings/reliability") },
                    onReplayOnboarding = {
                        navController.navigate("onboarding") {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable("settings/reliability") {
                ReliabilityScreen(
                    reliability = reliability,
                    lastWake = lastWake,
                    onBack = { navController.popBackStack() },
                    onRefreshStatus = { reliability = ReliabilityInspector.inspect(context) },
                    onRunCheckNow = {
                        reliability = ReliabilityInspector.inspect(context)
                        scope.launch { container.engineRunner.runNow(WakeReason.MANUAL_CHECK) }
                    },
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
        onSwitchLiveMode = { live ->
            scope.launch { container.switchDebugClockLive(live) }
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
    RiverBackground(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(title, style = UpstreamTheme.type.m3.headlineMedium, color = t.text) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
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
}
