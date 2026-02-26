package com.android.pagexample

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.pagexample.databinding.ActivityThumbListBinding
import com.android.pagexample.databinding.ItemThumbBinding
import com.bumptech.glide.Glide

class ThumbListActivity : AppCompatActivity() {

    private lateinit var binding: ActivityThumbListBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityThumbListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()
    }

    private fun setupRecyclerView() {
        val thumbFiles = getAssetFiles("thumb")
        val adapter = ThumbAdapter(thumbFiles)
        binding.recyclerView.layoutManager = GridLayoutManager(this, 2)
        binding.recyclerView.adapter = adapter
    }

    private fun getAssetFiles(folder: String): List<String> {
        return try {
            assets.list(folder)?.map { "$folder/$it" } ?: emptyList()
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    class ThumbAdapter(private val items: List<String>) :
        RecyclerView.Adapter<ThumbAdapter.ThumbViewHolder>() {

        class ThumbViewHolder(val binding: ItemThumbBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ThumbViewHolder {
            val binding = ItemThumbBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return ThumbViewHolder(binding)
        }

        override fun onBindViewHolder(holder: ThumbViewHolder, position: Int) {
            val assetPath = items[position]
            val fullPath = "file:///android_asset/$assetPath"
            
            Glide.with(holder.itemView.context)
                .load(fullPath)
                .into(holder.binding.imageView)
        }

        override fun getItemCount(): Int = items.size
    }
}
