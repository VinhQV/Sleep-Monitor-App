package com.example.sleepmonitor.domain

/** Mot lan doc the. Khi mat tin hieu tam thoi, giu phien cu de tranh phat lai nhac. */
data class CardReading(val message: String, val sessionId: String?)

fun cardReading(present: Boolean?, id: String?, previous: String?): CardReading {
    val message =
        when {
            present == null -> "Chờ tín hiệu RC522 từ XIAO"
            !present -> "Sẵn sàng · Đặt thẻ để bắt đầu"
            id != null -> "Đang ghi ngủ · Nhấc thẻ để thức dậy"
            else -> "Đã nhận thẻ · Nhấc thẻ rồi đặt lại để bắt đầu phiên mới"
        }
    return CardReading(message, if (present == null) previous else id)
}
