package com.example.project.ui

import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.project.R
import com.example.project.StudyFlowApp
import com.example.project.data.ParsedPdfAssignment
import com.example.project.data.PdfAssignmentParser
import com.example.project.data.StudyFlowRepository
import com.example.project.databinding.FragmentPlannerBinding
import com.example.project.model.AssignmentItem
import com.example.project.model.AssignmentStatus
import com.example.project.model.DashboardSnapshot
import com.example.project.network.AiTutorService
import com.google.android.material.dialog.MaterialAlertDialogBuilder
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

    private val pdfPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            handlePickedPdf(uri)
        }
    }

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
                    Toast.makeText(requireContext(), banner, Toast.LENGTH_SHORT).show()
                }
            },
            onAnalyzeAi = { item -> analyzeAssignmentWithAi(item) },
            onDelete = { item -> repository.deleteAssignment(item.id) }
        )

        scheduleAdapter = ScheduleAdapter(
            onToggle = { item, checked ->
                val banner = repository.toggleScheduleItem(item, checked)
                if (banner.isNotBlank()) {
                    Toast.makeText(requireContext(), banner, Toast.LENGTH_SHORT).show()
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
        binding.btnImportPdf.setOnClickListener {
            launchPdfPicker()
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

    private fun launchPdfPicker() {
        pdfPickerLauncher.launch(arrayOf("application/pdf"))
    }

    private fun handlePickedPdf(uri: Uri) {
        val snap = latestSnapshot ?: return
        binding.pbPlannerLoading.visibility = View.VISIBLE
        binding.btnImportPdf.isEnabled = false
        Toast.makeText(requireContext(), "Reading assignment PDF...", Toast.LENGTH_SHORT).show()

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = PdfAssignmentParser.extractAndParse(requireContext(), uri, snap)
                if (!isAdded) return@launch
                result.onSuccess { parsed ->
                    showAddAssignmentDialog(prefill = parsed)
                }.onFailure { err ->
                    Toast.makeText(
                        requireContext(),
                        err.message ?: "Could not parse PDF",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                if (_binding != null) {
                    binding.pbPlannerLoading.visibility = View.GONE
                    binding.btnImportPdf.isEnabled = true
                }
            }
        }
    }

    private fun updateSubTabUi() {
        val ctx = requireContext()
        val activeColor = ContextCompat.getColor(ctx, R.color.sf_text_primary)
        val mutedColor = ContextCompat.getColor(ctx, R.color.sf_text_muted)
        if (showingAssignments) {
            binding.tabAssignments.setBackgroundResource(R.drawable.bg_segmented_active)
            binding.tabAssignments.setTextColor(activeColor)
            binding.tabAssignments.setTypeface(null, Typeface.BOLD)
            binding.tabSchedule.background = null
            binding.tabSchedule.setTextColor(mutedColor)
            binding.tabSchedule.setTypeface(null, Typeface.NORMAL)
            binding.rvPlanner.adapter = assignmentAdapter
            binding.btnImportPdf.visibility = View.VISIBLE
            binding.btnAddPlannerItem.text = "+ Assignment"
        } else {
            binding.tabSchedule.setBackgroundResource(R.drawable.bg_segmented_active)
            binding.tabSchedule.setTextColor(activeColor)
            binding.tabSchedule.setTypeface(null, Typeface.BOLD)
            binding.tabAssignments.background = null
            binding.tabAssignments.setTextColor(mutedColor)
            binding.tabAssignments.setTypeface(null, Typeface.NORMAL)
            binding.rvPlanner.adapter = scheduleAdapter
            binding.btnImportPdf.visibility = View.GONE
            binding.btnAddPlannerItem.text = "+ Block"
        }
    }

    private fun analyzeAssignmentWithAi(item: AssignmentItem) {
        val snap = latestSnapshot ?: return
        Toast.makeText(requireContext(), "Generating plan for '${item.title}'...", Toast.LENGTH_SHORT).show()
        viewLifecycleOwner.lifecycleScope.launch {
            val reply = AiTutorService.analyzeAssignment(snap, item)
            repository.saveAssignmentAiPlan(item.id, reply.text)
            if (isAdded) {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(item.title)
                    .setMessage(UiFormatters.formatAiText(reply.text))
                    .setPositiveButton("Done", null)
                    .show()
            }
        }
    }

    private fun showAddAssignmentDialog(prefill: ParsedPdfAssignment? = null) {
        val ctx = requireContext()
        val container = UiFormatters.createDialogContainer(ctx)
        val etTitle = UiFormatters.createStyledField(
            ctx,
            "Assignment title",
            prefill?.title ?: ""
        )
        val etSubject = UiFormatters.createStyledField(
            ctx,
            "Subject (e.g., DSA, Full-Stack, DBMS)",
            prefill?.subject ?: "",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        )
        val etDue = UiFormatters.createStyledField(
            ctx,
            "Due date (e.g., 2026-12-18 or Friday)",
            prefill?.dueDate ?: ""
        )
        val etDesc = UiFormatters.createStyledField(
            ctx,
            "Requirements or details",
            prefill?.description ?: "",
            singleLine = false
        )
        container.addView(etTitle)
        container.addView(etSubject)
        container.addView(etDue)
        container.addView(etDesc)

        val builder = MaterialAlertDialogBuilder(ctx)
            .setTitle(if (prefill != null) "Review Parsed PDF Assignment" else "New Assignment")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val title = etTitle.text.toString().trim()
                if (title.isEmpty()) {
                    Toast.makeText(ctx, "Please enter a title", Toast.LENGTH_SHORT).show()
                } else {
                    repository.addAssignment(
                        title = title,
                        subject = etSubject.text.toString(),
                        dueDate = etDue.text.toString(),
                        description = etDesc.text.toString(),
                        aiPlan = prefill?.aiPlan ?: ""
                    )
                    if (prefill != null) {
                        Toast.makeText(ctx, "Assignment imported from PDF", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)

        if (prefill != null) {
            builder.setMessage("Extracted via ${prefill.sourceLabel}. Review or edit before saving.")
        } else {
            builder.setNeutralButton("Import PDF") { _, _ ->
                launchPdfPicker()
            }
        }
        builder.show()
    }

    private fun showAddScheduleDialog() {
        val ctx = requireContext()
        val container = UiFormatters.createDialogContainer(ctx)
        val etTime = UiFormatters.createStyledField(ctx, "Time (e.g., 04:00 PM)")
        val etTitle = UiFormatters.createStyledField(ctx, "Class or study block title")
        val etTag = UiFormatters.createStyledField(
            ctx,
            "Subject tag (e.g., CP, Web Dev, OS)",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        )
        container.addView(etTime)
        container.addView(etTitle)
        container.addView(etTag)

        MaterialAlertDialogBuilder(ctx)
            .setTitle("Add Schedule Block")
            .setView(container)
            .setPositiveButton("Add") { _, _ ->
                val time = etTime.text.toString().trim()
                val title = etTitle.text.toString().trim()
                if (time.isEmpty() || title.isEmpty()) {
                    Toast.makeText(ctx, "Enter time and title", Toast.LENGTH_SHORT).show()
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
