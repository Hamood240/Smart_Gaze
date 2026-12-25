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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ButtonDwellTimerTest {
  private static final long TICK_MS = 16;
  private static final long DWELL_MS = 2000;
  private static final Object UP = new Object();
  private static final Object DOWN = new Object();

  private final ButtonDwellTimer timer = new ButtonDwellTimer();
  private long now = 0;
  private ButtonDwellTimer.State last;

  /** Runs ticks for {@code ms} with the cursor on {@code button}; returns how many presses fired. */
  private int run(long ms, Object button, boolean active) {
    int fired = 0;
    long end = now + ms;
    while (now < end) {
      now += TICK_MS;
      last = timer.update(button, now, DWELL_MS, active);
      if (last.fire) {
        fired++;
      }
    }
    return fired;
  }

  @Test
  public void holdingOnButtonForDwellTime_pressesOnce() {
    assertEquals(0, run(DWELL_MS - 100, UP, true));
    assertTrue(last.progress > 0.9f && last.progress < 1.f);
    assertEquals(1, run(200, UP, true));
  }

  @Test
  public void keepHolding_doesNotPressAgainAndHidesRing() {
    assertEquals(1, run(DWELL_MS + 100, UP, true));
    assertEquals(0, run(DWELL_MS * 3, UP, true));
    assertTrue(last.onButton);
    assertEquals(0.f, last.progress, 0.f);
  }

  @Test
  public void leavingAndComingBack_pressesAgain() {
    assertEquals(1, run(DWELL_MS + 100, UP, true));
    run(100, null, true);
    assertEquals(1, run(DWELL_MS + 100, UP, true));
  }

  @Test
  public void leavingEarly_restartsTimer() {
    run(DWELL_MS - 200, UP, true);
    run(TICK_MS, null, true);
    assertEquals(0, run(DWELL_MS - 200, UP, true));
    assertEquals(1, run(400, UP, true));
  }

  @Test
  public void movingToOtherButton_restartsTimer() {
    run(DWELL_MS - 200, UP, true);
    assertEquals(0, run(DWELL_MS - 200, DOWN, true));
    assertEquals(1, run(400, DOWN, true));
  }

  @Test
  public void inactive_resetsTimerButStillReportsOnButton() {
    run(DWELL_MS - 200, UP, true);
    run(TICK_MS, UP, false);
    assertTrue(last.onButton);
    assertEquals(0.f, last.progress, 0.f);
    assertEquals(0, run(DWELL_MS - 200, UP, true));
    assertEquals(1, run(400, UP, true));
  }

  @Test
  public void offButton_reportsNothing() {
    run(TICK_MS, null, true);
    assertFalse(last.onButton);
    assertEquals(0.f, last.progress, 0.f);
    assertFalse(last.fire);
  }
}
