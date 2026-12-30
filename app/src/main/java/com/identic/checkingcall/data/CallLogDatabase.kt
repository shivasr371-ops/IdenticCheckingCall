package com.identic.checkingcall.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.identic.checkingcall.model.AppSource
import com.identic.checkingcall.model.CallRecord
import com.identic.checkingcall.model.CallType
import com.identic.checkingcall.model.ContactScaleItem
import com.identic.checkingcall.model.DateScaleItem
import com.identic.checkingcall.util.DurationFormatter
import java.util.Locale

/**
 * Permanent local on-device SQLite database for Identic Checking Call.
 *
 * By design, this class exposes NO delete/clear methods so recorded call logs
 * cannot be removed from inside the app.
 */
class CallLogDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_CALLS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_CONTACT_NAME TEXT NOT NULL,
                $COL_CONTACT_KEY TEXT NOT NULL,
                $COL_PHONE_OR_HANDLE TEXT NOT NULL DEFAULT '',
                $COL_APP_SOURCE TEXT NOT NULL,
                $COL_CALL_TYPE TEXT NOT NULL,
                $COL_START_TIME INTEGER NOT NULL,
                $COL_END_TIME INTEGER NOT NULL,
                $COL_DURATION_SEC INTEGER NOT NULL DEFAULT 0,
                $COL_IS_ONGOING INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_calls_start ON $TABLE_CALLS($COL_START_TIME DESC)")
        db.execSQL("CREATE INDEX idx_calls_contact ON $TABLE_CALLS($COL_CONTACT_KEY)")
        db.execSQL("CREATE INDEX idx_calls_app ON $TABLE_CALLS($COL_APP_SOURCE)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Preserve permanent call logs across schema updates.
    }

    @Synchronized
    fun insertCall(record: CallRecord): Long {
        val values = ContentValues().apply {
            put(COL_CONTACT_NAME, record.contactName.trim().ifEmpty { "Unknown" })
            put(COL_CONTACT_KEY, record.contactKey)
            put(COL_PHONE_OR_HANDLE, record.phoneOrHandle.trim())
            put(COL_APP_SOURCE, record.appSource.code)
            put(COL_CALL_TYPE, record.callType.code)
            put(COL_START_TIME, record.startTimeMs)
            put(COL_END_TIME, record.endTimeMs)
            put(COL_DURATION_SEC, record.durationSec.coerceAtLeast(0L))
            put(COL_IS_ONGOING, if (record.isOngoing) 1 else 0)
        }
        return writableDatabase.insert(TABLE_CALLS, null, values)
    }

    @Synchronized
    fun finalizeCall(id: Long, endTimeMs: Long, finalCallType: CallType? = null) {
        val db = writableDatabase
        val cursor = db.query(
            TABLE_CALLS,
            arrayOf(COL_START_TIME, COL_CALL_TYPE),
            "$COL_ID = ?",
            arrayOf(id.toString()),
            null,
            null,
            null
        )
        var startMs = endTimeMs
        var existingType = CallType.INCOMING
        cursor.use {
            if (it.moveToFirst()) {
                startMs = it.getLong(0)
                existingType = CallType.fromCode(it.getString(1))
            } else {
                return
            }
        }
        val durationSec = ((endTimeMs - startMs) / 1000L).coerceAtLeast(0L)
        val typeToSave = finalCallType ?: existingType
        val values = ContentValues().apply {
            put(COL_END_TIME, endTimeMs.coerceAtLeast(startMs))
            put(COL_DURATION_SEC, if (typeToSave == CallType.MISSED) 0L else durationSec)
            put(COL_CALL_TYPE, typeToSave.code)
            put(COL_IS_ONGOING, 0)
        }
        db.update(TABLE_CALLS, values, "$COL_ID = ?", arrayOf(id.toString()))
    }

    @Synchronized
    fun upgradeCallType(id: Long, newType: CallType) {
        val values = ContentValues().apply {
            put(COL_CALL_TYPE, newType.code)
        }
        writableDatabase.update(TABLE_CALLS, values, "$COL_ID = ?", arrayOf(id.toString()))
    }

    @Synchronized
    fun updateCallerInfo(id: Long, contactName: String, contactKey: String, phoneOrHandle: String) {
        val values = ContentValues().apply {
            put(COL_CONTACT_NAME, contactName.trim().ifEmpty { "Unknown" })
            put(COL_CONTACT_KEY, contactKey)
            put(COL_PHONE_OR_HANDLE, phoneOrHandle.trim())
        }
        writableDatabase.update(TABLE_CALLS, values, "$COL_ID = ?", arrayOf(id.toString()))
    }

    @Synchronized
    fun reopenCallAsOngoing(id: Long) {
        val values = ContentValues().apply {
            put(COL_IS_ONGOING, 1)
        }
        writableDatabase.update(TABLE_CALLS, values, "$COL_ID = ?", arrayOf(id.toString()))
    }

    /** Prevents duplicate missed-call rows when WhatsApp/Instagram re-post summary notifications. */
    @Synchronized
    fun hasRecentCall(
        contactKey: String,
        appSource: AppSource,
        callType: CallType,
        sinceMs: Long
    ): Boolean {
        val cursor = readableDatabase.query(
            TABLE_CALLS,
            arrayOf(COL_ID),
            "$COL_CONTACT_KEY = ? AND $COL_APP_SOURCE = ? AND $COL_CALL_TYPE = ? AND $COL_START_TIME >= ?",
            arrayOf(contactKey, appSource.code, callType.code, sinceMs.toString()),
            null,
            null,
            null,
            "1"
        )
        return cursor.use { it.moveToFirst() }
    }

    /** Closes any stale ongoing calls left open if the phone rebooted mid-call. */
    @Synchronized
    fun closeStaleOngoingCalls(olderThanMs: Long) {
        val db = writableDatabase
        val cursor = db.query(
            TABLE_CALLS,
            arrayOf(COL_ID, COL_START_TIME),
            "$COL_IS_ONGOING = 1 AND $COL_START_TIME < ?",
            arrayOf(olderThanMs.toString()),
            null,
            null,
            null
        )
        val stale = mutableListOf<Pair<Long, Long>>()
        cursor.use {
            while (it.moveToNext()) {
                stale.add(it.getLong(0) to it.getLong(1))
            }
        }
        for ((id, startMs) in stale) {
            val values = ContentValues().apply {
                put(COL_IS_ONGOING, 0)
                put(COL_END_TIME, startMs)
                put(COL_DURATION_SEC, 0L)
            }
            db.update(TABLE_CALLS, values, "$COL_ID = ?", arrayOf(id.toString()))
        }
    }

    @Synchronized
    fun queryCalls(
        startMs: Long? = null,
        endMs: Long? = null,
        appFilter: AppSource? = null,
        contactKey: String? = null
    ): List<CallRecord> {
        val selectionParts = mutableListOf<String>()
        val args = mutableListOf<String>()

        if (startMs != null) {
            selectionParts.add("$COL_START_TIME >= ?")
            args.add(startMs.toString())
        }
        if (endMs != null) {
            selectionParts.add("$COL_START_TIME <= ?")
            args.add(endMs.toString())
        }
        if (appFilter != null) {
            selectionParts.add("$COL_APP_SOURCE = ?")
            args.add(appFilter.code)
        }
        if (!contactKey.isNullOrBlank()) {
            selectionParts.add("$COL_CONTACT_KEY = ?")
            args.add(contactKey)
        }

        val selection = if (selectionParts.isEmpty()) null else selectionParts.joinToString(" AND ")
        val result = mutableListOf<CallRecord>()
        val cursor = readableDatabase.query(
            TABLE_CALLS,
            null,
            selection,
            if (args.isEmpty()) null else args.toTypedArray(),
            null,
            null,
            "$COL_START_TIME DESC"
        )
        cursor.use {
            while (it.moveToNext()) {
                val startTime = it.getLong(it.getColumnIndexOrThrow(COL_START_TIME))
                val isOngoing = it.getInt(it.getColumnIndexOrThrow(COL_IS_ONGOING)) == 1
                val storedDur = it.getLong(it.getColumnIndexOrThrow(COL_DURATION_SEC))
                val liveDuration = if (isOngoing) {
                    ((System.currentTimeMillis() - startTime) / 1000L).coerceAtLeast(storedDur)
                } else {
                    storedDur
                }
                result.add(
                    CallRecord(
                        id = it.getLong(it.getColumnIndexOrThrow(COL_ID)),
                        contactName = it.getString(it.getColumnIndexOrThrow(COL_CONTACT_NAME)),
                        contactKey = it.getString(it.getColumnIndexOrThrow(COL_CONTACT_KEY)),
                        phoneOrHandle = it.getString(it.getColumnIndexOrThrow(COL_PHONE_OR_HANDLE)),
                        appSource = AppSource.fromCode(
                            it.getString(it.getColumnIndexOrThrow(COL_APP_SOURCE))
                        ),
                        callType = CallType.fromCode(
                            it.getString(it.getColumnIndexOrThrow(COL_CALL_TYPE))
                        ),
                        startTimeMs = startTime,
                        endTimeMs = it.getLong(it.getColumnIndexOrThrow(COL_END_TIME)),
                        durationSec = liveDuration,
                        isOngoing = isOngoing
                    )
                )
            }
        }
        return result
    }

    /** Ranks contacts from HIGHEST total talk duration to LOWEST with proportional green bar %. */
    fun buildContactRankings(calls: List<CallRecord>): List<ContactScaleItem> {
        if (calls.isEmpty()) return emptyList()
        val grouped = calls.groupBy { it.contactKey }
        val sorted = grouped.entries.map { (key, list) ->
            val latest = list.maxByOrNull { it.startTimeMs } ?: list.first()
            val totalDur = list.sumOf { it.durationSec }
            Triple(key, list, totalDur to latest)
        }.sortedWith(
            compareByDescending<Triple<String, List<CallRecord>, Pair<Long, CallRecord>>> { it.third.first }
                .thenByDescending { it.second.size }
                .thenByDescending { it.third.second.startTimeMs }
        )

        val maxDuration = sorted.maxOfOrNull { it.third.first }?.coerceAtLeast(1L) ?: 1L
        val maxCalls = sorted.maxOfOrNull { it.second.size }?.coerceAtLeast(1) ?: 1

        return sorted.mapIndexed { index, (key, list, meta) ->
            val (totalDur, latest) = meta
            val phone = list.firstOrNull { it.phoneOrHandle.isNotBlank() }?.phoneOrHandle.orEmpty()
            val percent = if (sorted.first().third.first > 0L) {
                ((totalDur * 100L) / maxDuration).toInt().coerceIn(if (totalDur > 0L) 6 else 0, 100)
            } else {
                // If only missed calls exist so far, scale cleanly by call count.
                ((list.size * 100) / maxCalls).coerceIn(8, 100)
            }

            ContactScaleItem(
                rank = index + 1,
                contactKey = key,
                contactName = latest.contactName,
                phoneOrHandle = phone,
                totalDurationSec = totalDur,
                totalCalls = list.size,
                incomingCalls = list.count { it.callType == CallType.INCOMING },
                outgoingCalls = list.count { it.callType == CallType.OUTGOING },
                missedCalls = list.count { it.callType == CallType.MISSED },
                hasWhatsApp = list.any { it.appSource == AppSource.WHATSAPP },
                hasInstagram = list.any { it.appSource == AppSource.INSTAGRAM },
                lastCallTimeMs = latest.startTimeMs,
                barPercent = percent
            )
        }
    }

    /** Groups calls by calendar date with proportional green scale bars. */
    fun buildDateScales(calls: List<CallRecord>): List<DateScaleItem> {
        if (calls.isEmpty()) return emptyList()
        val byDay = calls.groupBy { DurationFormatter.startOfDay(it.startTimeMs) }
            .entries
            .sortedByDescending { it.key }

        val maxDur = byDay.maxOfOrNull { entry -> entry.value.sumOf { it.durationSec } }?.coerceAtLeast(1L) ?: 1L
        val maxCalls = byDay.maxOfOrNull { it.value.size }?.coerceAtLeast(1) ?: 1
        val anyDuration = byDay.any { entry -> entry.value.sumOf { it.durationSec } > 0L }

        return byDay.map { (dayStart, dayCalls) ->
            val totalDur = dayCalls.sumOf { it.durationSec }
            val waDur = dayCalls.filter { it.appSource == AppSource.WHATSAPP }.sumOf { it.durationSec }
            val igDur = dayCalls.filter { it.appSource == AppSource.INSTAGRAM }.sumOf { it.durationSec }
            val percent = if (anyDuration) {
                ((totalDur * 100L) / maxDur).toInt().coerceIn(if (totalDur > 0L) 6 else 0, 100)
            } else {
                ((dayCalls.size * 100) / maxCalls).coerceIn(8, 100)
            }
            DateScaleItem(
                dayStartMs = dayStart,
                dateLabel = DurationFormatter.dayLabel(dayStart),
                subLabel = DurationFormatter.daySubLabel(dayStart),
                totalDurationSec = totalDur,
                totalCalls = dayCalls.size,
                whatsappDurationSec = waDur,
                instagramDurationSec = igDur,
                barPercent = percent
            )
        }
    }

    companion object {
        private const val DB_NAME = "identic_checking_call.db"
        private const val DB_VERSION = 1

        private const val TABLE_CALLS = "calls"
        private const val COL_ID = "_id"
        private const val COL_CONTACT_NAME = "contact_name"
        private const val COL_CONTACT_KEY = "contact_key"
        private const val COL_PHONE_OR_HANDLE = "phone_or_handle"
        private const val COL_APP_SOURCE = "app_source"
        private const val COL_CALL_TYPE = "call_type"
        private const val COL_START_TIME = "start_time"
        private const val COL_END_TIME = "end_time"
        private const val COL_DURATION_SEC = "duration_sec"
        private const val COL_IS_ONGOING = "is_ongoing"

        @Volatile
        private var instance: CallLogDatabase? = null

        fun getInstance(context: Context): CallLogDatabase {
            return instance ?: synchronized(this) {
                instance ?: CallLogDatabase(context).also { instance = it }
            }
        }

        fun normalizeContactKey(appSource: AppSource, rawName: String, phoneOrHandle: String): String {
            val clean = phoneOrHandle.ifBlank { rawName }
                .trim()
                .lowercase(Locale.ROOT)
                .replace(Regex("\\s+"), " ")
                .ifEmpty { "unknown" }
            return "${appSource.code}:$clean"
        }
    }
}
