/*
 * Copyright 2024 Google LLC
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

package com.google.projectgameface;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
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

/**
 * On-screen navigation for face control.
 *
 * <ul>
 *   <li>Top-left corner: Back button (one step back).
 *   <li>Bottom-left corner: hamburger button, which opens the Action menu.
 *   <li>Action menu: centred panel over a dimmed screen, with a title, previous/next page and
 *       close buttons, and a 3 x 3 grid of {@link SideMenuAction} tiles.
 * </ul>
 *
 * <p>All sizes are measured from a reference screenshot of a 720 px wide screen and scaled to
 * this screen's width, so it looks the same on every phone.
 *
 * <p>Face-driven taps (triple blink, dwell, face gestures) are checked against it with {@link
 * #handleTap} before they reach the app underneath, so it works the same on every phone. A
 * finger tap works too. Main thread only.
 */
public class SideMenuOverlay {
  private static final String TAG = "SideMenuOverlay";

  /** Width of the screen the sizes below were measured on, in px. */
  private static final float REF_SCREEN_WIDTH = 720f;

  // Sizes in reference px.
  private static final float CORNER_BUTTON = 83;
  private static final float PANEL_WIDTH = 664;
  private static final float PANEL_PADDING_X = 21;
  private static final float PANEL_PADDING_Y = 20;
  private static final float PANEL_RADIUS = 24;
  private static final float GAP = 14;
  private static final float HEADER_HEIGHT = 93;
  private static final float HEADER_BUTTON_WIDTH = 92;
  private static final float CELL_RADIUS = 12;
  private static final float TILE_WIDTH = 198;
  private static final float TILE_HEIGHT = 182;
  private static final float TILE_ICON_WIDTH = 111;
  private static final float TILE_ICON_HEIGHT = 95;
  private static final float TILE_ICON_TOP = 25;
  private static final float TILE_LABEL_GAP = 14;
  private static final float TEXT_SIZE = 24;
  private static final float CHEVRON_WIDTH = 18;
  private static final float CHEVRON_HEIGHT = 30;
  private static final float CLOSE_ICON = 35;
  private static final float HOVER_STROKE = 4;
  private static final int COLUMNS = 3;

  // Colours sampled from the reference.
  private static final int COLOR_SCRIM = 0x80000000;
  private static final int COLOR_PANEL = 0xFFEFEDF2;
  private static final int COLOR_CELL = 0xFFFFFFFF;
  private static final int COLOR_CELL_DISABLED = 0xFFE3E1E6;
  private static final int COLOR_TEXT = 0xFF000000;
  /** Outline on the button the cursor is over. */
  private static final int COLOR_HOVER = 0xFF1A73E8;

  /** How far outside a button (reference px) a cursor tap still counts. */
  private static final float TAP_SLOP = 12;

  /** An open menu closes by itself after this long without the cursor on it. */
  private static final long AUTO_CLOSE_MS = 15_000;

  private final Context context;
  /** Performs the actions; null when not created by the running service (e.g. in tests). */
  private final AccessibilityService service;
  private final WindowManager windowManager;
  private final SideMenuController controller =
      new SideMenuController(SideMenuAction.values());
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
  private View prevButton;
  private View nextButton;
  private View[] tileViews = new View[0];

  private boolean menuAttached = false;
  private View hoveredView;

  public SideMenuOverlay(Context context, WindowManager windowManager) {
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
    menuButton = createCornerButton(R.drawable.corner_menu, "Action menu");
    menuButton.setOnClickListener(v -> setOpen(true));

    addWindow(backButton, windowParams(corner, corner, 0, 0));
    addWindow(menuButton, windowParams(corner, corner, 0, screenHeight - corner));
    shown = true;
  }

  /** Take everything off screen. */
  public void hide() {
    closeMenuWindow();
    controller.setOpen(false);
    if (!shown) {
      return;
    }
    clearHover();
    removeWindow(backButton);
    removeWindow(menuButton);
    shown = false;
  }

  public boolean isShown() {
    return shown;
  }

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
    int pageBefore = controller.getPage();
    SideMenuController.TapResult result = controller.onTap(x, y, currentLayout(), px(TAP_SLOP));
    syncWithController(wasOpen, pageBefore);
    if (result.goBack) {
      goBack();
    }
    if (result.action != null) {
      perform(result.action);
    }
    return result.consumed;
  }

  /** Outline whichever button the cursor at (x, y) is over. */
  public void updateHover(float x, float y) {
    if (!shown) {
      return;
    }
    SideMenuController.Hit hit = controller.findTarget(x, y, currentLayout(), px(TAP_SLOP));
    if (controller.isOpen() && hit.target != SideMenuController.Target.NONE) {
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

  private View viewFor(SideMenuController.Hit hit) {
    switch (hit.target) {
      case BACK_BUTTON:
        return backButton;
      case MENU_BUTTON:
        return menuButton;
      case CLOSE:
        return closeButton;
      case PREV_PAGE:
        return controller.canGoToPreviousPage() ? prevButton : null;
      case NEXT_PAGE:
        return controller.canGoToNextPage() ? nextButton : null;
      case ITEM:
        return hit.index < tileViews.length ? tileViews[hit.index] : null;
      default:
        return null;
    }
  }

  // ---------------------------------------------------------------------------------------
  // Opening, closing and paging.

  private void setOpen(boolean open) {
    boolean wasOpen = controller.isOpen();
    int pageBefore = controller.getPage();
    controller.setOpen(open);
    syncWithController(wasOpen, pageBefore);
  }

  /** Make the windows match the controller after it changed. */
  private void syncWithController(boolean wasOpen, int pageBefore) {
    boolean open = controller.isOpen();
    if (open && !wasOpen) {
      openMenuWindow();
    } else if (!open && wasOpen) {
      closeMenuWindow();
    } else if (open && controller.getPage() != pageBefore) {
      rebuildPanel();
    }
  }

  /** Remove the cursor-is-here outline, e.g. before the views it is on change. */
  private void clearHover() {
    if (hoveredView != null) {
      hoveredView.setSelected(false);
    }
    hoveredView = null;
  }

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
    // The hamburger is not shown while the menu is open.
    menuButton.setVisibility(View.INVISIBLE);
    addWindow(menuRoot, windowParams(screenWidth, screenHeight, 0, 0));
    menuAttached = true;
    handler.removeCallbacks(autoClose);
    handler.postDelayed(autoClose, AUTO_CLOSE_MS);
  }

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
    prevButton = null;
    nextButton = null;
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

  private void perform(SideMenuAction action) {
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
      button.setForeground(hoverOutline(px(14)));
    }
    return button;
  }

  /** (Re)build the panel for the current page. */
  private void rebuildPanel() {
    if (menuRoot == null) {
      return;
    }
    clearHover();
    menuRoot.removeAllViews();

    panel = new LinearLayout(context);
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setBackground(roundRect(COLOR_PANEL, px(PANEL_RADIUS)));
    panel.setPadding(px(PANEL_PADDING_X), px(PANEL_PADDING_Y), px(PANEL_PADDING_X), px(PANEL_PADDING_Y));
    // Taps on the panel itself must not reach the dimmed screen (which closes the menu).
    panel.setClickable(true);

    panel.addView(createHeader());

    SideMenuAction[] actions = controller.getActionsOnPage();
    tileViews = new View[actions.length];
    LinearLayout row = null;
    for (int i = 0; i < actions.length; i++) {
      if (i % COLUMNS == 0) {
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams =
            new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(TILE_HEIGHT));
        rowParams.topMargin = px(GAP);
        panel.addView(row, rowParams);
      }
      View tile = createTile(actions[i]);
      LinearLayout.LayoutParams tileParams =
          new LinearLayout.LayoutParams(px(TILE_WIDTH), px(TILE_HEIGHT));
      tileParams.leftMargin = (i % COLUMNS == 0) ? 0 : px(GAP);
      row.addView(tile, tileParams);
      tileViews[i] = tile;
    }

    FrameLayout.LayoutParams panelParams =
        new FrameLayout.LayoutParams(px(PANEL_WIDTH), FrameLayout.LayoutParams.WRAP_CONTENT);
    panelParams.gravity = Gravity.CENTER;
    menuRoot.addView(panel, panelParams);
  }

  private View createHeader() {
    LinearLayout header = new LinearLayout(context);
    header.setOrientation(LinearLayout.HORIZONTAL);
    header.setLayoutParams(
        new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(HEADER_HEIGHT)));

    TextView title = new TextView(context);
    title.setText("Action menu");
    title.setTextColor(COLOR_TEXT);
    title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(TEXT_SIZE));
    title.setGravity(Gravity.CENTER);
    title.setBackground(roundRect(COLOR_CELL, px(CELL_RADIUS)));
    // The title takes whatever width the three buttons leave.
    header.addView(title, new LinearLayout.LayoutParams(0, px(HEADER_HEIGHT), 1f));

    prevButton = createHeaderButton(R.drawable.action_menu_prev, "Previous page",
        CHEVRON_WIDTH, CHEVRON_HEIGHT, controller.canGoToPreviousPage());
    prevButton.setOnClickListener(v -> changePage(-1));
    nextButton = createHeaderButton(R.drawable.action_menu_next, "Next page",
        CHEVRON_WIDTH, CHEVRON_HEIGHT, controller.canGoToNextPage());
    nextButton.setOnClickListener(v -> changePage(+1));
    closeButton = createHeaderButton(R.drawable.action_menu_close, "Close",
        CLOSE_ICON, CLOSE_ICON, true);
    closeButton.setOnClickListener(v -> setOpen(false));

    for (View button : new View[] {prevButton, nextButton, closeButton}) {
      LinearLayout.LayoutParams params =
          new LinearLayout.LayoutParams(px(HEADER_BUTTON_WIDTH), px(HEADER_HEIGHT));
      params.leftMargin = px(GAP);
      header.addView(button, params);
    }
    return header;
  }

  private void changePage(int delta) {
    int pageBefore = controller.getPage();
    if (controller.changePage(delta)) {
      syncWithController(true, pageBefore);
    }
  }

  private View createHeaderButton(
      int iconRes, String description, float iconWidth, float iconHeight, boolean enabled) {
    ImageView button = new ImageView(context);
    button.setImageResource(iconRes);
    button.setScaleType(ImageView.ScaleType.FIT_CENTER);
    int padX = Math.round((px(HEADER_BUTTON_WIDTH) - px(iconWidth)) / 2f);
    int padY = Math.round((px(HEADER_HEIGHT) - px(iconHeight)) / 2f);
    button.setPadding(padX, padY, padX, padY);
    button.setContentDescription(description);
    button.setEnabled(enabled);
    button.setBackground(
        enabled ? hoverable(COLOR_CELL, px(CELL_RADIUS)) : roundRect(COLOR_CELL_DISABLED, px(CELL_RADIUS)));
    return button;
  }

  private View createTile(SideMenuAction action) {
    LinearLayout tile = new LinearLayout(context);
    tile.setOrientation(LinearLayout.VERTICAL);
    tile.setGravity(Gravity.CENTER_HORIZONTAL);
    tile.setBackground(hoverable(COLOR_CELL, px(CELL_RADIUS)));
    tile.setContentDescription(action.label);
    tile.setOnClickListener(v -> {
      setOpen(false);
      perform(action);
    });

    ImageView icon = new ImageView(context);
    icon.setImageResource(action.iconRes);
    icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
    LinearLayout.LayoutParams iconParams =
        new LinearLayout.LayoutParams(px(TILE_ICON_WIDTH), px(TILE_ICON_HEIGHT));
    iconParams.topMargin = px(TILE_ICON_TOP);
    tile.addView(icon, iconParams);

    TextView label = new TextView(context);
    label.setText(action.label);
    label.setTextColor(COLOR_TEXT);
    label.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(TEXT_SIZE));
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

  /** White cell that gets a blue outline while the cursor is over it ("selected"). */
  private Drawable hoverable(int color, float radius) {
    GradientDrawable hovered = roundRect(color, radius);
    hovered.setStroke(px(HOVER_STROKE), COLOR_HOVER);
    StateListDrawable states = new StateListDrawable();
    states.addState(new int[] {android.R.attr.state_selected}, hovered);
    states.addState(new int[] {}, roundRect(color, radius));
    return states;
  }

  /** Transparent, with a blue outline while selected; drawn over the corner buttons. */
  private Drawable hoverOutline(float radius) {
    GradientDrawable hovered = new GradientDrawable();
    hovered.setColor(0x00000000);
    hovered.setCornerRadius(radius);
    hovered.setStroke(px(HOVER_STROKE), COLOR_HOVER);
    StateListDrawable states = new StateListDrawable();
    states.addState(new int[] {android.R.attr.state_selected}, hovered);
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

  private SideMenuController.Layout currentLayout() {
    SideMenuController.Layout layout = new SideMenuController.Layout();
    layout.backButton = boundsOf(backButton);
    layout.menuButton = boundsOf(menuButton);
    if (menuAttached) {
      layout.panel = boundsOf(panel);
      layout.close = boundsOf(closeButton);
      layout.prevPage = boundsOf(prevButton);
      layout.nextPage = boundsOf(nextButton);
      layout.items = new SideMenuController.Bounds[tileViews.length];
      for (int i = 0; i < tileViews.length; i++) {
        layout.items[i] = boundsOf(tileViews[i]);
      }
    }
    return layout;
  }

  /** Where a view is on screen, or null if it is not laid out and visible. */
  private static SideMenuController.Bounds boundsOf(View view) {
    if (view == null || !view.isShown() || view.getWidth() == 0 || view.getHeight() == 0) {
      return null;
    }
    int[] location = new int[2];
    view.getLocationOnScreen(location);
    return new SideMenuController.Bounds(
        location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
  }

  /** Reference px to this screen's px. */
  private int px(float referencePx) {
    return Math.round(referencePx * scale);
  }
}
