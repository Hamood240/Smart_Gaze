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
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Plain JVM tests: the service ticks every 16 ms. */
public class DwellClickDetectorTest {
  private static final long TICK_MS = 16;
  private static final long DWELL_MS = 1000;
  private static final float RADIUS = 50;

  private final DwellClickDetector detector = new DwellClickDetector();
  private long now = 0;

  /** Runs ticks for {@code ms} at (x, y); returns how many taps fired. */
  private int run(long ms, float x, float y, boolean active, boolean paused) {
    int fired = 0;
    long end = now + ms;
    while (now < end) {
      now += TICK_MS;
      if (detector.update(x, y, now, DWELL_MS, RADIUS, active, paused).fire) {
        fired++;
      }
    }
    return fired;
  }

  private int run(long ms, float x, float y) {
    return run(ms, x, y, true, false);
  }

  @Test
  public void holdingStill_tapsOnce() {
    assertEquals(0, run(950, 100, 100));
    assertEquals(1, run(100, 100, 100));
    // Still holding: no second tap at the same spot.
    assertEquals(0, run(3000, 100, 100));
  }

  @Test
  public void smallJitter_insideRadius_stillTaps() {
    int fired = 0;
    for (int i = 0; i < 70; i++) {
      // Swings between (115,85) and (85,115): about 42 px apart, inside the 50 px radius.
      float jitter = (i % 2 == 0) ? 15 : -15;
      fired += run(TICK_MS, 100 + jitter, 100 - jitter);
    }
    assertEquals(1, fired);
  }

  @Test
  public void movingAway_restartsTimer_andAllowsNextTap() {
    run(1100, 100, 100);
    assertEquals(0, run(900, 300, 300));
    assertEquals(1, run(200, 300, 300));
  }

  @Test
  public void notActive_resetsTimer() {
    run(800, 100, 100);
    run(100, 100, 100, false, false); // e.g. face lost
    assertEquals(0, run(900, 100, 100));
    assertEquals(1, run(200, 100, 100));
  }

  @Test
  public void paused_holdsTimerWithoutResetting() {
    run(600, 100, 100);
    assertEquals(0, run(2000, 100, 100, true, true)); // a triple blink in progress
    assertEquals(0, run(300, 100, 100));
    assertEquals(1, run(200, 100, 100));
  }

  @Test
  public void externalClick_blocksSameSpotUntilCursorMoves() {
    run(500, 100, 100);
    detector.noteExternalClick(100, 100, now);
    assertEquals(0, run(3000, 100, 100));
    run(TICK_MS, 400, 400);
    assertEquals(1, run(1100, 400, 400));
  }

  @Test
  public void dwellOff_neverTaps() {
    int fired = 0;
    for (int i = 0; i < 300; i++) {
      now += TICK_MS;
      if (detector.update(100, 100, now, 0, RADIUS, true, false).fire) {
        fired++;
      }
    }
    assertEquals(0, fired);
  }

  @Test
  public void progress_risesTowardOne() {
    run(500, 100, 100);
    now += TICK_MS;
    float progress = detector.update(100, 100, now, DWELL_MS, RADIUS, true, false).progress;
    assertTrue(progress > 0.4f && progress < 0.6f);
  }
}
