package com.example.data.remote

import com.squareup.moshi.JsonClass

/** Payload POST JSON ke Code.gs doPost(e) untuk sheet "Tracking" */
@JsonClass(generateAdapter = true)
data class TrackingPostPayload(
    val nama: String,
    val lat: Double,
    val lng: Double
)

@JsonClass(generateAdapter = true)
data class WorkerDto(
    val id: String? = null,
    val pin: String? = null,
    val nama: String = "",
    val email: String? = null,
    val jabatan: String = "Petugas Kebersihan",
    val sektor: String = "Pasar Danga",
    val lat: Double? = null,
    val lng: Double? = null,
    val foto: String? = null
)

@JsonClass(generateAdapter = true)
data class LocationDto(
    val id: String? = null,
    val nama: String = "",
    val alamat: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val radius: Int? = null,
    val jamBuka: String? = null,
    val jamTutup: String? = null,
    val openHour: Int? = null,
    val closeHour: Int? = null,
    val aktif: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class GetWorkersResponse(
    val status: String = "",
    val data: List<WorkerDto> = emptyList(),
    val locations: List<LocationDto>? = null,
    val jamBuka: String? = null,
    val jamTutup: String? = null,
    val openHour: Int? = null,
    val closeHour: Int? = null,
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class GetLocationsResponse(
    val status: String = "",
    val data: List<LocationDto> = emptyList(),
    val jamBuka: String? = null,
    val jamTutup: String? = null,
    val openHour: Int? = null,
    val closeHour: Int? = null,
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class GenericGsResponse(
    val status: String = "",
    val message: String? = null
)

object CsvParser {
    fun parse(csvText: String): List<List<String>> {
        if (csvText.isBlank()) return emptyList()
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentCell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < csvText.length) {
            val ch = csvText[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < csvText.length && csvText[i + 1] == '"') {
                        currentCell.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentCell.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(currentCell.toString().trim())
                        currentCell.clear()
                    }
                    '\r' -> Unit
                    '\n' -> {
                        currentRow.add(currentCell.toString().trim())
                        if (currentRow.any { it.isNotEmpty() }) {
                            rows.add(currentRow.toList())
                        }
                        currentRow.clear()
                        currentCell.clear()
                    }
                    else -> currentCell.append(ch)
                }
            }
            i++
        }
        if (currentCell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentCell.toString().trim())
            if (currentRow.any { it.isNotEmpty() }) {
                rows.add(currentRow.toList())
            }
        }
        return rows
    }
}
