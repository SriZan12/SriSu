package com.srisu.srisu.features.challenges.presentation

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.impl.use

internal actual fun ImageBitmap.portraitPng(): ByteArray = Image.makeFromBitmap(asSkiaBitmap()).use {
    checkNotNull(it.encodeToData(EncodedImageFormat.PNG)).use { data -> data.bytes }
}
