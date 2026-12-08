package com.example.data.model

import com.squareup.moshi.JsonClass

enum class AttendanceRecordType(val label: String) {
    HADIR("Absen Awal"),
    IJIN_SAKIT("Ijin / Sakit"),
    TRACKING("Tracking GPS")
}

enum class AttendanceWindowPhase {
    BEFORE_OPEN,
    OPEN,
    CLOSED_AFTER_LIMIT
}

data class AttendanceWindowState(
    val phase: AttendanceWindowPhase,
    val currentTimeText: String,
    val startText: String,
    val endText: String,
    val remainingMinutes: Int,
    val alreadyCheckedInToday: Boolean
) {
    val canCheckInNow: Boolean
        get() = phase == AttendanceWindowPhase.OPEN && !alreadyCheckedInToday
}

data class BannerSlide(
    val id: String,
    val badge: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String
)

object SanitationCatalog {
    // 8 gambar banner penghias gratis bersumber langsung dari Unsplash (tema kebersihan & lingkungan)
    val bannerSlides: List<BannerSlide> = listOf(
        BannerSlide(
            id = "slide_1",
            badge = "UNSPLASH #1 • DISIPLIN PAGI",
            title = "Tertib Absen Masuk 06:00 - 11:00",
            subtitle = "Presensi pagi petugas kebersihan ditutup pukul 11:00 WITA.",
            imageUrl = "https://images.unsplash.com/photo-1532996122705-e3d6f63375f5?auto=format&fit=crop&w=1080&q=80"
        ),
        BannerSlide(
            id = "slide_2",
            badge = "UNSPLASH #2 • PASAR DANGA BERSIH",
            title = "Aksi Bersih Lingkungan Berkelanjutan",
            subtitle = "Menjaga area Pasar Danga, drainase, dan fasilitas umum tetap higienis.",
            imageUrl = "https://images.unsplash.com/photo-1618477388954-7852f32655ec?auto=format&fit=crop&w=1080&q=80"
        ),
        BannerSlide(
            id = "slide_3",
            badge = "UNSPLASH #3 • LINGKUNGAN ASRI",
            title = "Kota Hijau Berawal dari Petugas Andal",
            subtitle = "Pantau sektor tugas harian Anda langsung dari aplikasi lapangan.",
            imageUrl = "https://images.unsplash.com/photo-1542601906990-b4d3fb778b09?auto=format&fit=crop&w=1080&q=80"
        ),
        BannerSlide(
            id = "slide_4",
            badge = "UNSPLASH #4 • TIM LAPANGAN",
            title = "Sinergi Petugas Kebersihan & Sopir",
            subtitle = "Setiap PIN / ID petugas terhubung rapi ke Google Sheet Petugas.",
            imageUrl = "https://images.unsplash.com/photo-1593113598332-cd288d649433?auto=format&fit=crop&w=1080&q=80"
        ),
        BannerSlide(
            id = "slide_5",
            badge = "UNSPLASH #5 • KELOLA SAMPAH",
            title = "Pengangkutan Tepat Jadwal & Rute",
            subtitle = "Gunakan fitur Tracking GPS untuk laporan posisi armada di sektor.",
            imageUrl = "https://images.unsplash.com/photo-1530587191325-3db32d826c18?auto=format&fit=crop&w=1080&q=80"
        ),
        BannerSlide(
            id = "slide_6",
            badge = "UNSPLASH #6 • AREA DINAS PUPR",
            title = "Kawasan Kerja Bersih & Tertata",
            subtitle = "Lokasi absen & radius kerja dikelola admin melalui Dashboard Admin.",
            imageUrl = "https://images.unsplash.com/photo-1758599668932-484f54cdf48f?auto=format&fit=crop&w=1080&q=80"
        ),
        BannerSlide(
            id = "slide_7",
            badge = "UNSPLASH #7 • UDARA BERSIH",
            title = "Komitmen Kebersihan Sejak Pukul 06:00",
            subtitle = "Laporkan ijin atau sakit secara transparan sebelum batas akhir.",
            imageUrl = "https://images.unsplash.com/photo-1466611653911-95081537e5b7?auto=format&fit=crop&w=1080&q=80"
        ),
        BannerSlide(
            id = "slide_8",
            badge = "UNSPLASH #8 • TAMAN TERJAGA",
            title = "Warisan Alam Bersih untuk Masyarakat",
            subtitle = "Semangat bertugas pagi menjaga kebersihan seluruh sektor wilayah.",
            imageUrl = "https://images.unsplash.com/photo-1513836279014-a89f7a76ae86?auto=format&fit=crop&w=1080&q=80"
        )
    )

    // Koordinat sesuai sheet Petugas (Pasar Danga & DINAS PUPR)
    val defaultLocations: List<AttendanceLocationSetting> = listOf(
        AttendanceLocationSetting(
            locationId = "LOC-01",
            locationName = "Pasar Danga",
            address = "Sektor Pasar Danga (Koordinat Sheet Petugas)",
            latitude = -8.565315,
            longitude = 121.267163,
            radiusMeters = 300,
            openHour = 6,
            openMinute = 0,
            closeHour = 11,
            closeMinute = 0,
            isActive = true,
            fromRemoteSheet = false
        ),
        AttendanceLocationSetting(
            locationId = "LOC-02",
            locationName = "DINAS PUPR",
            address = "Kompleks Dinas PUPR (Koordinat Sheet Petugas)",
            latitude = -8.572264,
            longitude = 121.249512,
            radiusMeters = 300,
            openHour = 6,
            openMinute = 0,
            closeHour = 11,
            closeMinute = 0,
            isActive = true,
            fromRemoteSheet = false
        )
    )

    // Data awal sesuai sheet Petugas (ID sebagai PIN/UID, Nama, Email, Jabatan, Sektor_Kerja, Lat_Kerja, Long_Kerja, Foto_Profi)
    val seedOfficersFromSheet: List<OfficerMember> = listOf(
        OfficerMember("129000", "DEVELOPPER APPS", "binamargapuprnagekeo@gmail.com", "Petugas Kebersihan", "DINAS PUPR", -8.572264, 121.249512, "", isAdmin = true),
        OfficerMember("147639", "FRUMENSIUS PIATU", "frumenpiatu9@gmail.com", "Sopir", "Pasar Danga", -8.565315, 121.267163, "👷‍♀️"),
        OfficerMember("774062", "YEREMIAS GOU", "yegodiego@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565316, 121.267164, "👷‍♀️"),
        OfficerMember("959051", "CHRISTOFORUS TENA", "kristoforustena882@gmail.com", "Sopir", "Pasar Danga", -8.565317, 121.267165, "👷‍♂️"),
        OfficerMember("180985", "MARIANUS PETRUS KOTA", "marnokota09@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565318, 121.267166, "https://drive.google.com/thumbnail?id=1JvYUDyWFkWpRWC7Dz5jjC3NqfhnLLRcG"),
        OfficerMember("612698", "EMILIANUS YUKUNDIANUS B. WELE", "emilianuswele@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565319, 121.267167, "https://drive.google.com/thumbnail?id=1GJNKsbfs4f5yKDWxkbzlSsexT8OXPmJj"),
        OfficerMember("81558", "AGUSTINUS MEGA", "gustimega82@gmai.com", "Petugas Kebersihan", "Pasar Danga", -8.565320, 121.267168, "👷‍♂️"),
        OfficerMember("552623", "MERLIANA TASO", "erlintasso@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565321, 121.267169, "https://drive.google.com/thumbnail?id=1j4DOAsWQyqv7aXgv8GsfT3_CLpms65l8"),
        OfficerMember("697108", "ANTONIUS ELIAS DHAE", "dhaeantonius8@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565322, 121.267170, "https://drive.google.com/thumbnail?id=1GHB15pJcu4w2MgkhF01KSo1jL2loy_t3"),
        OfficerMember("947393", "ELISABETH FAUSTINA WONA", "wonanonny09@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565323, 121.267171, "https://drive.google.com/thumbnail?id=1ps9cd6goBJ9ulYVvQpibSYOsbgj790lS"),
        OfficerMember("302673", "EFRIDA POLU", "efridapolu@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565324, 121.267172, "👷‍♂️"),
        OfficerMember("613344", "EDELBERTUS RAWI JAWA", "edeljawa28@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565325, 121.267173, ""),
        OfficerMember("936041", "MARIANA WEA JE", "marniweaje3@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565326, 121.267174, "https://drive.google.com/thumbnail?id=1VbEBs-doXAxfctixe7jOjLi3dBlyAu8d"),
        OfficerMember("393928", "ARNOLDUS RAGA", "aron92950@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565327, 121.267175, ""),
        OfficerMember("124946", "BENEDIKTUS KADU", "benediktuskadu46@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565328, 121.267176, ""),
        OfficerMember("356298", "MARIO PASKALIANO WODA JO", "paskaliano11@gmail.com", "Sopir", "Pasar Danga", -8.565329, 121.267177, ""),
        OfficerMember("569803", "WERENFRIDUS SIGA", "sigawerenfridus@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565330, 121.267178, ""),
        OfficerMember("492275", "YOHANES SA TIMU", "hanstimu91@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565331, 121.267179, ""),
        OfficerMember("348591", "ANDREAS LIAN WUNGA", "anjaswunga87@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565332, 121.267180, "https://drive.google.com/thumbnail?id=1Owv161wCSAb0EI51mS3vDnWvPJTYQZ4I"),
        OfficerMember("244986", "ADRIANUS RAGA", "aldyraga42@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565333, 121.267181, ""),
        OfficerMember("759589", "RIKARDUS KITA", "kitaardus@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565334, 121.267182, "https://drive.google.com/thumbnail?id=1Wx7UUDumq0w3wmETsVBI7PNqCALDzt05"),
        OfficerMember("206653", "ROBERT JOSIANUS WALU", "waluboby@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565335, 121.267183, ""),
        OfficerMember("867357", "ADRIANUS PATI UWA", "adrianusuwa18@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565336, 121.267184, "https://drive.google.com/thumbnail?id=1UiFzlIqBJ9kC2E0zk9ZjFMf4ISgORomK"),
        OfficerMember("925171", "PETRUS KANISIUS AME DAGI", "rusnidagi@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565337, 121.267185, "https://drive.google.com/thumbnail?id=1XRZW7Z8iMkIiaHUHmcfFsTmCt7xmq2q1"),
        OfficerMember("855226", "VINSENSENO VIRGILIUS AME ENA", "firgiena375@gmail.com", "Petugas Kebersihan", "Pasar Danga", -8.565338, 121.267186, "https://drive.google.com/thumbnail?id=1I7Sm-2dYGOy3lFz4abC_8ZXeaT6Fa2_4"),
        OfficerMember("480116", "ZENOBIUS ARA", "arazenobius@gmail.com", "Petugas Kebersihan", "DINAS PUPR", -8.572264, 121.249512, "")
    )

    val roles: List<String> = listOf("Petugas Kebersihan", "Sopir", "Koordinator", "Admin")
    val sectors: List<String> = listOf("Pasar Danga", "DINAS PUPR", "All")
}

@JsonClass(generateAdapter = true)
data class UserProfile(
    val uid: String = "",
    val displayName: String = "FRUMENSIUS PIATU",
    val email: String = "",
    val jabatan: String = "Sopir",
    val sektor: String = "Pasar Danga",
    val phone: String = "",
    val address: String = "",
    val fotoProfil: String = "",
    val updatedAt: String = "",
    val profileSyncedToSheet: Boolean = true
)

data class ProfileSaveResult(
    val syncedToSheet: Boolean,
    val message: String
)

data class TrackerHealthStatus(
    val isChecking: Boolean = false,
    val isLiveTrackingOn: Boolean = false,
    val isAutoWorkHoursMode: Boolean = false,
    val workHoursText: String = "06:00 - 11:00 WITA",
    val isWithinWorkHours: Boolean = false,
    val appsScriptOnline: Boolean = false,
    val trackingSheetReachable: Boolean = false,
    val gpsReady: Boolean = false,
    val lastSheetRowSummary: String = "Belum dicek",
    val lastSentSummary: String = "Belum ada kiriman pada sesi ini",
    val sentCountThisSession: Int = 0,
    val statusDetail: String = "Ketuk Cek Tracker untuk memeriksa status koneksi tracker otomatis.",
    val checkedAtText: String = ""
)

data class OutOfRadiusAlert(
    val locationName: String,
    val distanceMeters: Int,
    val radiusMeters: Int,
    val deviceLat: Double,
    val deviceLng: Double,
    val targetLat: Double,
    val targetLng: Double
) {
    val excessMeters: Int
        get() = (distanceMeters - radiusMeters).coerceAtLeast(1)
}

data class AttendanceSuccessAlert(
    val officerName: String,
    val jabatan: String,
    val locationName: String,
    val distanceMeters: Int,
    val radiusMeters: Int,
    val timeText: String,
    val syncedToSheet: Boolean
)

@JsonClass(generateAdapter = true)
data class AttendanceLocationSetting(
    val locationId: String = "LOC-01",
    val locationName: String = "Pasar Danga",
    val address: String = "",
    val latitude: Double = -8.565315,
    val longitude: Double = 121.267163,
    val radiusMeters: Int = 300,
    val openHour: Int = 6,
    val openMinute: Int = 0,
    val closeHour: Int = 11,
    val closeMinute: Int = 0,
    val workEndHour: Int = 11,
    val workEndMinute: Int = 0,
    val isActive: Boolean = true,
    val fromRemoteSheet: Boolean = false
) {
    fun formattedWindow(): String =
        "%02d:%02d - %02d:%02d".format(openHour, openMinute, closeHour, closeMinute)

    fun formattedWorkHours(): String =
        "%02d:%02d - %02d:%02d".format(openHour, openMinute, workEndHour, workEndMinute)
}

@JsonClass(generateAdapter = true)
data class OfficerMember(
    val uid: String = "",
    val nama: String = "",
    val email: String = "",
    val jabatan: String = "Petugas Kebersihan",
    val sektor: String = "Pasar Danga",
    val latKerja: Double = -8.565315,
    val longKerja: Double = 121.267163,
    val fotoProfil: String = "",
    val phone: String = "",
    val status: String = "AKTIF",
    val isAdmin: Boolean = false,
    val registeredAt: String = ""
)

@JsonClass(generateAdapter = true)
data class AttendanceLog(
    val logId: String = "",
    val officerUid: String = "",
    val officerName: String = "",
    val jabatan: String = "",
    val targetLocation: String = "",
    val recordType: String = AttendanceRecordType.HADIR.name,
    val dateKey: String = "",
    val timeText: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val distanceMeters: Int = 0,
    val note: String = "",
    val syncedToSheet: Boolean = false
) {
    fun resolvedType(): AttendanceRecordType =
        enumValues<AttendanceRecordType>().firstOrNull { it.name == recordType } ?: AttendanceRecordType.HADIR
}
