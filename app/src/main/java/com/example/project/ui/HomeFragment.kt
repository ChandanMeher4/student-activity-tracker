package com.example.project.ui

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.project.MainActivity
import com.example.project.R
import com.example.project.StudyFlowApp
import com.example.project.data.ProfileStore
import com.example.project.data.StudyFlowRepository
import com.example.project.databinding.FragmentHomeBinding
import com.example.project.model.DashboardSnapshot
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val repository: StudyFlowRepository
        get() = (requireActivity().application as StudyFlowApp).repository

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val dateFormat = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.getDefault())
        binding.tvDate.text = dateFormat.format(Date()).uppercase(Locale.getDefault())

        binding.btnAddTask.setOnClickListener { showAddTaskDialog() }
        binding.cardLogActivity.setOnClickListener { showLogActivityDialog() }
        binding.cardCpSnapshot.setOnClickListener {
            (activity as? MainActivity)?.switchTab(MainActivity.Tab.PROFILE)
        }
        binding.cardAskTutorBanner.setOnClickListener {
            (activity as? MainActivity)?.switchTab(MainActivity.Tab.TUTOR)
        }
        binding.btnViewAllSchedule.setOnClickListener {
            (activity as? MainActivity)?.switchTab(MainActivity.Tab.PLANNER)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.snapshot.collect { snap ->
                    render(snap)
                }
            }
        }
    }

    private fun render(snap: DashboardSnapshot) {
        val p = snap.profile
        binding.pillStreak.text = "🔥 ${p.currentStreak}d"
        binding.pillXp.text = "⚡ ${p.totalXp} XP"
        binding.pillGems.text = "💎 ${p.gems}"

        binding.tvGreeting.text = "Hello, ${p.name}! 👋"
        binding.tvGoalSubtitle.text =
            "Goal: ${p.targetGoal} • Lv.${snap.levelInfo.level} ${snap.levelInfo.rankTitle}"

        binding.tvDailyXpStatus.text = "${p.todayXp} / ${p.dailyXpGoal} XP today"

        val totalTasks = snap.tasks.size
        val completedTasks = snap.tasks.count { it.isCompleted }
        binding.tvCompletedCount.text = completedTasks.toString()
        binding.tvTotalCount.text = totalTasks.toString()

        val goalPercent = if (p.dailyXpGoal > 0) {
            ((p.todayXp * 100) / p.dailyXpGoal).coerceIn(0, 100)
        } else 0
        val taskPercent = if (totalTasks > 0) (completedTasks * 100) / totalTasks else 0
        binding.progressBar.progress = maxOf(goalPercent, taskPercent)

        binding.tvMotivation.text = when {
            p.todayXp >= p.dailyXpGoal ->
                "Daily XP goal smashed! 🔥 ${p.currentStreak}-day streak active ✨"
            p.currentStreak > 0 ->
                "${(p.dailyXpGoal - p.todayXp).coerceAtLeast(0)} XP left to lock in today's goal!"
            else ->
                "Complete any task or log a study session to start your streak ✨"
        }

        val todayKey = ProfileStore.todayDateKey()
        val todayMinutes = snap.activityLogs
            .filter { it.dateKey == todayKey }
            .sumOf { it.durationMinutes }
        binding.tvStudyMinutesSummary.text = "${todayMinutes}m logged today"

        if (p.leetcodeSolved > 0 || p.codechefRating > 0) {
            val lcPart = if (p.leetcodeRating > 0) "LC ${p.leetcodeRating}" else "LC ${p.leetcodeSolved} solved"
            val ccPart = if (p.codechefRating > 0) "CC ${p.codechefRating}" else "CC --"
            binding.tvCpTitle.text = "$lcPart • $ccPart"
            binding.tvCpSubtitle.text = "Tap to sync or update"
        } else {
            binding.tvCpTitle.text = "Link LC / CC"
            binding.tvCpSubtitle.text = "Tap to sync ratings"
        }

        renderSchedulePreview(snap)
        renderTasks(snap)
        renderRecentLogs(snap)
    }

    private fun renderSchedulePreview(snap: DashboardSnapshot) {
        binding.homeScheduleContainer.removeAllViews()
        if (snap.scheduleItems.isEmpty()) {
            val empty = TextView(requireContext()).apply {
                text = "No classes or study blocks yet. Add some in Planner!"
                textSize = 13f
                setTextColor(ContextCompat.getColor(context, R.color.sf_text_muted))
                setPadding(12, 12, 12, 12)
            }
            binding.homeScheduleContainer.addView(empty)
            return
        }

        snap.scheduleItems.take(4).forEachIndexed { idx, item ->
            val cb = CheckBox(requireContext()).apply {
                text = "${item.timeSlot}  •  ${item.title}"
                textSize = 14f
                isChecked = item.isCompleted
                setTextColor(ContextCompat.getColor(context, R.color.sf_text_body))
                buttonTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.sf_primary))
                setOnCheckedChangeListener { _, checked ->
                    val banner = repository.toggleScheduleItem(item, checked)
                    if (banner.isNotBlank()) showBannerToast(banner)
                }
            }
            binding.homeScheduleContainer.addView(cb)
            if (idx < snap.scheduleItems.take(4).lastIndex) {
                val divider = View(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        (1 * resources.displayMetrics.density).toInt().coerceAtLeast(1)
                    ).apply {
                        topMargin = (4 * resources.displayMetrics.density).toInt()
                        bottomMargin = (4 * resources.displayMetrics.density).toInt()
                    }
                    setBackgroundColor(Color.parseColor("#EEEEF5"))
                }
                binding.homeScheduleContainer.addView(divider)
            }
        }
    }

    private fun renderTasks(snap: DashboardSnapshot) {
        binding.tasksContainer.removeAllViews()
        if (snap.tasks.isEmpty()) {
            val empty = TextView(requireContext()).apply {
                text = "No tasks yet. Tap '+ Add Task' to create one!"
                textSize = 13f
                setTextColor(ContextCompat.getColor(context, R.color.sf_text_muted))
                setPadding(12, 12, 12, 12)
            }
            binding.tasksContainer.addView(empty)
            return
        }

        snap.tasks.forEach { task ->
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val cb = CheckBox(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = "${task.title}  (+${task.xpReward} XP)"
                textSize = 14f
                isChecked = task.isCompleted
                setTextColor(
                    ContextCompat.getColor(
                        context,
                        if (task.isCompleted) R.color.sf_text_muted else R.color.sf_text_body
                    )
                )
                buttonTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.sf_primary))
                setOnCheckedChangeListener { _, checked ->
                    val banner = repository.toggleTask(task, checked)
                    if (banner.isNotBlank()) showBannerToast(banner)
                }
            }
            val btnDelete = TextView(requireContext()).apply {
                text = "✕"
                textSize = 14f
                setTextColor(ContextCompat.getColor(context, R.color.sf_text_muted))
                setPadding(18, 12, 14, 12)
                setOnClickListener { repository.deleteTask(task.id) }
            }
            row.addView(cb)
            row.addView(btnDelete)
            binding.tasksContainer.addView(row)
        }
    }

    private fun renderRecentLogs(snap: DashboardSnapshot) {
        binding.recentLogsContainer.removeAllViews()
        val logs = snap.activityLogs.take(5)
        if (logs.isEmpty()) {
            val empty = TextView(requireContext()).apply {
                text = "No logged sessions yet. Complete a task or tap '+ Log Activity'!"
                textSize = 13f
                setTextColor(ContextCompat.getColor(context, R.color.sf_text_muted))
            }
            binding.recentLogsContainer.addView(empty)
            return
        }

        logs.forEachIndexed { idx, log ->
            val tv = TextView(requireContext()).apply {
                text = "• ${log.title} (${log.category}, ${log.durationMinutes}m) — +${log.xpEarned} XP"
                textSize = 13f
                setTextColor(ContextCompat.getColor(context, R.color.sf_text_body))
                setPadding(0, 4, 0, 4)
            }
            binding.recentLogsContainer.addView(tv)
            if (idx < logs.lastIndex) {
                val div = View(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                        topMargin = 6
                        bottomMargin = 6
                    }
                    setBackgroundColor(Color.parseColor("#EEEEF5"))
                }
                binding.recentLogsContainer.addView(div)
            }
        }
    }

    private fun showAddTaskDialog() {
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val etTitle = EditText(requireContext()).apply {
            hint = "Task name (e.g., Solve 3 Binary Search problems)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val etCategory = EditText(requireContext()).apply {
            hint = "Category (e.g., DSA, Full-Stack, DBMS)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        container.addView(etTitle)
        container.addView(etCategory)

        AlertDialog.Builder(requireContext())
            .setTitle("Add Study Task")
            .setView(container)
            .setPositiveButton("Add") { _, _ ->
                val title = etTitle.text.toString().trim()
                val category = etCategory.text.toString().trim().ifEmpty { "Study" }
                if (title.isNotEmpty()) {
                    repository.addTask(title = title, category = category, xpReward = 15)
                } else {
                    Toast.makeText(requireContext(), "Please enter a task name", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showLogActivityDialog() {
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val etTitle = EditText(requireContext()).apply {
            hint = "Activity (e.g., Built React auth form / CodeChef Div3)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val etCategory = EditText(requireContext()).apply {
            hint = "Domain (e.g., Full-Stack, CP, DSA, Project)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        val etMinutes = EditText(requireContext()).apply {
            hint = "Duration in minutes (e.g., 45)"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        container.addView(etTitle)
        container.addView(etCategory)
        container.addView(etMinutes)

        AlertDialog.Builder(requireContext())
            .setTitle("Log Study / Dev Activity")
            .setMessage("Earn XP, Gems & advance your daily streak!")
            .setView(container)
            .setPositiveButton("Log") { _, _ ->
                val title = etTitle.text.toString().trim()
                val category = etCategory.text.toString().trim().ifEmpty { "Study" }
                val mins = etMinutes.text.toString().trim().toIntOrNull() ?: 30
                if (title.isNotEmpty()) {
                    val banner = repository.logStudyActivity(title, category, mins)
                    showBannerToast(banner)
                } else {
                    Toast.makeText(requireContext(), "Enter an activity name", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showBannerToast(msg: String) {
        Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
