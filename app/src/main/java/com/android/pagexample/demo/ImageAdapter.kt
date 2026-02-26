package com.android.pagexample.demo

import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isGone
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.android.pagexample.databinding.ItemImageBinding
import com.bumptech.glide.Glide

class ImageAdapter: ListAdapter<ImageModel, ImageAdapter.ViewHolder>(diffCallback) {

    var onItemClickListener: ((ImageModel, Int) -> Unit)? = null
    var onDoneClickListener: ((ImageModel) -> Unit)? = null

    fun updateItem(thumbUri: Uri, position: Int) {
        currentList.getOrNull(position)?.let { item ->
            item.thumbUri = thumbUri
            notifyItemChanged(position)
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolder {
        return ViewHolder(ItemImageBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int
    ) {
        currentList.getOrNull(position)?.let { item ->
            holder.onBind(item, position)
        }
    }


    inner class ViewHolder(private val binding: ItemImageBinding): RecyclerView.ViewHolder(binding.root) {
        fun onBind(item: ImageModel, position: Int) {
            with(binding.imgThumb) {
                Glide.with(context)
                    .load(item.thumbUri)
                    .into(binding.imgThumb)
            }
            binding.tvImage.text = item.id
            binding.tvImage.setOnClickListener {
                onItemClickListener?.invoke(item, position)
            }
            binding.btnDone.setOnClickListener {
                onDoneClickListener?.invoke(item)
            }
        }
    }

    companion object {
        val diffCallback = object : DiffUtil.ItemCallback<ImageModel>() {
            override fun areItemsTheSame(oldItem: ImageModel, newItem: ImageModel): Boolean {
                return oldItem.id == newItem.id
            }

            override fun areContentsTheSame(oldItem: ImageModel, newItem: ImageModel): Boolean {
                return oldItem == newItem
            }
        }
    }
}