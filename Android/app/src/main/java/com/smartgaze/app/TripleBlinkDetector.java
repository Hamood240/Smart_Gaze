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

import java.util.concurrent.atomic.AtomicLong;

/*
 * [Urdu]
 * Teen dafa jaldi palak jhapkane (triple blink) ko pehchanta hai.
 * Har blink ka chhota hona zaroori hai, aur teeno blinks ek chhote waqt ke andar hon.
 * Is tarah normal palak jhapkana galti se tap nahi banta.
 */
/**
 * Recognises a "triple blink": several quick blinks in a row. One or two blinks happen
 * naturally all the time, so only the full count, each blink short, each gap short and all
 * inside one time window, counts.
 *
 * <p>Threading: {@link #onFaceFrame} and {@link #onFaceLost} are called on the MediaPipe result
 * thread, once per camera frame. The service's tick (main thread) reads results through
 * {@link #takeCompletedTripleBlink()} and the volatile getters.
 */
public class TripleBlinkDetector {

  /** MediaPipe blendshape indices of the two eye-blink scores. */
  public static final int EYE_BLINK_LEFT_INDEX = 9;
  public static final int EYE_BLINK_RIGHT_INDEX = 10;

  public static final int DEFAULT_REQUIRED_BLINKS = 3;
  public static final long DEFAULT_MIN_BLINK_MS = 40;
  public static final long DEFAULT_MAX_BLINK_MS = 450;
  public static final long DEFAULT_MAX_GAP_MS = 600;
  public static final long DEFAULT_WINDOW_MS = 1800;
  public static final float DEFAULT_CLOSE_THRESHOLD = 0.5f;

  /** The eyes count as open again this far below the closing threshold. */
  private static final float REOPEN_HYSTERESIS = 0.15f;

  private static final float MIN_REOPEN_THRESHOLD = 0.05f;

  private final int requiredBlinks;
  private final long minBlinkMs;
  private final long maxBlinkMs;
  private final long maxGapMs;
  private final long windowMs;

  private volatile float closeThreshold = DEFAULT_CLOSE_THRESHOLD;
  private volatile boolean enabled = false;

  // --- MediaPipe-thread state ---
  private boolean eyesClosed = false;
  private long closedSinceMs = 0;
  /** The current closure started after the sequence was dropped; it must not be counted. */
  private boolean ignoreCurrentClosure = false;
  private long sequenceStartMs = 0;
  private long lastBlinkEndMs = 0;

  // --- Shared with the main thread ---
  private volatile int blinkCount = 0;
  private volatile long currentSequenceId = 0;
  private volatile boolean sequenceInProgress = false;
  private final AtomicLong completedSequenceId = new AtomicLong(-1);

  public TripleBlinkDetector() {
    this(
        DEFAULT_REQUIRED_BLINKS,
        DEFAULT_MIN_BLINK_MS,
        DEFAULT_MAX_BLINK_MS,
        DEFAULT_MAX_GAP_MS,
        DEFAULT_WINDOW_MS);
  }

  public TripleBlinkDetector(
      int requiredBlinks, long minBlinkMs, long maxBlinkMs, long maxGapMs, long windowMs) {
    this.requiredBlinks = requiredBlinks;
    this.minBlinkMs = minBlinkMs;
    this.maxBlinkMs = maxBlinkMs;
    this.maxGapMs = maxGapMs;
    this.windowMs = windowMs;
  }

  // Dono aankhon mein se kam band wali aankh ka score (dono band hon tab hi blink).
  /** The blink score used for the triple blink: both eyes must close (a wink does not count). */
  public static float eyesClosedScore(float[] faceScores) {
    if (faceScores == null || faceScores.length <= EYE_BLINK_RIGHT_INDEX) {
      return 0.f;
    }
    return Math.min(faceScores[EYE_BLINK_LEFT_INDEX], faceScores[EYE_BLINK_RIGHT_INDEX]);
  }

  // Aankh kitni band ho to "band" maani jaye (strength setting).
  /** Eye-blink score (0..1) above which the eyes count as closed. */
  public void setEyesClosedLevel(float threshold) {
    closeThreshold = threshold;
  }

  /** Only detects while enabled (i.e. while a triple blink is bound to an action). */
  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  /** Quick blinks counted so far in the current sequence. */
  public int getBlinkCount() {
    return blinkCount;
  }

  /** Changes each time a new sequence starts (the eyes first close). */
  public long currentBlinkId() {
    return currentSequenceId;
  }

  public boolean isBlinking() {
    return sequenceInProgress;
  }

  // Agar triple blink poora hua to true deta hai (aik hi dafa).
  /**
   * Returns the id of a sequence that completed since the last call, or -1. Each completed
   * sequence is returned exactly once.
   */
  public long takeCompletedTripleBlink() {
    return completedSequenceId.getAndSet(-1);
  }

  // Chehra kho jaye to adhoora blink sequence khatam.
  /** The face disappeared: drop everything in progress. */
  public void onFaceLost() {
    resetSequence();
    eyesClosed = false;
    ignoreCurrentClosure = false;
  }

  // Har frame par aankhon ka score dekh kar blink ginta hai.
  /**
   * Feeds one camera frame.
   *
   * @param score Blink score of this frame, see {@link #eyesClosedScore}.
   * @param timeMs Capture time of this frame.
   */
  public void onFaceFrame(float score, long timeMs) {
    if (!enabled) {
      onFaceLost();
      return;
    }
    float close = closeThreshold;
    float reopen = Math.max(close - REOPEN_HYSTERESIS, MIN_REOPEN_THRESHOLD);

    if (!eyesClosed) {
      if (score >= close) {
        eyesClosed = true;
        closedSinceMs = timeMs;
        onClosureStart(timeMs);
      }
    } else if (score <= reopen) {
      eyesClosed = false;
      onClosureEnd(timeMs - closedSinceMs, timeMs);
    }
    checkTimeouts(timeMs);
  }

  private void onClosureStart(long timeMs) {
    ignoreCurrentClosure = false;
    if (blinkCount > 0 && timeMs - lastBlinkEndMs > maxGapMs) {
      // Too long since the previous blink: that sequence is over, this one starts fresh.
      resetSequence();
    }
    if (!sequenceInProgress) {
      sequenceInProgress = true;
      sequenceStartMs = timeMs;
      currentSequenceId++;
    }
  }

  private void onClosureEnd(long closedDurationMs, long timeMs) {
    if (ignoreCurrentClosure) {
      ignoreCurrentClosure = false;
      return;
    }
    if (closedDurationMs < minBlinkMs || closedDurationMs > maxBlinkMs) {
      resetSequence();
      return;
    }
    blinkCount++;
    lastBlinkEndMs = timeMs;
    if (blinkCount < requiredBlinks) {
      return;
    }
    boolean inWindow = timeMs - sequenceStartMs <= windowMs;
    long id = currentSequenceId;
    resetSequence();
    if (inWindow) {
      completedSequenceId.set(id);
    }
  }

  // Bohat der ho jaye to adhoora sequence reset karta hai.
  private void checkTimeouts(long timeMs) {
    if (!sequenceInProgress) {
      return;
    }
    boolean gapTooLong = blinkCount > 0 && !eyesClosed && timeMs - lastBlinkEndMs > maxGapMs;
    boolean windowOver = timeMs - sequenceStartMs > windowMs;
    if (gapTooLong || windowOver) {
      resetSequence();
      // Eyes still shut when the window ran out: that closure is not a quick blink.
      ignoreCurrentClosure = eyesClosed;
    }
  }

  // Ginti zero se dobara.
  private void resetSequence() {
    blinkCount = 0;
    sequenceInProgress = false;
    sequenceStartMs = 0;
    lastBlinkEndMs = 0;
  }
}
