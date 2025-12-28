package com.android.pagexample.demo

import android.app.Dialog
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.android.pagexample.R
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.android.pagexample.databinding.FragmentAudioBottomSheetBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class AudioBottomSheet : BottomSheetDialogFragment() {

    private var binding: FragmentAudioBottomSheetBinding? = null
    private val viewModel by viewModels<MediaViewModel>()
    private val audioAdapter = AudioAdapter()
    private var uri = Uri.EMPTY

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        binding = FragmentAudioBottomSheetBinding.inflate(inflater, container, false)
        return binding?.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initAdapter()
        initListener()
        observeData()
    }

    private fun initAdapter() {
        binding?.rcvPhoto?.adapter = audioAdapter
        binding?.rcvPhoto?.addItemDecoration(
            resources.getDimensionPixelOffset(R.dimen.size_0),
            resources.getDimensionPixelOffset(R.dimen.size_0),
            resources.getDimensionPixelOffset(R.dimen.size_0),
            resources.getDimensionPixelOffset(R.dimen.size_0)
        )
    }

    private fun initListener() {
        audioAdapter.onItemClickListener = { uri, position ->
            audioAdapter.setPositionClick(position)
            this.uri = uri
        }
        binding?.btnImport?.setOnClickListener {
            if (activity is DemoActivity) {
                val act = activity as DemoActivity
                act.onImportAudio(uri)
                dismiss()
            }
        }
    }

    private fun observeData() {
        viewModel.provideListAudio()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.audioChannel.collect { result ->
                        Log.d(TAG, "audioChannel: $result")
                        audioAdapter.submitList(result)
                    }
                }
            }
        }
    }

    companion object {
        const val TAG = "AudioBottomSheet"
    }
}