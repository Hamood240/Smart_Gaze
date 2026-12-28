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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.smartgaze.app.GestureSettings.FaceGesture;
import com.smartgaze.app.GestureSettings.GestureStrength;
import com.smartgaze.app.GestureSettings.FaceAction;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class GestureSettingsTest {
  private SharedPreferences preferences;

  @Before
  public void setUp() {
    preferences =
        ApplicationProvider.getApplicationContext()
            .getSharedPreferences("SmartGazeSettings", Context.MODE_PRIVATE);
    preferences.edit().clear().commit();
  }

  private GestureStrength load(FaceAction action) {
    GestureSettings config =
        new GestureSettings(ApplicationProvider.getApplicationContext());
    return config.all().get(action);
  }

  @Test
  public void fixedGestures_withDefaultStrengths() {
    GestureStrength touch = load(FaceAction.SELECT);
    assertEquals(FaceGesture.TRIPLE_BLINK, touch.gesture());
    assertEquals(0.5f, touch.level(), 1e-6);

    GestureStrength reset = load(FaceAction.CENTER_CURSOR);
    assertEquals(FaceGesture.MOUTH_RIGHT, reset.gesture());
    assertEquals(0.2f, reset.level(), 1e-6);
  }

  @Test
  public void savedStrength_isUsed() {
    // Select (triple blink) ki strength 7 save ho to 0.7 parhi jaye.
    preferences.edit().putInt("SELECT_strength", 70).commit();
    assertEquals(0.7f, load(FaceAction.SELECT).level(), 1e-6);
  }

  @Test
  public void saveStrength_isReadBack() {
    GestureSettings.saveStrength(
        ApplicationProvider.getApplicationContext(), FaceAction.CENTER_CURSOR, 40);
    assertEquals(40, GestureSettings.savedStrength(preferences, FaceAction.CENTER_CURSOR));
    assertEquals(0.4f, load(FaceAction.CENTER_CURSOR).level(), 1e-6);
  }

  @Test
  public void none_hasNoGesture() {
    assertNull(GestureSettings.gestureOf(FaceAction.NONE));
    assertNull(load(FaceAction.NONE));
  }
}
