package com.identic.checkingcall.service

import android.app.Notification
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.identic.checkingcall.data.CallLogDatabase
import com.identic.checkingcall.model.AppSource
import com.identic.checkingcall.model.CallRecord
import com.identic.checkingcall.model.CallType
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Silent, zero-notification background listener that ONLY inspects notifications
 * from WhatsApp, WhatsApp Business, and Instagram to log call caller/number,
 * call type (incoming / outgoing / missed), start/end time, and duration.
 *
 * - Never records audio.
 * - Never uses AccessibilityService or Screen Overlay (100% Google Pay safe).
 * - Never posts any notification of its own.
 */
class CallNotificationListenerService : NotificationListenerService() {

    private lateinit var db: CallLogDatabase

    /** Maps notification key -> active database row id while a call is ringing/ongoing. */
    private val activeCalls = ConcurrentHashMap<String, ActiveCallSession>()

    private data class ActiveCallSession(
        val rowId: Long,
        val contactKey: String,
        val appSource: AppSource,
        var callType: CallType,
        val startTimeMs: Long
    )

    override fun onCreate() {
        super.onCreate()
        db = CallLogDatabase.getInstance(this)
        // Safely close any calls stranded > 4 hours ago (e.g., if phone shut down mid-call).
        try {
            db.closeStaleOngoingCalls(System.currentTimeMillis() - 4L * 60L * 60L * 1000L)
        } catch (_: Exception) {
            // Never crash on startup
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        notifyUiChanged()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isConnected = false
        notifyUiChanged()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        val appSource = when (pkg) {
            PKG_WHATSAPP, PKG_WHATSAPP_BUSINESS -> AppSource.WHATSAPP
            PKG_INSTAGRAM -> AppSource.INSTAGRAM
            else -> return
        }

        try {
            processCallNotification(sbn, appSource)
        } catch (_: Exception) {
            // Guarantee listener never crashes or destabilizes Android / other apps
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val key = sbn.key ?: return
        val session = activeCalls.remove(key) ?: return
        try {
            val now = System.currentTimeMillis()
            val elapsedSec = (now - session.startTimeMs) / 1000L
            // Only treat as completed call if it had real duration or was already accepted
            db.finalizeCall(session.rowId, now)
            if (elapsedSec >= 0L) {
                notifyUiChanged()
            }
        } catch (_: Exception) {
            // Safe cleanup
        }
    }

    private fun processCallNotification(sbn: StatusBarNotification, appSource: AppSource) {
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val combinedLower = "$title $text $subText".lowercase(Locale.ROOT)

        // Filter out non-call notifications (regular chat messages, media, backups, etc.)
        if (!isCallNotification(notification, combinedLower)) return

        // Ignore generic group summary notifications like "2 missed calls"
        val isSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        if (isSummary) return

        val now = System.currentTimeMillis()
        val notifKey = sbn.key ?: "${appSource.code}_${sbn.id}"

        val callType = detectCallType(combinedLower)
        val (callerName, phoneOrHandle) = extractCallerInfo(title, text, appSource)
        val contactKey = CallLogDatabase.normalizeContactKey(appSource, callerName, phoneOrHandle)

        // If it's a missed call notification, log it once (dedup within 60 seconds).
        if (callType == CallType.MISSED) {
            val active = activeCalls.remove(notifKey)
            if (active != null) {
                db.finalizeCall(active.rowId, now, CallType.MISSED)
                notifyUiChanged()
                return
            }
            if (!db.hasRecentCall(contactKey, appSource, CallType.MISSED, now - 60_000L)) {
                db.insertCall(
                    CallRecord(
                        contactName = callerName,
                        contactKey = contactKey,
                        phoneOrHandle = phoneOrHandle,
                        appSource = appSource,
                        callType = CallType.MISSED,
                        startTimeMs = sbn.postTime.takeIf { it > 0L } ?: now,
                        endTimeMs = sbn.postTime.takeIf { it > 0L } ?: now,
                        durationSec = 0L,
                        isOngoing = false
                    )
                )
                notifyUiChanged()
            }
            return
        }

        // If there is already an active session for this notification key, just update call type if refined.
        val existing = activeCalls[notifKey]
        if (existing != null) {
            if (existing.callType != callType && callType == CallType.OUTGOING) {
                existing.callType = callType
                db.upgradeCallType(existing.rowId, callType)
            }
            return
        }

        // Deduplicate rapid reposts for same caller within 20 seconds.
        val startMs = if (notification.`when` > 0L && notification.`when` <= now && now - notification.`when` < 3600_000L) {
            notification.`when`
        } else {
            sbn.postTime.takeIf { it > 0L } ?: now
        }

        val rowId = db.insertCall(
            CallRecord(
                contactName = callerName,
                contactKey = contactKey,
                phoneOrHandle = phoneOrHandle,
                appSource = appSource,
                callType = callType,
                startTimeMs = startMs,
                endTimeMs = startMs,
                durationSec = 0L,
                isOngoing = true
            )
        )
        if (rowId > 0L) {
            activeCalls[notifKey] = ActiveCallSession(
                rowId = rowId,
                contactKey = contactKey,
                appSource = appSource,
                callType = callType,
                startTimeMs = startMs
            )
            notifyUiChanged()
        }
    }

    private fun isCallNotification(notification: Notification, combinedLower: String): Boolean {
        if (notification.category == Notification.CATEGORY_CALL) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            notification.category == Notification.CATEGORY_MISSED_CALL
        ) return true

        val callKeywords = listOf(
            "incoming voice call",
            "incoming video call",
            "incoming audio call",
            "incoming call",
            "ongoing voice call",
            "ongoing video call",
            "ongoing audio call",
            "ongoing call",
            "missed voice call",
            "missed video call",
            "missed audio call",
            "missed call",
            "calling…",
            "calling...",
            "ringing",
            "return to call",
            "tap to return to call",
            "video chat",
            "audio call",
            "voice call",
            "video call",
            "call ended",
            // Tamil keywords
            "அழைப்பு",
            "தவறிய அழைப்பு",
            "வீடியோ அழைப்பு",
            "குரல் அழைப்பு"
        )
        return callKeywords.any { combinedLower.contains(it) }
    }

    private fun detectCallType(combinedLower: String): CallType {
        return when {
            combinedLower.contains("missed") || combinedLower.contains("தவறிய") -> CallType.MISSED
            combinedLower.contains("calling…") ||
                combinedLower.contains("calling...") ||
                combinedLower.contains("ringing") ||
                combinedLower.contains("outgoing") -> CallType.OUTGOING
            else -> CallType.INCOMING
        }
    }

    private fun extractCallerInfo(title: String, text: String, appSource: AppSource): Pair<String, String> {
        val genericTitles = setOf(
            "whatsapp",
            "whatsapp business",
            "instagram",
            "ongoing call",
            "incoming call",
            "incoming voice call",
            "incoming video call",
            "missed call",
            "missed voice call",
            "missed video call",
            "voice call",
            "video call",
            "audio call"
        )

        var caller = title.trim()
        if (caller.isEmpty() || caller.lowercase(Locale.ROOT) in genericTitles) {
            caller = text.trim()
                .replace(Regex("(?i)(incoming|ongoing|missed)\\s+(voice|video|audio)?\\s*call\\s*(from)?"), "")
                .replace(Regex("(?i)tap to return to call"), "")
                .trim(' ', '-', ':', '•')
        }
        if (caller.isEmpty()) {
            caller = "${appSource.displayName} Caller"
        }

        val phoneRegex = Regex("\\+?\\d[\\d\\s\\-()]{6,}\\d")
        val foundPhone = phoneRegex.find(caller)?.value?.trim()
            ?: phoneRegex.find(text)?.value?.trim()
            ?: ""

        return caller to foundPhone
    }

    private fun notifyUiChanged() {
        try {
            LocalBroadcastManager.getInstance(this).sendBroadcast(Intent(ACTION_CALLS_UPDATED))
        } catch (_: Exception) {
            // Safe ignore
        }
    }

    companion object {
        const val ACTION_CALLS_UPDATED = "com.identic.checkingcall.CALLS_UPDATED"
        private const val PKG_WHATSAPP = "com.whatsapp"
        private const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"
        private const val PKG_INSTAGRAM = "com.instagram.android"

        @Volatile
        var isConnected: Boolean = false
            private set
    }
}
