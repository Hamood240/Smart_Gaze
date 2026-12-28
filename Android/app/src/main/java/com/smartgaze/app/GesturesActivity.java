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
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.WindowManager.LayoutParams;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.smartgaze.app.GestureSettings.FaceAction;


/*
 * [Urdu]
 * Gestures screen: "Select - Triple blink" aur "Center the cursor - Mouth right",
 * har ek ki strength ke saath.
 */
/** The Gestures screen: the two face gestures and their strength. */
public class GesturesActivity extends AppCompatActivity {

    private static final String TAG = "GesturesActivity";

    protected String getDescriptionTextViewValue() {
        TextView descriptionTextView = findViewById(R.id.tapTxtLinear);
        return descriptionTextView.getText().toString();
    }

    // Row ka text, maslan "Triple blink - strength 5".
    /** Caption under an action: its gesture and saved strength, e.g. "Triple blink · strength 5". */
    static String caption(SharedPreferences preferences, FaceAction action) {
        String gesture = GestureSettings.GESTURE_LABELS.get(
            GestureSettings.gestureOf(action));
        int strength = GestureSettings.savedStrength(preferences, action) / 10;
        return gesture + " · strength " + strength;
    }

    private void refreshUI() {
        SharedPreferences preferences = getSharedPreferences("SmartGazeSettings", Context.MODE_PRIVATE);
        ((TextView) findViewById(R.id.tapBinding)).setText(caption(preferences, FaceAction.SELECT));
        ((TextView) findViewById(R.id.resetBinding)).setText(caption(preferences, FaceAction.CENTER_CURSOR));
    }

    // Strength badalne wali screen kholo.
    private void openStrength(FaceAction action) {
        Intent intent = new Intent(getBaseContext(), GestureStrengthActivity.class);
        intent.putExtra("action", action);
        startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gestures);
        getWindow().addFlags(LayoutParams.FLAG_KEEP_SCREEN_ON);
        // setting actionbar
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setTitle("Gestures");

        refreshUI();

        findViewById(R.id.tapLayout).setOnClickListener(v -> openStrength(FaceAction.SELECT));
        findViewById(R.id.resetLayout).setOnClickListener(v -> openStrength(FaceAction.CENTER_CURSOR));

        // Make back button work as back action in device's navigation.
        OnBackPressedCallback onBackPressedCallback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                Intent intentHome = new Intent(GesturesActivity.this, MainActivity.class);
                startActivity(intentHome);
                finish();
            }
        };
        getOnBackPressedDispatcher().addCallback(this,onBackPressedCallback);
    }


    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
      if (item.getItemId() == android.R.id.home) {
        Intent intentHome = new Intent(this, MainActivity.class);
        startActivity(intentHome);
        finish();
        return true;
      }
      return super.onOptionsItemSelected(item);
    }


    @Override
    protected void onResume() {
        refreshUI();
        super.onResume();
    }
}
