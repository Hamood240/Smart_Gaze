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

import android.content.Context;
import android.view.WindowManager;
import androidx.core.content.ContextCompat;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import java.util.concurrent.TimeUnit;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;

@RunWith(AndroidJUnit4.class)
public class OverlayManagerTest {
  @Test
  public void gestureSettings_haveBothActions() throws InterruptedException {
    Context context = ApplicationProvider.getApplicationContext();
    WindowManager windowManager = ContextCompat.getSystemService(context, WindowManager.class);

    OverlayManager testUiServiceManager = new OverlayManager(context, windowManager);

    // 1. Camera box should be maximized when first started.
    Assert.assertEquals(testUiServiceManager.cameraBoxState, OverlayManager.CameraBoxState.MAXIMIZE);

    // 2. Try minimize camera box.
    testUiServiceManager.minimizeCameraBox();
    Assert.assertEquals(testUiServiceManager.cameraBoxState, OverlayManager.CameraBoxState.MINIMIZE);

    // 4. (When camera box is minimized) UI should show the no-face icon when no face is seen.
    testUiServiceManager.updateFaceStatusIcon(false);
    Assert.assertEquals(testUiServiceManager.currentIconState, OverlayManager.StatusIcon.NO_FACE_ICON);

    // 4b. Face seen: green inside 30–45 cm, red when too close or too far.
    testUiServiceManager.updateFaceStatusIcon(true, DistanceAlert.Level.GOOD);
    Assert.assertEquals(testUiServiceManager.currentIconState, OverlayManager.StatusIcon.FACE_IN_RANGE_ICON);
    testUiServiceManager.updateFaceStatusIcon(true, DistanceAlert.Level.TOO_FAR);
    Assert.assertEquals(testUiServiceManager.currentIconState, OverlayManager.StatusIcon.FACE_OUT_OF_RANGE_ICON);
    testUiServiceManager.updateFaceStatusIcon(true, DistanceAlert.Level.TOO_CLOSE);
    Assert.assertEquals(testUiServiceManager.currentIconState, OverlayManager.StatusIcon.FACE_OUT_OF_RANGE_ICON);
    testUiServiceManager.updateFaceStatusIcon(false, DistanceAlert.Level.GOOD);
    Assert.assertEquals(testUiServiceManager.currentIconState, OverlayManager.StatusIcon.NO_FACE_ICON);

    // 5. Try resize camera box.
    int newWidth = 123;
    int newHeight = 456;
    testUiServiceManager.resizeCameraBox(newWidth, newHeight);
    TimeUnit.SECONDS.sleep(2);
    assertEquals(testUiServiceManager.cameraBoxLayoutParams.width, newWidth);
    assertEquals(testUiServiceManager.cameraBoxLayoutParams.height, newHeight);
  }
}
