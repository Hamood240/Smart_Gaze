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

/**
 * Dwell click: hold the cursor inside a small circle for the dwell time and it taps there.
 *
 * <p>GameFace works over every app and cannot see on-screen buttons, so "dwelling" means the
 * cursor staying still. Guards against tapping everything:
 *
 * <ul>
 *   <li>after a tap, nothing taps again until the cursor has left the circle;
 *   <li>any other tap (e.g. from a face gesture) also counts, see {@link #noteExternalClick};
 *   <li>the caller passes {@code active = false} whenever dwelling must not run (face not
 *       visible, cursor paused, dragging...), which resets the timer.
 * </ul>
 *
 * <p>Pure logic with caller-supplied time; call from one thread (the service tick).
 */
public class DwellClickDetector {

  /** What the dwell timer looks like this tick, and whether it just fired. */
  public static final class Update {
    /** 0..1, how full the dwell timer is. */
    public final float progress;
    /** True on the one tick the dwell completes: tap now. */
    public final boolean fire;

    Update(float progress, boolean fire) {
      this.progress = progress;
      this.fire = fire;
    }
  }

  private static final Update IDLE = new Update(0.f, false);

  private boolean hasAnchor = false;
  private float anchorX;
  private float anchorY;
  private long anchorTimeMs;
  /** Already tapped at this anchor: wait for the cursor to move away. */
  private boolean spent = false;

  private boolean hasLastUpdate = false;
  private long lastUpdateMs;

  /**
   * @param x Cursor x.
   * @param y Cursor y.
   * @param nowMs Current time.
   * @param dwellMs How long to hold still to tap; 0 or less disables dwell.
   * @param radiusPx How far the cursor may wander and still count as holding still.
   * @param active Whether dwelling is allowed right now; false resets the timer.
   * @param paused Hold the timer where it is without resetting it (e.g. while a triple blink
   *     is in progress, so the two cannot both tap).
   */
  public Update update(
      float x, float y, long nowMs, long dwellMs, float radiusPx, boolean active, boolean paused) {
    if (!active || dwellMs <= 0) {
      reset();
      return IDLE;
    }
    long stepMs = hasLastUpdate ? Math.max(0, nowMs - lastUpdateMs) : 0;
    hasLastUpdate = true;
    lastUpdateMs = nowMs;

    if (!hasAnchor || distance(x, y, anchorX, anchorY) > radiusPx) {
      // Started moving (or first tick): the timer starts over here.
      setAnchor(x, y, nowMs);
      spent = false;
      return IDLE;
    }
    if (spent) {
      return IDLE;
    }
    if (paused) {
      // Push the start forward so paused time does not count.
      anchorTimeMs += stepMs;
    }
    long elapsed = nowMs - anchorTimeMs;
    if (paused) {
      return new Update(Math.min(1.f, (float) elapsed / (float) dwellMs), false);
    }
    if (elapsed < dwellMs) {
      return new Update((float) elapsed / (float) dwellMs, false);
    }
    spent = true;
    return new Update(1.f, true);
  }

  /**
   * Another tap happened at the cursor (e.g. a face gesture). Do not dwell-tap the same spot
   * again until the cursor moves away.
   */
  public void noteExternalClick(float x, float y, long nowMs) {
    setAnchor(x, y, nowMs);
    spent = true;
  }

  public void reset() {
    hasAnchor = false;
    spent = false;
    hasLastUpdate = false;
  }

  private void setAnchor(float x, float y, long nowMs) {
    hasAnchor = true;
    anchorX = x;
    anchorY = y;
    anchorTimeMs = nowMs;
  }

  private static float distance(float ax, float ay, float bx, float by) {
    float dx = ax - bx;
    float dy = ay - by;
    return (float) Math.sqrt(dx * dx + dy * dy);
  }
}
