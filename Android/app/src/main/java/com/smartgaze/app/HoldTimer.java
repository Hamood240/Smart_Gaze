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

/*
 * [Urdu]
 * Hold-to-press ka timer: cursor ek button par 2 second ruke to button dab jata hai.
 * Aik hold par sirf aik dafa dabta hai; dobara ke liye cursor hata kar wapas lao.
 */
/**
 * Dwell on a button: keep the cursor on the same button for the dwell time and it is pressed.
 *
 * <p>This follows which button the cursor is over, so small cursor jitter on the button does not
 * restart the timer. After a press, the same button is not pressed again until the cursor leaves
 * it.
 *
 * <p>Pure logic with caller-supplied time; call from one thread (the service tick).
 */
public class HoldTimer {
  /**
   * How long the cursor must stay on one of our buttons (Back, menu, reel buttons, home-screen
   * edges) to press it. Change it here to change it everywhere.
   */
  public static final long HOLD_TIME_MS = 2000;


  /** What the timer looks like this tick. */
  public static final class State {
    /** The cursor is over a button (even if the timer is not running). */
    public final boolean onButton;
    /** 0..1, how full the timer is; 0 when it is not running (nothing to draw). */
    public final float progress;
    /** True on the one tick the dwell completes: press the button now. */
    public final boolean fire;

    State(boolean onButton, float progress, boolean fire) {
      this.onButton = onButton;
      this.progress = progress;
      this.fire = fire;
    }
  }

  static final State NOT_ON_BUTTON = new State(false, 0.f, false);
  private static final State ON_BUTTON_IDLE = new State(true, 0.f, false);

  private Object button = null;
  private long startMs;
  /** Already pressed: wait for the cursor to leave the button. */
  private boolean spent = false;

  // Har tick par: cursor kis button par hai, aur ring kitni bhari.
  /**
   * @param button The button under the cursor, or null.
   * @param nowMs Current time.
   * @param dwellMs How long to stay on the button to press it.
   * @param active Whether dwelling is allowed right now (face visible, service on); false
   *     resets the timer.
   */
  public State update(Object button, long nowMs, long dwellMs, boolean active) {
    if (button == null) {
      reset();
      return NOT_ON_BUTTON;
    }
    if (!active || dwellMs <= 0) {
      reset();
      return ON_BUTTON_IDLE;
    }
    if (button != this.button) {
      // Arrived on a (new) button: start over.
      this.button = button;
      startMs = nowMs;
      spent = false;
      return ON_BUTTON_IDLE;
    }
    if (spent) {
      return ON_BUTTON_IDLE;
    }
    long elapsed = nowMs - startMs;
    if (elapsed < dwellMs) {
      return new State(true, (float) elapsed / (float) dwellMs, false);
    }
    spent = true;
    return new State(true, 1.f, true);
  }

  // Timer zero.
  public void reset() {
    button = null;
    spent = false;
  }
}
