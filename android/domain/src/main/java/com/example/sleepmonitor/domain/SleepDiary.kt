package com.example.sleepmonitor.domain

import java.util.UUID

/**
 * Quy tac ghi ngu dung chung cho giao dien va bai test. ViewModel chiu trach nhiem xep hang thao
 * tac. Repository quyet dinh noi luu.
 */
class SleepDiary(
    private val repository: SleepRepository,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private fun active() =
        repository.getSleepSessions().firstOrNull { !it.deleted && it.end == null }

    fun start(): String {
        check(active() == null) { "Đã có phiên đang ngủ" }
        val session = SleepSession(UUID.randomUUID().toString(), now())
        repository.saveSleepSession(session)
        return session.id
    }

    /** Tra ve id de mo dung hop danh gia, ke ca khi hai lan bam chi cach nhau vai mili giay. */
    fun wake(): String? {
        val session = active() ?: return null
        val end = maxOf(now(), session.start + 1_000L)
        repository.saveSleepSession(session.copy(end = end))
        return session.id
    }

    fun rate(id: String, quality: Int, notes: String, interrupted: Boolean, awakenings: Int?) {
        val session = repository.getSleepSessions().first { it.id == id }
        repository.saveSleepSession(
            session.copy(
                quality = quality,
                notes = notes.take(MAX_NOTE_LENGTH),
                interrupted = interrupted,
                awakenings = awakenings,
            )
        )
    }

    fun saveManual(
        id: String?,
        start: Long,
        end: Long,
        quality: Int,
        notes: String,
        interrupted: Boolean,
        awakenings: Int?,
    ): String {
        require(end > start && end - start <= MAX_DURATION_MS && end <= now() + 60_000L) {
            "Kiểm tra ngày/giờ: phiên phải dài hơn 0, không quá 48 giờ và không ở tương lai"
        }
        // Giu id va version khi sua de may chu nhan ra phien cu luc dong bo.
        val old = repository.getSleepSessions().find { it.id == id }
        val session =
            SleepSession(
                id = old?.id ?: UUID.randomUUID().toString(),
                start = start,
                end = end,
                quality = quality,
                notes = notes.take(MAX_NOTE_LENGTH),
                interrupted = interrupted,
                version = old?.version ?: 0,
                awakenings = awakenings,
            )
        repository.saveSleepSession(session)
        return session.id
    }

    fun delete(id: String) {
        // Danh dau xoa de lan dong bo ke tiep chuyen duoc thay doi len may chu.
        val session = repository.getSleepSessions().first { it.id == id }
        repository.saveSleepSession(session.copy(deleted = true))
    }

    private companion object {
        const val MAX_NOTE_LENGTH = 2_000
        const val MAX_DURATION_MS = 48L * 60 * 60 * 1_000
    }
}
