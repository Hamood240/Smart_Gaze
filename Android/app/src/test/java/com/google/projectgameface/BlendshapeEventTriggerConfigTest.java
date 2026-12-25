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
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.google.projectgameface.BlendshapeEventTriggerConfig.Blendshape;
import com.google.projectgameface.BlendshapeEventTriggerConfig.BlendshapeAndThreshold;
import com.google.projectgameface.BlendshapeEventTriggerConfig.EventType;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class BlendshapeEventTriggerConfigTest {
  private SharedPreferences preferences;

  @Before
  public void setUp() {
    preferences =
        ApplicationProvider.getApplicationContext()
            .getSharedPreferences("GameFaceLocalConfig", Context.MODE_PRIVATE);
    preferences.edit().clear().commit();
  }

  private BlendshapeAndThreshold load(EventType eventType) {
    BlendshapeEventTriggerConfig config =
        new BlendshapeEventTriggerConfig(ApplicationProvider.getApplicationContext());
    return config.getAllConfig().get(eventType);
  }

  @Test
  public void fixedGestures_withDefaultStrengths() {
    BlendshapeAndThreshold touch = load(EventType.CURSOR_TOUCH);
    assertEquals(Blendshape.TRIPLE_BLINK, touch.shape());
    assertEquals(0.5f, touch.threshold(), 1e-6);

    BlendshapeAndThreshold reset = load(EventType.CURSOR_RESET);
    assertEquals(Blendshape.MOUTH_RIGHT, reset.shape());
    assertEquals(0.2f, reset.threshold(), 1e-6);
  }

  @Test
  public void savedStrength_forTheSameGesture_isUsed() {
    // How older versions saved "triple blink, strength 7" for Select.
    preferences.edit().putInt("CURSOR_TOUCH", 9).putInt("CURSOR_TOUCH_size", 70).commit();
    assertEquals(0.7f, load(EventType.CURSOR_TOUCH).threshold(), 1e-6);
  }

  @Test
  public void savedStrength_forAnotherOldGesture_isIgnored() {
    // Older versions could bind Select to "open mouth" (picker position 0) at strength 2.
    preferences.edit().putInt("CURSOR_TOUCH", 0).putInt("CURSOR_TOUCH_size", 20).commit();
    BlendshapeAndThreshold touch = load(EventType.CURSOR_TOUCH);
    assertEquals(Blendshape.TRIPLE_BLINK, touch.shape());
    assertEquals(0.5f, touch.threshold(), 1e-6);
  }

  @Test
  public void writeThreshold_isReadBack() {
    BlendshapeEventTriggerConfig.writeThreshold(
        ApplicationProvider.getApplicationContext(), EventType.CURSOR_RESET, 40);
    assertEquals(40, BlendshapeEventTriggerConfig.thresholdInUi(preferences, EventType.CURSOR_RESET));
    assertEquals(0.4f, load(EventType.CURSOR_RESET).threshold(), 1e-6);
  }

  @Test
  public void none_hasNoGesture() {
    assertNull(BlendshapeEventTriggerConfig.gestureFor(EventType.NONE));
    assertNull(load(EventType.NONE));
  }
}
