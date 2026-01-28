package info.benjaminhill.pixel4vison

/**
 * centralized configuration for the Vision application.
 * Contains constants for camera, model, tracking, and audio settings.
 */
object VisionConfig {
    /** Minimum time between processed frames in milliseconds. Target ~15 FPS. */
    const val MIN_FRAME_INTERVAL_MS = 67L

    /** Minimum confidence score for object detection (0.0 - 1.0). */
    const val SCORE_THRESHOLD = 0.3f

    /** Maximum number of detection results to return. */
    const val MAX_RESULTS = 25

    /** Asset path for the TensorFlow Lite model. */
    const val MODEL_ASSET_PATH = "efficientdet_lite2.tflite"

    /** Number of frames an object persists without being detected before removal. */
    const val MAX_STALENESS = 10

    /** Intersection over Union threshold for matching detections to tracked objects. */
    const val IOU_THRESHOLD = 0.5f

    /** Cooldown period in milliseconds before greeting the same label again. */
    const val SPEAKER_COOLDOWN_MS = 10_000L
}
