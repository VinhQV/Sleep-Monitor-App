package com.example.sleepmonitor.ui.admin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sleepmonitor.data.Api
import com.example.sleepmonitor.data.ApiException
import com.example.sleepmonitor.domain.Connection
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

// Moi thao tac tren thanh vien deu cap nhat trang thai hien thi cua trang quan tri.
internal data class NewCode(val name: String, val code: String)

internal class AdminViewModel : ViewModel() {
    private var api: Api? = null
    var server by mutableStateOf<String?>(null)
        private set

    var overview by mutableStateOf<Overview?>(null)
        private set

    var busy by mutableStateOf(false)
        private set

    var stale by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    var notice by mutableStateOf<String?>(null)
    var issued by mutableStateOf<NewCode?>(null)

    private fun execute(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                block()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                if (e is ApiException && e.status == 401) clear()
                error =
                    when (e) {
                        is IOException ->
                            if (
                                e.message?.contains(
                                    com.example.sleepmonitor.data.JizyNetwork.wifiName
                                ) == true
                            )
                                e.message
                            else "Chưa kết nối được máy chủ. Kiểm tra Wi-Fi, địa chỉ và cổng."
                        is ApiException,
                        is IllegalArgumentException -> e.message ?: "Kiểm tra thông tin đã nhập"
                        else -> "Máy chủ trả về dữ liệu không hợp lệ"
                    }
            } finally {
                busy = false
            }
        }
    }

    fun login(address: String, code: String) = execute {
        val url = serverAddress(address)
        val client = Api(Connection(url, code.trim()))
        val data =
            withContext(Dispatchers.IO) {
                val account = JSONObject(client.request("/account"))
                require(account.getString("role") == "admin") { "Cần mã quản trị của máy chủ" }
                client.overview()
            }
        api = client
        overview = data
        server = url
    }

    fun useRoom(connection: Connection) {
        api = Api(connection)
        server = connection.url
    }

    private suspend fun load(client: Api) {
        try {
            overview = withContext(Dispatchers.IO) { client.overview() }
            stale = false
        } catch (e: Exception) {
            stale = true
            throw e
        }
    }

    fun refresh() {
        val client = api ?: return
        execute { load(client) }
    }

    fun change(action: Action, member: Member?, name: String) {
        val client = api ?: return
        execute {
            val result = withContext(Dispatchers.IO) { client.applyChange(action, member, name) }
            val displayName = result.optString("name", member?.name.orEmpty())
            if (result.has("code")) {
                // Giu ket qua chi hien mot lan cho den khi nguoi dung dong, ke ca khi tai lai loi.
                issued = NewCode(displayName, result.getString("code"))
            } else {
                notice =
                    when (action) {
                        Action.RENAME -> "Đã đổi tên thành $displayName"
                        Action.SIGN_OUT -> "Đã đăng xuất mọi phiên của $displayName"
                        Action.LOCK -> "Đã khóa đăng nhập cho $displayName"
                        Action.UNLOCK -> "Đã mở khóa cho $displayName"
                        Action.REVOKE -> "Đã thu hồi tài khoản $displayName"
                        else -> null
                    }
            }
            load(client)
        }
    }

    fun clear() {
        api = null
        server = null
        overview = null
        notice = null
        error = null
        issued = null
        stale = false
    }
}
