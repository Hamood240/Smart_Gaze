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
import android.view.WindowManager.LayoutParams;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

import com.google.projectgameface.CursorMovementConfig.CursorMovementConfigType;

/** Cursor settings: speed in each direction and pointer smoothing. */
public class CursorSpeed extends AppCompatActivity {

    protected static final int SEEK_BAR_MAXIMUM_VALUE = 10;

    protected static final int SEEK_BAR_MINIMUM_VALUE = 0;

    /** One slider row: its setting, its value badge, its slider and its − / + buttons. */
    private static final class Row {
        final CursorMovementConfigType config;
        final int seekBarId;
        final int valueId;
        final int lessId;
        final int moreId;

        Row(CursorMovementConfigType config, int seekBarId, int valueId, int lessId, int moreId) {
            this.config = config;
            this.seekBarId = seekBarId;
            this.valueId = valueId;
            this.lessId = lessId;
            this.moreId = moreId;
        }
    }

    private static final Row[] ROWS = {
        new Row(CursorMovementConfigType.UP_SPEED,
            R.id.seekBarMU, R.id.progressMU, R.id.slowerUp, R.id.fasterUp),
        new Row(CursorMovementConfigType.DOWN_SPEED,
            R.id.seekBarMD, R.id.progressMD, R.id.slowerDown, R.id.fasterDown),
        new Row(CursorMovementConfigType.RIGHT_SPEED,
            R.id.seekBarMR, R.id.progressMR, R.id.slowerRight, R.id.fasterRight),
        new Row(CursorMovementConfigType.LEFT_SPEED,
            R.id.seekBarML, R.id.progressML, R.id.slowerLeft, R.id.fasterLeft),
        new Row(CursorMovementConfigType.SMOOTH_POINTER,
            R.id.seekBarSmoothPointer, R.id.progressSmoothPointer,
            R.id.slowerPointer, R.id.fasterPointer),
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cursor_speed);
        getWindow().addFlags(LayoutParams.FLAG_KEEP_SCREEN_ON);

        // setting actionbar
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setTitle("Cursor");

        SharedPreferences preferences =
            getSharedPreferences("GameFaceLocalConfig", Context.MODE_PRIVATE);
        for (Row row : ROWS) {
            setUpRow(row, preferences);
        }
    }

    private void setUpRow(Row row, SharedPreferences preferences) {
        SeekBar seekBar = findViewById(row.seekBarId);
        TextView value = findViewById(row.valueId);
        String key = row.config.toString();

        seekBar.setMax(SEEK_BAR_MAXIMUM_VALUE);
        seekBar.setMin(SEEK_BAR_MINIMUM_VALUE);
        int saved = preferences.getInt(key, CursorMovementConfig.initialRawValue(row.config));
        seekBar.setProgress(saved);
        value.setText(String.valueOf(saved));

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                value.setText(String.valueOf(progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                sendValueToService(key, bar.getProgress());
            }
        });

        findViewById(row.lessId).setOnClickListener(v -> step(seekBar, key, -1));
        findViewById(row.moreId).setOnClickListener(v -> step(seekBar, key, +1));
    }

    private void step(SeekBar seekBar, String key, int delta) {
        int newValue = seekBar.getProgress() + delta;
        if (newValue < SEEK_BAR_MINIMUM_VALUE || newValue > SEEK_BAR_MAXIMUM_VALUE) {
            return;
        }
        seekBar.setProgress(newValue);
        sendValueToService(key, newValue);
    }

    private void sendValueToService(String configName, int value) {
        SharedPreferences preferences =
            getSharedPreferences("GameFaceLocalConfig", Context.MODE_PRIVATE);
        preferences.edit().putInt(configName, value).apply();
        Intent intent = new Intent("LOAD_SHARED_CONFIG_BASIC");
        intent.putExtra("configName", configName);
        sendBroadcast(intent);
    }
}
