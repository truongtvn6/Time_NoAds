package com.timenoads.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.LifecycleCameraController
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resumeWithException

suspend fun captureAndSave(
    context: Context,
    controller: LifecycleCameraController,
    data: WatermarkData,
    isFront: Boolean,
): Uri {
    val image = takePicture(context, controller)
    return try {
        withContext(Dispatchers.IO) {
            val rotation = image.imageInfo.rotationDegrees.toFloat()
            val cropRect = Rect(image.cropRect)
            val source = image.toBitmap()
            saveBitmap(context, source, cropRect, rotation, data, isFront)
        }
    } finally {
        image.close()
    }
}

private suspend fun takePicture(
    context: Context,
    controller: LifecycleCameraController,
): ImageProxy = suspendCancellableCoroutine { cont ->
    controller.takePicture(
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                if (cont.isActive) {
                    cont.resume(image) { _, value, _ -> value.close() }
                } else {
                    image.close()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                if (cont.isActive) {
                    cont.resumeWithException(exception)
                }
            }
        },
    )
}

private fun saveBitmap(
    context: Context,
    source: Bitmap,
    cropRect: Rect,
    rotationDegrees: Float,
    data: WatermarkData,
    isFront: Boolean,
): Uri {
    var transformed: Bitmap? = null
    var mutable: Bitmap? = null
    try {
        val validCrop = Rect(cropRect).apply {
            if (!intersect(0, 0, source.width, source.height) || isEmpty) {
                set(0, 0, source.width, source.height)
            }
        }
        val needCrop = validCrop.left != 0 || validCrop.top != 0 ||
            validCrop.width() != source.width || validCrop.height() != source.height
        transformed = if (!needCrop && rotationDegrees == 0f && !isFront) {
            source
        } else {
            val matrix = Matrix().apply {
                if (rotationDegrees != 0f) postRotate(rotationDegrees)
                if (isFront) postScale(-1f, 1f)
            }
            Bitmap.createBitmap(
                source,
                validCrop.left,
                validCrop.top,
                validCrop.width(),
                validCrop.height(),
                matrix,
                true,
            )
        }
        mutable = if (transformed.isMutable && transformed.config == Bitmap.Config.ARGB_8888) {
            transformed
        } else {
            transformed.copy(Bitmap.Config.ARGB_8888, true)
                ?: throw IOException("Failed to create mutable ARGB_8888 bitmap")
        }
        drawWatermark(Canvas(mutable), mutable.width, mutable.height, data)
        return writeJpegToMediaStore(context, mutable)
    } finally {
        if (mutable != null && mutable !== transformed && mutable !== source) {
            mutable.recycle()
        }
        if (transformed != null && transformed !== source) {
            transformed.recycle()
        }
        source.recycle()
    }
}

private fun writeJpegToMediaStore(context: Context, bitmap: Bitmap): Uri {
    val fileName = "TimeNoAds_${SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())}.jpg"
    val resolver = context.contentResolver

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/TimeNoAds")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Failed to insert MediaStore entry")
        try {
            val stream = resolver.openOutputStream(uri)
                ?: throw IOException("Failed to open output stream for $uri")
            stream.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) {
                    throw IOException("Failed to compress JPEG")
                }
            }
            val clearPending = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, clearPending, null, null)
            return uri
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    } else {
        @Suppress("DEPRECATION")
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val dir = File(picturesDir, "TimeNoAds")
        if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory) {
            throw IOException("Failed to create directory: $dir")
        }
        val file = File(dir, fileName)
        try {
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) {
                    throw IOException("Failed to compress JPEG")
                }
            }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, file.absolutePath)
            }
            return resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Failed to insert MediaStore entry")
        } catch (t: Throwable) {
            runCatching { if (file.exists()) file.delete() }
            throw t
        }
    }
}
