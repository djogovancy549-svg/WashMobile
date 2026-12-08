package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AttendanceLocationSetting
import com.example.data.model.AttendanceLog
import com.example.data.model.AttendanceSuccessAlert
import com.example.data.model.AttendanceWindowState
import com.example.data.model.OfficerMember
import com.example.data.model.OutOfRadiusAlert
import com.example.data.model.TrackerHealthStatus
import com.example.data.model.UserProfile
import com.example.data.repository.OutOfRadiusAttendanceException
import com.example.data.repository.WashRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class WashViewModel(
    private val repository: WashRepository
) : ViewModel() {

    private val _isInitialLoading = MutableStateFlow(true)
    private val _syncError = MutableStateFlow<String?>(null)

    val userProfileState: StateFlow<UiState<UserProfile?>> = combine(
        repository.userProfile,
        _isInitialLoading,
        _syncError
    ) { profile, loading, error ->
        when {
            loading && profile == null -> UiState.Loading
            error != null && profile == null -> UiState.Error(error)
            else -> UiState.Success(profile)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    private val _isLoggedIn = MutableStateFlow(false)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    val officersState: StateFlow<List<OfficerMember>> = repository.officers
    val attendanceLocationsState: StateFlow<List<AttendanceLocationSetting>> = repository.attendanceLocations
    val attendanceLogsState: StateFlow<List<AttendanceLog>> = combine(
        repository.attendanceLogs,
        _isLoggedIn,
        repository.userProfile
    ) { logs, loggedIn, profile ->
        val activeUid = profile?.uid.orEmpty()
        if (!loggedIn || activeUid.isBlank()) {
            emptyList()
        } else {
            logs.filter { it.officerUid.equals(activeUid, ignoreCase = true) }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )
    val adminPinState: StateFlow<String> = repository.adminPin

    private val _isAdminUnlocked = MutableStateFlow(false)
    val isAdminUnlocked: StateFlow<Boolean> = _isAdminUnlocked.asStateFlow()

    private val _adminPinError = MutableStateFlow<String?>(null)
    val adminPinError: StateFlow<String?> = _adminPinError.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isLiveTrackingActive = MutableStateFlow(false)
    val isLiveTrackingActive: StateFlow<Boolean> = _isLiveTrackingActive.asStateFlow()

    private var manualTrackingOverride: Boolean? = null

    private val _trackerHealth = MutableStateFlow(TrackerHealthStatus())
    val trackerHealth: StateFlow<TrackerHealthStatus> = _trackerHealth.asStateFlow()

    private val _outOfRadiusAlert = MutableStateFlow<OutOfRadiusAlert?>(null)
    val outOfRadiusAlert: StateFlow<OutOfRadiusAlert?> = _outOfRadiusAlert.asStateFlow()

    private val _attendanceSuccessAlert = MutableStateFlow<AttendanceSuccessAlert?>(null)
    val attendanceSuccessAlert: StateFlow<AttendanceSuccessAlert?> = _attendanceSuccessAlert.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            _syncError.value = null
            val res = repository.bootstrapAndSync()
            _isInitialLoading.value = false
            res.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Gagal menyinkronkan Google Sheet."
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                if (_isLoggedIn.value) {
                    syncAutoDriverTrackingForWorkHours(announceChange = true)
                }
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun showOutOfRadiusAlert(alert: OutOfRadiusAlert) {
        _outOfRadiusAlert.value = alert
    }

    fun dismissOutOfRadiusAlert() {
        _outOfRadiusAlert.value = null
    }

    fun dismissAttendanceSuccessAlert() {
        _attendanceSuccessAlert.value = null
    }

    fun loginOfficer(officer: OfficerMember, pin: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.verifyAndLoginOfficer(officer, pin)
            res.fold(
                onSuccess = {
                    manualTrackingOverride = null
                    _isLoggedIn.value = true
                    val autoStarted = syncAutoDriverTrackingForWorkHours(announceChange = false)
                    val roleTag = if (repository.isDriverRole(officer.jabatan)) "Sopir" else "Petugas"
                    _snackbarMessage.value = if (autoStarted) {
                        "Selamat datang, ${officer.nama}! Tracking GPS otomatis ($roleTag) aktif 06:00-11:00 WITA."
                    } else {
                        "Selamat datang, ${officer.nama}! Akses data pribadi dibuka."
                    }
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "PIN tidak sesuai untuk ${officer.nama}."
                }
            )
            _isBusy.value = false
        }
    }

    fun logoutOfficer() {
        manualTrackingOverride = null
        _isLiveTrackingActive.value = false
        _trackerHealth.value = TrackerHealthStatus()
        _outOfRadiusAlert.value = null
        _attendanceSuccessAlert.value = null
        _isLoggedIn.value = false
        _snackbarMessage.value = "Sesi dikunci & keluar. Masukkan PIN untuk membuka data."
    }

    fun clearAdminPinError() {
        _adminPinError.value = null
    }

    fun unlockAdminWithPin(pin: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _adminPinError.value = null
            val res = repository.verifyAdminPin(pin)
            _isBusy.value = false
            res.fold(
                onSuccess = { msg ->
                    _isAdminUnlocked.value = true
                    _snackbarMessage.value = msg
                },
                onFailure = { err ->
                    _adminPinError.value = err.localizedMessage ?: "PIN salah."
                }
            )
        }
    }

    fun lockAdminDashboard() {
        _isAdminUnlocked.value = false
        _adminPinError.value = null
        _snackbarMessage.value = "Dashboard Admin dikunci."
    }

    fun updateAdminPin(newPin: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateAdminPin(newPin)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _snackbarMessage.value = "PIN Dashboard Admin diperbarui."
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal mengganti PIN Admin."
                }
            )
        }
    }

    fun toggleOfficerAdminAccess(uid: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.toggleOfficerAdminAccess(uid)
            _isBusy.value = false
            res.fold(
                onSuccess = { enabled ->
                    _snackbarMessage.value = if (enabled) {
                        "PIN $uid kini dapat membuka Dashboard Admin."
                    } else {
                        "Akses PIN Admin untuk $uid dicabut."
                    }
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal mengubah akses admin."
                }
            )
        }
    }

    fun saveAttendanceLocation(location: AttendanceLocationSetting, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveAttendanceLocation(location)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _snackbarMessage.value = "Lokasi ${location.locationName} berhasil disimpan."
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal menyimpan lokasi absen."
                }
            )
        }
    }

    fun toggleLocationActive(locationId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.toggleLocationActive(locationId)
            _isBusy.value = false
            res.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Gagal mengubah status lokasi."
            }
        }
    }

    fun refreshFromSheets() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.syncFromEmbeddedSheet()
            _isBusy.value = false
            if (_isLoggedIn.value) {
                syncAutoDriverTrackingForWorkHours(announceChange = false)
            }
            res.fold(
                onSuccess = { msg -> _snackbarMessage.value = msg },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal memuat Google Sheet."
                }
            )
        }
    }

    fun refreshFromSheetsSilently() {
        if (_isInitialLoading.value) return
        viewModelScope.launch {
            repository.syncFromEmbeddedSheet()
            if (_isLoggedIn.value) {
                syncAutoDriverTrackingForWorkHours(announceChange = false)
            }
        }
    }

    fun evaluateWindow(
        locationSetting: AttendanceLocationSetting,
        activeUid: String,
        logs: List<AttendanceLog>
    ): AttendanceWindowState =
        repository.evaluateAttendanceWindow(locationSetting, activeUid, logs)

    fun calculateDistanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int =
        repository.calculateDistanceMeters(lat1, lon1, lat2, lon2)

    fun registerOfficerByUid(
        uid: String,
        nama: String,
        email: String = "",
        jabatan: String,
        sektor: String,
        phone: String,
        fotoProfil: String = "",
        isAdmin: Boolean = false,
        setAsActive: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.registerOfficerByUid(
                uid = uid,
                nama = nama,
                email = email,
                jabatan = jabatan,
                sektor = sektor,
                phone = phone,
                fotoProfil = fotoProfil,
                isAdmin = isAdmin,
                setAsActive = setAsActive
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _snackbarMessage.value = "Petugas berhasil didaftarkan."
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal mendaftarkan petugas."
                }
            )
        }
    }

    fun activateOfficerUid(uid: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.activateOfficerUid(uid)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _snackbarMessage.value = "Profil petugas aktif diperbarui."
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal mengganti petugas."
                }
            )
        }
    }

    fun submitMorningCheckIn(
        locationSetting: AttendanceLocationSetting,
        deviceLatitude: Double,
        deviceLongitude: Double
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.checkInMorningAttendance(locationSetting, deviceLatitude, deviceLongitude)
            _isBusy.value = false
            res.fold(
                onSuccess = { log ->
                    _attendanceSuccessAlert.value = AttendanceSuccessAlert(
                        officerName = log.officerName,
                        jabatan = log.jabatan,
                        locationName = log.targetLocation,
                        distanceMeters = log.distanceMeters,
                        radiusMeters = locationSetting.radiusMeters,
                        timeText = log.timeText,
                        syncedToSheet = log.syncedToSheet
                    )
                },
                onFailure = { err ->
                    if (err is OutOfRadiusAttendanceException) {
                        _outOfRadiusAlert.value = err.alert
                    } else {
                        _snackbarMessage.value = err.localizedMessage ?: "Gagal mencatat absen awal."
                    }
                }
            )
        }
    }

    fun submitIjinSakit(
        jenis: String,
        alasan: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.submitIjinSakit(jenis, alasan)
            _isBusy.value = false
            res.fold(
                onSuccess = { log ->
                    val statusTag = if (log.syncedToSheet) " & terkirim ke Google Sheet" else " (tersimpan lokal)"
                    _snackbarMessage.value = "Pengajuan ${jenis.lowercase()} dicatat$statusTag."
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal mengirim ijin/sakit."
                }
            )
        }
    }

    private fun syncAutoDriverTrackingForWorkHours(announceChange: Boolean): Boolean {
        val profile = repository.userProfile.value
        val roleLabel = if (repository.isDriverRole(profile?.jabatan)) "Sopir" else "Petugas"
        val primaryLoc = repository.attendanceLocations.value.firstOrNull { it.isActive }
            ?: repository.attendanceLocations.value.firstOrNull()
        val workHoursText = "${primaryLoc?.formattedWorkHours() ?: "06:00 - 11:00"} WITA"
        val withinHours = repository.isWithinDriverWorkHours(primaryLoc)

        val override = manualTrackingOverride
        if (override != null) {
            _trackerHealth.value = _trackerHealth.value.copy(
                isAutoWorkHoursMode = true,
                workHoursText = workHoursText,
                isWithinWorkHours = withinHours
            )
            return _isLiveTrackingActive.value
        }

        val prev = _trackerHealth.value
        return if (withinHours) {
            val wasOff = !_isLiveTrackingActive.value
            _isLiveTrackingActive.value = true
            _trackerHealth.value = prev.copy(
                isLiveTrackingOn = true,
                isAutoWorkHoursMode = true,
                workHoursText = workHoursText,
                isWithinWorkHours = true,
                statusDetail = "Tracking Otomatis $roleLabel HIDUP ($workHoursText): lokasi dikirim otomatis tiap 30 detik."
            )
            if (wasOff && announceChange) {
                _snackbarMessage.value = "Memasuki jam tugas ($workHoursText). Tracking GPS $roleLabel aktif otomatis."
            }
            true
        } else {
            val wasOn = _isLiveTrackingActive.value
            _isLiveTrackingActive.value = false
            _trackerHealth.value = prev.copy(
                isLiveTrackingOn = false,
                isAutoWorkHoursMode = true,
                workHoursText = workHoursText,
                isWithinWorkHours = false,
                statusDetail = "Di luar jadwal tracking otomatis ($workHoursText). Akan aktif otomatis pada jam 06:00 - 11:00 WITA."
            )
            if (wasOn && announceChange) {
                _snackbarMessage.value = "Jadwal tracking otomatis ($workHoursText) selesai. Pelacak $roleLabel dijeda."
            }
            false
        }
    }

    fun setLiveTrackingActive(active: Boolean, isUserAction: Boolean = true) {
        if (isUserAction) {
            manualTrackingOverride = active
        }
        _isLiveTrackingActive.value = active
        val profile = repository.userProfile.value
        val roleLabel = if (repository.isDriverRole(profile?.jabatan)) "Sopir" else "Petugas"
        val primaryLoc = repository.attendanceLocations.value.firstOrNull { it.isActive }
            ?: repository.attendanceLocations.value.firstOrNull()
        val workHoursText = "${primaryLoc?.formattedWorkHours() ?: "06:00 - 11:00"} WITA"
        val withinHours = repository.isWithinDriverWorkHours(primaryLoc)
        val current = _trackerHealth.value
        _trackerHealth.value = current.copy(
            isLiveTrackingOn = active,
            isAutoWorkHoursMode = true,
            workHoursText = workHoursText,
            isWithinWorkHours = withinHours,
            statusDetail = if (active) {
                "Tracker $roleLabel HIDUP ($workHoursText): mengirim koordinat GPS otomatis ke Sheet Tracking tiap 30 detik."
            } else {
                "Tracker $roleLabel dimatikan manual. Aktifkan sakelar untuk melanjutkan pelacakan."
            }
        )
        if (isUserAction) {
            _snackbarMessage.value = if (active) {
                "Tracker $roleLabel Live DIAKTIFKAN (kirim GPS otomatis tiap 30 detik)."
            } else {
                "Tracker $roleLabel Live DIMATIKAN."
            }
        }
    }

    fun checkTrackerStatus(hasLocationPermission: Boolean, isDeviceGpsEnabled: Boolean) {
        viewModelScope.launch {
            val prev = _trackerHealth.value
            _trackerHealth.value = prev.copy(isChecking = true)
            val primaryLoc = repository.attendanceLocations.value.firstOrNull { it.isActive }
                ?: repository.attendanceLocations.value.firstOrNull()
            val workHoursText = "${primaryLoc?.formattedWorkHours() ?: "06:00 - 11:00"} WITA"
            val withinHours = repository.isWithinDriverWorkHours(primaryLoc)
            val checked = repository.checkDriverTrackerStatus(
                isLiveTrackingOn = _isLiveTrackingActive.value,
                isAutoWorkHoursMode = true,
                workHoursText = workHoursText,
                isWithinWorkHours = withinHours,
                hasLocationPermission = hasLocationPermission,
                isDeviceGpsEnabled = isDeviceGpsEnabled,
                lastSentSummary = prev.lastSentSummary,
                sentCountThisSession = prev.sentCountThisSession
            )
            _trackerHealth.value = checked
        }
    }

    fun sendTrackingPoint(
        deviceLatitude: Double,
        deviceLongitude: Double,
        silent: Boolean = false
    ) {
        viewModelScope.launch {
            if (!silent) _isBusy.value = true
            val res = repository.sendTrackingPoint(deviceLatitude, deviceLongitude)
            if (!silent) _isBusy.value = false
            res.fold(
                onSuccess = { log ->
                    val prev = _trackerHealth.value
                    val nextCount = prev.sentCountThisSession + 1
                    val coordText = "${"%.5f".format(log.latitude)}, ${"%.5f".format(log.longitude)}"
                    val sentInfo = if (log.syncedToSheet) {
                        "Terkirim ke Sheet Tracking pukul ${log.timeText} ($coordText)"
                    } else {
                        "Tersimpan di HP pukul ${log.timeText} (gagal kirim ke Apps Script)"
                    }
                    _trackerHealth.value = prev.copy(
                        isLiveTrackingOn = _isLiveTrackingActive.value,
                        appsScriptOnline = log.syncedToSheet,
                        gpsReady = true,
                        lastSentSummary = sentInfo,
                        sentCountThisSession = nextCount
                    )
                    if (!silent) {
                        val statusTag = if (log.syncedToSheet) " ke Google Sheet Tracking" else " (lokal - gagal konek Apps Script)"
                        _snackbarMessage.value = "Titik GPS ${log.officerName} tercatat$statusTag."
                    }
                },
                onFailure = { err ->
                    if (!silent) {
                        _snackbarMessage.value = err.localizedMessage ?: "Gagal mengirim tracking GPS."
                    }
                }
            )
        }
    }

    fun updateProfile(
        uid: String,
        displayName: String,
        email: String,
        jabatan: String,
        sektor: String,
        phone: String,
        address: String,
        fotoProfil: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateUserProfile(
                uid = uid,
                displayName = displayName,
                email = email,
                jabatan = jabatan,
                sektor = sektor,
                phone = phone,
                address = address,
                fotoProfil = fotoProfil
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { result ->
                    _snackbarMessage.value = result.message
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal menyimpan profil."
                }
            )
        }
    }
}
