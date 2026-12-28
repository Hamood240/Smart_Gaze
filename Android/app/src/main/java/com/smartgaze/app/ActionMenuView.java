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
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/*
 * [Urdu]
 * Back aur menu ke gol corner buttons, aur 3x3 Action menu ko screen par banata hai.
 */
/**
 * On-screen navigation for face control.
 *
 * <ul>
 *   <li>Top-left corner: Back button (one step back).
 *   <li>Bottom-left corner: menu button, which opens the Action menu.
 *   <li>Action menu: a centred card over a dimmed screen with every {@link MenuTile} tile
 *       (3 per row), and a round close button under it.
 * </ul>
 *
 * <p>All sizes are given for a 720 px wide reference screen and scaled to this screen's width,
 * so it looks the same on every phone.
 *
 * <p>Face-driven taps (triple blink, dwell, face gestures) are checked against it with {@link
 * #handleTap} before they reach the app underneath, so it works the same on every phone. A
 * finger tap works too. Main thread only.
 */
public class ActionMenuView {
  private static final String TAG = "ActionMenuView";

  /** Width of the screen the sizes below were measured on, in px. */
  private static final float REF_SCREEN_WIDTH = 720f;

  // Sizes in reference px.
  private static final float CORNER_BUTTON = 116;
  /**
   * Gap between the corner button's edge and its round pebble, as a share of the button (the
   * corner_*.xml drawings are 83 wide with the pebble 8.5 in).
   */
  private static final float CORNER_PEBBLE_INSET_SHARE = 8.5f / 83f;
  /** Once the hold on a corner button has started, how far the cursor may drift off it. */
  private static final float STAY_SLOP = 30;
  private static final float PANEL_PADDING = 24;
  private static final float PANEL_RADIUS = 44;
  private static final float GAP = 16;
  private static final float TILE_SIZE = 200;
  private static final float TILE_RADIUS = 32;
  private static final float TILE_ICON = 96;
  private static final float TILE_LABEL_GAP = 16;
  private static final float TEXT_SIZE = 25;
  private static final float CLOSE_SIZE = 84;
  private static final float CLOSE_GAP = 28;
  private static final float HOVER_STROKE = 4;
  private static final int COLUMNS = 3;

  /** Screen dim behind the menu: the ink colour at 55%. */
  private static final int COLOR_SCRIM = 0x8C1D2A2C;
  private static final int COLOR_PANEL = 0xFFF5F3EE;
  private static final int COLOR_CELL = 0xFFFFFFFF;
  private static final int COLOR_TEXT = 0xFF1D2A2C;
  /** Outline on the button the cursor is over. */
  private static final int COLOR_HOVER = 0xFF3D6F6A;
  /** Fill of a tile while the cursor is over it. */
  private static final int COLOR_HOVER_FILL = 0xFFEEF4F2;

  /** How far outside a button (reference px) a cursor tap still counts. */
  private static final float TAP_SLOP = 12;

  /** An open menu closes by itself after this long without the cursor on it. */
  private static final long AUTO_CLOSE_MS = 15_000;

  private final Context context;
  /** Performs the actions; null when not created by the running service (e.g. in tests). */
  private final AccessibilityService service;
  private final WindowManager windowManager;
  private final ActionMenuLogic controller =
      new ActionMenuLogic(MenuTile.available());
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final Runnable autoClose = () -> setOpen(false);

  /** Called after a window is added, so the caller can keep the cursor drawn on top. */
  private Runnable onWindowAdded;

  private float scale = 1f;
  private int screenWidth;
  private int screenHeight;
  private boolean shown = false;

  private ImageView backButton;
  private ImageView menuButton;
  private FrameLayout menuRoot;
  private LinearLayout panel;
  private View closeButton;
  private View[] tileViews = new View[0];

  private boolean menuAttached = false;
  private View hoveredView;

  /** Holding the cursor on Back or the menu button presses it. */
  private final HoldTimer cornerHoldTimer = new HoldTimer();
  /** The corner button the hold is on, or null. */
  private View heldCorner;

  public ActionMenuView(Context context, WindowManager windowManager) {
    this.context = context;
    this.service = (context instanceof AccessibilityService) ? (AccessibilityService) context : null;
    this.windowManager = windowManager;
  }

  /** Side of the square corner buttons, in px, on a screen of this size. */
  public static int cornerButtonSize(int screenWidth, int screenHeight) {
    return Math.round(CORNER_BUTTON * Math.min(screenWidth, screenHeight) / REF_SCREEN_WIDTH);
  }

  public void setOnWindowAdded(Runnable onWindowAdded) {
    this.onWindowAdded = onWindowAdded;
  }

  // Corner buttons dikhao.
  /** Put the corner buttons on screen (menu closed), sized for this screen. */
  public void show(int screenWidth, int screenHeight) {
    if (shown) {
      return;
    }
    this.screenWidth = screenWidth;
    this.screenHeight = screenHeight;
    this.scale = Math.min(screenWidth, screenHeight) / REF_SCREEN_WIDTH;
    controller.setOpen(false);

    int corner = px(CORNER_BUTTON);
    backButton = createCornerButton(R.drawable.corner_back, "Back");
    backButton.setOnClickListener(v -> goBack());
    menuButton = createCornerButton(R.drawable.corner_menu, "Open action menu");
    menuButton.setOnClickListener(v -> setOpen(true));

    addWindow(backButton, windowParams(corner, corner, 0, 0));
    addWindow(menuButton, windowParams(corner, corner, 0, screenHeight - corner));
    shown = true;
  }

  // Sab chhupao.
  /** Take everything off screen. */
  public void hide() {
    closeMenuWindow();
    controller.setOpen(false);
    if (!shown) {
      return;
    }
    clearHover();
    cornerHoldTimer.reset();
    heldCorner = null;
    removeWindow(backButton);
    removeWindow(menuButton);
    shown = false;
  }

  public boolean isShown() {
    return shown;
  }

  /** Whether the Action menu panel is open (it then takes every face tap). */
  public boolean isMenuOpen() {
    return shown && controller.isOpen();
  }

  // Tap menu par ho to tile chalao.
  /**
   * A face-driven tap at screen position (x, y).
   *
   * @return true if it was on the buttons or menu, so it must not be passed on to the app.
   */
  public boolean handleTap(float x, float y) {
    if (!shown) {
      return false;
    }
    boolean wasOpen = controller.isOpen();
    ActionMenuLogic.TapResult result = controller.onTap(x, y, currentLayout(), px(TAP_SLOP));
    syncWithController(wasOpen);
    if (result.goBack) {
      goBack();
    }
    if (result.action != null) {
      perform(result.action);
    }
    return result.consumed;
  }

  // Corner button par hold timer chalao.
  /**
   * Runs the hold-to-press timer of the Back and menu buttons; call every tick. When the cursor
   * has stayed on one for {@link HoldTimer#HOLD_TIME_MS} it is pressed: Back goes
   * back, the menu button opens the menu. Press once per visit: move off and back on to press
   * again.
   *
   * @param active Whether holding counts now (face visible, service on).
   */
  public HoldTimer.State updateHold(float x, float y, long nowMs, boolean active) {
    View button = shown && !controller.isOpen() ? cornerButtonAt(x, y) : null;
    heldCorner = button;
    HoldTimer.State state =
        cornerHoldTimer.update(button, nowMs, HoldTimer.HOLD_TIME_MS, active);
    if (state.fire) {
      ActionMenuLogic.TapResult result =
          controller.onCornerHeld(
              button == backButton
                  ? ActionMenuLogic.Target.BACK_BUTTON
                  : ActionMenuLogic.Target.MENU_BUTTON);
      syncWithController(false);
      if (result.goBack) {
        goBack();
      }
    }
    return state;
  }

  /**
   * The corner button under (x, y). Once a hold has started, the cursor stays "on" that button
   * up to {@link #STAY_SLOP} outside it, so a little shake does not restart the timer.
   */
  private View cornerButtonAt(float x, float y) {
    if (heldCorner != null) {
      ActionMenuLogic.Bounds bounds = boundsOf(heldCorner);
      if (bounds != null && bounds.contains(x, y, px(STAY_SLOP))) {
        return heldCorner;
      }
    }
    ActionMenuLogic.Hit hit = controller.findTarget(x, y, currentLayout(), px(TAP_SLOP));
    switch (hit.target) {
      case BACK_BUTTON:
        return backButton;
      case MENU_BUTTON:
        return menuButton;
      default:
        return null;
    }
  }

  /** Outline whichever button the cursor at (x, y) is over. */
  public void updateHover(float x, float y) {
    if (!shown) {
      return;
    }
    ActionMenuLogic.Hit hit = controller.findTarget(x, y, currentLayout(), px(TAP_SLOP));
    if (controller.isOpen() && hit.target != ActionMenuLogic.Target.NONE) {
      // Still being used: do not close underneath the user.
      handler.removeCallbacks(autoClose);
      handler.postDelayed(autoClose, AUTO_CLOSE_MS);
    }
    View view = viewFor(hit);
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

  private View viewFor(ActionMenuLogic.Hit hit) {
    switch (hit.target) {
      case BACK_BUTTON:
        return backButton;
      case MENU_BUTTON:
        return menuButton;
      case CLOSE:
        return closeButton;
      case ITEM:
        return hit.index < tileViews.length ? tileViews[hit.index] : null;
      default:
        return null;
    }
  }

  // ---------------------------------------------------------------------------------------
  // Opening and closing.

  private void setOpen(boolean open) {
    boolean wasOpen = controller.isOpen();
    controller.setOpen(open);
    syncWithController(wasOpen);
  }

  /** Make the windows match the controller after it changed. */
  private void syncWithController(boolean wasOpen) {
    boolean open = controller.isOpen();
    if (open && !wasOpen) {
      openMenuWindow();
    } else if (!open && wasOpen) {
      closeMenuWindow();
    }
  }

  /** Remove the cursor-is-here outline, e.g. before the views it is on change. */
  private void clearHover() {
    if (hoveredView != null) {
      hoveredView.setSelected(false);
    }
    hoveredView = null;
  }

  // Action menu kholo.
  private void openMenuWindow() {
    if (!shown || menuAttached) {
      return;
    }
    clearHover();
    menuRoot = new FrameLayout(context);
    menuRoot.setBackgroundColor(COLOR_SCRIM);
    // A finger tap on the dimmed screen closes the menu.
    menuRoot.setOnClickListener(v -> setOpen(false));
    rebuildPanel();
    // The menu button is not shown while the menu is open.
    menuButton.setVisibility(View.INVISIBLE);
    addWindow(menuRoot, windowParams(screenWidth, screenHeight, 0, 0));
    menuAttached = true;
    handler.removeCallbacks(autoClose);
    handler.postDelayed(autoClose, AUTO_CLOSE_MS);
  }

  // Action menu band karo.
  private void closeMenuWindow() {
    handler.removeCallbacks(autoClose);
    clearHover();
    if (menuAttached) {
      removeWindow(menuRoot);
      menuAttached = false;
    }
    menuRoot = null;
    panel = null;
    closeButton = null;
    tileViews = new View[0];
    if (menuButton != null) {
      menuButton.setVisibility(View.VISIBLE);
    }
    hoveredView = null;
  }

  private void goBack() {
    Log.i(TAG, "Back");
    if (service != null) {
      service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
    }
  }

  // Tile ka kaam chalao (SMS, call, home, lock).
  private void perform(MenuTile action) {
    Log.i(TAG, "Action menu: " + action);
    if (service != null) {
      action.perform(service);
    }
  }

  // ---------------------------------------------------------------------------------------
  // Building the views.

  private ImageView createCornerButton(int drawableRes, String description) {
    ImageView button = new ImageView(context);
    button.setImageResource(drawableRes);
    button.setScaleType(ImageView.ScaleType.FIT_XY);
    button.setContentDescription(description);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      // The ring hugs the round pebble drawn inside the square window.
      int inset = Math.round(px(CORNER_BUTTON) * CORNER_PEBBLE_INSET_SHARE);
      button.setForeground(hoverRing(inset - px(HOVER_STROKE) / 2));
    }
    return button;
  }

  /** Build the menu: a card with every tile, and a round close button under it. */
  private void rebuildPanel() {
    if (menuRoot == null) {
      return;
    }
    clearHover();
    menuRoot.removeAllViews();

    // Holds the card and the close button; not clickable, so a tap between them reaches the
    // dimmed screen and closes the menu.
    LinearLayout column = new LinearLayout(context);
    column.setOrientation(LinearLayout.VERTICAL);
    column.setGravity(Gravity.CENTER_HORIZONTAL);

    panel = new LinearLayout(context);
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setBackground(roundRect(COLOR_PANEL, px(PANEL_RADIUS)));
    int pad = px(PANEL_PADDING);
    panel.setPadding(pad, pad, pad, pad);
    // Taps on the card itself must not reach the dimmed screen (which closes the menu).
    panel.setClickable(true);

    MenuTile[] actions = controller.getActions();
    tileViews = new View[actions.length];
    LinearLayout row = null;
    for (int i = 0; i < actions.length; i++) {
      if (i % COLUMNS == 0) {
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams =
            new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = (i == 0) ? 0 : px(GAP);
        panel.addView(row, rowParams);
      }
      View tile = createTile(actions[i]);
      LinearLayout.LayoutParams tileParams =
          new LinearLayout.LayoutParams(px(TILE_SIZE), px(TILE_SIZE));
      tileParams.leftMargin = (i % COLUMNS == 0) ? 0 : px(GAP);
      row.addView(tile, tileParams);
      tileViews[i] = tile;
    }
    column.addView(
        panel,
        new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

    ImageView close = new ImageView(context);
    close.setImageResource(R.drawable.action_menu_close);
    close.setScaleType(ImageView.ScaleType.FIT_XY);
    close.setContentDescription("Close menu");
    close.setOnClickListener(v -> setOpen(false));
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      close.setForeground(hoverRing(0));
    }
    LinearLayout.LayoutParams closeParams =
        new LinearLayout.LayoutParams(px(CLOSE_SIZE), px(CLOSE_SIZE));
    closeParams.topMargin = px(CLOSE_GAP);
    column.addView(close, closeParams);
    closeButton = close;

    FrameLayout.LayoutParams columnParams =
        new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
    columnParams.gravity = Gravity.CENTER;
    menuRoot.addView(column, columnParams);

    // A short, quiet entrance.
    column.setAlpha(0f);
    column.setScaleX(0.96f);
    column.setScaleY(0.96f);
    column.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start();
  }

  // Menu ka ek tile (icon + naam) banao.
  private View createTile(MenuTile action) {
    LinearLayout tile = new LinearLayout(context);
    tile.setOrientation(LinearLayout.VERTICAL);
    tile.setGravity(Gravity.CENTER);
    tile.setBackground(hoverable(COLOR_CELL, px(TILE_RADIUS)));
    tile.setContentDescription(action.label);
    tile.setOnClickListener(v -> {
      setOpen(false);
      perform(action);
    });

    ImageView icon = new ImageView(context);
    icon.setImageResource(action.iconRes);
    icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
    tile.addView(icon, new LinearLayout.LayoutParams(px(TILE_ICON), px(TILE_ICON)));

    TextView label = new TextView(context);
    label.setText(action.label);
    label.setTextColor(COLOR_TEXT);
    label.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(TEXT_SIZE));
    label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    label.setIncludeFontPadding(false);
    label.setGravity(Gravity.CENTER_HORIZONTAL);
    LinearLayout.LayoutParams labelParams =
        new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    labelParams.topMargin = px(TILE_LABEL_GAP);
    tile.addView(label, labelParams);
    return tile;
  }

  private static GradientDrawable roundRect(int color, float radius) {
    GradientDrawable drawable = new GradientDrawable();
    drawable.setColor(color);
    drawable.setCornerRadius(radius);
    return drawable;
  }

  /** White tile that turns pale teal with a teal outline while the cursor is over it. */
  private Drawable hoverable(int color, float radius) {
    GradientDrawable hovered = roundRect(COLOR_HOVER_FILL, radius);
    hovered.setStroke(px(HOVER_STROKE), COLOR_HOVER);
    StateListDrawable states = new StateListDrawable();
    states.addState(new int[] {android.R.attr.state_selected}, hovered);
    states.addState(new int[] {}, roundRect(color, radius));
    return states;
  }

  /** Nothing, or a teal ring while selected; drawn over the round buttons. */
  private Drawable hoverRing(int inset) {
    GradientDrawable ring = new GradientDrawable();
    ring.setShape(GradientDrawable.OVAL);
    ring.setColor(0x00000000);
    ring.setStroke(px(HOVER_STROKE), COLOR_HOVER);
    StateListDrawable states = new StateListDrawable();
    states.addState(
        new int[] {android.R.attr.state_selected}, new InsetDrawable(ring, Math.max(0, inset)));
    states.addState(new int[] {}, new ColorDrawable(0x00000000));
    return states;
  }

  // ---------------------------------------------------------------------------------------
  // Windows and geometry.

  private LayoutParams windowParams(int width, int height, int x, int y) {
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
    // Absolute screen position, so the buttons sit right in the corners (over the status and
    // navigation bars, like the reference).
    params.gravity = Gravity.TOP | Gravity.START;
    params.x = x;
    params.y = y;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      params.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      params.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
    }
    return params;
  }

  private void addWindow(View view, LayoutParams params) {
    try {
      windowManager.addView(view, params);
    } catch (RuntimeException e) {
      Log.w(TAG, "windowManager failed to add view: " + e.getMessage());
      return;
    }
    if (onWindowAdded != null) {
      onWindowAdded.run();
    }
  }

  private void removeWindow(View view) {
    if (view == null) {
      return;
    }
    try {
      windowManager.removeView(view);
    } catch (RuntimeException e) {
      Log.w(TAG, "windowManager failed to remove view, might not be attached.");
    }
  }

  private ActionMenuLogic.Layout currentLayout() {
    ActionMenuLogic.Layout layout = new ActionMenuLogic.Layout();
    layout.backButton = boundsOf(backButton);
    layout.menuButton = boundsOf(menuButton);
    if (menuAttached) {
      layout.panel = boundsOf(panel);
      layout.close = boundsOf(closeButton);
      layout.items = new ActionMenuLogic.Bounds[tileViews.length];
      for (int i = 0; i < tileViews.length; i++) {
        layout.items[i] = boundsOf(tileViews[i]);
      }
    }
    return layout;
  }

  /** Where a view is on screen, or null if it is not laid out and visible. */
  private static ActionMenuLogic.Bounds boundsOf(View view) {
    if (view == null || !view.isShown() || view.getWidth() == 0 || view.getHeight() == 0) {
      return null;
    }
    int[] location = new int[2];
    view.getLocationOnScreen(location);
    return new ActionMenuLogic.Bounds(
        location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
  }

  /** Reference px to this screen's px. */
  private int px(float referencePx) {
    return Math.round(referencePx * scale);
  }
}
