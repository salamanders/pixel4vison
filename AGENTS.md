Rules when Developing

1. Don't flood the logcat. For example, a logging line for every frame is bad. Use throttled
   logging, maybe every 5 seconds.
2. Respect DRY - Don't Repeat Yourself. Simple, clean, elegant code is best.
3. Always try to use the latest version of code, functions, libraries, etc.
4. Sometimes the latest won't be compatible with the Pixel 4 hardware!

https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite2/float16/latest/efficientdet_lite2.tflite

### 1. The Image Analysis Strategy -- DONE

We do not use ImageCapture (for photos) or VideoCapture. We use ImageAnalysis. This use case
provides a continuous stream of buffers.

### 2. Resolution Strategy -- DONE

The Pixel 4 camera supports 12.2 MP (4032x3024). Processing 12 MP frames for a
model that expects 320x320 inputs is wasteful. It saturates the memory bus and burns CPU cycles on
downscaling.

Optimization: We configure the ResolutionSelector to target VGA (640x480). This
provides sufficient detail for the crop while drastically reducing memory bandwidth.

### 3. Latest -- DONE

STRATEGY_KEEP_ONLY_LATEST. If the inference engine takes 40ms but the camera delivers frames every
33ms, we must drop the intermediate frames.

### 4. Format -- DONE

The Pixel 4's sensor natively outputs YUV_420_888. The EfficientDet model expects RGB.

### 5. Rotation -- DONE

MediaPipe Integration: We use the MediaImageBuilder (part of MediaPipe) which can ingest the Android
Image object directly.

Rotation: This is a critical failure point. The Pixel 4 sensor is mounted at 90 degrees. The raw
buffer is landscape. If passed directly, the model sees a sideways world.

Solution: We extract the rotationDegrees from the ImageInfo provided by CameraX. In the modern
MediaPipe API, we can pass this rotation metadata to the MPImage, or we must physically rotate the
bitmap if using the GPU delegate in certain configurations that don't support metadata-based
rotation. For robustness, we implement a Bitmap conversion path where we use a transformation matrix
to physically rotate the image before inference. This incurs a slight CPU penalty but guarantees the
model "sees" upright objects.

### 6. Detection Parameters -- DONE

Running Mode: RunningMode.LIVE_STREAM. This informs the engine that there is temporal correlation
between frames (though primarily used for tracking models, it affects pipeline management).

Max Results: 25. This strictly satisfies the user's requirement to get the top 25 objects.

Score Threshold: We set a baseline, e.g., 0.3 (30%), to filter out noise. The API then sorts the
remaining detections by confidence score (descending) and returns the top 25.

### 7. Skip Frames -- DONE

We can limit inference to 10-15 FPS by dropping every other frame in the Analyzer. This cuts thermal
load by 50% with negligible impact on UX.