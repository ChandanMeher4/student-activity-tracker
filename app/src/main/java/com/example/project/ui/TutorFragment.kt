package com.example.project.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.project.StudyFlowApp
import com.example.project.data.StudyFlowRepository
import com.example.project.databinding.FragmentTutorBinding
import com.example.project.model.AssignmentStatus
import com.example.project.model.DashboardSnapshot
import com.example.project.network.AiTutorService
import kotlinx.coroutines.launch

class TutorFragment : Fragment() {

    private var _binding: FragmentTutorBinding? = null
    private val binding get() = _binding!!

    private val repository: StudyFlowRepository
        get() = (requireActivity().application as StudyFlowApp).repository

    private val adapter = ChatAdapter()
    private var latestSnapshot: DashboardSnapshot? = null
    private var isGenerating = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTutorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rvChat.layoutManager = LinearLayoutManager(requireContext()).apply {
            stackFromEnd = true
        }
        binding.rvChat.adapter = adapter

        binding.btnSendPrompt.setOnClickListener {
            submitPrompt(binding.etTutorPrompt.text.toString())
        }
        binding.etTutorPrompt.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitPrompt(binding.etTutorPrompt.text.toString())
                true
            } else {
                false
            }
        }
        binding.btnClearChat.setOnClickListener {
            repository.clearChat()
        }

        binding.chipBoostRating.setOnClickListener {
            submitPrompt("I want to increase my CodeChef and LeetCode rating. Based on my current rating and problems solved, what should I do?")
        }
        binding.chipFullStack.setOnClickListener {
            submitPrompt("I want to become a Full-Stack Developer. Give me a step-by-step roadmap tailored to my current progress.")
        }
        binding.chipAnalyzeAssignments.setOnClickListener {
            submitPrompt("Analyze my pending assignments and tell me what to do and how to do them.")
        }
        binding.chipStudyToday.setOnClickListener {
            submitPrompt("What should I study today to hit my daily XP goal and grow toward my career goal?")
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.snapshot.collect { snap ->
                    latestSnapshot = snap
                    renderContext(snap)
                    adapter.submitList(snap.chatMessages)
                    if (snap.chatMessages.isNotEmpty()) {
                        binding.rvChat.scrollToPosition(snap.chatMessages.lastIndex)
                    }
                }
            }
        }
    }

    private fun renderContext(snap: DashboardSnapshot) {
        val p = snap.profile
        val hasGemini = AiTutorService.resolveApiKey(snap).isNotBlank()
        val mode = if (hasGemini) "Gemini AI" else "Offline Guide"
        val lcText = if (p.leetcodeSolved > 0 || p.leetcodeRating > 0) "LC ${p.leetcodeRating}/${p.leetcodeSolved}" else "LC unlinked"
        val ccText = if (p.codechefRating > 0) "CC ${p.codechefRating}" else "CC unlinked"
        val pendingCount = snap.assignments.count { it.status != AssignmentStatus.SUBMITTED }
        binding.tvTutorContext.text = "$mode • ${p.targetGoal} • $lcText • $ccText • $pendingCount pending"
    }

    private fun submitPrompt(raw: String) {
        val prompt = raw.trim()
        if (prompt.isEmpty() || isGenerating) return
        val snap = latestSnapshot ?: return

        binding.etTutorPrompt.setText("")
        repository.addChatMessage(isUser = true, content = prompt)

        isGenerating = true
        binding.pbTutorLoading.visibility = View.VISIBLE
        binding.btnSendPrompt.isEnabled = false
        binding.btnSendPrompt.alpha = 0.5f

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val reply = AiTutorService.askTutor(snap, prompt)
                repository.addChatMessage(
                    isUser = false,
                    content = reply.text,
                    sourceLabel = reply.sourceLabel
                )
            } finally {
                isGenerating = false
                if (_binding != null) {
                    binding.pbTutorLoading.visibility = View.GONE
                    binding.btnSendPrompt.isEnabled = true
                    binding.btnSendPrompt.alpha = 1f
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
