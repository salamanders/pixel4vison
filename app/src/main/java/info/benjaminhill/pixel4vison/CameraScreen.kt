package info.benjaminhill.pixel4vison

import android.view.ViewGroup
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mediapipe.tasks.components.containers.Detection
import java.util.concurrent.ExecutorService

@Composable
fun CameraScreen(
    viewModel: VisionViewModel
) {
    val detections by viewModel.detections.collectAsState()

    var sourceSize by remember { mutableStateOf(android.util.Size(1, 1)) }

    Box(modifier = Modifier.fillMaxSize()) {
        CameraPreview(
            analyzer = viewModel.analyzer,
            backgroundExecutor = viewModel.backgroundExecutor,
            onSourceSizeChanged = { size -> sourceSize = size }
        )

        BoundingBoxOverlay(
            detections = detections,
            sourceSize = sourceSize
        )
    }
}

@Composable
fun CameraPreview(
    analyzer: ImageAnalysis.Analyzer,
    backgroundExecutor: ExecutorService,
    onSourceSizeChanged: (android.util.Size) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
        },
        modifier = Modifier.fillMaxSize(),
        update = { previewView ->
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()

                val resolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO))
                    .setResolutionStrategy(ResolutionStrategy(android.util.Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                    .build()

                // Preview
                val preview = Preview.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .build()
                preview.setSurfaceProvider(previewView.surfaceProvider)

                // ImageAnalysis
                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                // We wrap the analyzer to capture the resolution
                imageAnalysis.setAnalyzer(backgroundExecutor) { imageProxy ->
                    val rotation = imageProxy.imageInfo.rotationDegrees
                    val width = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
                    val height = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height

                    onSourceSizeChanged(android.util.Size(width, height))

                    analyzer.analyze(imageProxy)
                }

                try {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageAnalysis
                    )
                } catch (exc: Exception) {
                    // Log error
                }
            }, ContextCompat.getMainExecutor(context))
        }
    )
}

@Composable
fun BoundingBoxOverlay(
    detections: List<Detection>,
    sourceSize: android.util.Size
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        // Calculate scale to FIT/FILL
        // We used FILL_CENTER in PreviewView.

        val viewWidth = size.width
        val viewHeight = size.height
        val imgWidth = sourceSize.width.toFloat()
        val imgHeight = sourceSize.height.toFloat()

        val scale = maxOf(viewWidth / imgWidth, viewHeight / imgHeight)

        val scaledWidth = imgWidth * scale
        val scaledHeight = imgHeight * scale

        val offsetX = (viewWidth - scaledWidth) / 2
        val offsetY = (viewHeight - scaledHeight) / 2

        detections.forEach { detection ->
            val box = detection.boundingBox() // RectF

            // Map box to screen
            val left = box.left * scale + offsetX
            val top = box.top * scale + offsetY
            val right = box.right * scale + offsetX
            val bottom = box.bottom * scale + offsetY

            val rectSize = Size(right - left, bottom - top)
            val rectOffset = Offset(left, top)

            drawRect(
                color = Color.Green,
                topLeft = rectOffset,
                size = rectSize,
                style = Stroke(width = 5f)
            )
        }
    }
}
