# Smart Gaze for Android

This folder holds the Smart Gaze Android app. See the [main README](../README.md) for what it does.

## Code map (`app/src/main/java/com/smartgaze/app`)

| Part | Classes |
|---|---|
| Service (runs in the background) | `SmartGazeService` |
| Face tracking | `FaceTracker`, `CameraStarter`, `TripleBlinkDetector` |
| Distance alert | `DistanceAlert` (iris size → cm; green at 30–45 cm) |
| Cursor and actions | `CursorMover`, `ActionRunner`, `TouchGestures` |
| On-screen overlays | `OverlayManager`, `TouchFeedbackView`, `CameraPreviewOverlay`, `StatusBanner` |
| Hold-to-press | `HoldTimer`, `ReelButtons`, `HomePageTurner` |
| Action menu | `ActionMenuView`, `ActionMenuLogic`, `MenuTile`, `CaregiverContact` |
| Voice assistant | `VoiceAssistant`, `WakeListener`, `WakePhrase`, `VoiceCommand`, `UrduText`, `VoiceMatch`, `VoiceActions`, `VoiceActivity` |
| Screen detection | `ScreenWatcher`, `ReelDetector` |
| Settings | `GestureSettings`, `CursorSettings` |
| Screens | `MainActivity`, `GesturesActivity`, `GestureStrengthActivity`, `CursorSettingsActivity`, `ContactActivity`, `VoiceActivity`, `PermissionHelpActivity`, `TutorialActivity`, `PhoneStandActivity` |

Every class starts with a short `[Urdu]` comment explaining what it does.

## Build

You need Android Studio and a real Android phone (the app uses the camera).

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew installDebug
```
