package com.identic.checkingcall.service

import com.identic.checkingcall.model.AppSource
import com.identic.checkingcall.model.CallType
import java.util.Locale

/**
 * Pure, testable snapshot extracted from an Android StatusBarNotification.
 * Kept free of Android framework classes so every WhatsApp & Instagram
 * incoming/outgoing/missed call scenario can be unit-tested cleanly on JVM.
 */
data class NotificationSnapshot(
    val packageName: String,
    val title: String = "",
    val bigTitle: String = "",
    val text: String = "",
    val bigText: String = "",
    val subText: String = "",
    val infoText: String = "",
    val summaryText: String = "",
    val conversationTitle: String = "",
    val tickerText: String = "",
    val personName: String = "",
    val peopleNames: List<String> = emptyList(),
    val textLines: String = "",
    val actionTitles: List<String> = emptyList(),
    val category: String? = null,
    val template: String? = null,
    val callStyleType: Int? = null, // 1=INCOMING, 2=ONGOING, 3=SCREENING (from Notification.EXTRA_CALL_TYPE)
    val hasFullScreenIntent: Boolean = false,
    val hasAnswerIntent: Boolean = false,
    val hasDeclineIntent: Boolean = false,
    val hasHangUpIntent: Boolean = false,
    val isOngoingFlag: Boolean = false,
    val isGroupSummary: Boolean = false
)

enum class CallPhase {
    RINGING_INCOMING,
    RINGING_OUTGOING,
    ONGOING,
    MISSED
}

data class ParsedCallEvent(
    val appSource: AppSource,
    val callType: CallType,
    val phase: CallPhase,
    val callerName: String,
    val phoneOrHandle: String
)

object CallNotificationParser {

    const val PKG_WHATSAPP = "com.whatsapp"
    const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    const val PKG_INSTAGRAM = "com.instagram.android"

    // Standard Android constants (kept numeric/string here so unit tests run without android.jar)
    const val CATEGORY_CALL = "call"
    const val CATEGORY_MISSED_CALL = "missed_call"
    const val TEMPLATE_CALL_STYLE = "android.app.Notification\$CallStyle"
    const val CALL_STYLE_INCOMING = 1
    const val CALL_STYLE_ONGOING = 2
    const val CALL_STYLE_SCREENING = 3

    private val callKeywords = listOf(
        // Incoming
        "incoming voice call",
        "incoming video call",
        "incoming audio call",
        "incoming video chat",
        "incoming audio chat",
        "incoming call",
        "is calling you",
        "is calling",
        "is video calling",
        "is audio calling",
        "started a video chat",
        "started an audio call",
        "started a voice call",
        "started a call",
        "invited you to a video chat",
        "invited you to a call",
        "invited you to join",
        "video chat invite",
        "wants to video chat",
        "join video chat",
        "join call",
        "call from",
        "video call from",
        "voice call from",
        "audio call from",
        // Ongoing
        "ongoing voice call",
        "ongoing video call",
        "ongoing audio call",
        "ongoing call",
        "return to call",
        "tap to return to call",
        "active call",
        "call in progress",
        // Outgoing
        "calling…",
        "calling...",
        "ringing",
        "outgoing call",
        "outgoing voice call",
        "outgoing video call",
        "connecting call",
        "dialing",
        // Missed
        "missed voice call",
        "missed video call",
        "missed audio call",
        "missed video chat",
        "missed audio chat",
        "missed call",
        // General call markers
        "voice call",
        "video call",
        "audio call",
        "video chat",
        "audio chat",
        "whatsapp call",
        "whatsapp voice",
        "whatsapp video",
        "whatsapp audio",
        "instagram call",
        "instagram video",
        "instagram audio",
        "call ended",
        // Tamil keywords
        "உள்வரும் அழைப்பு",
        "தவறிய அழைப்பு",
        "வீடியோ அழைப்பு",
        "குரல் அழைப்பு",
        "நடைபெறும் அழைப்பு",
        "அழைப்பு",
        "அழைக்கிறது",
        "அழைக்கிறார்"
    )

    private val incomingKeywords = listOf(
        "incoming",
        "is calling you",
        "is calling",
        "is video calling",
        "is audio calling",
        "started a video chat",
        "started an audio call",
        "started a voice call",
        "started a call",
        "invited you to a video chat",
        "invited you to a call",
        "invited you to join",
        "video chat invite",
        "wants to video chat",
        "join video chat",
        "join call",
        "call from",
        "video call from",
        "voice call from",
        "audio call from",
        "உள்வரும்",
        "அழைக்கிறது",
        "அழைக்கிறார்"
    )

    private val outgoingKeywords = listOf(
        "calling…",
        "calling...",
        "outgoing",
        "connecting call",
        "dialing"
    )

    private val standaloneCallingRegex = Regex("^calling[.…!]*$", RegexOption.IGNORE_CASE)

    private val ongoingKeywords = listOf(
        "ongoing",
        "return to call",
        "tap to return to call",
        "active call",
        "call in progress",
        "நடைபெறும் அழைப்பு"
    )

    private val missedKeywords = listOf(
        "missed",
        "தவறிய"
    )

    private val answerActionKeywords = listOf(
        "answer",
        "accept",
        "pick up",
        "join",
        "பதிலளி",
        "ஏற்கவும்",
        "ஏற்றுக்கொள்"
    )

    private val declineActionKeywords = listOf(
        "decline",
        "reject",
        "dismiss",
        "நிராகரி"
    )

    private val genericTitles = setOf(
        "whatsapp",
        "whatsapp business",
        "instagram",
        "ongoing call",
        "ongoing voice call",
        "ongoing video call",
        "ongoing audio call",
        "incoming call",
        "incoming voice call",
        "incoming video call",
        "incoming audio call",
        "incoming video chat",
        "incoming audio chat",
        "missed call",
        "missed voice call",
        "missed video call",
        "missed audio call",
        "missed video chat",
        "missed audio chat",
        "voice call",
        "video call",
        "audio call",
        "video chat",
        "audio chat",
        "call",
        "tap to return to call",
        "unknown"
    )

    fun resolveAppSource(packageName: String): AppSource? = when (packageName) {
        PKG_WHATSAPP, PKG_WHATSAPP_BUSINESS -> AppSource.WHATSAPP
        PKG_INSTAGRAM -> AppSource.INSTAGRAM
        else -> null
    }

    fun isGenericCallerName(name: String, appSource: AppSource): Boolean {
        val lower = name.trim().lowercase(Locale.ROOT)
        return lower.isEmpty() ||
            lower in genericTitles ||
            lower == "${appSource.displayName.lowercase(Locale.ROOT)} caller"
    }

    fun parse(snapshot: NotificationSnapshot): ParsedCallEvent? {
        val appSource = resolveAppSource(snapshot.packageName) ?: return null

        val allText = buildList {
            add(snapshot.personName)
            addAll(snapshot.peopleNames)
            add(snapshot.title)
            add(snapshot.bigTitle)
            add(snapshot.conversationTitle)
            add(snapshot.text)
            add(snapshot.bigText)
            add(snapshot.subText)
            add(snapshot.infoText)
            add(snapshot.summaryText)
            add(snapshot.tickerText)
            add(snapshot.textLines)
        }.filter { it.isNotBlank() }.joinToString(" ")

        val combinedLower = allText.lowercase(Locale.ROOT)
        val actionsLower = snapshot.actionTitles.map { it.trim().lowercase(Locale.ROOT) }

        val hasAnswerAction = snapshot.hasAnswerIntent ||
            actionsLower.any { a -> answerActionKeywords.any { a.contains(it) } }
        val hasDeclineAction = snapshot.hasDeclineIntent ||
            actionsLower.any { a -> declineActionKeywords.any { a.contains(it) } }
        val isCallStyle = snapshot.template == TEMPLATE_CALL_STYLE ||
            snapshot.callStyleType != null ||
            snapshot.hasAnswerIntent ||
            snapshot.hasDeclineIntent ||
            snapshot.hasHangUpIntent
        val isCallCategory = snapshot.category == CATEGORY_CALL || snapshot.category == CATEGORY_MISSED_CALL

        val isStandaloneCalling = standaloneCallingRegex.matches(snapshot.text.trim()) ||
            standaloneCallingRegex.matches(snapshot.bigText.trim())

        val isCall = isCallCategory ||
            isCallStyle ||
            snapshot.hasFullScreenIntent ||
            (hasAnswerAction && hasDeclineAction) ||
            isStandaloneCalling ||
            callKeywords.any { combinedLower.contains(it) }

        if (!isCall) return null

        // Skip generic missed-call bundle summaries unless it's clearly an incoming/active call notification.
        if (snapshot.isGroupSummary &&
            !isCallCategory &&
            !isCallStyle &&
            !snapshot.hasFullScreenIntent &&
            !hasAnswerAction &&
            !hasDeclineAction
        ) {
            return null
        }

        // Determine exact phase & call type (incoming calls get highest priority when Answer/CallStyle/fullScreenIntent is present!)
        val isMissed = snapshot.category == CATEGORY_MISSED_CALL ||
            missedKeywords.any { combinedLower.contains(it) }

        val isExplicitIncoming = !isMissed && (
            snapshot.callStyleType == CALL_STYLE_INCOMING ||
                snapshot.callStyleType == CALL_STYLE_SCREENING ||
                hasAnswerAction ||
                snapshot.hasFullScreenIntent ||
                incomingKeywords.any { combinedLower.contains(it) }
            )

        val isOngoing = !isMissed && !isExplicitIncoming && (
            snapshot.callStyleType == CALL_STYLE_ONGOING ||
                ongoingKeywords.any { combinedLower.contains(it) }
            )

        // Edge case: if an ongoing CallStyle notification ALSO carries ongoing keywords, it IS ongoing.
        val isCallStyleOngoing = !isMissed && snapshot.callStyleType == CALL_STYLE_ONGOING

        val isExplicitOutgoing = !isMissed && !isExplicitIncoming && !isCallStyleOngoing && (
            isStandaloneCalling ||
                outgoingKeywords.any { combinedLower.contains(it) } ||
                combinedLower.contains("ringing")
            )

        val phase = when {
            isMissed -> CallPhase.MISSED
            isCallStyleOngoing || isOngoing -> CallPhase.ONGOING
            isExplicitIncoming -> CallPhase.RINGING_INCOMING
            isExplicitOutgoing -> CallPhase.RINGING_OUTGOING
            else -> CallPhase.RINGING_INCOMING
        }

        val callType = when (phase) {
            CallPhase.MISSED -> CallType.MISSED
            CallPhase.RINGING_OUTGOING -> CallType.OUTGOING
            CallPhase.RINGING_INCOMING -> CallType.INCOMING
            CallPhase.ONGOING -> if (isExplicitOutgoing) CallType.OUTGOING else CallType.INCOMING
        }

        val (callerName, phoneOrHandle) = extractCallerInfo(snapshot, appSource)

        return ParsedCallEvent(
            appSource = appSource,
            callType = callType,
            phase = phase,
            callerName = callerName,
            phoneOrHandle = phoneOrHandle
        )
    }

    private fun extractCallerInfo(
        snapshot: NotificationSnapshot,
        appSource: AppSource
    ): Pair<String, String> {
        val candidates = buildList {
            add(snapshot.personName)
            addAll(snapshot.peopleNames)
            add(snapshot.title)
            add(snapshot.bigTitle)
            add(snapshot.conversationTitle)
            add(snapshot.tickerText)
        }

        var caller = candidates
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && it.lowercase(Locale.ROOT) !in genericTitles }
            .orEmpty()

        if (caller.isEmpty()) {
            val cleanedFromText = listOf(snapshot.text, snapshot.bigText, snapshot.summaryText, snapshot.infoText)
                .firstOrNull { it.isNotBlank() }
                .orEmpty()
                .trim()
                .replace(Regex("(?i)(incoming|ongoing|missed|outgoing)\\s+(voice|video|audio)?\\s*(call|chat)\\s*(from)?"), "")
                .replace(Regex("(?i)tap to return to call"), "")
                .replace(Regex("(?i)is (video |audio )?calling( you)?"), "")
                .replace(Regex("(?i)started (a video chat|an audio call|a voice call|a call)"), "")
                .replace(Regex("(?i)invited you to (a video chat|a call|join)"), "")
                .replace(Regex("(?i)wants to video chat"), "")
                .trim(' ', '-', ':', '•', '.')
            caller = cleanedFromText
        }

        // Also strip trailing call sentences if Instagram/WhatsApp placed the full sentence in title
        caller = caller
            .replace(Regex("(?i)\\s+is (video |audio )?calling( you)?$"), "")
            .replace(Regex("(?i)\\s+started (a video chat|an audio call|a voice call|a call)$"), "")
            .replace(Regex("(?i)\\s+invited you to (a video chat|a call|join)$"), "")
            .replace(Regex("(?i)\\s+wants to video chat$"), "")
            .trim()

        if (caller.isEmpty() || caller.lowercase(Locale.ROOT) in genericTitles) {
            caller = "${appSource.displayName} Caller"
        }

        val phoneRegex = Regex("\\+?\\d[\\d\\s\\-()]{6,}\\d")
        val foundPhone = phoneRegex.find(caller)?.value?.trim()
            ?: phoneRegex.find(snapshot.text)?.value?.trim()
            ?: phoneRegex.find(snapshot.bigText)?.value?.trim()
            ?: ""

        return caller to foundPhone
    }
}
