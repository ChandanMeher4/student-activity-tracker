package com.example.project

import android.Manifest
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.widget.ImageViewCompat
import androidx.fragment.app.Fragment
import com.example.project.databinding.ActivityMainBinding
import com.example.project.notifications.NotificationHelper
import com.example.project.ui.HomeFragment
import com.example.project.ui.PlannerFragment
import com.example.project.ui.ProfileFragment
import com.example.project.ui.TutorFragment

class MainActivity : AppCompatActivity() {

    enum class Tab { HOME, PLANNER, TUTOR, PROFILE }

    private lateinit var binding: ActivityMainBinding
    private var currentTab: Tab = Tab.HOME

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission handled gracefully when firing notifications */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.navHome.setOnClickListener { switchTab(Tab.HOME) }
        binding.navPlanner.setOnClickListener { switchTab(Tab.PLANNER) }
        binding.navTutor.setOnClickListener { switchTab(Tab.TUTOR) }
        binding.navProfile.setOnClickListener { switchTab(Tab.PROFILE) }

        if (savedInstanceState == null) {
            val initialTab = parseStartTab(intent) ?: Tab.HOME
            switchTab(initialTab)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !NotificationHelper.hasNotificationPermission(this)
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            currentTab = Tab.entries.getOrElse(savedInstanceState.getInt(KEY_TAB, 0)) { Tab.HOME }
            updateBottomNavStyles(currentTab)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseStartTab(intent)?.let { switchTab(it) }
    }

    private fun parseStartTab(intent: Intent?): Tab? {
        val raw = intent?.getStringExtra(EXTRA_START_TAB) ?: return null
        return Tab.entries.firstOrNull { it.name == raw }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TAB, currentTab.ordinal)
    }

    fun switchTab(tab: Tab) {
        currentTab = tab
        val fragment: Fragment = when (tab) {
            Tab.HOME -> HomeFragment()
            Tab.PLANNER -> PlannerFragment()
            Tab.TUTOR -> TutorFragment()
            Tab.PROFILE -> ProfileFragment()
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
        updateBottomNavStyles(tab)
    }

    private fun updateBottomNavStyles(active: Tab) {
        data class NavSlot(
            val tab: Tab,
            val pill: FrameLayout,
            val icon: ImageView,
            val label: TextView
        )

        val slots = listOf(
            NavSlot(Tab.HOME, binding.navHomePill, binding.navHomeIcon, binding.navHomeLabel),
            NavSlot(Tab.PLANNER, binding.navPlannerPill, binding.navPlannerIcon, binding.navPlannerLabel),
            NavSlot(Tab.TUTOR, binding.navTutorPill, binding.navTutorIcon, binding.navTutorLabel),
            NavSlot(Tab.PROFILE, binding.navProfilePill, binding.navProfileIcon, binding.navProfileLabel)
        )

        val activeColor = ContextCompat.getColor(this, R.color.sf_primary)
        val mutedColor = ContextCompat.getColor(this, R.color.sf_text_muted)

        slots.forEach { slot ->
            val selected = slot.tab == active
            if (selected) {
                slot.pill.setBackgroundResource(R.drawable.bg_nav_active_pill)
            } else {
                slot.pill.background = null
            }
            val color = if (selected) activeColor else mutedColor
            ImageViewCompat.setImageTintList(slot.icon, ColorStateList.valueOf(color))
            slot.label.setTextColor(color)
            slot.label.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    companion object {
        const val EXTRA_START_TAB = "start_tab"
        private const val KEY_TAB = "active_tab"
    }
}
