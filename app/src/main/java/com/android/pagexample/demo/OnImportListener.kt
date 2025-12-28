package com.android.pagexample.demo

import android.net.Uri

interface OnImportListener {
    fun onImportImage(uri: Uri)
    fun onImportAudio(uri: Uri)
}

