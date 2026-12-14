package com.example.sleepmonitor.data

import com.example.sleepmonitor.domain.*
import org.json.JSONObject

/** Chi chuyen lich su tro chuyen khi hai dia chi cung tro den mot may chu. */
class ConnectionRepository(private val local: LocalStore) {
    fun save(old: Connection, connection: Connection) {
        require(connection.url.startsWith("http://") || connection.url.startsWith("https://")) {
            "Địa chỉ phải bắt đầu http:// hoặc https://"
        }
        if (!connection.demo) {
            val api = Api(connection)
            api.request("/settings")
            val nextId = JSONObject(api.request("/identity")).getString("serverId")
            require(nextId.isNotBlank()) { "Máy chủ chưa xác nhận kết nối" }
            val oldIdKey = "server-identity-" + connectionFingerprint(old)
            val oldId =
                local.cache(oldIdKey)
                    ?: if (!old.demo)
                        runCatching {
                                JSONObject(Api(old).request("/identity")).getString("serverId")
                            }
                            .getOrNull()
                    else null
            if (oldId == nextId) local.preserveChatConnection(old, connection)
            local.cache("server-identity-" + connectionFingerprint(connection), nextId)
        }
        local.connection(connection)
    }
}
