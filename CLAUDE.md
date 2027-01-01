# Smart Gaze (built on Google Project Gameface) — overview

Hands-free mouse/touch control from **head movement + facial gestures**, using a front
camera and **MediaPipe Face Landmarker** (478 landmarks + 52 blendshape scores). Forked from
Google's open-source `google/project-gameface` (Apache 2.0). The app is in `Android/`: a
virtual cursor over the whole phone, built as an **AccessibilityService** (Java). Upstream's
`Windows/` desktop app (Python) was removed from our repo on 2026-12-28; it's still in
`google/project-gameface` if ever needed.

Related project: `C:\Users\Hamood\AndroidStudioProjects\smart-gaze-system_` (our own Kotlin
eye-gaze app). Gameface steers with **head motion**, which is far steadier than eye gaze.
The direction from that work: eye gaze for coarse jumps, head for fine control and snapping,
big targets.

## Git

- Remotes: `origin` = google/project-gameface (upstream, read only),
  `smartgaze` = `github.com/Hamood240/Smart_Gaze` (**ours, push here**).
- Branches: `main` tracks upstream (`daceab7`). Our work is on `feature/triple-blink-dwell`,
  pushed to `smartgaze/main`.
- Pushed 2026-12-25 as `db31e57`: redesign, hold-to-press, Action menu, contact, gesture
  clean-up. After that (2026-12-25, run `git status`): the **rename pass**, see below.
- **Rename pass (2026-12-25, user's decision):** package `com.smartgaze.app` (was
  `com.google.projectgameface`), every class/method/field/layout renamed to say what it does,
  Roman Urdu comments (`[Urdu]` block on each class, `//` line on main methods), new README,
  NOTICE and `Android/README.md`. **Keep the Google credit** (user agreed): Google-origin files
  keep `Copyright 2024 Google LLC` plus a "Modified by the Smart Gaze team" line; files we wrote
  have a `Copyright 2026 Smart Gaze team` Apache header. Don't strip the credit to hide the
  origin (license requires it; we declined that request). New names in comments should stay
  Roman Urdu + short English javadoc.
- **The app has exactly four controls (user's decision, 2026-12-25):** head movement moves the
  cursor; a **triple blink** taps (opens apps, picks menu tiles); tilting the **mouth to the
  right** brings the cursor back to the centre; **holding the cursor still for 2 s** presses
  Back, the menu button, the reel up/down buttons and the home-screen edges. Everything else
  (drag, pause, swipe/Home/Back/Notifications/All-apps gestures, the gesture picker, general
  dwell click, edge "teleport", gesture-steadiness and hold-time settings) was removed. Don't
  add other gestures back unless asked.
- Our commits (2026-12-13): `f2e6b3f` AGP 8.5.2 / Gradle 8.7 (needed for the current Android
  Studio JDK), and `6946184` triple blink, dwell click, nav buttons, reel buttons and fixes.

---

## Android app (`Android/`)

- Package / applicationId `com.smartgaze.app`, minSdk 27, target/compile 34, Java 8
  source level. Deps: MediaPipe `tasks-vision:0.10.8`, CameraX 1.3.1, AutoValue; tests use
  JUnit 4 + Robolectric 4.11.1.
- Model: `app/src/main/assets/face_landmarker.task` (the `download_tasks.gradle` preBuild
  task downloads it if missing).
- Build/test: open `Android/` in Android Studio, or run `gradlew.bat assembleDebug` /
  `gradlew.bat testDebugUnitTest` from `Android/`. It needs a **physical device** (camera).
  After installing, enable the accessibility service on the phone.
- Debug state on device:
  `adb shell dumpsys activity service com.smartgaze.app/.SmartGazeService`
  (service state, side menu / reel buttons shown, reel watcher stats).

### Runtime pipeline

```
CameraX ImageAnalysis (≈300x400 RGBA, keep-latest, ≥30 ms apart)
  └─► FaceTracker (own HandlerThread): rotate/mirror/scale to 213x160 → detectAsync (GPU)
        └─ result callback: forehead landmark #8 → currHeadX/Y (image px)
                            52 blendshapes → latestScores (fresh array per frame, volatile)
                            TripleBlinkDetector.onFaceFrame(...)   ← triple blink runs here
SmartGazeService.tick  (main thread, every 16 ms)
  ├─ CursorMover.moveCursor(head XY)   → cursor XY on screen
  ├─ OverlayManager: draw cursor, hover outline on our buttons
  ├─ prepareTripleBlink()  (enable the detector, remember where the cursor was when the blinks began)
  ├─ handleFaceAction()           (triple blink → SELECT, mouth right → CENTER_CURSOR → ActionRunner)
  └─ updateHoldControls()       (hold-to-press: corner buttons, reel buttons, home-screen edges)
```

**Cursor movement is relative, joystick-free "mouse" style.** Each tick:
velocity = Δ(forehead position) × per-direction speed (`slider × 175`), then exponential
smoothing `step = (smooth*prevStep + vel/gapFrames)/(smooth+1)`, added to the cursor and
clamped to the screen. Head *displacement*, not head pose, drives it. **Centre:** when the mouth
gesture passes its strength the cursor jumps to the centre and stays there while the mouth is
held (`holdingAtCenter`); after release the head moves it again (no jump, the head history keeps
updating meanwhile).

### Service states (`SmartGazeService.ServiceState`)
`ENABLE` (moves + gestures), `DISABLE` (camera off), `PREVIEW` = preview mode used by the
gesture-strength page (streams one score back to the UI). Broadcasts carry the ordinal, so
always send `ServiceState.X.ordinal()`, never a number.

### Settings app ↔ service: broadcasts + SharedPreferences
All settings live in SharedPreferences **`"SmartGazeSettings"`**. Activities write a key,
then broadcast so the running service reloads it:
- `com.smartgaze.app.RELOAD_CURSOR_SETTINGS` (+`configName`) → `CursorSettings`
- `com.smartgaze.app.RELOAD_GESTURE_SETTINGS` (+`configName`) → `GestureSettings`
- `com.smartgaze.app.SET_com.smartgaze.app.SERVICE_STATE` (+`state` ordinal), `com.smartgaze.app.ASK_com.smartgaze.app.SERVICE_STATE` → reply `com.smartgaze.app.SERVICE_STATE[_GESTURE]`
- `com.smartgaze.app.SCORE_PREVIEW` (+`blendshapesName`) → service broadcasts `{blendshapeName}` with `score`
- `com.smartgaze.app.CAMERA_BOX_IN` / `com.smartgaze.app.CAMERA_BOX_OUT` → camera box animation

### Screens and onboarding (user flow)
```
MainActivity (launcher, splash theme)
 ├─ first launch (pref KEY_FIRST_RUN): save default gesture strengths → TutorialActivity
 ├─ "Use Smart Gaze" switch → startFaceControl(): needs accessibility enabled + CAMERA permission,
 │     then startService + broadcast com.smartgaze.app.SET_com.smartgaze.app.SERVICE_STATE(ENABLE) + com.smartgaze.app.CAMERA_BOX_OUT.
 │     Switching it off broadcasts com.smartgaze.app.SET_com.smartgaze.app.SERVICE_STATE(DISABLE). The toggle state is synced
 │     from the service's com.smartgaze.app.SERVICE_STATE reply (com.smartgaze.app.ASK_com.smartgaze.app.SERVICE_STATE on resume).
 ├─ permission dialogs: camera first, then "full control" (accessibility). Deny →
 │     PermissionHelpActivity (explains, "Settings" button back to Main, or exit).
 │     Allow on accessibility → Settings.ACTION_ACCESSIBILITY_SETTINGS.
 ├─ speedRow → CursorSettingsActivity ("Cursor"): ± buttons + SeekBars (0–10) for up/down/left/right
 │     speed and pointer smoothing (table-driven `ROWS`). Each change: putInt + com.smartgaze.app.RELOAD_CURSOR_SETTINGS.
 ├─ bindingRow → GesturesActivity ("Gestures"): two rows, Select (triple blink) and Center the
 │     cursor (mouth right), each showing "<gesture> · strength N", plus a "Hold to press" note
 │     └─ GestureStrengthActivity (extra `eventType` only): live score bar from the service
 │        (PREVIEW + com.smartgaze.app.SCORE_PREVIEW), Bigger/Smaller, Done → `saveStrength`.
 ├─ contactRow → ContactActivity
 └─ helpButton → TutorialActivity (player + one icon per video) → PhoneStandActivity
```

### UI and branding: "Smart Gaze" (2026-12-19)
The app is branded **Smart Gaze** (`app_name`). No Google or Gameface names or logos are shown
anywhere in the UI. Package/applicationId `com.smartgaze.app`, prefs file
`"SmartGazeSettings"`. Broadcast actions are `com.smartgaze.app.*` (RELOAD_CURSOR_SETTINGS,
RELOAD_GESTURE_SETTINGS, SET_SERVICE_STATE, ASK_SERVICE_STATE, SERVICE_STATE, SCORE_PREVIEW,
CAMERA_BOX_IN/OUT, SMS_SENT). Google's Apache headers stay in Google-origin files.
- **Palette** (`values/colors.xml`, `sg_*`): paper `#F5F3EE` background, white cards with a
  `#E6E2DA` hairline, ink `#1D2A2C` / `#56625F` / `#8D9693`, one accent: iris teal `#3D6F6A`
  (soft `#DFEAE7`), and sand `#C9A66B` for "live/cursor" highlights. Overlay colours in
  `TouchFeedbackView`, `ActionMenuView` and `ReelButtons` use the same hex values.
- **Styles** (`values/themes.xml`): `AppTheme` (flat paper action bar, light status/nav bars),
  `SgText.{Display,Title,Body,Caption,Overline}`, `SgButton.{Primary,Outline,Text}`, `SgRow`,
  `SgSeekBar` (`custom_seekbar` + `sg_thumb` ring), `SgStep` (round −/+), `SgDialog`.
- **Pattern:** overline section label → white rounded card (`sg_card`) with rows split by
  `sg_divider_inset` (`showDividers="middle"`, so a GONE row leaves no stray line) → bottom bar
  with Outline "Back" left and Primary action right.
- **Artwork (own vectors):** `sg_logo` (eye + iris + glint), `ic_launcher_foreground` /
  `ic_launcher_monochrome` on a teal background, `sg_splash`, `sg_hero` (eye → dotted gaze →
  cursor ring on a phone), `grant_camera` / `grant_accessibility`, `sg_ic_*`. The camera-box
  status PNGs (`set_3_*`) were recoloured from Google blue to the palette. The old gesture
  pictures were deleted with the gesture picker.
- Landscape: `layout-land/` has `activity_gesture_strength.xml` and `activity_tutorial.xml`;
  other screens scroll.
- **Tutorial page (2027-01-01):** player on top, a 3-per-row grid of icons under it; tapping an
  icon plays that video (tap the video to pause/play; nothing starts by itself). The list is the
  `TutorialVideo` enum. **To add a video** (video 9, voice assistant, is still to come): put the
  mp4 in `res/raw`, add an icon and one enum line. The clips are silent 1280x720 copies (~1 MB
  each, H.264 CRF 23) of the 1080p masters in
  `C:\Users\Hamood\AndroidStudioProjects\smart-gaze-system_\Smart_Gaze_Tutorial_Videos`.
- Preview screens without a phone: a Robolectric test with `@GraphicsMode(NATIVE)` that draws the
  decor view to a PNG. It needs Robolectric ≥ 4.12 on Windows (4.11.1 has no Windows native
  runtime), so bump the version temporarily and put it back afterwards.

### Accessibility service declaration (`res/xml/` and `res/xml-v31/`, identical)
`typeAllMask` events, flags `flagRequestFilterKeyEvents|flagRetrieveInteractiveWindows|
flagReportViewIds|flagIncludeNotImportantViews`, `feedbackAllMask`, `canPerformGestures`,
`canRetrieveWindowContent`, `isAccessibilityTool="true"`. Manifest permissions: `CAMERA`,
`SEND_SMS`, `CALL_PHONE` (telephony feature not required), `RECORD_AUDIO`, `READ_CONTACTS`
(voice; both runtime, asked on the Voice screen), `VIBRATE` (wake buzz). `<queries>` lists LAUNCHER, RecognitionService,
WEB_SEARCH, VIEW https and the WhatsApp/YouTube/Play Store/Maps/Google/Chrome packages; the service is `exported=false` and bound with `BIND_ACCESSIBILITY_SERVICE`.
Overlays are `TYPE_ACCESSIBILITY_OVERLAY` windows, so no "draw over other apps" permission
is needed. Taps/swipes use `dispatchGesture`; the menu's Home/Back/Lock use
`performGlobalAction`. `onAccessibilityEvent` only feeds `ScreenWatcher`.

### Gestures (`GestureSettings`)
- `FaceAction`: NONE, SELECT ("Select", tap), CENTER_CURSOR ("Center the cursor").
- Each has one **fixed** gesture (`gestureOf`): SELECT = `TRIPLE_BLINK` (−2, not a single
  score), CENTER_CURSOR = `MOUTH_RIGHT` (MediaPipe index 33). Only the strength is a setting.
- Prefs: `<FaceAction>_strength` = strength 0–100 (÷100), via `savedStrength`/`saveStrength`.
  Defaults 50 (blink) / 20 (mouth). `GestureStrength(gesture, level)` is the AutoValue pair.
- The mouth gesture is edge-triggered in `CursorMover.readFaceAction`: fires once when
  the score passes the threshold, re-arms when it drops back.

### Movement settings (`CursorSettings`, stored as slider ints × multiplier)
UP/DOWN/LEFT/RIGHT_SPEED (×175, default 3) and SMOOTHING (×5, default 1). UI: `CursorSettingsActivity`.

### Features we added (commit `6946184`)
- **`TripleBlinkDetector`**: a triple blink = 3 blinks of 40–450 ms, gaps ≤ 600 ms, all
  within 1.8 s. It uses both eyes (blendshapes 9 & 10, so a wink doesn't count), with
  hysteresis on reopening. Runs on the MediaPipe thread. The main thread reads
  `takeCompletedTripleBlink()` (each sequence reported once). The tap lands where the cursor was
  when the **first** blink began (head drift during blinking is ignored). The threshold is
  `SELECT_strength`. The detector is on whenever the service is ENABLE.
- **Hold-to-press controls share one time: `HoldTimer.HOLD_TIME_MS` (2000 ms;
  change it there).** They are Back, the menu button, the reel buttons and the home-screen
  edges. `OverlayManager.updateHoldControls` runs all of them every tick and draws the one
  26 dp progress ring around the cursor for whichever is held (and hides it otherwise). They
  run only with a fresh face (≤ 300 ms) in ENABLE. Their areas never overlap.
- **`ActionMenuView` + `ActionMenuLogic` + `MenuTile`** (sizes in px of a 720 px-wide
  reference, scaled): round "pebble" buttons, 116 ref px (`corner_back.xml` arrow at top-left,
  `corner_menu.xml` four-tile grid at bottom-left; the hover ring is inset to the pebble).
  **Back and the menu button work by holding the cursor on them only** (`updateHold` →
  `controller.onCornerHeld`; once per visit, 30 ref-px stay slop). A triple blink on them is
  swallowed and does nothing; finger taps still work.
  The menu button opens the Action menu (redesigned 2026-12-19): an ink-tinted dimmed screen, a
  paper card with **every** tile in one grid (3 per row, no title, no page arrows), and a round
  ✕ under the card. Tiles are white with an icon in a soft teal circle; hovered = pale teal with
  a teal outline. 160 ms fade/scale in, auto-close after 15 s. Tiles (3×3): **Call, Help,
  Pain, Water, Food, Washroom, Medicine, Home, Lock screen** (the Voice tile was removed
  2026-12-28: voice is controlled only by its on/off switch) (`GLOBAL_ACTION_LOCK_SCREEN`,
  Android 9+; hidden below that through `isAvailable()`). A tile made with a message texts it
  (prefixed "Smart Gaze: ") to the saved contact; Call rings them. A triple blink works a tile and the ✕. **To add a
  tile, add an entry to the `MenuTile` enum** and a 64-viewport icon like
  `action_home.xml`.
  Controller = pure logic (hit-testing with slop), unit tested.
- **Saved contact: `CaregiverContact` + `ContactActivity`** (main screen → Contact): one name
  (optional) + number, in prefs `SmartGazeContact` (`normalize` strips formatting, keeps a
  leading +, 5–15 digits; tested). Saving asks for `SEND_SMS` and `CALL_PHONE` (runtime; if
  refused for good it opens the app's settings page). The service sends with `SmsManager` for
  the default SMS SIM and calls with `TelecomManager.placeCall`; results show in
  `StatusBanner`, our own overlay pill at the top ("Sending…", then "Message sent" / "not sent"
  from the sent PendingIntent; "Calling …"). Not toasts: Infinix suppresses the app's toasts
  ("Suppressing toast … by user request" in logcat). Tested on the phone 2026-12-19: Help SMS
  landed in the Sent box, the Call tile dialled. The app's own `Log` lines do not show in this
  phone's logcat; check results with `content query --uri content://sms` (filter by address)
  and `dumpsys telecom`. When testing with adb taps, the Action menu auto-closes after 15 s. No contact or no
  permission → the banner says what to do. `ContactActivity` itself still uses plain toasts
  ("Contact saved"/"removed"), which this phone hides. Message tiles are picked by triple blink,
  like Home and Lock screen.
- **`HomePageTurner`** (home-screen page turning): only while the launcher is in front,
  holding the cursor in the left/right 6 % of the screen (9 % once held; not the top/bottom
  15 %, where Back and menu are) for the dwell time swipes to the previous/next page (finger
  across 80 % → 20 % of the width at mid-height, 220 ms). Keep holding to keep turning pages.
  `ScreenWatcher` reports the home screen too: the focused app window's package is the
  default HOME app (`resolveActivity` of MAIN/HOME, needs the `<queries>` in the manifest;
  Infinix = `com.transsion.launcher3`). The launcher also shows Recents and the app drawer,
  so the edges work there too. Pure parts are unit tested (`HomePageTurnerTest`).
- **`ReelDetector` + `ScreenWatcher` + `ReelButtons`**: up/down buttons on
  the right edge while a short-video feed is open. They swipe the feed (from 70 % of the
  height, 40 % long, 200 ms). **Face control presses them by dwell only**: hold the cursor on
  a button for `HoldTimer.HOLD_TIME_MS` (2000 ms) and it scrolls once. A
  progress ring (26 dp, outside the cursor disc) is drawn around the cursor only while it is
  held on a button. To scroll again, leave the button and come back (`HoldTimer`, pure
  and tested). A triple blink does nothing on these buttons: it is swallowed so the video
  underneath isn't paused. A 30 ref-px "stay" slop stops jitter at the button edge
  from restarting the timer. Reel dwell is off while the Action menu is open or the face is
  stale. Finger taps still scroll. Detection uses the accessibility tree (≤ once per 300 ms):
  YouTube Shorts view ids, Instagram `clips_viewer_view_pager`, the Facebook "Reels, tab"
  label or a "Reel" element ≥ 50 % of the height, and several TikTok package names. **Markers
  go stale when the apps update.** Re-check with `adb shell dumpsys activity top`.
- Triple-blink taps go through `OverlayManager.tapOurButtons`
  **first**, so our buttons consume them before they reach the app underneath.
- Fixes: MainActivity BadTokenException (leaked receiver showing dialogs after destroy). The
  accessibility-enabled check now accepts both component name forms. The accessibility config
  now has `canRetrieveWindowContent` and no empty `packageNames` filter (that filter had
  blocked all events).

### Distance alert (2026-12-28): 30–45 cm is green
- A pill over the bottom of the camera box: green "Good distance / N cm" inside 30–45 cm;
  red "Too close · N cm / Move phone back" or "Too far · N cm / Bring phone closer"
  outside; grey "Face not seen" after 0.7 s without a face.
- **Minimised camera box:** the face icon (`OverlayManager.updateFaceStatusIcon(visible,
  level)`) is green (`set_3_face_good`) inside the range, red (`set_3_face_bad`) when too
  close / too far, grey crossed-out (`set_3_warning`) with no face, and the original teal
  (`set_3_okay`) before the first distance reading.
- **How it measures:** the iris is ~11.7 mm across in nearly every adult.
  `FaceTracker.measureDistance` reads MediaPipe's iris rings (landmarks 469–472 and
  474–477; per eye the larger of width and height, averaged) on the 160×213 model image,
  and `DistanceAlert.distanceCm` = focal × 11.7 mm ÷ iris size on the sensor. Lens data
  comes from `CameraStarter.frontLensMm` (Infinix front: 3.26 mm, sensor 4.71 × 3.49 mm).
  Median of the last 0.6 s; leaves GOOD only past 28 / 47 cm (2 cm margin).
- Why 30–45 cm: nearer, the face fills the frame and small turns push it out; beyond
  ~50 cm the eyes are only ~5 px tall in the model image, so blinks get missed and the
  cursor slows (it follows forehead movement in pixels).
- Change the range in `DistanceAlert.GOOD_MIN_CM` / `GOOD_MAX_CM`. Pure logic, tested in
  `DistanceAlertTest`; drawn by `OverlayManager.showDistance` (from the service tick).
- Checked on the phone: readings were steady (30, 30, 32 cm) and showed red at 21 cm.
  Not checked against a ruler.

### Voice assistant (2026-12-28): "Hey Smart Gaze", one command per wake
- **Flow (`VoiceAssistant`, states IDLE → COMMAND → (ANSWER) → IDLE):** in IDLE the offline
  `WakeListener` waits for the phrase. On it: 40 ms buzz, **transient exclusive audio focus**
  (pauses reels/videos so the recogniser hears only the user), bottom panel, then ONE
  utterance through Android's `SpeechRecognizer`. The command runs, focus is let go (playback
  resumes), the panel shows the result for 3.5 s and the wake listener re-arms. Calls, SMS,
  WhatsApp and the message tiles ask first and hear one more utterance: YES/SEND runs it,
  anything else (or silence) cancels.
- **On/off = the only control:** a switch on the main screen's Voice row (and the same setting
  on the Voice screen), `VoiceAssistant.isOn/setOn`, prefs `SmartGazeVoice` key `wake_phrase`
  (old name kept so the saved choice carries over), default on. `setOn` sends
  `com.smartgaze.app.VOICE_SETTINGS`; the service then stops the wake listener and ends any
  turn at once (mic released: checked with `dumpsys appops --op RECORD_AUDIO`). Turning it
  on without the mic asks for RECORD_AUDIO + READ_CONTACTS; refused → back off. When on, the
  listener runs **independent of face control** and stops while the screen is off. Debug
  test hooks are ignored while off (except VOICE_SPEAK).
- **`WakeListener` (Vosk, offline):** model `assets/model-en-us` (vosk-model-small-en-us-0.15,
  Apache 2.0, ~71 MB; `uuid` file required by `StorageService.unpack`, which copies it to app
  storage on first start). Library `com.alphacephei:vosk-android:0.3.75@aar` + `jna:5.18.1@aar`.
  Grammar = `WakePhrase.GRAMMAR` (hey/hi/okay smart gaze + "[unk]"); triggers on a partial
  containing the whole phrase (or a final result with "smart"/"gaze" conf ≥ 0.55), then
  frees the mic before the recogniser starts. Measured on the Infinix: 3/3 spoken wakes heard,
  **0 false wakes in 90 s of YouTube Shorts at volume 9/15**; ~11–22 % of one core and
  ~250 MB PSS while waiting. APK is 96 MB (ARM only: `ndk.abiFilters arm64-v8a, armeabi-v7a`).
- **Languages:** "English and Roman Urdu" (default) = `en-US` (+ Urdu as an additional/
  detected language where supported). On the Infinix the speech services
  (`com.google.android.tts`, `com.google.android.as`) list 31 languages and **no Urdu**, so Urdu
  speech comes back as Roman Urdu ("settings kholo", "Agli video", "Piche jao"), handled by
  the Roman rules + `VoiceCommand.romanUrduSpellings` (spelling variants → one form). "Urdu
  only" (`ur-PK`) is greyed out by `VoiceActivity.checkUrdu` (API 33 `checkRecognitionSupport`)
  when the phone has no Urdu. For phones that return Urdu script, `UrduText.toCommand` maps
  Urdu command words to the Roman ones (names and the message after "کہ" stay in Urdu), and
  `UrduText.romanize` lets "علی" match "Ali".
- **`VoiceCommand.parse`** (pure, tested): ordered regex rules → `Kind` (OPEN_APP, SEARCH,
  CALL, SMS, WHATSAPP_MESSAGE/CALL/CHAT, TYPE, SEND, TAP, SCROLL_*, NEXT/PREVIOUS_REEL, BACK,
  HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, LOCK, SCREENSHOT, MENU_TILE, SHOW_HELP,
  YES/NO/CANCEL, UNKNOWN). English plus common Roman Urdu ("YouTube kholo", "X ko call karo",
  "pani"). **Add a phrase = add a rule in the right place** (order matters; e.g. "search X
  here" must come before plain "search X"), and add a case to `VoiceCommandTest`.
- **`VoiceMatch`** (pure, tested): fuzzy name scoring (exact, prefix, word, edit distance) for app
  labels, contact names and on-screen labels; spoken digits → number; local → WhatsApp
  international number (SIM country code, default Pakistan 92).
- **`VoiceActions`** (main thread) does the work: apps from LAUNCHER activities + aliases
  (insta, fb, gallery…), else taps an on-screen label of that name; search → YouTube results
  URL / Play Store / Maps / the Google app's `WEB_SEARCH` (set to that package so no app
  picker shows) / in-app ("here": tap the app's search box first, since on Infinix Settings
  it is only a shortcut, then `ACTION_SET_TEXT` + `ACTION_IME_ENTER`; or press a "Search"
  button first); contacts via `ContactsContract` (+ the saved contact as "my contact" /
  "caregiver"); SMS/calls through `CaregiverContact.sendSmsTo` / `callNumber`; WhatsApp via
  `whatsapp://send?phone=…&text=…` then presses `com.whatsapp:id/send` (or "Voice call" /
  "Video call" and the confirm dialog), polling 400 ms × 20; type appends to the focused or
  first edit box; tap = best visible node by text/description → clickable ancestor, else a
  tap gesture at its centre; scroll/reels = swipes like `ReelButtons`; globals via
  `performGlobalAction`. An UNKNOWN sentence that matches a button label (score ≥ 85) taps it.
- **Testing (debug builds only; receivers need `DUMP`, which only adb's shell has):**
  `VOICE_TEST --es text "'open youtube'"` runs a sentence as if heard; `VOICE_WAKE` acts as if
  the phrase was heard; `VOICE_SPEAK --es text "'Hey Smart Gaze'" [--es lang ur-PK]` says it
  aloud with the phone's TTS so the real mic → wake → recogniser chain can be tested
  (`adb shell am broadcast -a com.smartgaze.app.VOICE_SPEAK ...`).
  Verified on the Infinix 2026-12-28: open apps (YouTube, WhatsApp, Settings, Instagram via
  "insta"), home/back, web search, YouTube search, in-app search (Settings, YouTube), type,
  tap by name, scroll, next/previous reel, and that call/SMS/tile commands only ask and "no"
  cancels. **Not yet verified:** real speech (needs the user to allow the mic), contacts by
  name, sending an SMS/WhatsApp or calling from voice (needs a fresh OK from the user).

### File map (`app/src/main/java/com/smartgaze/app/`)
| File | Role |
|---|---|
| `SmartGazeService` | Service: lifecycle, states, receivers, 16 ms tick, dispatch, hold-to-press, dump() |
| `FaceTracker` | HandlerThread around MediaPipe. Head XY, blendshapes, face freshness |
| `CursorMover` | Head motion → cursor XY, smoothing, centring, blink/mouth → FaceAction |
| `ActionRunner` | SELECT → our buttons or a tap; CENTER_CURSOR → centre |
| `TouchGestures` | Builds tap/swipe `GestureDescription`s |
| `GestureSettings` / `CursorSettings` | Settings models over SharedPreferences |
| `OverlayManager` | All overlay windows: cursor, floating camera box, full-screen canvas, side menu, reel buttons |
| `TouchFeedbackView` / `CameraPreviewOverlay` | Drawing: touch dot, hold-to-press ring / head dot, debug timings |
| `CameraStarter` | Binds CameraX, front camera orientation |
| `TripleBlinkDetector`, `HoldTimer` | Ours: triple blink and hold-to-press (pure logic, tested) |
| `DistanceAlert` | Ours: face-to-phone distance from the iris, green / red alert (pure logic, tested) |
| `SideMenu*`, `Reel*`, `HomePageTurner` | Ours: on-screen navigation, reel buttons, home-screen edge swipe |
| `CaregiverContact`, `ContactActivity`, `StatusBanner` | Ours: saved contact, SMS/call sending, on-screen status pill |
| `VoiceAssistant`, `WakeListener`, `WakePhrase`, `VoiceCommand`, `UrduText`, `VoiceMatch`, `VoiceActions`, `VoiceActivity` | Ours: voice assistant (turns + panel, offline wake phrase, parser, Urdu, fuzzy matching, actions, settings screen) |
| `MainActivity`, `GesturesActivity` → `GestureStrengthActivity`, `CursorSettingsActivity`, `ContactActivity` | Settings UI flow |
| `PermissionHelpActivity`, `TutorialActivity` + `TutorialVideo`, `PhoneStandActivity` | Onboarding |

Tests: `app/src/test/java/com/smartgaze/app/` (Robolectric + plain JUnit). Ours:
`TripleBlinkDetectorTest`, `ReelDetectorTest`, `ActionMenuLogicTest`,
`HoldTimerTest`, `DistanceAlertTest`, `HomePageTurnerTest`, `CaregiverContactTest`, `VoiceCommandTest`,
`VoiceMatchTest`, `WakePhraseTest`, `UrduCommandTest`, and rewritten
`GestureSettingsTest`, `GesturesActivityTest`, `GestureStrengthActivityTest`,
`CursorMoverTest`. 118 tests; only the old cursor-math test (`stepFromHead_movesByHeadChange`) listed under Known gaps fails.

### Threading rules
MediaPipe results arrive on the `FaceTracker` thread. The tick, UI and overlays run
on the main thread. Cross-thread values are `volatile` or published as fresh arrays. Overlay,
menu and reel classes are main-thread-only. Keep logic classes pure (caller-supplied time and
bounds) so they can be unit tested without a device.

### YouTube's own Shorts accessibility controls (open issue, 2026-12-14)
While our accessibility service is **enabled** (even with the app closed or in DISABLE),
YouTube Shorts shows its own previous / play-pause / next buttons in the middle of the video
(`reel_a11y_controls`, `reel_prev_reel_button`, `reel_play_pause_button`,
`reel_next_reel_button`). These are YouTube's views, not ours. Tested on the Infinix X6878
(Android 16), with the results checked on each run:
- Not caused by reading YouTube's screen. The controls appear even with `ScreenWatcher`
  reading nothing.
- Not caused by the declaration: they still appear with `feedbackGeneric` +
  `isAccessibilityTool="false"` + no `flagRequestFilterKeyEvents`, which is the same
  declaration as Hi Translate (flags 0x73, generic). Hi Translate alone does **not** trigger
  them.
- YouTube's dex has no "gameface" string. The remaining suspect was Google's package name
  `com.google.projectgameface`; the app is now `com.smartgaze.app`, so re-check on the phone.

Testing notes for this phone:
- **Don't use `uiautomator dump` to check.** It can switch other accessibility services
  (ours, Mezic) off. Use `adb shell dumpsys activity top` and grep the view ids instead.
  The controls are only inflated when YouTube is in accessibility mode.
- Reinstalling *sometimes* removes Smart Gaze from `enabled_accessibility_services`. Check
  `dumpsys accessibility | grep "label=Smart Gaze"` after every install.
- Swiping Smart Gaze away in Recents kills the service. It then shows under "Crashed services"
  until it's toggled off and on.
- `dumpsys activity service com.smartgaze.app/.SmartGazeService` sometimes
  answers "No services match". Retry it, or log to logcat instead.

### Known gaps / ideas
- Cursor = head translation only. It doesn't use head pose (`setOutputFacialTransformationMatrixes(false)`) or eye gaze.
- Message texts are fixed in `MenuTile`; there is one contact only. Reel markers need upkeep. `SHOW_DEBUG_TEXT = true` in `OverlayManager`.
- The accessibility config's `settingsActivity` points at a non-existent example class.
- One old upstream unit test fails, unrelated to our features:
  `CursorMoverTest.stepFromHead_movesByHeadChange` (the other 6
  old failures were in the gesture-picker tests, rewritten 2026-12-25). Run the tests
  with `JAVA_HOME` set to `C:\Program Files\Android\Android Studio\jbr`.

