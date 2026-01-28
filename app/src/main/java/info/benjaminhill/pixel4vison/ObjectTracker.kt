package info.benjaminhill.pixel4vison

import java.util.UUID
import kotlin.math.max
import kotlin.math.min

data class SimpleRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun width() = right - left
    fun height() = bottom - top
    fun centerX() = left + width() / 2
    fun centerY() = top + height() / 2
}

data class SimpleDetection(
    val label: String,
    val score: Float,
    val rect: SimpleRect
)

data class TrackedObject(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    var score: Float,
    var rect: SimpleRect,
    var staleness: Int = 0,
    var lastSeenTimestamp: Long
)

/**
 * Tracks objects across frames to provide stability and persistence.
 * Matches new detections to existing tracks using IoU and label matching.
 */
class ObjectTracker {
    private val trackedObjects = mutableListOf<TrackedObject>()

    /**
     * Updates the list of tracked objects with new detections.
     *
     * @param detections List of new detections from the current frame.
     * @param timestampMs Current frame timestamp.
     * @return Updated list of tracked objects.
     */
    fun process(detections: List<SimpleDetection>, timestampMs: Long): List<TrackedObject> {
        // Prepare a set of matched track IDs to know which ones were updated
        val matchedTrackIds = mutableSetOf<String>()

        // Sort detections by confidence to prioritize strong matches
        val sortedDetections = detections.sortedByDescending { it.score }

        for (detection in sortedDetections) {
            val label = detection.label
            val score = detection.score
            val box = detection.rect

            // Find best matching tracked object
            // Criteria: Same Label, IoU > Threshold, Not already matched this frame
            var bestMatch: TrackedObject? = null
            var bestIoU = 0f

            for (track in trackedObjects) {
                if (matchedTrackIds.contains(track.id)) continue
                if (track.label != label) continue

                val iou = calculateIoU(track.rect, box)
                if (iou > VisionConfig.IOU_THRESHOLD && iou > bestIoU) {
                    bestIoU = iou
                    bestMatch = track
                }
            }

            if (bestMatch != null) {
                // Update existing track
                bestMatch.rect = box
                bestMatch.score = score
                bestMatch.staleness = 0
                bestMatch.lastSeenTimestamp = timestampMs
                matchedTrackIds.add(bestMatch.id)
            } else {
                // Create new track
                val newTrack = TrackedObject(
                    label = label,
                    score = score,
                    rect = box,
                    staleness = 0,
                    lastSeenTimestamp = timestampMs
                )
                trackedObjects.add(newTrack)
                matchedTrackIds.add(newTrack.id)
            }
        }

        // Increment staleness for unmatched tracks and remove expired ones
        val iterator = trackedObjects.iterator()
        while (iterator.hasNext()) {
            val track = iterator.next()
            if (!matchedTrackIds.contains(track.id)) {
                track.staleness++
                if (track.staleness > VisionConfig.MAX_STALENESS) {
                    iterator.remove()
                }
            }
        }

        // Return a copy to avoid external modification issues
        return trackedObjects.toList()
    }

    // Made internal for testing if needed, or just private
    private fun calculateIoU(rect1: SimpleRect, rect2: SimpleRect): Float {
        val intersectionLeft = max(rect1.left, rect2.left)
        val intersectionTop = max(rect1.top, rect2.top)
        val intersectionRight = min(rect1.right, rect2.right)
        val intersectionBottom = min(rect1.bottom, rect2.bottom)

        if (intersectionRight < intersectionLeft || intersectionBottom < intersectionTop) {
            return 0f
        }

        val intersectionArea = (intersectionRight - intersectionLeft) * (intersectionBottom - intersectionTop)
        val area1 = (rect1.right - rect1.left) * (rect1.bottom - rect1.top)
        val area2 = (rect2.right - rect2.left) * (rect2.bottom - rect2.top)

        val unionArea = area1 + area2 - intersectionArea
        if (unionArea <= 0) return 0f // Should not happen for non-empty rects

        return intersectionArea / unionArea
    }
}
