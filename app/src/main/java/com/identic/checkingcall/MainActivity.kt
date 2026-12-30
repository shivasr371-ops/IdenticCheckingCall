package com.identic.checkingcall

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.tabs.TabLayout
import com.identic.checkingcall.data.CallLogDatabase
import com.identic.checkingcall.databinding.ActivityMainBinding
import com.identic.checkingcall.model.AppSource
import com.identic.checkingcall.model.CallType
import com.identic.checkingcall.model.DateRangePreset
import com.identic.checkingcall.model.ViewTab
import com.identic.checkingcall.service.CallNotificationListenerService
import com.identic.checkingcall.ui.CallRecordAdapter
import com.identic.checkingcall.ui.ContactDetailBottomSheet
import com.identic.checkingcall.ui.ContactScaleAdapter
import com.identic.checkingcall.ui.DateScaleAdapter
import com.identic.checkingcall.util.DurationFormatter
import java.util.TimeZone

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var db: CallLogDatabase

    private lateinit var contactAdapter: ContactScaleAdapter
    private lateinit var dateAdapter: DateScaleAdapter
    private lateinit var callAdapter: CallRecordAdapter

    private var currentPreset: DateRangePreset = DateRangePreset.TODAY
    private var customStartMs: Long? = null
    private var customEndMs: Long? = null
    private var appFilter: AppSource? = null // null = All (WhatsApp + Instagram)
    private var currentTab: ViewTab = ViewTab.RANKING

    private val callsUpdatedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshDashboard()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        db = CallLogDatabase.getInstance(this)

        setupRecyclerViews()
        setupListeners()
        updateAppFilterButtons()
        refreshPermissionBanner()
        refreshDashboard()
    }

    override fun onStart() {
        super.onStart()
        LocalBroadcastManager.getInstance(this).registerReceiver(
            callsUpdatedReceiver,
            IntentFilter(CallNotificationListenerService.ACTION_CALLS_UPDATED)
        )
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionBanner()
        refreshDashboard()
    }

    override fun onStop() {
        super.onStop()
        LocalBroadcastManager.getInstance(this).unregisterReceiver(callsUpdatedReceiver)
    }

    private fun setupRecyclerViews() {
        binding.recyclerView.layoutManager = LinearLayoutManager(this)

        contactAdapter = ContactScaleAdapter { contact ->
            val (startMs, endMs) = activeRangeBounds()
            ContactDetailBottomSheet.newInstance(
                contactKey = contact.contactKey,
                contactName = contact.contactName,
                startMs = startMs,
                endMs = endMs
            ).show(supportFragmentManager, "contact_detail")
        }
        dateAdapter = DateScaleAdapter()
        callAdapter = CallRecordAdapter()
        binding.recyclerView.adapter = contactAdapter
    }

    private fun setupListeners() {
        binding.btnEnableAccess.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }

        binding.chipGroupDate.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            when (checkedId) {
                R.id.chipToday -> {
                    currentPreset = DateRangePreset.TODAY
                    refreshDashboard()
                }
                R.id.chip7Days -> {
                    currentPreset = DateRangePreset.LAST_7_DAYS
                    refreshDashboard()
                }
                R.id.chip30Days -> {
                    currentPreset = DateRangePreset.LAST_30_DAYS
                    refreshDashboard()
                }
                R.id.chipAllTime -> {
                    currentPreset = DateRangePreset.ALL_TIME
                    refreshDashboard()
                }
                R.id.chipCustomDate -> openDateRangePicker()
            }
        }

        binding.btnFilterAll.setOnClickListener {
            appFilter = null
            updateAppFilterButtons()
            refreshDashboard()
        }
        binding.btnFilterWhatsApp.setOnClickListener {
            appFilter = AppSource.WHATSAPP
            updateAppFilterButtons()
            refreshDashboard()
        }
        binding.btnFilterInstagram.setOnClickListener {
            appFilter = AppSource.INSTAGRAM
            updateAppFilterButtons()
            refreshDashboard()
        }

        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                currentTab = when (tab?.position) {
                    1 -> ViewTab.DATE_WISE
                    2 -> ViewTab.ALL_CALLS
                    else -> ViewTab.RANKING
                }
                refreshDashboard()
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) = Unit
            override fun onTabReselected(tab: TabLayout.Tab?) = Unit
        })
    }

    private fun openDateRangePicker() {
        val picker = MaterialDatePicker.Builder.dateRangePicker()
            .setTitleText("Select Date Range")
            .build()

        picker.addOnPositiveButtonClickListener { selection ->
            val rawStart = selection.first ?: return@addOnPositiveButtonClickListener
            val rawEnd = selection.second ?: rawStart
            // MaterialDatePicker returns UTC midnight; convert safely to local day bounds.
            val tzOffset = TimeZone.getDefault().getOffset(rawStart)
            customStartMs = DurationFormatter.startOfDay(rawStart - tzOffset)
            customEndMs = DurationFormatter.endOfDay(rawEnd - tzOffset)
            currentPreset = DateRangePreset.CUSTOM
            binding.chipCustomDate.text =
                "${DurationFormatter.formatShortDate(customStartMs!!)} - ${DurationFormatter.formatShortDate(customEndMs!!)}"
            refreshDashboard()
        }

        picker.addOnNegativeButtonClickListener {
            if (currentPreset != DateRangePreset.CUSTOM) {
                binding.chipToday.isChecked = true
            }
        }

        picker.show(supportFragmentManager, "date_range_picker")
    }

    private fun updateAppFilterButtons() {
        val green = ContextCompat.getColor(this, R.color.scale_green)
        val wa = ContextCompat.getColor(this, R.color.whatsapp_green)
        val ig = ContextCompat.getColor(this, R.color.instagram_pink)
        val muted = ContextCompat.getColor(this, R.color.stroke_subtle)
        val textSecondary = ContextCompat.getColor(this, R.color.text_secondary)

        binding.btnFilterAll.strokeColor = ColorStateList.valueOf(if (appFilter == null) green else muted)
        binding.btnFilterAll.setTextColor(if (appFilter == null) green else textSecondary)

        binding.btnFilterWhatsApp.strokeColor = ColorStateList.valueOf(if (appFilter == AppSource.WHATSAPP) wa else muted)
        binding.btnFilterWhatsApp.setTextColor(if (appFilter == AppSource.WHATSAPP) wa else textSecondary)

        binding.btnFilterInstagram.strokeColor = ColorStateList.valueOf(if (appFilter == AppSource.INSTAGRAM) ig else muted)
        binding.btnFilterInstagram.setTextColor(if (appFilter == AppSource.INSTAGRAM) ig else textSecondary)
    }

    private fun activeRangeBounds(): Pair<Long?, Long?> {
        val now = System.currentTimeMillis()
        val dayMs = 24L * 60L * 60L * 1000L
        return when (currentPreset) {
            DateRangePreset.TODAY -> DurationFormatter.startOfDay(now) to DurationFormatter.endOfDay(now)
            DateRangePreset.LAST_7_DAYS -> DurationFormatter.startOfDay(now - 6L * dayMs) to DurationFormatter.endOfDay(now)
            DateRangePreset.LAST_30_DAYS -> DurationFormatter.startOfDay(now - 29L * dayMs) to DurationFormatter.endOfDay(now)
            DateRangePreset.ALL_TIME -> null to null
            DateRangePreset.CUSTOM -> customStartMs to customEndMs
        }
    }

    private fun refreshPermissionBanner() {
        val enabled = isNotificationAccessEnabled()
        if (enabled) {
            if (!CallNotificationListenerService.isConnected) {
                CallNotificationListenerService.requestRebindSafe(this)
            }
            binding.cardPermission.visibility = View.VISIBLE
            binding.tvPermissionTitle.text = if (CallNotificationListenerService.isConnected) {
                "Silent Logging Active"
            } else {
                "Connecting Call Logger..."
            }
            binding.tvPermissionTitle.setTextColor(ContextCompat.getColor(this, R.color.scale_green))
            binding.tvPermissionSub.text =
                "Tracking incoming & outgoing WhatsApp & Instagram calls. Zero notifications • Google Pay safe."
            binding.btnEnableAccess.text = "Active"
            binding.btnEnableAccess.alpha = 0.8f
        } else {
            binding.cardPermission.visibility = View.VISIBLE
            binding.tvPermissionTitle.text = "Notification Access Required"
            binding.tvPermissionTitle.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
            binding.tvPermissionSub.text =
                "Tap Enable and allow 'Identic Checking Call Logger'. No Accessibility or Overlay used."
            binding.btnEnableAccess.text = "Enable"
            binding.btnEnableAccess.alpha = 1.0f
        }
    }

    private fun isNotificationAccessEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val expected = ComponentName(this, CallNotificationListenerService::class.java).flattenToString()
        return flat.split(":").any { it.equals(expected, ignoreCase = true) }
    }

    private fun refreshDashboard() {
        val (startMs, endMs) = activeRangeBounds()
        val calls = db.queryCalls(startMs = startMs, endMs = endMs, appFilter = appFilter)

        val totalSec = calls.sumOf { it.durationSec }
        val waCalls = calls.filter { it.appSource == AppSource.WHATSAPP }
        val igCalls = calls.filter { it.appSource == AppSource.INSTAGRAM }
        val missedCount = calls.count { it.callType == CallType.MISSED }

        binding.tvHeroRangeLabel.text = when (currentPreset) {
            DateRangePreset.TODAY -> "TODAY'S CALL SCALE"
            DateRangePreset.LAST_7_DAYS -> "LAST 7 DAYS CALL SCALE"
            DateRangePreset.LAST_30_DAYS -> "LAST 30 DAYS CALL SCALE"
            DateRangePreset.ALL_TIME -> "ALL-TIME CALL SCALE"
            DateRangePreset.CUSTOM -> "SELECTED RANGE CALL SCALE"
        }
        binding.tvHeroDateRange.text = when {
            startMs == null || endMs == null -> "All recorded dates"
            DurationFormatter.startOfDay(startMs) == DurationFormatter.startOfDay(endMs) ->
                DurationFormatter.formatDate(startMs)
            else -> "${DurationFormatter.formatShortDate(startMs)} – ${DurationFormatter.formatShortDate(endMs)}"
        }

        binding.tvTotalDuration.text = DurationFormatter.formatHoursMinutes(totalSec)
        binding.tvTotalCalls.text = "${calls.size} call${if (calls.size == 1) "" else "s"}"
        binding.tvWhatsappSummary.text =
            "${DurationFormatter.formatDuration(waCalls.sumOf { it.durationSec })} • ${waCalls.size}"
        binding.tvInstagramSummary.text =
            "${DurationFormatter.formatDuration(igCalls.sumOf { it.durationSec })} • ${igCalls.size}"
        binding.tvMissedSummary.text = missedCount.toString()

        // Scale the hero green bar smoothly against a 2-hour visual target (or 100% if higher)
        val visualTargetSec = when (currentPreset) {
            DateRangePreset.TODAY -> 7200L // 2 hours
            DateRangePreset.LAST_7_DAYS -> 7200L * 5
            else -> 7200L * 10
        }
        binding.progressHeroScale.progress = if (totalSec <= 0L) {
            0
        } else {
            ((totalSec * 100L) / visualTargetSec).toInt().coerceIn(8, 100)
        }

        binding.layoutEmpty.visibility = if (calls.isEmpty()) View.VISIBLE else View.GONE
        binding.recyclerView.visibility = if (calls.isEmpty()) View.GONE else View.VISIBLE

        when (currentTab) {
            ViewTab.RANKING -> {
                binding.tvSectionHeading.text = "Most Talked Contacts (Highest → Lowest)"
                binding.recyclerView.adapter = contactAdapter
                contactAdapter.submitList(db.buildContactRankings(calls))
            }
            ViewTab.DATE_WISE -> {
                binding.tvSectionHeading.text = "Date-wise Call Scale"
                binding.recyclerView.adapter = dateAdapter
                dateAdapter.submitList(db.buildDateScales(calls))
            }
            ViewTab.ALL_CALLS -> {
                binding.tvSectionHeading.text = "Permanent Call Timeline (Read-only)"
                binding.recyclerView.adapter = callAdapter
                callAdapter.submitList(calls)
            }
        }
    }
}
