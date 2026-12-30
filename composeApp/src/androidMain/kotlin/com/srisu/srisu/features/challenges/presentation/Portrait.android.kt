package com.srisu.srisu.features.challenges.presentation

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

internal actual fun ImageBitmap.portraitPng(): ByteArray = ByteArrayOutputStream().use {
    check(asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
    it.toByteArray()
}
