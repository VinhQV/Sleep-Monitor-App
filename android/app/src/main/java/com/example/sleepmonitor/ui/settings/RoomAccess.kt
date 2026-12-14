package com.example.sleepmonitor.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

// Man dang nhap va tuy chon tai khoan cho ban Vinh va Jizy.
@Composable
private fun SecretField(value: String, change: (String) -> Unit, label: String) {
    OutlinedTextField(
        value,
        change,
        Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        keyboardOptions =
            androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Password
            ),
        visualTransformation = PasswordVisualTransformation(),
    )
}

@Composable
fun RoomLogin() {
    val c = LocalContext.current
    val coroutine = rememberCoroutineScope()
    var admin by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(32.dp))
            Text(
                if (admin) "Quản trị tài khoản" else "Đăng nhập",
                style = MaterialTheme.typography.headlineMedium,
            )
            if (!JizyNetwork.requiresSsid)
                Text(
                    "Wi-Fi Vinh · " + JizyNetwork.server,
                    style = MaterialTheme.typography.bodySmall,
                )
            if (!admin)
                OutlinedTextField(
                    name,
                    { name = it },
                    Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Tên tài khoản") },
                )
            SecretField(password, { password = it }, if (admin) "Mã Admin" else "Mã hoặc mật khẩu")
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            Button(
                onClick = {
                    busy = true
                    error = ""
                    coroutine.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                RoomAccount.login(c, name, password, admin)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.localizedMessage ?: "Chưa kết nối được máy chủ"
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && password.isNotEmpty() && (admin || name.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (busy) "Đang đăng nhập…" else "Đăng nhập")
            }
            TextButton(
                {
                    admin = !admin
                    password = ""
                    error = ""
                },
                enabled = !busy,
            ) {
                Text(if (admin) "Đăng nhập khách hàng" else "Đăng nhập Admin")
            }
            if (JizyNetwork.requiresSsid)
                TextButton({
                    c.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + c.packageName),
                        )
                    )
                }) {
                    Text("Quyền vị trí để nhận biết Jizy")
                }
        }
    }
}

@Composable
fun CustomerAccount(connection: Connection) {
    val c = LocalContext.current
    val api = remember(connection) { Api(connection) }
    val scope = rememberCoroutineScope()
    var form by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Text(
        "Tài khoản · " + RoomAccount.prefs(c).getString("name", ""),
        style = MaterialTheme.typography.titleMedium,
    )
    TextButton(
        {
            form = !form
            current = ""
            next = ""
            repeat = ""
            message = ""
        },
        enabled = !busy,
    ) {
        Text(if (form) "Đóng" else "Đổi mật khẩu")
    }
    if (form) {
        SecretField(current, { current = it }, "Mã hoặc mật khẩu hiện tại")
        SecretField(next, { next = it }, "Mật khẩu mới (ít nhất 8 ký tự)")
        SecretField(repeat, { repeat = it }, "Nhập lại mật khẩu mới")
        if (repeat.isNotEmpty() && next != repeat) Text("Hai mật khẩu mới chưa khớp")
        Button(
            {
                busy = true
                message = ""
                scope.launch {
                    try {
                        val data =
                            JSONObject().put("currentPassword", current).put("newPassword", next)
                        withContext(Dispatchers.IO) {
                            api.request("/account/password", "POST", data)
                        }
                        current = ""
                        next = ""
                        repeat = ""
                        form = false
                        message = "Đã đổi mật khẩu"
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        message = e.localizedMessage ?: "Chưa lưu được mật khẩu"
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy && current.isNotEmpty() && next.length in 8..128 && next == repeat,
        ) {
            Text("Lưu mật khẩu mới")
        }
    }
    if (message.isNotEmpty()) Text(message)
    TextButton(
        {
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        api.request("/account/logout", "POST", JSONObject())
                    }
                } catch (e: java.io.IOException) {
                    /* Local sign-out works offline. */
                } catch (e: ApiException) {
                    /* An expired server session is already signed out. */
                } finally {
                    RoomAccount.logout(c)
                    busy = false
                }
            }
        },
        enabled = !busy,
    ) {
        Text("Đăng xuất")
    }
}
