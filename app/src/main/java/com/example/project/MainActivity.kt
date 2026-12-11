package com.example.project

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import com.example.project.databinding.ActivityMainBinding
import com.example.project.ui.HomeFragment
import com.example.project.ui.PlannerFragment
import com.example.project.ui.ProfileFragment
import com.example.project.ui.TutorFragment

class MainActivity : AppCompatActivity() {

    enum class Tab { HOME, PLANNER, TUTOR, PROFILE }

    private lateinit var binding: ActivityMainBinding
    private var currentTab: Tab = Tab.HOME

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
        val tabs = listOf(
            binding.navHome to (active == Tab.HOME),
            binding.navPlanner to (active == Tab.PLANNER),
            binding.navTutor to (active == Tab.TUTOR),
            binding.navProfile to (active == Tab.PROFILE)
        )
        tabs.forEach { (view, isSelected) ->
            view.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (isSelected) R.color.sf_primary else R.color.sf_text_muted
                )
            )
            view.setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    companion object {
        const val EXTRA_START_TAB = "start_tab"
        private const val KEY_TAB = "active_tab"
    }
}
