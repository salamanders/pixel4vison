package info.benjaminhill.pixel4vison

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.Detection
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector.ObjectDetectorOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class RobotEye(val context: Context) {
    private var detector: ObjectDetector? = null

    private val _detections = MutableStateFlow<List<Detection>>(emptyList())
    val detections = _detections.asStateFlow()

    fun initialize() {
        Log.i("RobotEye", "Initializing RobotEye...")

        // Pessimistic check: Does the model exist?
        try {
            context.assets.open("efficientdet_lite2.tflite").use {
                Log.d("RobotEye", "Model file 'efficientdet_lite2.tflite' found. Size: ${it.available()} bytes")
            }
        } catch (e: Exception) {
            Log.e("RobotEye", "CRITICAL: Model file 'efficientdet_lite2.tflite' NOT FOUND!", e)
        }

        // 1. Configure the accelerator
        // on Pixel 4, Delegate.GPU uses the Adreno 640.
        // It is fast and stable for this model.
        Log.i("RobotEye", "Configuring options with GPU Delegate...")
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath("efficientdet_lite2.tflite")
            .setDelegate(Delegate.GPU)
            .build()

        // 2. Build the Detector Options
        val options = ObjectDetectorOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setScoreThreshold(0.3f)
            .setMaxResults(25)
            .setResultListener { result, _ ->
                _detections.update { result.detections() }
            }
            .setErrorListener { e ->
                // LineageOS GPU driver crash fallback
                Log.e("RobotEye", "GPU Async Error: ${e.message}. Trying CPU fallback.", e)
                fallbackToCPU()
            }
            .build()

        try {
            Log.i("RobotEye", "Creating ObjectDetector with GPU options...")
            detector = ObjectDetector.createFromOptions(context, options)
            Log.i("RobotEye", "GPU ObjectDetector initialized successfully.")
        } catch (e: Exception) {
            Log.e("RobotEye", "GPU Initialization Failed immediately: ${e.message}", e)
            fallbackToCPU()
        }
    }

    private fun fallbackToCPU() {
        Log.w("RobotEye", "Attempting Fallback to CPU Delegate...")
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath("efficientdet_lite2.tflite")
            .setDelegate(Delegate.CPU) // reliable fallback
            .build()

        val options = ObjectDetectorOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setScoreThreshold(0.3f)
            .setMaxResults(25)
            .setResultListener { result, _ ->
                _detections.update { result.detections() }
            }
            .build()

        try {
            detector = ObjectDetector.createFromOptions(context, options)
            Log.i("RobotEye", "CPU ObjectDetector initialized successfully.")
        } catch (e: Exception) {
            Log.e("RobotEye", "CRITICAL: CPU ObjectDetector Initialization Failed! Vision system is down.", e)
        }
    }

    fun detect(bitmap: Bitmap, timestampMs: Long) {
        if (detector == null) {
            Log.e("RobotEye", "detect() called but detector is null! Initialization must have failed.")
            return
        }
        val mpImage = BitmapImageBuilder(bitmap).build()
        detector?.detectAsync(mpImage, timestampMs)
    }
}
