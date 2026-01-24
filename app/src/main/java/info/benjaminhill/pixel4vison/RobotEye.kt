package info.benjaminhill.pixel4vison

import android.content.Context
import android.util.Log
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector.ObjectDetectorOptions

class RobotEye(val context: Context) {
    private var detector: ObjectDetector? = null

    fun initialize() {
        // 1. Configure the accelerator
        // on Pixel 4, Delegate.GPU uses the Adreno 640.
        // It is fast and stable for this model.
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath("efficientdet_lite0.tflite")
            .setDelegate(Delegate.GPU)
            .build()

        // 2. Build the Detector Options
        val options = ObjectDetectorOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setScoreThreshold(0.5f)
            .setMaxResults(5)
            .setResultListener { result, _ ->
                // Your robot logic here
            }
            .setErrorListener { e ->
                // LineageOS GPU driver crash fallback
                Log.e("RobotEye", "GPU Failed, trying CPU", e)
                fallbackToCPU()
            }
            .build()

        try {
            detector = ObjectDetector.createFromOptions(context, options)
        } catch (e: Exception) {
            fallbackToCPU()
        }
    }

    private fun fallbackToCPU() {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath("efficientdet_lite0.tflite")
            .setDelegate(Delegate.CPU) // reliable fallback
            .build()

        val options = ObjectDetectorOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setResultListener { result, _ -> /* logic */ }
            .build()

        detector = ObjectDetector.createFromOptions(context, options)
    }
}