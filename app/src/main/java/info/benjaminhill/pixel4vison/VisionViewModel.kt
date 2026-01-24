package info.benjaminhill.pixel4vison

import android.app.Application
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.lifecycle.AndroidViewModel
import com.google.mediapipe.tasks.components.containers.Detection
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class VisionViewModel(application: Application) : AndroidViewModel(application) {

    private val robotEye = RobotEye(application)

    // Executor for the camera analysis
    val backgroundExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var lastProcessedTimestampMs: Long = 0

    init {
        robotEye.initialize()
    }

    val detections: StateFlow<List<Detection>> = robotEye.detections

    /**
     * Analyzer that converts the camera frame to a Bitmap and passes it to RobotEye.
     */
    val analyzer = ImageAnalysis.Analyzer { imageProxy ->
        processImage(imageProxy)
    }

    private fun processImage(imageProxy: ImageProxy) {
        // Use the frame timestamp for MediaPipe
        val timestampMs = imageProxy.imageInfo.timestamp / 1_000_000

        // Limit to ~15 FPS (67ms)
        if (timestampMs - lastProcessedTimestampMs < 67) {
            imageProxy.close()
            return
        }

        lastProcessedTimestampMs = timestampMs

        // Convert to bitmap. This handles YUV to RGB conversion and rotation.
        val bitmap = imageProxy.toBitmap()

        robotEye.detect(bitmap, timestampMs)

        // Close the image to allow the camera to produce the next frame
        imageProxy.close()
    }

    override fun onCleared() {
        super.onCleared()
        backgroundExecutor.shutdown()
    }
}
