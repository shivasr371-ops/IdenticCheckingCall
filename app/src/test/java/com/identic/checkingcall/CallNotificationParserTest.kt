package com.identic.checkingcall

import com.identic.checkingcall.model.AppSource
import com.identic.checkingcall.model.CallType
import com.identic.checkingcall.service.CallNotificationParser
import com.identic.checkingcall.service.CallPhase
import com.identic.checkingcall.service.NotificationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CallNotificationParserTest {

    @Test
    fun whatsappIncomingCall_callStyleWithPersonName_detectedAsIncoming() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_WHATSAPP,
            title = "WhatsApp",
            text = "Voice call",
            personName = "Karthik Kumar",
            template = CallNotificationParser.TEMPLATE_CALL_STYLE,
            callStyleType = CallNotificationParser.CALL_STYLE_INCOMING,
            category = CallNotificationParser.CATEGORY_CALL,
            actionTitles = listOf("Decline", "Answer"),
            hasFullScreenIntent = true
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(AppSource.WHATSAPP, parsed!!.appSource)
        assertEquals(CallType.INCOMING, parsed.callType)
        assertEquals(CallPhase.RINGING_INCOMING, parsed.phase)
        assertEquals("Karthik Kumar", parsed.callerName)
    }

    @Test
    fun whatsappIncomingCall_ringingWithAnswerButton_detectedAsIncomingNotOutgoing() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_WHATSAPP,
            title = "+91 98765 43210",
            text = "Ringing",
            actionTitles = listOf("Decline", "Answer"),
            hasFullScreenIntent = true
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(CallType.INCOMING, parsed!!.callType)
        assertEquals(CallPhase.RINGING_INCOMING, parsed.phase)
        assertEquals("+91 98765 43210", parsed.phoneOrHandle)
    }

    @Test
    fun whatsappIncomingCall_tamilText_detectedAsIncoming() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_WHATSAPP,
            title = "அருண்",
            text = "உள்வரும் குரல் அழைப்பு",
            category = CallNotificationParser.CATEGORY_CALL
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(CallType.INCOMING, parsed!!.callType)
        assertEquals(CallPhase.RINGING_INCOMING, parsed.phase)
        assertEquals("அருண்", parsed.callerName)
    }

    @Test
    fun whatsappOutgoingCall_callingWithoutAnswerButton_detectedAsOutgoing() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_WHATSAPP,
            title = "Priya",
            text = "Calling…",
            actionTitles = listOf("Hang up"),
            category = CallNotificationParser.CATEGORY_CALL,
            isOngoingFlag = true
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(CallType.OUTGOING, parsed!!.callType)
        assertEquals(CallPhase.RINGING_OUTGOING, parsed.phase)
        assertEquals("Priya", parsed.callerName)
    }

    @Test
    fun whatsappOngoingCall_callStyleOngoing_detectedAsOngoing() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_WHATSAPP,
            title = "Karthik Kumar",
            text = "Tap to return to call",
            template = CallNotificationParser.TEMPLATE_CALL_STYLE,
            callStyleType = CallNotificationParser.CALL_STYLE_ONGOING,
            category = CallNotificationParser.CATEGORY_CALL,
            isOngoingFlag = true
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(CallPhase.ONGOING, parsed!!.phase)
        assertEquals("Karthik Kumar", parsed.callerName)
    }

    @Test
    fun whatsappMissedCall_detectedAsMissed() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_WHATSAPP,
            title = "Suresh",
            text = "Missed voice call",
            category = CallNotificationParser.CATEGORY_MISSED_CALL
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(CallType.MISSED, parsed!!.callType)
        assertEquals(CallPhase.MISSED, parsed.phase)
        assertEquals("Suresh", parsed.callerName)
    }

    @Test
    fun whatsappBusinessIncomingCall_mappedToWhatsApp() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_WHATSAPP_BUSINESS,
            title = "Shop Support",
            text = "Incoming video call",
            hasFullScreenIntent = true
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(AppSource.WHATSAPP, parsed!!.appSource)
        assertEquals(CallType.INCOMING, parsed.callType)
    }

    @Test
    fun instagramIncomingCall_isCallingYou_detectedAsIncomingAndCleansName() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_INSTAGRAM,
            title = "Arjun is calling you",
            text = "Audio call",
            actionTitles = listOf("Decline", "Accept"),
            hasFullScreenIntent = true
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(AppSource.INSTAGRAM, parsed!!.appSource)
        assertEquals(CallType.INCOMING, parsed.callType)
        assertEquals("Arjun", parsed.callerName)
    }

    @Test
    fun instagramIncomingVideoChat_detectedAsIncoming() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_INSTAGRAM,
            title = "Divya started a video chat",
            text = "Tap to join"
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(AppSource.INSTAGRAM, parsed!!.appSource)
        assertEquals(CallType.INCOMING, parsed.callType)
        assertEquals("Divya", parsed.callerName)
    }

    @Test
    fun instagramOutgoingCall_detectedAsOutgoing() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_INSTAGRAM,
            title = "Vikram",
            text = "Calling...",
            actionTitles = listOf("End call")
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(AppSource.INSTAGRAM, parsed!!.appSource)
        assertEquals(CallType.OUTGOING, parsed.callType)
        assertEquals(CallPhase.RINGING_OUTGOING, parsed.phase)
    }

    @Test
    fun instagramMissedVideoChat_detectedAsMissed() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_INSTAGRAM,
            title = "Missed video chat",
            text = "Missed video chat from Meena"
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(AppSource.INSTAGRAM, parsed!!.appSource)
        assertEquals(CallType.MISSED, parsed.callType)
        assertEquals("Meena", parsed.callerName)
    }

    @Test
    fun regularWhatsAppAndInstagramMessages_areIgnored() {
        val waMsg = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_WHATSAPP,
            title = "Rahul",
            text = "Hey, how are you?"
        )
        val igDm = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_INSTAGRAM,
            title = "Anitha",
            text = "Sent a reel"
        )
        assertNull(CallNotificationParser.parse(waMsg))
        assertNull(CallNotificationParser.parse(igDm))
    }

    @Test
    fun otherApps_areAlwaysIgnored() {
        val other = NotificationSnapshot(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Google Pay",
            text = "Incoming call test"
        )
        assertNull(CallNotificationParser.parse(other))
    }

    @Test
    fun whatsappIncomingCall_answerIntentWithoutEnglishButtons_detectedAsIncoming() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_WHATSAPP,
            title = "WhatsApp",
            text = "Call",
            peopleNames = listOf("Ravi Shankar"),
            hasAnswerIntent = true,
            hasDeclineIntent = true,
            category = CallNotificationParser.CATEGORY_CALL,
            isGroupSummary = true
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(AppSource.WHATSAPP, parsed!!.appSource)
        assertEquals(CallType.INCOMING, parsed.callType)
        assertEquals(CallPhase.RINGING_INCOMING, parsed.phase)
        assertEquals("Ravi Shankar", parsed.callerName)
    }

    @Test
    fun whatsappOutgoingCall_standaloneCallingWithoutEllipsis_detectedAsOutgoing() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_WHATSAPP,
            title = "Naveen",
            text = "Calling",
            category = CallNotificationParser.CATEGORY_CALL
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(CallType.OUTGOING, parsed!!.callType)
        assertEquals(CallPhase.RINGING_OUTGOING, parsed.phase)
        assertEquals("Naveen", parsed.callerName)
    }

    @Test
    fun whatsappBusinessIncomingCall_tamilAzhaikkirar_detectedAsIncoming() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_WHATSAPP_BUSINESS,
            title = "சிவா",
            text = "குரல் அழைப்பு அழைக்கிறார்",
            category = CallNotificationParser.CATEGORY_CALL
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(AppSource.WHATSAPP, parsed!!.appSource)
        assertEquals(CallType.INCOMING, parsed.callType)
        assertEquals(CallPhase.RINGING_INCOMING, parsed.phase)
        assertEquals("சிவா", parsed.callerName)
    }

    @Test
    fun instagramIncomingAudioCall_startedAnAudioCall_detectedAsIncoming() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_INSTAGRAM,
            title = "Deepak started an audio call",
            text = "Tap to join"
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(AppSource.INSTAGRAM, parsed!!.appSource)
        assertEquals(CallType.INCOMING, parsed.callType)
        assertEquals(CallPhase.RINGING_INCOMING, parsed.phase)
        assertEquals("Deepak", parsed.callerName)
    }

    @Test
    fun instagramIncomingCall_hasAnswerIntent_detectedAsIncoming() {
        val snap = NotificationSnapshot(
            packageName = CallNotificationParser.PKG_INSTAGRAM,
            title = "kavya_official",
            text = "Audio chat",
            hasAnswerIntent = true,
            hasDeclineIntent = true
        )
        val parsed = CallNotificationParser.parse(snap)
        assertNotNull(parsed)
        assertEquals(AppSource.INSTAGRAM, parsed!!.appSource)
        assertEquals(CallType.INCOMING, parsed.callType)
        assertEquals(CallPhase.RINGING_INCOMING, parsed.phase)
        assertEquals("kavya_official", parsed.callerName)
    }

    @Test
    fun genericCallerNameCheck_identifiesPlaceholderVsRealName() {
        assertEquals(true, CallNotificationParser.isGenericCallerName("WhatsApp Caller", AppSource.WHATSAPP))
        assertEquals(true, CallNotificationParser.isGenericCallerName("Instagram", AppSource.INSTAGRAM))
        assertEquals(true, CallNotificationParser.isGenericCallerName("", AppSource.WHATSAPP))
        assertEquals(false, CallNotificationParser.isGenericCallerName("Karthik Kumar", AppSource.WHATSAPP))
    }
}
