package com.android.pagexample.demo

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.android.pagexample.R
import com.android.pagexample.databinding.FragmentImageBottomSheetBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class ImageBottomSheet : BottomSheetDialogFragment() {

    private var binding: FragmentImageBottomSheetBinding? = null
    private val viewModel by viewModels<MediaViewModel>()
    private val photoAdapter = PhotoAdapter()
    private var uri = Uri.EMPTY

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        binding = FragmentImageBottomSheetBinding.inflate(inflater, container, false)
        return binding?.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initAdapter()
        initListener()
        observeData()
    }

    private fun initAdapter() {
        binding?.rcvImage?.adapter = photoAdapter
        binding?.rcvImage?.addItemDecoration(
            resources.getDimensionPixelOffset(R.dimen.size_10),
            resources.getDimensionPixelOffset(R.dimen.size_10),
            resources.getDimensionPixelOffset(R.dimen.size_10),
            resources.getDimensionPixelOffset(R.dimen.size_10)
        )
    }

    private fun initListener() {
        photoAdapter.onItemClickListener = { uri, position ->
            photoAdapter.setPositionClick(position)
            this.uri = uri
        }
        binding?.btnImport?.setOnClickListener {
            if (activity is DemoActivity) {
                val act = activity as DemoActivity
                act.onImportImage(uri)
                dismiss()
            }
        }
    }

    private fun observeData() {
        viewModel.provideListImage()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.imageChannel.collect { result ->
                        photoAdapter.submitList(result)
                    }
                }
            }
        }
    }
}