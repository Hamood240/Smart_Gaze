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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/*
 * [Urdu]
 * Phone aur chehre ka faasla (distance) naapta hai aur batata hai ke theek hai ya nahi.
 * Aankh ki putli (iris) har bade insaan mein taqreeban 11.7 mm chauri hoti hai; camera ki
 * tasveer mein woh kitne pixel ki hai, aur camera ka lens kitna hai, in dono se faasla cm mein
 * nikalta hai. 30–45 cm = theek (hara). Kam ya zyada = laal, saath mein batata hai ke phone
 * peeche karo ya qareeb lao. Kinare par baar baar rang na badle, is liye 2 cm ka gap rakha hai.
 * Aadhe second ka median leta hai taa ke number na kaanpe. Saada Java, is liye test ho sakta hai.
 */
/**
 * Face-to-phone distance and whether it is in the good range (30–45 cm). The distance comes
 * from the iris, which is about 11.7 mm across in nearly every adult, and the front camera's
 * lens: {@code distance = focal length × iris size / iris size on the sensor}. Readings are
 * the median of the last half second; a 2 cm margin at each edge keeps the alert from
 * flickering. Thread-safe (fed on the face tracker thread, read on the main thread). Pure Java.
 */
final class DistanceAlert {
  enum Level {
    NO_FACE,
    TOO_CLOSE,
    GOOD,
    TOO_FAR
  }

  static final float GOOD_MIN_CM = 30f;
  static final float GOOD_MAX_CM = 45f;
  /** Leave GOOD only past 28 / 47 cm, come back only inside 30–45 cm. */
  static final float MARGIN_CM = 2f;
  static final float IRIS_MM = 11.7f;
  static final long WINDOW_MS = 600;
  static final long FACE_LOST_MS = 700;
  private static final int MIN_SAMPLES = 3;

  /** MediaPipe face mesh iris landmarks: left eye ring 469–472, right eye ring 474–477. */
  static final int LEFT_IRIS_FIRST = 469;
  static final int RIGHT_IRIS_FIRST = 474;
  static final int LANDMARKS_WITH_IRIS = 478;

  private final ArrayDeque<long[]> samples = new ArrayDeque<>(); // {timeMs, cm × 100}
  private Level level = Level.NO_FACE;
  private float cm = Float.NaN;
  private long lastFaceMs = Long.MIN_VALUE / 2;

  // Putli ki chaurai (pixel) se faasla cm mein.
  /**
   * Distance in cm from the iris width on the image.
   *
   * @param irisPx iris diameter in image pixels
   * @param imageWidthPx image width in pixels
   * @param focalMm lens focal length
   * @param sensorWidthMm sensor size along the image's width
   */
  static float distanceCm(float irisPx, float imageWidthPx, float focalMm, float sensorWidthMm) {
    if (irisPx <= 0 || imageWidthPx <= 0 || focalMm <= 0 || sensorWidthMm <= 0) {
      return Float.NaN;
    }
    float irisOnSensorMm = irisPx * sensorWidthMm / imageWidthPx;
    return focalMm * IRIS_MM / irisOnSensorMm / 10f;
  }

  // Dono aankhon ki putli ki chaurai (pixel), sar ghoomne par bhi theek rahe.
  /**
   * Iris diameter in image pixels from normalised landmark coordinates: per eye the larger of
   * its width and height (a turned head narrows only one of them), averaged over both eyes.
   * Each ring is 4 points: right, top, left, bottom.
   */
  static float irisDiameterPx(float[] xs, float[] ys, int width, int height) {
    if (xs == null || ys == null || xs.length < LANDMARKS_WITH_IRIS || ys.length < LANDMARKS_WITH_IRIS) {
      return Float.NaN;
    }
    float left = ringDiameter(xs, ys, LEFT_IRIS_FIRST, width, height);
    float right = ringDiameter(xs, ys, RIGHT_IRIS_FIRST, width, height);
    return (left + right) / 2f;
  }

  private static float ringDiameter(float[] xs, float[] ys, int first, int width, int height) {
    float across = dist(xs[first], ys[first], xs[first + 2], ys[first + 2], width, height);
    float down = dist(xs[first + 1], ys[first + 1], xs[first + 3], ys[first + 3], width, height);
    return Math.max(across, down);
  }

  private static float dist(float x1, float y1, float x2, float y2, int width, int height) {
    float dx = (x2 - x1) * width;
    float dy = (y2 - y1) * height;
    return (float) Math.sqrt(dx * dx + dy * dy);
  }

  // Naya faasla aaya: aadhe second ka median lo aur level tay karo.
  /** A new distance reading at {@code nowMs}. */
  synchronized void onDistance(float distanceCm, long nowMs) {
    if (Float.isNaN(distanceCm) || distanceCm <= 0 || distanceCm > 300) {
      return;
    }
    lastFaceMs = nowMs;
    samples.addLast(new long[] {nowMs, Math.round(distanceCm * 100)});
    while (!samples.isEmpty() && nowMs - samples.peekFirst()[0] > WINDOW_MS) {
      samples.removeFirst();
    }
    if (samples.size() < MIN_SAMPLES && level != Level.NO_FACE) {
      return;
    }
    List<Long> values = new ArrayList<>();
    for (long[] s : samples) {
      values.add(s[1]);
    }
    Collections.sort(values);
    cm = values.get(values.size() / 2) / 100f;
    level = next(level, cm);
  }

  /** No face in this frame. After a moment the alert says so. */
  synchronized void onNoFace(long nowMs) {
    if (nowMs - lastFaceMs > FACE_LOST_MS) {
      samples.clear();
      level = Level.NO_FACE;
      cm = Float.NaN;
    }
  }

  synchronized Level level() {
    return level;
  }

  /** The smoothed distance, or NaN without a face. */
  synchronized float cm() {
    return cm;
  }

  /** The level for {@code cm}, coming from {@code from} (the margin only applies when leaving GOOD). */
  static Level next(Level from, float cm) {
    if (from == Level.GOOD) {
      if (cm < GOOD_MIN_CM - MARGIN_CM) {
        return Level.TOO_CLOSE;
      }
      if (cm > GOOD_MAX_CM + MARGIN_CM) {
        return Level.TOO_FAR;
      }
      return Level.GOOD;
    }
    if (cm < GOOD_MIN_CM) {
      return Level.TOO_CLOSE;
    }
    if (cm > GOOD_MAX_CM) {
      return Level.TOO_FAR;
    }
    return Level.GOOD;
  }
}
