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


/** Carries out the actions the face gestures ask for. */
public class DispatchEventHelper {
  /** How long a tap lasts. */
  private static final int TAP_DURATION_MS = 250;

  /**
   * Helper function to check the event type and dispatch the events desired location.
   * @param parentService Needed for {@code dispatchGesture}.
   * @param cursorController Some event need cursor control.
   * @param serviceUiManager For our own buttons and the touch dot.
   * @param event Event to dispatch.
   */
  public static void checkAndDispatchEvent(
      CursorAccessibilityService parentService,
      CursorController cursorController,
      ServiceUiManager serviceUiManager,
      BlendshapeEventTriggerConfig.EventType event) {
    checkAndDispatchEvent(parentService, cursorController, serviceUiManager, event, null);
  }

  /**
   * Like {@link #checkAndDispatchEvent(CursorAccessibilityService, CursorController,
   * ServiceUiManager, BlendshapeEventTriggerConfig.EventType)}, but taps land at
   * {@code positionOverride} instead of the current cursor position when it is not null (a
   * triple blink taps where the cursor was when the first blink began).
   */
  public static void checkAndDispatchEvent(
      CursorAccessibilityService parentService,
      CursorController cursorController,
      ServiceUiManager serviceUiManager,
      BlendshapeEventTriggerConfig.EventType event,
      int[] positionOverride) {

    int[] cursorPosition =
        (positionOverride != null) ? positionOverride : cursorController.getCursorPositionXY();

    switch (event) {
      case CURSOR_TOUCH:
        // A tap on our buttons (side menu, reel buttons) works them instead of reaching the app.
        if (serviceUiManager.handleOverlayTap(cursorPosition)) {
          serviceUiManager.drawTouchDot(cursorPosition);
          break;
        }
        parentService.dispatchGesture(
            CursorUtils.createClick(
                cursorPosition[0],
                cursorPosition[1],
                /* startTime= */ 0,
                /* duration= */ TAP_DURATION_MS),
            /* callback= */ null,
            /* handler= */ null);

        serviceUiManager.drawTouchDot(cursorPosition);
        break;

      case CURSOR_RESET:
        cursorController.resetCursorToCenter();
        break;

      default:
    }
  }
}
