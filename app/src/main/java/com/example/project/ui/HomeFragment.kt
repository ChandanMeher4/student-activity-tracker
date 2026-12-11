package com.example.project.ui

import android.content.res.ColorStateList
import android.graphics.Paint
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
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
        binding.pillStreak.text = "${p.currentStreak}d"
        binding.pillXp.text = "${p.totalXp} XP"

        binding.tvGreeting.text = "Hello, ${p.name}"
        binding.tvGoalSubtitle.text =
            "${p.targetGoal} • Level ${snap.levelInfo.level} ${snap.levelInfo.rankTitle}"

        binding.tvDailyXpStatus.text = "${p.todayXp} / ${p.dailyXpGoal} XP"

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
                "Daily goal completed • ${p.currentStreak}-day streak active"
            p.currentStreak > 0 ->
                "${(p.dailyXpGoal - p.todayXp).coerceAtLeast(0)} XP remaining to complete today's goal"
            else ->
                "Complete a task or log a study session to start your streak"
        }

        val todayKey = ProfileStore.todayDateKey()
        val todayMinutes = snap.activityLogs
            .filter { it.dateKey == todayKey }
            .sumOf { it.durationMinutes }
        binding.tvStudyMinutesSummary.text = "${todayMinutes}m logged today"

        if (p.leetcodeSolved > 0 || p.codechefRating > 0) {
            val lcPart = if (p.leetcodeRating > 0) "LC ${p.leetcodeRating}" else "LC ${p.leetcodeSolved}"
            val ccPart = if (p.codechefRating > 0) "CC ${p.codechefRating}" else "CC --"
            binding.tvCpTitle.text = "$lcPart • $ccPart"
            binding.tvCpSubtitle.text = "Tap to sync or update"
        } else {
            binding.tvCpTitle.text = "Coding Profiles"
            binding.tvCpSubtitle.text = "Sync LeetCode & CodeChef"
        }

        renderSchedulePreview(snap)
        renderTasks(snap)
        renderRecentLogs(snap)
    }

    private fun renderSchedulePreview(snap: DashboardSnapshot) {
        binding.homeScheduleContainer.removeAllViews()
        val ctx = requireContext()
        val dp = resources.displayMetrics.density

        if (snap.scheduleItems.isEmpty()) {
            val empty = TextView(ctx).apply {
                text = "No schedule items yet. Add classes or study blocks in Planner."
                textSize = 13f
                setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_muted))
                setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
            }
            binding.homeScheduleContainer.addView(empty)
            return
        }

        val previewItems = snap.scheduleItems.take(4)
        previewItems.forEachIndexed { idx, item ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (4 * dp).toInt(), 0, (4 * dp).toInt())
            }

            val cb = CheckBox(ctx).apply {
                isChecked = item.isCompleted
                buttonTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.sf_primary))
                setOnCheckedChangeListener { _, checked ->
                    val banner = repository.toggleScheduleItem(item, checked)
                    if (banner.isNotBlank()) showBannerToast(banner)
                }
            }

            val info = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (4 * dp).toInt()
                }
            }

            val tvTitle = TextView(ctx).apply {
                text = item.title
                textSize = 14f
                setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (item.isCompleted) R.color.sf_text_muted else R.color.sf_text_primary
                    )
                )
                if (item.isCompleted) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            }
            val tvMeta = TextView(ctx).apply {
                text = "${item.timeSlot}  •  ${item.tag}"
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_muted))
            }

            info.addView(tvTitle)
            info.addView(tvMeta)
            row.addView(cb)
            row.addView(info)
            binding.homeScheduleContainer.addView(row)

            if (idx < previewItems.lastIndex) {
                binding.homeScheduleContainer.addView(createHairlineDivider())
            }
        }
    }

    private fun renderTasks(snap: DashboardSnapshot) {
        binding.tasksContainer.removeAllViews()
        val ctx = requireContext()
        val dp = resources.displayMetrics.density

        if (snap.tasks.isEmpty()) {
            val empty = TextView(ctx).apply {
                text = "No tasks yet. Tap '+ New Task' to add one."
                textSize = 13f
                setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_muted))
                setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
            }
            binding.tasksContainer.addView(empty)
            return
        }

        snap.tasks.forEachIndexed { idx, task ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (4 * dp).toInt(), 0, (4 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            val cb = CheckBox(ctx).apply {
                isChecked = task.isCompleted
                buttonTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.sf_primary))
                setOnCheckedChangeListener { _, checked ->
                    val banner = repository.toggleTask(task, checked)
                    if (banner.isNotBlank()) showBannerToast(banner)
                }
            }

            val contentCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (4 * dp).toInt()
                }
            }

            val tvTitle = TextView(ctx).apply {
                text = task.title
                textSize = 14f
                setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (task.isCompleted) R.color.sf_text_muted else R.color.sf_text_primary
                    )
                )
                if (task.isCompleted) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            }

            val tvSub = TextView(ctx).apply {
                text = "${task.category}  •  +${task.xpReward} XP"
                textSize = 11f
                setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_muted))
            }

            contentCol.addView(tvTitle)
            contentCol.addView(tvSub)

            val btnDelete = ImageView(ctx).apply {
                setImageResource(R.drawable.ic_close)
                ImageViewCompat.setImageTintList(
                    this,
                    ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.sf_text_subtle))
                )
                val p = (8 * dp).toInt()
                setPadding(p, p, p, p)
                layoutParams = LinearLayout.LayoutParams((32 * dp).toInt(), (32 * dp).toInt())
                setOnClickListener { repository.deleteTask(task.id) }
            }

            row.addView(cb)
            row.addView(contentCol)
            row.addView(btnDelete)
            binding.tasksContainer.addView(row)

            if (idx < snap.tasks.lastIndex) {
                binding.tasksContainer.addView(createHairlineDivider())
            }
        }
    }

    private fun renderRecentLogs(snap: DashboardSnapshot) {
        binding.recentLogsContainer.removeAllViews()
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val logs = snap.activityLogs.take(5)

        if (logs.isEmpty()) {
            val empty = TextView(ctx).apply {
                text = "No activity recorded yet. Complete a task or tap Log Session."
                textSize = 13f
                setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_muted))
            }
            binding.recentLogsContainer.addView(empty)
            return
        }

        logs.forEachIndexed { idx, log ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (4 * dp).toInt(), 0, (4 * dp).toInt())
            }

            val dot = View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams((7 * dp).toInt(), (7 * dp).toInt()).apply {
                    marginEnd = (10 * dp).toInt()
                }
                setBackgroundResource(R.drawable.bg_avatar_monogram)
            }

            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvTitle = TextView(ctx).apply {
                text = log.title
                textSize = 13f
                setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_primary))
            }
            val tvSub = TextView(ctx).apply {
                text = "${log.category}  •  ${log.durationMinutes} min"
                textSize = 11f
                setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_muted))
            }
            col.addView(tvTitle)
            col.addView(tvSub)

            val tvXp = TextView(ctx).apply {
                text = "+${log.xpEarned} XP"
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, R.color.sf_success))
                setTypeface(null, android.graphics.Typeface.BOLD)
            }

            row.addView(dot)
            row.addView(col)
            row.addView(tvXp)
            binding.recentLogsContainer.addView(row)

            if (idx < logs.lastIndex) {
                binding.recentLogsContainer.addView(createHairlineDivider())
            }
        }
    }

    private fun createHairlineDivider(): View {
        val dp = resources.displayMetrics.density
        return View(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (1 * dp).toInt().coerceAtLeast(1)
            ).apply {
                topMargin = (4 * dp).toInt()
                bottomMargin = (4 * dp).toInt()
            }
            setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.sf_divider))
        }
    }

    private fun showAddTaskDialog() {
        val ctx = requireContext()
        val container = UiFormatters.createDialogContainer(ctx)
        val etTitle = UiFormatters.createStyledField(ctx, "Task name (e.g., Solve 3 Binary Search problems)")
        val etCategory = UiFormatters.createStyledField(
            ctx,
            "Category (e.g., DSA, Full-Stack, DBMS)",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        )
        container.addView(etTitle)
        container.addView(etCategory)

        MaterialAlertDialogBuilder(ctx)
            .setTitle("New Study Task")
            .setView(container)
            .setPositiveButton("Add Task") { _, _ ->
                val title = etTitle.text.toString().trim()
                val category = etCategory.text.toString().trim().ifEmpty { "Study" }
                if (title.isNotEmpty()) {
                    repository.addTask(title = title, category = category, xpReward = 15)
                } else {
                    Toast.makeText(ctx, "Please enter a task name", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showLogActivityDialog() {
        val ctx = requireContext()
        val container = UiFormatters.createDialogContainer(ctx)
        val etTitle = UiFormatters.createStyledField(ctx, "Activity (e.g., Built auth API, CodeChef Div 3)")
        val etCategory = UiFormatters.createStyledField(
            ctx,
            "Domain (e.g., Full-Stack, CP, DSA)",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        )
        val etMinutes = UiFormatters.createStyledField(
            ctx,
            "Duration in minutes (e.g., 45)",
            inputType = InputType.TYPE_CLASS_NUMBER
        )
        container.addView(etTitle)
        container.addView(etCategory)
        container.addView(etMinutes)

        MaterialAlertDialogBuilder(ctx)
            .setTitle("Log Study Session")
            .setMessage("Earn XP and keep your daily streak active.")
            .setView(container)
            .setPositiveButton("Save Log") { _, _ ->
                val title = etTitle.text.toString().trim()
                val category = etCategory.text.toString().trim().ifEmpty { "Study" }
                val mins = etMinutes.text.toString().trim().toIntOrNull() ?: 30
                if (title.isNotEmpty()) {
                    val banner = repository.logStudyActivity(title, category, mins)
                    showBannerToast(banner)
                } else {
                    Toast.makeText(ctx, "Enter an activity name", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showBannerToast(msg: String) {
        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
