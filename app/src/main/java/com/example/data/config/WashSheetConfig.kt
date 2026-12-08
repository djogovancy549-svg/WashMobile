package com.example.data.config

/**
 * Konfigurasi koneksi Google Sheet & Google Apps Script (Code.gs) yang tertanam
 * langsung di dalam kode aplikasi Absen Petugas Kebersihan.
 */
object WashSheetConfig {
    // URL Web App Google Apps Script (Code.gs) yang sudah dideploy & tertanam langsung:
    const val EMBEDDED_APPS_SCRIPT_URL: String =
        "https://script.google.com/macros/s/AKfycbz3lbQGWuF_QkATAA_ECvACcVcjvGe2JMB0JtU5_jtc9QhNqqQqxEd-k5i4gUbb5yU/exec"

    const val EMBEDDED_SPREADSHEET_TITLE: String = "ABSENSI ONLINE PETUGAS SAMPAH"
    const val EMBEDDED_SPREADSHEET_ID: String = "1ULoqqIyDFptTs3ZTOLYrI2UtKqivteRVX68ddbxMKBc"

    // Aturan jam absen default: 06:00 s/d 11:00 WITA (ditimpa otomatis dari tab Pengaturan Sheet)
    const val ABSEN_START_HOUR: Int = 6
    const val ABSEN_START_MINUTE: Int = 0
    const val ABSEN_END_HOUR: Int = 11
    const val ABSEN_END_MINUTE: Int = 0
    // Jam tracking otomatis default untuk Sopir & Petugas: 06:00 s/d 11:00 WITA
    const val WORK_END_HOUR: Int = 11
    const val WORK_END_MINUTE: Int = 0
    const val DEFAULT_ADMIN_PIN: String = "129000"

    // Nama tab di Google Sheet Admin
    const val TAB_PENGATURAN = "Pengaturan"
    const val TAB_LOKASI_ABSEN = "LokasiAbsen"
    const val TAB_PETUGAS = "Petugas"
    const val TAB_ABSENSI = "Absensi"
    const val TAB_TRACKING = "Tracking"

    fun isSpreadsheetIdConfigured(): Boolean =
        EMBEDDED_SPREADSHEET_ID.isNotBlank() &&
            EMBEDDED_SPREADSHEET_ID != "TERHUBUNG_VIA_APPS_SCRIPT" &&
            EMBEDDED_SPREADSHEET_ID != "ABSEN_PETUGAS_ADMIN_SHEET_ID" &&
            !EMBEDDED_SPREADSHEET_ID.startsWith("ISI_")

    fun isAppsScriptConfigured(): Boolean =
        EMBEDDED_APPS_SCRIPT_URL.startsWith("https://script.google.com/")

    fun gvizCsvUrl(tabName: String): String =
        "https://docs.google.com/spreadsheets/d/$EMBEDDED_SPREADSHEET_ID/gviz/tq?tqx=out:csv&sheet=$tabName&_ts=${System.currentTimeMillis()}"
}
