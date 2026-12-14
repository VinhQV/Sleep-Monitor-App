package com.example.sleepmonitor.ui.admin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sleepmonitor.ui.theme.*

// Loc hoat dong theo loai. Tong quan dung lai ActivityRow de hien tung dong.
@Composable
internal fun EventPage(events: List<Event>) {
    var filter by remember { mutableIntStateOf(0) }
    val shown = events.filter { filter == 0 || (it.kind == "login") == (filter == 1) }
    PageHeading("Lịch sử hoạt động")
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf("Tất cả", "Đăng nhập", "Quản trị").forEachIndexed { index, title ->
            FilterChip(filter == index, { filter = index }, label = { Text(title) })
        }
    }
    Text(
        "Hiển thị " + shown.size + " trong " + events.size + " hoạt động gần nhất",
        color = Muted,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(vertical = 8.dp),
    )
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        items(shown) { ActivityRow(it) }
    }
}

@Composable
internal fun ActivityRow(event: Event) {
    val (label, icon, tint) =
        when (event.kind) {
            "login" -> Triple("Đăng nhập", Icons.AutoMirrored.Outlined.Login, Teal)
            "create" -> Triple("Tạo tài khoản", Icons.Outlined.PersonAdd, Purple)
            "reset" -> Triple("Cấp lại mã", Icons.Outlined.Key, Amber)
            "rename" -> Triple("Đổi tên", Icons.Outlined.Edit, Purple)
            "lock" -> Triple("Khóa đăng nhập", Icons.Outlined.Lock, Rose)
            "unlock" -> Triple("Mở khóa", Icons.Outlined.LockOpen, Teal)
            "signout" -> Triple("Ngắt mọi phiên", Icons.AutoMirrored.Outlined.Logout, Amber)
            "revoke" -> Triple("Thu hồi tài khoản", Icons.Outlined.PersonRemove, Rose)
            else -> Triple(event.kind, Icons.Outlined.History, Muted)
        }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Symbol(icon, tint)
        Column(Modifier.weight(1f)) {
            Text(
                event.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(label, color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
        Text(timeText(event.at, "HH:mm · dd/MM"), fontSize = 12.sp, color = Muted)
    }
}
