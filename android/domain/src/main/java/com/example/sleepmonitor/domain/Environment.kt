package com.example.sleepmonitor.domain

/** Cam bien do sang tra ve ADC hoac lux. Chi so sanh lux voi nguong lightMax. */
data class SensorSample(
    val id: String,
    val timestamp: Long,
    val temperature: Double?,
    val humidity: Double?,
    val light: Double?,
    val source: String,
    val lightAdc: Double? = null,
    val lightMillivolts: Double? = null,
) {
    val lightReading: Double?
        get() = lightAdc ?: light

    val lightUnit: String
        get() = if (lightAdc != null) "ADC" else "lux"
}

data class SleepEvent(
    val id: String,
    val timestamp: Long,
    val kind: String,
    val value: String,
    val source: String,
)

data class DeviceStatus(
    val online: Boolean = false,
    val lastSeen: Long = 0,
    val lampOnline: Boolean = false,
    val brightness: Int = 0,
    val source: String = "device",
    val timeSynced: Boolean = false,
    val queue: Int = 0,
    val sensorOnly: Boolean = false,
)

data class Environment(
    val current: SensorSample? = null,
    val samples: List<SensorSample> = emptyList(),
    val events: List<SleepEvent> = emptyList(),
    val status: DeviceStatus = DeviceStatus(),
)

fun environmentStatus(
    s: SensorSample?,
    settings: Settings,
    now: Long = System.currentTimeMillis(),
): String {
    if (s == null) return "Chưa có dữ liệu"
    if (now - s.timestamp > 30000) return "Dữ liệu đã cũ"
    if (s.temperature == null || s.humidity == null || s.lightReading == null)
        return "Thiếu số đo cảm biến"
    if (
        s.temperature !in settings.temperatureMin..settings.temperatureMax ||
            s.humidity !in settings.humidityMin..settings.humidityMax
    )
        return "Ngoài ngưỡng đã đặt"
    return if (s.lightAdc != null) "Đang nhận dữ liệu cảm biến"
    else if (s.light!! <= settings.lightMax) "Trong ngưỡng đã đặt" else "Ngoài ngưỡng đã đặt"
}

fun averageMetric(samples: List<SensorSample>, value: (SensorSample) -> Double?): String =
    samples.mapNotNull(value).let {
        if (it.isEmpty()) "—" else String.format(java.util.Locale.US, "%.1f", it.average())
    }
