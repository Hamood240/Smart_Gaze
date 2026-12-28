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
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.SeekBar;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.smartgaze.app.GestureSettings.FaceAction;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;

@RunWith(AndroidJUnit4.class)
public class GestureStrengthActivityTest {
  private SharedPreferences preferences;

  @Before
  public void setUp() {
    preferences =
        ApplicationProvider.getApplicationContext()
            .getSharedPreferences("SmartGazeSettings", Context.MODE_PRIVATE);
    preferences.edit().clear().commit();
  }

  private GestureStrengthActivity open(FaceAction action) {
    Intent intent =
        new Intent(ApplicationProvider.getApplicationContext(), GestureStrengthActivity.class);
    intent.putExtra("action", action);
    return Robolectric.buildActivity(GestureStrengthActivity.class, intent).create().get();
  }

  private static int strength(GestureStrengthActivity activity) {
    return ((SeekBar) activity.findViewById(R.id.gestureSizeSeekBar)).getProgress();
  }

  @Test
  public void opensAtDefaultStrength() {
    assertEquals(2, strength(open(FaceAction.CENTER_CURSOR)));
    assertEquals(5, strength(open(FaceAction.SELECT)));
  }

  @Test
  public void biggerAndSmaller_changeStrengthByOne() {
    GestureStrengthActivity activity = open(FaceAction.CENTER_CURSOR);
    activity.findViewById(R.id.Bigger).performClick();
    assertEquals(3, strength(activity));
    activity.findViewById(R.id.Smaller).performClick();
    activity.findViewById(R.id.Smaller).performClick();
    assertEquals(1, strength(activity));
  }

  @Test
  public void done_savesStrength() {
    GestureStrengthActivity activity = open(FaceAction.CENTER_CURSOR);
    activity.findViewById(R.id.Bigger).performClick();
    activity.findViewById(R.id.doneBtn).performClick();
    assertEquals(30, GestureSettings.savedStrength(preferences, FaceAction.CENTER_CURSOR));
  }

  @Test
  public void withoutAction_closesItself() {
    GestureStrengthActivity activity =
        Robolectric.buildActivity(GestureStrengthActivity.class).create().get();
    assertTrue(activity.isFinishing());
  }
}
