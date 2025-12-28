package com.android.pagexample.demo

import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.android.pagexample.databinding.ItemAudioBinding

class AudioAdapter : ListAdapter<Uri, AudioAdapter.ViewHolder>(diffCallback) {

    private var clickPosition = -1

    var onItemClickListener: ((Uri, Int) -> Unit)? = null

    fun setPositionClick(position: Int) {
        if (position < 0 || position >= currentList.size) return

        val oldPosition = clickPosition
        clickPosition = position

        // Chỉ notify 2 item thay đổi: item cũ và item mới
        notifyItemChanged(oldPosition, "SELECTION_CHANGED")
        notifyItemChanged(clickPosition, "SELECTION_CHANGED")
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolder {
        return ViewHolder(
            ItemAudioBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
        )
    }

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int
    ) {
        currentList.getOrNull(position)?.let { item ->
            holder.onBind(item, position)
        }
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int, payloads: List<Any?>) {
        if (payloads.isNotEmpty()) {
            val binding = holder.binding

            if (payloads.contains("SELECTION_CHANGED")) {
                // CHỈ update checkbox, không động đến Glide
                updateItemUI(binding, position)
                return  // Xử lý xong thì return, không gọi super
            }
        }
        super.onBindViewHolder(holder, position, payloads)
    }

    inner class ViewHolder(val binding: ItemAudioBinding) : RecyclerView.ViewHolder(binding.root) {
        fun onBind(item: Uri, position: Int) {
            binding.tvName.text = item.toString()
            updateItemUI(binding, position)

            binding.tvName.setOnClickListener {
                onItemClickListener?.invoke(item, position)
            }
        }
    }

    private fun updateItemUI(binding: ItemAudioBinding, layoutPosition: Int) {
        binding.viewSelected.isVisible = clickPosition == layoutPosition
    }

    companion object {
        val diffCallback = object : DiffUtil.ItemCallback<Uri>() {
            override fun areItemsTheSame(oldItem: Uri, newItem: Uri): Boolean {
                return oldItem == newItem
            }

            override fun areContentsTheSame(oldItem: Uri, newItem: Uri): Boolean {
                return oldItem == newItem
            }
        }
    }
}