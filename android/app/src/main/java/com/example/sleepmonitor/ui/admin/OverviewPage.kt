package com.example.sleepmonitor.ui.admin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sleepmonitor.ui.theme.*
import java.time.format.DateTimeFormatter

// Tong hop thong ke tai khoan, tinh trang phong va ba su kien gan nhat.
@Composable
internal fun OverviewPage(
    data: Overview,
    stale: Boolean,
    accounts: (Group) -> Unit,
    device: () -> Unit,
    history: () -> Unit,
) {
    val hardware = data.device
    val multiple = data.members.count { Group.MULTIPLE.accepts(it) }
    val pending = data.members.count { Group.UNUSED.accepts(it, data.now) }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        if (data.week.isNotEmpty()) item { LoginChart(data.week) }
        item {
            Surface(shape = RoundedCornerShape(22.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val groups =
                        if (hardware == null) listOf(Group.ALL)
                        else listOf(Group.ALL, Group.ACTIVE, Group.LOCKED)
                    groups.forEachIndexed { index, group ->
                        val (label, icon, color) =
                            when (group) {
                                Group.ACTIVE -> Triple("Có phiên", Icons.Outlined.Devices, Teal)
                                Group.LOCKED -> Triple("Đã khóa", Icons.Outlined.Lock, Amber)
                                else -> Triple("Tài khoản", Icons.Outlined.Group, Purple)
                            }
                        if (index > 0) VerticalDivider(Modifier.height(38.dp), color = Border)
                        Column(
                            Modifier.weight(1f)
                                .clickable { accounts(group) }
                                .padding(vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(icon, null, Modifier.size(19.dp), color)
                                Text(
                                    data.members.count { group.accepts(it, data.now) }.toString(),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(label, color = Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        if (hardware != null) {
            item {
                val checks = hardware.checks()
                val failed = checks.count { !it.ok }
                val title =
                    when {
                        stale -> "Mất kết nối máy chủ"
                        !hardware.online -> "Thiết bị ngoại tuyến"
                        failed > 0 -> "$failed mục cần kiểm tra"
                        else -> "Thiết bị hoạt động tốt"
                    }
                val description =
                    when {
                        stale -> "Lần cập nhật cuối " + timeText(data.now)
                        !hardware.online ->
                            hardware.id +
                                " · " +
                                if (hardware.lastSeen == 0L) "Chưa gửi tín hiệu"
                                else timeText(hardware.lastSeen, "HH:mm dd/MM")
                        failed > 0 -> checks.filter { !it.ok }.joinToString(", ") { it.label }
                        else -> hardware.id + " · Đã đồng bộ báo thức"
                    }
                Shortcut(
                    title,
                    description,
                    Icons.Outlined.Router,
                    if (stale || !hardware.online || failed > 0) Amber else Teal,
                    device,
                )
            }
            if (multiple > 0)
                item {
                    Shortcut(
                        "$multiple tài khoản có nhiều phiên",
                        "Từ 3 phiên đăng nhập còn hiệu lực",
                        Icons.Outlined.Devices,
                        Purple,
                    ) {
                        accounts(Group.MULTIPLE)
                    }
                }
            if (pending > 0)
                item {
                    Shortcut(
                        "$pending tài khoản cần kiểm tra",
                        "Đã tạo ít nhất 7 ngày, chưa ghi nhận đăng nhập",
                        Icons.Outlined.PersonOutline,
                        Purple,
                    ) {
                        accounts(Group.UNUSED)
                    }
                }
            item { PageHeading("Hoạt động gần đây") { TextButton(history) { Text("Xem tất cả") } } }
            items(data.events.take(3)) { ActivityRow(it) }
        }
        if (data.members.isEmpty())
            item {
                OutlinedButton({ accounts(Group.ALL) }, Modifier.fillMaxWidth()) {
                    Text("Tới trang tạo tài khoản")
                }
            }
    }
}

@Composable
private fun LoginChart(week: List<DailyCount>) {
    var focus by remember(week.last().date) { mutableIntStateOf(-1) }
    val selected = week.getOrNull(focus)
    val highest = week.maxOf { it.total }.coerceAtLeast(1)
    val cyan = Color(0xFF8BF1E4)
    val mist = Color(0xFFE0DEFF)
    val dayFormat = DateTimeFormatter.ofPattern("dd/MM")
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF33326D), Color(0xFF514298), Color(0xFF6951B4))
                )
            )
    ) {
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width * .88f, -size.height * .16f)
            for (radius in listOf(.73f, .55f, .37f)) {
                drawCircle(Color.White.copy(alpha = .045f), size.height * radius, center)
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Lượt đăng nhập",
                        color = mist,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        (selected?.total ?: week.sumOf { it.total }).toString(),
                        color = Color.White,
                        fontSize = 32.sp,
                        lineHeight = 37.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Outlined.DateRange,
                        null,
                        tint = mist,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        selected?.date?.format(dayFormat) ?: "7 ngày qua",
                        color = Color.White,
                        fontSize = 13.sp,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                week.forEachIndexed { index, item ->
                    val highlighted = index == (if (focus >= 0) focus else week.lastIndex)
                    val label = item.date.format(dayFormat)
                    val color = if (highlighted) cyan else mist
                    Column(
                        Modifier.weight(1f)
                            .semantics {
                                contentDescription =
                                    item.date.format(dayFormat) + ", " + item.total + " lượt"
                            }
                            .clickable { focus = if (focus == index) -1 else index },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(Modifier.height(66.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(
                                Modifier.width(19.dp)
                                    .height((3 + 58f * item.total / highest).dp)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(color, color.copy(alpha = .52f))
                                        ),
                                        CircleShape,
                                    )
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(label, color = color, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
