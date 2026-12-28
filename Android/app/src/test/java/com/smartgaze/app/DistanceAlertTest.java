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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.smartgaze.app.DistanceAlert.Level;
import org.junit.Test;

/** Face-to-phone distance and the green / red alert. */
public class DistanceAlertTest {
  // The Infinix front camera: 3.26 mm lens, 3.494 mm sensor side along a portrait image.
  private static final float FOCAL = 3.26f;
  private static final float SENSOR = 3.494f;
  private static final int WIDTH = 160;

  /** Iris size in pixels that a face at {@code cm} gives on this camera. */
  private static float irisPxAt(float cm) {
    return FOCAL * DistanceAlert.IRIS_MM / (cm * 10f) * WIDTH / SENSOR;
  }

  @Test
  public void distanceFromIrisSize() {
    assertEquals(40f, DistanceAlert.distanceCm(irisPxAt(40f), WIDTH, FOCAL, SENSOR), 0.01f);
    assertEquals(25f, DistanceAlert.distanceCm(irisPxAt(25f), WIDTH, FOCAL, SENSOR), 0.01f);
    assertTrue(Float.isNaN(DistanceAlert.distanceCm(0, WIDTH, FOCAL, SENSOR)));
  }

  @Test
  public void irisDiameterUsesTheWiderSideOfEachEye() {
    float[] xs = new float[478];
    float[] ys = new float[478];
    // Left ring 469–472: 0.04 wide, 0.02 tall (head turned); right ring 474–477: 0.03 × 0.03.
    setRing(xs, ys, 469, 0.30f, 0.40f, 0.04f, 0.02f);
    setRing(xs, ys, 474, 0.60f, 0.40f, 0.03f, 0.03f);
    // Left: max(0.04 × 100, 0.02 × 200) = 4; right: max(3, 6) = 6 → average 5.
    assertEquals(5f, DistanceAlert.irisDiameterPx(xs, ys, 100, 200), 0.001f);
    assertTrue(Float.isNaN(DistanceAlert.irisDiameterPx(new float[468], new float[468], 100, 200)));
  }

  private static void setRing(float[] xs, float[] ys, int first, float cx, float cy, float w, float h) {
    xs[first] = cx + w / 2; ys[first] = cy; // right
    xs[first + 1] = cx; ys[first + 1] = cy - h / 2; // top
    xs[first + 2] = cx - w / 2; ys[first + 2] = cy; // left
    xs[first + 3] = cx; ys[first + 3] = cy + h / 2; // bottom
  }

  @Test
  public void levelsWithMarginWhenLeavingGood() {
    assertEquals(Level.TOO_CLOSE, DistanceAlert.next(Level.NO_FACE, 29f));
    assertEquals(Level.GOOD, DistanceAlert.next(Level.NO_FACE, 30f));
    assertEquals(Level.GOOD, DistanceAlert.next(Level.NO_FACE, 45f));
    assertEquals(Level.TOO_FAR, DistanceAlert.next(Level.NO_FACE, 46f));
    // Once good, it stays good until past 28 / 47 cm.
    assertEquals(Level.GOOD, DistanceAlert.next(Level.GOOD, 28.5f));
    assertEquals(Level.GOOD, DistanceAlert.next(Level.GOOD, 46.5f));
    assertEquals(Level.TOO_CLOSE, DistanceAlert.next(Level.GOOD, 27.5f));
    assertEquals(Level.TOO_FAR, DistanceAlert.next(Level.GOOD, 47.5f));
    // And comes back only inside 30–45 cm.
    assertEquals(Level.TOO_CLOSE, DistanceAlert.next(Level.TOO_CLOSE, 29.5f));
    assertEquals(Level.GOOD, DistanceAlert.next(Level.TOO_CLOSE, 30.5f));
  }

  @Test
  public void medianIgnoresOneBadReading() {
    DistanceAlert alert = new DistanceAlert();
    long t = 1000;
    for (int i = 0; i < 6; i++) {
      alert.onDistance(38f, t += 33);
    }
    alert.onDistance(90f, t += 33); // one glitch
    assertEquals(Level.GOOD, alert.level());
    assertEquals(38f, alert.cm(), 0.01f);
  }

  @Test
  public void movingAwayTurnsRed_andLosingTheFaceSaysSo() {
    DistanceAlert alert = new DistanceAlert();
    long t = 1000;
    for (int i = 0; i < 10; i++) {
      alert.onDistance(40f, t += 33);
    }
    for (int i = 0; i < 30; i++) {
      alert.onDistance(55f, t += 33);
    }
    assertEquals(Level.TOO_FAR, alert.level());
    alert.onNoFace(t + 100); // a short miss changes nothing
    assertEquals(Level.TOO_FAR, alert.level());
    alert.onNoFace(t + 800);
    assertEquals(Level.NO_FACE, alert.level());
    assertTrue(Float.isNaN(alert.cm()));
  }
}
