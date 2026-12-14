package com.example.sleepmonitor.viewmodel

import com.example.sleepmonitor.data.NightData
import com.example.sleepmonitor.domain.*

/** Anh chup du lieu tai mot thoi diem. Compose ve lai khi ViewModel phat trang thai moi. */
data class AppState(
    val sessions: List<SleepSession> = emptyList(),
    val environment: Environment = Environment(),
    val settings: Settings = Settings(),
    val connection: Connection = Connection(demo = true),
    val notice: String = "",
    val syncing: Boolean = false,
    val ratingId: String? = null,
    val motionEnabled: Boolean = true,
    val detail: Environment = Environment(),
    val detailId: String? = null,
    val serverReachable: Boolean = false,
    val command: String = "",
    val savedId: String? = null,
    val now: Long = System.currentTimeMillis(),
    val appearanceMode: AppearanceMode = AppearanceMode.AUTOMATIC,
    val aiPersonalization: Boolean = true,
    val nights: NightData = NightData(),
    val goal: Int = 480,
    val rfidSaving: Boolean = false,
)
