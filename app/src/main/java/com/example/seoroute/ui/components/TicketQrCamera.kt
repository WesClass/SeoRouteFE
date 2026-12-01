package com.example.seoroute.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode

@Composable
fun TicketQrCamera(
    onQrRead: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var allowed by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (allowed) {
            TicketQrPreview(onQrRead)
        } else {
            Button(onClick = { requestPermission.launch(Manifest.permission.CAMERA) }) {
                Text("Allow camera access")
            }
        }
    }
}

@Composable
private fun TicketQrPreview(onQrRead: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnQrRead by rememberUpdatedState(onQrRead)
    var cameraError by remember { mutableStateOf(false) }
    val controller = remember(context) {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        }
    }
    DisposableEffect(controller, lifecycleOwner) {
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        )
        val executor = ContextCompat.getMainExecutor(context)
        var active = true
        controller.setImageAnalysisAnalyzer(
            executor,
            MlKitAnalyzer(listOf(scanner), ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED, executor) { result ->
                if (active) {
                    result?.getValue(scanner)?.firstNotNullOfOrNull { it.rawValue }?.let(currentOnQrRead)
                }
            }
        )
        cameraError = runCatching { controller.bindToLifecycle(lifecycleOwner) }.isFailure
        onDispose {
            active = false
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            scanner.close()
        }
    }
    if (cameraError) {
        Text("Could not open the rear camera.", color = Color.White)
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = {
                    PreviewView(it).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        this.controller = controller
                    }
                },
                modifier = Modifier.matchParentSize()
            )
            QrViewfinder(modifier = Modifier.matchParentSize())
        }
    }
}

@Composable
private fun QrViewfinder(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val squareSize = size.minDimension * 0.68f
        val left = (size.width - squareSize) / 2
        val top = (size.height - squareSize) / 2
        val right = left + squareSize
        val bottom = top + squareSize
        val shade = Color(0x99232954)
        drawRect(shade, size = Size(size.width, top))
        drawRect(shade, Offset(0f, bottom), Size(size.width, size.height - bottom))
        drawRect(shade, Offset(0f, top), Size(left, squareSize))
        drawRect(shade, Offset(right, top), Size(size.width - right, squareSize))

        val cornerLength = squareSize * 0.15f
        val stroke = 3.dp.toPx()
        listOf(
            Offset(left, top) to Offset(cornerLength, cornerLength),
            Offset(right, top) to Offset(-cornerLength, cornerLength),
            Offset(left, bottom) to Offset(cornerLength, -cornerLength),
            Offset(right, bottom) to Offset(-cornerLength, -cornerLength)
        ).forEach { (corner, direction) ->
            drawLine(Color.White, corner, corner + Offset(direction.x, 0f), stroke, StrokeCap.Round)
            drawLine(Color.White, corner, corner + Offset(0f, direction.y), stroke, StrokeCap.Round)
        }
    }
}
