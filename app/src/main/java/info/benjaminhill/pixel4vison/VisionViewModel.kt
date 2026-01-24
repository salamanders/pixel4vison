package info.benjaminhill.pixel4vison

import android.app.Application
import android.util.Log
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
    private var lastHeartbeatTime = System.currentTimeMillis()
    private var frameCounter = 0L
    private var totalFramesProcessed = 0L

    init {
        Log.i("VisionViewModel", "VisionViewModel created. Device Info:")
        Log.i("VisionViewModel", "  MANUFACTURER: ${android.os.Build.MANUFACTURER}")
        Log.i("VisionViewModel", "  MODEL: ${android.os.Build.MODEL}")
        Log.i("VisionViewModel", "  SDK_INT: ${android.os.Build.VERSION.SDK_INT}")
        Log.i("VisionViewModel", "  RELEASE: ${android.os.Build.VERSION.RELEASE}")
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

        // Heartbeat logic
        frameCounter++
        totalFramesProcessed++
        val now = System.currentTimeMillis()
        val delta = now - lastHeartbeatTime
        if (delta > 30_000) {
            val fps = (frameCounter * 1000) / delta.toDouble()
            Log.i("VisionViewModel", "Heartbeat: Inference running at %.2f FPS. Total frames: %d".format(fps, totalFramesProcessed))
            lastHeartbeatTime = now
            frameCounter = 0
        }

        // Convert to bitmap. This handles YUV to RGB conversion and rotation.
        // Pessimistic wrapping in case bitmap conversion fails on weird hardware
        val bitmap = try {
            imageProxy.toBitmap()
        } catch (e: Exception) {
            Log.e("VisionViewModel", "Failed to convert ImageProxy to Bitmap!", e)
            imageProxy.close()
            return
        }

        robotEye.detect(bitmap, timestampMs)

        // Close the image to allow the camera to produce the next frame
        imageProxy.close()
    }

    override fun onCleared() {
        super.onCleared()
        backgroundExecutor.shutdown()
    }
}
