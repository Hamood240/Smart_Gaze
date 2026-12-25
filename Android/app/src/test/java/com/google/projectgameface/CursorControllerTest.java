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

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class CursorControllerTest {
  @Test
  public void getCursorTranslateXY_buildSuccess_returnCursorMoveOffset() {

    CursorController cursorController =
        new CursorController(ApplicationProvider.getApplicationContext());

    float[] foreheadF1 = {500.f, 500.f};
    assertEquals(cursorController.getCursorTranslateXY(foreheadF1, 100)[0], 500.0f, 0.1);

    // Move a little bit.
    float[] foreheadF2 = {510.f, 510.f};
    assertEquals(cursorController.getCursorTranslateXY(foreheadF2, 100)[0], 426.66666f, 0.000001);
  }

  @Test
  public void tripleBlink_completedSequenceSelects() {
    BlendshapeEventTriggerConfig.writeThreshold(
        ApplicationProvider.getApplicationContext(),
        BlendshapeEventTriggerConfig.EventType.CURSOR_TOUCH,
        60);
    CursorController cursorController =
        new CursorController(ApplicationProvider.getApplicationContext());
    assertEquals(0.6f, cursorController.getTripleBlinkThreshold(), 1e-6);

    // Eyes fully closed in one frame is not a triple blink.
    float[] blendshapes = new float[52];
    blendshapes[BlinkSequenceDetector.EYE_BLINK_LEFT_INDEX] = 1.f;
    blendshapes[BlinkSequenceDetector.EYE_BLINK_RIGHT_INDEX] = 1.f;
    assertEquals(
        BlendshapeEventTriggerConfig.EventType.NONE,
        cursorController.createCursorEvent(blendshapes, false));
    assertEquals(
        BlendshapeEventTriggerConfig.EventType.CURSOR_TOUCH,
        cursorController.createCursorEvent(new float[52], true));
  }

  @Test
  public void mouthRight_centresOncePerHold() {
    CursorController cursorController =
        new CursorController(ApplicationProvider.getApplicationContext());
    float[] tilted = new float[52];
    tilted[BlendshapeEventTriggerConfig.Blendshape.MOUTH_RIGHT.value] = 0.5f;

    assertEquals(
        BlendshapeEventTriggerConfig.EventType.CURSOR_RESET,
        cursorController.createCursorEvent(tilted));
    // Still held: no second action.
    assertEquals(
        BlendshapeEventTriggerConfig.EventType.NONE, cursorController.createCursorEvent(tilted));
    // Released, then tilted again: centres again.
    assertEquals(
        BlendshapeEventTriggerConfig.EventType.NONE,
        cursorController.createCursorEvent(new float[52]));
    assertEquals(
        BlendshapeEventTriggerConfig.EventType.CURSOR_RESET,
        cursorController.createCursorEvent(tilted));
  }

  @Test
  public void otherFaceMovements_doNothing() {
    CursorController cursorController =
        new CursorController(ApplicationProvider.getApplicationContext());
    float[] blendshapes = new float[52];
    blendshapes[25] = 1.f; // jaw open
    blendshapes[39] = 1.f; // mouth left
    blendshapes[5] = 1.f; // eyebrow
    assertEquals(
        BlendshapeEventTriggerConfig.EventType.NONE,
        cursorController.createCursorEvent(blendshapes));
  }

  @Test
  public void whileCentreGestureHeld_cursorStaysAtCentre() {
    CursorController cursorController =
        new CursorController(ApplicationProvider.getApplicationContext());
    cursorController.updateInternalCursorPosition(new float[] {100.f, 100.f}, 1, 1000, 2000);
    cursorController.updateInternalCursorPosition(new float[] {101.f, 101.f}, 1, 1000, 2000);

    float[] tilted = new float[52];
    tilted[BlendshapeEventTriggerConfig.Blendshape.MOUTH_RIGHT.value] = 0.5f;
    cursorController.createCursorEvent(tilted);
    cursorController.updateInternalCursorPosition(new float[] {150.f, 150.f}, 1, 1000, 2000);
    assertEquals(500, cursorController.getCursorPositionXY()[0]);
    assertEquals(1000, cursorController.getCursorPositionXY()[1]);

    // Released: the head moves the cursor again.
    cursorController.createCursorEvent(new float[52]);
    cursorController.updateInternalCursorPosition(new float[] {160.f, 150.f}, 1, 1000, 2000);
    assertTrue(cursorController.getCursorPositionXY()[0] > 500);
  }
}
