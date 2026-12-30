package com.identic.checkingcall.model

enum class AppSource(val code: String, val displayName: String) {
    WHATSAPP("WHATSAPP", "WhatsApp"),
    INSTAGRAM("INSTAGRAM", "Instagram");

    companion object {
        fun fromCode(code: String): AppSource =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: WHATSAPP
    }
}

enum class CallType(val code: String, val displayName: String) {
    INCOMING("INCOMING", "Incoming"),
    OUTGOING("OUTGOING", "Outgoing"),
    MISSED("MISSED", "Missed");

    companion object {
        fun fromCode(code: String): CallType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: INCOMING
    }
}

enum class DateRangePreset {
    TODAY,
    LAST_7_DAYS,
    LAST_30_DAYS,
    ALL_TIME,
    CUSTOM
}

enum class ViewTab {
    RANKING,
    DATE_WISE,
    ALL_CALLS
}

/**
 * Immutable call log record stored permanently on-device (no delete option inside the app).
 */
data class CallRecord(
    val id: Long = 0L,
    val contactName: String,
    val contactKey: String,
    val phoneOrHandle: String,
    val appSource: AppSource,
    val callType: CallType,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationSec: Long,
    val isOngoing: Boolean = false
)

/**
 * Aggregated ranking row for a single contact across WhatsApp / Instagram.
 */
data class ContactScaleItem(
    val rank: Int,
    val contactKey: String,
    val contactName: String,
    val phoneOrHandle: String,
    val totalDurationSec: Long,
    val totalCalls: Int,
    val incomingCalls: Int,
    val outgoingCalls: Int,
    val missedCalls: Int,
    val hasWhatsApp: Boolean,
    val hasInstagram: Boolean,
    val lastCallTimeMs: Long,
    val barPercent: Int // 0..100 proportional to the top caller
)

/**
 * Aggregated daily row for the Date-wise Green Scale breakdown.
 */
data class DateScaleItem(
    val dayStartMs: Long,
    val dateLabel: String,
    val subLabel: String,
    val totalDurationSec: Long,
    val totalCalls: Int,
    val whatsappDurationSec: Long,
    val instagramDurationSec: Long,
    val barPercent: Int // 0..100 proportional to the highest-talk day
)
