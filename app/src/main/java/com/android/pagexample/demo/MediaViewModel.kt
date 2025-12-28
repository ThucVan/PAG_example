package com.android.pagexample.demo

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MediaViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    private val _imageChannel = Channel<List<Uri>>(Channel.BUFFERED)
    val imageChannel = _imageChannel.receiveAsFlow()

    private val _audioChannel = Channel<List<Uri>>(Channel.BUFFERED)
    val audioChannel = _audioChannel.receiveAsFlow()

    fun provideListImage() {
        viewModelScope.launch {
            val result = with(Dispatchers.IO) {
                val images = mutableListOf<Uri>()

                val projection = arrayOf(MediaStore.Images.Media._ID)

                val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

                context.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    null,
                    null,
                    sortOrder
                )?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idColumn)

                        val contentUri = ContentUris.withAppendedId(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            id
                        )

                        images.add(contentUri)
                    }
                }

                images
            }
            _imageChannel.send(result)
        }
    }

    fun provideListAudio() {
        viewModelScope.launch {
            val result = with(Dispatchers.IO) {
                val audios = mutableListOf<Uri>()

                val projection = arrayOf(MediaStore.Audio.Media._ID)

                val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    null,
                    null,
                    sortOrder
                )?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idColumn)

                        val contentUri = ContentUris.withAppendedId(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            id
                        )

                        audios.add(contentUri)
                    }
                }

                audios
            }
            _audioChannel.send(result)
        }
    }
}