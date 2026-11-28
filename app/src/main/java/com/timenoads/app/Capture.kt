package com.timenoads.app

import android.content.Context
import android.net.Uri
import androidx.camera.view.LifecycleCameraController

suspend fun captureAndSave(
    context: Context,
    controller: LifecycleCameraController,
    data: WatermarkData,
    isFront: Boolean,
): Uri = throw NotImplementedError("Capture stub")
