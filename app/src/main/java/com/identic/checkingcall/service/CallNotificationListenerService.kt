package com.identic.checkingcall.service

import android.app.Notification
import android.app.Person
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.identic.checkingcall.data.CallLogDatabase
import com.identic.checkingcall.model.AppSource
import com.identic.checkingcall.model.CallRecord
import com.identic.checkingcall.model.CallType
import java.util.concurrent.ConcurrentHashMap

/**
 * Silent, zero-notification background listener that ONLY inspects notifications
 * from WhatsApp, WhatsApp Business, and Instagram to log BOTH incoming & outgoing
 * calls (plus missed calls), start/end time, and accurate talk duration.
 *
 * - Never records audio.
 * - Never uses AccessibilityService or Screen Overlay (100% Google Pay safe).
 * - Never posts any notification of its own.
 */
class CallNotificationListenerService : NotificationListenerService() {

    private lateinit var db: CallLogDatabase

    /** Maps notification key -> active call session while ringing or ongoing. */
    private val activeByKey = ConcurrentHashMap<String, ActiveCallSession>()

    /** Maps contactKey -> active call session to merge incoming->ongoing key swaps seamlessly. */
    private val activeByContact = ConcurrentHashMap<String, ActiveCallSession>()

    private data class ActiveCallSession(
        val rowId: Long,
        var notifKey: String,
        val contactKey: String,
        val appSource: AppSource,
        var callType: CallType,
        var phase: CallPhase,
        val startTimeMs: Long,
        var talkStartTimeMs: Long? = null,
        var lastUpdatedMs: Long = startTimeMs
    )

    override fun onCreate() {
        super.onCreate()
        db = CallLogDatabase.getInstance(this)
        try {
            db.closeStaleOngoingCalls(System.currentTimeMillis() - 4L * 60L * 60L * 1000L)
        } catch (_: Exception) {
            // Never crash on startup
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        // Pick up any call that was already ringing/ongoing when listener connected
        try {
            activeNotifications?.forEach { sbn ->
                onNotificationPosted(sbn)
            }
        } catch (_: Exception) {
            // Safe ignore
        }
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
        if (CallNotificationParser.resolveAppSource(pkg) == null) return

        try {
            val snapshot = buildSnapshot(sbn) ?: return
            val parsed = CallNotificationParser.parse(snapshot) ?: return
            handleParsedEvent(sbn, parsed)
        } catch (_: Exception) {
            // Guarantee listener never crashes or destabilizes Android / other apps
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val key = sbn.key ?: return
        val session = activeByKey.remove(key) ?: return

        try {
            val now = System.currentTimeMillis()
            // Only finalize if another key didn't already take over this same call session
            if (session.notifKey != key) return

            // Remove contact mapping if it still points to this session
            if (activeByContact[session.contactKey]?.rowId == session.rowId) {
                activeByContact.remove(session.contactKey)
            }

            // If a call was never confirmed as ongoing and ended in < 2 seconds without missed notif,
            // still record accurate end time. If missed arrives right after, it updates cleanly.
            val effectiveStart = session.talkStartTimeMs ?: session.startTimeMs
            if (now >= effectiveStart) {
                db.finalizeCall(session.rowId, now, session.callType)
            } else {
                db.finalizeCall(session.rowId, now, session.callType)
            }
            notifyUiChanged()
        } catch (_: Exception) {
            // Safe cleanup
        }
    }

    private fun buildSnapshot(sbn: StatusBarNotification): NotificationSnapshot? {
        val notification = sbn.notification ?: return null
        val extras = notification.extras ?: return null

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigTitle = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val ticker = notification.tickerText?.toString()?.trim().orEmpty()

        val textLines = try {
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.joinToString(" ") { it?.toString().orEmpty() }
                ?.trim()
                .orEmpty()
        } catch (_: Exception) {
            ""
        }

        val personName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                @Suppress("DEPRECATION")
                val person = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    extras.getParcelable(Notification.EXTRA_CALL_PERSON, Person::class.java)
                } else {
                    extras.getParcelable(Notification.EXTRA_CALL_PERSON)
                }
                person?.name?.toString()?.trim().orEmpty()
            } catch (_: Exception) {
                ""
            }
        } else {
            ""
        }

        val callStyleType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                if (extras.containsKey(Notification.EXTRA_CALL_TYPE)) {
                    extras.getInt(Notification.EXTRA_CALL_TYPE)
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        val template = try {
            extras.getString(Notification.EXTRA_TEMPLATE)
        } catch (_: Exception) {
            null
        }

        val actionTitles = try {
            notification.actions?.mapNotNull { it?.title?.toString()?.trim() }.orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        val isOngoingFlag = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0

        return NotificationSnapshot(
            packageName = sbn.packageName.orEmpty(),
            title = title,
            bigTitle = bigTitle,
            text = text,
            bigText = bigText,
            subText = subText,
            conversationTitle = convTitle,
            tickerText = ticker,
            personName = personName,
            textLines = textLines,
            actionTitles = actionTitles,
            category = notification.category,
            template = template,
            callStyleType = callStyleType,
            hasFullScreenIntent = notification.fullScreenIntent != null,
            isOngoingFlag = isOngoingFlag,
            isGroupSummary = isGroupSummary
        )
    }

    private fun handleParsedEvent(sbn: StatusBarNotification, parsed: ParsedCallEvent) {
        val now = System.currentTimeMillis()
        val notifKey = sbn.key ?: "${parsed.appSource.code}_${sbn.id}"
        val contactKey = CallLogDatabase.normalizeContactKey(
            parsed.appSource,
            parsed.callerName,
            parsed.phoneOrHandle
        )

        // 1. Handle MISSED call
        if (parsed.phase == CallPhase.MISSED) {
            val active = activeByKey.remove(notifKey) ?: activeByContact.remove(contactKey)
            if (active != null) {
                activeByKey.remove(active.notifKey)
                activeByContact.remove(active.contactKey)
                db.finalizeCall(active.rowId, now, CallType.MISSED)
                notifyUiChanged()
                return
            }
            if (!db.hasRecentCall(contactKey, parsed.appSource, CallType.MISSED, now - 60_000L)) {
                val ts = sbn.postTime.takeIf { it > 0L } ?: now
                db.insertCall(
                    CallRecord(
                        contactName = parsed.callerName,
                        contactKey = contactKey,
                        phoneOrHandle = parsed.phoneOrHandle,
                        appSource = parsed.appSource,
                        callType = CallType.MISSED,
                        startTimeMs = ts,
                        endTimeMs = ts,
                        durationSec = 0L,
                        isOngoing = false
                    )
                )
                notifyUiChanged()
            }
            return
        }

        // 2. Check for an existing active session by notification key OR same caller within 25s
        //    (Crucial because WhatsApp/Instagram often swap notif keys when an incoming call is answered!)
        val existingByKey = activeByKey[notifKey]
        val existingByContact = activeByContact[contactKey]?.takeIf {
            now - it.lastUpdatedMs < 25_000L
        }
        val existing = existingByKey ?: existingByContact

        if (existing != null) {
            // Re-bind notification key if WhatsApp/Instagram swapped it during Incoming -> Ongoing transition
            if (existing.notifKey != notifKey) {
                activeByKey.remove(existing.notifKey)
                existing.notifKey = notifKey
                activeByKey[notifKey] = existing
            }
            existing.lastUpdatedMs = now

            // Preserve INCOMING vs OUTGOING when transitioning to ONGOING!
            if (parsed.phase == CallPhase.ONGOING && existing.phase != CallPhase.ONGOING) {
                existing.phase = CallPhase.ONGOING
                existing.talkStartTimeMs = now
            } else if (existing.phase == CallPhase.RINGING_INCOMING && parsed.phase == CallPhase.RINGING_OUTGOING) {
                existing.callType = CallType.OUTGOING
                existing.phase = CallPhase.RINGING_OUTGOING
                db.upgradeCallType(existing.rowId, CallType.OUTGOING)
            } else if (existing.phase == CallPhase.RINGING_OUTGOING && parsed.phase == CallPhase.RINGING_INCOMING) {
                existing.callType = CallType.INCOMING
                existing.phase = CallPhase.RINGING_INCOMING
                db.upgradeCallType(existing.rowId, CallType.INCOMING)
            }
            return
        }

        // 3. Brand new call (Incoming, Outgoing, or already-Ongoing!)
        val notifWhen = sbn.notification?.`when` ?: 0L
        val startMs = if (notifWhen > 0L && notifWhen <= now && now - notifWhen < 3600_000L) {
            notifWhen
        } else {
            sbn.postTime.takeIf { it > 0L } ?: now
        }

        val rowId = db.insertCall(
            CallRecord(
                contactName = parsed.callerName,
                contactKey = contactKey,
                phoneOrHandle = parsed.phoneOrHandle,
                appSource = parsed.appSource,
                callType = parsed.callType,
                startTimeMs = startMs,
                endTimeMs = startMs,
                durationSec = 0L,
                isOngoing = true
            )
        )

        if (rowId > 0L) {
            val session = ActiveCallSession(
                rowId = rowId,
                notifKey = notifKey,
                contactKey = contactKey,
                appSource = parsed.appSource,
                callType = parsed.callType,
                phase = parsed.phase,
                startTimeMs = startMs,
                talkStartTimeMs = if (parsed.phase == CallPhase.ONGOING) startMs else null,
                lastUpdatedMs = now
            )
            activeByKey[notifKey] = session
            activeByContact[contactKey] = session
            notifyUiChanged()
        }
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

        @Volatile
        var isConnected: Boolean = false
            private set
    }
}
