package com.example.sleepmonitor.ui.admin

import com.example.sleepmonitor.data.Api
import com.example.sleepmonitor.data.ApiException
import com.example.sleepmonitor.data.mapObjects
import java.net.URI
import java.text.Normalizer
import java.time.LocalDate
import org.json.JSONObject

// Anh xa phan hoi may chu thanh du lieu dung cho danh sach, chi tiet va thong ke quan tri.
internal data class Member(
    val id: String,
    val name: String,
    val created: Long,
    val lastLogin: Long,
    val sessions: Int,
    val locked: Boolean,
)

internal data class Device(
    val id: String,
    val online: Boolean,
    val lastSeen: Long,
    val climate: Boolean,
    val light: Boolean,
    val reader: Boolean,
    val clock: Boolean,
    val synced: Boolean,
)

internal data class DailyCount(val date: LocalDate, val total: Int)

internal data class Event(val at: Long, val kind: String, val name: String)

internal data class Overview(
    val now: Long,
    val members: List<Member>,
    val device: Device?,
    val week: List<DailyCount>,
    val events: List<Event>,
)

internal enum class Action(val label: String, val endpoint: String, val method: String = "POST") {
    CREATE("Tạo tài khoản", ""),
    RENAME("Đổi tên", "", "PUT"),
    RESET("Cấp lại mã", "/reset"),
    SIGN_OUT("Đăng xuất mọi phiên", "/signout"),
    LOCK("Khóa đăng nhập", "/lock"),
    UNLOCK("Mở khóa", "/unlock"),
    REVOKE("Thu hồi tài khoản", "", "DELETE"),
}

internal enum class Group(val label: String) {
    ALL("Tất cả"),
    ACTIVE("Có phiên"),
    LOCKED("Đã khóa"),
    MULTIPLE("Nhiều phiên"),
    UNUSED("Chưa đăng nhập sau 7 ngày");

    fun accepts(member: Member, now: Long = System.currentTimeMillis()) =
        when (this) {
            ALL -> true
            ACTIVE -> member.sessions > 0
            LOCKED -> member.locked
            MULTIPLE -> member.sessions >= 3
            UNUSED ->
                member.sessions == 0 &&
                    member.lastLogin == 0L &&
                    !member.locked &&
                    member.created <= now - 7 * 86400000L
        }
}

internal enum class Order(val label: String) {
    NEWEST("Mới tạo"),
    NAME("Tên A–Z"),
    RECENT("Lần đăng nhập"),
    SESSIONS("Số phiên"),
}

private val marks = Regex("\\p{M}+")

private fun searchKey(text: String) =
    Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD)
        .replace(marks, "")
        .replace('đ', 'd')

internal fun List<Member>.filtered(
    query: String,
    group: Group,
    order: Order,
    now: Long = System.currentTimeMillis(),
): List<Member> {
    val needle = searchKey(query)
    val matches = filter { group.accepts(it, now) && searchKey(it.name).contains(needle) }
    return when (order) {
        Order.NEWEST -> matches.sortedByDescending { it.created }
        Order.NAME -> matches.sortedBy { searchKey(it.name) }
        Order.RECENT -> matches.sortedByDescending { it.lastLogin }
        Order.SESSIONS -> matches.sortedByDescending { it.sessions }
    }
}

internal fun serverAddress(input: String): String {
    val value = input.trim().trimEnd('/')
    val uri = runCatching { URI(value) }.getOrNull()
    require(
        uri != null &&
            !uri.host.isNullOrBlank() &&
            uri.rawUserInfo == null &&
            uri.rawQuery == null &&
            uri.rawFragment == null &&
            uri.rawPath.isNullOrEmpty() &&
            (uri.port == -1 || uri.port in 1..65535)
    ) {
        "Nhập địa chỉ máy chủ, ví dụ http://192.168.1.20:8080"
    }
    val ip = uri.host.split('.').map { it.toIntOrNull() ?: -1 }
    val local =
        ip.size == 4 &&
            ip.all { it in 0..255 } &&
            ip.joinToString(".") == uri.host &&
            (ip[0] == 10 ||
                ip[0] == 127 ||
                ip[0] == 172 && ip[1] in 16..31 ||
                ip[0] == 192 && ip[1] == 168)
    require(uri.scheme == "https" || uri.scheme == "http" && (local || uri.host == "localhost")) {
        "Dùng HTTPS hoặc địa chỉ IP trong mạng nội bộ"
    }
    return value
}

private fun member(item: JSONObject) =
    Member(
        item.getString("id"),
        item.getString("name"),
        item.optLong("created"),
        item.optLong("lastLogin"),
        item.optInt("sessions"),
        item.optBoolean("locked"),
    )

internal fun Api.overview(): Overview {
    val data =
        try {
            JSONObject(request("/admin/overview"))
        } catch (error: ApiException) {
            if (error.status !in listOf(403, 404)) throw error
            // May chu cu van ho tro cac thao tac tai khoan co ban.
            val members =
                JSONObject(request("/admin/members")).getJSONArray("items").mapObjects(::member)
            return Overview(System.currentTimeMillis(), members, null, emptyList(), emptyList())
        }
    val room = data.getJSONObject("device")
    return Overview(
        data.getLong("now"),
        data.getJSONArray("members").mapObjects(::member),
        Device(
            room.getString("id"),
            room.getBoolean("online"),
            room.optLong("lastSeen"),
            room.getBoolean("climate"),
            room.getBoolean("light"),
            room.getBoolean("reader"),
            room.getBoolean("clock"),
            room.getBoolean("synced"),
        ),
        data.getJSONArray("week").mapObjects {
            DailyCount(LocalDate.parse(it.getString("date")), it.getInt("total"))
        },
        data.getJSONArray("events").mapObjects {
            Event(it.getLong("at"), it.getString("kind"), it.getString("name"))
        },
    )
}

internal fun Api.applyChange(action: Action, member: Member?, name: String): JSONObject {
    val path =
        if (action == Action.CREATE) "/admin/members"
        else "/admin/members/" + requireNotNull(member).id
    val body =
        when (action) {
            Action.REVOKE -> null
            Action.CREATE,
            Action.RENAME -> JSONObject().put("name", name.trim())
            else -> JSONObject()
        }
    return JSONObject(request(path + action.endpoint, action.method, body))
}
