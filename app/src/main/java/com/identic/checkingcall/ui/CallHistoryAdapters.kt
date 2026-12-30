package com.identic.checkingcall.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.identic.checkingcall.R
import com.identic.checkingcall.databinding.ItemCallRecordBinding
import com.identic.checkingcall.databinding.ItemContactScaleBinding
import com.identic.checkingcall.databinding.ItemDateScaleBinding
import com.identic.checkingcall.model.AppSource
import com.identic.checkingcall.model.CallRecord
import com.identic.checkingcall.model.CallType
import com.identic.checkingcall.model.ContactScaleItem
import com.identic.checkingcall.model.DateScaleItem
import com.identic.checkingcall.util.DurationFormatter

class ContactScaleAdapter(
    private val onContactClicked: (ContactScaleItem) -> Unit
) : RecyclerView.Adapter<ContactScaleAdapter.VH>() {

    private var items: List<ContactScaleItem> = emptyList()

    fun submitList(newItems: List<ContactScaleItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemContactScaleBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(items[position])

    override fun getItemCount(): Int = items.size

    inner class VH(private val b: ItemContactScaleBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: ContactScaleItem) {
            b.tvRank.text = "#${item.rank}"
            b.tvContactName.text = item.contactName
            val metaParts = mutableListOf<String>()
            if (item.phoneOrHandle.isNotBlank() && item.phoneOrHandle != item.contactName) {
                metaParts.add(item.phoneOrHandle)
            }
            metaParts.add("${item.totalCalls} call${if (item.totalCalls == 1) "" else "s"}")
            if (item.missedCalls > 0) {
                metaParts.add("${item.missedCalls} missed")
            }
            b.tvContactMeta.text = metaParts.joinToString(" • ")
            b.tvDuration.text = if (item.totalDurationSec > 0L) {
                DurationFormatter.formatDuration(item.totalDurationSec)
            } else {
                "Missed"
            }
            b.progressScale.progress = item.barPercent
            b.tvBadgeWa.visibility = if (item.hasWhatsApp) View.VISIBLE else View.GONE
            b.tvBadgeIg.visibility = if (item.hasInstagram) View.VISIBLE else View.GONE
            b.tvLastCall.text = "Last: ${DurationFormatter.formatTime(item.lastCallTimeMs)}"

            b.root.setOnClickListener { onContactClicked(item) }
        }
    }
}

class DateScaleAdapter : RecyclerView.Adapter<DateScaleAdapter.VH>() {

    private var items: List<DateScaleItem> = emptyList()

    fun submitList(newItems: List<DateScaleItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemDateScaleBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(items[position])

    override fun getItemCount(): Int = items.size

    inner class VH(private val b: ItemDateScaleBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: DateScaleItem) {
            b.tvDateTitle.text = item.dateLabel
            b.tvDateSub.text = "${item.subLabel} • ${item.totalCalls} call${if (item.totalCalls == 1) "" else "s"}"
            b.tvDateDuration.text = DurationFormatter.formatDuration(item.totalDurationSec)
            b.progressDateScale.progress = item.barPercent
            b.tvDateWa.text = "WhatsApp: ${DurationFormatter.formatDuration(item.whatsappDurationSec)}"
            b.tvDateIg.text = "Instagram: ${DurationFormatter.formatDuration(item.instagramDurationSec)}"
        }
    }
}

class CallRecordAdapter : RecyclerView.Adapter<CallRecordAdapter.VH>() {

    private var items: List<CallRecord> = emptyList()

    fun submitList(newItems: List<CallRecord>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemCallRecordBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(items[position])

    override fun getItemCount(): Int = items.size

    inner class VH(private val b: ItemCallRecordBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: CallRecord) {
            val ctx = b.root.context
            b.tvCallContact.text = item.contactName

            b.tvCallApp.text = item.appSource.displayName
            b.tvCallApp.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (item.appSource == AppSource.WHATSAPP) R.color.whatsapp_green
                    else R.color.instagram_pink
                )
            )

            b.tvCallType.text = if (item.isOngoing) "Ongoing" else item.callType.displayName
            val typeColor = when {
                item.isOngoing -> R.color.scale_green
                item.callType == CallType.INCOMING -> R.color.status_incoming
                item.callType == CallType.OUTGOING -> R.color.status_outgoing
                else -> R.color.status_missed
            }
            b.tvCallType.setTextColor(ContextCompat.getColor(ctx, typeColor))

            b.tvCallTime.text = DurationFormatter.formatDateTime(item.startTimeMs)

            when {
                item.isOngoing -> {
                    b.tvCallDuration.text = "Live • ${DurationFormatter.formatDuration(item.durationSec)}"
                    b.tvCallDuration.setTextColor(ContextCompat.getColor(ctx, R.color.scale_green))
                    b.tvCallEndTime.text = "In progress"
                }
                item.callType == CallType.MISSED -> {
                    b.tvCallDuration.text = "Missed"
                    b.tvCallDuration.setTextColor(ContextCompat.getColor(ctx, R.color.status_missed))
                    b.tvCallEndTime.text = DurationFormatter.formatTime(item.startTimeMs)
                }
                else -> {
                    b.tvCallDuration.text = DurationFormatter.formatDuration(item.durationSec)
                    b.tvCallDuration.setTextColor(ContextCompat.getColor(ctx, R.color.scale_green))
                    b.tvCallEndTime.text = "Ended ${DurationFormatter.formatTime(item.endTimeMs)}"
                }
            }
        }
    }
}
