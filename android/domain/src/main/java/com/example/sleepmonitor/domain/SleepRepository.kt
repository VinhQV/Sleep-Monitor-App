package com.example.sleepmonitor.domain

/** Hop dong luu phien. Khi test co the dung bo nho thay cho SQLite. */
interface SleepRepository {
    fun getSleepSessions(): List<SleepSession>

    fun saveSleepSession(s: SleepSession)

    fun synchronize()
}
