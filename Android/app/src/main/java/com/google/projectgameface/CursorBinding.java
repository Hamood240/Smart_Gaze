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

import com.google.projectgameface.BlendshapeEventTriggerConfig.EventType;


/** The Gestures screen: the two face gestures and their strength. */
public class CursorBinding extends AppCompatActivity {

    private static final String TAG = "CursorBinding";

    protected String getDescriptionTextViewValue() {
        TextView descriptionTextView = findViewById(R.id.tapTxtLinear);
        return descriptionTextView.getText().toString();
    }

    /** Caption under an action: its gesture and saved strength, e.g. "Triple blink · strength 5". */
    static String caption(SharedPreferences preferences, EventType eventType) {
        String gesture = BlendshapeEventTriggerConfig.BEAUTIFY_BLENDSHAPE_NAME.get(
            BlendshapeEventTriggerConfig.gestureFor(eventType));
        int strength = BlendshapeEventTriggerConfig.thresholdInUi(preferences, eventType) / 10;
        return gesture + " · strength " + strength;
    }

    private void refreshUI() {
        SharedPreferences preferences = getSharedPreferences("GameFaceLocalConfig", Context.MODE_PRIVATE);
        ((TextView) findViewById(R.id.tapBinding)).setText(caption(preferences, EventType.CURSOR_TOUCH));
        ((TextView) findViewById(R.id.resetBinding)).setText(caption(preferences, EventType.CURSOR_RESET));
    }

    private void openStrength(EventType eventType) {
        Intent intent = new Intent(getBaseContext(), GestureSizeActivity.class);
        intent.putExtra("eventType", eventType);
        startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cursor_binding);
        getWindow().addFlags(LayoutParams.FLAG_KEEP_SCREEN_ON);
        // setting actionbar
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setTitle("Gestures");

        refreshUI();

        findViewById(R.id.tapLayout).setOnClickListener(v -> openStrength(EventType.CURSOR_TOUCH));
        findViewById(R.id.resetLayout).setOnClickListener(v -> openStrength(EventType.CURSOR_RESET));

        // Make back button work as back action in device's navigation.
        OnBackPressedCallback onBackPressedCallback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                Intent intentHome = new Intent(CursorBinding.this, MainActivity.class);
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
