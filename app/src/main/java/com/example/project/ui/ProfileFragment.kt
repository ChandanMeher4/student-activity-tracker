package com.example.project.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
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
import com.example.project.notifications.NotificationHelper
import com.example.project.notifications.ReminderScheduler
import com.example.project.widget.StreakWidgetProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val repository: StudyFlowRepository
        get() = (requireActivity().application as StudyFlowApp).repository

    private var latestSnapshot: DashboardSnapshot? = null

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ReminderScheduler.sendImmediatePreview(requireContext())
            Toast.makeText(requireContext(), "Test notifications sent", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                requireContext(),
                "Allow notifications in Android settings to receive streak & deadline alerts.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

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
        binding.btnReminderHour.setOnClickListener { showReminderHourDialog() }
        binding.btnTestNotification.setOnClickListener { triggerTestNotification() }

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

        binding.tvAvatarInitials.text = UiFormatters.initialsFor(p.name)
        binding.tvProfileName.text = p.name
        binding.tvProfileGoal.text = "${p.targetGoal} • ${p.dailyXpGoal} XP daily target"
        binding.tvLevelTitle.text =
            "Level ${lvl.level} • ${lvl.rankTitle} (${lvl.xpIntoLevel} / ${lvl.xpForNextLevel} XP)"
        binding.pbLevel.progress = lvl.progressPercent

        binding.tvMetricStreak.text = "${p.currentStreak}d"
        binding.tvMetricBest.text = "Best ${p.longestStreak}d"
        binding.tvMetricFreezes.text = p.streakFreezes.toString()
        binding.tvMetricPoints.text = p.gems.toString()

        binding.switchReminders.setOnCheckedChangeListener(null)
        binding.switchReminders.isChecked = p.remindersEnabled
        binding.switchReminders.setOnCheckedChangeListener { _, checked ->
            repository.updateReminderSettings(checked, p.reminderHour)
            if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !NotificationHelper.hasNotificationPermission(requireContext())
            ) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        binding.btnReminderHour.text = "Evening Check: ${formatHourLabel(p.reminderHour)}"

        if (binding.etLeetcodeHandle.text.isNullOrBlank() && p.leetcodeHandle.isNotBlank()) {
            binding.etLeetcodeHandle.setText(p.leetcodeHandle)
        }
        binding.tvLeetcodeStats.text = if (p.leetcodeSolved > 0 || p.leetcodeRating > 0) {
            buildString {
                append("@${p.leetcodeHandle.ifBlank { "manual" }}")
                append("  •  Rating: ${if (p.leetcodeRating > 0) p.leetcodeRating else "Unrated"}")
                append("\nSolved: ${p.leetcodeSolved} (Easy ${p.leetcodeEasy} / Med ${p.leetcodeMedium} / Hard ${p.leetcodeHard})")
                if (p.leetcodeTopTags.isNotBlank()) {
                    append("\nTop tags: ${p.leetcodeTopTags}")
                }
            }
        } else {
            "Not linked yet. Sync by handle or enter stats manually."
        }

        if (binding.etCodechefHandle.text.isNullOrBlank() && p.codechefHandle.isNotBlank()) {
            binding.etCodechefHandle.setText(p.codechefHandle)
        }
        binding.tvCodechefStats.text = if (p.codechefRating > 0 || p.codechefSolved > 0) {
            "@${p.codechefHandle.ifBlank { "manual" }}  •  ${p.codechefStars.ifBlank { CompetitiveProfileService.starsForRating(p.codechefRating) }}\nRating: ${p.codechefRating} (Peak ${p.codechefHighestRating})  •  Solved: ${p.codechefSolved}"
        } else {
            "Not linked yet. Sync by handle or enter stats manually."
        }

        renderBadges(snap)
    }

    private fun renderBadges(snap: DashboardSnapshot) {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        binding.badgesContainer.removeAllViews()

        snap.badges.forEach { badge ->
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                alpha = if (badge.isUnlocked) 1f else 0.65f
                val pad = (13 * dp).toInt()
                setPadding(pad, pad, pad, pad)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (10 * dp).toInt()
                }
            }

            val iconBadge = FrameLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams((38 * dp).toInt(), (38 * dp).toInt())
                setBackgroundResource(if (badge.isUnlocked) R.drawable.bg_icon_badge else R.drawable.bg_plan_inset)
            }
            val iconView = ImageView(ctx).apply {
                layoutParams = FrameLayout.LayoutParams((18 * dp).toInt(), (18 * dp).toInt(), Gravity.CENTER)
                setImageResource(iconForBadge(badge.definition.id))
                ImageViewCompat.setImageTintList(
                    this,
                    ColorStateList.valueOf(
                        ContextCompat.getColor(
                            ctx,
                            if (badge.isUnlocked) R.color.sf_primary else R.color.sf_text_muted
                        )
                    )
                )
            }
            iconBadge.addView(iconView)

            val textBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (12 * dp).toInt()
                    marginEnd = (8 * dp).toInt()
                }
            }
            val tvTitle = TextView(ctx).apply {
                text = badge.definition.title
                textSize = 14f
                setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_primary))
                setTypeface(null, Typeface.BOLD)
            }
            val tvDesc = TextView(ctx).apply {
                text = badge.definition.description
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_muted))
            }
            textBox.addView(tvTitle)
            textBox.addView(tvDesc)

            val statusPill = TextView(ctx).apply {
                text = if (badge.isUnlocked) "Unlocked" else "Locked"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setPadding((9 * dp).toInt(), (4 * dp).toInt(), (9 * dp).toInt(), (4 * dp).toInt())
                if (badge.isUnlocked) {
                    setBackgroundResource(R.drawable.bg_pill_success)
                    setTextColor(ContextCompat.getColor(ctx, R.color.sf_success))
                } else {
                    setBackgroundResource(R.drawable.bg_plan_inset)
                    setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_muted))
                }
            }

            card.addView(iconBadge)
            card.addView(textBox)
            card.addView(statusPill)
            binding.badgesContainer.addView(card)
        }
    }

    private fun iconForBadge(id: String): Int = when (id) {
        "first_spark" -> R.drawable.ic_nav_tutor
        "streak_3", "streak_7" -> R.drawable.ic_flame
        "xp_100", "xp_500" -> R.drawable.ic_award
        "assignment_pro" -> R.drawable.ic_nav_planner
        "cp_connected" -> R.drawable.ic_code
        "deep_focus" -> R.drawable.ic_clock
        else -> R.drawable.ic_award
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
                Toast.makeText(requireContext(), "Synced @${stats.handle}", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(requireContext(), "Synced @${stats.handle}", Toast.LENGTH_SHORT).show()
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
        val ctx = requireContext()
        val container = UiFormatters.createDialogContainer(ctx)
        val etName = UiFormatters.createStyledField(ctx, "Your Name", p.name)
        val etGoal = UiFormatters.createStyledField(ctx, "Target Goal (e.g., Full-Stack Developer)", p.targetGoal)
        val etDailyXp = UiFormatters.createStyledField(
            ctx,
            "Daily XP Goal (e.g., 50)",
            p.dailyXpGoal.toString(),
            InputType.TYPE_CLASS_NUMBER
        )
        val etGeminiKey = UiFormatters.createStyledField(
            ctx,
            "Optional Gemini API Key override",
            p.customGeminiKey,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        container.addView(etName)
        container.addView(etGoal)
        container.addView(etDailyXp)
        container.addView(etGeminiKey)

        MaterialAlertDialogBuilder(ctx)
            .setTitle("Edit Profile & Goal")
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
        val ctx = requireContext()
        val container = UiFormatters.createDialogContainer(ctx)
        val etHandle = UiFormatters.createStyledField(
            ctx,
            "LeetCode username",
            binding.etLeetcodeHandle.text.toString().ifBlank { p.leetcodeHandle }
        )
        val etRating = UiFormatters.createStyledField(
            ctx,
            "Contest Rating (e.g., 1620)",
            if (p.leetcodeRating > 0) p.leetcodeRating.toString() else "",
            InputType.TYPE_CLASS_NUMBER
        )
        val etEasy = UiFormatters.createStyledField(
            ctx,
            "Easy solved",
            if (p.leetcodeEasy > 0) p.leetcodeEasy.toString() else "",
            InputType.TYPE_CLASS_NUMBER
        )
        val etMed = UiFormatters.createStyledField(
            ctx,
            "Medium solved",
            if (p.leetcodeMedium > 0) p.leetcodeMedium.toString() else "",
            InputType.TYPE_CLASS_NUMBER
        )
        val etHard = UiFormatters.createStyledField(
            ctx,
            "Hard solved",
            if (p.leetcodeHard > 0) p.leetcodeHard.toString() else "",
            InputType.TYPE_CLASS_NUMBER
        )
        container.addView(etHandle)
        container.addView(etRating)
        container.addView(etEasy)
        container.addView(etMed)
        container.addView(etHard)

        MaterialAlertDialogBuilder(ctx)
            .setTitle("LeetCode Stats")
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
        val ctx = requireContext()
        val container = UiFormatters.createDialogContainer(ctx)
        val etHandle = UiFormatters.createStyledField(
            ctx,
            "CodeChef username",
            binding.etCodechefHandle.text.toString().ifBlank { p.codechefHandle }
        )
        val etRating = UiFormatters.createStyledField(
            ctx,
            "Current Rating (e.g., 1540)",
            if (p.codechefRating > 0) p.codechefRating.toString() else "",
            InputType.TYPE_CLASS_NUMBER
        )
        val etSolved = UiFormatters.createStyledField(
            ctx,
            "Total problems solved",
            if (p.codechefSolved > 0) p.codechefSolved.toString() else "",
            InputType.TYPE_CLASS_NUMBER
        )
        container.addView(etHandle)
        container.addView(etRating)
        container.addView(etSolved)

        MaterialAlertDialogBuilder(ctx)
            .setTitle("CodeChef Stats")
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
            "Long-press your Home Screen -> Widgets -> StudyFlow to place the Streak Widget.",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun showReminderHourDialog() {
        val p = latestSnapshot?.profile ?: return
        val hours = intArrayOf(18, 19, 20, 21, 22)
        val labels = hours.map { formatHourLabel(it) }.toTypedArray()
        val currentIdx = hours.indexOf(p.reminderHour).coerceAtLeast(0)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Evening Streak Reminder Time")
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                repository.updateReminderSettings(p.remindersEnabled, hours[which])
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun triggerTestNotification() {
        val ctx = requireContext()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(ctx)
        ) {
            requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        ReminderScheduler.sendImmediatePreview(ctx)
        Toast.makeText(ctx, "Sent streak & deadline preview alerts", Toast.LENGTH_SHORT).show()
    }

    private fun formatHourLabel(hour24: Int): String {
        val amPm = if (hour24 >= 12) "PM" else "AM"
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return "$h12:00 $amPm"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
