package com.android.pagexample.demo

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaCodec
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Log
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
import org.libpag.PAGTextLayer
import org.libpag.PAGImageLayer
import org.libpag.PAGView
import android.view.ScaleGestureDetector
import android.view.View
import android.view.LayoutInflater
import android.widget.EditText
import android.app.AlertDialog
import android.text.Editable
import android.text.TextWatcher
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.view.Choreographer
import java.io.File

@AndroidEntryPoint
class DemoActivity : AppCompatActivity(), OnImportListener {

    private var binding: ActivityDemoBinding? = null

    private val viewModel by viewModels<ExportViewModel>()

    private val imageAdapter = ImageAdapter()
    private val loadedTemplates = mutableListOf<PAGFile>()
    private var image: ImageModel? = null
    private var pagFile: PAGFile? = null
    private var audioUri = Uri.EMPTY
    private var position = -1

    private val mediaPlayer = MediaPlayer()

    private val pickImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let { addImageLayer(it) }
        }

    private val pickGifLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let { addGifLayer(it) }
        }

    private val pickImageReplacementLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let { uri ->
                layerToReplace?.let { layer ->
                    replaceImageInLayer(uri, layer)
                }
            }
        }

    private val pickGlobalReplaceLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let { globalReplaceImage(it) }
        }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {

        }
    }

    private var selectedLayer: org.libpag.PAGLayer? = null
    private val inverseViewMatrix = android.graphics.Matrix()
    private val currentLayerMatrix = android.graphics.Matrix()
    private val touchPoints = FloatArray(2)
    private var lastX = 0f
    private var lastY = 0f
    private var pivotX = 0f
    private var pivotY = 0f
    private var isZooming = false
    private lateinit var scaleGestureDetector: ScaleGestureDetector

    data class TextOptions(var text: String, var textSize: Float, var color: Int, var fontName: String = "Default", val id: String = "text_params_${System.currentTimeMillis()}")
    private val userAddedLayers = ArrayList<org.libpag.PAGLayer>()
    private val userAddedOptions = ArrayList<TextOptions?>()
    private var layerToReplace: PAGImageLayer? = null

    private inner class GifAnimation(
        val movie: android.graphics.Movie,
        val bitmap: Bitmap,
        val canvas: android.graphics.Canvas,
        val layer: PAGImageLayer,
        var startTime: Long = -1,
        var lastRelTime: Int = -1
    )
    private val gifAnimations = mutableListOf<GifAnimation>()
    private var isAnimating = false
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (gifAnimations.isEmpty()) {
                isAnimating = false
                return
            }

            val currentTime = System.currentTimeMillis()
            var needsFlush = false
            
            var i = 0
            while (i < gifAnimations.size) {
                val anim = gifAnimations[i]
                if (anim.layer.parent() == null) {
                    gifAnimations.removeAt(i)
                    continue
                }

                if (anim.startTime == -1L) anim.startTime = currentTime
                val relTime = ((currentTime - anim.startTime) % anim.movie.duration()).toInt()

                if (relTime != anim.lastRelTime) {
                    anim.movie.setTime(relTime)
                    anim.bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
                    anim.movie.draw(anim.canvas, 0f, 0f)

                    val pagImage = PAGImage.FromBitmap(anim.bitmap)
                    anim.layer.replaceImage(pagImage)
                    pagImage.release()

                    anim.lastRelTime = relTime
                    needsFlush = true
                }
                i++
            }

            if (needsFlush) {
                binding?.pagView?.flush()
            }

            if (isAnimating) {
                Choreographer.getInstance().postFrameCallback(this)
            }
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
        pagFile = PAGFile.Load(assets, "test_1.pag") // Root background
        pagFile?.let { pagFile ->
            pagFile.setTimeStretchMode(PAGTimeStretchMode.None)
            binding?.pagView?.composition = pagFile
            binding?.pagView?.setRepeatCount(0)
            binding?.pagView?.play()
            
            userAddedLayers.clear()
            userAddedOptions.clear()
//            val data = mutableListOf<ImageModel>()
//            val apiDocs = readAssetToListTrim(this, "detail/text/Capcut Film 2.txt")
//            for (i in pagFile.numImages() - 1 downTo 0 ) {
//                val id = "img_$i"
//                if (apiDocs.contains(id)) {
//                    data.add(ImageModel(Uri.EMPTY, id, i))
//                }
//            }
//            imageAdapter.submitList(data)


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

    private fun logLayerTree(layer: org.libpag.PAGLayer, depth: Int) {
        val indent = "  ".repeat(depth)
        Log.d(
            TAG,
            "${indent}Layer: ${layer.layerName()}, Type: ${layer.layerType()}, Class: ${layer::class.java.simpleName}"
        )
        if (layer is org.libpag.PAGComposition) {
            for (i in 0 until layer.numChildren()) {
                logLayerTree(layer.getLayerAt(i), depth + 1)
            }
        }
    }

    private fun findTextLayer(layer: org.libpag.PAGLayer): org.libpag.PAGTextLayer? {
        if (layer is org.libpag.PAGTextLayer) return layer
        if (layer is org.libpag.PAGComposition) {
            for (i in 0 until layer.numChildren()) {
                val found = findTextLayer(layer.getLayerAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun initListener() {
        onClickBtnExport()
        onClickBtnExportGif()
        onClickBtnImportAudio()
        onClickItemFrame()
        initPAGViewClick()
        initToolbarListeners()
        initSelectionOverlay()
    }

    private fun initSelectionOverlay() {
        binding?.selectionOverlay?.onDeleteClickListener = {
            selectedLayer?.let { layer ->
                val root = binding?.pagView?.composition as? PAGComposition
                
                // Also remove from GIF registry if it's a GIF
                val iGif = gifAnimations.indexOfFirst { it.layer.equals(layer) }
                if (iGif != -1) gifAnimations.removeAt(iGif)
                
                // Update user tracking
                var removedFromUserList = false
                for (i in userAddedLayers.indices) {
                    if (layer.equals(userAddedLayers[i])) {
                        userAddedLayers.removeAt(i)
                        userAddedOptions.removeAt(i)
                        removedFromUserList = true
                        break
                    }
                }
                
                // Remove from composition
                root?.removeLayer(layer)
                
                selectedLayer = null
                binding?.selectionOverlay?.updateSelection(null, android.graphics.Matrix())
                binding?.pagView?.flush()
            }
        }
        binding?.selectionOverlay?.onEditClickListener = {
            selectedLayer?.let { layer ->
                if (layer is PAGTextLayer) {
                    showEditDialog(layer, binding?.pagView!!)
                } else {
                    // Check simulated text
                    val selectable = findSelectableLayer(layer)
                    var matchedOptions: TextOptions? = null

                    if (selectable != null) {
                        for (i in userAddedLayers.indices) {
                            if (selectable.equals(userAddedLayers[i])) {
                                matchedOptions = userAddedOptions.getOrNull(i)
                                break
                            }
                        }
                    }

                    if (matchedOptions != null && selectable is PAGImageLayer) {
                        showEditDialogForBitmapText(selectable, matchedOptions, binding?.pagView!!)
                    } else if (selectable is PAGImageLayer && (selectable.layerName()?.contains("image_") == true)) {
                        layerToReplace = selectable
                        pickImageReplacementLauncher.launch("image/*")
                    }
                }
            }
        }
    }

    private fun findSelectableLayer(layer: org.libpag.PAGLayer?): org.libpag.PAGLayer? {
        if (layer == null) return null
        var current = layer
        var selectableTemplateItem: org.libpag.PAGLayer? = null
        
        while (current != null) {
            // Check if this ancestor is a root-level user-added component
            for (i in userAddedLayers.indices) {
                if (current.equals(userAddedLayers[i])) return current
            }
            
            // Collect named template layers as we climb
            val name = current.layerName() ?: ""
            if (name.contains("image_") || name.contains("text_")) {
                selectableTemplateItem = current
            }
            
            val parent = current.parent()
            if (parent == null || parent.equals(current)) break
            current = parent
        }
        return selectableTemplateItem
    }

    private fun isLayerEditable(layer: org.libpag.PAGLayer?): Boolean {
        val selectable = findSelectableLayer(layer) ?: return false
        
        // Check if it's a user-added text layer
        for (i in userAddedLayers.indices) {
            if (selectable.equals(userAddedLayers[i])) {
                return userAddedOptions.getOrNull(i) != null
            }
        }
        
        val name = selectable.layerName() ?: ""
        return selectable is PAGTextLayer || name.contains("text_") || name.contains("image_")
    }

    private fun replaceImageInLayer(uri: Uri, layer: PAGImageLayer) {
        Glide.with(this)
            .asBitmap()
            .load(uri)
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    val pagImage = PAGImage.FromBitmap(resource)
                    layer.replaceImage(pagImage)
                    binding?.pagView?.flush()
                    Toast.makeText(this@DemoActivity, "Image Replaced", Toast.LENGTH_SHORT).show()
                }
                override fun onLoadCleared(placeholder: Drawable?) {}
            })
    }

    private fun isLayerSelectable(layer: org.libpag.PAGLayer?): Boolean {
        return findSelectableLayer(layer) != null
    }

    private fun showEditDialog(layer: PAGTextLayer, pagView: PAGView) {
        val dialogView =
            android.view.LayoutInflater.from(this).inflate(R.layout.dialog_edit_text_custom, null)
        val etContent = dialogView.findViewById<EditText>(R.id.et_content)
        val sbSize = dialogView.findViewById<android.widget.SeekBar>(R.id.sb_size)
        val spinnerFont = dialogView.findViewById<android.widget.Spinner>(R.id.spinner_font)

        etContent.setText(layer.text())
        sbSize.progress = layer.fontSize().toInt()

        val fonts = arrayOf("Default", "Sans-Serif", "Serif", "Monospace")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, fonts)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerFont.adapter = adapter

        val colors = intArrayOf(
            Color.WHITE,
            Color.BLACK,
            Color.RED,
            Color.BLUE,
            Color.GREEN,
            Color.YELLOW
        )
        var selectedColor = layer.fillColor()

        val dialog = AlertDialog.Builder(this)
            .setTitle("Customize Text")
            .setView(dialogView)
            .setPositiveButton("Apply") { _, _ ->
                layer.setText(etContent.text.toString())
                layer.setFontSize(sbSize.progress.toFloat())
                layer.setFillColor(selectedColor)

                val fontName = spinnerFont.selectedItem.toString()
                if (fontName != "Default") {
                    layer.setFont(org.libpag.PAGFont(fontName.lowercase(), ""))
                }

                pagView.flush()
            }
            .setNegativeButton("Cancel", null)
            .create()

        // Setup color buttons (if present in XML)
        dialogView.findViewById<android.view.View>(R.id.color_red)
            ?.setOnClickListener { selectedColor = android.graphics.Color.RED }
        dialogView.findViewById<android.view.View>(R.id.color_blue)
            ?.setOnClickListener { selectedColor = android.graphics.Color.BLUE }
        dialogView.findViewById<android.view.View>(R.id.color_white)
            ?.setOnClickListener { selectedColor = android.graphics.Color.WHITE }

        dialog.show()
    }

    private fun initToolbarListeners() {
        binding?.btnAddText?.setOnClickListener { addTextLayer() }
        binding?.btnAddSticker?.setOnClickListener { addStickerLayer() }
        binding?.btnAddImage?.setOnClickListener { pickImageLauncher.launch("image/*") }
        binding?.btnAddGif?.setOnClickListener { pickGifLauncher.launch("image/gif") }
        binding?.btnReplaceImage?.setOnClickListener { pickGlobalReplaceLauncher.launch("image/*") }
    }

    private fun addTextLayer() {
        val pagView = binding?.pagView ?: return
        val composition = pagView.composition as? PAGComposition ?: return

        val defaultText = "Hello World"
        val options = TextOptions(defaultText, 80f, Color.WHITE)

        val newLayer = createTextBitmapLayer(options, composition) ?: return
        
        // Center it
        val bounds = newLayer.getBounds()
        newLayer.setMatrix(android.graphics.Matrix().apply {
            postTranslate(
                composition.width() / 2f - bounds.width() / 2f,
                composition.height() / 2f - bounds.height() / 2f
            )
        })

        composition.addLayer(newLayer)
        userAddedLayers.add(newLayer)
        userAddedOptions.add(options)
        pagView.composition = composition
        pagView.flush()

        showEditDialogForBitmapText(newLayer, options, pagView)
    }

    private fun createTextBitmapLayer(options: TextOptions, composition: org.libpag.PAGComposition): PAGImageLayer? {
        val paint = android.graphics.Paint().apply {
            color = options.color
            textSize = options.textSize
            isAntiAlias = true
            style = android.graphics.Paint.Style.FILL
            typeface = when (options.fontName) {
                "Serif" -> android.graphics.Typeface.SERIF
                "Monospace" -> android.graphics.Typeface.MONOSPACE
                "Sans-Serif" -> android.graphics.Typeface.SANS_SERIF
                else -> android.graphics.Typeface.DEFAULT
            }
        }

        val textBounds = android.graphics.Rect()
        paint.getTextBounds(options.text, 0, options.text.length, textBounds)
        val padding = 20
        var width = textBounds.width() + padding * 2
        var height = textBounds.height() + padding * 2

        if (width <= 0) width = 100
        if (height <= 0) height = 100

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val fontMetrics = paint.fontMetrics
        val textY = height / 2f - (fontMetrics.descent + fontMetrics.ascent) / 2f
        
        paint.textAlign = android.graphics.Paint.Align.CENTER
        canvas.drawText(options.text, width / 2f, textY, paint)

        val pagImage = PAGImage.FromBitmap(bitmap)
        val duration = composition.duration().let { if(it > 0) it else 10000000 }
        val imageLayer = PAGImageLayer.Make(width, height, duration)
        imageLayer?.setImage(pagImage)
        return imageLayer
    }

    private fun showEditDialogForBitmapText(layer: PAGImageLayer, options: TextOptions, pagView: PAGView) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_text_custom, null)
        val etContent = dialogView.findViewById<EditText>(R.id.et_content)
        val sbSize = dialogView.findViewById<SeekBar>(R.id.sb_size)
        val spinnerFont = dialogView.findViewById<Spinner>(R.id.spinner_font)

        etContent.setText(options.text)
        sbSize.progress = options.textSize.toInt()

        val fonts = arrayOf("Default", "Sans-Serif", "Serif", "Monospace")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, fonts)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerFont.adapter = adapter
        spinnerFont.setSelection(fonts.indexOf(options.fontName).takeIf { it >= 0 } ?: 0)

        var selectedColor = options.color

        val dialog = AlertDialog.Builder(this)
            .setTitle("Customize Text")
            .setView(dialogView)
            .setPositiveButton("Apply") { _, _ ->
                val newOptions = options.copy(
                    text = etContent.text.toString(),
                    textSize = sbSize.progress.toFloat().let { if(it < 10f) 50f else it },
                    color = selectedColor,
                    fontName = spinnerFont.selectedItem.toString()
                )

                val composition = pagView.composition as? org.libpag.PAGComposition ?: return@setPositiveButton
                val oldMatrix = layer.matrix()

                val newLayer = createTextBitmapLayer(newOptions, composition)
                if (newLayer != null) {
                    val root = composition
                    val rootIndex = root.getLayerIndex(layer)
                    
                    composition.removeLayer(layer)
                    newLayer.setMatrix(oldMatrix)
                    
                    if (rootIndex != -1) {
                        composition.addLayerAt(newLayer, rootIndex)
                    } else {
                        composition.addLayer(newLayer)
                    }

                    // Update user tracking
                    var updated = false
                    for (i in userAddedLayers.indices) {
                        if (layer.equals(userAddedLayers[i])) {
                            userAddedLayers[i] = newLayer
                            userAddedOptions[i] = newOptions
                            updated = true
                            break
                        }
                    }
                    if (!updated) {
                        userAddedLayers.add(newLayer)
                        userAddedOptions.add(newOptions)
                    }
                    
                    if (selectedLayer == layer) {
                        selectedLayer = newLayer
                    }
                }
                pagView.composition = composition
                pagView.flush()
            }
            .setNegativeButton("Cancel", null)
            .create()

        dialogView.findViewById<View>(R.id.color_red)?.setOnClickListener { selectedColor = Color.RED }
        dialogView.findViewById<View>(R.id.color_blue)?.setOnClickListener { selectedColor = Color.BLUE }
        dialogView.findViewById<View>(R.id.color_white)?.setOnClickListener { selectedColor = Color.WHITE }

        dialog.show()
    }

    private fun addGifLayer(uri: Uri) {
        val pagView = binding?.pagView ?: return
        val composition = pagView.composition as? PAGComposition ?: return

        try {
            val inputStream = contentResolver.openInputStream(uri)
            val movie = android.graphics.Movie.decodeStream(inputStream)
            if (movie == null || movie.duration() == 0) {
                // Fallback to static if Movie fails
                addImageLayer(uri)
                return
            }

            val imageLayer = PAGImageLayer.Make(movie.width(), movie.height(), 10000000)
            imageLayer.setMatrix(android.graphics.Matrix().apply { postTranslate(100f, 100f) })
            composition.addLayer(imageLayer)
            userAddedLayers.add(imageLayer)
            userAddedOptions.add(null) // Not a text layer

            val bitmap = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            
            gifAnimations.add(GifAnimation(movie, bitmap, canvas, imageLayer))
            
            if (!isAnimating) {
                isAnimating = true
                Choreographer.getInstance().postFrameCallback(frameCallback)
            }

            // Force scene graph update
            pagView.composition = composition
            Toast.makeText(this, "Animated GIF Added (Optimized)", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e(TAG, "Error adding GIF: ${e.message}")
            addImageLayer(uri)
        }
    }

    private fun getRealPathFromURI(contentUri: Uri): String? {
        val cursor = contentResolver.query(contentUri, null, null, null, null)
        return if (cursor == null) {
            contentUri.path
        } else {
            cursor.moveToFirst()
            val idx = cursor.getColumnIndex(android.provider.MediaStore.Images.ImageColumns.DATA)
            val path = if (idx != -1) cursor.getString(idx) else null
            cursor.close()
            path
        }
    }

    private fun addStickerLayer() {
        val pagView = binding?.pagView ?: return
        val composition = pagView.composition ?: return

        val stickerFile = PAGFile.Load(assets, "10.pag")
        if (stickerFile != null) {
            stickerFile.setTimeStretchMode(PAGTimeStretchMode.None)
            composition.addLayer(stickerFile)
            userAddedLayers.add(stickerFile)
            userAddedOptions.add(null) // Not a text layer
            pagView.composition = composition
            pagView.flush()
            Toast.makeText(this, "Sticker Layer Added", Toast.LENGTH_SHORT).show()
        }
    }

    private fun addImageLayer(uri: Uri) {
        val pagView = binding?.pagView ?: return
        val composition = pagView.composition ?: return

        Glide.with(this)
            .asBitmap()
            .load(uri)
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    val pagImage = PAGImage.FromBitmap(resource)
                    // Use the resource dimensions to prevent crash/distortion
                    val imageLayer =
                        PAGImageLayer.Make(resource.width, resource.height, 10000000) // 10s
                    imageLayer.setImage(pagImage)
                    imageLayer.setMatrix(
                        android.graphics.Matrix().apply { postTranslate(100f, 100f) })

                    composition.addLayer(imageLayer)
                    userAddedLayers.add(imageLayer)
                    userAddedOptions.add(null) // Not a text layer
                    pagView.composition = composition
                    pagView.flush()
                    Toast.makeText(this@DemoActivity, "Image Layer Added", Toast.LENGTH_SHORT)
                        .show()
                }

                override fun onLoadCleared(placeholder: Drawable?) {}
            })
    }

    private fun globalReplaceImage(uri: Uri) {
        val pagView = binding?.pagView ?: return
        val composition = pagView.composition ?: return

        Glide.with(this)
            .asBitmap()
            .load(uri)
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    val pagImage = PAGImage.FromBitmap(resource)
                    var count = 0
                    
                    fun processComposition(comp: PAGComposition) {
                        for (i in 0 until comp.numChildren()) {
                            val child = comp.getLayerAt(i)
                            if (child.layerName() == "image_0" && child is PAGImageLayer) {
                                child.replaceImage(pagImage)
                                count++
                            } else if (child is PAGComposition) {
                                processComposition(child)
                            }
                        }
                    }

                    if (composition is PAGComposition) {
                        processComposition(composition)
                    } else if (composition.layerName() == "image" && composition is PAGImageLayer) {
                        composition.replaceImage(pagImage)
                        count++
                    }

                    pagView.flush()
                    Toast.makeText(this@DemoActivity, "Replaced image in $count layers", Toast.LENGTH_SHORT).show()
                }

                override fun onLoadCleared(placeholder: Drawable?) {}
            })
    }

    private fun onClickBtnExportGif() {
        binding?.btnExportGif?.setOnClickListener {
            pagFile?.let { pagFile ->
                viewModel.exportGif(pagFile, audioUri)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun initPAGViewClick() {
        scaleGestureDetector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val layer = selectedLayer ?: return false
                    val pagView = binding?.pagView ?: return false

                    val scaleFactor = detector.scaleFactor
                    currentLayerMatrix.preScale(scaleFactor, scaleFactor, pivotX, pivotY)
                    layer.setMatrix(currentLayerMatrix)
                    
                    val totalMatrix = pagView.matrix()
                    totalMatrix.preConcat(layer.getTotalMatrix())
                    binding?.selectionOverlay?.updateSelection(layer, totalMatrix, isLayerEditable(layer))
                    
                    pagView.flush()
                    return true
                }
            })

        var downX = 0f
        var downY = 0f
        var downTime = 0L

        binding?.pagView?.setOnTouchListener { v, event ->
            val pagView = binding?.pagView ?: return@setOnTouchListener false

            scaleGestureDetector.onTouchEvent(event)

            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    // Check if selection overlay handles the touch first (icon clicks)
                    if (binding?.selectionOverlay?.onTouchEvent(event) == true) {
                        return@setOnTouchListener true
                    }

                    downX = event.x
                    downY = event.y
                    downTime = System.currentTimeMillis()

                    val layers = pagView.getLayersUnderPoint(event.x, event.y)
                    selectedLayer = null
                    isZooming = false
                    binding?.selectionOverlay?.updateSelection(null, Matrix())

                    if (!layers.isNullOrEmpty()) {
                        for (layer in layers) {
                            Log.d(
                                TAG,
                                "Checking layer: ${layer.layerName()} type: ${layer.javaClass.simpleName}"
                            )

                            // (Log removed for brevity)

                            // If it's a selectable layer, allow move/zoom
                            val selectable = findSelectableLayer(layer)
                            if (selectable != null) {
                                selectedLayer = selectable
                                Log.d(TAG, "Selected layer for manipulation: ${selectable.layerName()}")

                                v.parent.requestDisallowInterceptTouchEvent(true)

                                val viewMatrix = pagView.matrix
                                viewMatrix.invert(inverseViewMatrix)

                                // Optimized: PAGView provides the content matrix (View to Composition)
                                // We use it to map touch points accurately
                                pagView.matrix().invert(inverseViewMatrix)

                                touchPoints[0] = event.x
                                touchPoints[1] = event.y
                                inverseViewMatrix.mapPoints(touchPoints)
                                lastX = touchPoints[0]
                                lastY = touchPoints[1]

                                val bounds = selectable.getBounds()
                                pivotX = bounds.centerX()
                                pivotY = bounds.centerY()

                                currentLayerMatrix.set(selectable.matrix())
                                
                                val totalMatrix = pagView.matrix()
                                totalMatrix.preConcat(selectable.getTotalMatrix())
                                binding?.selectionOverlay?.updateSelection(selectable, totalMatrix, isLayerEditable(selectable))
                                break
                            }
                        }
                    }
                }

                android.view.MotionEvent.ACTION_POINTER_DOWN -> {
                    isZooming = true
                }

                android.view.MotionEvent.ACTION_MOVE -> {
                    selectedLayer?.let { layer ->
                        v.parent.requestDisallowInterceptTouchEvent(true)

                        touchPoints[0] = event.x
                        touchPoints[1] = event.y
                        inverseViewMatrix.mapPoints(touchPoints)
                        val mappedX = touchPoints[0]
                        val mappedY = touchPoints[1]

                        // Translation ONLY if one finger and NOT zooming
                        if (event.pointerCount == 1 && !isZooming && !scaleGestureDetector.isInProgress) {
                            val dx = mappedX - lastX
                            val dy = mappedY - lastY
                            currentLayerMatrix.postTranslate(dx, dy)
                            layer.setMatrix(currentLayerMatrix)
                            
                            val totalMatrix = pagView.matrix()
                            totalMatrix.preConcat(layer.getTotalMatrix())
                            binding?.selectionOverlay?.updateSelection(layer, totalMatrix, isLayerEditable(layer))
                            
                            pagView.flush()
                        }

                        lastX = mappedX
                        lastY = mappedY
                    }
                }

                android.view.MotionEvent.ACTION_POINTER_UP -> {
                    // Update lastX/lastY for the remaining pointer to prevent jumping
                    val upIndex = event.actionIndex
                    val keepIndex = if (upIndex == 0) 1 else 0
                    if (event.pointerCount > 1) {
                        touchPoints[0] = event.getX(keepIndex)
                        touchPoints[1] = event.getY(keepIndex)
                        inverseViewMatrix.mapPoints(touchPoints)
                        lastX = touchPoints[0]
                        lastY = touchPoints[1]
                    }
                }

                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    if (event.actionMasked == android.view.MotionEvent.ACTION_UP) {
                        val upTime = System.currentTimeMillis()
                        val deltaX = event.x - downX
                        val deltaY = event.y - downY
                        // Detected a simple tap instead of a long drag (allow more wiggle room for fat fingers)
                        if (upTime - downTime < 400 && Math.abs(deltaX) < 35 && Math.abs(deltaY) < 35) {
                            selectedLayer?.let { layer ->
                                // If it's a native Text Layer
                                if (layer is PAGTextLayer) {
                                    showEditDialog(layer, pagView)
                                    selectedLayer = null
                                    v.parent.requestDisallowInterceptTouchEvent(false)
                                    return@setOnTouchListener true
                                }

                                // Match the layer for simulated text (bitmap-based) or template image
                                val selectable = findSelectableLayer(layer)
                                var matchedOptions: TextOptions? = null
                                
                                if (selectable != null) {
                                    for (i in userAddedLayers.indices) {
                                        if (selectable.equals(userAddedLayers[i])) {
                                            matchedOptions = userAddedOptions.getOrNull(i)
                                            break
                                        }
                                    }
                                }

                                if (matchedOptions != null && selectable is PAGImageLayer) {
                                    showEditDialogForBitmapText(selectable, matchedOptions, pagView)
                                    selectedLayer = null
                                    binding?.selectionOverlay?.updateSelection(null, android.graphics.Matrix())
                                    v.parent.requestDisallowInterceptTouchEvent(false)
                                    return@setOnTouchListener true
                                } else if (selectable is PAGImageLayer && (selectable.layerName()?.contains("image_") == true)) {
                                    layerToReplace = selectable
                                    pickImageReplacementLauncher.launch("image/*")
                                    selectedLayer = null
                                    binding?.selectionOverlay?.updateSelection(null, android.graphics.Matrix())
                                    v.parent.requestDisallowInterceptTouchEvent(false)
                                    return@setOnTouchListener true
                                }
                            }
                        }
                    }

                    v.parent.requestDisallowInterceptTouchEvent(false)
                    // Don't clear selectedLayer here if we want the box to persist
                    // selectedLayer = null 
                    isZooming = false
                }
            }
            true
        }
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
                if (ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.READ_MEDIA_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    AudioBottomSheet().show(supportFragmentManager, "AudioBottomSheet")
                } else {
                    requestPermissionLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO)
                }
            } else {
                if (ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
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
                if (ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.READ_MEDIA_IMAGES
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    this.image = item
                    this.position = position
                    ImageBottomSheet().show(supportFragmentManager, "ImageBottomSheet")
                } else {
                    requestPermissionLauncher.launch(Manifest.permission.READ_MEDIA_IMAGES)
                }
            } else {
                if (ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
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