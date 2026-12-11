package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.isFirebaseConfigured
import com.example.auth.signOutUser
import com.example.data.LocalSoilSenseStore
import com.example.data.SoilSenseDataSource
import com.example.data.SoilSenseRepository
import com.example.data.local.OfflineFirstRepository
import com.example.hardware.Esp32BleManager
import com.example.hardware.Esp32WifiClient
import com.example.localization.AppStrings
import com.example.localization.LanguagePreferences
import com.example.localization.LocalAppLanguage
import com.example.localization.LocalAppStrings
import com.example.localization.LocalLanguageChangeHandler
import com.example.localization.stringsForLanguage
import com.example.navigation.SoilSenseRoutes
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AccountSetupScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CropScanScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.EditProfileScreen
import com.example.ui.screens.Esp32GuideScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LogReadingScreen
import com.example.ui.screens.PlotsScreen
import com.example.ui.screens.SensorCalibrationScreen
import com.example.ui.screens.SoilParametersScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TipsScreen
import com.example.ui.theme.SoilSenseTheme
import com.example.viewmodel.SoilSenseViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (isFirebaseConfigured(this) && BuildConfig.DEBUG) {
            runCatching {
                Firebase.appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
            }
        }
        setContent {
            var appLanguage by remember {
                mutableStateOf(LanguagePreferences.load(this@MainActivity))
            }
            CompositionLocalProvider(
                LocalAppLanguage provides appLanguage,
                LocalAppStrings provides stringsForLanguage(appLanguage),
                LocalLanguageChangeHandler provides { newLang ->
                    appLanguage = newLang
                    LanguagePreferences.save(this@MainActivity, newLang)
                }
            ) {
                SoilSenseTheme {
                    SoilSenseAppRoot()
                }
            }
        }
    }
}

private data class NavDestination(
    val route: String,
    val labelOf: (AppStrings) -> String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val AppDestinations = listOf(
    NavDestination(SoilSenseRoutes.HOME, { it.navHome }, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    NavDestination(SoilSenseRoutes.HISTORY, { it.navHistory }, Icons.Rounded.History, Icons.Outlined.History, "nav_history"),
    NavDestination(SoilSenseRoutes.TIPS, { it.navTips }, Icons.Rounded.Lightbulb, Icons.Outlined.Lightbulb, "nav_tips"),
    NavDestination(SoilSenseRoutes.PROFILE, { it.navProfile }, Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile")
)

@Composable
fun SoilSenseAppRoot() {
    val context = LocalContext.current
    val firebaseReady = remember(context) { isFirebaseConfigured(context) }
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var isLocalSession by rememberSaveable { mutableStateOf(LanguagePreferences.isLocalSessionActive(context)) }
    var currentUser by remember {
        mutableStateOf<FirebaseUser?>(if (firebaseReady) Firebase.auth.currentUser else null)
    }

    LaunchedEffect(Unit) {
        delay(1100L)
        showSplash = false
    }

    DisposableEffect(firebaseReady) {
        if (!firebaseReady) {
            onDispose {}
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            Firebase.auth.addAuthStateListener(listener)
            onDispose { Firebase.auth.removeAuthStateListener(listener) }
        }
    }

    if (showSplash) {
        SplashScreen()
        return
    }

    val user = currentUser
    if (user == null && !isLocalSession) {
        AuthScreen(
            isFirebaseConfigured = firebaseReady,
            onAuthSuccess = {
                if (firebaseReady) {
                    LanguagePreferences.setLocalSessionActive(context, false)
                    isLocalSession = false
                    currentUser = Firebase.auth.currentUser
                }
            },
            onContinueOffline = {
                LanguagePreferences.setLocalSessionActive(context, true)
                isLocalSession = true
            }
        )
    } else if (user != null) {
        key(user.uid) {
            AuthenticatedSoilSenseApp(
                currentUserId = user.uid,
                userEmail = user.email.orEmpty(),
                userDisplayName = user.displayName.orEmpty(),
                useCloudFirestore = true,
                onSignedOut = { currentUser = null }
            )
        }
    } else {
        key(LocalSoilSenseStore.LOCAL_USER_ID) {
            AuthenticatedSoilSenseApp(
                currentUserId = LocalSoilSenseStore.LOCAL_USER_ID,
                userEmail = "Local Farm Workspace",
                userDisplayName = "",
                useCloudFirestore = false,
                onSignedOut = {
                    LanguagePreferences.setLocalSessionActive(context, false)
                    isLocalSession = false
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedSoilSenseApp(
    currentUserId: String,
    userEmail: String,
    userDisplayName: String,
    useCloudFirestore: Boolean,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: SoilSenseViewModel = viewModel(
        key = "${currentUserId}_$useCloudFirestore",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val cloudRepo = if (useCloudFirestore) {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    SoilSenseRepository(FirebaseFirestore.getInstance(databaseId))
                } else {
                    null
                }
                val offlineFirst = OfflineFirstRepository(app, cloudRepo)
                SoilSenseViewModel(
                    repository = offlineFirst,
                    bleManager = Esp32BleManager(app),
                    wifiClient = Esp32WifiClient(),
                    currentUserId = currentUserId,
                    initialEmail = userEmail,
                    initialDisplayName = userDisplayName,
                    appContext = app.applicationContext
                )
            }
        }
    )

    LaunchedEffect(currentUserId, useCloudFirestore) {
        val appCtx = context.applicationContext
        val cloudRepo = if (useCloudFirestore) {
            val databaseId = appCtx.getString(R.string.firestore_database_id)
            SoilSenseRepository(FirebaseFirestore.getInstance(databaseId))
        } else null
        val offlineFirst = OfflineFirstRepository(appCtx, cloudRepo)
        offlineFirst.importLegacyLocalJsonIfNeeded()
        if (useCloudFirestore) {
            offlineFirst.migrateLocalFarmToCloudIfNeeded(currentUserId)
            offlineFirst.startCloudMirror(currentUserId, scope)
            offlineFirst.flushPendingSync(currentUserId)
        }
    }

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val plotsState by viewModel.plotsState.collectAsStateWithLifecycle()
    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
    val readingsState by viewModel.readingsState.collectAsStateWithLifecycle()
    val bleState by viewModel.bleState.collectAsStateWithLifecycle()
    val selectedPlotId by viewModel.selectedPlotId.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val activities by viewModel.activitiesState.collectAsStateWithLifecycle()
    val shareMembers by viewModel.shareMembersState.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val weatherSummary by viewModel.weatherState.collectAsStateWithLifecycle()
    val aiDosage by viewModel.aiDosageState.collectAsStateWithLifecycle()
    val aiPhotoDiagnosis by viewModel.aiPhotoState.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedbackMessage) {
        feedbackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    val handleSignOut: () -> Unit = {
        if (!useCloudFirestore) {
            viewModel.cleanupHardware()
            onSignedOut()
        } else {
            signOutUser(
                credentialManager = credentialManager,
                scope = scope,
                onBeforeSignOut = { viewModel.cleanupHardware() },
                onSignOutComplete = onSignedOut
            )
        }
    }

    when (val pState = profileState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = strings.loadingAccount,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Unable to sync your profile",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = pState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        is UiState.Success -> {
            val profile = pState.data
            if (profile == null || !profile.profileCompleted) {
                AccountSetupScreen(
                    initialFullName = profile?.fullName?.takeIf { it.isNotBlank() } ?: userDisplayName,
                    email = userEmail,
                    isBusy = isBusy,
                    onCompleteSetup = { fullName, farmName, location, soilType, farmScale, tempUnit, createPlot, plotName, crop ->
                        viewModel.saveAccountProfile(
                            fullName = fullName,
                            farmName = farmName,
                            location = location,
                            soilType = soilType,
                            farmScale = farmScale,
                            tempUnit = tempUnit,
                            createStarterPlot = createPlot,
                            starterPlotName = plotName,
                            starterCrop = crop
                        )
                    },
                    onSignOut = handleSignOut
                )
            } else {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route ?: SoilSenseRoutes.HOME
                val showTopLevelNav = currentRoute in SoilSenseRoutes.topLevelRoutes

                val navigateTopLevel: (String) -> Unit = { route ->
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }

                val plots = (plotsState as? UiState.Success)?.data.orEmpty()
                val devices = (devicesState as? UiState.Success)?.data.orEmpty()
                val readings = (readingsState as? UiState.Success)?.data.orEmpty()
                val activePlot = plots.firstOrNull { it.id == selectedPlotId } ?: plots.firstOrNull()
                val latestReadingForPlot = remember(readings, activePlot) {
                    if (activePlot == null) null else readings.firstOrNull { it.plotId == activePlot.id }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 600.dp

                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                        bottomBar = {
                            if (!useNavRail && showTopLevelNav) {
                                NavigationBar {
                                    AppDestinations.forEach { dest ->
                                        val selected = currentRoute == dest.route
                                        val label = dest.labelOf(strings)
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateTopLevel(dest.route) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = label
                                                )
                                            },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag(dest.testTag)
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
                            if (useNavRail && showTopLevelNav) {
                                NavigationRail(modifier = Modifier.fillMaxHeight()) {
                                    AppDestinations.forEach { dest ->
                                        val selected = currentRoute == dest.route
                                        val label = dest.labelOf(strings)
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { navigateTopLevel(dest.route) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = label
                                                )
                                            },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag(dest.testTag)
                                        )
                                    }
                                }
                            }

                            NavHost(
                                navController = navController,
                                startDestination = SoilSenseRoutes.HOME,
                                enterTransition = {
                                    if (targetState.destination.route in SoilSenseRoutes.topLevelRoutes) {
                                        fadeIn(animationSpec = tween(180))
                                    } else {
                                        slideInHorizontally(
                                            initialOffsetX = { it / 4 },
                                            animationSpec = tween(220)
                                        ) + fadeIn(animationSpec = tween(220))
                                    }
                                },
                                exitTransition = {
                                    fadeOut(animationSpec = tween(160))
                                },
                                popEnterTransition = {
                                    fadeIn(animationSpec = tween(180))
                                },
                                popExitTransition = {
                                    if (initialState.destination.route in SoilSenseRoutes.topLevelRoutes) {
                                        ExitTransition.None
                                    } else {
                                        slideOutHorizontally(
                                            targetOffsetX = { it / 4 },
                                            animationSpec = tween(200)
                                        ) + fadeOut(animationSpec = tween(200))
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                // 1. Home Screen
                                composable(SoilSenseRoutes.HOME) {
                                    DashboardScreen(
                                        profile = profile,
                                        plots = plots,
                                        devices = devices,
                                        readings = readings,
                                        selectedPlotId = selectedPlotId,
                                        bleState = bleState,
                                        isBusy = isBusy,
                                        weatherSummary = weatherSummary,
                                        pendingSyncCount = pendingSyncCount,
                                        onSelectPlot = { viewModel.selectPlot(it) },
                                        onOpenParameters = { navController.navigate(SoilSenseRoutes.SOIL_PARAMETERS) },
                                        onOpenTipsTab = { navigateTopLevel(SoilSenseRoutes.TIPS) },
                                        onOpenPlots = { navController.navigate(SoilSenseRoutes.PLOTS) },
                                        onOpenDevices = { navController.navigate(SoilSenseRoutes.ESP32_DEVICES) },
                                        onOpenLogReading = { navController.navigate(SoilSenseRoutes.LOG_READING) },
                                        onSyncWifiDevice = { dev, plotId -> viewModel.syncWifiEsp32(dev, plotId) },
                                        onToggleIrrigation = { plot, pumpOn, autoMode, dev ->
                                            viewModel.togglePlotIrrigation(plot, pumpOn, autoMode, dev)
                                        },
                                        onRefreshWeather = { loc -> viewModel.refreshWeather(loc) },
                                        onFlushSync = { viewModel.flushPendingCloudSync() }
                                    )
                                }

                                // 2. Soil History Screen
                                composable(SoilSenseRoutes.HISTORY) {
                                    HistoryScreen(
                                        plots = plots,
                                        devices = devices,
                                        readings = readings,
                                        selectedPlotId = selectedPlotId,
                                        bleState = bleState,
                                        tempUnit = profile.resolvedTempUnit(),
                                        farmName = profile.farmName,
                                        onSelectPlot = { viewModel.selectPlot(it) },
                                        onOpenPlots = { navController.navigate(SoilSenseRoutes.PLOTS) },
                                        onOpenDevices = { navController.navigate(SoilSenseRoutes.ESP32_DEVICES) },
                                        onOpenLogReading = { navController.navigate(SoilSenseRoutes.LOG_READING) },
                                        onDeleteReading = { viewModel.deleteReading(it) },
                                        onShowMessage = { viewModel.postFeedback(it) }
                                    )
                                }

                                // 3. Smart Recommendations (Tips) Screen
                                composable(SoilSenseRoutes.TIPS) {
                                    TipsScreen(
                                        plots = plots,
                                        devices = devices,
                                        readings = readings,
                                        selectedPlotId = selectedPlotId,
                                        bleState = bleState,
                                        aiDosage = aiDosage,
                                        isAiBusy = isAiBusy,
                                        onSelectPlot = { viewModel.selectPlot(it) },
                                        onOpenDevices = { navController.navigate(SoilSenseRoutes.ESP32_DEVICES) },
                                        onOpenLogReading = { navController.navigate(SoilSenseRoutes.LOG_READING) },
                                        onOpenCropScan = {
                                            viewModel.clearPhotoDiagnosis()
                                            navController.navigate(SoilSenseRoutes.CROP_SCAN)
                                        },
                                        onGenerateAiDosage = { plot, latest, recent, lang ->
                                            viewModel.generateAiDosagePlan(plot, latest, recent, lang)
                                        }
                                    )
                                }

                                // 4. Profile Screen
                                composable(SoilSenseRoutes.PROFILE) {
                                    AccountScreen(
                                        profile = profile,
                                        devices = devices,
                                        bleState = bleState,
                                        plotsCount = plots.size,
                                        readingsCount = readings.size,
                                        shareMembers = shareMembers,
                                        onOpenDevices = { navController.navigate(SoilSenseRoutes.ESP32_DEVICES) },
                                        onOpenPlots = { navController.navigate(SoilSenseRoutes.PLOTS) },
                                        onOpenEditProfile = { navController.navigate(SoilSenseRoutes.EDIT_PROFILE) },
                                        onOpenCalibration = { navController.navigate(SoilSenseRoutes.SENSOR_CALIBRATION) },
                                        onUpdateTempUnit = { unit ->
                                            viewModel.saveAccountProfile(
                                                fullName = profile.fullName,
                                                farmName = profile.farmName,
                                                location = profile.location,
                                                soilType = profile.resolvedSoilType(),
                                                farmScale = profile.resolvedFarmScale(),
                                                tempUnit = unit
                                            )
                                        },
                                        onToggleBackgroundSync = { viewModel.setBackgroundWifiSyncEnabled(it) },
                                        onInviteMember = { email, name, role ->
                                            viewModel.inviteFarmMember(email, name, role)
                                        },
                                        onRemoveMember = { viewModel.removeFarmMember(it) },
                                        onSignOut = handleSignOut
                                    )
                                }

                                // 5. Soil Parameters Detail Screen
                                composable(SoilSenseRoutes.SOIL_PARAMETERS) {
                                    SoilParametersScreen(
                                        plot = activePlot,
                                        latestReading = latestReadingForPlot,
                                        devices = devices,
                                        bleState = bleState,
                                        tempUnit = profile.resolvedTempUnit(),
                                        onBack = { navController.popBackStack() },
                                        onOpenDevices = { navController.navigate(SoilSenseRoutes.ESP32_DEVICES) },
                                        onOpenLogReading = { navController.navigate(SoilSenseRoutes.LOG_READING) }
                                    )
                                }

                                // 6. Log Soil Reading Screen
                                composable(SoilSenseRoutes.LOG_READING) {
                                    LogReadingScreen(
                                        plots = plots,
                                        initialPlotId = activePlot?.id,
                                        devices = devices,
                                        bleState = bleState,
                                        isBusy = isBusy,
                                        tempUnit = profile.resolvedTempUnit(),
                                        onBack = { navController.popBackStack() },
                                        onOpenDevices = { navController.navigate(SoilSenseRoutes.ESP32_DEVICES) },
                                        onOpenPlots = { navController.navigate(SoilSenseRoutes.PLOTS) },
                                        onSubmit = { plotId, m, t, ph, n, p, k, note ->
                                            viewModel.logManualReading(plotId, m, t, ph, n, p, k, note)
                                        }
                                    )
                                }

                                // 7. ESP32 Sensor Hub Screen
                                composable(SoilSenseRoutes.ESP32_DEVICES) {
                                    DevicesScreen(
                                        devices = devices,
                                        plots = plots,
                                        bleState = bleState,
                                        isBusy = isBusy,
                                        onStartBleScan = { viewModel.startBleScan() },
                                        onStopBleScan = { viewModel.stopBleScan() },
                                        onConnectBle = { addr, name -> viewModel.connectBleDevice(addr, name) },
                                        onDisconnectBle = { viewModel.disconnectBleDevice() },
                                        onRegisterDevice = { name, type, addr, plotId, dry, wet ->
                                            viewModel.registerEsp32Device(name, type, addr, plotId, dry, wet)
                                        },
                                        onUpdateDevice = { dev, name, addr, plotId, dry, wet ->
                                            viewModel.updateEsp32Device(dev, name, addr, plotId, dry, wet)
                                        },
                                        onDeleteDevice = { viewModel.deleteEsp32Device(it) },
                                        onSyncWifiDevice = { viewModel.syncWifiEsp32(it) },
                                        onProvisionWifiOverBle = { ssid, pass ->
                                            viewModel.provisionWifiOverBle(ssid, pass)
                                        },
                                        onStartBleBackgroundService = { devName ->
                                            viewModel.startBleBackgroundService(devName)
                                        },
                                        onShowMessage = { viewModel.postFeedback(it) },
                                        onOpenFirmwareGuide = { navController.navigate(SoilSenseRoutes.ESP32_GUIDE) },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                // 8. ESP32 Wiring & Firmware Guide Screen
                                composable(SoilSenseRoutes.ESP32_GUIDE) {
                                    Esp32GuideScreen(
                                        devices = devices,
                                        bleState = bleState,
                                        onBack = { navController.popBackStack() },
                                        onShowMessage = { viewModel.postFeedback(it) }
                                    )
                                }

                                // 9. Field Plots & Plot Detail Screen
                                composable(SoilSenseRoutes.PLOTS) {
                                    PlotsScreen(
                                        plots = plots,
                                        devices = devices,
                                        readings = readings,
                                        tempUnit = profile.resolvedTempUnit(),
                                        onCreatePlot = { name, crop, soil, area, mMin, mMax, pMin, pMax, notes ->
                                            viewModel.createPlot(name, crop, soil, area, mMin, mMax, pMin, pMax, notes)
                                        },
                                        onUpdatePlot = { id, name, crop, soil, area, mMin, mMax, pMin, pMax, devId, notes ->
                                            viewModel.updatePlot(id, name, crop, soil, area, mMin, mMax, pMin, pMax, devId, notes)
                                        },
                                        onDeletePlot = { viewModel.deletePlot(it) },
                                        onLogManualReading = { plotId, m, t, ph, n, p, k, note ->
                                            viewModel.logManualReading(plotId, m, t, ph, n, p, k, note)
                                        },
                                        onDeleteReading = { viewModel.deleteReading(it) },
                                        bleState = bleState,
                                        activities = activities,
                                        onAddActivity = { plotId, type, title, qty, dur, cost, notes ->
                                            viewModel.logFarmActivity(plotId, type, title, qty, dur, cost, notes)
                                        },
                                        onDeleteActivity = { viewModel.deleteFarmActivity(it) },
                                        onOpenDevices = { navController.navigate(SoilSenseRoutes.ESP32_DEVICES) },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                // 12. Leaf & Soil Photo Diagnosis Screen (CameraX + Gemini Vision)
                                composable(SoilSenseRoutes.CROP_SCAN) {
                                    CropScanScreen(
                                        plot = activePlot,
                                        latestReading = latestReadingForPlot,
                                        devices = devices,
                                        bleState = bleState,
                                        diagnosis = aiPhotoDiagnosis,
                                        isAiBusy = isAiBusy,
                                        onAnalyzePhoto = { bmp, plot, reading, note, lang ->
                                            viewModel.diagnoseCropPhoto(bmp, plot, reading, note, lang)
                                        },
                                        onBack = { navController.popBackStack() },
                                        onOpenDevices = { navController.navigate(SoilSenseRoutes.ESP32_DEVICES) }
                                    )
                                }

                                // 10. Sensor Calibration Screen
                                composable(SoilSenseRoutes.SENSOR_CALIBRATION) {
                                    SensorCalibrationScreen(
                                        devices = devices,
                                        bleState = bleState,
                                        onBack = { navController.popBackStack() },
                                        onOpenDevices = { navController.navigate(SoilSenseRoutes.ESP32_DEVICES) },
                                        onCalibrationComplete = { msg ->
                                            viewModel.postFeedback(msg)
                                        }
                                    )
                                }

                                // 11. Edit Account & Farm Profile Screen
                                composable(SoilSenseRoutes.EDIT_PROFILE) {
                                    EditProfileScreen(
                                        profile = profile,
                                        devices = devices,
                                        bleState = bleState,
                                        isBusy = isBusy,
                                        onBack = { navController.popBackStack() },
                                        onOpenDevices = { navController.navigate(SoilSenseRoutes.ESP32_DEVICES) },
                                        onSaveProfile = { fullName, farmName, loc, soil, scale, unit ->
                                            viewModel.saveAccountProfile(
                                                fullName = fullName,
                                                farmName = farmName,
                                                location = loc,
                                                soilType = soil,
                                                farmScale = scale,
                                                tempUnit = unit
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
