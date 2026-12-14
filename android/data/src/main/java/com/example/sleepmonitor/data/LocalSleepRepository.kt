package com.example.sleepmonitor.data

import com.example.sleepmonitor.domain.*
import org.json.*

/** Day phien da sua len truoc, sau do moi lay danh sach tu may chu. */
class LocalSleepRepository(private val local: LocalStore, private val connection: Connection) :
    SleepRepository {
    override fun getSleepSessions() = local.sessions(connection.demo)

    override fun saveSleepSession(s: SleepSession) =
        local.put(connection.demo, s.copy(dirty = !connection.demo))

    override fun synchronize() {
        if (connection.demo) return
        val api = Api(connection)
        for (session in getSleepSessions().filter { it.dirty }) {
            val result = api.request("/sessions/${session.id}", "PUT", session.json())
            local.put(false, JSONObject(result).session())
        }
        val sessions = JSONArray(api.request("/sessions")).mapObjects { it.session() }
        for (session in sessions) {
            local.put(false, session)
        }
    }

    // Doc va phan tich xong toan bo phan hoi truoc khi thay du lieu tren may.
    fun reloadServer() {
        check(!connection.demo) { "Chỉ áp dụng chế độ thiết bị thật" }
        val sessions = JSONArray(Api(connection).request("/sessions")).mapObjects { it.session() }
        val db = local.writableDatabase
        db.beginTransaction()
        try {
            local.resetLive()
            sessions.forEach { local.put(false, it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
