
package com.example.project

import android.os.Bundle
import android.graphics.Color
import android.content.res.ColorStateList
import android.widget.*
import android.view.View
import android.view.ViewGroup
import android.view.Gravity
import android.text.InputType
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AlertDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tasksContainer: LinearLayout
    private lateinit var tvCompletedCount: TextView
    private lateinit var tvTotalCount: TextView
    private lateinit var progressBar: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tasksContainer = findViewById(R.id.tasksContainer)
        tvCompletedCount = findViewById(R.id.tvCompletedCount)
        tvTotalCount = findViewById(R.id.tvTotalCount)
        progressBar = findViewById(R.id.progressBar)

        // Display current date
        val dateFormat = SimpleDateFormat(
            "EEEE, dd MMMM yyyy",
            Locale.getDefault()
        )

        findViewById<TextView>(R.id.tvDate).text =
            dateFormat.format(Date()).uppercase(Locale.getDefault())

        // Update progress when a task is checked
        for (i in 0 until tasksContainer.childCount) {
            val child = tasksContainer.getChildAt(i)

            if (child is CheckBox) {
                child.setOnCheckedChangeListener { _, _ ->
                    updateProgress()
                }
            }
        }

        updateProgress()

        // Add Task button
        findViewById<TextView>(R.id.btnAddTask).setOnClickListener {
            showAddTaskDialog()
        }

        // Bottom navigation
        findViewById<TextView>(R.id.navHome).setOnClickListener {
            Toast.makeText(this, "Home", Toast.LENGTH_SHORT).show()
        }

        findViewById<TextView>(R.id.navSchedule).setOnClickListener {
            Toast.makeText(this, "Your study schedule", Toast.LENGTH_SHORT).show()
        }

        findViewById<TextView>(R.id.navTasks).setOnClickListener {
            Toast.makeText(this, "Your tasks are below", Toast.LENGTH_SHORT).show()
        }

        findViewById<TextView>(R.id.navProfile).setOnClickListener {
            Toast.makeText(this, "Student Profile", Toast.LENGTH_SHORT).show()
        }
    }

    // Add new task popup
    private fun showAddTaskDialog() {

        val input = EditText(this)

        input.hint = "Enter your task"
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.setSingleLine(true)

        val padding = (16 * resources.displayMetrics.density).toInt()
        input.setPadding(padding, padding, padding, padding)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Add New Task")
            .setMessage("What do you need to study?")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->

                val taskName = input.text.toString().trim()

                if (taskName.isNotEmpty()) {
                    addTask(taskName)
                } else {
                    Toast.makeText(
                        this,
                        "Please enter a task name",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .create()

        dialog.show()
    }

    // Create a new checkbox
    private fun addTask(taskName: String) {

        val checkBox = CheckBox(this)

        checkBox.text = taskName
        checkBox.textSize = 14f
        checkBox.setTextColor(Color.parseColor("#35334B"))
        checkBox.buttonTintList = ColorStateList.valueOf(
            Color.parseColor("#7567E8")
        )

        val padding = (8 * resources.displayMetrics.density).toInt()
        checkBox.setPadding(padding, padding, padding, padding)

        checkBox.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        checkBox.setOnCheckedChangeListener { _, _ ->
            updateProgress()
        }

        tasksContainer.addView(checkBox)

        updateProgress()

        Toast.makeText(
            this,
            "Task added successfully!",
            Toast.LENGTH_SHORT
        ).show()
    }

    // Calculate completed tasks and progress
    private fun updateProgress() {

        var completed = 0
        var total = 0

        for (i in 0 until tasksContainer.childCount) {

            val child = tasksContainer.getChildAt(i)

            if (child is CheckBox) {

                total++

                if (child.isChecked) {
                    completed++
                }
            }
        }

        tvCompletedCount.text = completed.toString()
        tvTotalCount.text = total.toString()

        val percentage = if (total > 0) {
            (completed * 100) / total
        } else {
            0
        }

        progressBar.progress = percentage
    }
}
