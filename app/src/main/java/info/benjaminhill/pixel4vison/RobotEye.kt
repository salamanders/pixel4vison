package info.benjaminhill.pixel4vison

import android.content.Context
import android.util.Log
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.components.containers.Detection
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector.ObjectDetectorOptions
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Wraps the MediaPipe ObjectDetector.
 * Handles initialization with GPU acceleration and fallback to CPU.
 * Emits detections via SharedFlow.
 */
class RobotEye(val context: Context) {
    private var detector: ObjectDetector? = null

    // SharedFlow allows emitting duplicated values (e.g. repeated empty lists when nothing is found)
    // which is necessary to drive the ObjectTracker staleness logic.
    private val _detections = MutableSharedFlow<List<Detection>>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    ).apply {
        tryEmit(emptyList())
    }
    val detections = _detections.asSharedFlow()

    /**
     * Initializes the object detector.
     * Attempts to use GPU delegate first, falls back to CPU on failure.
     */
    fun initialize() {
        Log.d(TAG, "Initializing detector with GPU delegate")
        // 1. Configure the accelerator
        // on Pixel 4, Delegate.GPU uses the Adreno 640.
        // It is fast and stable for this model.
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath(VisionConfig.MODEL_ASSET_PATH)
            .setDelegate(Delegate.GPU)
            .build()

        // 2. Build the Detector Options
        val options = ObjectDetectorOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setScoreThreshold(VisionConfig.SCORE_THRESHOLD)
            .setMaxResults(VisionConfig.MAX_RESULTS)
            .setResultListener { result, _ ->
                _detections.tryEmit(result.detections())
            }
            .setErrorListener { e ->
                // LineageOS GPU driver crash fallback
                Log.e(TAG, "GPU Failed, trying CPU", e)
                fallbackToCPU()
            }
            .build()

        try {
            detector = ObjectDetector.createFromOptions(context, options)
            Log.w(TAG, "Detector initialized successfully with GPU")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create detector with GPU", e)
            fallbackToCPU()
        }
    }

    private fun fallbackToCPU() {
        Log.w(TAG, "Falling back to CPU delegate")
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath(VisionConfig.MODEL_ASSET_PATH)
            .setDelegate(Delegate.CPU) // reliable fallback
            .build()

        val options = ObjectDetectorOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setScoreThreshold(VisionConfig.SCORE_THRESHOLD)
            .setMaxResults(VisionConfig.MAX_RESULTS)
            .setResultListener { result, _ ->
                _detections.tryEmit(result.detections())
            }
            .build()

        detector = ObjectDetector.createFromOptions(context, options)
        Log.w(TAG, "Detector initialized successfully with CPU")
    }

    /**
     * Performs object detection on the provided image.
     *
     * @param mpImage The MediaPipe Image object.
     * @param timestampMs The timestamp of the frame in milliseconds.
     * @param imageProcessingOptions Options including image rotation.
     */
    fun detect(
        mpImage: MPImage,
        timestampMs: Long,
        imageProcessingOptions: ImageProcessingOptions
    ) {
        if (detector == null) {
            Log.w(TAG, "Detect called but detector is null")
            return
        }
        detector?.detectAsync(mpImage, imageProcessingOptions, timestampMs)
    }

    companion object {
        const val TAG = "RobotEye"
    }
}
