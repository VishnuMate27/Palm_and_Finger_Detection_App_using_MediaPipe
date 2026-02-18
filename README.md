# Palm & Finger Detection App

A native Android application that captures palm images using a custom CameraX camera to detect the number of fingers and extract minutiae points of each finger. After palm detection, individual fingers are validated against the stored minutiae records to verify identity.

## Architecture

**MVVM (Model-View-ViewModel)** architecture with the following layers:

```
com.example.aiapplication/
├── base/           → BaseActivity (permission handling, fragment management)
├── model/          → Data classes (HandData, LuminosityData, DetectionState)
├── repository/     → DetectionRepository (data management, detection logic)
├── viewmodel/      → CameraViewModel (UI state management)
├── analyzer/       → HandDetectionHelper, LuminosityAnalyzer, BlurDetector, MinutiaeExtractor
├── ui/             → Fragments (Home, PalmDetection, FingerDetection, Result)
│   └── overlay/    → Custom views (PalmOverlayView, FingerOverlayView)
└── utils/          → FileUtils, ImageUtils, DeviceUtils
```

## How to Build and Run

### Prerequisites
- Android Studio Ladybug or newer
- Android SDK 35
- A physical Android device with a camera (emulator won't work well for hand detection)

### Steps
1. Clone the repository
2. Open the project in Android Studio
3. Wait for Gradle sync to complete (it will download MediaPipe and CameraX dependencies)
4. Connect a physical Android device via USB (enable USB debugging)
5. Click **Run** (or `Shift+F10`)
6. Grant camera permission when prompted

### Usage Flow
1. **Home Screen** → Tap "Start Scanning"
2. **Palm Detection** → Show your palm (palm side up, fingers extended)
   - Tap "Detect" to detect hand landmarks
   - The app will display left/right hand and finger count
   - Tap "Capture Palm" once a hand is detected
3. **Finger Detection** → Show individual fingers one at a time
   - Progress shows which finger to scan (1/5, 2/5, etc.)
   - Each finger is validated against the palm minutiae
   - If another person's finger is shown → "Finger does not match"
   - If wrong hand's finger is shown → "Incorrect Finger"
4. **Results Screen** → View blur score, brightness, focus distance, and all captured image details

## Approach & Challenges

### Hand Detection
Used Google's **MediaPipe Hand Landmarker** which provides 21 hand landmarks with handedness classification. This is a lightweight on-device model (~7.6MB) that runs efficiently on mobile.
Challenge: When using a front-facing camera, the image is mirrored, so MediaPipe detects the hand correctly in the mirrored space, but the handedness label gets flipped relative to reality.

### Minutiae Extraction & Matching
Since this uses a regular camera (not a fingerprint scanner), "minutiae" extraction is adapted:
Major challenge: MediaPipe's hand detection is optimized for general hand pose estimation, not minutiae extraction. To adapt it for our use case, we focused on extracting geometric features (e.g., finger lengths, angles) and texture histograms around the landmarks to create a unique "fingerprint" for each finger.
- During palm detection: Extract per-finger feature vectors using landmark geometry + texture histograms
- During finger detection: Compare incoming finger features against stored palm data using cosine similarity + Euclidean distance

### Dorsal Side Detection
Used MediaPipe's z-coordinate data combined with thumb-to-pinky relative positioning to determine if the palm/dorsal side is facing the camera.

### Luminosity Analysis
CameraX ImageAnalysis pipeline calculates average luminosity from Y-plane of YUV frames. Automatically adjusts exposure compensation based on detected light conditions.

### Blur Detection
Implemented Laplacian variance method: computes the variance of the Laplacian filter response over the grayscale image. Low variance indicates a blurry image.

## Error Handling
- if Camera permission denied then Graceful fallback with toast message
- if Hand detection initialization failure then User notified, navigation prevented
- if Blurry image then User prompted to recapture
- if Camera binding failure then Logged and user notified
- if Image capture failure then Error toast with recovery

### References
- [MediaPipe Hand Landmarker](https://developers.google.com/mediapipe/solutions/vision/hand_landmarker)
- [MediaPipe Hand Detection Android Example (Github Repo)](https://github.com/google-ai-edge/mediapipe-samples/tree/main/examples/hand_landmarker/android)