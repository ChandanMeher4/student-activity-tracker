package com.example.project.ui

import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.project.R
import com.example.project.StudyFlowApp
import com.example.project.data.StudyFlowRepository
import com.example.project.databinding.FragmentPlannerBinding
import com.example.project.model.AssignmentItem
import com.example.project.model.AssignmentStatus
import com.example.project.model.DashboardSnapshot
import com.example.project.network.AiTutorService
import kotlinx.coroutines.launch

class PlannerFragment : Fragment() {

    private var _binding: FragmentPlannerBinding? = null
    private val binding get() = _binding!!

    private val repository: StudyFlowRepository
        get() = (requireActivity().application as StudyFlowApp).repository

    private var showingAssignments = true
    private var latestSnapshot: DashboardSnapshot? = null

    private lateinit var assignmentAdapter: AssignmentAdapter
    private lateinit var scheduleAdapter: ScheduleAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPlannerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        assignmentAdapter = AssignmentAdapter(
            onCycleStatus = { item ->
                val next = when (item.status) {
                    AssignmentStatus.PENDING -> AssignmentStatus.IN_PROGRESS
                    AssignmentStatus.IN_PROGRESS -> AssignmentStatus.SUBMITTED
                    AssignmentStatus.SUBMITTED -> AssignmentStatus.PENDING
                }
                val banner = repository.updateAssignmentStatus(item, next)
                if (banner.isNotBlank()) {
                    Toast.makeText(requireContext(), banner, Toast.LENGTH_LONG).show()
                }
            },
            onAnalyzeAi = { item -> analyzeAssignmentWithAi(item) },
            onDelete = { item -> repository.deleteAssignment(item.id) }
        )

        scheduleAdapter = ScheduleAdapter(
            onToggle = { item, checked ->
                val banner = repository.toggleScheduleItem(item, checked)
                if (banner.isNotBlank()) {
                    Toast.makeText(requireContext(), banner, Toast.LENGTH_LONG).show()
                }
            },
            onDelete = { item -> repository.deleteScheduleItem(item.id) }
        )

        binding.rvPlanner.layoutManager = LinearLayoutManager(requireContext())
        updateSubTabUi()

        binding.tabAssignments.setOnClickListener {
            showingAssignments = true
            updateSubTabUi()
        }
        binding.tabSchedule.setOnClickListener {
            showingAssignments = false
            updateSubTabUi()
        }
        binding.btnAddPlannerItem.setOnClickListener {
            if (showingAssignments) showAddAssignmentDialog() else showAddScheduleDialog()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.snapshot.collect { snap ->
                    latestSnapshot = snap
                    assignmentAdapter.submitList(snap.assignments)
                    scheduleAdapter.submitList(snap.scheduleItems)
                }
            }
        }
    }

    private fun updateSubTabUi() {
        val ctx = requireContext()
        if (showingAssignments) {
            binding.tabAssignments.setBackgroundResource(R.drawable.bg_header)
            binding.tabAssignments.setTextColor(ContextCompat.getColor(ctx, R.color.white))
            binding.tabSchedule.background = null
            binding.tabSchedule.setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_muted))
            binding.rvPlanner.adapter = assignmentAdapter
            binding.btnAddPlannerItem.text = "+ Assignment"
        } else {
            binding.tabSchedule.setBackgroundResource(R.drawable.bg_header)
            binding.tabSchedule.setTextColor(ContextCompat.getColor(ctx, R.color.white))
            binding.tabAssignments.background = null
            binding.tabAssignments.setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_muted))
            binding.rvPlanner.adapter = scheduleAdapter
            binding.btnAddPlannerItem.text = "+ Schedule"
        }
    }

    private fun analyzeAssignmentWithAi(item: AssignmentItem) {
        val snap = latestSnapshot ?: return
        Toast.makeText(requireContext(), "Analyzing '${item.title}'...", Toast.LENGTH_SHORT).show()
        viewLifecycleOwner.lifecycleScope.launch {
            val reply = AiTutorService.analyzeAssignment(snap, item)
            repository.saveAssignmentAiPlan(item.id, "${reply.text}\n\n— ${reply.sourceLabel}")
            if (isAdded) {
                AlertDialog.Builder(requireContext())
                    .setTitle("AI Plan: ${item.title}")
                    .setMessage(reply.text)
                    .setPositiveButton("Got it", null)
                    .show()
            }
        }
    }

    private fun showAddAssignmentDialog() {
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val etTitle = EditText(requireContext()).apply {
            hint = "Assignment title"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val etSubject = EditText(requireContext()).apply {
            hint = "Subject (e.g., DSA, Full-Stack, DBMS)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        val etDue = EditText(requireContext()).apply {
            hint = "Due date (e.g., Monday / 18 Dec)"
        }
        val etDesc = EditText(requireContext()).apply {
            hint = "What does the assignment ask you to do?"
            minLines = 2
        }
        container.addView(etTitle)
        container.addView(etSubject)
        container.addView(etDue)
        container.addView(etDesc)

        AlertDialog.Builder(requireContext())
            .setTitle("Add Assignment")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val title = etTitle.text.toString().trim()
                if (title.isEmpty()) {
                    Toast.makeText(requireContext(), "Please enter a title", Toast.LENGTH_SHORT).show()
                } else {
                    repository.addAssignment(
                        title = title,
                        subject = etSubject.text.toString(),
                        dueDate = etDue.text.toString(),
                        description = etDesc.text.toString()
                    )
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddScheduleDialog() {
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val etTime = EditText(requireContext()).apply {
            hint = "Time slot (e.g., 04:00 PM)"
        }
        val etTitle = EditText(requireContext()).apply {
            hint = "Class or study block title"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val etTag = EditText(requireContext()).apply {
            hint = "Subject / Tag (e.g., CP, Web Dev, OS)"
        }
        container.addView(etTime)
        container.addView(etTitle)
        container.addView(etTag)

        AlertDialog.Builder(requireContext())
            .setTitle("Add Schedule Block")
            .setView(container)
            .setPositiveButton("Add") { _, _ ->
                val time = etTime.text.toString().trim()
                val title = etTitle.text.toString().trim()
                if (time.isEmpty() || title.isEmpty()) {
                    Toast.makeText(requireContext(), "Enter time and title", Toast.LENGTH_SHORT).show()
                } else {
                    repository.addScheduleItem(time, title, etTag.text.toString())
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
