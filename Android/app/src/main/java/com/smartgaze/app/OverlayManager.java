/*
 * Copyright 2024 Google LLC
 * Modified by the Smart Gaze team in 2026 (renamed, extended and commented).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.smartgaze.app;
import static androidx.core.math.MathUtils.clamp;

import android.accessibilityservice.AccessibilityService;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.widget.Button;
import android.widget.ImageButton;
import androidx.camera.view.PreviewView;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.content.ContextCompat;

/*
 * [Urdu]
 * Screen ke upar dikhne wali sab cheezein sambhalta hai: cursor, camera box,
 * tap ka nishan, hold ring, Back/menu buttons, Action menu aur reel buttons.
 */
/**
 * Manage the interactive UI elements for {@link SmartGazeService}. 1. Camera box: Shows
 * live video feed. 2. Cursor: Shows cursor image. 3. Fullscreen canvas: the tap dot and the
 * hold-to-press ring. 4. Side menu, reel buttons and home-screen edges.
 */
public class OverlayManager {

  private static final String TAG = "OverlayManager";

  int avoidNavBarX = 0;
  int avoidNavBarY = 0;


  private static final boolean SHOW_DEBUG_TEXT = true;

  /** For applying small offset to cursor image.*/
  private static final int CURSOR_DP_SIZE = 60;

  /**
   * Radius of the reel buttons' dwell ring around the cursor. The cursor image's white disc is
   * about 18 dp in radius (plus shadow), so the ring sits just outside it.
   */
  private static final float HOLD_RING_RADIUS_DP = 26;

  Context parentContext;

  private final Point screenSize;

  /** Draw cursor image. */
  public View cursorView;

  /** Draw floating window that show video feed along with buttons and other information. */
  public View cameraBoxView;

  /** Button for maximize/minimize camera box. And also show status icon when in minimize state. */
  public ImageButton cameraBoxPopBtn;

  /** Green / red distance alert over the bottom of the camera preview. */
  private android.widget.TextView distancePill;
  private DistanceAlert.Level shownLevel;
  private int shownCm = -1;

  private static final int DISTANCE_GOOD = 0xFF2E7D4F;
  private static final int DISTANCE_BAD = 0xFFB3412F;
  private static final int DISTANCE_NO_FACE = 0xCC56625F;

  /** Open setting page. */
  public Button settingBtn;

  /** Realtime video feed from camera. */
  public PreviewView innerCameraImageView;

  /** Full-screen layer for the tap dot and the hold-to-press ring. */
  public View touchFeedbackWindow;



  public TouchFeedbackView touchFeedback;

  /** Hamburger menu on the screen edge with Home, Back and other {@link MenuTile}s. */
  public ActionMenuView actionMenu;

  /** The voice assistant ("Hey Smart Gaze"); null outside the accessibility service. */
  public VoiceAssistant voice;

  /** Up / down buttons shown while a reel feed is open. */
  public ReelButtons reelButtons;

  /** On the home screen, holding the cursor at the left/right edge turns the page. */
  private final HomePageTurner homePageTurner = new HomePageTurner();

  /** Whether the home screen (launcher) is in front. */
  private boolean onHomeScreen = false;

  /** Whether the app in front is showing a reel feed (see {@link ScreenWatcher}). */
  private boolean onReelScreen = false;

  /** Debug view that show preprocess frame time and MediaPipe frame time. */
  public CameraPreviewOverlay cameraBoxOverlay;

  public StatusIcon nextIconState;
  public StatusIcon currentIconState = StatusIcon.MINIMIZE_ICON;

  // Float cam drag params
  private int floatCamMoveInitialX;
  private int floatCamMoveInitialY;
  private float initialTouchX;
  private float initialTouchY;


  /** Our cursor image is a circular so we
   * make a small shift to match the touch point at the center*/
  private final int shiftCursorImageX;
  private final int shiftCursorImageY;

  public static final int DEFAULT_FLOATING_CAMERA_WIDTH = 330;
  public static final int DEFAULT_FLOATING_CAMERA_HEIGHT = 330;



  Intent mainActivityIntent;

  private ValueAnimator flyAnim;
  public LayoutParams cursorLayoutParams;
  public LayoutParams cameraBoxLayoutParams;

  public LayoutParams touchFeedbackParams;

  private final int floatWindowFlags;
  private boolean cameraBoxDraggable = true;


  /** Icon that notify the state of the app. */
  public enum StatusIcon {
    FOUND_FACE_ICON,
    /** Face seen at a good distance (30–45 cm): green face. */
    FACE_IN_RANGE_ICON,
    /** Face seen but too close or too far: red face. */
    FACE_OUT_OF_RANGE_ICON,
    NO_FACE_ICON,
    MINIMIZE_ICON,
    PAUSE_ICON
  }

  WindowManager windowManager;

  /**
   * Create UI manager with given Accessibility service.
   *
   * @param context parent context.
   */
  public OverlayManager(Context context, WindowManager windowManager) {
    this.parentContext = context;
    this.windowManager = windowManager;

    screenSize = new Point();
    float density = parentContext.getResources().getDisplayMetrics().density;
    shiftCursorImageX = (int) (-CURSOR_DP_SIZE * density / 2);
    shiftCursorImageY = (int) (-CURSOR_DP_SIZE * density / 2);

    floatWindowFlags =
        LayoutParams.FLAG_DISMISS_KEYGUARD
            | LayoutParams.FLAG_HARDWARE_ACCELERATED
            | LayoutParams.FLAG_FULLSCREEN
            | LayoutParams.FLAG_NOT_TOUCHABLE
            | LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
            | LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            | LayoutParams.FLAG_NOT_TOUCH_MODAL
            | LayoutParams.FLAG_NOT_FOCUSABLE
            | LayoutParams.FLAG_LAYOUT_IN_SCREEN
            | LayoutParams.FLAG_LAYOUT_NO_LIMITS;

    createFloatingCursor();
    createCameraBox();
    createTouchFeedback();
    actionMenu = new ActionMenuView(context, windowManager);
    // Every window the menu adds goes on top, so lift the canvas and cursor above it again.
    actionMenu.setOnWindowAdded(this::bringCursorToFront);
    reelButtons = new ReelButtons(context, windowManager);
    reelButtons.setOnWindowAdded(this::bringCursorToFront);
    if (context instanceof AccessibilityService) {
      homePageTurner.setAccessibilityService((AccessibilityService) context);
      voice = new VoiceAssistant((AccessibilityService) context, windowManager);
      voice.setOnWindowAdded(this::bringCursorToFront);
    }
    placeCameraBox();
  }

  // Camera box par icon: chehra mila ya nahi.
  /** Update status icon image by checking status of the service and face detector. */
  // Faasla dikhao: 30–45 cm hara, kam ya zyada laal (kya karna hai saath likha hai).
  /** Shows the distance alert: green inside 30–45 cm, red with what to do outside it. */
  public void showDistance(DistanceAlert.Level level, float cm) {
    if (distancePill == null) {
      return;
    }
    int roundedCm = Float.isNaN(cm) ? -1 : Math.round(cm);
    if (level == shownLevel && roundedCm == shownCm) {
      return;
    }
    shownLevel = level;
    shownCm = roundedCm;
    String distance = roundedCm > 0 ? " · " + roundedCm + " cm" : "";
    String text;
    int color;
    switch (level) {
      case GOOD:
        text = "Good distance" + (roundedCm > 0 ? "\n" + roundedCm + " cm" : "");
        color = DISTANCE_GOOD;
        break;
      case TOO_CLOSE:
        text = "Too close" + distance + "\nMove phone back";
        color = DISTANCE_BAD;
        break;
      case TOO_FAR:
        text = "Too far" + distance + "\nBring phone closer";
        color = DISTANCE_BAD;
        break;
      case NO_FACE:
      default:
        text = "Face not seen";
        color = DISTANCE_NO_FACE;
        break;
    }
    android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
    pill.setColor(color);
    pill.setCornerRadius(distancePill.getResources().getDisplayMetrics().density * 10);
    distancePill.setBackground(pill);
    distancePill.setText(text);
    distancePill.setContentDescription(text.replace("\n", ". "));
    distancePill.setVisibility(View.VISIBLE);
  }

  public void updateFaceStatusIcon(boolean isFaceVisible) {
    updateFaceStatusIcon(isFaceVisible, DistanceAlert.Level.NO_FACE);
  }

  // Chhote (minimise) box mein chehre ka icon: faasla theek ho to hara, warna laal.
  /**
   * The status icon on the minimised camera box: a green face inside 30–45 cm, a red face
   * when too close or too far, the crossed-out face when no face is seen.
   */
  public void updateFaceStatusIcon(boolean isFaceVisible, DistanceAlert.Level distance) {
    switch (cameraBoxState) {
      case MINIMIZE:
        // Show face detector status, coloured by the distance alert.
        if (!isFaceVisible) {
          nextIconState = StatusIcon.NO_FACE_ICON;
        } else if (distance == DistanceAlert.Level.GOOD) {
          nextIconState = StatusIcon.FACE_IN_RANGE_ICON;
        } else if (distance == DistanceAlert.Level.TOO_CLOSE
            || distance == DistanceAlert.Level.TOO_FAR) {
          nextIconState = StatusIcon.FACE_OUT_OF_RANGE_ICON;
        } else {
          nextIconState = StatusIcon.FOUND_FACE_ICON; // distance not measured yet
        }
        break;

      case MAXIMIZE:
        // In maximize mode only show the button to go minimize.
        nextIconState = StatusIcon.MINIMIZE_ICON;
        break;
    }

    // If nothing changed, no need to update.
    if (nextIconState == currentIconState) {
      return;
    }

    // Actually change the icon.
    switch (nextIconState) {
      case MINIMIZE_ICON:
        cameraBoxPopBtn.setImageResource(R.drawable.set_3_arrow);
        break;
      case FOUND_FACE_ICON:
        cameraBoxPopBtn.setImageResource(R.drawable.set_3_okay);
        cameraBoxPopBtn.setContentDescription("Face seen. Open camera box");
        break;
      case FACE_IN_RANGE_ICON:
        cameraBoxPopBtn.setImageResource(R.drawable.set_3_face_good);
        cameraBoxPopBtn.setContentDescription("Good distance. Open camera box");
        break;
      case FACE_OUT_OF_RANGE_ICON:
        cameraBoxPopBtn.setImageResource(R.drawable.set_3_face_bad);
        cameraBoxPopBtn.setContentDescription(
            "Phone too close or too far. Open camera box");
        break;
      case NO_FACE_ICON:
        cameraBoxPopBtn.setImageResource(R.drawable.set_3_warning);
        break;
      case PAUSE_ICON:
        cameraBoxPopBtn.setImageResource(R.drawable.set_3_paused);
        break;
    }
    currentIconState = nextIconState;
  }

  // Cursor ka chhota gol nishan banata hai.
  /** Create floating cursor image on the screen. */
  private void createFloatingCursor() {

    cursorView = View.inflate(parentContext, R.layout.cursor, null);


    cursorLayoutParams =
        new WindowManager.LayoutParams(
            LayoutParams.WRAP_CONTENT,
            LayoutParams.WRAP_CONTENT,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            floatWindowFlags,
            PixelFormat.TRANSLUCENT);
    cursorLayoutParams.gravity = Gravity.TOP | Gravity.START;
    cursorLayoutParams.x = screenSize.x / 2 - shiftCursorImageX ;
    cursorLayoutParams.y = screenSize.y / 2 - shiftCursorImageY ;


  }

  /** Hide cursor view. */
  public void hideCursor() {
    try {
      windowManager.removeView(cursorView);
    } catch (RuntimeException e) {
      Log.w(TAG, "windowManager failed to remove cursorView, might not been attached.");
    }
    nextIconState = StatusIcon.PAUSE_ICON;
  }

  /** Show cursor view. */
  public void showCursor() {
    try {
      windowManager.addView(cursorView, cursorLayoutParams);
    } catch (RuntimeException e) {
      Log.w(TAG, "windowManager failed to addView: " + e.getMessage());
    }
    nextIconState = StatusIcon.FOUND_FACE_ICON;
  }

  // Camera preview wala chhota box banata hai.
  /** Create floating box that show camera feed along with buttons and other information. */
  @SuppressLint("ClickableViewAccessibility")
  private void createCameraBox() {
    cameraBoxView = View.inflate(parentContext, R.layout.camera_box, null);
    innerCameraImageView = cameraBoxView.findViewById(R.id.previewVideo);
    cameraBoxOverlay = cameraBoxView.findViewById(R.id.cameraBoxOverlay);

    cameraBoxLayoutParams =
        new LayoutParams(
            LayoutParams.WRAP_CONTENT,
            LayoutParams.WRAP_CONTENT,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_DISMISS_KEYGUARD
                | LayoutParams.FLAG_HARDWARE_ACCELERATED
                | LayoutParams.FLAG_FULLSCREEN
                | LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
                | LayoutParams.FLAG_NOT_TOUCH_MODAL
                | LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                | LayoutParams.FLAG_NOT_FOCUSABLE
                | LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT);

    cameraBoxLayoutParams.gravity = Gravity.TOP | Gravity.START;


    // Set touch listeners for dragging the window.
    cameraBoxView.setOnTouchListener(
        (v, event) -> {
          if (!cameraBoxDraggable) {
            return true;
          }
          switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
              // Record the initial position and touch coordinates
              floatCamMoveInitialX = cameraBoxLayoutParams.x;
              floatCamMoveInitialY = cameraBoxLayoutParams.y;
              initialTouchX = event.getRawX();
              initialTouchY = event.getRawY();
              return true;
            case MotionEvent.ACTION_MOVE:
              // Calculate the new position based on touch movement
              cameraBoxLayoutParams.x =
                  clamp(
                      floatCamMoveInitialX + (int) (event.getRawX() - initialTouchX),
                      0,
                      screenSize.x - innerCameraImageView.getWidth());
              cameraBoxLayoutParams.y =
                  clamp(
                      floatCamMoveInitialY + (int) (event.getRawY() - initialTouchY),
                      0,
                      screenSize.y);

              // Update the window position
              windowManager.updateViewLayout(cameraBoxView, cameraBoxLayoutParams);
              return true;

            case MotionEvent.ACTION_UP:
              saveCameraBoxPosition(
                  "savedFloatCamXNorm",
                  (float) cameraBoxLayoutParams.x / (float) screenSize.x);
              saveCameraBoxPosition(
                  "savedFloatCamYNorm",
                  (float) cameraBoxLayoutParams.y / (float) screenSize.y);
              return true;

            default:
              return false;
          }
        });

    saveCameraBoxPosition(
        "savedFloatCamXNorm", (float) cameraBoxLayoutParams.x / screenSize.x);
    saveCameraBoxPosition(
        "savedFloatCamYNorm", (float) cameraBoxLayoutParams.y / screenSize.y);

    saveCameraBoxPosition("defaultWidth", DEFAULT_FLOATING_CAMERA_WIDTH);
    saveCameraBoxPosition("defaultHeight", DEFAULT_FLOATING_CAMERA_HEIGHT);

    settingBtn = cameraBoxView.findViewById(R.id.settingBtn);

    mainActivityIntent = new Intent(parentContext, MainActivity.class);
    mainActivityIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    settingBtn.setOnClickListener(v -> parentContext.startActivity(mainActivityIntent));


    flyAnim = ValueAnimator.ofFloat(0f, 1f);

    cameraBoxPopBtn = cameraBoxView.findViewById(R.id.popBtn);
    distancePill = cameraBoxView.findViewById(R.id.distancePill);
    cameraBoxPopBtn.setOnTouchListener(
        (view, event) -> {
          int action = event.getAction();
          switch (action) {
            case MotionEvent.ACTION_DOWN:
              // Record the initial position and touch coordinates
              floatCamMoveInitialX = cameraBoxLayoutParams.x;
              floatCamMoveInitialY = cameraBoxLayoutParams.y;
              initialTouchX = event.getRawX();
              initialTouchY = event.getRawY();
              break;

            // Drag on this button also move the whole camera box.
            case MotionEvent.ACTION_MOVE:

              // Clamp window x position in side screen.
              cameraBoxLayoutParams.x =
                  clamp(
                      floatCamMoveInitialX + (int) (event.getRawX() - initialTouchX),
                      /* min= */ 0,
                      /* max= */ screenSize.x - cameraBoxView.getWidth());

              // Clamp window y position in side screen.
              cameraBoxLayoutParams.y =
                  clamp(
                      floatCamMoveInitialY + (int) (event.getRawY() - initialTouchY),
                      /* min= */ 0,
                      /* max= */ screenSize.y);

              // Update the window position
              windowManager.updateViewLayout(cameraBoxView, cameraBoxLayoutParams);
              break;

            case MotionEvent.ACTION_UP:
              Log.i(TAG, "ACTION_UP: " + event.getRawX());

              // If release within 5 pixels, execute button function.
              if (Math.abs(event.getRawX() - initialTouchX) < 5
                  && Math.abs(event.getRawY() - initialTouchY) < 5) {

                // Toggle camera box.
                switch (cameraBoxState) {
                  case MAXIMIZE:
                    minimizeCameraBox();
                    break;
                  case MINIMIZE:
                    maximizeCameraBox();
                    break;
                }
                cameraBoxView.requestLayout();
              }
              break;

            default:
              break;
          }
          return true;
        });

    cameraBoxState = CameraBoxState.MAXIMIZE;
  }

  /** Should camera box draggable ? */
  public void setCameraBoxDraggable(boolean draggable) {
    cameraBoxDraggable = draggable;
  }

  public void hideCameraBox() {
    try {
      windowManager.removeView(cameraBoxView);
    } catch (RuntimeException e) {
      Log.w(TAG, "windowManager failed to remove floatCamView, might not attached.");
    }
  }

  public void showCameraBox() {
    updateScreenInfo();
    try {
      windowManager.addView(cameraBoxView, cameraBoxLayoutParams);
      resizeCameraBox(DEFAULT_FLOATING_CAMERA_WIDTH, DEFAULT_FLOATING_CAMERA_HEIGHT);
    } catch (RuntimeException e) {
      Log.w(TAG, "windowManager failed to add floatCamView: " + e.getMessage());
    }
  }

  // Sab overlays dikhao.
  /** Force camera box to show up. */
  public void showAllWindows() {
    placeCameraBox();

    showCameraBox();
    // Below the canvas and cursor, so the cursor and dwell ring stay visible over it.
    actionMenu.show(screenSize.x, screenSize.y);
    updateReelButtons();
    showTouchFeedback();
    showCursor();
    maximizeCameraBox();
  }

  // Sab overlays chhupao.
  public void hideAllWindows() {
    hideCameraBox();
    hideCursor();
    hideTouchFeedback();
    actionMenu.hide();
    updateReelButtons();
  }

  /** Show the side menu buttons. */
  public void showActionMenu() {
    if (actionMenu.isShown()) {
      return;
    }
    updateScreenInfo();
    actionMenu.show(screenSize.x, screenSize.y);
    updateReelButtons();
  }

  // Home screen khuli hai ya nahi (page turning ke liye).
  /** The home screen came to the front (true) or left (false). */
  public void setHomeScreenOpen(boolean onHomeScreen) {
    this.onHomeScreen = onHomeScreen;
    if (!onHomeScreen) {
      homePageTurner.reset();
    }
  }

  // Reels/Shorts khule hain ya nahi (reel buttons ke liye).
  /** The app in front opened (true) or left (false) a reel feed. */
  public void setReelFeedOpen(boolean onReelScreen) {
    this.onReelScreen = onReelScreen;
    updateReelButtons();
  }

  /**
   * The reel buttons are on screen while a reel feed is open and the face controls are in use
   * (the side menu buttons are shown then: service on).
   */
  private void updateReelButtons() {
    if (onReelScreen && actionMenu.isShown()) {
      if (!reelButtons.isShown()) {
        updateScreenInfo();
        reelButtons.show(screenSize.x, screenSize.y);
      }
    } else {
      reelButtons.hide();
    }
  }

  /**
   * Keep the canvas (dwell ring, touch dot) and cursor above the side menu windows: windows
   * added later are drawn on top, so those two are re-added if they are on screen.
   */
  private void bringCursorToFront() {
    if (touchFeedbackWindow.isAttachedToWindow()) {
      hideTouchFeedback();
      showTouchFeedback();
    }
    if (cursorView.isAttachedToWindow()) {
      removeWindow(cursorView);
      try {
        windowManager.addView(cursorView, cursorLayoutParams);
      } catch (RuntimeException e) {
        Log.w(TAG, "windowManager failed to re-add cursorView: " + e.getMessage());
      }
    }
  }

  public void hideActionMenu() {
    actionMenu.hide();
    updateReelButtons();
  }

  // Agar tap hamare menu ya reel button par hai to wahi chalao.
  /**
   * A face-driven tap at the cursor position. Returns true if it landed on one of our buttons
   * (side menu or reel buttons, which then handle it), so it must not be sent to the app.
   */
  public boolean tapOurButtons(int[] cursorPositionXY) {
    // While the Action menu is open it takes every tap, so the reel buttons are not reached.
    return actionMenu.handleTap(cursorPositionXY[0], cursorPositionXY[1])
        || reelButtons.handleTap(cursorPositionXY[0], cursorPositionXY[1]);
  }

  // Cursor ke neeche wale button ko highlight karo.
  /** Highlight the button under the cursor. */
  public void highlightUnderCursor(int[] cursorPositionXY) {
    actionMenu.updateHover(cursorPositionXY[0], cursorPositionXY[1]);
    reelButtons.updateHover(cursorPositionXY[0], cursorPositionXY[1]);
  }

  private void removeWindow(View view) {
    try {
      windowManager.removeView(view);
    } catch (RuntimeException e) {
      Log.w(TAG, "windowManager failed to remove view, might not be attached.");
    }
  }

  /** This enum represents the state of camera. */
  public enum CameraBoxState {
    MAXIMIZE,
    MINIMIZE
  }

  public CameraBoxState cameraBoxState;

  public void maximizeCameraBox() {
    Log.i(TAG, "maximizeCameraBox");
    cameraBoxView.findViewById(R.id.previewVideo).setVisibility(View.VISIBLE);
    settingBtn.setVisibility(View.VISIBLE);
    resizeCameraBox(DEFAULT_FLOATING_CAMERA_WIDTH, DEFAULT_FLOATING_CAMERA_HEIGHT);

    cameraBoxView.findViewById(R.id.popBtn).setBackground(null);
    cameraBoxOverlay.setVisibility(View.VISIBLE);
    cameraBoxState = CameraBoxState.MAXIMIZE;
  }

  public void minimizeCameraBox() {
    Log.i(TAG, "minimizeCameraBox");
    cameraBoxView.findViewById(R.id.previewVideo).setVisibility(View.GONE);
    settingBtn.setVisibility(View.GONE);
    resizeCameraBox(cameraBoxPopBtn.getWidth(), cameraBoxPopBtn.getHeight());
    cameraBoxOverlay.setBackground(null);
    cameraBoxOverlay.setVisibility(View.INVISIBLE);
    cameraBoxView
        .findViewById(R.id.popBtn)
        .setBackground(ContextCompat.getDrawable(parentContext, R.drawable.custom_imagebtn_camera));
    cameraBoxState = CameraBoxState.MINIMIZE;
  }

  /** Fly floatCamView to target location */
  private void playFlyCameraBoxAnimation(int targetX, int targetY, int duration) {
    Log.i(TAG, "playFlyCameraBoxAnimation: ");

    int startX = cameraBoxLayoutParams.x;
    int startY = cameraBoxLayoutParams.y;
    flyAnim.setDuration(duration);
    flyAnim.addUpdateListener(
        animation -> {
          // In each frame.
          float fraction = animation.getAnimatedFraction();
          int currentX = (int) (startX + fraction * (targetX - startX));
          int currentY = (int) (startY + fraction * (targetY - startY));
          cameraBoxLayoutParams.x = currentX;
          cameraBoxLayoutParams.y = currentY;

          try {
            windowManager.updateViewLayout(cameraBoxView, cameraBoxLayoutParams);
          } catch (RuntimeException e) {
            Log.w(TAG, "windowManager failed to update floatCamView: " + e.getMessage());
          }
        });

    flyAnim.start();
  }

  public void resizeCameraBox(int width, int height) {
    ViewGroup.LayoutParams layoutParams = new ConstraintLayout.LayoutParams(width, height);
    innerCameraImageView.setLayoutParams(layoutParams);
    cameraBoxLayoutParams.width = width;
    cameraBoxLayoutParams.height = height;

    try {
      windowManager.updateViewLayout(cameraBoxView, cameraBoxLayoutParams);
    } catch (RuntimeException e) {
      Log.w(TAG, "windowManager failed to update floatCamView: " + e.getMessage());
    }
  }

  private void createTouchFeedback() {
    touchFeedbackWindow = View.inflate(parentContext, R.layout.touch_feedback, null);
    touchFeedback = touchFeedbackWindow.findViewById(R.id.fullscreenCanvasInner);



    touchFeedbackParams =
        new LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_DISMISS_KEYGUARD
                | LayoutParams.FLAG_HARDWARE_ACCELERATED
                | LayoutParams.FLAG_FULLSCREEN
                | LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
                | LayoutParams.FLAG_NOT_TOUCH_MODAL
                | LayoutParams.FLAG_NOT_TOUCHABLE
                | LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                | LayoutParams.FLAG_NOT_FOCUSABLE
                | LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSPARENT);

    touchFeedbackParams.gravity = Gravity.TOP | Gravity.START;
    touchFeedback.bringToFront();


  }

  private void showTouchFeedback() {
    try {
      windowManager.addView(touchFeedbackWindow, touchFeedbackParams);
    } catch (RuntimeException e) {
      Log.w(TAG, "windowManager failed to add touchFeedbackWindow: " + e.getMessage());
    }
  }

  private void hideTouchFeedback() {
    try {
      windowManager.removeView(touchFeedbackWindow);
    } catch (RuntimeException e) {
      Log.w(TAG, "windowManager failed to remove touchFeedbackWindow, might not attached.");
    }
  }

  /** Save default camera box position to make it persistent when open the app. */
  private void saveCameraBoxPosition(String key, float value) {
    Log.i(TAG, "saveDefaultPosition: " + key + " " + value);
    SharedPreferences preferences =
        parentContext.getSharedPreferences("SmartGazeSettings", Context.MODE_PRIVATE);
    SharedPreferences.Editor editor = preferences.edit();
    editor.putFloat(key, value);
    editor.apply();
  }


  // Cursor ka nishan nayi jagah par le jao.
  /**
   * Change cursor image on screen.
   */
  public void moveCursorImage(
      int[] cursorPosition) {

    cursorLayoutParams.x = cursorPosition[0] + shiftCursorImageX;// + avoidNavBarX;
    cursorLayoutParams.y = cursorPosition[1] + shiftCursorImageY;// + avoidNavBarY;

    try {
      windowManager.updateViewLayout(cursorView, cursorLayoutParams);
      cursorView.requestLayout();
    } catch (RuntimeException e) {
      Log.w(TAG, "moveCursorImage: " + e.getMessage());
    }


  }

  /**
   * If {@value SHOW_DEBUG_TEXT}, Update the information overlay on camera box.
   *
   * @param preprocessValue Time of the image preprocessing.
   * @param mediapipeValue Time of the MediaPipe processing.
   */
  public void showTimings(long preprocessValue, long mediapipeValue) {
    if (SHOW_DEBUG_TEXT) {
      cameraBoxOverlay.setOverlayInfo(preprocessValue, mediapipeValue);
    }
  }

  /**
   * Draw white dot on the user head.
   *
   * @param headCoord Head coordinate x, y.
   * @param mpImageWidth MediaPipe's image width for normalization.
   * @param mpImageHeight MediaPipe's image height for normalization.
   */
  public void drawHeadDot(float[] headCoord, int mpImageWidth, int mpImageHeight) {
    cameraBoxOverlay.setWhiteDot(
        headCoord[0] * innerCameraImageView.getWidth() / mpImageWidth,
        headCoord[1] * innerCameraImageView.getHeight() / mpImageHeight);
  }

  /** Fly camera box to screen center and hide all buttons (for setting page. ). */
  public BroadcastReceiver flyInWindowReceiver =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
          Log.i(TAG, "flyInWindowReceiver");

          if (cameraBoxState == CameraBoxState.MINIMIZE) {
            maximizeCameraBox();
          }

          int positionX = intent.getIntExtra("positionX", 0);
          int positionY = intent.getIntExtra("positionY", 0);
          int width = intent.getIntExtra("width", 0);
          int height = intent.getIntExtra("height", 0);
          playFlyCameraBoxAnimation(positionX, positionY, 300);
          resizeCameraBox(width, height);

          cameraBoxView.findViewById(R.id.popBtn).setBackground(null);
          cameraBoxView.findViewById(R.id.popBtn).setVisibility(View.INVISIBLE);
          cameraBoxView.findViewById(R.id.settingBtn).setVisibility(View.INVISIBLE);
          cameraBoxOverlay.setVisibility(View.INVISIBLE);
        }
      };

  /** Fly out to the screen edge. */
  public BroadcastReceiver flyOutWindowReceiver =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
          SharedPreferences preferences =
              parentContext.getSharedPreferences("SmartGazeSettings", Context.MODE_PRIVATE);
          float positionX =
              preferences.getFloat(
                  "savedFloatCamXNorm",
                  (float) cameraBoxLayoutParams.x / (float) screenSize.x)
                  * screenSize.x;
          float positionY =
              preferences.getFloat(
                  "savedFloatCamYNorm",
                  (float) cameraBoxLayoutParams.y / (float) screenSize.y)
                  * screenSize.y;

          float width = preferences.getFloat("defaultWidth", 0);
          float height = preferences.getFloat("defaultHeight", 0);
          resizeCameraBox((int) width, (int) height);

          playFlyCameraBoxAnimation(
              cameraBoxLeftClearOfBack((int) positionX, (int) positionY), (int) positionY, 300);
          cameraBoxView.findViewById(R.id.popBtn).setVisibility(View.VISIBLE);
          cameraBoxView.findViewById(R.id.settingBtn).setVisibility(View.VISIBLE);
        }
      };



  /**
   * The camera box's x, moved right if needed so it does not sit under the Back button in the
   * top-left corner (which would hide the camera box's own buttons).
   */
  private int cameraBoxLeftClearOfBack(int x, int y) {
    int corner = ActionMenuView.cornerButtonSize(screenSize.x, screenSize.y);
    if (y < corner) {
      return Math.max(x, corner);
    }
    return x;
  }

  // Hold ring aur hold timers update karo; 2 second poore hon to button dabao.
  /**
   * Runs every hold-to-press control for the cursor; call every tick. These are the Back and
   * menu buttons, the reel buttons, and the left/right edges of the home screen. Each presses
   * after {@link HoldTimer#HOLD_TIME_MS}, with a progress ring around the cursor
   * while it is held on one. Their areas do not overlap, so at most one is held at a time.
   *
   * @param active Whether holding counts now (face visible, service on).
   */
  public void updateHoldControls(int[] cursorPositionXY, long nowMs, boolean active) {
    float x = cursorPositionXY[0];
    float y = cursorPositionXY[1];
    // The open Action menu covers the screen and takes every tap.
    boolean menuOpen = actionMenu.isMenuOpen();
    // The edges and reel buttons only work while the face controls are in use (the side menu
    // buttons are shown then).
    boolean controlsShown = actionMenu.isShown();

    HoldTimer.State corner = actionMenu.updateHold(x, y, nowMs, active);
    HoldTimer.State reel =
        reelButtons.isShown()
            ? reelButtons.updateHold(x, y, nowMs, active && !menuOpen)
            : HoldTimer.NOT_ON_BUTTON;
    HoldTimer.State edge =
        homePageTurner.update(
            x,
            y,
            screenSize.x,
            screenSize.y,
            nowMs,
            onHomeScreen && controlsShown && !menuOpen,
            active);

    HoldTimer.State held =
        corner.onButton ? corner : (reel.onButton ? reel : (edge.onButton ? edge : null));
    // Off every control the ring is hidden (progress 0).
    float density = parentContext.getResources().getDisplayMetrics().density;
    touchFeedback.setHoldProgress(
        cursorPositionXY[0] + avoidNavBarX,
        cursorPositionXY[1] + avoidNavBarY,
        (held != null) ? held.progress : 0.f,
        HOLD_RING_RADIUS_DP * density);
  }

  // Tap ki jagah par chhota nishan dikhao.
  /** Draw small green dot where the touch event occur. */
  public void showTapDot(int[] cursorPositionXY) {
    touchFeedback.drawTapDot(
        cursorPositionXY[0] + avoidNavBarX,
        cursorPositionXY[1] + avoidNavBarY
        );


  }


  private void updateScreenInfo()
  {
    if (windowManager == null) {
      return;
    }

    // Check new screen size and rotation.
    windowManager.getDefaultDisplay().getRealSize(screenSize);
  }

  // Camera box ko screen ke andar sahi jagah rakho.
  /** Move camera box inside the screen. */
  public void placeCameraBox() {


    updateScreenInfo();

    // Update the camera box location
    // so it not going out of screen when rotate device.
    SharedPreferences preferences =
        parentContext.getSharedPreferences("SmartGazeSettings", Context.MODE_PRIVATE);
    cameraBoxLayoutParams.x =
        (int)
            (preferences.getFloat(
                "savedFloatCamXNorm",
                (float) cameraBoxLayoutParams.x / (float) screenSize.x)
                * screenSize.x);
    cameraBoxLayoutParams.y =
        (int)
            (preferences.getFloat(
                "savedFloatCamYNorm",
                (float) cameraBoxLayoutParams.y / (float) screenSize.y)
                * screenSize.y);
    cameraBoxLayoutParams.x = cameraBoxLeftClearOfBack(cameraBoxLayoutParams.x, cameraBoxLayoutParams.y);
    try {
      windowManager.updateViewLayout(cameraBoxView, cameraBoxLayoutParams);
    } catch (RuntimeException e) {
      Log.w(TAG, "WindowManager failed to update view layout: " + e.getMessage());
    }

    if (cameraBoxState == CameraBoxState.MINIMIZE) {
      maximizeCameraBox();
    }
  }




}