package com.example.sleepmonitor.viewmodel

import android.app.Application
import androidx.lifecycle.*
import com.example.sleepmonitor.alarm.Alarms
import com.example.sleepmonitor.audio.MusicService
import com.example.sleepmonitor.audio.RfidService
import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.reminders.SleepReminders
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import org.json.JSONObject

/**
 * Nhan su kien tu Compose, dieu phoi cong viec nen va cap nhat AppState. Bat dau doc tu
 * startSleep(), sau do mo SleepDiary va LocalSleepRepository.
 */
class SleepViewModel(application: Application) : AndroidViewModel(application) {
    private val local = LocalStore(application)
    private val mutex = Mutex()
    private var lastSyncError: String? = null
    private val _state =
        MutableStateFlow(
            AppState(
                connection = local.connection(),
                motionEnabled = local.cache("motion") != "false",
                appearanceMode = AppearanceMode.fromStored(local.cache("appearance")),
                aiPersonalization = local.cache("ai-personalization") != "false",
            )
        )
    val state: StateFlow<AppState> = _state.asStateFlow()

    private fun repo() = LocalSleepRepository(local, _state.value.connection)

    // Lay ket noi hien tai khi bat dau thao tac, vi nguoi dung co the chuyen demo / thiet bi.
    private fun diary() = SleepDiary(repo())

    private fun devices() = DeviceRepository(local, state.value.connection)

    init {
        seedDemo(local)
        RfidService.restore(application, _state.value.connection)
        _state.update { it.copy(goal = local.cache("sleep-goal")?.toIntOrNull() ?: 480) }
        observeCard()
        observeNights()
        loadCachedData()
        startPolling()
    }

    private fun observeCard() {
        viewModelScope.launch {
            var last: String? = null
            RfidService.status
                .map { it.sessionId }
                .distinctUntilChanged()
                .collect { id ->
                    val previous = last
                    last = id
                    if (previous != null || id != null) refreshCardSession(previous)
                }
        }
    }

    // Khi doi ket noi, huy luot tai cu va chi hien ket qua cua may chu dang chon.
    private fun observeNights() {
        viewModelScope.launch {
            state
                .map { Triple(it.connection, completed(it.sessions), it.serverReachable) }
                .distinctUntilChanged()
                .collectLatest { (connection, rows, _) ->
                    val recent = rows.filter { it.date >= java.time.LocalDate.now().minusDays(29) }
                    val data =
                        withContext(Dispatchers.IO) {
                            NightRepository(local, connection).fetch(recent)
                        }
                    _state.update {
                        if (it.connection == connection) it.copy(nights = data) else it
                    }
                }
        }
    }

    private fun loadCachedData() {
        _state.update {
            it.copy(
                sessions = repo().getSleepSessions(),
                settings =
                    local.cache("settings")?.let { s ->
                        runCatching { JSONObject(s).settings() }.getOrNull()
                    } ?: Settings(),
                environment =
                    if (_state.value.connection.demo) Environment()
                    else
                        local.cache("env")?.let { s ->
                            runCatching { JSONObject(s).environment() }.getOrNull()
                        } ?: Environment(),
            )
        }
    }

    private fun startPolling() {
        viewModelScope.launch {
            while (isActive) {
                Alarms.sync(getApplication())
                refresh()
                delay(5000)
            }
        }
    }

    // Dung chung khoa voi refresh de tranh mot lan dong bo ghi de phien vua sua.
    private fun work(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            mutex.withLock {
                try {
                    block()
                    SleepReminders.schedule(getApplication())
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    _state.update {
                        it.copy(notice = e.message ?: "Có lỗi xảy ra", syncing = false)
                    }
                }
            }
        }
    }

    private suspend fun refresh() {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                _state.update { it.copy(syncing = true, now = System.currentTimeMillis()) }
                try {
                    repo().synchronize()
                    val (env, settings) = devices().refresh(state.value.settings)
                    lastSyncError = null
                    _state.update {
                        it.copy(
                            sessions = repo().getSleepSessions(),
                            environment = env,
                            settings = settings,
                            serverReachable = true,
                            syncing = false,
                        )
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    // Chi hien moi loi mot lan de thong bao khong che nut phat nhac sau moi 5 giay.
                    val message = if (e is ApiException) e.message ?: "Lỗi đồng bộ" else null
                    val newNotice = message?.takeIf { it != lastSyncError }
                    if (message != null) lastSyncError = message
                    _state.update {
                        it.copy(
                            sessions = repo().getSleepSessions(),
                            serverReachable = false,
                            syncing = false,
                            environment =
                                it.environment.copy(
                                    status = it.environment.status.copy(online = false)
                                ),
                            notice = newNotice ?: it.notice,
                        )
                    }
                }
            }
        }
    }

    suspend fun measurements(rows: List<SleepSession>, connection: Connection) =
        withContext(Dispatchers.IO) { NightRepository(local, connection).fetch(rows) }

    fun setGoal(minutes: Int) {
        local.cache("sleep-goal", minutes.toString())
        _state.update { it.copy(goal = minutes) }
    }

    fun consumeSaved() {
        _state.update { it.copy(savedId = null) }
    }

    fun motion(enabled: Boolean) {
        local.cache("motion", enabled.toString())
        _state.update { it.copy(motionEnabled = enabled) }
    }

    fun appearance(mode: AppearanceMode) {
        local.cache("appearance", mode.name)
        _state.update { it.copy(appearanceMode = mode) }
    }

    fun personalizeAi(enabled: Boolean) {
        local.cache("ai-personalization", enabled.toString())
        _state.update { it.copy(aiPersonalization = enabled) }
    }

    fun openRating(id: String) {
        if (_state.value.sessions.any { it.id == id && it.end != null && !it.deleted })
            _state.update { it.copy(ratingId = id) }
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = "") }
    }

    private fun refreshCardSession(previous: String?) = work {
        if (_state.value.connection.demo) return@work
        repo().synchronize()
        val sessions = repo().getSleepSessions()
        val ended =
            sessions.firstOrNull {
                it.id == previous && it.end != null && !it.deleted && it.quality == 0
            }
        _state.update { it.copy(sessions = sessions, ratingId = it.ratingId ?: ended?.id) }
    }

    fun configureRfid(enabled: Boolean) {
        if (_state.value.rfidSaving) return
        _state.update { it.copy(rfidSaving = true) }
        work {
            try {
                val server = _state.value.connection
                require(!server.demo) { "Chọn kết nối thiết bị thật để dùng thẻ." }
                if (enabled) repo().synchronize()
                val confirmed = devices().enableRfid(enabled)
                withContext(Dispatchers.Main) {
                    RfidService.configure(getApplication(), server, confirmed)
                }
            } catch (e: ApiException) {
                if (e.status == 404) error("Cần cập nhật máy chủ để dùng RC522.")
                throw e
            } catch (e: java.io.IOException) {
                error("Chưa kết nối được máy chủ. Hãy kiểm tra mạng và thử lại.")
            } finally {
                _state.update { it.copy(rfidSaving = false) }
            }
        }
    }

    fun startSleep() = work {
        // Phat sau khi luu phien thanh cong, khong doi lan dong bo tiep theo.
        val id = diary().start()
        withContext(Dispatchers.Main) { MusicService.playForSleep(getApplication(), id) }
        val sessions = repo().getSleepSessions()
        _state.update { it.copy(sessions = sessions, notice = "") }
    }

    fun wakeUp() = work {
        val id = diary().wake() ?: return@work
        withContext(Dispatchers.Main) { MusicService.stopForSleep(id) }
        val sessions = repo().getSleepSessions()
        _state.update { it.copy(sessions = sessions, ratingId = id) }
    }

    fun closeRating() {
        _state.update { it.copy(ratingId = null) }
    }

    fun rate(
        id: String,
        quality: Int,
        notes: String,
        interrupted: Boolean,
        awakenings: Int? = null,
    ) = work {
        diary().rate(id, quality, notes, interrupted, awakenings)
        val sessions = repo().getSleepSessions()
        _state.update { it.copy(sessions = sessions, ratingId = null, notice = "Đã lưu đánh giá") }
    }

    fun saveManual(
        id: String?,
        start: Long,
        end: Long,
        quality: Int,
        notes: String,
        interrupted: Boolean,
        awakenings: Int? = null,
    ) = work {
        val saved = diary().saveManual(id, start, end, quality, notes, interrupted, awakenings)
        val sessions = repo().getSleepSessions()
        _state.update { it.copy(sessions = sessions, notice = "Đã lưu phiên ngủ", savedId = saved) }
    }

    fun deleteSession(id: String) = work {
        diary().delete(id)
        val sessions = repo().getSleepSessions()
        _state.update { it.copy(sessions = sessions, notice = "Đã xóa phiên ngủ") }
    }

    fun connect(connection: Connection) = work {
        ConnectionRepository(local).save(state.value.connection, connection)
        withContext(Dispatchers.Main) { RfidService.restore(getApplication(), connection) }
        lastSyncError = null
        _state.update {
            it.copy(
                connection = connection,
                nights = NightData(),
                environment = Environment(),
                detail = Environment(),
                notice = "Đã lưu kết nối",
                serverReachable = false,
            )
        }
        _state.update { it.copy(sessions = repo().getSleepSessions()) }
    }

    fun saveSettings(settings: Settings) = work {
        devices().saveSettings(settings)
        _state.update { it.copy(settings = settings, notice = "Đã lưu cấu hình") }
    }

    fun detail(id: String) = work {
        _state.update { it.copy(detail = Environment(), detailId = id) }
        val session = repo().getSleepSessions().first { it.id == id }
        val result = devices().detail(session)
        _state.update {
            it.copy(
                detail = result.environment,
                notice =
                    if (result.offline) "Không kết nối máy chủ; đang xem dữ liệu đã lưu nếu có"
                    else it.notice,
            )
        }
    }

    fun lamp(brightness: Int) = work {
        if (state.value.connection.demo) {
            _state.update { it.copy(command = "Độ sáng đã chọn: $brightness%") }
            return@work
        }
        val device = devices()
        val id = device.setBrightness(brightness)
        _state.update { it.copy(command = "Đang chờ đèn xác nhận…") }
        val message =
            when (device.awaitLamp(id)) {
                LampResult.APPLIED -> "Đèn đã xác nhận $brightness%"
                LampResult.FAILED -> "Đèn chưa thực hiện lệnh. Kiểm tra kết nối ESP-NOW."
                LampResult.TIMEOUT -> "Hết thời gian chờ đèn"
            }
        _state.update { it.copy(command = message) }
    }

    fun reloadServer() = work {
        val repository = repo()
        repository.reloadServer()
        val sessions = repository.getSleepSessions()
        _state.update { it.copy(sessions = sessions, notice = "Đã tải lại bản máy chủ") }
    }
}
