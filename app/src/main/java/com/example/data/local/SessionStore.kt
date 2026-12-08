package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.config.WashSheetConfig
import com.example.data.model.AttendanceLocationSetting
import com.example.data.model.AttendanceLog
import com.example.data.model.OfficerMember
import com.example.data.model.SanitationCatalog
import com.example.data.model.UserProfile
import com.example.data.security.SecurityVault
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.crewDataStore by preferencesDataStore(name = "absen_petugas_store")

@JsonClass(generateAdapter = true)
data class LocalCrewSnapshot(
    val activeUid: String = "",
    val isLoggedIn: Boolean = false,
    val adminPin: String = WashSheetConfig.DEFAULT_ADMIN_PIN,
    val profile: UserProfile? = null,
    val officers: List<OfficerMember> = emptyList(),
    val attendanceLocations: List<AttendanceLocationSetting> = emptyList(),
    val attendanceLogs: List<AttendanceLog> = emptyList()
)

class SessionStore(private val context: Context) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val snapshotAdapter = moshi.adapter(LocalCrewSnapshot::class.java)

    private object Keys {
        val SNAPSHOT_JSON = stringPreferencesKey("crew_snapshot_json")
    }

    val snapshotFlow: Flow<LocalCrewSnapshot> = context.crewDataStore.data.map { prefs ->
        val raw = prefs[Keys.SNAPSHOT_JSON]
        val decrypted = if (!raw.isNullOrBlank()) SecurityVault.decryptLocalPayload(raw) else ""
        val decoded = if (decrypted.isNotBlank()) {
            runCatching { snapshotAdapter.fromJson(decrypted) }.getOrNull()
        } else {
            null
        }
        decoded ?: LocalCrewSnapshot()
    }.flowOn(Dispatchers.IO)

    suspend fun getOrCreateSnapshot(): LocalCrewSnapshot = withContext(Dispatchers.IO) {
        val current = snapshotFlow.first()
        val seededOfficers = if (current.officers.isEmpty()) {
            SanitationCatalog.seedOfficersFromSheet
        } else {
            val existingIds = current.officers.map { it.uid.uppercase() }.toSet()
            val missingSeeds = SanitationCatalog.seedOfficersFromSheet.filterNot {
                existingIds.contains(it.uid.uppercase())
            }
            current.officers + missingSeeds
        }

        val defaultOfficer = seededOfficers.firstOrNull { it.uid == "147639" } ?: seededOfficers.first()
        val needsInit = current.officers.isEmpty() ||
            current.attendanceLocations.isEmpty() ||
            seededOfficers.size != current.officers.size

        if (!needsInit) {
            return@withContext current
        }

        val uid = current.activeUid.ifBlank { defaultOfficer.uid }
        val matched = seededOfficers.firstOrNull { it.uid.equals(uid, ignoreCase = true) } ?: defaultOfficer
        val profile = current.profile ?: UserProfile(
            uid = matched.uid,
            displayName = matched.nama,
            email = matched.email,
            jabatan = matched.jabatan,
            sektor = matched.sektor,
            fotoProfil = matched.fotoProfil
        )
        val locations = current.attendanceLocations.ifEmpty {
            SanitationCatalog.defaultLocations
        }
        val initialized = current.copy(
            activeUid = uid,
            isLoggedIn = current.isLoggedIn,
            adminPin = current.adminPin.ifBlank { WashSheetConfig.DEFAULT_ADMIN_PIN },
            profile = profile,
            officers = seededOfficers,
            attendanceLocations = locations
        )
        saveSnapshot(initialized)
        initialized
    }

    suspend fun saveSnapshot(snapshot: LocalCrewSnapshot) = withContext(Dispatchers.IO) {
        val json = snapshotAdapter.toJson(snapshot)
        val encrypted = SecurityVault.encryptLocalPayload(json)
        context.crewDataStore.edit { prefs ->
            prefs[Keys.SNAPSHOT_JSON] = encrypted
        }
    }
}
