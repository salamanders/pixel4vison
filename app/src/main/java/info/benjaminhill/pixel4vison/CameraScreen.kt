package info.benjaminhill.pixel4vison

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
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
    val trackedObjects by viewModel.trackedObjects.collectAsState()

    // Pass the raw buffer size (usually 640x480)
    var sourceSize by remember { mutableStateOf(android.util.Size(1, 1)) }

    Box(modifier = Modifier.fillMaxSize()) {
        CameraPreview(
            analyzer = viewModel.analyzer,
            backgroundExecutor = viewModel.backgroundExecutor,
            onSourceSizeChanged = { size -> sourceSize = size }
        )

        BoundingBoxOverlay(
            trackedObjects = trackedObjects,
            sourceSize = sourceSize,
            rotationDegrees = 90 // Pixel 4 back camera rotation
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
                    .setAspectRatioStrategy(
                        AspectRatioStrategy(
                            AspectRatio.RATIO_4_3,
                            AspectRatioStrategy.FALLBACK_RULE_AUTO
                        )
                    )
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            android.util.Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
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
                    // MediaPipe returns coordinates relative to the input buffer (landscape)
                    onSourceSizeChanged(android.util.Size(imageProxy.width, imageProxy.height))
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
    trackedObjects: List<TrackedObject>,
    sourceSize: android.util.Size,
    rotationDegrees: Int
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
        val viewWidth = size.width
        val viewHeight = size.height

        // After rotation, width and height are swapped
        val rotatedWidth =
            if (rotationDegrees == 90 || rotationDegrees == 270) sourceSize.height else sourceSize.width
        val rotatedHeight =
            if (rotationDegrees == 90 || rotationDegrees == 270) sourceSize.width else sourceSize.height

        val scale = maxOf(viewWidth / rotatedWidth, viewHeight / rotatedHeight)
        val offsetX = (viewWidth - rotatedWidth * scale) / 2
        val offsetY = (viewHeight - rotatedHeight * scale) / 2

        trackedObjects.forEach { track ->
            val alphaFactor = 1f - (track.staleness * 0.1f)
            if (alphaFactor <= 0f) return@forEach

            val box = track.rect

            // 1. Rotate the box relative to its source dimensions
            val matrix = Matrix()
            matrix.postTranslate(-sourceSize.width / 2f, -sourceSize.height / 2f)
            matrix.postRotate(rotationDegrees.toFloat())
            if (rotationDegrees == 90 || rotationDegrees == 270) {
                matrix.postTranslate(sourceSize.height / 2f, sourceSize.width / 2f)
            } else {
                matrix.postTranslate(sourceSize.width / 2f, sourceSize.height / 2f)
            }

            val rotatedBox = RectF(box.left, box.top, box.right, box.bottom)
            matrix.mapRect(rotatedBox)

            // 2. Scale and offset for the UI
            val left = rotatedBox.left * scale + offsetX
            val top = rotatedBox.top * scale + offsetY
            val right = rotatedBox.right * scale + offsetX
            val bottom = rotatedBox.bottom * scale + offsetY

            val categoryName = track.label
            val score = track.score
            val hue = (categoryName.hashCode().absoluteValue % 360).toFloat()
            val boxColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))).copy(alpha = alphaFactor)

            drawRect(
                color = boxColor,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                style = Stroke(width = 5f)
            )

            // Update Paint alpha for this iteration
            textPaint.alpha = (255 * alphaFactor).toInt()
            bgPaint.alpha = (128 * alphaFactor).toInt()

            drawIntoCanvas { canvas ->
                val label = "$categoryName ${(score * 100).toInt()}%"
                val bounds = android.graphics.Rect()
                textPaint.getTextBounds(label, 0, label.length, bounds)
                canvas.nativeCanvas.drawRect(
                    left,
                    top,
                    left + bounds.width() + 16f,
                    top + bounds.height() + 16f,
                    bgPaint
                )
                canvas.nativeCanvas.drawText(
                    label,
                    left + 8f,
                    top + bounds.height() + 8f,
                    textPaint
                )
            }
        }
    }
}
