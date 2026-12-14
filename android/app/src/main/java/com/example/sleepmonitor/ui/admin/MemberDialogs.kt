package com.example.sleepmonitor.ui.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.sleepmonitor.ui.theme.*

// Hoi xac nhan truoc khi thay doi tai khoan va hien ket qua tao ma cho quan tri vien.
@Composable
internal fun ChangeDialog(
    action: Action,
    member: Member?,
    enabled: Boolean,
    dismiss: () -> Unit,
    confirm: (String) -> Unit,
) {
    var name by rememberSaveable(action, member?.id) { mutableStateOf(member?.name.orEmpty()) }
    val edit = action == Action.CREATE || action == Action.RENAME
    val explanation =
        when (action) {
            Action.CREATE -> "Mã đăng nhập sẽ hiện một lần sau khi tạo."
            Action.RENAME -> "Khách dùng tên mới khi đăng nhập lần sau."
            Action.RESET -> "Mã mới sẽ thay mật khẩu hiện tại và ngắt mọi phiên đăng nhập."
            Action.SIGN_OUT ->
                "Khách sẽ cần đăng nhập lại trên mọi thiết bị bằng mật khẩu hiện tại."
            Action.LOCK -> "Ngắt mọi phiên và chặn đăng nhập cho đến khi bạn mở khóa."
            Action.UNLOCK -> "Khách có thể đăng nhập lại bằng mã hoặc mật khẩu hiện tại."
            Action.REVOKE ->
                "Khách sẽ mất quyền truy cập vĩnh viễn. Tạo lại cùng tên sẽ tạo một nhật ký mới."
        }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(action.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                member?.let { Text(it.name, style = MaterialTheme.typography.titleMedium) }
                Text(explanation)
                if (edit)
                    OutlinedTextField(
                        name,
                        { name = it.take(60) },
                        Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Tên tài khoản") },
                    )
            }
        },
        dismissButton = { TextButton(dismiss) { Text("Hủy") } },
        confirmButton = {
            TextButton(
                { confirm(name.trim()) },
                enabled = enabled && (!edit || name.isNotBlank() && name.trim() != member?.name),
            ) {
                Text(
                    if (action == Action.CREATE) "Tạo và cấp mã" else action.label,
                    color = if (action == Action.REVOKE) Rose else Color.Unspecified,
                )
            }
        },
    )
}

@Composable
internal fun IssuedDialog(credential: NewCode, close: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("Mã đăng nhập mới") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(credential.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    credential.code,
                    fontFamily = FontFamily.Monospace,
                    color = Teal,
                    fontSize = 15.sp,
                )
                Text("Hãy lưu mã trước khi đóng. Bạn chỉ có thể cấp mã mới sau bước này.")
            }
        },
        dismissButton = {
            TextButton({
                val clip = ClipData.newPlainText("Mã đăng nhập", credential.code)
                clip.description.extras =
                    PersistableBundle().apply {
                        putBoolean("android.content.extra.IS_SENSITIVE", true)
                    }
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                copied = true
            }) {
                Text(if (copied) "Đã sao chép" else "Sao chép mã")
            }
        },
        confirmButton = { TextButton(close) { Text("Đã lưu mã") } },
    )
}
