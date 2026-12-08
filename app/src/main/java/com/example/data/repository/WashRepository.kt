package com.example.data.repository

import android.content.Context
import android.location.Location
import android.util.Log
import com.example.data.config.WashSheetConfig
import com.example.data.local.LocalCrewSnapshot
import com.example.data.local.SessionStore
import com.example.data.model.AttendanceLocationSetting
import com.example.data.model.AttendanceLog
import com.example.data.model.AttendanceRecordType
import com.example.data.model.AttendanceWindowPhase
import com.example.data.model.AttendanceWindowState
import com.example.data.model.OfficerMember
import com.example.data.model.OutOfRadiusAlert
import com.example.data.model.ProfileSaveResult
import com.example.data.model.SanitationCatalog
import com.example.data.model.TrackerHealthStatus
import com.example.data.model.UserProfile
import com.example.data.remote.CsvParser
import com.example.data.remote.GenericGsResponse
import com.example.data.remote.GetLocationsResponse
import com.example.data.remote.GetWorkersResponse
import com.example.data.remote.LocationDto
import com.example.data.remote.TrackingPostPayload
import com.example.data.remote.WorkerDto
import com.example.data.security.SecurityVault
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.random.Random

class OutOfRadiusAttendanceException(
    val alert: OutOfRadiusAlert
) : IllegalStateException(
    "Absen di luar radius areal kerja ${alert.locationName} (${alert.distanceMeters} m / batas ${alert.radiusMeters} m)."
)

class WashRepository(
    context: Context,
    private val sessionStore: SessionStore
) {
    @Suppress("unused")
    private val appContext = context.applicationContext

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val trackingAdapter = moshi.adapter(TrackingPostPayload::class.java)
    private val genericRespAdapter = moshi.adapter(GenericGsResponse::class.java)
    private val workersRespAdapter = moshi.adapter(GetWorkersResponse::class.java)
    private val locationsRespAdapter = moshi.adapter(GetLocationsResponse::class.java)

    private val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.NONE
            }
        )
        .build()

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    val userProfile: StateFlow<UserProfile?> = _userProfile.asStateFlow()

    private val _officers = MutableStateFlow<List<OfficerMember>>(emptyList())
    val officers: StateFlow<List<OfficerMember>> = _officers.asStateFlow()

    private val _attendanceLocations = MutableStateFlow<List<AttendanceLocationSetting>>(emptyList())
    val attendanceLocations: StateFlow<List<AttendanceLocationSetting>> = _attendanceLocations.asStateFlow()

    private val _attendanceLogs = MutableStateFlow<List<AttendanceLog>>(emptyList())
    val attendanceLogs: StateFlow<List<AttendanceLog>> = _attendanceLogs.asStateFlow()

    private val _adminPin = MutableStateFlow<String>(WashSheetConfig.DEFAULT_ADMIN_PIN)
    val adminPin: StateFlow<String> = _adminPin.asStateFlow()

    private val witaZone: TimeZone = TimeZone.getTimeZone("Asia/Makassar")

    private fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = witaZone }.format(Date())

    private fun nowTimeText(): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).apply { timeZone = witaZone }.format(Date())

    private fun nowIso(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = witaZone }.format(Date())

    private fun publishSnapshot(snapshot: LocalCrewSnapshot) {
        _userProfile.value = snapshot.profile
        _officers.value = snapshot.officers
        _attendanceLocations.value = snapshot.attendanceLocations.ifEmpty {
            SanitationCatalog.defaultLocations
        }
        _attendanceLogs.value = snapshot.attendanceLogs
        _adminPin.value = snapshot.adminPin.ifBlank { WashSheetConfig.DEFAULT_ADMIN_PIN }
    }

    suspend fun bootstrapAndSync(): Result<String> {
        val local = sessionStore.getOrCreateSnapshot()
        val refreshedLocations = (local.attendanceLocations.ifEmpty {
            SanitationCatalog.defaultLocations
        }).map { loc ->
            // Reset default non-remote locations to current WashSheetConfig window (06:00 - 11:00)
            if (!loc.fromRemoteSheet || !WashSheetConfig.isSpreadsheetIdConfigured()) {
                loc.copy(
                    openHour = WashSheetConfig.ABSEN_START_HOUR,
                    openMinute = WashSheetConfig.ABSEN_START_MINUTE,
                    closeHour = WashSheetConfig.ABSEN_END_HOUR,
                    closeMinute = WashSheetConfig.ABSEN_END_MINUTE,
                    workEndHour = WashSheetConfig.WORK_END_HOUR,
                    workEndMinute = WashSheetConfig.WORK_END_MINUTE,
                    fromRemoteSheet = false
                )
            } else {
                loc.copy(
                    workEndHour = loc.closeHour,
                    workEndMinute = loc.closeMinute
                )
            }
        }
        val adjustedLocal = local.copy(attendanceLocations = refreshedLocations)
        sessionStore.saveSnapshot(adjustedLocal)
        publishSnapshot(adjustedLocal)
        if (!WashSheetConfig.isSpreadsheetIdConfigured() && !WashSheetConfig.isAppsScriptConfigured()) {
            return Result.success("Aplikasi siap dengan data sheet Petugas.")
        }
        return syncFromEmbeddedSheet()
    }

    suspend fun syncFromEmbeddedSheet(): Result<String> {
        val base = sessionStore.getOrCreateSnapshot()
        if (!WashSheetConfig.isSpreadsheetIdConfigured() && !WashSheetConfig.isAppsScriptConfigured()) {
            publishSnapshot(base)
            return Result.success("Mode lokal aktif.")
        }

        return try {
            var syncedLocations: List<AttendanceLocationSetting>? = null
            val mergedByUid = linkedMapOf<String, OfficerMember>()

            // Mulai dengan daftar lokal / seed sheet Petugas yang sudah ada
            base.officers.forEach { officer ->
                mergedByUid[officer.uid.uppercase()] = officer
            }

            // 1. Baca tab Pengaturan (START_HOUR, END_HOUR, dll) & Petugas langsung dari Google Sheet
            var sheetOpenHour: Int? = null
            var sheetOpenMinute: Int? = null
            var sheetCloseHour: Int? = null
            var sheetCloseMinute: Int? = null
            var sheetWorkEndHour: Int? = null
            var sheetWorkEndMinute: Int? = null
            var sheetRadiusMeters: Int? = null

            if (WashSheetConfig.isSpreadsheetIdConfigured()) {
                val pengaturanRows = fetchCsvRows(WashSheetConfig.TAB_PENGATURAN).orEmpty()
                val looksLikePengaturan = pengaturanRows.firstOrNull()?.getOrNull(0)
                    ?.contains("Pengaturan", ignoreCase = true) == true ||
                    pengaturanRows.any { row ->
                        val k = row.getOrNull(0).orEmpty().trim().uppercase()
                        k == "START_HOUR" || k == "END_HOUR" || k == "JAM_BUKA" || k == "JAM_TUTUP" || k == "WORK_END_HOUR" || k == "JAM_PULANG"
                    }

                if (looksLikePengaturan) {
                    pengaturanRows.forEach { cols ->
                        val key = cols.getOrNull(0).orEmpty().trim().uppercase()
                        val rawVal = cols.getOrNull(1).orEmpty().trim()
                        if (key.isBlank() || rawVal.isBlank() || key == "PENGATURAN") return@forEach
                        when (key) {
                            "START_HOUR", "OPEN_HOUR", "JAM_MULAI", "JAM_BUKA" -> {
                                val (h, m) = parseHourMinute(rawVal, WashSheetConfig.ABSEN_START_HOUR, WashSheetConfig.ABSEN_START_MINUTE)
                                sheetOpenHour = h
                                if (rawVal.contains(":")) sheetOpenMinute = m
                            }
                            "START_MINUTE", "OPEN_MINUTE", "MENIT_MULAI", "MENIT_BUKA" -> {
                                rawVal.toIntOrNull()?.let { sheetOpenMinute = it.coerceIn(0, 59) }
                            }
                            "END_HOUR", "CLOSE_HOUR", "JAM_BATAS", "JAM_TUTUP", "JAM_SELESAI" -> {
                                val (h, m) = parseHourMinute(rawVal, WashSheetConfig.ABSEN_END_HOUR, WashSheetConfig.ABSEN_END_MINUTE)
                                sheetCloseHour = h
                                if (rawVal.contains(":")) sheetCloseMinute = m
                            }
                            "END_MINUTE", "CLOSE_MINUTE", "MENIT_BATAS", "MENIT_TUTUP" -> {
                                rawVal.toIntOrNull()?.let { sheetCloseMinute = it.coerceIn(0, 59) }
                            }
                            "WORK_END_HOUR", "JAM_PULANG", "JAM_KERJA_SELESAI", "TRACKING_END_HOUR" -> {
                                val (h, m) = parseHourMinute(rawVal, WashSheetConfig.WORK_END_HOUR, WashSheetConfig.WORK_END_MINUTE)
                                sheetWorkEndHour = h
                                if (rawVal.contains(":")) sheetWorkEndMinute = m
                            }
                            "WORK_END_MINUTE", "MENIT_PULANG", "TRACKING_END_MINUTE" -> {
                                rawVal.toIntOrNull()?.let { sheetWorkEndMinute = it.coerceIn(0, 59) }
                            }
                            "RADIUS", "RADIUS_METER", "RADIUS_METERS" -> {
                                rawVal.toIntOrNull()?.let { sheetRadiusMeters = it.coerceIn(25, 10000) }
                            }
                        }
                    }
                }

                // Cek LokasiAbsen hanya jika tab-nya benar-benar ada (gviz fallback ke Petugas jika tidak ada)
                val lokasiRows = fetchCsvRows(WashSheetConfig.TAB_LOKASI_ABSEN).orEmpty()
                val lokasiHeader0 = lokasiRows.firstOrNull()?.getOrNull(0).orEmpty().trim()
                val lokasiHeader1 = lokasiRows.firstOrNull()?.getOrNull(1).orEmpty().trim()
                val isPetugasFallback = lokasiHeader0.equals("ID", ignoreCase = true) &&
                    lokasiHeader1.contains("Nama", ignoreCase = true)
                if (lokasiRows.size > 1 && !isPetugasFallback && !lokasiHeader0.equals("Pengaturan", ignoreCase = true)) {
                    syncedLocations = lokasiRows
                        .drop(1)
                        .mapIndexedNotNull { idx, cols ->
                            val name = cols.getOrNull(1).orEmpty()
                            val lat = cols.getOrNull(3)?.replace(",", ".")?.toDoubleOrNull()
                            val lng = cols.getOrNull(4)?.replace(",", ".")?.toDoubleOrNull()
                            if (name.isBlank() || lat == null || lng == null) return@mapIndexedNotNull null
                            val (openH, openM) = parseHourMinute(cols.getOrNull(6), sheetOpenHour ?: WashSheetConfig.ABSEN_START_HOUR, sheetOpenMinute ?: WashSheetConfig.ABSEN_START_MINUTE)
                            val (closeH, closeM) = parseHourMinute(cols.getOrNull(7), sheetCloseHour ?: WashSheetConfig.ABSEN_END_HOUR, sheetCloseMinute ?: WashSheetConfig.ABSEN_END_MINUTE)
                            AttendanceLocationSetting(
                                locationId = cols.getOrNull(0).orEmpty().ifBlank { "LOC-${idx + 1}" },
                                locationName = name,
                                address = cols.getOrNull(2).orEmpty(),
                                latitude = lat,
                                longitude = lng,
                                radiusMeters = cols.getOrNull(5)?.toIntOrNull()?.coerceIn(25, 10000) ?: sheetRadiusMeters ?: 300,
                                openHour = (sheetOpenHour ?: openH).coerceIn(0, 23),
                                openMinute = (sheetOpenMinute ?: openM).coerceIn(0, 59),
                                closeHour = (sheetCloseHour ?: closeH).coerceIn(0, 23),
                                closeMinute = (sheetCloseMinute ?: closeM).coerceIn(0, 59),
                                isActive = !cols.getOrNull(8).equals("FALSE", ignoreCase = true),
                                fromRemoteSheet = true
                            )
                        }
                }

                val petugasRows = fetchCsvRows(WashSheetConfig.TAB_PETUGAS).orEmpty()
                val petugasHeader0 = petugasRows.firstOrNull()?.getOrNull(0).orEmpty().trim()
                val petugasHeader1 = petugasRows.firstOrNull()?.getOrNull(1).orEmpty().trim()
                val looksLikePetugas = petugasHeader0.equals("ID", ignoreCase = true) ||
                    petugasHeader1.contains("Nama", ignoreCase = true)
                if (looksLikePetugas) {
                    petugasRows
                        .drop(1)
                        .forEach { cols ->
                            val uid = cols.getOrNull(0).orEmpty().trim().uppercase()
                            val nama = cols.getOrNull(1).orEmpty().trim().uppercase()
                            if (uid.isBlank() && nama.isBlank()) return@forEach
                            val resolvedUid = uid.ifBlank { "PTG-${nama.take(6).replace(" ", "")}" }
                            val existing = mergedByUid[resolvedUid]
                            val keepPendingLocalProfile = base.profile?.uid.equals(resolvedUid, ignoreCase = true) &&
                                base.profile?.profileSyncedToSheet == false
                            val preservedLocalFoto = existing?.fotoProfil?.takeIf {
                                it.startsWith("/") || it.startsWith("content://") || it.startsWith("file://")
                            }
                            mergedByUid[resolvedUid] = if (keepPendingLocalProfile && existing != null) {
                                existing
                            } else {
                                OfficerMember(
                                    uid = resolvedUid,
                                    nama = nama.ifBlank { existing?.nama ?: "PETUGAS $resolvedUid" },
                                    email = cols.getOrNull(2).orEmpty().ifBlank { existing?.email.orEmpty() },
                                    jabatan = cols.getOrNull(3).orEmpty().ifBlank { existing?.jabatan ?: "Petugas Kebersihan" },
                                    sektor = cols.getOrNull(4).orEmpty().ifBlank { existing?.sektor ?: "Pasar Danga" },
                                    latKerja = cols.getOrNull(5)?.replace(",", ".")?.toDoubleOrNull() ?: existing?.latKerja ?: -8.565315,
                                    longKerja = cols.getOrNull(6)?.replace(",", ".")?.toDoubleOrNull() ?: existing?.longKerja ?: 121.267163,
                                    fotoProfil = preservedLocalFoto ?: cols.getOrNull(7).orEmpty().ifBlank { existing?.fotoProfil.orEmpty() },
                                    phone = existing?.phone.orEmpty(),
                                    status = "AKTIF",
                                    isAdmin = existing?.isAdmin ?: (resolvedUid == base.adminPin)
                                )
                            }
                        }
                }
            }

            // 2. Tarik daftar pekerja & pengaturan opsional dari Code.gs
            var gsWorkerCount = 0
            if (WashSheetConfig.isAppsScriptConfigured()) {
                val workersPayload = fetchWorkersResponseFromAppsScript()
                val gsWorkers = workersPayload?.data.orEmpty()
                gsWorkerCount = gsWorkers.size
                gsWorkers.forEachIndexed { index, worker ->
                    val normalized = normalizeGsWorker(worker, index, mergedByUid.values.toList(), base.adminPin)
                    if (normalized != null) {
                        val keyUid = normalized.uid.uppercase()
                        val keepPendingLocalProfile = base.profile?.uid.equals(keyUid, ignoreCase = true) &&
                            base.profile?.profileSyncedToSheet == false
                        if (!keepPendingLocalProfile || !mergedByUid.containsKey(keyUid)) {
                            mergedByUid[keyUid] = normalized
                        }
                    }
                }

                // Jika Apps Script mengirim lokasi/jam absen dan Sheet Pengaturan belum mengisi, terapkan
                val gsLocResponse = fetchLocationsFromAppsScript()
                val remoteLocationDtos = gsLocResponse?.data?.takeIf { it.isNotEmpty() }
                    ?: workersPayload?.locations?.takeIf { it.isNotEmpty() }

                if (syncedLocations.isNullOrEmpty() && !remoteLocationDtos.isNullOrEmpty()) {
                    syncedLocations = mapLocationDtos(
                        dtos = remoteLocationDtos,
                        fallbackOpenH = sheetOpenHour ?: gsLocResponse?.openHour ?: workersPayload?.openHour,
                        fallbackCloseH = sheetCloseHour ?: gsLocResponse?.closeHour ?: workersPayload?.closeHour,
                        fallbackJamBuka = gsLocResponse?.jamBuka ?: workersPayload?.jamBuka,
                        fallbackJamTutup = gsLocResponse?.jamTutup ?: workersPayload?.jamTutup
                    )
                } else if (sheetOpenHour == null && sheetCloseHour == null) {
                    val overrideOpen = gsLocResponse?.openHour ?: workersPayload?.openHour
                        ?: gsLocResponse?.jamBuka?.let { parseHourMinute(it, WashSheetConfig.ABSEN_START_HOUR, 0).first }
                        ?: workersPayload?.jamBuka?.let { parseHourMinute(it, WashSheetConfig.ABSEN_START_HOUR, 0).first }
                    val overrideClose = gsLocResponse?.closeHour ?: workersPayload?.closeHour
                        ?: gsLocResponse?.jamTutup?.let { parseHourMinute(it, WashSheetConfig.ABSEN_END_HOUR, 0).first }
                        ?: workersPayload?.jamTutup?.let { parseHourMinute(it, WashSheetConfig.ABSEN_END_HOUR, 0).first }
                    if (overrideOpen != null || overrideClose != null) {
                        val targetBase = (syncedLocations ?: SanitationCatalog.defaultLocations)
                        syncedLocations = targetBase.map { loc ->
                            loc.copy(
                                openHour = (overrideOpen ?: loc.openHour).coerceIn(0, 23),
                                closeHour = (overrideClose ?: loc.closeHour).coerceIn(0, 23),
                                fromRemoteSheet = true
                            )
                        }
                    }
                }
            }

            val updatedOfficers = mergedByUid.values.toList()
            val resolvedOpenH = (sheetOpenHour ?: WashSheetConfig.ABSEN_START_HOUR).coerceIn(0, 23)
            val resolvedOpenM = (sheetOpenMinute ?: WashSheetConfig.ABSEN_START_MINUTE).coerceIn(0, 59)
            val resolvedCloseH = (sheetCloseHour ?: WashSheetConfig.ABSEN_END_HOUR).coerceIn(0, 23)
            val resolvedCloseM = (sheetCloseMinute ?: WashSheetConfig.ABSEN_END_MINUTE).coerceIn(0, 59)
            val resolvedWorkEndH = (sheetWorkEndHour ?: resolvedCloseH).coerceIn(0, 23)
            val resolvedWorkEndM = (sheetWorkEndMinute ?: resolvedCloseM).coerceIn(0, 59)

            val finalLocations = if (!syncedLocations.isNullOrEmpty()) {
                syncedLocations.map { loc ->
                    loc.copy(
                        openHour = sheetOpenHour ?: loc.openHour,
                        openMinute = sheetOpenMinute ?: loc.openMinute,
                        closeHour = sheetCloseHour ?: loc.closeHour,
                        closeMinute = sheetCloseMinute ?: loc.closeMinute,
                        workEndHour = resolvedWorkEndH,
                        workEndMinute = resolvedWorkEndM,
                        radiusMeters = sheetRadiusMeters ?: loc.radiusMeters,
                        fromRemoteSheet = true
                    )
                }
            } else {
                val existingDefaults = SanitationCatalog.defaultLocations.associateBy { it.locationName.uppercase() }
                val discoveredSectors = updatedOfficers
                    .filter { it.sektor.isNotBlank() }
                    .groupBy { it.sektor.trim().uppercase() }
                val builtFromSectors = discoveredSectors.entries.mapIndexed { idx, (keyUpper, members) ->
                    val baseLoc = existingDefaults[keyUpper]
                    val firstMember = members.first()
                    AttendanceLocationSetting(
                        locationId = baseLoc?.locationId ?: "LOC-${(idx + 1).toString().padStart(2, '0')}",
                        locationName = baseLoc?.locationName ?: firstMember.sektor.trim(),
                        address = baseLoc?.address ?: "Sektor ${firstMember.sektor.trim()} (Sheet Petugas)",
                        latitude = baseLoc?.latitude ?: firstMember.latKerja,
                        longitude = baseLoc?.longitude ?: firstMember.longKerja,
                        radiusMeters = sheetRadiusMeters ?: baseLoc?.radiusMeters ?: 300,
                        openHour = resolvedOpenH,
                        openMinute = resolvedOpenM,
                        closeHour = resolvedCloseH,
                        closeMinute = resolvedCloseM,
                        workEndHour = resolvedWorkEndH,
                        workEndMinute = resolvedWorkEndM,
                        isActive = true,
                        fromRemoteSheet = sheetOpenHour != null || sheetCloseHour != null
                    )
                }
                builtFromSectors.ifEmpty {
                    SanitationCatalog.defaultLocations.map { loc ->
                        loc.copy(
                            openHour = resolvedOpenH,
                            openMinute = resolvedOpenM,
                            closeHour = resolvedCloseH,
                            closeMinute = resolvedCloseM,
                            workEndHour = resolvedWorkEndH,
                            workEndMinute = resolvedWorkEndM,
                            radiusMeters = sheetRadiusMeters ?: loc.radiusMeters,
                            fromRemoteSheet = sheetOpenHour != null || sheetCloseHour != null
                        )
                    }
                }
            }

            val updated = base.copy(
                attendanceLocations = finalLocations,
                officers = updatedOfficers
            )
            sessionStore.saveSnapshot(updated)
            publishSnapshot(updated)

            val windowText = "%02d:%02d - %02d:%02d".format(resolvedOpenH, resolvedOpenM, resolvedCloseH, resolvedCloseM)
            val summary = if (sheetOpenHour != null || sheetCloseHour != null) {
                "Sinkron sukses: ${updatedOfficers.size} petugas & jam absen $windowText WITA dari Google Sheet."
            } else if (gsWorkerCount > 0) {
                "Sinkron sukses: $gsWorkerCount petugas terbaca dari Google Sheet."
            } else {
                "Data lokasi absen ($windowText WITA) & ${updatedOfficers.size} petugas siap digunakan."
            }
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menyinkronkan Google Sheet", e)
            publishSnapshot(base)
            Result.failure(e)
        }
    }

    /**
     * Menormalkan objek WorkerDto dari Code.gs:
     * - Jika Code.gs mengirim format 8 kolom (id, nama, email, jabatan, sektor, lat, lng, foto), pakai langsung.
     * - Jika Code.gs masih memakai indeks lama (jabatan berisi Email, sektor berisi Jabatan),
     *   otomatis deteksi & gabungkan dengan data sheet Petugas berdasarkan nama/email.
     */
    private fun normalizeGsWorker(
        dto: WorkerDto,
        index: Int,
        existingList: List<OfficerMember>,
        adminPin: String
    ): OfficerMember? {
        val cleanNama = dto.nama.trim().uppercase()
        if (cleanNama.isBlank()) return null

        val explicitId = dto.pin?.trim()?.takeIf { it.isNotBlank() }
            ?: dto.id?.trim()?.takeIf { it.isNotBlank() }
        val legacyEmailInJabatan = dto.jabatan.contains("@") || dto.jabatan.contains("gmail", ignoreCase = true)

        val resolvedEmail = when {
            !dto.email.isNullOrBlank() -> dto.email.trim()
            legacyEmailInJabatan -> dto.jabatan.trim()
            else -> ""
        }
        val resolvedJabatan = when {
            legacyEmailInJabatan -> dto.sektor.trim().ifBlank { "Petugas Kebersihan" }
            dto.jabatan.isNotBlank() -> dto.jabatan.trim()
            else -> "Petugas Kebersihan"
        }

        val matched = existingList.firstOrNull { member ->
            (!explicitId.isNullOrBlank() && member.uid.equals(explicitId, ignoreCase = true)) ||
                (resolvedEmail.isNotBlank() && member.email.equals(resolvedEmail, ignoreCase = true)) ||
                member.nama.equals(cleanNama, ignoreCase = true)
        }

        val resolvedUid = explicitId?.uppercase()
            ?: matched?.uid
            ?: "GS-${(index + 1).toString().padStart(3, '0')}"

        val resolvedSektor = if (!legacyEmailInJabatan && dto.sektor.isNotBlank()) {
            dto.sektor.trim()
        } else {
            matched?.sektor ?: "Pasar Danga"
        }

        val resolvedLat = dto.lat?.takeIf { it != 0.0 }
            ?: matched?.latKerja
            ?: if (resolvedSektor.contains("PUPR", ignoreCase = true)) -8.572264 else -8.565315

        val resolvedLng = dto.lng?.takeIf { it != 0.0 }
            ?: matched?.longKerja
            ?: if (resolvedSektor.contains("PUPR", ignoreCase = true)) 121.249512 else 121.267163

        val preservedLocalFoto = matched?.fotoProfil?.takeIf {
            it.startsWith("/") || it.startsWith("content://") || it.startsWith("file://")
        }
        return OfficerMember(
            uid = resolvedUid,
            nama = cleanNama,
            email = resolvedEmail.ifBlank { matched?.email.orEmpty() },
            jabatan = resolvedJabatan,
            sektor = resolvedSektor,
            latKerja = resolvedLat,
            longKerja = resolvedLng,
            fotoProfil = preservedLocalFoto ?: dto.foto?.takeIf { it.isNotBlank() } ?: matched?.fotoProfil.orEmpty(),
            phone = matched?.phone.orEmpty(),
            status = matched?.status ?: "AKTIF",
            isAdmin = matched?.isAdmin ?: (resolvedUid == adminPin),
            registeredAt = matched?.registeredAt.orEmpty()
        )
    }

    private fun parseHourMinute(raw: String?, defaultHour: Int, defaultMin: Int): Pair<Int, Int> {
        if (raw.isNullOrBlank()) return defaultHour to defaultMin
        val parts = raw.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: return defaultHour to defaultMin
        val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        return h to m
    }

    fun evaluateAttendanceWindow(
        locationSetting: AttendanceLocationSetting,
        activeUid: String,
        logs: List<AttendanceLog>
    ): AttendanceWindowState {
        val cal = Calendar.getInstance(witaZone)
        val nowHour = cal.get(Calendar.HOUR_OF_DAY)
        val nowMinute = cal.get(Calendar.MINUTE)
        val nowTotalMinutes = nowHour * 60 + nowMinute

        // Batas absen mengikuti pengaturan lokasi / sheet (default 06:00 - 11:00 WITA)
        val startHour = locationSetting.openHour.coerceIn(0, 23)
        val startMin = locationSetting.openMinute.coerceIn(0, 59)
        val endHour = locationSetting.closeHour.coerceIn(0, 23)
        val endMin = locationSetting.closeMinute.coerceIn(0, 59)

        val startTotal = startHour * 60 + startMin
        val endTotal = endHour * 60 + endMin

        val phase = when {
            nowTotalMinutes < startTotal -> AttendanceWindowPhase.BEFORE_OPEN
            nowTotalMinutes > endTotal -> AttendanceWindowPhase.CLOSED_AFTER_LIMIT
            else -> AttendanceWindowPhase.OPEN
        }
        val remaining = (endTotal - nowTotalMinutes).coerceAtLeast(0)
        val today = todayDateKey()
        val alreadyDone = logs.any {
            it.dateKey == today &&
                it.officerUid.equals(activeUid, ignoreCase = true) &&
                it.recordType == AttendanceRecordType.HADIR.name
        }

        return AttendanceWindowState(
            phase = phase,
            currentTimeText = "%02d:%02d".format(nowHour, nowMinute),
            startText = "%02d:%02d".format(startHour, startMin),
            endText = "%02d:%02d".format(endHour, endMin),
            remainingMinutes = remaining,
            alreadyCheckedInToday = alreadyDone
        )
    }

    fun isDriverRole(jabatan: String?): Boolean {
        val role = jabatan.orEmpty().trim()
        return role.contains("sopir", ignoreCase = true) || role.contains("driver", ignoreCase = true)
    }

    fun isWithinDriverWorkHours(locationSetting: AttendanceLocationSetting?): Boolean {
        val cal = Calendar.getInstance(witaZone)
        val nowTotal = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val startTotal = (locationSetting?.openHour ?: WashSheetConfig.ABSEN_START_HOUR).coerceIn(0, 23) * 60 +
            (locationSetting?.openMinute ?: WashSheetConfig.ABSEN_START_MINUTE).coerceIn(0, 59)
        val endTotal = (locationSetting?.workEndHour ?: WashSheetConfig.WORK_END_HOUR).coerceIn(0, 23) * 60 +
            (locationSetting?.workEndMinute ?: WashSheetConfig.WORK_END_MINUTE).coerceIn(0, 59)
        return nowTotal in startTotal..endTotal
    }

    suspend fun verifyAdminPin(pinInput: String): Result<String> {
        val clean = pinInput.trim()
        if (clean.length < 4) {
            return Result.failure(IllegalArgumentException("PIN minimal 4 karakter."))
        }
        val current = sessionStore.getOrCreateSnapshot()
        val configuredPin = current.adminPin.ifBlank { WashSheetConfig.DEFAULT_ADMIN_PIN }
        if (clean == configuredPin) {
            return Result.success("Dashboard Admin dibuka dengan PIN Admin.")
        }
        val adminOfficer = current.officers.firstOrNull {
            it.isAdmin && it.uid.equals(clean, ignoreCase = true)
        }
        return if (adminOfficer != null) {
            Result.success("Selamat datang Admin ${adminOfficer.nama} (PIN ${adminOfficer.uid}).")
        } else {
            Result.failure(IllegalArgumentException("PIN tidak sesuai. Gunakan PIN Admin atau ID Petugas Admin (default 129000)."))
        }
    }

    suspend fun updateAdminPin(newPin: String): Result<Unit> {
        return try {
            val cleanPin = newPin.trim()
            require(cleanPin.length in 4..20) { "PIN Admin harus 4 hingga 20 karakter." }
            val current = sessionStore.getOrCreateSnapshot()
            val next = current.copy(adminPin = cleanPin)
            sessionStore.saveSnapshot(next)
            publishSnapshot(next)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleOfficerAdminAccess(uid: String): Result<Boolean> {
        return try {
            val cleanUid = uid.trim().uppercase()
            val current = sessionStore.getOrCreateSnapshot()
            var newState = false
            val updatedOfficers = current.officers.map { member ->
                if (member.uid.equals(cleanUid, ignoreCase = true)) {
                    newState = !member.isAdmin
                    member.copy(isAdmin = newState)
                } else {
                    member
                }
            }
            val next = current.copy(officers = updatedOfficers)
            sessionStore.saveSnapshot(next)
            publishSnapshot(next)
            Result.success(newState)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveAttendanceLocation(location: AttendanceLocationSetting): Result<Unit> {
        return try {
            val cleanName = location.locationName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Nama lokasi absen wajib diisi." }
            require(location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0) {
                "Koordinat latitude/longitude tidak valid."
            }
            val current = sessionStore.getOrCreateSnapshot()
            val cleanId = location.locationId.trim().ifBlank {
                "LOC-${(current.attendanceLocations.size + 1).toString().padStart(2, '0')}"
            }
            val normalizedLoc = location.copy(
                locationId = cleanId,
                locationName = cleanName,
                address = location.address.trim(),
                radiusMeters = location.radiusMeters.coerceIn(25, 10000),
                openHour = location.openHour.coerceIn(WashSheetConfig.ABSEN_START_HOUR, WashSheetConfig.ABSEN_END_HOUR - 1),
                closeHour = location.closeHour.coerceIn(WashSheetConfig.ABSEN_START_HOUR + 1, WashSheetConfig.ABSEN_END_HOUR)
            )
            val exists = current.attendanceLocations.any { it.locationId.equals(cleanId, ignoreCase = true) }
            val updatedList = if (exists) {
                current.attendanceLocations.map {
                    if (it.locationId.equals(cleanId, ignoreCase = true)) normalizedLoc else it
                }
            } else {
                current.attendanceLocations + normalizedLoc
            }
            val next = current.copy(attendanceLocations = updatedList)
            sessionStore.saveSnapshot(next)
            publishSnapshot(next)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleLocationActive(locationId: String): Result<Unit> {
        return try {
            val current = sessionStore.getOrCreateSnapshot()
            val updated = current.attendanceLocations.map { loc ->
                if (loc.locationId.equals(locationId, ignoreCase = true)) {
                    loc.copy(isActive = !loc.isActive)
                } else {
                    loc
                }
            }
            require(updated.any { it.isActive }) { "Minimal 1 lokasi absen harus tetap aktif." }
            val next = current.copy(attendanceLocations = updated)
            sessionStore.saveSnapshot(next)
            publishSnapshot(next)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun registerOfficerByUid(
        uid: String,
        nama: String,
        email: String = "",
        jabatan: String,
        sektor: String,
        phone: String,
        fotoProfil: String = "",
        isAdmin: Boolean = false,
        setAsActive: Boolean
    ): Result<Unit> {
        return try {
            val cleanUid = uid.trim().uppercase().take(40)
            val cleanNama = nama.trim().uppercase().take(80)
            val cleanEmail = email.trim().take(100)
            val cleanJabatan = jabatan.trim().ifBlank { "Petugas Kebersihan" }.take(40)
            val cleanSektor = sektor.trim().ifBlank { "Pasar Danga" }.take(60)
            val cleanPhone = phone.trim().take(30)
            require(cleanUid.length >= 3) { "ID / PIN petugas minimal 3 karakter." }
            require(cleanNama.isNotEmpty()) { "Nama petugas wajib diisi." }

            val current = sessionStore.getOrCreateSnapshot()
            val matchedSectorLoc = current.attendanceLocations.firstOrNull {
                it.locationName.equals(cleanSektor, ignoreCase = true)
            }
            val existing = current.officers.firstOrNull { it.uid.equals(cleanUid, ignoreCase = true) }

            val member = OfficerMember(
                uid = cleanUid,
                nama = cleanNama,
                email = cleanEmail.ifBlank { existing?.email.orEmpty() },
                jabatan = cleanJabatan,
                sektor = cleanSektor,
                latKerja = matchedSectorLoc?.latitude ?: existing?.latKerja ?: -8.565315,
                longKerja = matchedSectorLoc?.longitude ?: existing?.longKerja ?: 121.267163,
                fotoProfil = fotoProfil.trim().ifBlank { existing?.fotoProfil.orEmpty() },
                phone = cleanPhone,
                status = "AKTIF",
                isAdmin = isAdmin || (existing?.isAdmin == true),
                registeredAt = nowIso()
            )

            val updatedList = listOf(member) + current.officers.filterNot {
                it.uid.equals(cleanUid, ignoreCase = true)
            }
            val updatedProfile = if (setAsActive) {
                (current.profile ?: UserProfile()).copy(
                    uid = cleanUid,
                    displayName = cleanNama,
                    email = member.email,
                    jabatan = cleanJabatan,
                    sektor = cleanSektor,
                    phone = cleanPhone,
                    fotoProfil = member.fotoProfil,
                    updatedAt = nowIso()
                )
            } else {
                current.profile
            }
            val next = current.copy(
                activeUid = if (setAsActive) cleanUid else current.activeUid,
                profile = updatedProfile,
                officers = updatedList
            )
            sessionStore.saveSnapshot(next)
            publishSnapshot(next)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private var failedPinAttempts = 0
    private var pinLockUntilMs = 0L

    suspend fun verifyAndLoginOfficer(officer: OfficerMember, enteredPin: String): Result<Unit> {
        val nowMs = System.currentTimeMillis()
        if (nowMs < pinLockUntilMs) {
            val waitSeconds = ((pinLockUntilMs - nowMs) / 1000L).coerceAtLeast(1L)
            return Result.failure(
                IllegalStateException("Terlalu banyak percobaan PIN salah. Tunggu $waitSeconds detik lagi.")
            )
        }

        val cleanPin = enteredPin.trim()
        if (cleanPin.isEmpty()) {
            return Result.failure(IllegalArgumentException("Masukkan PIN pribadi Anda dari Admin."))
        }

        val current = sessionStore.getOrCreateSnapshot()
        val registered = current.officers.firstOrNull {
            it.uid.equals(officer.uid, ignoreCase = true)
        } ?: officer

        val verified = SecurityVault.verifyPinConstantTime(
            enteredPin = cleanPin,
            expectedPin = registered.uid,
            salt = registered.nama
        )
        if (!verified) {
            failedPinAttempts++
            if (failedPinAttempts >= 5) {
                pinLockUntilMs = nowMs + 30_000L
                failedPinAttempts = 0
                return Result.failure(
                    IllegalArgumentException("PIN salah 5 kali. Akses dikunci 30 detik demi keamanan.")
                )
            }
            val sisa = 5 - failedPinAttempts
            return Result.failure(
                IllegalArgumentException("PIN tidak sesuai untuk ${registered.nama} (sisa percobaan: $sisa).")
            )
        }

        failedPinAttempts = 0
        pinLockUntilMs = 0L
        return activateOfficerUid(registered.uid)
    }

    suspend fun activateOfficerUid(uid: String): Result<Unit> {
        return try {
            val cleanUid = uid.trim().uppercase()
            val current = sessionStore.getOrCreateSnapshot()
            val matched = current.officers.firstOrNull { it.uid.equals(cleanUid, ignoreCase = true) }
            val currentProfile = current.profile ?: UserProfile()
            val updatedProfile = currentProfile.copy(
                uid = cleanUid,
                displayName = matched?.nama?.ifBlank { currentProfile.displayName } ?: currentProfile.displayName,
                email = matched?.email?.ifBlank { currentProfile.email } ?: currentProfile.email,
                jabatan = matched?.jabatan?.ifBlank { currentProfile.jabatan } ?: currentProfile.jabatan,
                sektor = matched?.sektor?.ifBlank { currentProfile.sektor } ?: currentProfile.sektor,
                phone = matched?.phone?.ifBlank { currentProfile.phone } ?: currentProfile.phone,
                fotoProfil = matched?.fotoProfil ?: currentProfile.fotoProfil,
                updatedAt = nowIso()
            )
            val next = current.copy(activeUid = cleanUid, profile = updatedProfile)
            sessionStore.saveSnapshot(next)
            publishSnapshot(next)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun checkInMorningAttendance(
        locationSetting: AttendanceLocationSetting,
        deviceLatitude: Double,
        deviceLongitude: Double
    ): Result<AttendanceLog> {
        return try {
            val current = sessionStore.getOrCreateSnapshot()
            val profile = current.profile ?: UserProfile(uid = current.activeUid)
            val activeUid = profile.uid.ifBlank { current.activeUid }

            val registered = current.officers.firstOrNull {
                it.uid.equals(activeUid, ignoreCase = true)
            }
            require(registered != null) {
                "ID / UID $activeUid belum terdaftar di sheet Petugas. Pilih atau daftarkan UID terlebih dahulu."
            }
            require(registered.status.equals("AKTIF", ignoreCase = true)) {
                "Status UID $activeUid saat ini ${registered.status}."
            }

            val window = evaluateAttendanceWindow(locationSetting, activeUid, current.attendanceLogs)
            when (window.phase) {
                AttendanceWindowPhase.BEFORE_OPEN ->
                    throw IllegalStateException("Absen awal belum dibuka. Jam absen dimulai pukul ${window.startText}.")
                AttendanceWindowPhase.CLOSED_AFTER_LIMIT ->
                    throw IllegalStateException("Batas akhir absen (${window.endText}) sudah lewat. Jam absen masuk ${window.startText} - ${window.endText}.")
                AttendanceWindowPhase.OPEN -> Unit
            }
            require(!window.alreadyCheckedInToday) {
                "Anda sudah absen awal hari ini. Absen hanya diambil 1 kali pada pagi hari."
            }

            require(deviceLatitude in -90.0..90.0 && deviceLongitude in -180.0..180.0) {
                "Koordinat GPS tidak valid."
            }
            val distance = calculateDistanceMeters(
                deviceLatitude,
                deviceLongitude,
                locationSetting.latitude,
                locationSetting.longitude
            )
            if (distance > locationSetting.radiusMeters) {
                throw OutOfRadiusAttendanceException(
                    OutOfRadiusAlert(
                        locationName = locationSetting.locationName,
                        distanceMeters = distance,
                        radiusMeters = locationSetting.radiusMeters,
                        deviceLat = deviceLatitude,
                        deviceLng = deviceLongitude,
                        targetLat = locationSetting.latitude,
                        targetLng = locationSetting.longitude
                    )
                )
            }

            val officerName = SecurityVault.sanitizeForSheet(registered.nama.ifBlank { profile.displayName }, 80)
            val synced = sendCheckInToAppsScript(
                nama = officerName,
                target = SecurityVault.sanitizeForSheet(locationSetting.locationName, 60),
                lat = deviceLatitude,
                lng = deviceLongitude
            )

            val log = AttendanceLog(
                logId = "ABS-${Random.nextInt(1000, 9999)}",
                officerUid = activeUid,
                officerName = officerName,
                jabatan = registered.jabatan,
                targetLocation = locationSetting.locationName,
                recordType = AttendanceRecordType.HADIR.name,
                dateKey = todayDateKey(),
                timeText = nowTimeText(),
                latitude = deviceLatitude,
                longitude = deviceLongitude,
                distanceMeters = distance,
                note = "ABSEN AWAL BERHASIL",
                syncedToSheet = synced
            )
            val next = current.copy(attendanceLogs = listOf(log) + current.attendanceLogs)
            sessionStore.saveSnapshot(next)
            publishSnapshot(next)
            Result.success(log)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitIjinSakit(
        jenis: String,
        alasan: String
    ): Result<AttendanceLog> {
        return try {
            val cleanReason = SecurityVault.sanitizeForSheet(alasan, 200)
            require(cleanReason.length >= 3) { "Tuliskan keterangan ijin atau sakit minimal 3 karakter." }

            val current = sessionStore.getOrCreateSnapshot()
            val profile = current.profile ?: UserProfile(uid = current.activeUid)
            val activeUid = profile.uid.ifBlank { current.activeUid }
            val registered = current.officers.firstOrNull {
                it.uid.equals(activeUid, ignoreCase = true)
            }
            val officerName = SecurityVault.sanitizeForSheet((registered?.nama ?: profile.displayName).uppercase(), 80)
            val fullKeterangan = "${jenis.uppercase()}: $cleanReason"

            val synced = sendIjinSakitToAppsScript(
                nama = officerName,
                keterangan = fullKeterangan
            )

            val log = AttendanceLog(
                logId = "IJN-${Random.nextInt(1000, 9999)}",
                officerUid = activeUid,
                officerName = officerName,
                jabatan = registered?.jabatan ?: profile.jabatan,
                targetLocation = "TIDAK HADIR",
                recordType = AttendanceRecordType.IJIN_SAKIT.name,
                dateKey = todayDateKey(),
                timeText = nowTimeText(),
                note = fullKeterangan,
                syncedToSheet = synced
            )
            val next = current.copy(attendanceLogs = listOf(log) + current.attendanceLogs)
            sessionStore.saveSnapshot(next)
            publishSnapshot(next)
            Result.success(log)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendTrackingPoint(
        deviceLatitude: Double,
        deviceLongitude: Double
    ): Result<AttendanceLog> {
        return try {
            require(deviceLatitude in -90.0..90.0 && deviceLongitude in -180.0..180.0) {
                "Koordinat GPS tidak valid."
            }
            val current = sessionStore.getOrCreateSnapshot()
            val profile = current.profile ?: UserProfile(uid = current.activeUid)
            val activeUid = profile.uid.ifBlank { current.activeUid }
            val registered = current.officers.firstOrNull {
                it.uid.equals(activeUid, ignoreCase = true)
            }
            val officerName = SecurityVault.sanitizeForSheet((registered?.nama ?: profile.displayName).uppercase(), 80)

            val synced = sendTrackingToAppsScript(
                nama = officerName,
                lat = deviceLatitude,
                lng = deviceLongitude
            )

            val log = AttendanceLog(
                logId = "TRK-${Random.nextInt(1000, 9999)}",
                officerUid = activeUid,
                officerName = officerName,
                jabatan = registered?.jabatan ?: profile.jabatan,
                targetLocation = registered?.sektor ?: profile.sektor,
                recordType = AttendanceRecordType.TRACKING.name,
                dateKey = todayDateKey(),
                timeText = nowTimeText(),
                latitude = deviceLatitude,
                longitude = deviceLongitude,
                note = "Titik GPS dikirim ke sheet Tracking",
                syncedToSheet = synced
            )
            val next = current.copy(attendanceLogs = listOf(log) + current.attendanceLogs)
            sessionStore.saveSnapshot(next)
            publishSnapshot(next)
            Result.success(log)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        uid: String,
        displayName: String,
        email: String,
        jabatan: String,
        sektor: String,
        phone: String,
        address: String,
        fotoProfil: String
    ): Result<ProfileSaveResult> {
        return try {
            val cleanUid = uid.trim().uppercase().take(40)
            val cleanName = SecurityVault.sanitizeForSheet(displayName.trim().uppercase(), 80)
            val cleanEmail = SecurityVault.sanitizeForSheet(email.trim(), 100)
            val cleanJabatan = SecurityVault.sanitizeForSheet(jabatan.trim().ifBlank { "Petugas Kebersihan" }, 40)
            val cleanSektor = SecurityVault.sanitizeForSheet(sektor.trim().ifBlank { "Pasar Danga" }, 60)
            val cleanPhone = SecurityVault.sanitizeForSheet(phone.trim(), 30)
            val cleanAddress = SecurityVault.sanitizeForSheet(address.trim(), 200)
            val cleanFoto = fotoProfil.trim().take(300)
            require(cleanUid.length >= 3) { "ID / UID wajib diisi minimal 3 karakter." }
            require(cleanName.isNotEmpty()) { "Nama petugas wajib diisi." }

            val sheetFotoValue = when {
                cleanFoto.startsWith("/") || cleanFoto.startsWith("content://") || cleanFoto.startsWith("file://") -> ""
                else -> cleanFoto
            }

            val syncedToSheet = sendProfileUpdateToAppsScript(
                uid = cleanUid,
                nama = cleanName,
                email = cleanEmail,
                jabatan = cleanJabatan,
                sektor = cleanSektor,
                phone = cleanPhone,
                address = cleanAddress,
                foto = sheetFotoValue
            )

            val current = sessionStore.getOrCreateSnapshot()
            val updatedProfile = (current.profile ?: UserProfile()).copy(
                uid = cleanUid,
                displayName = cleanName,
                email = cleanEmail,
                jabatan = cleanJabatan,
                sektor = cleanSektor,
                phone = cleanPhone,
                address = cleanAddress,
                fotoProfil = cleanFoto,
                updatedAt = nowIso(),
                profileSyncedToSheet = syncedToSheet
            )
            val updatedOfficers = current.officers.map { member ->
                if (member.uid.equals(cleanUid, ignoreCase = true)) {
                    member.copy(
                        nama = cleanName,
                        email = cleanEmail.ifBlank { member.email },
                        jabatan = cleanJabatan,
                        sektor = cleanSektor,
                        phone = cleanPhone,
                        fotoProfil = cleanFoto.ifBlank { member.fotoProfil }
                    )
                } else {
                    member
                }
            }
            val next = current.copy(
                activeUid = cleanUid,
                profile = updatedProfile,
                officers = updatedOfficers
            )
            sessionStore.saveSnapshot(next)
            publishSnapshot(next)
            val msg = if (syncedToSheet) {
                "Profil petugas berhasil disimpan & diperbarui di Google Sheet."
            } else {
                "Profil tersimpan di perangkat. Google Sheet belum menerima pembaruan profil (perlu action updateProfile di Apps Script)."
            }
            Result.success(ProfileSaveResult(syncedToSheet = syncedToSheet, message = msg))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun checkDriverTrackerStatus(
        isLiveTrackingOn: Boolean,
        isAutoWorkHoursMode: Boolean,
        workHoursText: String,
        isWithinWorkHours: Boolean,
        hasLocationPermission: Boolean,
        isDeviceGpsEnabled: Boolean,
        lastSentSummary: String,
        sentCountThisSession: Int
    ): TrackerHealthStatus {
        val checkedTime = nowTimeText()
        val appsScriptOnline = runCatching { fetchWorkersResponseFromAppsScript() != null }.getOrDefault(false)

        var trackingSheetReachable = false
        var lastRowSummary = "Sheet Tracking belum terbaca"

        runCatching {
            val rows = fetchCsvRows(WashSheetConfig.TAB_TRACKING).orEmpty()
            val h0 = rows.firstOrNull()?.getOrNull(0).orEmpty().trim()
            val h3 = rows.firstOrNull()?.getOrNull(3).orEmpty().trim()
            val isPetugasFallback = h0.equals("ID", ignoreCase = true) && h3.equals("Jabatan", ignoreCase = true)
            if (rows.isNotEmpty() && !isPetugasFallback) {
                trackingSheetReachable = true
                val dataRows = rows.drop(1).filter { row -> row.any { it.isNotBlank() } }
                if (dataRows.isEmpty()) {
                    lastRowSummary = "Sheet Tracking aktif (belum ada baris koordinat)"
                } else {
                    val lastRow = dataRows.last()
                    val waktu = lastRow.getOrNull(0).orEmpty().ifBlank { "-" }
                    val nama = lastRow.getOrNull(1).orEmpty().ifBlank { "Sopir" }
                    lastRowSummary = "Terakhir di Sheet: $nama ($waktu) • Total ${dataRows.size} baris"
                }
            } else if (isPetugasFallback) {
                lastRowSummary = "Tab \"Tracking\" belum ditemukan di Google Sheet"
            }
        }

        val gpsReady = hasLocationPermission && isDeviceGpsEnabled
        val detail = when {
            !hasLocationPermission -> "Izin lokasi HP belum diberikan. Berikan izin lokasi agar tracking otomatis Sopir & Petugas berjalan pada jam $workHoursText."
            !isDeviceGpsEnabled -> "GPS perangkat mati. Nyalakan Lokasi/GPS di pengaturan HP terlebih dahulu."
            !appsScriptOnline -> "GPS aktif, namun layanan Google Apps Script belum merespons (cek koneksi internet)."
            !trackingSheetReachable -> "GPS & Apps Script aktif, namun tab Tracking di Google Sheet belum terbaca."
            isLiveTrackingOn && isAutoWorkHoursMode -> "Tracking Otomatis Sopir & Petugas HIDUP ($workHoursText): lokasi dikirim otomatis tiap 30 detik."
            isLiveTrackingOn -> "Tracker GPS HIDUP: GPS aktif, Apps Script & Sheet Tracking terhubung real-time."
            isAutoWorkHoursMode && !isWithinWorkHours -> "Di luar jadwal tracking otomatis ($workHoursText). Pelacak akan aktif kembali pukul 06:00 WITA."
            else -> "Koneksi Tracker SIAP (Apps Script & Sheet Tracking terhubung). Aktifkan switch untuk mulai kirim otomatis."
        }

        return TrackerHealthStatus(
            isChecking = false,
            isLiveTrackingOn = isLiveTrackingOn,
            isAutoWorkHoursMode = isAutoWorkHoursMode,
            workHoursText = workHoursText,
            isWithinWorkHours = isWithinWorkHours,
            appsScriptOnline = appsScriptOnline,
            trackingSheetReachable = trackingSheetReachable,
            gpsReady = gpsReady,
            lastSheetRowSummary = lastRowSummary,
            lastSentSummary = lastSentSummary,
            sentCountThisSession = sentCountThisSession,
            statusDetail = detail,
            checkedAtText = checkedTime
        )
    }

    fun calculateDistanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Int {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0].roundToInt()
    }

    private suspend fun fetchCsvRows(tabName: String): List<List<String>>? = withContext(Dispatchers.IO) {
        val url = WashSheetConfig.gvizCsvUrl(tabName)
        val req = Request.Builder().url(url).get().build()
        okHttp.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            if (body.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true)) return@use null
            CsvParser.parse(body)
        }
    }

    private fun mapLocationDtos(
        dtos: List<LocationDto>,
        fallbackOpenH: Int?,
        fallbackCloseH: Int?,
        fallbackJamBuka: String?,
        fallbackJamTutup: String?
    ): List<AttendanceLocationSetting> {
        val defaultOpen = fallbackOpenH
            ?: fallbackJamBuka?.let { parseHourMinute(it, WashSheetConfig.ABSEN_START_HOUR, 0).first }
            ?: WashSheetConfig.ABSEN_START_HOUR
        val defaultClose = fallbackCloseH
            ?: fallbackJamTutup?.let { parseHourMinute(it, WashSheetConfig.ABSEN_END_HOUR, 0).first }
            ?: WashSheetConfig.ABSEN_END_HOUR

        return dtos.mapIndexedNotNull { idx, dto ->
            val lat = dto.lat ?: return@mapIndexedNotNull null
            val lng = dto.lng ?: return@mapIndexedNotNull null
            val name = dto.nama.trim().ifBlank { return@mapIndexedNotNull null }
            val (openH, openM) = when {
                dto.openHour != null -> dto.openHour to 0
                !dto.jamBuka.isNullOrBlank() -> parseHourMinute(dto.jamBuka, defaultOpen, 0)
                else -> defaultOpen to 0
            }
            val (closeH, closeM) = when {
                dto.closeHour != null -> dto.closeHour to 0
                !dto.jamTutup.isNullOrBlank() -> parseHourMinute(dto.jamTutup, defaultClose, 0)
                else -> defaultClose to 0
            }
            AttendanceLocationSetting(
                locationId = dto.id?.ifBlank { null } ?: "LOC-${idx + 1}",
                locationName = name,
                address = dto.alamat.orEmpty(),
                latitude = lat,
                longitude = lng,
                radiusMeters = (dto.radius ?: 300).coerceIn(25, 10000),
                openHour = openH.coerceIn(0, 23),
                openMinute = openM.coerceIn(0, 59),
                closeHour = closeH.coerceIn(0, 23),
                closeMinute = closeM.coerceIn(0, 59),
                isActive = dto.aktif ?: true,
                fromRemoteSheet = true
            )
        }
    }

    private suspend fun fetchWorkersResponseFromAppsScript(): GetWorkersResponse? =
        withContext(Dispatchers.IO) {
            val base = WashSheetConfig.EMBEDDED_APPS_SCRIPT_URL.toHttpUrlOrNull() ?: return@withContext null
            val url = base.newBuilder()
                .addQueryParameter("action", "getAllWorkers")
                .build()
            val req = Request.Builder().url(url).get().build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty()
                if (raw.trimStart().startsWith("<")) return@use null
                val parsed = runCatching { workersRespAdapter.fromJson(raw) }.getOrNull()
                if (parsed?.status.equals("success", ignoreCase = true)) parsed else null
            }
        }

    private suspend fun fetchLocationsFromAppsScript(): GetLocationsResponse? =
        withContext(Dispatchers.IO) {
            val base = WashSheetConfig.EMBEDDED_APPS_SCRIPT_URL.toHttpUrlOrNull() ?: return@withContext null
            val url = base.newBuilder()
                .addQueryParameter("action", "getLocations")
                .build()
            val req = Request.Builder().url(url).get().build()
            runCatching {
                okHttp.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val raw = resp.body?.string().orEmpty()
                    if (raw.trimStart().startsWith("<")) return@use null
                    val parsed = runCatching { locationsRespAdapter.fromJson(raw) }.getOrNull()
                    if (parsed?.status.equals("success", ignoreCase = true)) parsed else null
                }
            }.getOrNull()
        }

    private suspend fun sendCheckInToAppsScript(
        nama: String,
        target: String,
        lat: Double,
        lng: Double
    ): Boolean = withContext(Dispatchers.IO) {
        if (!WashSheetConfig.isAppsScriptConfigured()) return@withContext false
        val base = WashSheetConfig.EMBEDDED_APPS_SCRIPT_URL.toHttpUrlOrNull() ?: return@withContext false
        val url = base.newBuilder()
            .addQueryParameter("action", "checkIn")
            .addQueryParameter("nama", nama)
            .addQueryParameter("target", target)
            .addQueryParameter("lat", lat.toString())
            .addQueryParameter("long", lng.toString())
            .build()
        return@withContext runCatching {
            val req = Request.Builder().url(url).get().build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val bodyStr = resp.body?.string().orEmpty()
                val parsed = genericRespAdapter.fromJson(bodyStr)
                parsed?.status.equals("success", ignoreCase = true) ||
                    parsed?.status.equals("sukses", ignoreCase = true) ||
                    bodyStr.contains("success", ignoreCase = true) ||
                    bodyStr.contains("sukses", ignoreCase = true) ||
                    bodyStr.contains("berhasil", ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    private suspend fun sendIjinSakitToAppsScript(
        nama: String,
        keterangan: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (!WashSheetConfig.isAppsScriptConfigured()) return@withContext false
        val base = WashSheetConfig.EMBEDDED_APPS_SCRIPT_URL.toHttpUrlOrNull() ?: return@withContext false
        val url = base.newBuilder()
            .addQueryParameter("action", "submitIjinSakit")
            .addQueryParameter("nama", nama)
            .addQueryParameter("keterangan", keterangan)
            .build()
        return@withContext runCatching {
            val req = Request.Builder().url(url).get().build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val bodyStr = resp.body?.string().orEmpty()
                val parsed = genericRespAdapter.fromJson(bodyStr)
                parsed?.status.equals("success", ignoreCase = true) ||
                    parsed?.status.equals("sukses", ignoreCase = true) ||
                    bodyStr.contains("success", ignoreCase = true) ||
                    bodyStr.contains("sukses", ignoreCase = true) ||
                    bodyStr.contains("berhasil", ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    private suspend fun sendProfileUpdateToAppsScript(
        uid: String,
        nama: String,
        email: String,
        jabatan: String,
        sektor: String,
        phone: String,
        address: String,
        foto: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (!WashSheetConfig.isAppsScriptConfigured()) return@withContext false
        val base = WashSheetConfig.EMBEDDED_APPS_SCRIPT_URL.toHttpUrlOrNull() ?: return@withContext false
        val url = base.newBuilder()
            .addQueryParameter("action", "updateProfile")
            .addQueryParameter("id", uid)
            .addQueryParameter("pin", uid)
            .addQueryParameter("nama", nama)
            .addQueryParameter("email", email)
            .addQueryParameter("jabatan", jabatan)
            .addQueryParameter("sektor", sektor)
            .addQueryParameter("phone", phone)
            .addQueryParameter("address", address)
            .addQueryParameter("foto", foto)
            .build()
        return@withContext runCatching {
            val req = Request.Builder().url(url).get().build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val bodyStr = resp.body?.string().orEmpty()
                if (bodyStr.trimStart().startsWith("<")) return@use false
                val parsed = runCatching { genericRespAdapter.fromJson(bodyStr) }.getOrNull()
                parsed?.status.equals("success", ignoreCase = true) ||
                    parsed?.status.equals("sukses", ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    private suspend fun sendTrackingToAppsScript(
        nama: String,
        lat: Double,
        lng: Double
    ): Boolean = withContext(Dispatchers.IO) {
        if (!WashSheetConfig.isAppsScriptConfigured()) return@withContext false
        return@withContext runCatching {
            val json = trackingAdapter.toJson(TrackingPostPayload(nama = nama, lat = lat, lng = lng))
            val body = json.toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url(WashSheetConfig.EMBEDDED_APPS_SCRIPT_URL)
                .post(body)
                .build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val bodyStr = resp.body?.string().orEmpty()
                if (bodyStr.trimStart().startsWith("<")) return@use false
                val parsed = runCatching { genericRespAdapter.fromJson(bodyStr) }.getOrNull()
                parsed?.status.equals("sukses", ignoreCase = true) ||
                    parsed?.status.equals("success", ignoreCase = true) ||
                    bodyStr.contains("\"sukses\"", ignoreCase = true) ||
                    bodyStr.contains("\"success\"", ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "CrewAttendanceRepo"
    }
}
