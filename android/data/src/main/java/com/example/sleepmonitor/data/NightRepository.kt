package com.example.sleepmonitor.data

import com.example.sleepmonitor.domain.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject

// Tai so do theo nhom phien. Dung lai ket qua da luu khi mang gian doan.
data class NightData(val rooms: Map<String, NightRoom> = emptyMap(), val offline: Boolean = false)

private fun JSONObject.room() =
    NightRoom(
        optInt("samples"),
        nullableNumber("temperature"),
        nullableNumber("humidity"),
        nullableNumber("lightAdc"),
        nullableNumber("lightMillivolts"),
        nullableNumber("light"),
    )

class NightRepository(private val local: LocalStore, private val connection: Connection) {
    suspend fun fetch(sessions: List<SleepSession>): NightData {
        if (connection.demo) return NightData(demoRooms(sessions))
        val id = connectionFingerprint(connection)
        fun key(row: SleepSession) = "night-$id-${row.start}-${row.end}"
        val rooms = mutableMapOf<String, NightRoom>()
        val pending = mutableListOf<SleepSession>()
        val now = System.currentTimeMillis()
        for (row in sessions) {
            val stored = local.cache(key(row))?.let { JSONObject(it) }
            if (stored != null) rooms[row.id] = stored.room()
            val ttl = if (now - row.end!! < 3600000L) 60000L else 86400000L
            if (stored == null || now - stored.optLong("saved") !in 0..ttl) pending.add(row)
        }
        for (batch in pending.chunked(48)) {
            currentCoroutineContext().ensureActive()
            val windows = JSONArray()
            batch.forEach { windows.put(JSONObject().put("start", it.start).put("end", it.end)) }
            try {
                val body = JSONObject().put("windows", windows)
                val result =
                    JSONObject(Api(connection).request("/night-metrics", "POST", body))
                        .getJSONArray("items")
                check(result.length() == batch.size)
                batch.forEachIndexed { index, row ->
                    val item = result.getJSONObject(index).put("saved", now)
                    rooms[row.id] = item.room()
                    local.cache(key(row), item.toString())
                }
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                return NightData(rooms, true)
            }
        }
        return NightData(rooms)
    }
}
