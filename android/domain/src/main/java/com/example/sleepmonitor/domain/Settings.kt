package com.example.sleepmonitor.domain

/** Gio bao thuc tinh bang phut tu nua dem. Do lech mui gio cung tinh theo phut. */
data class Settings(
    val temperatureMin: Double = 18.0,
    val temperatureMax: Double = 27.0,
    val humidityMin: Double = 40.0,
    val humidityMax: Double = 70.0,
    val lightMax: Double = 150.0,
    val alarmEnabled: Boolean = false,
    val alarmMinute: Int = 390,
    val fadeMinutes: Int = 15,
    val autoLight: Boolean = true,
    val manualBrightness: Int = 30,
    val timezoneOffset: Int = 420,
)

data class Connection(
    val url: String = "http://10.0.2.2:8080",
    val key: String = "sleep-local-demo",
    val demo: Boolean = false,
)
