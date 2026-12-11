package com.example.project.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.project.R
import com.example.project.databinding.ItemAssignmentBinding
import com.example.project.databinding.ItemScheduleBinding
import com.example.project.model.AssignmentItem
import com.example.project.model.AssignmentStatus
import com.example.project.model.ScheduleItem

class AssignmentAdapter(
    private val onCycleStatus: (AssignmentItem) -> Unit,
    private val onAnalyzeAi: (AssignmentItem) -> Unit,
    private val onDelete: (AssignmentItem) -> Unit
) : RecyclerView.Adapter<AssignmentAdapter.Holder>() {

    private var items: List<AssignmentItem> = emptyList()

    fun submitList(newItems: List<AssignmentItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemAssignmentBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return Holder(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position])
    }

    inner class Holder(private val b: ItemAssignmentBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: AssignmentItem) {
            val ctx = b.root.context
            b.tvAssignmentSubject.text = item.subject
            b.tvAssignmentDue.text = "Due: ${item.dueDate}"
            b.tvAssignmentTitle.text = item.title
            b.tvAssignmentDescription.text =
                item.description.ifBlank { "No description added." }
            b.btnCycleStatus.text = item.status.label

            when (item.status) {
                AssignmentStatus.PENDING -> {
                    b.btnCycleStatus.setBackgroundResource(R.drawable.bg_pill_streak)
                    b.btnCycleStatus.setTextColor(ContextCompat.getColor(ctx, R.color.sf_streak_orange))
                }
                AssignmentStatus.IN_PROGRESS -> {
                    b.btnCycleStatus.setBackgroundResource(R.drawable.bg_pill_xp)
                    b.btnCycleStatus.setTextColor(ContextCompat.getColor(ctx, R.color.sf_primary))
                }
                AssignmentStatus.SUBMITTED -> {
                    b.btnCycleStatus.setBackgroundResource(R.drawable.bg_pill_freeze)
                    b.btnCycleStatus.setTextColor(ContextCompat.getColor(ctx, R.color.sf_success))
                }
            }

            if (item.aiPlan.isNotBlank()) {
                b.tvAssignmentAiPlan.visibility = View.VISIBLE
                b.tvAssignmentAiPlan.text = "AI Action Plan:\n${item.aiPlan}"
                b.btnAnalyzeAssignment.text = "🤖 Re-Analyze"
            } else {
                b.tvAssignmentAiPlan.visibility = View.GONE
                b.btnAnalyzeAssignment.text = "🤖 Analyze with AI"
            }

            b.btnCycleStatus.setOnClickListener { onCycleStatus(item) }
            b.btnAnalyzeAssignment.setOnClickListener { onAnalyzeAi(item) }
            b.btnDeleteAssignment.setOnClickListener { onDelete(item) }
        }
    }
}

class ScheduleAdapter(
    private val onToggle: (ScheduleItem, Boolean) -> Unit,
    private val onDelete: (ScheduleItem) -> Unit
) : RecyclerView.Adapter<ScheduleAdapter.Holder>() {

    private var items: List<ScheduleItem> = emptyList()

    fun submitList(newItems: List<ScheduleItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemScheduleBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return Holder(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position])
    }

    inner class Holder(private val b: ItemScheduleBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: ScheduleItem) {
            b.cbScheduleDone.setOnCheckedChangeListener(null)
            b.cbScheduleDone.isChecked = item.isCompleted
            b.tvScheduleTime.text = "${item.timeSlot}  •  ${item.tag}"
            b.tvScheduleTitle.text = item.title

            b.cbScheduleDone.setOnCheckedChangeListener { _, checked ->
                onToggle(item, checked)
            }
            b.btnDeleteSchedule.setOnClickListener { onDelete(item) }
        }
    }
}
