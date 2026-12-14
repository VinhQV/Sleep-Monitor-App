package com.example.sleepmonitor.data

import com.example.sleepmonitor.domain.*
import java.time.ZonedDateTime

fun seedDemo(local: LocalStore) {
    // Chi don ghi chu mau ban dau. Ton trong noi dung nguoi dung da sua.
    if (local.cache("sampleCopyV21") == null) {
        local
            .sessions(true)
            .filter {
                it.id in (0..6).map { i -> "demo-$i" } &&
                    it.notes == "Dữ liệu mẫu để khám phá ứng dụng"
            }
            .forEach { local.put(true, it.copy(notes = "")) }
        local.cache("sampleCopyV21", "true")
    }
    if (local.cache("demoMonthSeeded") != null) return
    val db = local.writableDatabase
    db.beginTransaction()
    try {
        // Giu cac phien da sua hoac danh dau xoa khi nang cap.
        val existing = local.sessions(true)
        val occupied = existing.filter { it.end != null }.map { it.date }.toSet()
        val existingIds = existing.map { it.id }.toSet()
        for (night in demoMonth(ZonedDateTime.now())) {
            if (night.id !in existingIds && night.date !in occupied) local.put(true, night)
        }
        local.cache("demoMonthSeeded", "true")
        db.setTransactionSuccessful()
    } finally {
        db.endTransaction()
    }
}
