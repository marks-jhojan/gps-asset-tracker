package com.example.assettracker.location

enum class SmartFrequencyProfile(
    val title: String,
    val intervalMs: Long,
    val fastestIntervalMs: Long
) {
    QUIETO(
        title = "Quieto (2 min)",
        intervalMs = 120_000L,
        fastestIntervalMs = 60_000L
    ),
    CAMINANDO(
        title = "Caminando (30s)",
        intervalMs = 30_000L,
        fastestIntervalMs = 15_000L
    ),
    VEHICULO(
        title = "Vehículo (15s)",
        intervalMs = 15_000L,
        fastestIntervalMs = 8_000L
    ),
    INTENSIVO(
        title = "Intensivo (5s)",
        intervalMs = 5_000L,
        fastestIntervalMs = 3_000L
    );

    companion object {
        fun fromName(name: String): SmartFrequencyProfile {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: CAMINANDO
        }
    }
}
