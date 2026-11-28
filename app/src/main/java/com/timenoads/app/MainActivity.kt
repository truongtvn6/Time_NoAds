package com.timenoads.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Size
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PREFS_NAME = "time_noads_prefs"
private const val KEY_SHOW_ADDRESS = "show_address"
private const val KEY_SHOW_COORDS = "show_coords"
private const val KEY_IS_FRONT_CAMERA = "is_front_camera"
private const val KEY_LAST_PHOTO_URI = "last_photo_uri"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                TimeNoAdsApp()
            }
        }
    }
}

@Composable
private fun TimeNoAdsApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCamera by remember { mutableStateOf(hasCameraPermission(context)) }
    var hasLocation by remember { mutableStateOf(hasLocationPermission(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        hasCamera = hasCameraPermission(context)
        hasLocation = hasLocationPermission(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCamera = hasCameraPermission(context)
                hasLocation = hasLocationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (!hasCamera || !hasLocation) {
            permissionLauncher.launch(requiredPermissions())
        }
    }

    if (hasCamera) {
        CameraScreen(hasLocationPermission = hasLocation)
    } else {
        CameraPermissionScreen(
            onRequestPermission = { permissionLauncher.launch(requiredPermissions()) },
            onOpenSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                )
                context.startActivity(intent)
            },
        )
    }
}

@Composable
private fun CameraPermissionScreen(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .systemBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Cần quyền truy cập Camera",
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Time NoAds cần quyền Camera để chụp ảnh và đóng dấu thời gian. Bạn có thể cấp thêm quyền vị trí để hiển thị địa chỉ và tọa độ.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.LightGray,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onRequestPermission, modifier = Modifier.fillMaxWidth()) {
            Text("Cấp quyền")
        }
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text("Mở Cài đặt")
        }
    }
}

@Composable
private fun CameraScreen(hasLocationPermission: Boolean) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    var showAddress by remember { mutableStateOf(prefs.getBoolean(KEY_SHOW_ADDRESS, true)) }
    var showCoords by remember { mutableStateOf(prefs.getBoolean(KEY_SHOW_COORDS, true)) }
    var isFrontCamera by remember { mutableStateOf(prefs.getBoolean(KEY_IS_FRONT_CAMERA, false)) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var isCapturing by remember { mutableStateOf(false) }
    var lastPhotoUri by remember {
        mutableStateOf(prefs.getString(KEY_LAST_PHOTO_URI, null)?.let(Uri::parse))
    }
    var thumbnail by remember { mutableStateOf<ImageBitmap?>(null) }
    var timeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            timeMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val location = rememberLocation(enabled = hasLocationPermission && (showAddress || showCoords))
    val watermarkData = WatermarkData(
        timeMillis = timeMillis,
        location = location,
        showAddress = showAddress,
        showCoords = showCoords,
    )

    val cameraController = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            cameraSelector = if (isFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            isPinchToZoomEnabled = true
            isTapToFocusEnabled = true
        }
    }

    DisposableEffect(lifecycleOwner, cameraController) {
        cameraController.bindToLifecycle(lifecycleOwner)
        onDispose { cameraController.unbind() }
    }

    LaunchedEffect(isFrontCamera) {
        val selector = if (isFrontCamera) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        try {
            cameraController.cameraSelector = selector
        } catch (_: Exception) {
            isFrontCamera = !isFrontCamera
            prefs.edit { putBoolean(KEY_IS_FRONT_CAMERA, isFrontCamera) }
            Toast.makeText(context, "Không tìm thấy camera phù hợp", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(flashMode) {
        cameraController.imageCaptureFlashMode = flashMode
    }

    LaunchedEffect(lastPhotoUri) {
        val uri = lastPhotoUri
        if (uri == null) {
            thumbnail = null
        } else {
            val loaded = withContext(Dispatchers.IO) {
                loadThumbnailBitmap(context, uri)?.asImageBitmap()
            }
            if (loaded != null) {
                thumbnail = loaded
            } else {
                thumbnail = null
                lastPhotoUri = null
                prefs.edit { remove(KEY_LAST_PHOTO_URI) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .systemBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        controller = cameraController
                    }
                },
                update = { view ->
                    if (view.controller !== cameraController) {
                        view.controller = cameraController
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawIntoCanvas { canvas ->
                    drawWatermark(
                        canvas.nativeCanvas,
                        size.width.toInt(),
                        size.height.toInt(),
                        watermarkData,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = showAddress,
                    onClick = {
                        showAddress = !showAddress
                        prefs.edit { putBoolean(KEY_SHOW_ADDRESS, showAddress) }
                    },
                    label = { Text("Địa chỉ") },
                )
                FilterChip(
                    selected = showCoords,
                    onClick = {
                        showCoords = !showCoords
                        prefs.edit { putBoolean(KEY_SHOW_COORDS, showCoords) }
                    },
                    label = { Text("Tọa độ") },
                )
                OutlinedButton(
                    onClick = {
                        flashMode = when (flashMode) {
                            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                            ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                            else -> ImageCapture.FLASH_MODE_OFF
                        }
                    },
                ) {
                    Text(
                        when (flashMode) {
                            ImageCapture.FLASH_MODE_ON -> "Flash: Bật"
                            ImageCapture.FLASH_MODE_AUTO -> "Flash: Tự động"
                            else -> "Flash: Tắt"
                        },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    ThumbnailButton(
                        thumbnail = thumbnail,
                        enabled = lastPhotoUri != null,
                        onClick = {
                            val uri = lastPhotoUri ?: return@ThumbnailButton
                            val intent = Intent(Intent.ACTION_VIEW)
                                .setDataAndType(uri, "image/*")
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            try {
                                context.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(
                                    context,
                                    "Không tìm thấy ứng dụng Thư viện",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    )
                }

                ShutterButton(
                    isCapturing = isCapturing,
                    onClick = {
                        if (isCapturing) return@ShutterButton
                        isCapturing = true
                        scope.launch {
                            try {
                                val savedUri = captureAndSave(
                                    context = context,
                                    controller = cameraController,
                                    data = watermarkData.copy(timeMillis = System.currentTimeMillis()),
                                    isFront = isFrontCamera,
                                )
                                lastPhotoUri = savedUri
                                prefs.edit { putString(KEY_LAST_PHOTO_URI, savedUri.toString()) }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    "Không thể lưu ảnh: ${e.localizedMessage ?: "Lỗi không xác định"}",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } finally {
                                isCapturing = false
                            }
                        }
                    },
                )

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    OutlinedButton(
                        onClick = {
                            isFrontCamera = !isFrontCamera
                            prefs.edit { putBoolean(KEY_IS_FRONT_CAMERA, isFrontCamera) }
                        },
                        enabled = !isCapturing,
                    ) {
                        Text(if (isFrontCamera) "Trước" else "Sau")
                    }
                }
            }
        }
    }
}

@Composable
private fun ShutterButton(
    isCapturing: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = !isCapturing,
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(4.dp, Color.White),
        modifier = Modifier
            .size(72.dp)
            .semantics { contentDescription = "Chụp ảnh" },
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            if (isCapturing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    color = Color.White,
                    strokeWidth = 3.dp,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
    }
}

@Composable
private fun ThumbnailButton(
    thumbnail: ImageBitmap?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(shape)
            .background(Color(0xFF1E1E1E))
            .border(1.dp, Color.White.copy(alpha = 0.4f), shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail,
                contentDescription = "Ảnh vừa chụp",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun requiredPermissions(): Array<String> = buildList {
    add(Manifest.permission.CAMERA)
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
        add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }
}.toTypedArray()

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private fun loadThumbnailBitmap(context: Context, uri: Uri): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        try {
            return context.contentResolver.loadThumbnail(uri, Size(128, 128), null)
        } catch (_: Exception) {
            // Fall back to stream decoding below.
        }
    }
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > 256) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        }
    } catch (_: Exception) {
        null
    }
}
