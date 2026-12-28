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


/*
 * [Urdu]
 * Face gesture ka action asal mein chalata hai: tap ya cursor center.
 * Pehle dekhta hai ke tap hamare apne button (menu, reel) par to nahi, warna Android ko tap bhejta hai.
 */
/** Carries out the actions the face gestures ask for. */
public class ActionRunner {
  /** How long a tap lasts. */
  private static final int TAP_DURATION_MS = 250;

  // Action ke hisaab se tap karo ya cursor center karo.
  /**
   * Helper function to check the event type and dispatch the events desired location.
   * @param parentService Needed for {@code dispatchGesture}.
   * @param cursorMover Some event need cursor control.
   * @param overlays For our own buttons and the touch dot.
   * @param event Event to dispatch.
   */
  public static void performAction(
      SmartGazeService parentService,
      CursorMover cursorMover,
      OverlayManager overlays,
      GestureSettings.FaceAction event) {
    performAction(parentService, cursorMover, overlays, event, null);
  }

  /**
   * Like {@link #performAction(SmartGazeService, CursorMover,
   * OverlayManager, GestureSettings.FaceAction)}, but taps land at
   * {@code positionOverride} instead of the current cursor position when it is not null (a
   * triple blink taps where the cursor was when the first blink began).
   */
  public static void performAction(
      SmartGazeService parentService,
      CursorMover cursorMover,
      OverlayManager overlays,
      GestureSettings.FaceAction event,
      int[] positionOverride) {

    int[] cursorPosition =
        (positionOverride != null) ? positionOverride : cursorMover.getCursorPosition();

    switch (event) {
      case SELECT:
        // A tap on our buttons (side menu, reel buttons) works them instead of reaching the app.
        if (overlays.tapOurButtons(cursorPosition)) {
          overlays.showTapDot(cursorPosition);
          break;
        }
        parentService.dispatchGesture(
            TouchGestures.tapGesture(
                cursorPosition[0],
                cursorPosition[1],
                /* startTime= */ 0,
                /* duration= */ TAP_DURATION_MS),
            /* callback= */ null,
            /* handler= */ null);

        overlays.showTapDot(cursorPosition);
        break;

      case CENTER_CURSOR:
        cursorMover.centerCursor();
        break;

      default:
    }
  }
}
