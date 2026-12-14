package com.example.sleepmonitor.data

import com.example.sleepmonitor.domain.*
import org.json.JSONObject

/** Hai nguon do cung tra ve Environment de giao dien dung chung mot cach hien thi. */
interface IoTRepository {
    fun getCurrentEnvironment(): Environment

    fun getSensorHistory(start: Long, end: Long): Environment
}

class RemoteIoTRepository(private val api: Api, private val local: LocalStore? = null) :
    IoTRepository {
    // Luu dung mau vua nhan de moi lan lam moi chi goi API moi truong mot lan.
    override fun getCurrentEnvironment(): Environment {
        val raw = api.request("/environment")
        val environment = JSONObject(raw).environment()
        local?.cache("env", raw)
        return environment
    }

    override fun getSensorHistory(start: Long, end: Long) =
        JSONObject(api.request("/detail?start=$start&end=$end")).environment()
}

class MockIoTRepository : IoTRepository {
    override fun getCurrentEnvironment(): Environment {
        val now = System.currentTimeMillis()
        val rows = (288 downTo 0).map { demoSample(now - it * 300000L) }
        return Environment(
            rows.last(),
            rows,
            emptyList(),
            DeviceStatus(true, now, true, 20, "demo", true),
        )
    }

    override fun getSensorHistory(start: Long, end: Long) = demoHistory(start, end)
}
