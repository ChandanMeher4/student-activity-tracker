package com.example.project.ui

import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.project.R
import com.example.project.StudyFlowApp
import com.example.project.data.StudyFlowRepository
import com.example.project.databinding.FragmentProfileBinding
import com.example.project.model.DashboardSnapshot
import com.example.project.network.CompetitiveProfileService
import com.example.project.widget.StreakWidgetProvider
import kotlinx.coroutines.launch

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val repository: StudyFlowRepository
        get() = (requireActivity().application as StudyFlowApp).repository

    private var latestSnapshot: DashboardSnapshot? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnEditProfile.setOnClickListener { showEditProfileDialog() }
        binding.btnBuyFreeze.setOnClickListener {
            val msg = repository.buyStreakFreeze()
            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
        }
        binding.btnPinWidget.setOnClickListener { pinStreakWidget() }

        binding.btnSyncLeetcode.setOnClickListener { syncLeetCode() }
        binding.btnEditLeetcodeManual.setOnClickListener { showManualLeetCodeDialog() }

        binding.btnSyncCodechef.setOnClickListener { syncCodeChef() }
        binding.btnEditCodechefManual.setOnClickListener { showManualCodeChefDialog() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.snapshot.collect { snap ->
                    latestSnapshot = snap
                    render(snap)
                }
            }
        }
    }

    private fun render(snap: DashboardSnapshot) {
        val p = snap.profile
        val lvl = snap.levelInfo

        binding.tvProfileName.text = p.name
        binding.tvProfileGoal.text = "Goal: ${p.targetGoal} • Daily Target: ${p.dailyXpGoal} XP"
        binding.tvLevelTitle.text =
            "Level ${lvl.level} • ${lvl.rankTitle} (${lvl.xpIntoLevel}/${lvl.xpForNextLevel} XP)"
        binding.pbLevel.progress = lvl.progressPercent

        binding.tvStreakStats.text =
            "🔥 Current: ${p.currentStreak}d  •  Best: ${p.longestStreak}d\n❄️ Streak Freezes: ${p.streakFreezes}  •  💎 Gems: ${p.gems}"

        if (binding.etLeetcodeHandle.text.isNullOrBlank() && p.leetcodeHandle.isNotBlank()) {
            binding.etLeetcodeHandle.setText(p.leetcodeHandle)
        }
        binding.tvLeetcodeStats.text = if (p.leetcodeSolved > 0 || p.leetcodeRating > 0) {
            buildString {
                append("Handle: @${p.leetcodeHandle.ifBlank { "manual" }}")
                append(" • Rating: ${if (p.leetcodeRating > 0) p.leetcodeRating else "Unrated"}")
                append("\nSolved: ${p.leetcodeSolved} (Easy ${p.leetcodeEasy} • Med ${p.leetcodeMedium} • Hard ${p.leetcodeHard})")
                if (p.leetcodeTopTags.isNotBlank()) {
                    append("\nTop Tags: ${p.leetcodeTopTags}")
                }
            }
        } else {
            "Not synced yet. Enter handle or tap Manual Edit."
        }

        if (binding.etCodechefHandle.text.isNullOrBlank() && p.codechefHandle.isNotBlank()) {
            binding.etCodechefHandle.setText(p.codechefHandle)
        }
        binding.tvCodechefStats.text = if (p.codechefRating > 0 || p.codechefSolved > 0) {
            "Handle: @${p.codechefHandle.ifBlank { "manual" }} • ${p.codechefStars.ifBlank { CompetitiveProfileService.starsForRating(p.codechefRating) }}\nRating: ${p.codechefRating} (Max: ${p.codechefHighestRating}) • Solved: ${p.codechefSolved}"
        } else {
            "Not synced yet. Enter handle or tap Manual Edit."
        }

        binding.badgesContainer.removeAllViews()
        snap.badges.forEach { badge ->
            val card = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                setBackgroundResource(R.drawable.bg_card)
                alpha = if (badge.isUnlocked) 1f else 0.55f
                val pad = (12 * resources.displayMetrics.density).toInt()
                setPadding(pad, pad, pad, pad)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (8 * resources.displayMetrics.density).toInt()
                }
            }
            val tvIcon = TextView(requireContext()).apply {
                text = badge.definition.emoji
                textSize = 22f
                setPadding(0, 0, 18, 0)
            }
            val textBox = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvTitle = TextView(requireContext()).apply {
                text = if (badge.isUnlocked) "${badge.definition.title} ✓" else "${badge.definition.title} (Locked)"
                textSize = 14f
                setTextColor(ContextCompat.getColor(context, R.color.sf_text_primary))
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            val tvDesc = TextView(requireContext()).apply {
                text = badge.definition.description
                textSize = 12f
                setTextColor(ContextCompat.getColor(context, R.color.sf_text_muted))
            }
            textBox.addView(tvTitle)
            textBox.addView(tvDesc)
            card.addView(tvIcon)
            card.addView(textBox)
            binding.badgesContainer.addView(card)
        }
    }

    private fun syncLeetCode() {
        val handle = binding.etLeetcodeHandle.text.toString().trim()
        if (handle.isEmpty()) {
            Toast.makeText(requireContext(), "Enter a LeetCode username", Toast.LENGTH_SHORT).show()
            return
        }
        binding.btnSyncLeetcode.isEnabled = false
        binding.btnSyncLeetcode.text = "..."
        viewLifecycleOwner.lifecycleScope.launch {
            val result = CompetitiveProfileService.fetchLeetCode(handle)
            result.onSuccess { stats ->
                repository.saveLeetCodeStats(
                    handle = stats.handle,
                    rating = stats.rating,
                    solved = stats.solvedTotal,
                    easy = stats.solvedEasy,
                    medium = stats.solvedMedium,
                    hard = stats.solvedHard,
                    topTags = stats.topTags
                )
                Toast.makeText(requireContext(), "Synced LeetCode @${stats.handle}!", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(requireContext(), err.message ?: "LeetCode sync failed", Toast.LENGTH_LONG).show()
            }
            if (_binding != null) {
                binding.btnSyncLeetcode.isEnabled = true
                binding.btnSyncLeetcode.text = "Sync"
            }
        }
    }

    private fun syncCodeChef() {
        val handle = binding.etCodechefHandle.text.toString().trim()
        if (handle.isEmpty()) {
            Toast.makeText(requireContext(), "Enter a CodeChef username", Toast.LENGTH_SHORT).show()
            return
        }
        binding.btnSyncCodechef.isEnabled = false
        binding.btnSyncCodechef.text = "..."
        viewLifecycleOwner.lifecycleScope.launch {
            val result = CompetitiveProfileService.fetchCodeChef(handle)
            result.onSuccess { stats ->
                repository.saveCodeChefStats(
                    handle = stats.handle,
                    rating = stats.rating,
                    stars = stats.stars,
                    highestRating = stats.highestRating,
                    solved = stats.solvedTotal
                )
                Toast.makeText(requireContext(), "Synced CodeChef @${stats.handle}!", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(requireContext(), err.message ?: "CodeChef sync failed", Toast.LENGTH_LONG).show()
            }
            if (_binding != null) {
                binding.btnSyncCodechef.isEnabled = true
                binding.btnSyncCodechef.text = "Sync"
            }
        }
    }

    private fun showEditProfileDialog() {
        val p = latestSnapshot?.profile ?: return
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val etName = EditText(requireContext()).apply {
            hint = "Your Name"
            setText(p.name)
        }
        val etGoal = EditText(requireContext()).apply {
            hint = "Target Goal (e.g., Full-Stack Developer)"
            setText(p.targetGoal)
        }
        val etDailyXp = EditText(requireContext()).apply {
            hint = "Daily XP Goal (e.g., 50)"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(p.dailyXpGoal.toString())
        }
        val etGeminiKey = EditText(requireContext()).apply {
            hint = "Optional Gemini API Key (for live AI)"
            setText(p.customGeminiKey)
        }
        container.addView(etName)
        container.addView(etGoal)
        container.addView(etDailyXp)
        container.addView(etGeminiKey)

        AlertDialog.Builder(requireContext())
            .setTitle("Edit Profile & AI Key")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                repository.updateProfileDetails(
                    name = etName.text.toString(),
                    targetGoal = etGoal.text.toString(),
                    dailyXpGoal = etDailyXp.text.toString().toIntOrNull() ?: 50,
                    customGeminiKey = etGeminiKey.text.toString()
                )
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showManualLeetCodeDialog() {
        val p = latestSnapshot?.profile ?: return
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val etHandle = EditText(requireContext()).apply {
            hint = "LeetCode username"
            setText(binding.etLeetcodeHandle.text.toString().ifBlank { p.leetcodeHandle })
        }
        val etRating = EditText(requireContext()).apply {
            hint = "Contest Rating (e.g., 1620)"
            inputType = InputType.TYPE_CLASS_NUMBER
            if (p.leetcodeRating > 0) setText(p.leetcodeRating.toString())
        }
        val etEasy = EditText(requireContext()).apply {
            hint = "Easy solved"
            inputType = InputType.TYPE_CLASS_NUMBER
            if (p.leetcodeEasy > 0) setText(p.leetcodeEasy.toString())
        }
        val etMed = EditText(requireContext()).apply {
            hint = "Medium solved"
            inputType = InputType.TYPE_CLASS_NUMBER
            if (p.leetcodeMedium > 0) setText(p.leetcodeMedium.toString())
        }
        val etHard = EditText(requireContext()).apply {
            hint = "Hard solved"
            inputType = InputType.TYPE_CLASS_NUMBER
            if (p.leetcodeHard > 0) setText(p.leetcodeHard.toString())
        }
        container.addView(etHandle)
        container.addView(etRating)
        container.addView(etEasy)
        container.addView(etMed)
        container.addView(etHard)

        AlertDialog.Builder(requireContext())
            .setTitle("Manual LeetCode Stats")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val e = etEasy.text.toString().toIntOrNull() ?: 0
                val m = etMed.text.toString().toIntOrNull() ?: 0
                val h = etHard.text.toString().toIntOrNull() ?: 0
                repository.saveLeetCodeStats(
                    handle = etHandle.text.toString(),
                    rating = etRating.text.toString().toIntOrNull() ?: 0,
                    solved = e + m + h,
                    easy = e,
                    medium = m,
                    hard = h,
                    topTags = p.leetcodeTopTags
                )
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showManualCodeChefDialog() {
        val p = latestSnapshot?.profile ?: return
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val etHandle = EditText(requireContext()).apply {
            hint = "CodeChef username"
            setText(binding.etCodechefHandle.text.toString().ifBlank { p.codechefHandle })
        }
        val etRating = EditText(requireContext()).apply {
            hint = "Current Rating (e.g., 1540)"
            inputType = InputType.TYPE_CLASS_NUMBER
            if (p.codechefRating > 0) setText(p.codechefRating.toString())
        }
        val etSolved = EditText(requireContext()).apply {
            hint = "Total problems solved"
            inputType = InputType.TYPE_CLASS_NUMBER
            if (p.codechefSolved > 0) setText(p.codechefSolved.toString())
        }
        container.addView(etHandle)
        container.addView(etRating)
        container.addView(etSolved)

        AlertDialog.Builder(requireContext())
            .setTitle("Manual CodeChef Stats")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val rating = etRating.text.toString().toIntOrNull() ?: 0
                repository.saveCodeChefStats(
                    handle = etHandle.text.toString(),
                    rating = rating,
                    stars = CompetitiveProfileService.starsForRating(rating),
                    highestRating = maxOf(rating, p.codechefHighestRating),
                    solved = etSolved.text.toString().toIntOrNull() ?: 0
                )
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun pinStreakWidget() {
        val ctx = requireContext()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appWidgetManager = AppWidgetManager.getInstance(ctx)
            val provider = ComponentName(ctx, StreakWidgetProvider::class.java)
            if (appWidgetManager.isRequestPinAppWidgetSupported) {
                val requested = appWidgetManager.requestPinAppWidget(provider, null, null)
                if (requested) return
            }
        }
        Toast.makeText(
            ctx,
            "Long-press your Home Screen → Widgets → StudyFlow to place the Streak Widget!",
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
