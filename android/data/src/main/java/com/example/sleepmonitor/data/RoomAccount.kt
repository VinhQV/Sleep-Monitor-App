package com.example.sleepmonitor.data

import android.content.Context
import com.example.sleepmonitor.domain.*
import org.json.JSONObject

// Tach tuy chon va du lieu theo tai khoan dang dang nhap tren dien thoai.
object RoomAccount {
    fun prefs(c: Context) = c.getSharedPreferences("room-account", Context.MODE_PRIVATE)

    fun id(c: Context) = prefs(c).getString("id", null)

    fun admin(c: Context) = prefs(c).getString("role", null) == "admin"

    fun connection(c: Context) =
        Connection(JizyNetwork.server, prefs(c).getString("token", "").orEmpty())

    fun scope(c: Context): String {
        if (!JizyNetwork.enabled || admin(c)) return ""
        return "-" + (id(c) ?: "signed-out")
    }

    fun upgrade(c: Context) {
        if (id(c) != null && !admin(c) && prefs(c).getInt("authVersion", 0) < 2) logout(c)
    }

    fun login(c: Context, name: String, password: String, asAdmin: Boolean) {
        val result =
            if (asAdmin) {
                JSONObject(Api(Connection(JizyNetwork.server, password)).request("/account")).also {
                    require(it.getString("role") == "admin") { "Mã Admin chưa đúng" }
                }
            } else {
                val body = JSONObject().put("username", name.trim()).put("password", password)
                JSONObject(
                    Api(Connection(JizyNetwork.server, "")).request("/auth/login", "POST", body)
                )
            }
        val role = result.getString("role")
        val token = if (asAdmin) password else result.getString("token")
        prefs(c)
            .edit()
            .putString("role", role)
            .putString("name", result.getString("name"))
            .putInt("authVersion", 2)
            .putString("token", token)
            .putString("id", result.getString("id"))
            .commit()
    }

    fun logout(c: Context) {
        prefs(c).edit().remove("id").remove("role").remove("name").remove("token").commit()
    }
}
