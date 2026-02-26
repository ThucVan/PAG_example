package com.android.pagexample

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import com.android.pagexample.databinding.ActivityPreviewBinding
import com.android.pagexample.databinding.ItemPreviewBinding
import com.bumptech.glide.Glide

class PreviewActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPreviewBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPreviewBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupViewPager()
    }

    private fun setupViewPager() {
        val previewFiles = getAssetFiles("preview")
        val adapter = PreviewAdapter(previewFiles)
        binding.viewPager.adapter = adapter
    }

    private fun getAssetFiles(folder: String): List<String> {
        return try {
            assets.list(folder)?.map { "$folder/$it" } ?: emptyList()
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    class PreviewAdapter(private val items: List<String>) :
        RecyclerView.Adapter<PreviewAdapter.PreviewViewHolder>() {

        class PreviewViewHolder(val binding: ItemPreviewBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PreviewViewHolder {
            val binding = ItemPreviewBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return PreviewViewHolder(binding)
        }

        override fun onBindViewHolder(holder: PreviewViewHolder, position: Int) {
            val assetPath = items[position]
            val fullPath = "file:///android_asset/$assetPath"
            
            Glide.with(holder.itemView.context)
                .load(fullPath)
                .into(holder.binding.imageView)
        }

        override fun getItemCount(): Int = items.size
    }
}
