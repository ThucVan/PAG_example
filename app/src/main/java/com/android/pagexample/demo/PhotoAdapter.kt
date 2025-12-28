package com.android.pagexample.demo

import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.android.pagexample.databinding.ItemPhotoBinding
import com.bumptech.glide.Glide

class PhotoAdapter : ListAdapter<Uri, PhotoAdapter.ViewHolder>(diffCallback) {

    private var clickPosition = 0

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
            ItemPhotoBinding.inflate(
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

            if (payloads.contains("SELECTION_CHANGED") && binding is ItemPhotoBinding) {

                // CHỈ update checkbox, không động đến Glide
                updateItemUI(binding, position)
                return  // Xử lý xong thì return, không gọi super
            }
        }
        super.onBindViewHolder(holder, position, payloads)
    }

    inner class ViewHolder(val binding: ItemPhotoBinding) : RecyclerView.ViewHolder(binding.root) {
        fun onBind(item: Uri, position: Int) {
            with(binding.imgThumb) {
                Glide.with(context)
                    .load(item)
                    .into(binding.imgThumb)
            }
            updateItemUI(binding, position)
            binding.container.setOnClickListener {
                onItemClickListener?.invoke(item, position)
            }
        }
    }

    private fun updateItemUI(binding: ItemPhotoBinding, layoutPosition: Int) {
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