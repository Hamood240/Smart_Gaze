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

import android.view.MenuItem;
import android.view.ViewTreeObserver;
import android.view.WindowManager.LayoutParams;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.math.MathUtils;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import com.smartgaze.app.SmartGazeService.ServiceState;

import java.util.Objects;

/*
 * [Urdu]
 * Gesture ki strength set karne wali screen. Camera live chalta hai aur bar dikhata hai
 * ke gesture kitna zor se hua; line se upar jaye to gesture chalega.
 */
public class GestureStrengthActivity extends AppCompatActivity {

    private static final String TAG = "GestureStrengthActivity";
    BroadcastReceiver stateReceiver;
    BroadcastReceiver scoreReceiver;
    private boolean wasServiceOn = false;

    private ProgressBar progressBar;

    private int strength;


    private final int seekBarDefaultValue = 2;
    private static final int SEEK_BAR_MAXIMUM_VALUE = 10;
    private static final int SEEK_BAR_MINIMUM_VALUE = 0;

    private static final int SEEK_BAR_LOW_CLIP = 10;
    private static final int SEEK_BAR_HIGH_CLIP = 100;
    private LinearLayout cameraBoxPlaceHolder;

    private Boolean isPlaceHolderLaidOut = false;

    protected int getSeekBarDefaultValue() {
        return seekBarDefaultValue;
    }




    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gesture_strength);
        getWindow().addFlags(LayoutParams.FLAG_KEEP_SCREEN_ON);

        SharedPreferences preferences = getSharedPreferences("SmartGazeSettings", Context.MODE_PRIVATE);


        GestureSettings.FaceAction pageAction = (GestureSettings.FaceAction) getIntent().getSerializableExtra("action");
        GestureSettings.FaceGesture gesture =
            (pageAction == null) ? null : GestureSettings.gestureOf(pageAction);
        if (gesture == null)
        {
            Log.e(TAG, "Start intent with invalid extras.");
            finish();
            return;
        }
        Log.i(TAG, "onCreate: " + pageAction + " " + gesture);

        //setting actionbar
        Objects.requireNonNull(getSupportActionBar()).setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setTitle("Gesture strength");

        //Check if service is enabled.
        askServiceState();

        setScorePreview(true, gesture.toString());

        SeekBar gestureSizeSeekBar = findViewById(R.id.gestureSizeSeekBar);
        boolean isTripleBlink = gesture == GestureSettings.FaceGesture.TRIPLE_BLINK;
        strength = GestureSettings.savedStrength(preferences, pageAction);
        strength = MathUtils.clamp(strength, SEEK_BAR_LOW_CLIP, SEEK_BAR_HIGH_CLIP);
        gestureSizeSeekBar.setMax(SEEK_BAR_MAXIMUM_VALUE);
        gestureSizeSeekBar.setMin(SEEK_BAR_MINIMUM_VALUE);
        gestureSizeSeekBar.setProgress(strength / 10);

        TextView targetGesture = findViewById(R.id.targetGesture);

        String gestureLabel = GestureSettings.GESTURE_LABELS.get(gesture);
        if (isTripleBlink) {
            // The bar shows how closed both eyes are; three quick closures make one action.
            targetGesture.setText("Close both eyes: the bar should pass the line");
        } else {
            targetGesture.setText("Tilt your mouth to the right: the bar should pass the line");
        }


        stateReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                int stateIndex = intent.getIntExtra("state", SmartGazeService.ServiceState.DISABLE.ordinal());
              wasServiceOn =
                  Objects.requireNonNull(ServiceState.values()[stateIndex]) != ServiceState.DISABLE;
            }
        };

        scoreReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                int progress = (int)(intent.getFloatExtra("score", 0.0f)*100);
                if(progress > strength){
                    progressBar.setProgressDrawable(ResourcesCompat.getDrawable(getResources(),R.drawable.custom_progress, null));
                } else {
                    progressBar.setProgressDrawable(ResourcesCompat.getDrawable(getResources(),R.drawable.custom_progress_threshold,null));
                }
                progressBar.setProgress(progress);
            }
        };

        cameraBoxPlaceHolder = findViewById(R.id.cameraBoxPlaceHolder);

        // Move camera window to match the cameraBoxPlaceHolder in the layout.
        cameraBoxPlaceHolder.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                isPlaceHolderLaidOut = true;
                int[] locationOnScreen = new int[2];
                cameraBoxPlaceHolder.getLocationOnScreen(locationOnScreen);
                  moveCameraBoxToPlaceholder(locationOnScreen[0], locationOnScreen[1],
                          cameraBoxPlaceHolder.getWidth(), cameraBoxPlaceHolder.getHeight());

                cameraBoxPlaceHolder.getViewTreeObserver().removeOnGlobalLayoutListener(this);
            }
        });

        findViewById(R.id.Bigger).setOnClickListener(v -> {
            int currentValue = gestureSizeSeekBar.getProgress();
            int newValue = currentValue+1;
            if(newValue<11){
                strength = newValue*10;
                gestureSizeSeekBar.setProgress(newValue);
            }
        });

        findViewById(R.id.Smaller).setOnClickListener(v -> {
            int currentValue = gestureSizeSeekBar.getProgress();
            int newValue = currentValue - 1;
            if(newValue>-1){
                strength = newValue * 10;
                gestureSizeSeekBar.setProgress(newValue);
            }
        });

        findViewById(R.id.doneBtn).setOnClickListener(v -> {
            GestureSettings.saveStrength(getBaseContext(), pageAction, strength);
            try {
                CharSequence text = "Setting Completed!";
                int duration = Toast.LENGTH_LONG;
                Toast toast = Toast.makeText(getBaseContext(), text, duration);
                toast.show();
            } catch (Exception e) {
                Log.i(TAG, e.toString());
            }
            // Go back to the Gestures page.
            Intent intent = new Intent(this, GesturesActivity.class);
            startActivity(intent);

            restoreServiceState();
            finish();


        });

        findViewById(R.id.backBtn).setOnClickListener(v -> {
                    finish();
        });



        gestureSizeSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                // Prevent user from set the threshold to 0.
                if (progress == 0) {
                    seekBar.setProgress(1);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {

            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                strength = seekBar.getProgress() * 10;
            }
        });

        progressBar = findViewById(R.id.gestureSizeBar);
        registerReceiver(scoreReceiver, new IntentFilter(gesture.toString()),RECEIVER_EXPORTED);
        registerReceiver(stateReceiver, new IntentFilter("com.smartgaze.app.SERVICE_STATE_FOR_GESTURES"),RECEIVER_EXPORTED);
    }

    // Camera box ko screen ki khaali jagah par rakho.
    private void moveCameraBoxToPlaceholder(int placeholderX, int placeholderY,
                                           int placeHolderWidth, int placeHolderHeight) {

        // Temporary change to PREVIEW state.
        Intent intentChangeServiceState = new Intent("com.smartgaze.app.SET_SERVICE_STATE");
        intentChangeServiceState.putExtra("state", ServiceState.PREVIEW.ordinal());
        sendBroadcast(intentChangeServiceState);


        Intent intentFlyIn = new Intent("com.smartgaze.app.CAMERA_BOX_IN");
        intentFlyIn.putExtra("positionX", placeholderX);
        intentFlyIn.putExtra("positionY", placeholderY);
        intentFlyIn.putExtra("width", placeHolderWidth);
        intentFlyIn.putExtra("height", placeHolderHeight);
        sendBroadcast(intentFlyIn);
    }

    public void askServiceState() {
        // send broadcast to service to check its state.
        Intent intent = new Intent("com.smartgaze.app.ASK_SERVICE_STATE");
        intent.putExtra("state","gesture");
        sendBroadcast(intent);
    }

    // Service se live score maango ya band karo.
    private void setScorePreview(boolean status, String requestedScoreName) {
        Intent intent = new Intent("com.smartgaze.app.SCORE_PREVIEW");
        intent.putExtra("enable", status);
        intent.putExtra("gestureName", requestedScoreName);
        sendBroadcast(intent);
    }


    // Screen band ho to service ko pehle wali haalat mein lao.
    private void restoreServiceState() {

        // Resume the previous service state.
        if(wasServiceOn){
            Intent intentChangeServiceState = new Intent("com.smartgaze.app.SET_SERVICE_STATE");
            intentChangeServiceState.putExtra("state", SmartGazeService.ServiceState.ENABLE.ordinal());
            sendBroadcast(intentChangeServiceState);
        }
        else{
            Intent intentPreviewCameraMode = new Intent("com.smartgaze.app.SET_SERVICE_STATE");
            intentPreviewCameraMode.putExtra("state", SmartGazeService.ServiceState.DISABLE.ordinal());
            sendBroadcast(intentPreviewCameraMode);
        }
    }


    @Override
    protected void onResume() {
        super.onResume();

        if (!isPlaceHolderLaidOut){
            return;
        }

        int[] locationOnScreen = new int[2];
        cameraBoxPlaceHolder.getLocationOnScreen(locationOnScreen);
        moveCameraBoxToPlaceholder(locationOnScreen[0], locationOnScreen[1],
                cameraBoxPlaceHolder.getWidth(), cameraBoxPlaceHolder.getHeight());


    }

    @Override
    protected void onPause() {
        super.onPause();
        setScorePreview(false, null);
        try {
            unregisterReceiver(scoreReceiver);
        } catch (Exception ignored){

        }
        restoreServiceState();
    }

    @Override
    protected void onDestroy() {
        // stateReceiver was never unregistered, so closed copies of this screen kept
        // listening for service messages.
        if (stateReceiver != null) {
            try {
                unregisterReceiver(stateReceiver);
            } catch (IllegalArgumentException ignored) {
                // Not registered (e.g. the screen closed itself in onCreate).
            }
            stateReceiver = null;
        }
        super.onDestroy();
    }



    /**
     * Make back button work as back action in device's navigation.
     * @param item The menu item that was selected.
     */
    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);

    }

}