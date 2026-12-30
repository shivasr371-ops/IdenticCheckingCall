# Identic Checking Call (Android • Kotlin)

A clean, dark smartwatch-inspired Android app that silently logs **WhatsApp**, **WhatsApp Business**, and **Instagram** calls (incoming, outgoing, missed) with **date-wise green talk-time scale bars** and a **highest-to-lowest contact ranking**.

## Built for Safety & Zero Interference
- **Google Pay / UPI Safe:** NO `AccessibilityService`, NO `SYSTEM_ALERT_WINDOW` (Overlay), NO `READ_CALL_LOG`.
- **Zero App Notifications:** Runs via system-bound `NotificationListenerService` without posting any notifications of its own.
- **100% Offline & Private:** NO `INTERNET` permission, NO audio recording, NO ads. Everything stays on-device in local SQLite.
- **Permanent Log (No Delete):** No delete or clear buttons exist anywhere in the app UI or database layer.

## Features
- **Today's Call Scale** hero card + **Quick Date Filters** (`Today`, `7 Days`, `30 Days`, `All Time`, `Pick Dates` custom range).
- **App Filter:** `All` / `WhatsApp` / `Instagram`.
- **Top Scale Tab:** Ranked contacts from highest to lowest talk duration with proportional **green horizontal scale bars**. Tap any contact to view their full permanent call history.
- **Date-wise Tab:** Day-by-day talk hours breakdown with WhatsApp vs Instagram totals and green scale bars.
- **All Calls Tab:** Chronological timeline of incoming, outgoing, ongoing, and missed calls with start time, end time, and duration.

## Build & Install (Android Studio)
1. Open `/home/antigravity/IdenticCheckingCall` in **Android Studio** (JDK 17+).
2. Let Gradle sync download dependencies (`com.android.application:8.5.2`, AndroidX, Material 3).
3. Connect your Android phone (USB Debugging ON) and click **Run** (or **Build → Build Bundle(s) / APK(s) → Build APK(s)**).
4. On first launch, tap **Enable** on the Notification Access card and turn on **Identic Checking Call Logger**.

## Honest Android OS Note
WhatsApp and Instagram do not expose a public API for personal call history. This app reads only their active call notifications via Android's standard `NotificationListenerService`. If a user turns off notifications for WhatsApp or Instagram on their phone, calls from that app cannot be detected.
