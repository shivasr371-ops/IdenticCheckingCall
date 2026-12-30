package com.identic.checkingcall.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.identic.checkingcall.data.CallLogDatabase
import com.identic.checkingcall.databinding.BottomSheetContactDetailBinding
import com.identic.checkingcall.util.DurationFormatter

/**
 * Read-only bottom sheet showing all calls for a selected contact.
 * Intentionally has NO delete button.
 */
class ContactDetailBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetContactDetailBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetContactDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val contactKey = arguments?.getString(ARG_KEY).orEmpty()
        val contactName = arguments?.getString(ARG_NAME).orEmpty()
        val startMs = arguments?.getLong(ARG_START, -1L)?.takeIf { it > 0L }
        val endMs = arguments?.getLong(ARG_END, -1L)?.takeIf { it > 0L }

        val db = CallLogDatabase.getInstance(requireContext())
        val calls = db.queryCalls(
            startMs = startMs,
            endMs = endMs,
            contactKey = contactKey
        )
        val totalDur = calls.sumOf { it.durationSec }

        binding.tvSheetName.text = contactName
        binding.tvSheetSub.text =
            "${calls.size} call${if (calls.size == 1) "" else "s"} • Permanent Log (No Delete)"
        binding.tvSheetTotal.text = DurationFormatter.formatDuration(totalDur)

        val adapter = CallRecordAdapter()
        binding.rvSheetCalls.layoutManager = LinearLayoutManager(requireContext())
        binding.rvSheetCalls.adapter = adapter
        adapter.submitList(calls)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_KEY = "key"
        private const val ARG_NAME = "name"
        private const val ARG_START = "start"
        private const val ARG_END = "end"

        fun newInstance(
            contactKey: String,
            contactName: String,
            startMs: Long?,
            endMs: Long?
        ): ContactDetailBottomSheet {
            return ContactDetailBottomSheet().apply {
                arguments = Bundle().apply {
                    putString(ARG_KEY, contactKey)
                    putString(ARG_NAME, contactName)
                    putLong(ARG_START, startMs ?: -1L)
                    putLong(ARG_END, endMs ?: -1L)
                }
            }
        }
    }
}
