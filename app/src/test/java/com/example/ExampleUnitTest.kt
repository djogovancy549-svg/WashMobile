package com.example

import com.example.data.config.WashSheetConfig
import com.example.data.model.SanitationCatalog
import com.example.data.remote.CsvParser
import com.example.data.security.SecurityVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun embedded_script_url_and_sheet_id_are_configured() {
        assertTrue(WashSheetConfig.isAppsScriptConfigured())
        assertTrue(WashSheetConfig.isSpreadsheetIdConfigured())
        assertTrue(WashSheetConfig.EMBEDDED_APPS_SCRIPT_URL.endsWith("/exec"))
        assertEquals("Pengaturan", WashSheetConfig.TAB_PENGATURAN)
        assertEquals("129000", WashSheetConfig.DEFAULT_ADMIN_PIN)
    }

    @Test
    fun unsplash_banners_and_sheet_seed_officers_are_complete() {
        assertEquals(8, SanitationCatalog.bannerSlides.size)
        assertTrue(SanitationCatalog.bannerSlides.all { it.imageUrl.startsWith("https://images.unsplash.com/") })
        assertEquals(26, SanitationCatalog.seedOfficersFromSheet.size)
        assertTrue(SanitationCatalog.seedOfficersFromSheet.any { it.uid == "129000" && it.isAdmin })
        assertTrue(SanitationCatalog.seedOfficersFromSheet.any { it.uid == "147639" && it.nama == "FRUMENSIUS PIATU" })
        assertTrue(SanitationCatalog.defaultLocations.any { it.locationName == "Pasar Danga" && it.latitude == -8.565315 })
        assertTrue(SanitationCatalog.defaultLocations.any { it.locationName == "DINAS PUPR" && it.latitude == -8.572264 })
    }

    @Test
    fun csv_parser_reads_petugas_row_cleanly() {
        val rows = CsvParser.parse(
            "ID,Nama ,Email,Jabatan,Sektor_Kerja,Lat_Kerja,Long_Kerja,Foto_Profi\n" +
                "147639,FRUMENSIUS PIATU,frumenpiatu9@gmail.com,Sopir,Pasar Danga,-8.565315,121.267163,\uD83D\uDC77\u200D\u2640\uFE0F"
        )
        assertEquals(2, rows.size)
        assertEquals("147639", rows[1][0])
        assertEquals("FRUMENSIUS PIATU", rows[1][1])
        assertEquals("Pasar Danga", rows[1][4])
    }

    @Test
    fun security_vault_verifies_pin_and_sanitizes_sheet_inputs() {
        assertTrue(SecurityVault.verifyPinConstantTime("147639", "147639", "FRUMENSIUS PIATU"))
        assertFalse(SecurityVault.verifyPinConstantTime("000000", "147639", "FRUMENSIUS PIATU"))
        assertFalse(SecurityVault.verifyPinConstantTime("", "147639", "FRUMENSIUS PIATU"))

        assertEquals("'=CMD()", SecurityVault.sanitizeForSheet("=CMD()\r\n"))
        assertEquals("'+1+1", SecurityVault.sanitizeForSheet("+1+1"))
        assertEquals("Demam tinggi", SecurityVault.sanitizeForSheet("  Demam\ttinggi  "))

        assertTrue(SecurityVault.isSafeRemoteImageUrl("https://drive.google.com/thumbnail?id=abc"))
        assertFalse(SecurityVault.isSafeRemoteImageUrl("http://example.com/a.jpg"))
        assertFalse(SecurityVault.isSafeRemoteImageUrl("javascript:alert(1)"))
    }
}
