package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.SessionStore
import com.example.data.model.SanitationCatalog
import com.example.data.repository.WashRepository
import com.example.ui.components.OfficerAvatar
import com.example.ui.screens.AppInfoScreen
import com.example.ui.screens.AttendanceScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.TealSecondary
import com.example.ui.theme.WashMobileTheme
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.WashViewModel
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val ROUTE_HOME = "home"
const val ROUTE_ATTENDANCE = "attendance"
const val ROUTE_HISTORY = "history"
const val ROUTE_PROFILE = "profile"
const val ROUTE_INFO = "info"

private enum class AppScreenState {
    WELCOME,
    APP_INFO,
    LOGIN,
    MAIN_APP
}

private data class DrawerMenuItem(
    val route: String,
    val labelRes: Int,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val accentColor: Color,
    val tag: String
)

private val drawerMenus = listOf(
    DrawerMenuItem(
        ROUTE_HOME, R.string.nav_home, "Beranda Petugas",
        Icons.Rounded.Home, Icons.Outlined.Home, Color(0xFF0EA5E9), "nav_home"
    ),
    DrawerMenuItem(
        ROUTE_ATTENDANCE, R.string.nav_attendance, "Absen & Tracking GPS",
        Icons.Rounded.Fingerprint, Icons.Outlined.Fingerprint, Color(0xFF10B981), "nav_attendance"
    ),
    DrawerMenuItem(
        ROUTE_HISTORY, R.string.nav_history, "Riwayat Pribadi Saya",
        Icons.Rounded.History, Icons.Outlined.History, Color(0xFFF59E0B), "nav_history"
    ),
    DrawerMenuItem(
        ROUTE_PROFILE, R.string.nav_profile, "Data & Profil Saya",
        Icons.Rounded.Person, Icons.Outlined.Person, Color(0xFF8B5CF6), "nav_profile"
    ),
    DrawerMenuItem(
        ROUTE_INFO, R.string.nav_info, "Info & Panduan Aplikasi",
        Icons.Rounded.Info, Icons.Outlined.Info, Color(0xFF14B8A6), "nav_info"
    )
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WashMobileTheme {
                WashAppRoot()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WashAppRoot() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val repository = remember(appContext) {
        val store = SessionStore(appContext)
        WashRepository(appContext, store)
    }

    val viewModel: WashViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                WashViewModel(repository)
            }
        }
    )

    val isLoggedIn by viewModel.isLoggedIn.collectAsStateWithLifecycle()
    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val officers by viewModel.officersState.collectAsStateWithLifecycle()
    val attendanceLocations by viewModel.attendanceLocationsState.collectAsStateWithLifecycle()
    val attendanceLogs by viewModel.attendanceLogsState.collectAsStateWithLifecycle()
    val isLiveTrackingActive by viewModel.isLiveTrackingActive.collectAsStateWithLifecycle()
    val trackerHealth by viewModel.trackerHealth.collectAsStateWithLifecycle()
    val outOfRadiusAlert by viewModel.outOfRadiusAlert.collectAsStateWithLifecycle()
    val attendanceSuccessAlert by viewModel.attendanceSuccessAlert.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentScreenState by remember { mutableStateOf(AppScreenState.WELCOME) }
    var permissionBump by remember { mutableStateOf(0) }
    var requestedAutoDriverPerm by remember { mutableStateOf(false) }

    val autoDriverPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            permissionBump++
        } else {
            viewModel.setLiveTrackingActive(false, isUserAction = false)
            viewModel.showMessage("Izin lokasi diperlukan agar tracking Sopir otomatis aktif di jam kerja.")
        }
    }

    LaunchedEffect(snackbarMessage) {
        if (snackbarMessage != null) {
            delay(4500L)
            viewModel.clearSnackbar()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshFromSheetsSilently()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isLoggedIn) {
        if (!isLoggedIn) {
            requestedAutoDriverPerm = false
        }
    }

    // Tracker GPS Live otomatis untuk Sopir saat jam kerja / saat mode live aktif
    DisposableEffect(isLoggedIn, isLiveTrackingActive, permissionBump) {
        if (!isLoggedIn || !isLiveTrackingActive) {
            onDispose {}
        } else {
            val hasFine = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasFine && !hasCoarse) {
                if (!requestedAutoDriverPerm) {
                    requestedAutoDriverPerm = true
                    autoDriverPermLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                } else {
                    viewModel.setLiveTrackingActive(false, isUserAction = false)
                }
                onDispose {}
            } else {
                val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)
                val cts = CancellationTokenSource()
                @SuppressLint("MissingPermission")
                runCatching {
                    fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                        .addOnSuccessListener { loc ->
                            if (loc != null) {
                                viewModel.sendTrackingPoint(loc.latitude, loc.longitude, silent = true)
                            } else {
                                fusedClient.lastLocation.addOnSuccessListener { lastLoc ->
                                    if (lastLoc != null) {
                                        viewModel.sendTrackingPoint(lastLoc.latitude, lastLoc.longitude, silent = true)
                                    }
                                }
                            }
                        }
                }
                val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 30_000L)
                    .setMinUpdateIntervalMillis(15_000L)
                    .build()
                val callback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        val loc = result.lastLocation ?: return
                        viewModel.sendTrackingPoint(loc.latitude, loc.longitude, silent = true)
                    }
                }
                @SuppressLint("MissingPermission")
                runCatching {
                    fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                }
                onDispose {
                    cts.cancel()
                    fusedClient.removeLocationUpdates(callback)
                }
            }
        }
    }

    val activeProfile = (userProfileState as? UiState.Success)?.data
    val activeUid = activeProfile?.uid.orEmpty()
    val isOfficerRegistered = activeUid.isNotBlank() &&
        officers.any { it.uid.equals(activeUid, ignoreCase = true) }
    val primaryLocation = attendanceLocations.firstOrNull { it.isActive }
        ?: attendanceLocations.firstOrNull()
        ?: SanitationCatalog.defaultLocations.first()
    val windowState = remember(primaryLocation, activeUid, attendanceLogs) {
        viewModel.evaluateWindow(primaryLocation, activeUid, attendanceLogs)
    }
    val attendanceWindowLabel = "Jam Absen: Pukul ${windowState.startText} s/d ${windowState.endText} WITA"

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                !isLoggedIn && currentScreenState == AppScreenState.WELCOME -> {
                    WelcomeScreen(
                        onOpenLogin = { currentScreenState = AppScreenState.LOGIN },
                        onOpenAppInfo = { currentScreenState = AppScreenState.APP_INFO },
                        attendanceWindowText = attendanceWindowLabel
                    )
                }
                !isLoggedIn && currentScreenState == AppScreenState.APP_INFO -> {
                    BackHandler { currentScreenState = AppScreenState.WELCOME }
                    AppInfoScreen(
                        attendanceWindowText = attendanceWindowLabel,
                        showBackTopBar = true,
                        onBack = { currentScreenState = AppScreenState.WELCOME },
                        onStartLogin = { currentScreenState = AppScreenState.LOGIN }
                    )
                }
                !isLoggedIn && currentScreenState == AppScreenState.LOGIN -> {
                    BackHandler { currentScreenState = AppScreenState.WELCOME }
                    LoginScreen(
                        officers = officers,
                        isBusy = isBusy,
                        onBackToWelcome = { currentScreenState = AppScreenState.WELCOME },
                        onRefreshSheets = { viewModel.refreshFromSheets() },
                        onLoginSuccess = { officer, pin ->
                            viewModel.loginOfficer(officer, pin) {
                                currentScreenState = AppScreenState.MAIN_APP
                            }
                        },
                        onShowMessage = viewModel::showMessage
                    )
                }
                else -> {
                    val navController = rememberNavController()
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HOME
                    val currentMenu = drawerMenus.firstOrNull { it.route == currentRoute } ?: drawerMenus.first()
                    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                    val scope = rememberCoroutineScope()

                    fun navigateDrawerTab(route: String) {
                        scope.launch { drawerState.close() }
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }

                    BackHandler(enabled = drawerState.isOpen) {
                        scope.launch { drawerState.close() }
                    }

                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        drawerContent = {
                            ModalDrawerSheet(
                                drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                                modifier = Modifier.width(304.dp)
                            ) {
                                // Header Panel Samping dengan Identitas Petugas & Lencana Keamanan
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(NavyDeep, TealSecondary)
                                            )
                                        )
                                        .padding(horizontal = 20.dp, vertical = 22.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                border = BorderStroke(2.dp, Color(0xFF38BDF8)),
                                                color = Color.Transparent
                                            ) {
                                                OfficerAvatar(
                                                    name = activeProfile?.displayName ?: "Petugas",
                                                    fotoProfil = activeProfile?.fotoProfil.orEmpty(),
                                                    size = 54.dp
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = activeProfile?.displayName?.ifBlank { "Petugas Kebersihan" } ?: "Petugas Kebersihan",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${activeProfile?.jabatan ?: "Petugas"} • ${activeProfile?.sektor ?: "-"}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = Color.White.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, Color(0xFF4ADE80).copy(alpha = 0.55f))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Shield,
                                                    contentDescription = null,
                                                    tint = Color(0xFF4ADE80),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = "Akses Pribadi Terkunci PIN",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                drawerMenus.forEach { menu ->
                                    val selected = currentRoute == menu.route
                                    NavigationDrawerItem(
                                        selected = selected,
                                        onClick = { navigateDrawerTab(menu.route) },
                                        icon = {
                                            DrawerColoredIcon(
                                                icon = if (selected) menu.selectedIcon else menu.unselectedIcon,
                                                tint = menu.accentColor,
                                                selected = selected,
                                                contentDescription = stringResource(menu.labelRes)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(menu.labelRes),
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        colors = NavigationDrawerItemDefaults.colors(
                                            selectedContainerColor = menu.accentColor.copy(alpha = 0.16f),
                                            selectedTextColor = menu.accentColor
                                        ),
                                        modifier = Modifier
                                            .padding(NavigationDrawerItemDefaults.ItemPadding)
                                            .testTag(menu.tag)
                                    )
                                }

                                Spacer(modifier = Modifier.weight(1f))
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                val syncColor = Color(0xFF3B82F6)
                                NavigationDrawerItem(
                                    selected = false,
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        viewModel.refreshFromSheets()
                                    },
                                    icon = {
                                        DrawerColoredIcon(
                                            icon = Icons.Rounded.Sync,
                                            tint = syncColor,
                                            selected = false,
                                            contentDescription = "Sinkronkan Data Sheet"
                                        )
                                    },
                                    label = { Text("Sinkronkan Google Sheet") },
                                    modifier = Modifier
                                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                                        .testTag("drawer_sync_item")
                                )

                                val logoutColor = Color(0xFFF43F5E)
                                NavigationDrawerItem(
                                    selected = false,
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        viewModel.logoutOfficer()
                                        currentScreenState = AppScreenState.WELCOME
                                    },
                                    icon = {
                                        DrawerColoredIcon(
                                            icon = Icons.AutoMirrored.Rounded.Logout,
                                            tint = logoutColor,
                                            selected = false,
                                            contentDescription = "Kunci dan Keluar"
                                        )
                                    },
                                    label = { Text("Kunci & Keluar", color = logoutColor) },
                                    modifier = Modifier
                                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                                        .padding(bottom = 12.dp)
                                        .testTag("drawer_logout_item")
                                )
                            }
                        }
                    ) {
                        Scaffold(
                            topBar = {
                                CenterAlignedTopAppBar(
                                    navigationIcon = {
                                        IconButton(
                                            onClick = { scope.launch { drawerState.open() } },
                                            modifier = Modifier.testTag("drawer_menu_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Menu,
                                                contentDescription = "Buka Menu Samping",
                                                tint = currentMenu.accentColor
                                            )
                                        }
                                    },
                                    title = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = currentMenu.selectedIcon,
                                                contentDescription = null,
                                                tint = currentMenu.accentColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = currentMenu.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    },
                                    actions = {
                                        IconButton(
                                            onClick = { viewModel.refreshFromSheets() },
                                            enabled = !isBusy,
                                            modifier = Modifier.testTag("topbar_sync_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Sync,
                                                contentDescription = "Sinkronkan Google Sheet",
                                                tint = Color(0xFF3B82F6)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .padding(end = 10.dp)
                                                .size(40.dp)
                                                .clickable { navigateDrawerTab(ROUTE_PROFILE) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            OfficerAvatar(
                                                name = activeProfile?.displayName ?: "P",
                                                fotoProfil = activeProfile?.fotoProfil.orEmpty(),
                                                size = 34.dp
                                            )
                                        }
                                    },
                                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    )
                                )
                            }
                        ) { innerScaffoldPadding ->
                            NavHost(
                                navController = navController,
                                startDestination = ROUTE_HOME,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerScaffoldPadding)
                            ) {
                                composable(ROUTE_HOME) {
                                    HomeScreen(
                                        userProfileState = userProfileState,
                                        locations = attendanceLocations,
                                        logs = attendanceLogs,
                                        windowState = windowState,
                                        isOfficerRegistered = isOfficerRegistered,
                                        isLiveTrackingActive = isLiveTrackingActive,
                                        trackerHealth = trackerHealth,
                                        isBusy = isBusy,
                                        onRefreshSheets = { viewModel.refreshFromSheets() },
                                        onOpenAttendance = { navigateDrawerTab(ROUTE_ATTENDANCE) },
                                        onOpenHistory = { navigateDrawerTab(ROUTE_HISTORY) },
                                        onOpenInfo = { navigateDrawerTab(ROUTE_INFO) }
                                    )
                                }

                                composable(ROUTE_ATTENDANCE) {
                                    AttendanceScreen(
                                        userProfileState = userProfileState,
                                        officers = officers,
                                        locations = attendanceLocations,
                                        logs = attendanceLogs,
                                        trackerHealth = trackerHealth,
                                        outOfRadiusAlert = outOfRadiusAlert,
                                        attendanceSuccessAlert = attendanceSuccessAlert,
                                        isBusy = isBusy,
                                        onRefreshSheets = { viewModel.refreshFromSheets() },
                                        onActivateUid = { uid -> viewModel.activateOfficerUid(uid) },
                                        onEvaluateWindow = viewModel::evaluateWindow,
                                        onCalculateDistance = viewModel::calculateDistanceMeters,
                                        onSubmitMorningCheckIn = { loc, lat, lng ->
                                            viewModel.submitMorningCheckIn(loc, lat, lng)
                                        },
                                        onShowOutOfRadiusAlert = viewModel::showOutOfRadiusAlert,
                                        onDismissOutOfRadiusAlert = viewModel::dismissOutOfRadiusAlert,
                                        onDismissAttendanceSuccessAlert = viewModel::dismissAttendanceSuccessAlert,
                                        onSubmitIjinSakit = { jenis, alasan, onDone ->
                                            viewModel.submitIjinSakit(jenis, alasan, onDone)
                                        },
                                        onSendTracking = { lat, lng ->
                                            viewModel.sendTrackingPoint(lat, lng)
                                        },
                                        onToggleLiveTracking = { active ->
                                            viewModel.setLiveTrackingActive(active)
                                        },
                                        onCheckTrackerStatus = { hasPerm, isGpsOn ->
                                            viewModel.checkTrackerStatus(hasPerm, isGpsOn)
                                        },
                                        onShowMessage = viewModel::showMessage
                                    )
                                }

                                composable(ROUTE_HISTORY) {
                                    HistoryScreen(
                                        logs = attendanceLogs,
                                        isBusy = isBusy,
                                        onRefreshSheets = { viewModel.refreshFromSheets() }
                                    )
                                }

                                composable(ROUTE_PROFILE) {
                                    ProfileScreen(
                                        userProfileState = userProfileState,
                                        logs = attendanceLogs,
                                        isOfficerRegistered = isOfficerRegistered,
                                        isBusy = isBusy,
                                        onSaveProfile = { uid, name, email, jabatan, sektor, phone, addr, foto ->
                                            viewModel.updateProfile(uid, name, email, jabatan, sektor, phone, addr, foto)
                                        },
                                        onLogout = {
                                            viewModel.logoutOfficer()
                                            currentScreenState = AppScreenState.WELCOME
                                        }
                                    )
                                }

                                composable(ROUTE_INFO) {
                                    AppInfoScreen(
                                        attendanceWindowText = attendanceWindowLabel,
                                        showBackTopBar = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!snackbarMessage.isNullOrBlank()) {
                CenteredSystemMessageOverlay(
                    message = snackbarMessage.orEmpty(),
                    onDismiss = viewModel::clearSnackbar
                )
            }
        }
    }
}

@Composable
private fun CenteredSystemMessageOverlay(
    message: String,
    onDismiss: () -> Unit
) {
    val badgeTitle = when {
        message.contains("PIN", ignoreCase = true) || message.contains("dikunci", ignoreCase = true) -> "KEAMANAN SESI"
        message.contains("Tracking", ignoreCase = true) || message.contains("GPS", ignoreCase = true) -> "PELACAK GPS"
        message.contains("Sinkron", ignoreCase = true) || message.contains("Google Sheet", ignoreCase = true) -> "SINKRON GOOGLE SHEET"
        message.contains("Selamat datang", ignoreCase = true) -> "SELAMAT BERTUGAS"
        else -> "INFORMASI SISTEM"
    }
    val skyBlue = Color(0xFF38BDF8)
    val deepNavy = Color(0xFF0F172A)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.54f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, skyBlue.copy(alpha = 0.6f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("centered_system_message_card")
        ) {
            Column(
                modifier = Modifier.padding(bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    deepNavy,
                                    Color(0xFF1E3A8A).copy(alpha = 0.85f),
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        )
                        .padding(top = 18.dp, bottom = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(2.dp, skyBlue),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .width(156.dp)
                            .height(208.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_message_female_guide),
                            contentDescription = "Asisten informasi sistem petugas",
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = skyBlue.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, skyBlue.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = badgeTitle,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = skyBlue,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0EA5E9),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(48.dp)
                        .testTag("centered_message_dismiss_button")
                ) {
                    Text("Mengerti", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DrawerColoredIcon(
    icon: ImageVector,
    tint: Color,
    selected: Boolean,
    contentDescription: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) tint else tint.copy(alpha = 0.16f),
        modifier = Modifier.size(34.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (selected) Color.White else tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

