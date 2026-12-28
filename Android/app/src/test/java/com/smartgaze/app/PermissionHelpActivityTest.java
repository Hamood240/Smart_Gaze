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

import android.app.Activity;
import android.app.Application;
import android.content.Intent;

import static org.junit.Assert.assertEquals;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.smartgaze.app.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;

@RunWith(AndroidJUnit4.class)
public class PermissionHelpActivityTest {
    private final Activity grantPermissionActivity = Robolectric.buildActivity(PermissionHelpActivity.class).create().get();

    @Test
    public void intent_toMainActivity() {
        grantPermissionActivity.findViewById(R.id.setting).performClick();
        Intent mainActivity = new Intent(grantPermissionActivity, MainActivity.class);
        Intent actual = Shadows.shadowOf((Application) ApplicationProvider.getApplicationContext()).getNextStartedActivity();

        assertEquals(actual.getComponent(), mainActivity.getComponent());
    }

    @Test
    public void intent_toExitApp() {
        grantPermissionActivity.findViewById(R.id.exit).performClick();

        assertEquals(grantPermissionActivity.isFinishing(), true);
    }

    @Test
    public void getIntentValue_getCameraPermissionIndex_returnCameraPermissionMessage() {
        Intent mockIntent = new Intent(ApplicationProvider.getApplicationContext(), PermissionHelpActivity.class);
        mockIntent.putExtra("permission", "grantCamera");

        PermissionHelpActivity grantPermissionActivityResume = Robolectric.buildActivity(PermissionHelpActivity.class, mockIntent).create().start().resume().get();
        String description = grantPermissionActivityResume.getDescriptionTextViewValue();
        String actual = "Smart Gaze needs the front camera to follow your head and face. Allow camera access in your phone's app settings.";

        assertEquals(actual, description);
    }

    @Test
    public void getIntentValue_getAccessibilityPermissionIndex_returnCameraPermissionMessage() {
        Intent mockIntent = new Intent(ApplicationProvider.getApplicationContext(), PermissionHelpActivity.class);
        mockIntent.putExtra("permission", "grantAccessibility");

        PermissionHelpActivity grantPermissionActivityResume = Robolectric.buildActivity(PermissionHelpActivity.class, mockIntent).create().start().resume().get();
        String description = grantPermissionActivityResume.getDescriptionTextViewValue();
        String actual = "Smart Gaze needs accessibility access to move the cursor and tap for you. Turn it on in your phone's Accessibility settings.";

        assertEquals(actual, description);
    }
}
