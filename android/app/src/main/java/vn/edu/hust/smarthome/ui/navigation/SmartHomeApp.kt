package vn.edu.hust.smarthome.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.core.di.AppContainer
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.ui.components.ActiveIntrusionAlarmDialog
import vn.edu.hust.smarthome.ui.components.IntrusionAlertOptInDialog
import vn.edu.hust.smarthome.ui.screens.auth.AuthScreen
import vn.edu.hust.smarthome.ui.screens.auth.AuthViewModel
import vn.edu.hust.smarthome.ui.screens.dashboard.DashboardScreen
import vn.edu.hust.smarthome.ui.screens.dashboard.DashboardViewModel
import vn.edu.hust.smarthome.ui.screens.devicedetail.DeviceDetailScreen
import vn.edu.hust.smarthome.ui.screens.devicedetail.DeviceDetailViewModel
import vn.edu.hust.smarthome.ui.screens.devices.DevicesScreen
import vn.edu.hust.smarthome.ui.screens.devices.DevicesViewModel
import vn.edu.hust.smarthome.ui.screens.homes.HomesRoomsScreen
import vn.edu.hust.smarthome.ui.screens.homes.HomesRoomsViewModel
import vn.edu.hust.smarthome.ui.screens.profile.ProfileScreen
import vn.edu.hust.smarthome.ui.screens.profile.ProfileViewModel
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeTheme
import vn.edu.hust.smarthome.ui.theme.SpacingTokens

@Composable
fun SmartHomeApp(
    appContainer: AppContainer,
    pendingAlertDeviceId: String? = null,
    onConsumePendingAlertDeviceId: () -> Unit = {}
) {
    SmartHomeTheme {
        val sessionState by appContainer.authRepository.sessionState.collectAsStateWithLifecycle()

        LaunchedEffect(Unit) {
            if (appContainer.authRepository.sessionState.value is SessionState.Initializing) {
                appContainer.authRepository.initializeSession()
            }
        }

        when (val state = sessionState) {
            is SessionState.Initializing -> {
                SessionInitializingSplash()
            }
            is SessionState.Unauthenticated -> {
                val authViewModel: AuthViewModel = viewModel(
                    key = "auth_vm",
                    factory = singleViewModelFactory {
                        AuthViewModel(
                            authRepository = appContainer.authRepository,
                            environmentRepository = appContainer.environmentRepository
                        )
                    }
                )
                AuthScreen(
                    viewModel = authViewModel,
                    expiryReason = state.expiryReason
                )
            }
            is SessionState.Authenticated -> {
                AuthenticatedResponsiveShell(
                    appContainer = appContainer,
                    userKey = state.user.id,
                    pendingAlertDeviceId = pendingAlertDeviceId,
                    onConsumePendingAlertDeviceId = onConsumePendingAlertDeviceId
                )
            }
        }
    }
}

@Composable
private fun SessionInitializingSplash() {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = scheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(SpacingTokens.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CornerTokens.Card,
                color = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer
            ) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(SpacingTokens.md)
                        .size(40.dp)
                )
            }
            Spacer(modifier = Modifier.height(SpacingTokens.md))
            Text(
                text = stringResource(R.string.ui_brand_title),
                style = MaterialTheme.typography.headlineSmall,
                color = scheme.onBackground
            )
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
            Text(
                text = stringResource(R.string.ui_initializing_session),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(SpacingTokens.lg))
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun AuthenticatedResponsiveShell(
    appContainer: AppContainer,
    userKey: Long,
    pendingAlertDeviceId: String?,
    onConsumePendingAlertDeviceId: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val isExpandedLayout = screenWidth >= SpacingTokens.AdaptiveBreakpoint

    val isSubRoute = currentDestination?.route == SmartHomeRoutes.DEVICE_DETAIL_PATTERN

    val alertCoordinator = appContainer.intrusionAlertCoordinator
    val alertSettings by alertCoordinator.settings.collectAsStateWithLifecycle()
    val activeAlarm by alertCoordinator.activeAlarm.collectAsStateWithLifecycle()
    val isSilencingDevice by alertCoordinator.isSilencingDevice.collectAsStateWithLifecycle()
    val silenceFeedback by alertCoordinator.silenceFeedback.collectAsStateWithLifecycle()

    LaunchedEffect(pendingAlertDeviceId) {
        val targetId = pendingAlertDeviceId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        alertCoordinator.dismissAlarm()
        navController.navigate(SmartHomeRoutes.deviceDetailRoute(targetId)) {
            launchSingleTop = true
        }
        onConsumePendingAlertDeviceId()
    }

    fun navigateTopLevel(destination: TopLevelDestination) {
        navController.navigate(destination.navigateRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (isExpandedLayout) {
        Row(modifier = Modifier.fillMaxSize()) {
            NavigationRail(
                modifier = Modifier.fillMaxHeight(),
                header = {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(vertical = SpacingTokens.sm)
                            .size(28.dp)
                    )
                }
            ) {
                SmartHomeTopLevelDestinations.forEach { dest ->
                    val selected = currentDestination?.hierarchy?.any {
                        it.route == dest.routePattern
                    } == true
                    NavigationRailItem(
                        selected = selected,
                        onClick = { navigateTopLevel(dest) },
                        icon = {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = stringResource(dest.labelRes)
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(dest.labelRes),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                SmartHomeNavHost(
                    navController = navController,
                    appContainer = appContainer,
                    userKey = userKey
                )
            }
        }
    } else {
        Scaffold(
            bottomBar = {
                if (!isSubRoute) {
                    NavigationBar {
                        SmartHomeTopLevelDestinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any {
                                it.route == dest.routePattern
                            } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest) },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            val bottomPadding = innerPadding.calculateBottomPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomPadding)
                    .consumeWindowInsets(PaddingValues(bottom = bottomPadding))
            ) {
                SmartHomeNavHost(
                    navController = navController,
                    appContainer = appContainer,
                    userKey = userKey
                )
            }
        }
    }

    if (!alertSettings.hasPromptedUser && activeAlarm == null) {
        IntrusionAlertOptInDialog(
            hasNotificationPermission = alertCoordinator::hasSystemNotificationPermission,
            onAllow = { alertCoordinator.completeOptIn(true) },
            onDefer = { alertCoordinator.completeOptIn(false) }
        )
    }

    activeAlarm?.let { alarm ->
        ActiveIntrusionAlarmDialog(
            alarm = alarm,
            isSilencingDevice = isSilencingDevice,
            silenceFeedback = silenceFeedback,
            onDismissPhoneAlarm = alertCoordinator::dismissAlarm,
            onSilenceDeviceAlarm = alertCoordinator::silenceDeviceAlarm,
            onOpenDevice = { targetDeviceId ->
                navController.navigate(SmartHomeRoutes.deviceDetailRoute(targetDeviceId)) {
                    launchSingleTop = true
                }
            }
        )
    }
}

@Composable
private fun SmartHomeNavHost(
    navController: NavHostController,
    appContainer: AppContainer,
    userKey: Long
) {
    var devicesMutationVersion by rememberSaveable(userKey) { mutableIntStateOf(0) }
    var externalRoomFilterVersion by rememberSaveable(userKey) { mutableIntStateOf(0) }
    var appliedRoomFilterVersion by rememberSaveable(userKey) { mutableIntStateOf(0) }

    fun openTopRoute(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openDevicesWithExplicitRoomFilter(roomId: Long?) {
        externalRoomFilterVersion++
        navController.navigate(SmartHomeRoutes.devicesRoute(roomId)) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = SmartHomeRoutes.DASHBOARD
    ) {
        composable(route = SmartHomeRoutes.DASHBOARD) {
            val vm: DashboardViewModel = viewModel(
                key = "dashboard_vm_$userKey",
                factory = singleViewModelFactory {
                    DashboardViewModel(
                        authRepository = appContainer.authRepository,
                        homeRepository = appContainer.homeRepository,
                        deviceRepository = appContainer.deviceRepository,
                        realtimeRepository = appContainer.realtimeRepository,
                        initialMutationVersion = devicesMutationVersion
                    )
                }
            )
            LaunchedEffect(devicesMutationVersion) {
                vm.syncOnExternalMutation(devicesMutationVersion)
            }
            DashboardScreen(
                viewModel = vm,
                onOpenDeviceDetail = { id ->
                    navController.navigate(SmartHomeRoutes.deviceDetailRoute(id))
                },
                onOpenDevicesForRoom = { roomId ->
                    openDevicesWithExplicitRoomFilter(roomId)
                },
                onOpenAllDevices = {
                    openDevicesWithExplicitRoomFilter(null)
                },
                onOpenJoinHome = {
                    openTopRoute(SmartHomeRoutes.HOMES_ROOMS)
                }
            )
        }

        composable(
            route = SmartHomeRoutes.DEVICES_PATTERN,
            arguments = listOf(
                navArgument(SmartHomeRoutes.ARG_ROOM_ID) {
                    type = NavType.LongType
                    defaultValue = SmartHomeRoutes.UNFILTERED_ROOM_ID
                }
            )
        ) { backStackEntry ->
            val rawRoomId = backStackEntry.arguments?.getLong(SmartHomeRoutes.ARG_ROOM_ID)
                ?: SmartHomeRoutes.UNFILTERED_ROOM_ID
            val targetRoomId = rawRoomId.takeIf { it != SmartHomeRoutes.UNFILTERED_ROOM_ID }

            val vm: DevicesViewModel = viewModel(
                key = "devices_vm_$userKey",
                factory = singleViewModelFactory {
                    DevicesViewModel(
                        authRepository = appContainer.authRepository,
                        homeRepository = appContainer.homeRepository,
                        deviceRepository = appContainer.deviceRepository,
                        realtimeRepository = appContainer.realtimeRepository,
                        bleProvisioningClient = appContainer.bleProvisioningClient,
                        initialRoomId = targetRoomId,
                        initialMutationVersion = devicesMutationVersion,
                        onDeviceMutated = { devicesMutationVersion++ }
                    )
                }
            )

            LaunchedEffect(externalRoomFilterVersion, targetRoomId) {
                if (externalRoomFilterVersion > appliedRoomFilterVersion) {
                    appliedRoomFilterVersion = externalRoomFilterVersion
                    vm.applyExternalRoomFilter(targetRoomId)
                }
            }
            LaunchedEffect(devicesMutationVersion) {
                vm.syncOnExternalMutation(devicesMutationVersion)
            }

            DevicesScreen(
                viewModel = vm,
                onOpenDeviceDetail = { id ->
                    navController.navigate(SmartHomeRoutes.deviceDetailRoute(id))
                }
            )
        }

        composable(route = SmartHomeRoutes.PROFILE) {
            val vm: ProfileViewModel = viewModel(
                key = "profile_vm_$userKey",
                factory = singleViewModelFactory {
                    ProfileViewModel(
                        authRepository = appContainer.authRepository,
                        environmentRepository = appContainer.environmentRepository
                    )
                }
            )
            ProfileScreen(
                viewModel = vm,
                intrusionAlertCoordinator = appContainer.intrusionAlertCoordinator,
                onOpenHomesAndRooms = {
                    openTopRoute(SmartHomeRoutes.HOMES_ROOMS)
                }
            )
        }

        composable(route = SmartHomeRoutes.HOMES_ROOMS) {
            val vm: HomesRoomsViewModel = viewModel(
                key = "homes_rooms_vm_$userKey",
                factory = singleViewModelFactory {
                    HomesRoomsViewModel(
                        authRepository = appContainer.authRepository,
                        homeRepository = appContainer.homeRepository,
                        initialMutationVersion = devicesMutationVersion,
                        onHomeOrRoomMutated = { devicesMutationVersion++ }
                    )
                }
            )
            LaunchedEffect(devicesMutationVersion) {
                vm.syncOnExternalMutation(devicesMutationVersion)
            }
            HomesRoomsScreen(
                viewModel = vm,
                onFilterDevicesByRoom = { roomId ->
                    openDevicesWithExplicitRoomFilter(roomId)
                },
                onOpenAllDevices = {
                    openDevicesWithExplicitRoomFilter(null)
                }
            )
        }

        composable(
            route = SmartHomeRoutes.DEVICE_DETAIL_PATTERN,
            arguments = listOf(
                navArgument(SmartHomeRoutes.ARG_DEVICE_ID) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val rawId = backStackEntry.arguments
                ?.getString(SmartHomeRoutes.ARG_DEVICE_ID)
                .orEmpty()
            val decodedId = Uri.decode(rawId)

            val vm: DeviceDetailViewModel = viewModel(
                key = "device_detail_${userKey}_$decodedId",
                factory = singleViewModelFactory {
                    DeviceDetailViewModel(
                        deviceId = decodedId,
                        authRepository = appContainer.authRepository,
                        homeRepository = appContainer.homeRepository,
                        deviceRepository = appContainer.deviceRepository,
                        realtimeRepository = appContainer.realtimeRepository,
                        onDeviceMutated = { devicesMutationVersion++ }
                    )
                }
            )
            DeviceDetailScreen(
                viewModel = vm,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
