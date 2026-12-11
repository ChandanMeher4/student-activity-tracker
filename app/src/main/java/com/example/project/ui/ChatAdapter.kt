package com.example.project.ui

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.project.R
import com.example.project.databinding.ItemChatMessageBinding
import com.example.project.model.ChatMessage
import java.util.Locale

class ChatAdapter : RecyclerView.Adapter<ChatAdapter.Holder>() {

    private var messages: List<ChatMessage> = emptyList()

    fun submitList(newMessages: List<ChatMessage>) {
        messages = newMessages
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemChatMessageBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return Holder(binding)
    }

    override fun getItemCount(): Int = messages.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(messages[position])
    }

    inner class Holder(private val b: ItemChatMessageBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(msg: ChatMessage) {
            val ctx = b.root.context
            val bubbleParams = b.chatBubble.layoutParams as LinearLayout.LayoutParams
            if (msg.isUser) {
                b.chatRowRoot.gravity = Gravity.END
                bubbleParams.gravity = Gravity.END
                b.chatBubble.setBackgroundResource(R.drawable.bg_chat_user)
                b.tvChatContent.setTextColor(ContextCompat.getColor(ctx, R.color.white))
                b.tvChatSource.visibility = View.GONE
                b.tvChatContent.text = msg.content
            } else {
                b.chatRowRoot.gravity = Gravity.START
                bubbleParams.gravity = Gravity.START
                b.chatBubble.setBackgroundResource(R.drawable.bg_chat_ai)
                b.tvChatContent.setTextColor(ContextCompat.getColor(ctx, R.color.sf_text_body))
                b.tvChatSource.visibility = if (msg.sourceLabel.isNotBlank()) View.VISIBLE else View.GONE
                b.tvChatSource.text = msg.sourceLabel.uppercase(Locale.getDefault())
                b.tvChatContent.text = UiFormatters.formatAiText(msg.content)
            }
            b.chatBubble.layoutParams = bubbleParams
        }
    }
}
