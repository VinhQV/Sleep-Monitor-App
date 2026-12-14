package com.example.sleepmonitor.ui.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.sleepmonitor.ui.environment.RoomLab
import com.example.sleepmonitor.ui.theme.*

// Danh sach kiem tra duoc dung cho ca trang tong quan va trang thiet bi.
internal data class Check(
    val label: String,
    val ok: Boolean,
    val hint: String,
    val icon: ImageVector,
)

internal fun Device.checks() =
    listOf(
        Check(
            "Nhiệt độ và độ ẩm",
            climate,
            "Kiểm tra nguồn 3V3, GND và chân OUT của DHT11 nối D4.",
            Icons.Outlined.Thermostat,
        ),
        Check("Ánh sáng", light, "Kiểm tra dây tín hiệu AO ở D0.", Icons.Outlined.LightMode),
        Check(
            "Đầu đọc RC522",
            reader,
            "Kiểm tra nguồn 3,3 V, chân chọn D1 và SPI ở D8, D9, D10.",
            Icons.Outlined.Contactless,
        ),
        Check(
            "Đồng hồ",
            clock,
            "Kiểm tra Internet để thiết bị đồng bộ giờ.",
            Icons.Outlined.Schedule,
        ),
        Check(
            "Lịch báo thức",
            synced,
            "Chờ thiết bị xác nhận giờ và phiên bản lịch mới nhất.",
            Icons.Outlined.Alarm,
        ),
    )

@Composable
internal fun DevicePage(device: Device?, server: String, stale: Boolean) {
    var preview by rememberSaveable { mutableStateOf(false) }
    BackHandler(preview) { preview = false }
    if (preview) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TextButton({ preview = false }) {
                Icon(Icons.Outlined.ChevronLeft, null)
                Text("Thiết bị phòng ngủ")
            }
            RoomLab()
        }
        return
    }
    val live = !stale && device?.online == true
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        item { PageHeading("Thiết bị phòng ngủ") }
        item {
            Shortcut(
                "Sleep AI · Phòng mẫu",
                "Xem mô phỏng 30 đêm và thử 4 tình huống",
                Icons.Outlined.AutoAwesome,
                Purple,
            ) {
                preview = true
            }
        }
        if (device == null) return@LazyColumn
        item {
            Surface(shape = RoundedCornerShape(20.dp)) {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Symbol(
                            if (live) Icons.Outlined.Wifi else Icons.Outlined.WifiOff,
                            if (live) Teal else Amber,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(device.id, style = MaterialTheme.typography.titleMedium)
                            Text(
                                when {
                                    stale -> "Chưa thể xác minh"
                                    live -> "Đang trực tuyến"
                                    else -> "Ngoại tuyến"
                                },
                                color = if (live) Teal else Amber,
                            )
                        }
                    }
                    Text(server, color = Muted, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Tín hiệu cuối · " + timeText(device.lastSeen, "HH:mm:ss dd/MM"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (!live)
                        Text(
                            if (stale) "Kết nối lại máy chủ để cập nhật tình trạng thiết bị."
                            else
                                "Kiểm tra nguồn XIAO, Wi-Fi 2,4 GHz và địa chỉ máy chủ đã lưu trên bo.",
                            color = Amber,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                }
            }
        }
        items(device.checks()) { check ->
            Surface(shape = RoundedCornerShape(18.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tint = if (!live) Muted else if (check.ok) Teal else Amber
                    Symbol(check.icon, tint)
                    Column(Modifier.weight(1f)) {
                        Text(check.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            when {
                                !live -> "Chờ kết nối"
                                check.ok -> "Đã nhận tín hiệu"
                                else -> check.hint
                            },
                            color = tint,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (live && check.ok) Icon(Icons.Outlined.CheckCircle, null, tint = Teal)
                }
            }
        }
    }
}
