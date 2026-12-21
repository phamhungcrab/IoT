package vn.edu.hust.smarthome.ui.screens.devices

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import vn.edu.hust.smarthome.core.qr.DeviceQrParser
import vn.edu.hust.smarthome.domain.model.DeviceQrPayload
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens

@Composable
internal fun QrScannerDialog(
    onQrParsed: (DeviceQrPayload) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scheme = MaterialTheme.colorScheme
    val deliveredOnce = remember { AtomicBoolean(false) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var scanFeedbackError by remember { mutableStateOf<String?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted && !hasCameraPermission) {
                    hasCameraPermission = true
                    cameraError = null
                } else if (!granted && hasCameraPermission) {
                    hasCameraPermission = false
                    activeCamera = null
                    torchEnabled = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val imageScanner = remember {
        val opts = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        BarcodeScanning.getClient(opts)
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { imageScanner.close() }
        }
    }

    fun handleRawQr(raw: String) {
        if (deliveredOnce.get()) return
        val result = DeviceQrParser.parse(raw, allowRawSerialFallback = true)
        result.onSuccess { payload ->
            if (deliveredOnce.compareAndSet(false, true)) {
                onQrParsed(payload)
            }
        }.onFailure { err ->
            val rawMsg = err.message.orEmpty()
            scanFeedbackError = if (rawMsg.isBlank() || rawMsg.contains("JSON", ignoreCase = true) || rawMsg.contains("(sn)")) {
                "Mã QR không hợp lệ hoặc không thuộc thiết bị SmartHome."
            } else {
                rawMsg
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequestedOnce = true
        if (granted) {
            cameraError = null
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scanFeedbackError = null
        runCatching {
            val image = InputImage.fromFilePath(context, uri)
            imageScanner.process(image)
                .addOnSuccessListener { barcodes ->
                    val raw = barcodes.firstNotNullOfOrNull { it.rawValue?.takeIf(String::isNotBlank) }
                    if (raw != null) {
                        handleRawQr(raw)
                    } else {
                        scanFeedbackError = "Không tìm thấy mã QR hợp lệ trong ảnh đã chọn."
                    }
                }
                .addOnFailureListener {
                    scanFeedbackError = "Không thể giải mã ảnh QR. Hãy thử ảnh rõ nét hơn."
                }
        }.onFailure {
            scanFeedbackError = "Không mở được ảnh đã chọn."
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequestedOnce) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(SpacingTokens.sm),
            shape = CornerTokens.Card,
            color = scheme.surface,
            border = BorderStroke(1.dp, scheme.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.sm, vertical = SpacingTokens.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = scheme.primary
                        )
                        Text(
                            text = "Quét mã QR thiết bị",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (hasCameraPermission && activeCamera?.cameraInfo?.hasFlashUnit() == true) {
                            IconButton(
                                onClick = {
                                    val next = !torchEnabled
                                    torchEnabled = next
                                    activeCamera?.cameraControl?.enableTorch(next)
                                },
                                modifier = Modifier.defaultMinSize(
                                    minWidth = SpacingTokens.TouchMin,
                                    minHeight = SpacingTokens.TouchMin
                                )
                            ) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Default.FlashOff else Icons.Default.FlashOn,
                                    contentDescription = if (torchEnabled) "Tắt đèn flash" else "Bật đèn flash"
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.defaultMinSize(
                                minWidth = SpacingTokens.TouchMin,
                                minHeight = SpacingTokens.TouchMin
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Đóng màn hình quét QR"
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                ) {
                    when {
                        hasCameraPermission && cameraError == null -> {
                            QrCameraPreview(
                                deliveredOnce = deliveredOnce,
                                onQrDetected = ::handleRawQr,
                                onCameraReady = { cam -> activeCamera = cam },
                                onCameraError = { err -> cameraError = err }
                            )
                            QrViewfinderOverlay()
                            Surface(
                                color = Color.Black.copy(alpha = 0.6f),
                                shape = CornerTokens.Input,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(SpacingTokens.md)
                            ) {
                                Text(
                                    text = "Đưa mã QR trên vỏ thiết bị vào trong khung",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = SpacingTokens.sm, vertical = SpacingTokens.xs)
                                )
                            }
                        }
                        else -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(SpacingTokens.lg),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(SpacingTokens.sm))
                                Text(
                                    text = cameraError
                                        ?: "Cần quyền máy ảnh để quét mã QR trên thiết bị.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(SpacingTokens.xs))
                                Text(
                                    text = "Bạn vẫn có thể chọn ảnh mã QR có sẵn hoặc nhập mã thiết bị thủ công.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(SpacingTokens.md))
                                if (!hasCameraPermission) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                                        Button(
                                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                        ) {
                                            Text("Cấp quyền máy ảnh")
                                        }
                                        if (permissionRequestedOnce) {
                                            OutlinedButton(
                                                onClick = {
                                                    val intent = Intent(
                                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                        Uri.fromParts("package", context.packageName, null)
                                                    )
                                                    runCatching { context.startActivity(intent) }
                                                },
                                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                            ) {
                                                Text("Mở cài đặt")
                                            }
                                        }
                                    }
                                } else if (cameraError != null) {
                                    Button(
                                        onClick = {
                                            activeCamera = null
                                            torchEnabled = false
                                            cameraError = null
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                    ) {
                                        Text("Thử mở lại máy ảnh")
                                    }
                                }
                            }
                        }
                    }
                }

                if (!scanFeedbackError.isNullOrBlank()) {
                    Surface(
                        color = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.xs),
                        shape = CornerTokens.Input
                    ) {
                        Text(
                            text = scanFeedbackError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(SpacingTokens.sm)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(SpacingTokens.md),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    FilledTonalButton(
                        onClick = {
                            scanFeedbackError = null
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Chọn ảnh mã QR")
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Text("Nhập mã thủ công")
                    }
                }
            }
        }
    }
}

@Composable
private fun QrCameraPreview(
    deliveredOnce: AtomicBoolean,
    onQrDetected: (String) -> Unit,
    onCameraReady: (Camera) -> Unit,
    onCameraError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            clipChildren = true
            clipToPadding = true
            clipToOutline = true
        }
    }
    val liveScanner = remember {
        val opts = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        BarcodeScanning.getClient(opts)
    }

    DisposableEffect(lifecycleOwner) {
        var disposed = false
        var boundProvider: ProcessCameraProvider? = null
        var boundCamera: Camera? = null
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                if (disposed) return@addListener
                try {
                    val cameraProvider = providerFuture.get()
                    if (disposed) return@addListener
                    boundProvider = cameraProvider
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                        if (disposed || deliveredOnce.get()) {
                            imageProxy.close()
                            return@setAnalyzer
                        }
                        @Suppress("UnsafeOptInUsageError")
                        val mediaImage = imageProxy.image
                        if (mediaImage == null) {
                            imageProxy.close()
                            return@setAnalyzer
                        }
                        val input = InputImage.fromMediaImage(
                            mediaImage,
                            imageProxy.imageInfo.rotationDegrees
                        )
                        liveScanner.process(input)
                            .addOnSuccessListener { barcodes ->
                                val raw = barcodes.firstNotNullOfOrNull {
                                    it.rawValue?.takeIf(String::isNotBlank)
                                }
                                if (raw != null && !disposed && !deliveredOnce.get()) {
                                    onQrDetected(raw)
                                }
                            }
                            .addOnCompleteListener {
                                imageProxy.close()
                            }
                    }

                    val selector = when {
                        cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                            CameraSelector.DEFAULT_BACK_CAMERA
                        cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> {
                            onCameraError("Không tìm thấy máy ảnh khả dụng trên điện thoại.")
                            return@addListener
                        }
                    }

                    cameraProvider.unbindAll()
                    val camera = cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        analysis
                    )
                    boundCamera = camera
                    onCameraReady(camera)
                } catch (_: Throwable) {
                    if (!disposed) {
                        onCameraError("Không thể mở máy ảnh lúc này. Vui lòng thử lại hoặc chọn ảnh mã QR có sẵn.")
                    }
                }
            },
            mainExecutor
        )

        onDispose {
            disposed = true
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            runCatching { boundProvider?.unbindAll() }
            runCatching { liveScanner.close() }
            runCatching { analyzerExecutor.shutdownNow() }
        }
    }

    AndroidView(
        factory = { ctx ->
            android.widget.FrameLayout(ctx).apply {
                clipChildren = true
                clipToPadding = true
                clipToOutline = true
                (previewView.parent as? android.view.ViewGroup)?.removeView(previewView)
                addView(
                    previewView,
                    android.widget.FrameLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    )
}

@Composable
private fun QrViewfinderOverlay() {
    val frameColor = MaterialTheme.colorScheme.primary
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
        drawRect(color = Color.Black.copy(alpha = 0.45f))
        val boxSize = minOf(size.width, size.height) * 0.62f
        val left = (size.width - boxSize) / 2f
        val top = (size.height - boxSize) / 2f
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(boxSize, boxSize),
            cornerRadius = CornerRadius(24f, 24f),
            blendMode = BlendMode.Clear
        )
        drawRoundRect(
            color = frameColor,
            topLeft = Offset(left, top),
            size = Size(boxSize, boxSize),
            cornerRadius = CornerRadius(24f, 24f),
            style = Stroke(width = 6f)
        )
    }
}
