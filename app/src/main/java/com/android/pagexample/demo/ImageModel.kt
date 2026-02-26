package com.android.pagexample.demo

import android.net.Uri

data class ImageModel(
    var thumbUri: Uri,
    val id: String,
    val position: Int
)
