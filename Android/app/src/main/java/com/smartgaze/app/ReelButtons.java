/*
 * Copyright 2026 Smart Gaze team
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.smartgaze.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.widget.ImageView;
import android.widget.LinearLayout;

/*
 * [Urdu]
 * Reels par right side mein upar/neeche ke buttons. Cursor 2 second rakho to agli
 * ya pichli reel aa jati hai. Blink ya tap in par kuch nahi karte (video ruk na jaye).
 */
/**
 * Up and down buttons on the right edge of the screen while a reel feed is open (YouTube
 * Shorts, Instagram / Facebook Reels, TikTok). Up goes to the previous reel, down to the next,
 * by swiping the feed like a finger would.
 *
 * <p>Face control presses these buttons by <b>dwell only</b>: hold the cursor on a button for
 * {@link #HOLD_MS} and it scrolls, with a progress ring around the cursor meanwhile (see
 * {@link #updateHold}). Blinking again and again to scroll would be tiring, so a triple blink
 * on the buttons does nothing (see {@link #handleTap}). Finger taps still work.
 *
 * <p>Sizes are in px of a 720 px wide screen and scaled to this one, like {@link
 * ActionMenuView}. Main thread only.
 */
public class ReelButtons {
  private static final String TAG = "ReelButtons";

  /** How long to hold the cursor on a button to scroll. Change it here. */
  public static final long HOLD_MS = HoldTimer.HOLD_TIME_MS;

  private static final float REF_SCREEN_WIDTH = 720f;
  /** Button size and the gap between the two, in reference px. */
  private static final float BUTTON = 96;
  private static final float GAP = 20;
  private static final float HOVER_STROKE = 4;
  private static final float HOVER_RADIUS = 16;
  private static final int COLOR_HOVER = 0xFF3D6F6A;
  /** How far outside a button (reference px) a cursor tap still counts. */
  private static final float TAP_SLOP = 12;
  /**
   * Once the cursor is on a button, it counts as still on it up to this far outside (reference
   * px), so face-cursor jitter at the edge does not restart the dwell.
   */
  private static final float STAY_SLOP = 30;

  /**
   * Top of the upper button, as a fraction of the screen height: above the like / comment /
   * share column the reel apps put on the right, lower down.
   */
  private static final float TOP_FRACTION = 0.22f;

  /** The swipe: from this fraction of the screen height, over this fraction, in this time. */
  private static final float SWIPE_START = 0.70f;
  private static final float SWIPE_LENGTH = 0.40f;
  private static final int SWIPE_DURATION_MS = 200;

  private final Context context;
  private final AccessibilityService service;
  private final WindowManager windowManager;

  private Runnable onWindowAdded;
  private float scale = 1f;
  private int screenWidth;
  private int screenHeight;

  private LinearLayout root;
  private ImageView upButton;
  private ImageView downButton;
  private View hoveredView;

  private final HoldTimer holdTimer = new HoldTimer();

  public ReelButtons(Context context, WindowManager windowManager) {
    this.context = context;
    this.service = (context instanceof AccessibilityService) ? (AccessibilityService) context : null;
    this.windowManager = windowManager;
  }

  /** Called after the window is added, so the caller can keep the cursor drawn on top. */
  public void setOnWindowAdded(Runnable onWindowAdded) {
    this.onWindowAdded = onWindowAdded;
  }

  public boolean isShown() {
    return root != null;
  }

  // Buttons dikhao.
  public void show(int screenWidth, int screenHeight) {
    if (isShown()) {
      return;
    }
    this.screenWidth = screenWidth;
    this.screenHeight = screenHeight;
    this.scale = Math.min(screenWidth, screenHeight) / REF_SCREEN_WIDTH;

    root = new LinearLayout(context);
    root.setOrientation(LinearLayout.VERTICAL);
    upButton = createButton(R.drawable.reel_up, "Previous reel");
    upButton.setOnClickListener(v -> scroll(false));
    downButton = createButton(R.drawable.reel_down, "Next reel");
    downButton.setOnClickListener(v -> scroll(true));
    root.addView(upButton, new LinearLayout.LayoutParams(px(BUTTON), px(BUTTON)));
    LinearLayout.LayoutParams downParams = new LinearLayout.LayoutParams(px(BUTTON), px(BUTTON));
    downParams.topMargin = px(GAP);
    root.addView(downButton, downParams);

    int width = px(BUTTON);
    int height = px(BUTTON) * 2 + px(GAP);
    LayoutParams params =
        new LayoutParams(
            width,
            height,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE
                | LayoutParams.FLAG_NOT_TOUCH_MODAL
                | LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT);
    params.gravity = Gravity.TOP | Gravity.START;
    params.x = screenWidth - width;
    params.y = Math.round(screenHeight * TOP_FRACTION);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      params.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
    }
    try {
      windowManager.addView(root, params);
    } catch (RuntimeException e) {
      Log.w(TAG, "windowManager failed to add view: " + e.getMessage());
      root = null;
      return;
    }
    if (onWindowAdded != null) {
      onWindowAdded.run();
    }
  }

  // Buttons chhupao.
  public void hide() {
    if (!isShown()) {
      return;
    }
    try {
      windowManager.removeView(root);
    } catch (RuntimeException e) {
      Log.w(TAG, "windowManager failed to remove view, might not be attached.");
    }
    root = null;
    upButton = null;
    downButton = null;
    hoveredView = null;
    holdTimer.reset();
  }

  // Tap ko roko taa ke neeche wali video par na jaye.
  /**
   * A face-driven tap (triple blink) at screen position (x, y). The buttons are worked by dwell
   * only, so a tap on them does nothing.
   *
   * @return true if it was on a button, so it must not be passed on to the app (it would pause
   *     the video).
   */
  public boolean handleTap(float x, float y) {
    return cursorTarget(x, y) != null;
  }

  /** Whether the cursor at (x, y) is over one of the buttons. */
  public boolean isOverButton(float x, float y) {
    return cursorTarget(x, y) != null;
  }

  // Hold timer chalao; poora ho to reel scroll.
  /**
   * Runs the dwell for the cursor at (x, y); call every tick. Scrolls when the cursor has
   * stayed on a button for {@link #HOLD_MS}.
   *
   * @param active Whether dwelling is allowed now (face visible, service on, menu closed).
   * @return The timer state: draw the ring while {@code progress > 0}.
   */
  public HoldTimer.State updateHold(float x, float y, long nowMs, boolean active) {
    View button = cursorTarget(x, y);
    HoldTimer.State state = holdTimer.update(button, nowMs, HOLD_MS, active);
    if (state.fire) {
      scroll(button == downButton);
    }
    return state;
  }

  /** Outline the button the cursor at (x, y) is over. */
  public void updateHover(float x, float y) {
    View view = cursorTarget(x, y);
    if (view == hoveredView) {
      return;
    }
    if (hoveredView != null) {
      hoveredView.setSelected(false);
    }
    hoveredView = view;
    if (view != null) {
      view.setSelected(true);
    }
  }

  /**
   * The button the cursor at (x, y) is on: the button it was already on while still within
   * {@link #STAY_SLOP} of it, otherwise {@link #buttonAt}.
   */
  private View cursorTarget(float x, float y) {
    if (!isShown()) {
      return null;
    }
    if (hoveredView != null) {
      ActionMenuLogic.Bounds bounds = boundsOf(hoveredView);
      if (bounds != null && bounds.contains(x, y, px(STAY_SLOP))) {
        return hoveredView;
      }
    }
    return buttonAt(x, y);
  }

  /** The button at (x, y) allowing for slop, the closer one if both match, or null. */
  private View buttonAt(float x, float y) {
    if (!isShown()) {
      return null;
    }
    ActionMenuLogic.Bounds up = boundsOf(upButton);
    ActionMenuLogic.Bounds down = boundsOf(downButton);
    float slop = px(TAP_SLOP);
    boolean onUp = up != null && up.contains(x, y, slop);
    boolean onDown = down != null && down.contains(x, y, slop);
    if (onUp && onDown) {
      return up.distanceSqToCenter(x, y) <= down.distanceSqToCenter(x, y) ? upButton : downButton;
    }
    return onUp ? upButton : (onDown ? downButton : null);
  }

  // Agli ya pichli reel ke liye swipe.
  /** Swipe the feed: up to the next reel, or down to the previous one. */
  private void scroll(boolean next) {
    Log.i(TAG, next ? "Next reel" : "Previous reel");
    if (service == null) {
      return;
    }
    float x = screenWidth / 2f;
    float start = screenHeight * (next ? SWIPE_START : 1f - SWIPE_START);
    float offset = screenHeight * SWIPE_LENGTH * (next ? -1 : 1);
    service.dispatchGesture(
        TouchGestures.swipeGesture(x, start, 0, offset, SWIPE_DURATION_MS),
        /* callback= */ null,
        /* handler= */ null);
  }

  private ImageView createButton(int drawableRes, String description) {
    ImageView button = new ImageView(context);
    button.setImageResource(drawableRes);
    button.setScaleType(ImageView.ScaleType.FIT_XY);
    button.setContentDescription(description);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      button.setForeground(hoverOutline());
    }
    return button;
  }

  /** Transparent, with a blue outline while the cursor is over the button ("selected"). */
  private Drawable hoverOutline() {
    GradientDrawable hovered = new GradientDrawable();
    hovered.setColor(0x00000000);
    hovered.setCornerRadius(px(HOVER_RADIUS));
    hovered.setStroke(px(HOVER_STROKE), COLOR_HOVER);
    StateListDrawable states = new StateListDrawable();
    states.addState(new int[] {android.R.attr.state_selected}, hovered);
    states.addState(new int[] {}, new ColorDrawable(0x00000000));
    return states;
  }

  private static ActionMenuLogic.Bounds boundsOf(View view) {
    if (view == null || !view.isShown() || view.getWidth() == 0 || view.getHeight() == 0) {
      return null;
    }
    int[] location = new int[2];
    view.getLocationOnScreen(location);
    return new ActionMenuLogic.Bounds(
        location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
  }

  private int px(float referencePx) {
    return Math.round(referencePx * scale);
  }
}
