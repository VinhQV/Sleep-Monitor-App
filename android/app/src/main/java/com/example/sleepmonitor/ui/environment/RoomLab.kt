package com.example.sleepmonitor.ui.environment

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.components.*
import com.example.sleepmonitor.ui.theme.*
import com.example.sleepmonitor.viewmodel.AppState
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.*

// Cho phep doi chieu phong hien tai, cac dem da luu va du lieu mo phong.
@Composable
fun RoomLab(settings: Settings = Settings(), cloud: Connection? = null) {
    var scene by rememberSaveable { mutableStateOf(RoomScene.HOT) }
    var sessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(15000)
            now = System.currentTimeMillis()
        }
    }
    val time = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
    val nights = remember(time.toLocalDate(), time.hour, time.minute) { demoMonth(time) }
    val report = remember(nights) { NightReport(nights, demoRooms(nights), 480) }
    val selected = nights.find { it.id == sessionId }
    val index = nights.indexOf(selected)
    val env =
        remember(scene, selected, if (selected == null) now else 0L) {
            if (selected == null) simulateRoom(now, scene)
            else MockIoTRepository().getSensorHistory(selected.start, selected.end!!)
        }
    val target =
        if (selected == null) listOfNotNull(env.current).nightRoom()
        else report.rooms.getValue(selected.id)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            StatusPill("Mô phỏng · 30 đêm", Purple)
            Spacer(Modifier.weight(1f))
            TextButton({ sessionId = if (selected == null) nights.last().id else null }) {
                Icon(
                    if (selected == null) Icons.Outlined.CalendarMonth else Icons.Outlined.Tune,
                    null,
                    Modifier.size(17.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(if (selected == null) "Chọn đêm" else "Thử tình huống")
            }
        }
        if (selected != null) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton({ sessionId = nights[index - 1].id }, enabled = index > 0) {
                    Icon(Icons.Outlined.ChevronLeft, "Đêm trước")
                }
                Box {
                    TextButton({ picking = true }) {
                        Text(
                            dateText(selected.end!!),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                        )
                        Icon(Icons.Outlined.ArrowDropDown, null)
                    }
                    DropdownMenu(
                        picking,
                        { picking = false },
                        modifier = Modifier.heightIn(max = 320.dp),
                    ) {
                        nights.asReversed().forEach { row ->
                            DropdownMenuItem(
                                text = { Text(dateText(row.end!!) + "  ·  " + row.quality + "/5") },
                                onClick = {
                                    sessionId = row.id
                                    picking = false
                                },
                            )
                        }
                    }
                }
                IconButton(
                    { sessionId = nights[index + 1].id },
                    enabled = index < nights.lastIndex,
                ) {
                    Icon(Icons.Outlined.ChevronRight, "Đêm sau")
                }
            }
            SmallLabel(
                "Trung bình " +
                    env.samples.size +
                    " mẫu · " +
                    clockText(selected.start) +
                    " – " +
                    clockText(selected.end!!) +
                    " · " +
                    selected.quality +
                    "/5 · " +
                    selected.wakeCountText()
            )
        } else {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                RoomScene.entries.forEach { choice ->
                    FilterChip(
                        scene == choice,
                        { scene = choice },
                        label = { Text(choice.label, fontSize = 12.sp) },
                        shape = RoundedCornerShape(16.dp),
                        colors =
                            FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Purple.copy(alpha = .17f),
                                selectedLabelColor = Purple,
                            ),
                    )
                }
            }
        }
    }
    key(scene, selected?.id) {
        RoomTiles(
            target.temperature,
            target.humidity,
            target.adc ?: target.lux,
            if (target.adc != null) "ADC" else "lux",
        )
        RoomCoach(report, target, env, settings, selected, cloud, true)
        RoomChart(env, selected != null)
    }
}

@Composable
internal fun RoomTiles(temperature: Double?, humidity: Double?, light: Double?, unit: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        SensorTile(
            "Nhiệt độ",
            temperature,
            "°C",
            Icons.Outlined.Thermostat,
            Amber,
            Modifier.weight(1f),
        )
        SensorTile("Độ ẩm", humidity, "%", Icons.Outlined.WaterDrop, Teal, Modifier.weight(1f))
        SensorTile("Ánh sáng", light, unit, Icons.Outlined.LightMode, Purple, Modifier.weight(1f))
    }
}

@Composable
internal fun RoomChart(env: Environment, historical: Boolean) {
    var metric by rememberSaveable { mutableIntStateOf(0) }
    val adc = env.samples.any { it.lightAdc != null }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(if (historical) "Diễn biến trong đêm" else "Nhịp thay đổi trong 24 giờ")
        LiquidSegmentedControl(listOf("Nhiệt độ", "Độ ẩm", "Ánh sáng"), metric, { metric = it })
    }
    val read: (SensorSample) -> Double? =
        when (metric) {
            0 -> SensorSample::temperature
            1 -> SensorSample::humidity
            else -> if (adc) SensorSample::lightAdc else SensorSample::light
        }
    val label =
        listOf("Nhiệt độ · °C", "Độ ẩm · %", if (adc) "Ánh sáng · ADC" else "Ánh sáng · lux")[
            metric]
    key(metric, adc) { LineChart(env.samples, read, label) }
}

@Composable
internal fun CurrentRoomCoach(state: AppState) {
    val sample = state.environment.current ?: return
    val simulated = state.connection.demo || sample.source in setOf("demo", "simulator")
    val report =
        remember(state.sessions, state.nights, state.goal, simulated, state.connection.demo) {
            val rows = if (simulated && !state.connection.demo) emptyList() else state.sessions
            val today = java.time.LocalDate.now()
            NightReport(
                SleepWindow(today.minusDays(29), today).filter(rows),
                state.nights.rooms,
                state.goal,
            )
        }
    if (System.currentTimeMillis() - sample.timestamp !in 0L..30000L) {
        SmallLabel("Sleep AI đang chờ mẫu mới để phân tích phòng.")
        return
    }
    RoomCoach(
        report,
        listOf(sample).nightRoom(),
        state.environment,
        state.settings,
        null,
        state.connection.takeIf { state.aiPersonalization },
        simulated,
    )
}

@Composable
private fun RoomCoach(
    report: NightReport,
    target: NightRoom,
    env: Environment,
    settings: Settings,
    selected: SleepSession?,
    cloud: Connection?,
    simulated: Boolean,
) {
    val samples =
        remember(env) {
            if (selected != null) env.samples
            else
                env.samples.filter {
                    val current = env.current
                    current != null &&
                        it.source == current.source &&
                        current.timestamp - it.timestamp in 0L..7200000L
                }
        }
    val advice =
        remember(samples, target, settings) {
            roomAdvice(target, samples, settings, selected != null)
        }
    val matches =
        remember(report, target, selected) { report.similarNights(target, selected?.date) }
    val baseline = remember(report, selected) { report.roomBaseline(selected?.date) }
    val pattern = remember(report) { report.roomPattern() }
    var detailed by rememberSaveable { mutableStateOf(false) }
    Panel(color = Lavender) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(Icons.Outlined.AutoAwesome, null, tint = Purple, modifier = Modifier.size(21.dp))
            SectionTitle("Sleep AI")
            Spacer(Modifier.weight(1f))
            SmallLabel(if (simulated) "Mẫu · Trên máy" else "Trên máy")
        }
        Text(
            advice.title,
            color = if (advice.priority) Amber else Teal,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
        )
        Text(advice.action, color = Ink)
        SmallLabel(
            advice.evidence +
                if (selected == null && samples.size >= 3 && advice.priority)
                    " Các mẫu được lấy trong 2 giờ qua."
                else ""
        )
        if (matches != null)
            Text(matches.description(), style = MaterialTheme.typography.bodyMedium, color = Ink)
        if (baseline != null) {
            HorizontalDivider(color = Border)
            SmallLabel("Trung vị của " + baseline.nights + " đêm được chấm 4–5 sao")
            Text(
                baseline.temperature.display() +
                    " °C   ·   " +
                    baseline.humidity.display() +
                    "% độ ẩm",
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                color = Teal,
            )
        }
        TextButton({ detailed = !detailed }, contentPadding = PaddingValues(horizontal = 0.dp)) {
            Text(if (detailed) "Thu gọn" else "Vì sao có gợi ý này?")
            Icon(if (detailed) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
        }
        if (detailed) {
            HorizontalDivider(color = Border)
            pattern?.let { Text(it, color = Ink) }
            SmallLabel(
                if (matches != null)
                    "Sleep AI chọn tối đa 5 đêm có nhiệt độ và độ ẩm giống nhất. Kết quả chỉ phản ánh xu hướng trong nhật ký."
                else "Cần ít nhất 3 đêm đã chấm điểm có nhiệt độ và độ ẩm tương tự để so sánh."
            )
            if (baseline != null)
                SmallLabel(
                    "Mốc tham khảo lấy giá trị ở giữa sau khi sắp xếp các đêm theo từng chỉ số. Mỗi ngày chỉ tính giấc dài nhất từ 3 giờ trở lên."
                )
            if (target.adc != null)
                SmallLabel(
                    "Ánh sáng đang ở đơn vị ADC. Để so sánh với ngưỡng lux cần hiệu chuẩn cảm biến."
                )
            val t =
                settings.temperatureMin.display() + "–" + settings.temperatureMax.display() + " °C"
            val h = settings.humidityMin.display() + "–" + settings.humidityMax.display() + "%"
            SmallLabel(
                "Ngưỡng phòng · $t · $h" +
                    if (target.lux != null) " · " + settings.lightMax.display() + " lux" else ""
            )
        }
        if (cloud != null) {
            key(cloud, settings, report, advice.title) {
                ExtendedAnalysis(cloud, env, report, matches, selected, settings, simulated)
            }
        }
    }
}

@Composable
private fun ExtendedAnalysis(
    connection: Connection,
    env: Environment,
    report: NightReport,
    matches: SimilarNights?,
    selected: SleepSession?,
    settings: Settings,
    simulated: Boolean,
) {
    var pending by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf("") }
    var at by remember { mutableLongStateOf(0L) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (answer.isNotEmpty()) {
        SmallLabel("Phân tích qua máy chủ · " + clockText(at))
        Text(answer)
    }
    if (failed)
        SmallLabel("Chưa nhận được phản hồi từ máy chủ AI. Phân tích trên máy vẫn hoạt động.")
    if (pending) LinearProgressIndicator(Modifier.fillMaxWidth())
    OutlinedButton(
        onClick = {
            pending = true
            failed = false
            scope.launch {
                try {
                    val response =
                        withContext(Dispatchers.IO) {
                            askAboutRoom(
                                connection,
                                env,
                                report,
                                matches,
                                selected,
                                settings,
                                simulated,
                            )
                        }
                    answer = response
                    at = env.current?.timestamp ?: System.currentTimeMillis()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    failed = true
                } finally {
                    pending = false
                }
            }
        },
        enabled = !pending,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (failed) "Thử lại với AI máy chủ" else "Phân tích sâu với AI máy chủ")
    }
}
