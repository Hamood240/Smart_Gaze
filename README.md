# Smart Gaze

Smart Gaze lets a person control an Android phone **without using their hands**.
The front camera follows the head, and a few simple face gestures do the rest.
It is made for people who can't use a touch screen, and for the people who look after them.

Smart Gaze is built on Google's open-source [Project Gameface](https://github.com/google/project-gameface)
(Apache 2.0). See [NOTICE](NOTICE) for the credit and what we changed.

## How you use it

| Control | What it does |
|---|---|
| **Move your head** | Moves the cursor, like a mouse. |
| **Blink three times** | Taps where the cursor is: open apps, press buttons, pick menu tiles. |
| **Tilt your mouth to the right** | Brings the cursor back to the centre of the screen. |
| **Hold the cursor still for 2 seconds** | Presses Back, the menu button and the reel up/down buttons, and turns home-screen pages at the left/right edges. A ring fills up while you hold. |

## What we built

- **Triple blink to tap**, tuned so normal blinking doesn't tap by accident.
- **Hold-to-press controls** with a filling ring: Back and menu corner buttons, reel buttons and home-screen page turning.
- **Reel buttons** for YouTube Shorts, Instagram Reels, Facebook Reels and TikTok.
- **Action menu**: Call, Help, Pain, Water, Food, Washroom, Medicine, Home and Lock screen.
- **Caregiver contact**: save one phone number. The message tiles send it an SMS and Call rings it.
- **Distance alert**: a green or red pill on the camera box shows whether the phone is at the best distance (30–45 cm) and which way to move it. When the box is minimised, its face icon turns green or red instead.
- **Voice assistant** (on/off switch on the main screen): say "Hey Smart Gaze", then one command in English or Roman Urdu: open apps, search, call and text people by name, WhatsApp messages and calls, type and send, tap buttons by name, scroll reels and move around the phone. The wake phrase is heard offline on the phone (Vosk), so reels and videos can't trigger it; videos pause while it listens. Calls and messages always ask "yes" first. The command itself is turned into text by the phone's own speech service.
- **New design**: calm paper-and-teal colours, our own logo and simpler screens.
- **Simpler code**: clear class and method names, Roman Urdu comments, and only the four controls above.

## Project layout

- [`Android/`](Android/) – the Smart Gaze app (Java). Start here.

## Build and run

1. Open the `Android` folder in Android Studio and let it sync.
2. Connect an Android phone (a real camera is needed) and press Run.
3. On the phone, allow the camera and turn on **Smart Gaze** in Settings → Accessibility.

Command line, from `Android/`:

```
./gradlew assembleDebug          # build
./gradlew testDebugUnitTest      # unit tests
./gradlew installDebug           # install on a connected phone
```

## Face tracking model

Smart Gaze uses Google's MediaPipe
[Face Landmarker](https://developers.google.com/mediapipe/solutions/vision/face_landmarker).
It finds face points and expression scores on the phone; no face images are stored or sent anywhere.

## Not for

Smart Gaze is not meant for life-critical decisions. The Help and Call tiles are a convenience and
don't replace emergency services.

## License

Apache License 2.0 – see [LICENSE](LICENSE). Parts of the code are © Google LLC (Project Gameface);
our additions are © the Smart Gaze team.
