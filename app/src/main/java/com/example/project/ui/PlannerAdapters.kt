package com.example.project.ui

import android.graphics.Paint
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
            b.tvAssignmentDue.text = "Due ${item.dueDate}"
            b.tvAssignmentTitle.text = item.title
            b.tvAssignmentDescription.text =
                item.description.ifBlank { "No description added." }
            b.btnCycleStatus.text = item.status.label

            when (item.status) {
                AssignmentStatus.PENDING -> {
                    b.btnCycleStatus.setBackgroundResource(R.drawable.bg_pill_warning)
                    b.btnCycleStatus.setTextColor(ContextCompat.getColor(ctx, R.color.sf_warning))
                }
                AssignmentStatus.IN_PROGRESS -> {
                    b.btnCycleStatus.setBackgroundResource(R.drawable.bg_pill_xp)
                    b.btnCycleStatus.setTextColor(ContextCompat.getColor(ctx, R.color.sf_primary))
                }
                AssignmentStatus.SUBMITTED -> {
                    b.btnCycleStatus.setBackgroundResource(R.drawable.bg_pill_success)
                    b.btnCycleStatus.setTextColor(ContextCompat.getColor(ctx, R.color.sf_success))
                }
            }

            if (item.aiPlan.isNotBlank()) {
                b.layoutAssignmentAiPlan.visibility = View.VISIBLE
                b.tvAssignmentAiPlan.text = UiFormatters.formatAiText(item.aiPlan)
                b.tvAnalyzeBtnLabel.text = "Re-analyze"
            } else {
                b.layoutAssignmentAiPlan.visibility = View.GONE
                b.tvAnalyzeBtnLabel.text = "Analyze Plan"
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
            val ctx = b.root.context
            b.cbScheduleDone.setOnCheckedChangeListener(null)
            b.cbScheduleDone.isChecked = item.isCompleted
            b.tvScheduleTime.text = "${item.timeSlot}  •  ${item.tag}"
            b.tvScheduleTitle.text = item.title
            b.tvScheduleTitle.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (item.isCompleted) R.color.sf_text_muted else R.color.sf_text_primary
                )
            )
            b.tvScheduleTitle.paintFlags = if (item.isCompleted) {
                b.tvScheduleTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            } else {
                b.tvScheduleTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            }

            b.cbScheduleDone.setOnCheckedChangeListener { _, checked ->
                onToggle(item, checked)
            }
            b.btnDeleteSchedule.setOnClickListener { onDelete(item) }
        }
    }
}
