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
import android.util.Log;

/*
 * [Urdu]
 * Home screen par cursor left ya right kinare par 2 second rakho to page badal jata hai.
 */
/**
 * On the home screen, holding the cursor at the left or right edge of the screen turns the
 * page: after {@link HoldTimer#HOLD_TIME_MS} (with the progress ring around the
 * cursor meanwhile) it swipes to the previous or next home screen page. Keep holding to keep
 * turning pages; each page restarts the ring.
 *
 * <p>The edges stop short of the corners, where the Back and menu buttons are. Main thread
 * only.
 */
public class HomePageTurner {
  private static final String TAG = "HomePageTurner";

  /** Which edge the cursor is held at. */
  public enum Edge {
    LEFT,
    RIGHT
  }

  /** How wide each edge zone is, as a share of the screen width. */
  static final float EDGE_SHARE = 0.06f;
  /** Once a hold has started, the zone grows to this, so a little shake does not restart it. */
  static final float EDGE_STAY_SHARE = 0.09f;
  /** The zones leave this share of the screen height free at the top and bottom (corners). */
  static final float CORNER_SHARE = 0.15f;

  // The swipe: finger across the middle of the screen, quick enough to flip the page.
  private static final float SWIPE_FROM = 0.80f;
  private static final float SWIPE_TO = 0.20f;
  private static final float SWIPE_Y = 0.50f;
  private static final int SWIPE_DURATION_MS = 220;

  private final HoldTimer timer = new HoldTimer();
  private AccessibilityService service;
  private Edge heldEdge = null;

  public void setAccessibilityService(AccessibilityService service) {
    this.service = service;
  }

  // Cursor kis kinare (left/right) par hai, ya kisi par nahi.
  /**
   * The edge zone (x, y) is in, or null. {@code held} is the edge a hold is already running
   * on: that zone is a little wider.
   */
  static Edge edgeAt(float x, float y, int screenWidth, int screenHeight, Edge held) {
    if (screenWidth <= 0 || screenHeight <= 0) {
      return null;
    }
    if (y < screenHeight * CORNER_SHARE || y > screenHeight * (1f - CORNER_SHARE)) {
      return null;
    }
    float leftZone = screenWidth * (held == Edge.LEFT ? EDGE_STAY_SHARE : EDGE_SHARE);
    float rightZone = screenWidth * (held == Edge.RIGHT ? EDGE_STAY_SHARE : EDGE_SHARE);
    if (x <= leftZone) {
      return Edge.LEFT;
    }
    if (x >= screenWidth - rightZone) {
      return Edge.RIGHT;
    }
    return null;
  }

  // Har tick par kinare ka timer chalao; poora ho to swipe karo.
  /**
   * Call every tick.
   *
   * @param onHomeScreen Whether the home screen is in front; elsewhere the edges do nothing.
   * @param active Whether holding counts now (face visible, service on).
   * @return The timer's state; {@code onButton} is true while the cursor is held at an edge of
   *     the home screen.
   */
  public HoldTimer.State update(
      float x,
      float y,
      int screenWidth,
      int screenHeight,
      long nowMs,
      boolean onHomeScreen,
      boolean active) {
    Edge edge = onHomeScreen ? edgeAt(x, y, screenWidth, screenHeight, heldEdge) : null;
    heldEdge = edge;
    HoldTimer.State state =
        timer.update(edge, nowMs, HoldTimer.HOLD_TIME_MS, active);
    if (state.fire) {
      swipe(edge, screenWidth, screenHeight);
      // Start the next page's hold right away, so holding on keeps turning pages.
      timer.reset();
    }
    return state;
  }

  public void reset() {
    timer.reset();
    heldEdge = null;
  }

  // Home screen ka agla ya pichla page.
  /** Right edge: next page (finger right to left). Left edge: previous page. */
  private void swipe(Edge edge, int screenWidth, int screenHeight) {
    if (service == null) {
      return;
    }
    Log.i(TAG, edge == Edge.RIGHT ? "Next home page" : "Previous home page");
    float from = screenWidth * (edge == Edge.RIGHT ? SWIPE_FROM : SWIPE_TO);
    float to = screenWidth * (edge == Edge.RIGHT ? SWIPE_TO : SWIPE_FROM);
    service.dispatchGesture(
        TouchGestures.swipeGesture(from, screenHeight * SWIPE_Y, to - from, 0, SWIPE_DURATION_MS),
        /* callback= */ null,
        /* handler= */ null);
  }
}
