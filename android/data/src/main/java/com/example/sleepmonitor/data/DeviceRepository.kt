package com.example.sleepmonitor.data

import com.example.sleepmonitor.domain.*
import kotlinx.coroutines.delay
import org.json.JSONObject

data class EnvironmentDetail(val environment: Environment, val offline: Boolean = false)

enum class LampResult {
    APPLIED,
    FAILED,
    TIMEOUT,
}

/** Cac thao tac voi thiet bi deu chay tren luong IO do ViewModel chon. */
class DeviceRepository(private val local: LocalStore, private val connection: Connection) {
    private val api = Api(connection)
    private val sensors: IoTRepository =
        if (connection.demo) MockIoTRepository() else RemoteIoTRepository(api, local)

    fun refresh(previous: Settings): Pair<Environment, Settings> {
        val environment = sensors.getCurrentEnvironment()
        if (connection.demo) return environment to previous
        val settings = JSONObject(api.request("/settings")).settings()
        local.cache("settings", settings.json().toString())
        return environment to settings
    }

    fun saveSettings(settings: Settings) {
        require(
            settings.temperatureMin < settings.temperatureMax &&
                settings.humidityMin < settings.humidityMax &&
                settings.humidityMin >= 0 &&
                settings.humidityMax <= 100 &&
                settings.lightMax >= 0
        ) {
            "Ngưỡng môi trường không hợp lệ"
        }
        if (!connection.demo) api.request("/settings", "PUT", settings.json())
        local.cache("settings", settings.json().toString())
    }

    fun detail(session: SleepSession): EnvironmentDetail {
        val end = session.end ?: System.currentTimeMillis()
        if (connection.demo) return EnvironmentDetail(sensors.getSensorHistory(session.start, end))
        val key = "detail-${connection.demo}-${session.id}"
        return try {
            val raw = api.request("/detail?start=${session.start}&end=$end")
            val environment = JSONObject(raw).environment()
            local.cache(key, raw)
            EnvironmentDetail(environment)
        } catch (e: Exception) {
            val cached = local.cache(key)?.let { JSONObject(it).environment() }
            EnvironmentDetail(cached ?: Environment(), offline = true)
        }
    }

    fun enableRfid(enabled: Boolean): Boolean {
        val body = JSONObject().put("enabled", enabled)
        return JSONObject(api.request("/rfid", "PUT", body)).getBoolean("enabled")
    }

    fun setBrightness(brightness: Int): String {
        val body = JSONObject().put("brightness", brightness)
        return JSONObject(api.request("/commands", "POST", body)).getString("id")
    }

    // May chu nhan lenh truoc. Chi khi den xac nhan thi giao dien moi bao thanh cong.
    suspend fun awaitLamp(id: String): LampResult {
        repeat(17) {
            delay(1_000)
            when (JSONObject(api.request("/commands/$id")).getString("state")) {
                "applied" -> return LampResult.APPLIED
                "failed",
                "expired" -> return LampResult.FAILED
            }
        }
        return LampResult.TIMEOUT
    }
}
