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

import org.junit.Before;
import org.junit.Test;

/** Plain JVM tests: frames are fed every 33 ms (about 30 fps). */
public class BlinkSequenceDetectorTest {
  private static final long FRAME_MS = 33;
  private static final float OPEN = 0.05f;
  private static final float CLOSED = 0.9f;

  private BlinkSequenceDetector detector;
  private long now;

  @Before
  public void setUp() {
    detector = new BlinkSequenceDetector(3, 40, 450, 600, 1800);
    detector.setCloseThreshold(0.5f);
    detector.setEnabled(true);
    now = 0;
  }

  /** Feeds frames with the given score for about {@code ms} milliseconds. */
  private void hold(float score, long ms) {
    long end = now + ms;
    while (now < end) {
      now += FRAME_MS;
      detector.onFrame(score, now);
    }
  }

  /** A quick blink: eyes shut ~130 ms, then open for {@code openMs}. */
  private void quickBlink(long openMs) {
    hold(CLOSED, 130);
    hold(OPEN, openMs);
  }

  @Test
  public void threeQuickBlinks_completeOnce() {
    hold(OPEN, 200);
    quickBlink(150);
    assertEquals(1, detector.getBlinkCount());
    quickBlink(150);
    assertEquals(2, detector.getBlinkCount());
    assertEquals(-1, detector.pollCompletedSequence());
    quickBlink(150);

    long completed = detector.pollCompletedSequence();
    assertTrue(completed > 0);
    assertEquals(-1, detector.pollCompletedSequence()); // reported only once
    assertFalse(detector.isSequenceInProgress());
  }

  @Test
  public void sequenceId_staysTheSameForAllThreeBlinks() {
    hold(OPEN, 200);
    hold(CLOSED, 66);
    long id = detector.getCurrentSequenceId();
    assertTrue(detector.isSequenceInProgress());
    hold(CLOSED, 66);
    hold(OPEN, 150);
    quickBlink(150);
    quickBlink(150);
    assertEquals(id, detector.pollCompletedSequence());
  }

  @Test
  public void twoBlinksThenPause_doNotComplete_andNextBlinkStartsNewSequence() {
    hold(OPEN, 200);
    quickBlink(150);
    quickBlink(150);
    long first = detector.getCurrentSequenceId();
    hold(OPEN, 1000);
    assertFalse(detector.isSequenceInProgress());

    quickBlink(150);
    assertEquals(-1, detector.pollCompletedSequence());
    assertEquals(first + 1, detector.getCurrentSequenceId());
    assertEquals(1, detector.getBlinkCount());
  }

  @Test
  public void longBlink_breaksSequence() {
    hold(OPEN, 200);
    quickBlink(150);
    hold(CLOSED, 700);
    hold(OPEN, 150);
    quickBlink(150);
    assertEquals(-1, detector.pollCompletedSequence());
    assertEquals(1, detector.getBlinkCount());
  }

  @Test
  public void eyesHeldShutPastWindow_doNotCountWhenReopened() {
    hold(OPEN, 200);
    hold(CLOSED, 2500);
    hold(OPEN, 150);
    assertEquals(0, detector.getBlinkCount());
    assertFalse(detector.isSequenceInProgress());
  }

  @Test
  public void hysteresis_ignoresScoreHoveringJustBelowThreshold() {
    hold(OPEN, 200);
    hold(CLOSED, 130);
    // Drops below the closing threshold but not below the reopening one: still closed.
    hold(0.45f, 100);
    assertEquals(0, detector.getBlinkCount());
    hold(OPEN, 100);
    assertEquals(1, detector.getBlinkCount());
  }

  @Test
  public void faceLost_dropsSequence() {
    hold(OPEN, 200);
    quickBlink(150);
    quickBlink(150);
    detector.onFaceLost();
    quickBlink(150);
    assertEquals(-1, detector.pollCompletedSequence());
  }

  @Test
  public void disabled_detectsNothing() {
    detector.setEnabled(false);
    hold(OPEN, 200);
    quickBlink(150);
    quickBlink(150);
    quickBlink(150);
    assertEquals(-1, detector.pollCompletedSequence());
    assertFalse(detector.isSequenceInProgress());
  }

  @Test
  public void wink_isNotABlink() {
    float[] blendshapes = new float[52];
    blendshapes[BlinkSequenceDetector.EYE_BLINK_LEFT_INDEX] = 0.9f;
    blendshapes[BlinkSequenceDetector.EYE_BLINK_RIGHT_INDEX] = 0.1f;
    assertEquals(0.1f, BlinkSequenceDetector.blinkScore(blendshapes), 1e-6);
  }
}
