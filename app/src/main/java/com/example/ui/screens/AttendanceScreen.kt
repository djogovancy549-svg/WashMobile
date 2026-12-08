package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.AttendanceLocationSetting
import com.example.data.model.AttendanceLog
import com.example.data.model.AttendanceRecordType
import com.example.data.model.AttendanceSuccessAlert
import com.example.data.model.AttendanceWindowPhase
import com.example.data.model.AttendanceWindowState
import com.example.data.model.OfficerMember
import com.example.data.model.OutOfRadiusAlert
import com.example.data.model.SanitationCatalog
import com.example.data.model.TrackerHealthStatus
import com.example.data.model.UserProfile
import com.example.ui.components.OfficerAvatar
import com.example.ui.viewmodel.UiState
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.delay

private enum class PendingGpsAction {
    NONE,
    CHECK_IN,
    TRACKING,
    ENABLE_LIVE_TRACKER
}

@Composable
fun AttendanceScreen(
    userProfileState: UiState<UserProfile?>,
    officers: List<OfficerMember>,
    locations: List<AttendanceLocationSetting>,
    logs: List<AttendanceLog>,
    trackerHealth: TrackerHealthStatus,
    outOfRadiusAlert: OutOfRadiusAlert?,
    attendanceSuccessAlert: AttendanceSuccessAlert?,
    isBusy: Boolean,
    onRefreshSheets: () -> Unit,
    onActivateUid: (String) -> Unit,
    onEvaluateWindow: (AttendanceLocationSetting, String, List<AttendanceLog>) -> AttendanceWindowState,
    onCalculateDistance: (Double, Double, Double, Double) -> Int,
    onSubmitMorningCheckIn: (AttendanceLocationSetting, Double, Double) -> Unit,
    onShowOutOfRadiusAlert: (OutOfRadiusAlert) -> Unit,
    onDismissOutOfRadiusAlert: () -> Unit,
    onDismissAttendanceSuccessAlert: () -> Unit,
    onSubmitIjinSakit: (jenis: String, alasan: String, onDone: () -> Unit) -> Unit,
    onSendTracking: (Double, Double) -> Unit,
    onToggleLiveTracking: (Boolean) -> Unit,
    onCheckTrackerStatus: (hasPermission: Boolean, isGpsEnabled: Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fusedClient = remember(context) { LocationServices.getFusedLocationProviderClient(context) }

    val profile = (userProfileState as? UiState.Success)?.data
    val activeUid = profile?.uid.orEmpty()
    val registeredOfficer = officers.firstOrNull { it.uid.equals(activeUid, ignoreCase = true) }

    val activeLocations = remember(locations) {
        locations.filter { it.isActive }.ifEmpty { SanitationCatalog.defaultLocations }
    }
    var selectedLocationId by remember(activeLocations) {
        mutableStateOf(activeLocations.firstOrNull()?.locationId ?: "LOC-01")
    }
    val selectedLocation = activeLocations.firstOrNull { it.locationId == selectedLocationId }
        ?: activeLocations.firstOrNull()
        ?: SanitationCatalog.defaultLocations.first()

    // Re-evaluate time window every 20 seconds so countdown stays fresh
    var clockTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000L)
            clockTick++
        }
    }
    val windowState = remember(selectedLocation, activeUid, logs, clockTick) {
        onEvaluateWindow(selectedLocation, activeUid, logs)
    }

    var deviceLat by remember { mutableStateOf<Double?>(null) }
    var deviceLng by remember { mutableStateOf<Double?>(null) }
    var gpsLoading by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf(PendingGpsAction.NONE) }

    var showIjinDialog by remember { mutableStateOf(false) }

    fun hasLocationPermission(): Boolean {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return hasFine || hasCoarse
    }

    LaunchedEffect(Unit) {
        onCheckTrackerStatus(hasLocationPermission(), isDeviceLocationEnabled(context))
    }

    @SuppressLint("MissingPermission")
    fun fetchCurrentGps(action: PendingGpsAction) {
        gpsLoading = true
        val cts = CancellationTokenSource()
        fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    gpsLoading = false
                    deviceLat = loc.latitude
                    deviceLng = loc.longitude
                    when (action) {
                        PendingGpsAction.CHECK_IN -> onSubmitMorningCheckIn(selectedLocation, loc.latitude, loc.longitude)
                        PendingGpsAction.TRACKING -> onSendTracking(loc.latitude, loc.longitude)
                        PendingGpsAction.ENABLE_LIVE_TRACKER -> {
                            onToggleLiveTracking(true)
                            onSendTracking(loc.latitude, loc.longitude)
                        }
                        PendingGpsAction.NONE -> Unit
                    }
                } else {
                    fusedClient.lastLocation.addOnSuccessListener { lastLoc ->
                        gpsLoading = false
                        if (lastLoc != null) {
                            deviceLat = lastLoc.latitude
                            deviceLng = lastLoc.longitude
                            when (action) {
                                PendingGpsAction.CHECK_IN -> onSubmitMorningCheckIn(selectedLocation, lastLoc.latitude, lastLoc.longitude)
                                PendingGpsAction.TRACKING -> onSendTracking(lastLoc.latitude, lastLoc.longitude)
                                PendingGpsAction.ENABLE_LIVE_TRACKER -> {
                                    onToggleLiveTracking(true)
                                    onSendTracking(lastLoc.latitude, lastLoc.longitude)
                                }
                                PendingGpsAction.NONE -> Unit
                            }
                        } else {
                            if (action == PendingGpsAction.ENABLE_LIVE_TRACKER) {
                                onToggleLiveTracking(true)
                            }
                            onShowMessage("Lokasi GPS belum terbaca. Pastikan GPS perangkat aktif.")
                        }
                    }.addOnFailureListener {
                        gpsLoading = false
                        onShowMessage("Gagal membaca GPS perangkat.")
                    }
                }
            }
            .addOnFailureListener {
                gpsLoading = false
                onShowMessage("Gagal mengambil koordinat GPS.")
            }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val action = pendingAction
        pendingAction = PendingGpsAction.NONE
        if (granted) {
            fetchCurrentGps(action)
            onCheckTrackerStatus(true, isDeviceLocationEnabled(context))
        } else {
            onShowMessage("Izin lokasi diperlukan untuk cek radius absen dan tracking.")
            onCheckTrackerStatus(false, isDeviceLocationEnabled(context))
        }
    }

    fun requestLocationAndRun(action: PendingGpsAction) {
        if (hasLocationPermission()) {
            fetchCurrentGps(action)
        } else {
            pendingAction = action
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val currentDistance = if (deviceLat != null && deviceLng != null) {
        onCalculateDistance(deviceLat!!, deviceLng!!, selectedLocation.latitude, selectedLocation.longitude)
    } else {
        null
    }

    val skyBlueColor = Color(0xFF0EA5E9)
    val emeraldColor = Color(0xFF10B981)
    val amberColor = Color(0xFFF59E0B)
    val violetColor = Color(0xFF8B5CF6)
    val tealColor = Color(0xFF14B8A6)
    val royalBlueColor = Color(0xFF3B82F6)
    val roseColor = Color(0xFFF43F5E)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Absen Petugas Kebersihan",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "Absen awal ${windowState.startText} - ${windowState.endText} (hanya absen masuk)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = royalBlueColor.copy(alpha = 0.14f)
                    ) {
                        IconButton(
                            onClick = onRefreshSheets,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("attendance_sync_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = "Muat Ulang Lokasi & Petugas dari Google Sheet",
                                tint = royalBlueColor
                            )
                        }
                    }
                }
            }

            // Strict Discipline Status Banner
            item {
                val windowAccent = when {
                    windowState.alreadyCheckedInToday -> emeraldColor
                    windowState.phase == AttendanceWindowPhase.OPEN -> tealColor
                    windowState.phase == AttendanceWindowPhase.BEFORE_OPEN -> amberColor
                    else -> roseColor
                }
                val headline = when {
                    windowState.alreadyCheckedInToday -> "Sudah Absen Awal Hari Ini ✓"
                    windowState.phase == AttendanceWindowPhase.OPEN -> "Waktu Absen Aktif (${windowState.startText} - ${windowState.endText})"
                    windowState.phase == AttendanceWindowPhase.BEFORE_OPEN -> "Absen Belum Dibuka (Mulai ${windowState.startText})"
                    else -> "Batas Akhir Absen Lewat (Tutup ${windowState.endText})"
                }
                val detail = when {
                    windowState.alreadyCheckedInToday ->
                        "Absen hanya diambil 1 kali pada awal pagi. Terima kasih sudah tertib."
                    windowState.phase == AttendanceWindowPhase.OPEN -> {
                        val h = windowState.remainingMinutes / 60
                        val m = windowState.remainingMinutes % 60
                        "Jam sekarang ${windowState.currentTimeText} • Sisa waktu ${h}j ${m}m sebelum batas akhir ${windowState.endText}."
                    }
                    windowState.phase == AttendanceWindowPhase.BEFORE_OPEN ->
                        "Jam sekarang ${windowState.currentTimeText}. Petugas dapat melakukan absen awal mulai pukul ${windowState.startText}."
                    else ->
                        "Jam sekarang ${windowState.currentTimeText}. Melewati batas akhir ${windowState.endText} — ajukan Ijin / Sakit bila berhalangan."
                }
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = windowAccent.copy(alpha = 0.12f)),
                    border = BorderStroke(1.dp, windowAccent.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("attendance_window_card")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = windowAccent,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (windowState.alreadyCheckedInToday) Icons.Rounded.CheckCircle else Icons.Rounded.AccessTime,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = headline,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            // Officer Verification Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (registeredOfficer != null) tealColor.copy(alpha = 0.45f)
                        else roseColor.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                OfficerAvatar(
                                    name = registeredOfficer?.nama ?: profile?.displayName ?: "P",
                                    fotoProfil = registeredOfficer?.fotoProfil ?: profile?.fotoProfil.orEmpty(),
                                    size = 42.dp
                                )
                                Column {
                                    Text(
                                        text = "Petugas Bertugas",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = (registeredOfficer?.nama ?: profile?.displayName)?.ifBlank { "-" } ?: "-",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = tealColor.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = "Akun Terlindungi PIN",
                                        tint = tealColor,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "PIN Aktif",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tealColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (registeredOfficer != null) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = if (registeredOfficer != null) emeraldColor else roseColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (registeredOfficer != null) {
                                    "${registeredOfficer.jabatan} • Sektor ${registeredOfficer.sektor} (Data Pribadi)"
                                } else {
                                    "Pilih nama Anda pada halaman masuk atau muat ulang Google Sheet."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Admin Attendance Location Card + Actions
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pilih Lokasi Absen Kerja",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selectedLocation.fromRemoteSheet) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            ) {
                                Text(
                                    text = if (selectedLocation.fromRemoteSheet) "Terhubung Sheet" else "Siap",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            activeLocations.forEach { loc ->
                                FilterChip(
                                    selected = loc.locationId == selectedLocation.locationId,
                                    onClick = { selectedLocationId = loc.locationId },
                                    label = { Text(loc.locationName) }
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = skyBlueColor.copy(alpha = 0.16f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        tint = skyBlueColor
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = selectedLocation.locationName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (selectedLocation.address.isNotBlank()) {
                                    Text(
                                        text = selectedLocation.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "Koordinat: ${selectedLocation.latitude}, ${selectedLocation.longitude} • Radius: ${selectedLocation.radiusMeters} m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = skyBlueColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (deviceLat != null && deviceLng != null) {
                                        "GPS Anda: ${"%.5f".format(deviceLat)}, ${"%.5f".format(deviceLng)}"
                                    } else {
                                        "GPS belum dicek"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (currentDistance != null) {
                                    val ok = currentDistance <= selectedLocation.radiusMeters
                                    Text(
                                        text = if (ok) {
                                            "Dalam radius (${currentDistance} m / batas ${selectedLocation.radiusMeters} m)"
                                        } else {
                                            "Di luar radius (${currentDistance} m / batas ${selectedLocation.radiusMeters} m)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ok) emeraldColor else roseColor
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { requestLocationAndRun(PendingGpsAction.NONE) },
                                enabled = !gpsLoading && !isBusy,
                                border = BorderStroke(1.dp, skyBlueColor.copy(alpha = 0.5f)),
                                modifier = Modifier.testTag("check_gps_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GpsFixed,
                                    contentDescription = null,
                                    tint = skyBlueColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (gpsLoading) "Mencari..." else "Cek GPS",
                                    color = skyBlueColor
                                )
                            }
                        }

                        if (currentDistance != null && currentDistance > selectedLocation.radiusMeters && deviceLat != null && deviceLng != null) {
                            val currentAlert = OutOfRadiusAlert(
                                locationName = selectedLocation.locationName,
                                distanceMeters = currentDistance,
                                radiusMeters = selectedLocation.radiusMeters,
                                deviceLat = deviceLat!!,
                                deviceLng = deviceLng!!,
                                targetLat = selectedLocation.latitude,
                                targetLng = selectedLocation.longitude
                            )
                            Surface(
                                onClick = { onShowOutOfRadiusAlert(currentAlert) },
                                shape = RoundedCornerShape(16.dp),
                                color = roseColor.copy(alpha = 0.12f),
                                border = BorderStroke(1.2.dp, roseColor.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("inline_out_of_radius_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_asn_office_warning_1796767841377),
                                        contentDescription = "Peringatan absen di luar radius areal kerja berseragam ASN di ruang kantor modern",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(56.dp)
                                            .height(74.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "ABSEN DI LUAR RADIUS AREAL KERJA",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = roseColor,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "Jarak Anda ${currentDistance} m (lebih ${currentAlert.excessMeters} m dari batas ${selectedLocation.radiusMeters} m). Ketuk untuk melihat alasan & solusi.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        // Primary Morning Check-In Button
                        Button(
                            onClick = {
                                val lat = deviceLat
                                val lng = deviceLng
                                if (lat != null && lng != null) {
                                    onSubmitMorningCheckIn(selectedLocation, lat, lng)
                                } else {
                                    requestLocationAndRun(PendingGpsAction.CHECK_IN)
                                }
                            },
                            enabled = !isBusy && !gpsLoading && windowState.canCheckInNow,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = emeraldColor,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("absen_awal_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Login,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                when {
                                    windowState.alreadyCheckedInToday -> "Sudah Absen Masuk Hari Ini"
                                    windowState.phase == AttendanceWindowPhase.BEFORE_OPEN -> "Dibuka Pukul ${windowState.startText}"
                                    windowState.phase == AttendanceWindowPhase.CLOSED_AFTER_LIMIT -> "Tutup (Batas Akhir ${windowState.endText})"
                                    else -> "Absen Masuk Sekarang (${windowState.startText} - ${windowState.endText})"
                                }
                            )
                        }

                        // Secondary Actions: Ijin/Sakit & Kirim Tracking GPS
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showIjinDialog = true },
                                enabled = !isBusy,
                                border = BorderStroke(1.dp, amberColor.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ijin_sakit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EventBusy,
                                    contentDescription = null,
                                    tint = amberColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ijin / Sakit", color = amberColor)
                            }

                            OutlinedButton(
                                onClick = {
                                    val lat = deviceLat
                                    val lng = deviceLng
                                    if (lat != null && lng != null) {
                                        onSendTracking(lat, lng)
                                    } else {
                                        requestLocationAndRun(PendingGpsAction.TRACKING)
                                    }
                                },
                                enabled = !isBusy && !gpsLoading,
                                border = BorderStroke(1.dp, violetColor.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("tracking_gps_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MyLocation,
                                    contentDescription = null,
                                    tint = violetColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Tracking GPS", color = violetColor)
                            }
                        }
                    }
                }
            }

            // Kartu Cek Status & Kontrol Live Pelacak Armada Sopir
            item {
                val trackerActive = trackerHealth.isLiveTrackingOn
                val trackerAccent = if (trackerActive) emeraldColor else violetColor
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, trackerAccent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("driver_tracker_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = trackerAccent.copy(alpha = 0.16f),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalShipping,
                                            contentDescription = null,
                                            tint = trackerAccent
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Pelacak Otomatis (Sopir & Petugas)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            trackerActive ->
                                                "HIDUP OTOMATIS (${trackerHealth.workHoursText}) • Tiap 30 dtk"
                                            else ->
                                                "STANDBY • Otomatis pukul ${trackerHealth.workHoursText}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = trackerAccent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Switch(
                                checked = trackerActive,
                                onCheckedChange = { wantEnable ->
                                    if (wantEnable) {
                                        requestLocationAndRun(PendingGpsAction.ENABLE_LIVE_TRACKER)
                                    } else {
                                        onToggleLiveTracking(false)
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = emeraldColor
                                ),
                                modifier = Modifier.testTag("live_tracking_switch")
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TrackerStatusChip(
                                label = if (trackerHealth.gpsReady) "GPS HP Aktif" else "GPS Belum Siap",
                                ok = trackerHealth.gpsReady,
                                okColor = skyBlueColor,
                                failColor = amberColor
                            )
                            TrackerStatusChip(
                                label = if (trackerHealth.appsScriptOnline) "Apps Script Online" else "Apps Script Cek...",
                                ok = trackerHealth.appsScriptOnline,
                                okColor = emeraldColor,
                                failColor = roseColor
                            )
                            TrackerStatusChip(
                                label = if (trackerHealth.trackingSheetReachable) "Sheet Tracking Hidup" else "Sheet Tracking Cek...",
                                ok = trackerHealth.trackingSheetReachable,
                                okColor = tealColor,
                                failColor = amberColor
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = trackerAccent.copy(alpha = 0.08f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = trackerHealth.statusDetail,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = trackerHealth.lastSheetRowSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${trackerHealth.lastSentSummary} • Sesi ini: ${trackerHealth.sentCountThisSession} titik",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = trackerAccent
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                onCheckTrackerStatus(hasLocationPermission(), isDeviceLocationEnabled(context))
                            },
                            enabled = !trackerHealth.isChecking,
                            border = BorderStroke(1.dp, skyBlueColor.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("check_tracker_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = skyBlueColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (trackerHealth.isChecking) {
                                    "Memeriksa Koneksi Tracker..."
                                } else {
                                    val timeSuffix = if (trackerHealth.checkedAtText.isNotBlank()) " (${trackerHealth.checkedAtText})" else ""
                                    "Cek Status Tracker Sopir$timeSuffix"
                                },
                                color = skyBlueColor
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Aktivitas Pribadi Saya (${logs.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (logs.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Belum ada absen hari ini. Lakukan absen masuk antara pukul ${windowState.startText} hingga batas akhir ${windowState.endText}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(logs.take(5), key = { "${it.logId}_${it.dateKey}_${it.timeText}" }) { itemLog ->
                    val logType = itemLog.resolvedType()
                    val logIcon = when (logType) {
                        AttendanceRecordType.HADIR -> Icons.Rounded.CheckCircle
                        AttendanceRecordType.IJIN_SAKIT -> Icons.Rounded.EventBusy
                        AttendanceRecordType.TRACKING -> Icons.Rounded.MyLocation
                    }
                    val logAccent = when (logType) {
                        AttendanceRecordType.HADIR -> emeraldColor
                        AttendanceRecordType.IJIN_SAKIT -> amberColor
                        AttendanceRecordType.TRACKING -> violetColor
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, logAccent.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = logAccent.copy(alpha = 0.16f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = logIcon,
                                        contentDescription = logType.label,
                                        tint = logAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${logType.label} • ${itemLog.officerName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${itemLog.targetLocation} • ${itemLog.note}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = itemLog.timeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = logAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }



    if (outOfRadiusAlert != null) {
        OutOfRadiusWarningDialog(
            alert = outOfRadiusAlert,
            onRecheckGps = {
                onDismissOutOfRadiusAlert()
                requestLocationAndRun(PendingGpsAction.NONE)
            },
            onDismiss = onDismissOutOfRadiusAlert
        )
    }

    if (attendanceSuccessAlert != null) {
        AttendanceSuccessDialog(
            alert = attendanceSuccessAlert,
            onDismiss = onDismissAttendanceSuccessAlert
        )
    }

    if (showIjinDialog) {
        IjinSakitDialog(
            isBusy = isBusy,
            onDismiss = { showIjinDialog = false },
            onSubmit = { jenis, alasan ->
                onSubmitIjinSakit(jenis, alasan) {
                    showIjinDialog = false
                }
            }
        )
    }

}



@Composable
private fun IjinSakitDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (jenis: String, alasan: String) -> Unit
) {
    var jenis by remember { mutableStateOf("IJIN") }
    var alasan by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajukan Ijin / Sakit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("IJIN", "SAKIT").forEach { option ->
                        FilterChip(
                            selected = jenis == option,
                            onClick = { jenis = option },
                            label = { Text(option) }
                        )
                    }
                }
                OutlinedTextField(
                    value = alasan,
                    onValueChange = { alasan = it },
                    label = { Text("Keterangan / Alasan") },
                    placeholder = { Text("Contoh: Demam tinggi / urusan keluarga") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ijin_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(jenis, alasan) },
                enabled = !isBusy && alasan.trim().length >= 3,
                modifier = Modifier.testTag("ijin_submit_button")
            ) {
                Text("Kirim")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun TrackerStatusChip(
    label: String,
    ok: Boolean,
    okColor: Color,
    failColor: Color
) {
    val tint = if (ok) okColor else failColor
    Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun OutOfRadiusWarningDialog(
    alert: OutOfRadiusAlert,
    onRecheckGps: () -> Unit,
    onDismiss: () -> Unit
) {
    val crimsonDark = Color(0xFF7F1D1D)
    val crimsonBright = Color(0xFFDC2626)
    val amberAccent = Color(0xFFF59E0B)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, crimsonBright.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .testTag("out_of_radius_warning_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header HDR dengan ilustrasi cewek tegas + pita teks peringatan
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    crimsonDark,
                                    crimsonBright.copy(alpha = 0.85f),
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        )
                        .padding(top = 18.dp, start = 16.dp, end = 16.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color(0xFF1E293B),
                            border = BorderStroke(2.5.dp, amberAccent),
                            shadowElevation = 10.dp,
                            modifier = Modifier
                                .width(204.dp)
                                .height(272.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_asn_office_warning_1796767841377),
                                contentDescription = "Peringatan tegas petugas berseragam ASN lengkap di ruangan kantor modern",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = crimsonBright,
                            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.7f)),
                            shadowElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "ABSEN DI LUAR RADIUS AREAL KERJA",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Ringkasan Jarak & Lokasi
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = crimsonBright.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, crimsonBright.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Lokasi Tugas: ${alert.locationName}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Jarak Anda: ${alert.distanceMeters} m • Batas Radius: ${alert.radiusMeters} m (Melebihi ${alert.excessMeters} m)",
                            style = MaterialTheme.typography.bodySmall,
                            color = crimsonBright,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "GPS Anda: ${"%.5f".format(alert.deviceLat)}, ${"%.5f".format(alert.deviceLng)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Penjelasan Alasan
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Alasan Penolakan Absen:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "1. Posisi masih di luar zona kerja (${alert.distanceMeters} m dari titik ${alert.locationName}). Absen masuk hanya diizinkan dalam radius maksimal ${alert.radiusMeters} m demi kedisiplinan dan keakuratan kehadiran.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "2. Sinyal GPS belum akurat atau masih membaca lokasi lama. Jika Anda sudah di lokasi kerja, nyalakan GPS Akurasi Tinggi di ruang terbuka lalu tekan Cek Ulang GPS.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "3. Pastikan sektor/lokasi absen yang dipilih sesuai area tugas Anda, atau ajukan Ijin / Sakit bila ditugaskan di luar titik utama.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("out_of_radius_close_button")
                    ) {
                        Text("Tutup")
                    }
                    Button(
                        onClick = onRecheckGps,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = crimsonBright,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("out_of_radius_recheck_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GpsFixed,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cek Ulang GPS")
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceSuccessDialog(
    alert: AttendanceSuccessAlert,
    onDismiss: () -> Unit
) {
    val tealDark = Color(0xFF064E3B)
    val emeraldBright = Color(0xFF10B981)
    val goldAccent = Color(0xFFF59E0B)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, emeraldBright.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .testTag("attendance_success_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    tealDark,
                                    emeraldBright.copy(alpha = 0.85f),
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        )
                        .padding(top = 18.dp, start = 16.dp, end = 16.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color(0xFF0F172A),
                            border = BorderStroke(2.5.dp, goldAccent),
                            shadowElevation = 10.dp,
                            modifier = Modifier
                                .width(204.dp)
                                .height(272.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_asn_office_success_1796767840368),
                                contentDescription = "Ucapan terima kasih dan penghargaan petugas ASN di ruang kantor modern",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = emeraldBright,
                            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.75f)),
                            shadowElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ThumbUp,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "TERIMA KASIH • ABSEN BERHASIL",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Lencana Penghargaan Kedisiplinan
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = goldAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, goldAccent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = "Penghargaan Kedisiplinan",
                            tint = goldAccent,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Penghargaan Petugas Disiplin",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = goldAccent
                            )
                            Text(
                                text = "${alert.officerName} • ${alert.jabatan} • Pukul ${alert.timeText} WITA",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Dalam radius ${alert.locationName} (${alert.distanceMeters} m / batas ${alert.radiusMeters} m)",
                                style = MaterialTheme.typography.labelSmall,
                                color = emeraldBright,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Ucapan Terima Kasih & Kata Penyemangat
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Terima Kasih & Semangat Bertugas!",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Terima kasih telah hadir tepat waktu di dalam areal kerja ${alert.locationName}. Kehadiran Anda membuktikan komitmen tinggi terhadap kedisiplinan dan tanggung jawab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Terus semangat bertugas menjaga kebersihan, kenyamanan, dan keindahan lingkungan hari ini. Kerja keras dan dedikasi Anda sangat kami hargai!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (alert.syncedToSheet) {
                            "Status: Data kehadiran sudah tercatat langsung ke Google Sheet."
                        } else {
                            "Status: Tersimpan aman di perangkat (siap disinkronkan ke Google Sheet)."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (alert.syncedToSheet) emeraldBright else goldAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = emeraldBright,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(48.dp)
                        .testTag("attendance_success_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Siap Bertugas!", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun isDeviceLocationEnabled(context: Context): Boolean {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
    return androidx.core.location.LocationManagerCompat.isLocationEnabled(lm)
}



