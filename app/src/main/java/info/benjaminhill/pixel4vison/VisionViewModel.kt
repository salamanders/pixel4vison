package info.benjaminhill.pixel4vison

import android.app.Application
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.Detection
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * ViewModel for the Vision application.
 * Manages the camera analysis, object detection, and tracking pipeline.
 * Exposes tracked objects to the UI.
 */
class VisionViewModel(application: Application) : AndroidViewModel(application) {

    private val robotEye = RobotEye(application)
    private val speaker = Speaker(application)

    // Executor for the camera analysis
    val backgroundExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var lastProcessedTimestampMs: Long = 0

    private val objectTracker = ObjectTracker()
    private val _trackedObjects = MutableStateFlow<List<TrackedObject>>(emptyList())
    val trackedObjects: StateFlow<List<TrackedObject>> = _trackedObjects

    init {
        robotEye.initialize()
        viewModelScope.launch {
            robotEye.detections.collect { detectionList ->
                val simpleDetections = detectionList.map { detection ->
                    val box = detection.boundingBox()
                    val category = detection.categories().firstOrNull()
                    SimpleDetection(
                        label = category?.categoryName() ?: "Unknown",
                        score = category?.score() ?: 0f,
                        rect = SimpleRect(box.left, box.top, box.right, box.bottom)
                    )
                }

                val tracks = objectTracker.process(simpleDetections, System.currentTimeMillis())
                _trackedObjects.value = tracks

                tracks.filter { it.staleness == 0 }.forEach { track ->
                    speaker.greet(track.label)
                }
            }
        }
    }

    // Updated to SharedFlow to match RobotEye's emission type
    val detections: SharedFlow<List<Detection>> = robotEye.detections

    /**
     * Analyzer that converts the camera frame to a Bitmap and passes it to RobotEye.
     */
    val analyzer = ImageAnalysis.Analyzer { imageProxy ->
        processImage(imageProxy)
    }

    /**
     * Processes a single camera frame.
     * Converts to Bitmap, handles rotation, and passes to detector.
     * Enforces frame rate limiting to save resources.
     *
     * @param imageProxy The camera frame to process.
     */
    private fun processImage(imageProxy: ImageProxy) {
        // Use the frame timestamp for MediaPipe
        val timestampMs = imageProxy.imageInfo.timestamp / 1_000_000

        // Limit to ~15 FPS (67ms)
        if (timestampMs - lastProcessedTimestampMs < VisionConfig.MIN_FRAME_INTERVAL_MS) {
            imageProxy.close()
            return
        }

        lastProcessedTimestampMs = timestampMs

        // 1. Convert to bitmap. This handles YUV to RGB conversion efficiently.
        // NOTE: toBitmap() does NOT rotate the image; it preserves sensor orientation.
        val bitmap = imageProxy.toBitmap()

        // 2. Create MPImage from the bitmap
        val mpImage = BitmapImageBuilder(bitmap).build()

        // 3. Pass rotation via ImageProcessingOptions so MediaPipe rotates internally.
        // This ensures detections are relative to the "upright" image.
        val imageProcessingOptions = ImageProcessingOptions.builder()
            .setRotationDegrees(imageProxy.imageInfo.rotationDegrees)
            .build()

        robotEye.detect(mpImage, timestampMs, imageProcessingOptions)

        // Close the image to allow the camera to produce the next frame
        imageProxy.close()
    }

    override fun onCleared() {
        super.onCleared()
        backgroundExecutor.shutdown()
        speaker.shutdown()
    }
}
