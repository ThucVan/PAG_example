package com.android.pagexample

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import com.android.pagexample.databinding.ActivityDetailBinding
import com.android.pagexample.databinding.ItemDetailBinding
import org.libpag.PAGComposition
import org.libpag.PAGFile
import org.libpag.PAGTimeStretchMode

class DetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDetailBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupViewPager()
    }

    private fun setupViewPager() {
        val detailFiles = getAssetFiles("detail/video")
        val adapter = DetailAdapter(detailFiles)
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

    class DetailAdapter(private val items: List<String>) :
        RecyclerView.Adapter<DetailAdapter.DetailViewHolder>() {

        class DetailViewHolder(val binding: ItemDetailBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DetailViewHolder {
            val binding = ItemDetailBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return DetailViewHolder(binding)
        }

        override fun onBindViewHolder(holder: DetailViewHolder, position: Int) {
            val assetPath = items[position]
             
            // PAGFile.Load takes path relative to assets root.
            val pagFile = PAGFile.Load(holder.itemView.context.assets, assetPath)
            
            if (pagFile != null) {
                 val pagComposition = PAGComposition.Make(pagFile.width(), pagFile.height())
                 pagFile.setTimeStretchMode(PAGTimeStretchMode.None)
                 pagComposition.addLayer(pagFile)
                 
                 holder.binding.pagView.composition = pagComposition
                 holder.binding.pagView.setRepeatCount(0) // Play once as per demo
                 holder.binding.pagView.play()
            }
        }
        
        override fun onViewRecycled(holder: DetailViewHolder) {
            super.onViewRecycled(holder)
            holder.binding.pagView.stop()
            holder.binding.pagView.freeCache()
        }

        override fun getItemCount(): Int = items.size
    }
}
