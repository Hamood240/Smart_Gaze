# Project Gameface (our fork) — overview

Hands-free mouse/touch control from **head movement + facial gestures**, using a front
camera and **MediaPipe Face Landmarker** (478 landmarks + 52 blendshape scores). Forked from
Google's open-source `google/project-gameface` (Apache 2.0). Two independent apps:

| Folder | What | Language | Status for us |
|---|---|---|---|
| `Android/` | Virtual cursor over the whole phone, built as an **AccessibilityService** | Java | **Our active work** |
| `Windows/` | Desktop app that drives the real mouse/keyboard | Python 3.9 + customtkinter | Upstream only, untouched |

Related project: `C:\Users\Hamood\AndroidStudioProjects\smart-gaze-system_` (our own Kotlin
eye-gaze app). Gameface steers with **head motion**, which is far steadier than eye gaze.
The direction from that work: eye gaze for coarse jumps, head for fine control and snapping,
big targets.

## Git

- Remotes: `origin` = google/project-gameface (upstream, read only),
  `smartgaze` = `github.com/Hamood240/Smart_Gaze` (**ours, push here**).
- Branches: `main` tracks upstream (`daceab7`). Our work is on `feature/triple-blink-dwell`,
  pushed to `smartgaze/main`.
- **Uncommitted (as of 2026-12-19):** the reel hold-to-scroll change, the Smart Gaze UI
  redesign and rename, the Action menu redesign + Lock screen tile, hold-to-press Back/menu
  buttons and the home-screen edge swipe (`HomeEdgeSwiper`), the saved contact with SMS/Call
  menu tiles (`CareContact`, `ContactActivity`, `StatusBanner`), the gesture clean-up (only
  the four controls below are left, 2026-12-25), and this file. Run `git status`.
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

- Package / applicationId `com.google.projectgameface`, minSdk 27, target/compile 34, Java 8
  source level. Deps: MediaPipe `tasks-vision:0.10.8`, CameraX 1.3.1, AutoValue; tests use
  JUnit 4 + Robolectric 4.11.1.
- Model: `app/src/main/assets/face_landmarker.task` (the `download_tasks.gradle` preBuild
  task downloads it if missing).
- Build/test: open `Android/` in Android Studio, or run `gradlew.bat assembleDebug` /
  `gradlew.bat testDebugUnitTest` from `Android/`. It needs a **physical device** (camera).
  After installing, enable the accessibility service on the phone.
- Debug state on device:
  `adb shell dumpsys activity service com.google.projectgameface/.CursorAccessibilityService`
  (service state, side menu / reel buttons shown, reel watcher stats).

### Runtime pipeline

```
CameraX ImageAnalysis (≈300x400 RGBA, keep-latest, ≥30 ms apart)
  └─► FaceLandmarkerHelper (own HandlerThread): rotate/mirror/scale to 213x160 → detectAsync (GPU)
        └─ result callback: forehead landmark #8 → currHeadX/Y (image px)
                            52 blendshapes → currBlendshapes (fresh array per frame, volatile)
                            BlinkSequenceDetector.onFrame(...)   ← triple blink runs here
CursorAccessibilityService.tick  (main thread, every 16 ms)
  ├─ CursorController.updateInternalCursorPosition(head XY)   → cursor XY on screen
  ├─ ServiceUiManager: draw cursor, hover outline on our buttons
  ├─ updateTripleBlinkState()  (enable the detector, remember where the cursor was when the blinks began)
  ├─ dispatchEvent()           (triple blink → CURSOR_TOUCH, mouth right → CURSOR_RESET → DispatchEventHelper)
  └─ updateButtonDwell()       (hold-to-press: corner buttons, reel buttons, home-screen edges)
```

**Cursor movement is relative, joystick-free "mouse" style.** Each tick:
velocity = Δ(forehead position) × per-direction speed (`slider × 175`), then exponential
smoothing `step = (smooth*prevStep + vel/gapFrames)/(smooth+1)`, added to the cursor and
clamped to the screen. Head *displacement*, not head pose, drives it. **Centre:** when the mouth
gesture passes its strength the cursor jumps to the centre and stays there while the mouth is
held (`isRecentering`); after release the head moves it again (no jump, the head history keeps
updating meanwhile).

### Service states (`CursorAccessibilityService.ServiceState`)
`ENABLE` (moves + gestures), `DISABLE` (camera off), `GLOBAL_STICK` = preview mode used by the
gesture-strength page (streams one score back to the UI). Broadcasts carry the ordinal, so
always send `ServiceState.X.ordinal()`, never a number.

### Settings app ↔ service: broadcasts + SharedPreferences
All settings live in SharedPreferences **`"GameFaceLocalConfig"`**. Activities write a key,
then broadcast so the running service reloads it:
- `LOAD_SHARED_CONFIG_BASIC` (+`configName`) → `CursorMovementConfig`
- `LOAD_SHARED_CONFIG_GESTURE` (+`configName`) → `BlendshapeEventTriggerConfig`
- `CHANGE_SERVICE_STATE` (+`state` ordinal), `REQUEST_SERVICE_STATE` → reply `SERVICE_STATE[_GESTURE]`
- `ENABLE_SCORE_PREVIEW` (+`blendshapesName`) → service broadcasts `{blendshapeName}` with `score`
- `FLY_IN_FLOAT_WINDOW` / `FLY_OUT_FLOAT_WINDOW` → camera box animation

### Screens and onboarding (user flow)
```
MainActivity (launcher, splash theme)
 ├─ first launch (pref KEY_FIRST_RUN): save default gesture strengths → TutorialActivity
 ├─ "GameFace" toggle → wakeUpService(): needs accessibility enabled + CAMERA permission,
 │     then startService + broadcast CHANGE_SERVICE_STATE(ENABLE) + FLY_OUT_FLOAT_WINDOW.
 │     Switching it off broadcasts CHANGE_SERVICE_STATE(DISABLE). The toggle state is synced
 │     from the service's SERVICE_STATE reply (REQUEST_SERVICE_STATE on resume).
 ├─ permission dialogs: camera first, then "full control" (accessibility). Deny →
 │     GrantPermissionActivity (explains, "Settings" button back to Main, or exit).
 │     Allow on accessibility → Settings.ACTION_ACCESSIBILITY_SETTINGS.
 ├─ speedRow → CursorSpeed ("Cursor"): ± buttons + SeekBars (0–10) for up/down/left/right
 │     speed and pointer smoothing (table-driven `ROWS`). Each change: putInt + LOAD_SHARED_CONFIG_BASIC.
 ├─ bindingRow → CursorBinding ("Gestures"): two rows, Select (triple blink) and Center the
 │     cursor (mouth right), each showing "<gesture> · strength N", plus a "Hold to press" note
 │     └─ GestureSizeActivity (extra `eventType` only): live score bar from the service
 │        (GLOBAL_STICK + ENABLE_SCORE_PREVIEW), Bigger/Smaller, Done → `writeThreshold`.
 ├─ contactRow → ContactActivity
 └─ helpButton → TutorialActivity (video res/raw/tutorial.mp4) → TutorialPhoneStandActivity
```

### UI and branding: "Smart Gaze" (2026-12-19)
The app is branded **Smart Gaze** (`app_name`). No Google or Gameface names or logos are shown
anywhere in the UI. What's left is internal only: the package/applicationId
`com.google.projectgameface`, Java class/view-id names, the prefs file `"GameFaceLocalConfig"`
(renaming it would wipe users' settings) and the Apache `Copyright Google LLC` headers, which the
license requires us to keep.
- **Palette** (`values/colors.xml`, `sg_*`): paper `#F5F3EE` background, white cards with a
  `#E6E2DA` hairline, ink `#1D2A2C` / `#56625F` / `#8D9693`, one accent: iris teal `#3D6F6A`
  (soft `#DFEAE7`), and sand `#C9A66B` for "live/cursor" highlights. Overlay colours in
  `FullScreenCanvas`, `SideMenuOverlay` and `ReelScrollOverlay` use the same hex values.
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
- Landscape: only `layout-land/activity_gesture_size.xml` remains; other screens scroll.
- `res/raw/tutorial.mp4` is only 8 KB (probably a placeholder clip).
- Preview screens without a phone: a Robolectric test with `@GraphicsMode(NATIVE)` that draws the
  decor view to a PNG. It needs Robolectric ≥ 4.12 on Windows (4.11.1 has no Windows native
  runtime), so bump the version temporarily and put it back afterwards.

### Accessibility service declaration (`res/xml/` and `res/xml-v31/`, identical)
`typeAllMask` events, flags `flagRequestFilterKeyEvents|flagRetrieveInteractiveWindows|
flagReportViewIds|flagIncludeNotImportantViews`, `feedbackAllMask`, `canPerformGestures`,
`canRetrieveWindowContent`, `isAccessibilityTool="true"`. Manifest permissions: `CAMERA`,
`SEND_SMS`, `CALL_PHONE` (telephony feature not required); the service is `exported=false` and bound with `BIND_ACCESSIBILITY_SERVICE`.
Overlays are `TYPE_ACCESSIBILITY_OVERLAY` windows, so no "draw over other apps" permission
is needed. Taps/swipes use `dispatchGesture`; the menu's Home/Back/Lock use
`performGlobalAction`. `onAccessibilityEvent` only feeds `ReelScreenWatcher`.

### Gestures (`BlendshapeEventTriggerConfig`)
- `EventType`: NONE, CURSOR_TOUCH ("Select", tap), CURSOR_RESET ("Center the cursor").
- Each has one **fixed** gesture (`gestureFor`): CURSOR_TOUCH = `TRIPLE_BLINK` (−2, not a single
  score), CURSOR_RESET = `MOUTH_RIGHT` (MediaPipe index 33). Only the strength is a setting.
- Prefs: `<EventType>_size` = strength 0–100 (÷100). Defaults 50 (blink) / 20 (mouth).
  `<EventType>` still stores the old picker position (blink 9, mouth right 2): a strength saved
  for a different old gesture is ignored (`thresholdInUi`), so older installs get the default.
- The mouth gesture is edge-triggered in `CursorController.createCursorEvent`: fires once when
  the score passes the threshold, re-arms when it drops back.

### Movement settings (`CursorMovementConfig`, stored as slider ints × multiplier)
UP/DOWN/LEFT/RIGHT_SPEED (×175, default 3) and SMOOTH_POINTER (×5, default 1). UI: `CursorSpeed`.

### Features we added (commit `6946184`)
- **`BlinkSequenceDetector`**: a triple blink = 3 blinks of 40–450 ms, gaps ≤ 600 ms, all
  within 1.8 s. It uses both eyes (blendshapes 9 & 10, so a wink doesn't count), with
  hysteresis on reopening. Runs on the MediaPipe thread. The main thread reads
  `pollCompletedSequence()` (each sequence reported once). The tap lands where the cursor was
  when the **first** blink began (head drift during blinking is ignored). The threshold is
  `CURSOR_TOUCH_size`. The detector is on whenever the service is ENABLE.
- **Hold-to-press controls share one time: `ButtonDwellTimer.BUTTON_DWELL_MS` (2000 ms;
  change it there).** They are Back, the menu button, the reel buttons and the home-screen
  edges. `ServiceUiManager.updateButtonDwell` runs all of them every tick and draws the one
  26 dp progress ring around the cursor for whichever is held (and hides it otherwise). They
  run only with a fresh face (≤ 300 ms) in ENABLE. Their areas never overlap.
- **`SideMenuOverlay` + `SideMenuController` + `SideMenuAction`** (sizes in px of a 720 px-wide
  reference, scaled): round "pebble" buttons, 116 ref px (`corner_back.xml` arrow at top-left,
  `corner_menu.xml` four-tile grid at bottom-left; the hover ring is inset to the pebble).
  **Back and the menu button work by holding the cursor on them only** (`updateDwell` →
  `controller.onCornerDwell`; once per visit, 30 ref-px stay slop). A triple blink on them is
  swallowed and does nothing; finger taps still work.
  The menu button opens the Action menu (redesigned 2026-12-19): an ink-tinted dimmed screen, a
  paper card with **every** tile in one grid (3 per row, no title, no page arrows), and a round
  ✕ under the card. Tiles are white with an icon in a soft teal circle; hovered = pale teal with
  a teal outline. 160 ms fade/scale in, auto-close after 15 s. Tiles (3×3): **Call, Help,
  Pain, Water, Food, Washroom, Medicine, Home, Lock screen** (`GLOBAL_ACTION_LOCK_SCREEN`,
  Android 9+; hidden below that through `isAvailable()`). A tile made with a message texts it
  (prefixed "Smart Gaze: ") to the saved contact; Call rings them. A triple blink works a tile and the ✕. **To add a
  tile, add an entry to the `SideMenuAction` enum** and a 64-viewport icon like
  `action_home.xml`.
  Controller = pure logic (hit-testing with slop), unit tested.
- **Saved contact: `CareContact` + `ContactActivity`** (main screen → Contact): one name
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
- **`HomeEdgeSwiper`** (home-screen page turning): only while the launcher is in front,
  holding the cursor in the left/right 6 % of the screen (9 % once held; not the top/bottom
  15 %, where Back and menu are) for the dwell time swipes to the previous/next page (finger
  across 80 % → 20 % of the width at mid-height, 220 ms). Keep holding to keep turning pages.
  `ReelScreenWatcher` reports the home screen too: the focused app window's package is the
  default HOME app (`resolveActivity` of MAIN/HOME, needs the `<queries>` in the manifest;
  Infinix = `com.transsion.launcher3`). The launcher also shows Recents and the app drawer,
  so the edges work there too. Pure parts are unit tested (`HomeEdgeSwiperTest`).
- **`ReelScreenDetector` + `ReelScreenWatcher` + `ReelScrollOverlay`**: up/down buttons on
  the right edge while a short-video feed is open. They swipe the feed (from 70 % of the
  height, 40 % long, 200 ms). **Face control presses them by dwell only**: hold the cursor on
  a button for `ButtonDwellTimer.BUTTON_DWELL_MS` (2000 ms) and it scrolls once. A
  progress ring (26 dp, outside the cursor disc) is drawn around the cursor only while it is
  held on a button. To scroll again, leave the button and come back (`ButtonDwellTimer`, pure
  and tested). A triple blink does nothing on these buttons: it is swallowed so the video
  underneath isn't paused. A 30 ref-px "stay" slop stops jitter at the button edge
  from restarting the timer. Reel dwell is off while the Action menu is open or the face is
  stale. Finger taps still scroll. Detection uses the accessibility tree (≤ once per 300 ms):
  YouTube Shorts view ids, Instagram `clips_viewer_view_pager`, the Facebook "Reels, tab"
  label or a "Reel" element ≥ 50 % of the height, and several TikTok package names. **Markers
  go stale when the apps update.** Re-check with `adb shell dumpsys activity top`.
- Triple-blink taps go through `ServiceUiManager.handleOverlayTap`
  **first**, so our buttons consume them before they reach the app underneath.
- Fixes: MainActivity BadTokenException (leaked receiver showing dialogs after destroy). The
  accessibility-enabled check now accepts both component name forms. The accessibility config
  now has `canRetrieveWindowContent` and no empty `packageNames` filter (that filter had
  blocked all events).

### File map (`app/src/main/java/com/google/projectgameface/`)
| File | Role |
|---|---|
| `CursorAccessibilityService` | Service: lifecycle, states, receivers, 16 ms tick, dispatch, hold-to-press, dump() |
| `FaceLandmarkerHelper` | HandlerThread around MediaPipe. Head XY, blendshapes, face freshness |
| `CursorController` | Head motion → cursor XY, smoothing, centring, blink/mouth → EventType |
| `DispatchEventHelper` | CURSOR_TOUCH → our buttons or a tap; CURSOR_RESET → centre |
| `CursorUtils` | Builds tap/swipe `GestureDescription`s |
| `BlendshapeEventTriggerConfig` / `CursorMovementConfig` | Settings models over SharedPreferences |
| `ServiceUiManager` | All overlay windows: cursor, floating camera box, full-screen canvas, side menu, reel buttons |
| `FullScreenCanvas` / `CameraBoxOverlay` | Drawing: touch dot, hold-to-press ring / head dot, debug timings |
| `CameraHelper` | Binds CameraX, front camera orientation |
| `BlinkSequenceDetector`, `ButtonDwellTimer` | Ours: triple blink and hold-to-press (pure logic, tested) |
| `SideMenu*`, `Reel*`, `HomeEdgeSwiper` | Ours: on-screen navigation, reel buttons, home-screen edge swipe |
| `CareContact`, `ContactActivity`, `StatusBanner` | Ours: saved contact, SMS/call sending, on-screen status pill |
| `MainActivity`, `CursorBinding` → `GestureSizeActivity`, `CursorSpeed`, `ContactActivity` | Settings UI flow |
| `GrantPermissionActivity`, `Tutorial*Activity` | Onboarding |

Tests: `app/src/test/java/com/google/projectgameface/` (Robolectric + plain JUnit). Ours:
`BlinkSequenceDetectorTest`, `ReelScreenDetectorTest`, `SideMenuControllerTest`,
`ButtonDwellTimerTest`, `HomeEdgeSwiperTest`, `CareContactTest`, and rewritten
`BlendshapeEventTriggerConfigTest`, `CursorBindingTest`, `GestureSizeActivityTest`,
`CursorControllerTest`. 87 tests; only the old cursor-math test listed under Known gaps fails.

### Threading rules
MediaPipe results arrive on the `FaceLandmarkerHelper` thread. The tick, UI and overlays run
on the main thread. Cross-thread values are `volatile` or published as fresh arrays. Overlay,
menu and reel classes are main-thread-only. Keep logic classes pure (caller-supplied time and
bounds) so they can be unit tested without a device.

### YouTube's own Shorts accessibility controls (open issue, 2026-12-14)
While Gameface's accessibility service is **enabled** (even with the app closed or in DISABLE),
YouTube Shorts shows its own previous / play-pause / next buttons in the middle of the video
(`reel_a11y_controls`, `reel_prev_reel_button`, `reel_play_pause_button`,
`reel_next_reel_button`). These are YouTube's views, not ours. Tested on the Infinix X6878
(Android 16), with the results checked on each run:
- Not caused by reading YouTube's screen. The controls appear even with `ReelScreenWatcher`
  reading nothing.
- Not caused by the declaration: they still appear with `feedbackGeneric` +
  `isAccessibilityTool="false"` + no `flagRequestFilterKeyEvents`, which is the same
  declaration as Hi Translate (flags 0x73, generic). Hi Translate alone does **not** trigger
  them.
- YouTube's dex has no "gameface" string. The remaining suspect is the package name
  `com.google.projectgameface` (Google's own head-control app), possibly via a server-side
  list. Untested.

Testing notes for this phone:
- **Don't use `uiautomator dump` to check.** It can switch other accessibility services
  (Gameface, Mezic) off. Use `adb shell dumpsys activity top` and grep the view ids instead.
  The controls are only inflated when YouTube is in accessibility mode.
- Reinstalling *sometimes* removes Gameface from `enabled_accessibility_services`. Check
  `dumpsys accessibility | grep label=GameFace` after every install.
- Swiping Gameface away in Recents kills the service. It then shows under "Crashed services"
  until it's toggled off and on.
- `dumpsys activity service com.google.projectgameface/.CursorAccessibilityService` sometimes
  answers "No services match". Retry it, or log to logcat instead.

### Known gaps / ideas
- Cursor = head translation only. It doesn't use head pose (`setOutputFacialTransformationMatrixes(false)`) or eye gaze.
- Message texts are fixed in `SideMenuAction`; there is one contact only. Reel markers need upkeep. `SHOW_DEBUG_TEXT = true` in `ServiceUiManager`.
- The accessibility config's `settingsActivity` points at a non-existent example class.
- One old upstream unit test fails, unrelated to our features:
  `CursorControllerTest.getCursorTranslateXY_buildSuccess_returnCursorMoveOffset` (the other 6
  old failures were in the gesture-picker tests, rewritten 2026-12-25). Run the tests
  with `JAVA_HOME` set to `C:\Program Files\Android\Android Studio\jbr`.

---

## Windows app (`Windows/`) — upstream, for reference

Desktop version for gamers: drives the **real** Windows mouse and keyboard. No Android code is
shared with it, but the ideas match (forehead landmark 8, blendshape thresholds, per-direction
speed, pause/reset gestures).

- **Run:** `pip install -r requirements.txt`, then `python run_app.py` from `Windows/`.
  Relative paths (`configs/`, `assets/`) mean it must run from that folder. Needs Python 3.9,
  mediapipe 0.9.3, opencv-contrib 4.7, pyautogui, PyDirectInput, pywin32, customtkinter 5.2.2,
  matplotlib and psutil. **Build exe:** `pyinstaller build.spec` → `run_app.exe`, windowed,
  with mediapipe modules, assets and configs bundled. Writes `log.txt` (git-ignored).
- **Model:** `assets/task/face_landmarker_with_blendshapes.task`, read into memory first
  (MediaPipe can't open paths on Windows). It outputs the transformation matrix as well.

### Startup and threads
`run_app.py`: `TaskKiller().start()`, then `MainApp(MainGui, Pipeline)` on a customtkinter
root (1024x658, fixed size). `TaskKiller().start()` starts the singletons in order: Config,
Camera, Mouse, Keybinder, FaceMesh. `anim_loop` runs
`Pipeline.pipeline_tick()` via `tk.after(1)`:
```
CameraManager().get_raw_frame()          ThreadCameras: own thread reads cv2 frames,
                                          resizes to fix_width x fix_height (640x480), mirrors
FaceMesh().detect_frame(frame)            async MediaPipe → mp_callback (MediaPipe thread):
                                          track_loc + blendshapes smoothed over a buffer
MouseController().act(track_loc)          only stores the point; its own thread moves the mouse
Keybinder().act(blendshapes)              mouse buttons / keys, on the tk thread
CameraManager().draw_overlay(track_loc)   preview with active/disabled/no-face overlays
```
Everything is a `Singleton` (`singleton_meta.py`). Closing the window calls
`TaskKiller().exit()`, which kills child processes with psutil and exits.

### Cursor (`controllers/mouse_controller.py`)
Its own thread runs every `tick_interval_ms` (16). It pushes `track_loc` into a 100-sample
buffer and smooths it with a **Hamming-window kernel** of length `pointer_smooth`
(`utils/smoothing.py`). It takes velocity = smoothed position − previous position, scales it
by `spd_up/down/left/right`, and optionally multiplies it by a sigmoid acceleration
(`accel_graph.SigmoidAccel`, shift 5, slope 0.3, ×1.2). Then `pyautogui.move(dx, dy)`, which
is relative, like Android. The first 100 ticks after activating are skipped while the buffer
fills. `track_loc` = mean of the `tracking_vert_idxs` landmarks in 640x480 pixels; with
`use_transformation_matrix` it is the **head direction** instead (rotation from SVD of the
matrix, forward vector × 0.3, mapped around the frame centre). Android has no head-direction
mode.

### Gestures and actions (`controllers/keybinder.py`, `shape_list.py`)
- `blendshape_names` = the 52 MediaPipe names, with friendly **left/right-swapped** names for
  the UI gestures because the image is mirrored: "Open mouth", "Mouth left/right", "Roll lower
  mouth", "Raise/Lower left/right eyebrow".
- Mouse actions: left / right / middle click, `pause` (toggle cursor movement; works even when
  paused), `reset` (centre of the current monitor), `cycle` (centre of the next monitor; uses
  `win32api.EnumDisplayMonitors`). Keyboard: any key in `keyboard_keys`, pressed while the
  score is above the threshold and released below it.
- Mouse clicks: crossing the threshold clicks once. If the gesture is held for
  `hold_trigger_ms` (500), it presses the button down until the gesture is released (drag).
  The `"single"|"hold"` field in the bindings is effectively **ignored** for mouse buttons:
  `mouse_action` overwrites `mode` from `key_states["holding"]`, which is never set.
- Edge-triggered, with a per-binding state dict that is rebuilt when the bindings change.

### Profiles (`config_manager.py`)
`configs/default.json` = `{"default": "<profile>"}`. Each profile folder has `cursor.json`
(camera_id, fix_width/height, tracking_vert_idxs, spd_*, pointer_smooth, shape_smooth,
tick_interval_ms, hold_trigger_ms, auto_play, mouse_acceleration, use_transformation_matrix),
`mouse_bindings.json` and `keyboard_bindings.json` (format `gesture: [device, action, threshold,
"single"|"hold"]`). New profiles are copied from `configs/default`. Edits are `set_temp_*` →
`apply_*` → written to disk. Profiles `default`, `profile_1` and `profile_2` ship with empty
bindings.

### GUI (`src/gui/`)
`MainGui`: left `FrameMenu`, top-right `FrameCamPreview` (toggle to enable the mouse), and pages
`PageHome`, `PageSelectCamera`, `PageCursor` (speed/smoothing sliders), `PageSelectGestures`
(mouse actions ↔ gesture + threshold) and `PageKeyboard` (key ↔ gesture). Also
`FrameProfileSwitcher`/`FrameProfileEditor`, a `Balloon` tooltip and a custom `Dropdown` with
gesture images.

### Android vs Windows at a glance
| | Android | Windows |
|---|---|---|
| Output | Virtual cursor + `dispatchGesture` taps/swipes | Real mouse/keyboard (pyautogui, PyDirectInput) |
| Cursor input | Forehead landmark 8, relative | Landmark(s) relative, or head direction |
| Smoothing | Exponential (`SMOOTH_POINTER`) | Hamming kernel over a buffer |
| Actions | Tap, swipes, drag toggle, home/back/notifications/apps, pause, reset/teleport, + ours | Clicks (click-then-hold), keys, pause, reset, monitor cycle |
| Settings | SharedPreferences + broadcasts | JSON profiles |
