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
import static org.junit.Assert.assertNull;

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
  public void tripleBlink_savedAtUiIndex9_loadsAsTripleBlink() {
    assertEquals(
        9,
        BlendshapeEventTriggerConfig.BLENDSHAPE_FROM_ORDER_IN_UI.indexOf(
            BlendshapeEventTriggerConfig.Blendshape.TRIPLE_BLINK));
    assertEquals(
        BlendshapeEventTriggerConfig.Blendshape.TRIPLE_BLINK,
        BlendshapeEventTriggerConfig.BlendshapeAndThreshold.createFromIndexInUi(9, 0.5f).shape());
    // One past the end is rejected instead of crashing.
    assertNull(BlendshapeEventTriggerConfig.BlendshapeAndThreshold.createFromIndexInUi(10, 0.5f));
  }

  @Test
  public void tripleBlinkBoundToTouch_firesOnlyWhenSequenceCompletes() {
    BlendshapeEventTriggerConfig.writeBindingConfig(
        ApplicationProvider.getApplicationContext(),
        BlendshapeEventTriggerConfig.Blendshape.TRIPLE_BLINK,
        BlendshapeEventTriggerConfig.EventType.CURSOR_TOUCH,
        60);
    CursorController cursorController =
        new CursorController(ApplicationProvider.getApplicationContext());

    assertEquals(
        BlendshapeEventTriggerConfig.EventType.CURSOR_TOUCH, cursorController.getTripleBlinkEvent());
    assertEquals(0.6f, cursorController.getTripleBlinkThreshold(), 1e-6);

    // Eyes fully closed in one frame is not a triple blink, and must not crash on index -2.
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
  public void tripleBlinkNotBound_completedSequenceDoesNothing() {
    CursorController cursorController =
        new CursorController(ApplicationProvider.getApplicationContext());
    assertEquals(
        BlendshapeEventTriggerConfig.EventType.NONE, cursorController.getTripleBlinkEvent());
    assertEquals(
        BlendshapeEventTriggerConfig.EventType.NONE,
        cursorController.createCursorEvent(new float[52], true));
  }
}
