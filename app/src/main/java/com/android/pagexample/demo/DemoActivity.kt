package com.android.pagexample.demo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.media.MediaCodec
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.android.pagexample.R
import com.android.pagexample.databinding.ActivityDemoBinding
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.libpag.PAGComposition
import org.libpag.PAGFile
import org.libpag.PAGImage
import org.libpag.PAGPlayer
import org.libpag.PAGTimeStretchMode
import java.io.File

@AndroidEntryPoint
class DemoActivity : AppCompatActivity(), OnImportListener {

    private var binding: ActivityDemoBinding? = null

    private val viewModel by viewModels<ExportViewModel>()

    private val imageAdapter = ImageAdapter()
    private var image: ImageModel? = null
    private var pagFile: PAGFile? = null
    private var audioUri = Uri.EMPTY
    private var position = -1

    private val mediaPlayer = MediaPlayer()

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {

        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityDemoBinding.inflate(layoutInflater)
        setContentView(binding?.root)

        initPAGView()
        initAdapter()
        initListener()
        observeData()
    }

    private fun initPAGView() {
        pagFile = PAGFile.Load(assets, "detail/video/capcut 2.pag")
        pagFile?.let { pagFile ->
            val pagComposition = PAGComposition.Make(pagFile.width(), pagFile.height())
            pagFile.setTimeStretchMode(PAGTimeStretchMode.None)
            pagComposition.addLayer(pagFile)
            binding?.pagView?.composition = pagComposition
            binding?.pagView?.setRepeatCount(0)
            binding?.pagView?.play()
            val data = mutableListOf<ImageModel>()
            val apiDocs = readAssetToListTrim(this, "detail/text/Capcut Film 2.txt")
            for (i in pagFile.numImages() - 1 downTo 0 ) {
                val id = "img_$i"
                if (apiDocs.contains(id)) {
                    data.add(ImageModel(Uri.EMPTY, id, i))
                }
            }
            imageAdapter.submitList(data)


            Log.d(TAG, "audioBytes: ${pagFile.audioBytes()}")
            Log.d(TAG, "audioMarkers: ${pagFile.audioMarkers()}")
        }
    }

    private fun initAdapter() {
        binding?.rcvImage?.adapter = imageAdapter
        binding?.rcvImage?.addItemDecoration(
            resources.getDimensionPixelOffset(R.dimen.size_0),
            resources.getDimensionPixelOffset(R.dimen.size_0),
            resources.getDimensionPixelOffset(R.dimen.size_0),
            resources.getDimensionPixelOffset(R.dimen.size_10)
        )
    }

    private fun initListener() {
        onClickBtnExport()
        onClickBtnImportAudio()
        onClickItemFrame()
    }

    private fun onClickBtnExport() {
        binding?.btnExport?.setOnClickListener {
            pagFile?.let { pagFile ->
                viewModel.exportMp4(pagFile, audioUri)
            }
        }
    }

    private fun onClickBtnImportAudio() {
        binding?.btnImportAudio?.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    AudioBottomSheet().show(supportFragmentManager, "AudioBottomSheet")
                } else {
                    requestPermissionLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO)
                }
            } else {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
                    AudioBottomSheet().show(supportFragmentManager, "AudioBottomSheet")
                } else {
                    requestPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
            }
        }
    }

    private fun onClickItemFrame() {
        imageAdapter.onItemClickListener = { item, position ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED) {
                    this.image = item
                    this.position = position
                    ImageBottomSheet().show(supportFragmentManager, "ImageBottomSheet")
                } else {
                    requestPermissionLauncher.launch(Manifest.permission.READ_MEDIA_IMAGES)
                }
            } else {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
                    this.image = item
                    this.position = position
                    ImageBottomSheet().show(supportFragmentManager, "ImageBottomSheet")
                } else {
                    requestPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
            }
        }
        imageAdapter.onDoneClickListener = { item ->
            if (!(pagFile == null || binding?.pagView == null || pagFile!!.numImages() <= 0)) {
                Glide.with(this)
                    .asBitmap()
                    .load(item.thumbUri)
                    .into(object : CustomTarget<Bitmap>() {

                        override fun onResourceReady(
                            resource: Bitmap,
                            transition: Transition<in Bitmap>?
                        ) {
                            Log.d(TAG, "onResourceReady: $resource")
                            pagFile?.replaceImage(item.position, PAGImage.FromBitmap(resource))
                            // resource chính là Bitmap
                        }

                        override fun onLoadCleared(onLoadCleared: Drawable?) {
                            Log.d(TAG, "onLoadCleared: $onLoadCleared")
                            // cleanup nếu cần
                        }
                    })
            }
        }
    }

    private fun observeData() {
        this.lifecycleScope.launch {
            this@DemoActivity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.exportChannel.collect { result ->
                        Log.d(TAG, "exportChannel: $result")
                        val file = File(result)
                        if (!file.exists()) {
                            Log.e("Player", "File không tồn tại: ${file.absolutePath}")
                            return@collect
                        }
                        mediaPlayer.pause()
                        // Khởi tạo player
                        val player = ExoPlayer.Builder(this@DemoActivity).build()
                        binding?.playerView?.isVisible = true
                        binding?.playerView?.player = player

                        // Tạo MediaItem từ URI của file
                        val mediaItem = MediaItem.fromUri(File(result).toURI().toString())
                        player.setMediaItem(mediaItem)

                        player.prepare()
                        player.playWhenReady = true
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        binding = null
    }

    override fun onImportImage(uri: Uri) {
        imageAdapter.updateItem(uri, position)
    }

    override fun onImportAudio(uri: Uri) {
        mediaPlayer.apply {
            reset() // BẮT BUỘC
            setAudioStreamType(AudioManager.STREAM_MUSIC)
            setDataSource(this@DemoActivity, uri)
            isLooping = true
            setOnPreparedListener {
                start()
            }
            prepareAsync()
        }
        binding?.tvAudio?.text = uri.toString()
        this.audioUri = uri
    }

    fun readAssetToListTrim(context: Context, fileName: String): List<String> {
        return context.assets.open(fileName).bufferedReader().useLines { lines ->
            lines.map { it.trim() }.filter { it.isNotEmpty() }.toList()
        }
    }


    companion object {
        const val TAG = "DemoActivity"
        const val VERBOSE: Boolean = true
        const val FRAME_RATE: Int = 30
        const val MIME_TYPE: String = "video/avc"
        const val IFRAME_INTERVAL: Int = 10
        val OUTPUT_DIR: File? = Environment.getExternalStorageDirectory()
    }
}