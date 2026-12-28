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

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class CursorMoverTest {
  @Test
  public void stepFromHead_movesByHeadChange() {

    CursorMover cursorMover =
        new CursorMover(ApplicationProvider.getApplicationContext());

    float[] foreheadF1 = {500.f, 500.f};
    assertEquals(cursorMover.stepFromHead(foreheadF1, 100)[0], 500.0f, 0.1);

    // Move a little bit.
    float[] foreheadF2 = {510.f, 510.f};
    assertEquals(cursorMover.stepFromHead(foreheadF2, 100)[0], 426.66666f, 0.000001);
  }

  @Test
  public void tripleBlink_completedSequenceSelects() {
    GestureSettings.saveStrength(
        ApplicationProvider.getApplicationContext(),
        GestureSettings.FaceAction.SELECT,
        60);
    CursorMover cursorMover =
        new CursorMover(ApplicationProvider.getApplicationContext());
    assertEquals(0.6f, cursorMover.tripleBlinkStrength(), 1e-6);

    // Eyes fully closed in one frame is not a triple blink.
    float[] faceScores = new float[52];
    faceScores[TripleBlinkDetector.EYE_BLINK_LEFT_INDEX] = 1.f;
    faceScores[TripleBlinkDetector.EYE_BLINK_RIGHT_INDEX] = 1.f;
    assertEquals(
        GestureSettings.FaceAction.NONE,
        cursorMover.readFaceAction(faceScores, false));
    assertEquals(
        GestureSettings.FaceAction.SELECT,
        cursorMover.readFaceAction(new float[52], true));
  }

  @Test
  public void mouthRight_centresOncePerHold() {
    CursorMover cursorMover =
        new CursorMover(ApplicationProvider.getApplicationContext());
    float[] tilted = new float[52];
    tilted[GestureSettings.FaceGesture.MOUTH_RIGHT.scoreIndex] = 0.5f;

    assertEquals(
        GestureSettings.FaceAction.CENTER_CURSOR,
        cursorMover.readFaceAction(tilted));
    // Still held: no second action.
    assertEquals(
        GestureSettings.FaceAction.NONE, cursorMover.readFaceAction(tilted));
    // Released, then tilted again: centres again.
    assertEquals(
        GestureSettings.FaceAction.NONE,
        cursorMover.readFaceAction(new float[52]));
    assertEquals(
        GestureSettings.FaceAction.CENTER_CURSOR,
        cursorMover.readFaceAction(tilted));
  }

  @Test
  public void otherFaceMovements_doNothing() {
    CursorMover cursorMover =
        new CursorMover(ApplicationProvider.getApplicationContext());
    float[] faceScores = new float[52];
    faceScores[25] = 1.f; // jaw open
    faceScores[39] = 1.f; // mouth left
    faceScores[5] = 1.f; // eyebrow
    assertEquals(
        GestureSettings.FaceAction.NONE,
        cursorMover.readFaceAction(faceScores));
  }

  @Test
  public void whileCentreGestureHeld_cursorStaysAtCentre() {
    CursorMover cursorMover =
        new CursorMover(ApplicationProvider.getApplicationContext());
    cursorMover.moveCursor(new float[] {100.f, 100.f}, 1, 1000, 2000);
    cursorMover.moveCursor(new float[] {101.f, 101.f}, 1, 1000, 2000);

    float[] tilted = new float[52];
    tilted[GestureSettings.FaceGesture.MOUTH_RIGHT.scoreIndex] = 0.5f;
    cursorMover.readFaceAction(tilted);
    cursorMover.moveCursor(new float[] {150.f, 150.f}, 1, 1000, 2000);
    assertEquals(500, cursorMover.getCursorPosition()[0]);
    assertEquals(1000, cursorMover.getCursorPosition()[1]);

    // Released: the head moves the cursor again.
    cursorMover.readFaceAction(new float[52]);
    cursorMover.moveCursor(new float[] {160.f, 150.f}, 1, 1000, 2000);
    assertTrue(cursorMover.getCursorPosition()[0] > 500);
  }
}
