package info.benjaminhill.pixel4vison

import android.graphics.Paint
import android.graphics.Rect
import android.util.Log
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mediapipe.tasks.components.containers.Detection
import java.util.concurrent.ExecutorService
import kotlin.math.absoluteValue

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
            onSourceSizeChanged = { size ->
                if (sourceSize != size) {
                    Log.i("CameraScreen", "Source resolution changed: $size")
                    sourceSize = size
                }
            }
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
            Log.i("CameraScreen", "Requesting ProcessCameraProvider...")
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()
                Log.i("CameraScreen", "CameraProvider obtained.")

                Log.i("CameraScreen", "Resolution Strategy: RATIO_4_3, 640x480 (CLOSEST_HIGHER_THEN_LOWER)")
                val resolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO))
                    .setResolutionStrategy(ResolutionStrategy(android.util.Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                    .build()

                // Preview
                val preview = Preview.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .build()
                preview.surfaceProvider = previewView.surfaceProvider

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
                    Log.i("CameraScreen", "Unbinding all use cases and binding to lifecycle...")
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageAnalysis
                    )
                    Log.i("CameraScreen", "Camera bound successfully.")
                } catch (exc: Exception) {
                    Log.e("CameraScreen", "Camera binding failed: ${exc.message}", exc)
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
    // Reusing Paint objects to avoid allocation in onDraw
    val textPaint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 40f
            isAntiAlias = true
        }
    }

    val bgPaint = remember {
        Paint().apply {
            color = android.graphics.Color.BLACK
            alpha = 128 // 50% transparent
            style = Paint.Style.FILL
        }
    }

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
            val category = detection.categories().firstOrNull()
            val categoryName = category?.categoryName() ?: "Unknown"
            val score = category?.score() ?: 0f

            // Generate color from class name
            val hue = (categoryName.hashCode().absoluteValue % 360).toFloat()
            val colorInt = android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))
            val boxColor = Color(colorInt)

            // Map box to screen
            val left = box.left * scale + offsetX
            val top = box.top * scale + offsetY
            val right = box.right * scale + offsetX
            val bottom = box.bottom * scale + offsetY

            val rectSize = Size(right - left, bottom - top)
            val rectOffset = Offset(left, top)

            drawRect(
                color = boxColor,
                topLeft = rectOffset,
                size = rectSize,
                style = Stroke(width = 5f)
            )

            // Draw label
            drawIntoCanvas { canvas ->
                val label = "$categoryName ${(score * 100).toInt()}%"
                val bounds = Rect()
                textPaint.getTextBounds(label, 0, label.length, bounds)

                val textWidth = bounds.width().toFloat()
                val textHeight = bounds.height().toFloat()
                val padding = 8f

                // Position: Bottom-Right inside the box
                val textX = right - textWidth - padding
                val textY = bottom - padding

                // Background Box
                val bgLeft = textX - padding
                val bgTop = textY - textHeight - padding
                val bgRight = right
                val bgBottom = bottom

                canvas.nativeCanvas.drawRect(bgLeft, bgTop, bgRight, bgBottom, bgPaint)
                canvas.nativeCanvas.drawText(label, textX, textY, textPaint)
            }
        }
    }
}
