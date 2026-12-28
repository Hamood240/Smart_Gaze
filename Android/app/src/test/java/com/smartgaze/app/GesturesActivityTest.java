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

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.smartgaze.app.GestureSettings.FaceAction;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;

@RunWith(AndroidJUnit4.class)
public class GesturesActivityTest {
    private SharedPreferences preferences;

    @Before
    public void setUp() {
        preferences = ApplicationProvider.getApplicationContext()
            .getSharedPreferences("SmartGazeSettings", Context.MODE_PRIVATE);
        preferences.edit().clear().commit();
    }

    private GesturesActivity open() {
        return Robolectric.buildActivity(GesturesActivity.class).create().start().resume().get();
    }

    @Test
    public void tapSelect_opensStrengthPageForSelect() {
        GesturesActivity activity = open();
        activity.findViewById(R.id.tapLayout).performClick();
        Intent actual = Shadows.shadowOf((Application) ApplicationProvider.getApplicationContext())
            .getNextStartedActivity();
        assertEquals(GestureStrengthActivity.class.getName(), actual.getComponent().getClassName());
        assertEquals(FaceAction.SELECT, actual.getSerializableExtra("action"));
    }

    @Test
    public void tapCenter_opensStrengthPageForCenter() {
        GesturesActivity activity = open();
        activity.findViewById(R.id.resetLayout).performClick();
        Intent actual = Shadows.shadowOf((Application) ApplicationProvider.getApplicationContext())
            .getNextStartedActivity();
        assertEquals(FaceAction.CENTER_CURSOR, actual.getSerializableExtra("action"));
    }

    @Test
    public void rows_showGestureAndStrength() {
        GestureSettings.saveStrength(
            ApplicationProvider.getApplicationContext(), FaceAction.CENTER_CURSOR, 30);
        GesturesActivity activity = open();
        assertEquals("Adjust", activity.getDescriptionTextViewValue());
        assertEquals("Triple blink · strength 5",
            ((TextView) activity.findViewById(R.id.tapBinding)).getText().toString());
        assertEquals("Mouth right · strength 3",
            ((TextView) activity.findViewById(R.id.resetBinding)).getText().toString());
    }
}
